# X-Tweak 运行期性能审计（main-1.21.11，只读分析）

统计基线（脚本遍历 593 个 .java，其中 242 个 @Mixin 文件）：
- 注入点合计 333：`at` 分布 HEAD 146 / TAIL 60 / INVOKE 58 / RETURN 36 / FIELD 6 / STORE 4 / NEW 3 / 未解析 20。
- 命中高频方法（render|tick|extract|frame|shouldRender|submit）115 处：render 18、tick 8、extractVisibleEntities 3、extractRenderState 3、shouldRender 2、submit 2 …
- 显式优先级仅 3 处且全为 1500：`ItemInstancingPhysicsSceneDirtyMixin.java:13`、`EntityOcclusionCullingMixin.java:17`、`MiniHudRenderHandlerMixin.java:20`；其余全默认 1000 → 同一目标（如 Gui.render TAIL）5 个注入的执行顺序不确定。
- 每帧 HUD 注入收敛点：Gui.render TAIL 共 5 处（BookshelfPreviewHudMixin:16、EntityCountHudMixin:16、EyeStrongholdHudMixin:16、PerformanceHudMixin:16、TeleportFadeMixin:16）。

## Top 12（按 收益/风险 降序）

### 1. 粒子生成 O(N) 全量扫描 —— 收益高 / 风险低
`common/src/main/java/ink/xiuming/xtweak/mixin/ParticleBudgetMixin.java:33`（计数体 `:39-49`）
- 机制：`createParticle` 的 HEAD+cancellable 注入把 `xtweak$countParticles()` 当**实参**传给 `RenderDetailBudget.shouldSkipParticle`，所以每次粒子生成都先跑一遍 `for (group : particles.values()) total += size`；`PARTICLE_LIMIT` 默认 4096 > 0（`config/PersonalConfig.java:2520`），预算开关永远走完全路径。
- 频率：每次粒子生成调用（雨/火/爆炸时单 tick 数百次）。4000 粒子、5 个 group → 每次生成 ~4000 次迭代，tick 内累计 10^6 量级。
- 修复（缓存总数，只在 tick 边界刷新）：
```java
private static int cachedTotal = -1;
private static long cachedTick = Long.MIN_VALUE;   // 每 tick 失效一次即可，预算本身就允许滞后
private int xtweak$countParticlesCached() {
    long t = Minecraft.getInstance().level == null ? 0L : Minecraft.getInstance().level.getGameTime();
    if (t != cachedTick || cachedTotal < 0) {
        cachedTick = t; cachedTotal = 0;
        for (final ParticleGroup<?> g : this.particles.values()) cachedTotal += g.size();
    }
    return cachedTotal;
}
```
- 收益：粒子密集场景粒子路径 CPU 由 O(总粒子数)×生成次数 降为 O(总粒子数)/tick（约 2 个数量级）。

### 2. 实体数量 HUD 每帧建两份字符串表 —— 收益高 / 风险低
`feature/EntityCountHudElement.java:59-70`（measure）与 `:73-106`（render）→ 均走 `:121-154 linesFor()`
- 机制：`HudRenderer.render`（`hud/HudRenderer.java:21`）先调 `measure()`，再在 `:50` 调 `element.render()`，两边各自 `new ArrayList`（:133）、每行 `entry.label() + ": " + entry.count()`（:142）、每行 2 次配置读（:138-140），`new Line` 每行一个 → 每帧 2×(行数) 个 String + record + List。
- 频率：每帧（HUD 可见时）。20 行 = 每帧 40 行字符串拼接，1.2k 次/秒。
- 修复：照抄同仓库已做对的写法 `PerformanceHudElement.java:70-87`（按 revision + 100ms 缓存 List<String>），measure()/render() 共用同一份缓存；并把 ITEM_COLOR/TEXT_COLOR 提到循环外。
- 收益：该 HUD 每帧分配归零；同时消掉 measure 的重复字体测量（`font.width` × 行数）。

### 3. 末影眼要塞 HUD 每帧 String.format —— 收益高 / 风险低
`feature/EyeStrongholdTracker.java:437 hudLines()`，格式化在 `:603-606 radius()`（`String.format(Locale.ROOT,"%.1f")`）、`:593-596 text()`（`Component.translatable(key,args).getString()`，varargs 建 Object[]）
- 机制：`EyeStrongholdHudElement.java:59` 的 measure→`linesForMeasure():103` 与 `:74` 的 render→`hudLines()` 各构建一次；每次 5-8 行 × (translatable 查表 + getString 分配 + format 分配)。
- 频率：每帧 2 次，即每秒 ~120 次 getString/format。
- 修复：与 #2 相同——`hudLines()` 用 `ConfigLiveUpdate.revision()` + 200ms 时间戳缓存，measure/render 共享。
- 收益：按行计每帧分配从 ~40 个对象降到 0（缓存命中时）。

### 4. 遮挡剔除缓存无界 + 每实体每帧装箱 —— 收益高 / 风险中
`feature/EntityOcclusionCulling.java:17`（`HashMap<Integer,Entry> CACHE`）、`:62`（`computeIfAbsent(entity.getId(), …)`）、`:46`（`entity.position().add(...)` 新建 Vec3）、`:79-81`（每次检查 new Vec3 ×2 + new ClipContext + `level.clip` 体素射线）
- 机制：`isOccluded` 由 `EntityOcclusionCullingMixin.java:20-28` 在 `EntityRenderer.shouldRender` HEAD 调用 = 每实体每帧。`Integer` 键在 id>127 时**每次装箱分配**；`CACHE` 只增不减——`clear()`（:98-101）在全仓库**零调用点**（`grep -rn "EntityOcclusionCulling.clear" --include=*.java` → 仅定义处），长期游玩按「历史出现过的实体 id 数」线性增长。
- 频率：每实体每帧 ≥2 次分配（Integer、Vec3）；射线检查受 `CHECKS_PER_FRAME` 默认 32 限制（`PersonalConfig.java:2500`），但 32 次/帧 `level.clip` 本身不便宜。
- 修复：① 换 `long` 数组环形缓存（key=entityId，容量 4096，命中比较 id 字段）去掉装箱；② 缓存里存 `double cx,cy,cz` + `Vec3 target` 复用；③ 每 600 tick 或切维度时按 id 阈值裁剪；④ ClipContext 复用单个实例。
- 收益：消除 2 次/实体/帧分配与无界内存增长；32 次/帧射线保留（可配置）。

### 5. 方块实体剔除每 BE 每帧 new AABB + 31 项线性扫 —— 收益中高 / 风险低
`feature/BlockEntityCulling.java:132-137`（`new AABB(...)`）、`:153-160`（对 31 项 `INTERACTIVE_TYPES` 线性扫）、`:68/:112/:118`（每次 3 次配置读）；注入点 `mixin/BlockEntityCullingMixin.java:29-42`（`List.add` Redirect，逐 BE）
- 频率：每方块实体每帧。可见 500 个 BE → 每帧 500 个 AABB + 15500 次引用比较 + 1500 次配置读。
- 修复：① `isInteractive` 用 `java.util.IdentityHashMap`/预建 `Set<BlockEntityType<?>>`（O(1)），或启动时把判断下推成 `static final` 查表；② AABB 用单个可复用实例（`new AABB(0,0,0,0,0,0)` 静态字段 + `set`），Frustum 只读不存；③ `DISTANCE`/`SKIP_SPECIAL` 提到每帧快照（见 #9 的做法）。
- 收益：BE 邻域每帧 500 次分配 → 0，类型判断 31× 降为 1×。

### 6. 配置兜底轮询每 4 tick 全量指纹化 —— 收益中 / 风险低
`options/ConfigLiveUpdate.java:181-203 pollFallback()`（`FALLBACK_POLL_INTERVAL_TICKS = 4`，`:30`）、`:272-303 fingerprint()`、`:237-247 collectAllConfigs()`
- 机制：每 4 客户端 tick 遍历全部 watched 配置，每个走 instanceof 链，数值型返回 `String.valueOf(value.getStringValue())`（`:294`）→ 一次 String 分配 + 一次 `equals` 比较（`:197`）。配置实例规模参考 `XTweakConfigs` 179 个 + `PersonalConfig` 363 个 `new Config*`（精确 watched 数待确认，取决于 4 个 OPTIONS 列表展开）。
- 频率：每秒 5 次 × ~500 配置 ≈ 2500 次/秒 String 分配，与是否打开配置界面无关（纯后台）。
- 修复：`fingerprint` 改返回 `long`（boolean→0/1、int/double→bit 模式、optionList→ordinal），彻底免分配；布尔/数值型直接取原值比较；`IConfigStringList` 已返回 ""（:276-279）可再加一级「不轮询」集合。
- 收益：后台每 4 tick 的 500 次 String 分配 → 0。

### 7. 异步粒子：线程池泄漏 + 每 tick 提交/阻塞等待 —— 收益中 / 风险中高
`feature/AsyncParticles.java:101-112`（`pool = new ForkJoinPool(threads)` 未 shutdown 旧池）、`:65-77`（每 tick `new ArrayList` + 每 group 一个 Future + `future.get(5, SECONDS)` 阻塞）、`mixin/ParticleEngineAsyncMixin.java:30-60`（`add`/`createParticle` 在 RUNNING 时进 `synchronized(ENGINE_LOCK)`）
- 机制/风险：① 线程数配置变更即换池，旧 ForkJoinPool 线程不回收（每次配置变更泄漏 threads 个线程）；② 每 tick 建 N 个 Future 并在主线程阻塞等待，单 tick 最坏 5 s（超时后异常路径还会自动关功能 `:114-122`）；③ 每颗粒子 add/createParticle 在 RUNNING 窗口内走一次 monitor 进入/退出，粒子密集时与工作线程争抢；④ `@Inject(HEAD)`(ParticleBudgetMixin) 与 `@WrapMethod`(ParticleEngineAsyncMixin) 同时改 `createParticle`，顺序未定义。
- 修复：换池前 `pool.shutdownNow()`；Future 列表改数组复用 + 超时改 2-5 ms 级并在超时时**不**禁用功能；ENGINE_LOCK 改成给 ParticleGroup 粒子上限/队列式（或仅在 group 内加锁）。
- 收益：消除线程泄漏与每 tick 2 个集合分配；卡顿尖峰由「最坏 5 s」降到毫秒级。是否真正加速需实测（见文末）。

### 8. RenderDetailBudget.trim 每实体每帧重复取全局状态 —— 收益中 / 风险低
`feature/RenderDetailBudget.java:16-47`，注入 `mixin/RenderDetailBudgetMixin.java:19-30`（`createRenderState` RETURN，逐实体）
- 机制：每实体每帧调 `Minecraft.getInstance()`、`getCameraEntity()`、`entity.distanceToSqr(camera)`、2 次 `getIntegerValue()`（:32、:40），阈值在整个帧内恒定。
- 频率：每实体每帧（可见实体 200-500 → 每帧 400-1000 次配置读）。
- 修复：新增 `beginFrame()`（在 `BlockEntityCullingMixin` 的 `extractVisibleEntities` HEAD 顺带调用一次）把 `nameTagDistSq`/`shadowDistSq` 缓存进 static double，trim 只用缓存值。
- 收益：配置读/帧次从 O(实体数) 降为 O(1)。

### 9. 盔甲透视每层每帧多次配置读 + 静态可变状态 —— 收益中 / 风险中
`feature/ArmorSeeThrough.java:47-60 begin()`（`:103-113 isLocalPlayer` 调 `Minecraft.getInstance().player`；`:159-182 percentOf` 每次 1 次 `currentType()` + 2 次 `getIntegerValue()`），注入 `mixin/ArmorSeeThroughLayerMixin.java:31-48`（`renderLayers` HEAD，逐层）
- 频率：每个穿甲实体每层每帧（10 个玩家 × 4 层 ≈ 40 次/帧 × 3-4 次配置访问）。
- 风险：`currentAlpha` 是 static 可变字段（:34），渲染若被并行化（Sodium 类）/嵌套提交会互相覆盖 → 画面错乱。
- 修复：按 `ConfigLiveUpdate.revision()` 缓存 `float[6][2]`（piece × local）表，begin 只查表 + 与自身 id 比较；alpha 用 `ThreadLocal` 或随渲染状态传递（不改 ABI 前提下先加 ThreadLocal 兜底）。
- 收益：每层配置访问 4→0（缓存命中），去掉一类跨线程数据竞争。

### 10. Gui.render TAIL 5 连注入：每帧 5 个 lambda + 5 次故障表查询 —— 收益中低 / 风险低
`mixin/EntityCountHudMixin.java:16-22`、`PerformanceHudMixin.java:16-22`、`EyeStrongholdHudMixin.java:16-22`、`BookshelfPreviewHudMixin.java:16-22`、`TeleportFadeMixin.java:16-22`；配合 `feature/FeatureGuard.java:38-65`（`isFailed` → `ConcurrentHashMap.containsKey`，`:127-130`）
- 机制：4 个渲染器都写 `FeatureGuard.run(id, step, () -> HudRenderer.render(graphics, X))` —— lambda 捕获 `graphics`，每帧新建一个对象；`run` 内先查 ConcurrentHashMap。5 个注入点也让每帧多 5 次 mixin 回调。
- 修复：把 5 个 HUD 收拢到**一个** `Gui.render` TAIL 注入里顺序分发（或用一个 `static final` 的注册表 + 索引循环），lambda 改成 `static final Runnable` 不捕获（graphics 走静态字段）。
- 收益：每帧少 4 次注入回调 + 4 个 lambda 分配；HUD 顺序确定（消除 5 个同优先级注入的未定义顺序）。

### 11. 高亮/堆叠每帧防御性拷贝与逐实体查表 —— 收益中低 / 风险低
`feature/SleepMonsterHighlight.java:295`（`for (Entity entity : new ArrayList<>(HIGHLIGHTED))`，在 `submitBoxes` 每帧世界渲染路径）、`feature/EntityStackManager.java:38-48`（`isSuppressed`/`getLabel` 各调 `rebuildIfNeeded`：配置读 + `System.currentTimeMillis` + HashSet/HashMap 查找）
- 频率：`submitBoxes` 每帧一次（高亮生效期间）；`isSuppressed` 每实体每帧（`EntityRenderDispatcherMixin.java:19-27`）、`getLabel` 每实体每帧（同文件 `:29-47`）。
- 修复：`HIGHLIGHTED` 改用索引 for + 迭代期间只读（写入在 tick 线程），或 `CopyOnWriteArrayList`；`EntityStackManager` 用 `volatile Snapshot`（含 suppressed 集合与 labels）在 rebuild 时整体发布，热路径只读引用。
- 收益：去每帧一次 ArrayList 拷贝；每实体每帧 3 次全局状态访问降到 1 次引用读。

### 12. 全局 log4j 过滤器对每条日志提前格式化 —— 收益中低 / 风险低
`feature/fix/GlErrorLogFilter.java:36-78 filter()`：`:54 message.getFormattedMessage()` 在**判断前缀之前**执行
- 机制：该过滤器挂在 log4j 全局链上，每条日志事件（不止 GL 的）都要先 `getBooleanValue()` + 把消息完整格式化（拼接参数、分配 String），`:61` 才发现 `startsWith("OpenGL debug message")` 不匹配而放行。
- 频率：与全局日志量成正比；调试模式/其他模组刷日志时（每秒数十至数百条）成为固定开销。
- 修复：先用 `event.getLoggerName()`/`event.getLevel()` 粗筛，再取原始 `Message.getFormat()`（不格式化）做前缀判断，只有命中才 `getFormattedMessage()`。
- 收益：非 GL 日志的格式化成本归零（日志密集时可见）。

## 已确认没问题（不用动）
- `feature/PerformanceHudElement.java:70-87`：FPS/粒子等行内容按 revision + 100 ms 缓存，measure/render 共享；`PerformanceStats.p95FrameMillis`（`PerformanceStats.java:169-181`）的 `new double[]`+排序只在缓存刷新时发生 → **不是每帧全量排序**。
- `feature/EntityCountTracker.java:44-75`：实体快照 5 tick 缓存（不是每帧全量扫）；排序（`:163`）只在缓存刷新时。
- `feature/EntityStackManager.java:23/50-72`：300 ms 重建节流，无每帧全量实体扫。
- `feature/display/TeleportFade.java:355-367`：每帧仅 1 次 fill，无分配。
- `feature/BookshelfPreview.java:59-72`：复用 `minecraft.hitResult`，不做额外 raycast（`getBlockEntity` 只在命中雕纹书架时）。
- `feature/InjectionSelfCheck.java:62-69`：`done` 首行短路，每 tick 调用无成本。
- `feature/ThreadTweaks.java:54-98`：仅启动/一次回调里 setPriority + System.gc，无运行期开销。
- `config/MinecraftVersion.current()`：全仓仅 5 处调用，均非热路径（`compat/CompatMatrix.java:38/67/101` 等）。
- 文件 IO：全仓 `Files.read*`/`ImageIO.read`/`getResourceAsStream` 仅 6 处，全在启动/配置/插件加载路径，**无每帧读文件**。
- 实体扫面类调用仅 5 处 `getEntitiesOfClass`（`FarmAutomationController.java:1223/1403/1561`、`SleepMonsterHighlight.java:157`、`PiglinGoldArmor.java:171`），触发是 tick/事件级而非每帧；`betweenClosed` 全仓 0 处。
- `BlockEntityCullingMixin` 的 BE 剔除是 O(BE 数) 单遍，无全量排序；`AsyncParticles` 的 RUNNING 用 AtomicBoolean 快路径（非粒子生成期无锁）。

## 需要游戏内实测才能定论
1. **AsyncParticles 净收益**：主线程阻塞等待 + 提交成本 vs 并行 tickParticles 的节省，取决于粒子组分布与线程数；需 tick 级 profiler（spark）对比开/关。
2. **EntityOcclusionCulling 命中率**：`CHECKS_PER_FRAME=32`（默认，可配到 512）每帧 32 次 `level.clip` 体素射线，命中的实体省下的渲染是否大于射线成本；且它 priority=1500 覆盖其他剔除模组，叠加效应需实测。
3. **GlErrorLogFilter** 的真实开销取决于全局日志速率（正常游玩可能可忽略）。
4. **Graal/GC 层面**：#1-#4 修复后的分配下降幅度需用 `-Xlog:gc` 或 async-profiler 采样确认。
5. **malilib 侧实现**：`ConfigXxx.getIntegerValue()/getStringValue()` 是否含 clamp/格式化（jar 内实现，仓库无源码）— **待确认**；本报告「配置读」成本按「字段读 + 少量分支」估计。
6. **已 watch 的配置精确数量**（ConfigLiveUpdate）**待确认**：本报告用 `new Config*` 声明数（179+363）作上界估计。
