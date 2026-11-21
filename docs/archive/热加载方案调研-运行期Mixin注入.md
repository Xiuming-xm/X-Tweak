# 热加载方案调研：运行期 Mixin 注入

> 目标：让放在 `config/xtweak/plugins/` 的热加载插件（不是 `mods/`）能在游戏运行中**新增 mixin**。
> 结论分两阶段：阶段 A（无 javaagent）与阶段 B（自 attach agent + retransform）均已落地；
> 阶段 B 受 JVM 硬限制（普通 HotSpot 不允许 retransform 新增方法），失败会如实报告"需重启"。
> 环境基线：Minecraft 1.21.11 / Fabric Loader 0.19.5 / sponge-mixin 0.17.4+mixin.0.8.7（Java 21）。
> 本文所有 API 签名都用 javap 对本地 jar 核对过；实现代码已用 javac 单独编译通过（未跑 gradle）。

## 一、结论（先看这段）

1. **旧结论需要修正**。之前《热加载方案调研-Remold与NeoHotModInjector.md》的结论是"纯 mod 无法运行期加 mixin"。
   更准确的说法是：
   - **无 agent 时，不能对"已经加载"的类织入，也不能替换/撤销已注册的 mixin 配置**；
   - 但**可以在运行期把新 mixin 配置注册进 Mixin，并对"注册之后才首次加载"的目标类生效**。
     这条路径本次已实现（阶段 A）。
2. **阶段 A 已落地**：插件 jar → Knot 类路径 → `Mixins.addConfiguration` → 反射
   `MixinProcessor.select(MixinEnvironment)` → 目标类首次加载时织入。
   已加载的目标类会被检出并明确报告 "部分生效 / 需重启"，不会假装成功。
3. **阶段 B 是唯一能覆盖"已加载类"的方案**：自 attach 内嵌 agent 拿 `Instrumentation` 后
   `retransformClasses`，再配合 Mixin 转换。**已落地**（`agent/` 子项目 + `HotMixinAgent`），
   但必须说明 JVM 硬限制：retransform 不能新增/删除字段或方法，Mixin `@Inject` 一般要新增 handler
   方法，因此普通 HotSpot 上仍会失败；JBR 的 `-XX:+AllowEnhancedClassRedefinition` 或"只改方法体"
   的注入才可能成功。失败一律报告"需重启"，发行主链路不依赖它（attach 失败自动降级）。
4. 失败一律优雅降级：插件标记 FAILED 并在日志/插件管理器显示中文原因（哪一步失败 + 为什么），
   不崩启动、不静默忽略 mixin 配置。

> **交付状态**：阶段 A + 阶段 B 均已随 **1.0.5-beta.4** 落地。阶段 A 的注入/拒绝与状态上报链路已实机跑通；
> "注入后首次加载的目标类真的织入"还缺一次专门验证（用带 mixin 的测试热插件）。阶段 B 的
> attach/retransform 机制已在独立 JVM 验证，游戏内"已加载类"补织入受 JVM 限制。

## 二、事实基线（javap 核对结果）

本地 jar：

- `C:\Users\xiumi\.gradle\caches\modules-2\files-2.1\net.fabricmc\sponge-mixin\0.17.4+mixin.0.8.7\...\sponge-mixin-0.17.4+mixin.0.8.7.jar`
- `C:\Users\xiumi\.gradle\caches\modules-2\files-2.1\net.fabricmc\fabric-loader\0.19.5\...\fabric-loader-0.19.5.jar`

### 2.1 Mixin 0.8.7 关键成员

| 类 / 成员 | 可见性 | 用途与结论 |
|---|---|---|
| MixinEnvironment.getCurrentEnvironment() | public static | 运行期取当前环境；插件加载时已初始化 |
| MixinEnvironment.getActiveTransformer() | public | 返回 Object，运行时是 IMixinTransformer（MixinTransformer） |
| MixinEnvironment.addConfiguration(String) | public（已 @Deprecated） | 内部转调 Mixins.addConfiguration，不用它 |
| Mixins.getConfigs() | public static | Set<Config>（GlobalProperties 里的全局配置集合） |
| Mixins.addConfiguration(String, IMixinConfigSource) | **public static** | **官方公开入口**：解析配置资源并登记进 Mixins.getConfigs() |
| Config.create(String, MixinEnvironment, IMixinConfigSource) | public static | 内部 MixinConfig.create，按名字缓存 allConfigs，不登记全局集合 |
| MixinConfig.create(String, MixinEnvironment, IMixinConfigSource) | package-private static | 读 MixinService.getService().getResourceAsStream(name)、Gson 反序列化、onLoad |
| MixinProcessor | package-private class | 私有字段 service/configs/pendingConfigs/extensions/errorState/transformedCount 等 |
| MixinProcessor.select(MixinEnvironment) | **private** | 唯一的"立刻选中并准备新配置"入口；内部 selectConfigs + extensions.select + prepareConfigs |
| MixinProcessor.selectConfigs() | private | 遍历 Mixins.getConfigs()，config.select(env) 为 true 的移入 pendingConfigs |
| MixinProcessor.prepareConfigs() | private | 对 pending 逐个 prepare/postInitialise，最后并入 configs、排序、清空 pending |
| MixinProcessor.applyMixins(...) | package-private **synchronized** | 类转换入口；synchronized(this)，可用来做注入时的互斥 |
| MixinProcessor.checkSelect(env) | private | **只在** currentEnvironment != env 或 (Mixins.getUnvisitedCount()>0 && transformedCount==0) 时自动 select |
| MixinConfig.select(env) | public | 仅当 this.env == env 返回 true（env 由配置 JSON 的 selector / 默认环境决定） |
| MixinTransformer.getExtensions() | public | 返回 IExtensionRegistry，实际是 extensions.Extensions |
| MixinServiceKnot | public class | 静态字段 IMixinTransformer transformer；用 MixinEnvironment.getActiveTransformer() 即可，不必碰它 |

两个直接决定实现方式的结论：

1. **不能只往 processor.pendingConfigs 里塞对象了事**。0.8.7 的 MixinConfig 是 package-private 且
   create 要读配置资源；正确做法是公开 API Mixins.addConfiguration（它会解析 + 登记），
   再让处理器 select 一次。
2. **必须自己主动 select**。checkSelect 的自动 select 条件很窄：初始化阶段之后
   transformedCount 已经 > 0，新配置不会自动被选中；不主动调用 select，
   mixin 配置永远停留在 Mixins.getConfigs() 里，下次启动才会生效。

### 2.2 Fabric Loader 0.19.5 关键成员

| 类 / 成员 | 可见性 | 用途与结论 |
|---|---|---|
| net.fabricmc.loader.impl.launch.FabricLauncher | public interface | addToClassPath(Path, String...)、getClassPath()、isClassLoaded(String)、getClassByteArray(String, boolean)、getResourceAsStream(String) |
| FabricLauncherBase.getLauncher() | public static | 拿到运行中的 Knot；官方类路径注入入口 |
| Knot.addToClassPath(Path, String...) | public | 内部 setAllowedPrefixes + addCodeSource，无 unlocked 检查 |
| Knot.isClassLoaded(String) | public | 转调 KnotClassDelegate.isClassLoaded（findLoadedClassFwd） |
| KnotClassLoader.addUrlFwd(URL) | public，但**类 package-private** | 反射 setAccessible 可用的回退方案（无名模块） |
| MixinServiceKnot.transformer | static（package-private） | 不需要；用 MixinEnvironment 的公开方法 |
| MixinServiceKnot.isClassLoaded | public | 转调 FabricLauncher.isClassLoaded |
| org.spongepowered.asm.mixin.transformer.ClassTracker | **0.8.7 已不存在** | 用 MixinService.getService().getClassTracker()（IClassTracker）或 FabricLauncher |

> 命名格式：Mixin 的目标类名是 dotted（net.minecraft.xxx.Yyy）；
> FabricLauncher.isClassLoaded / IClassTracker.isClassLoaded 都按 dotted 名传入即可
> （实现内部再换算），代码里对两种格式都做了兼容尝试。

## 三、阶段 A 实现（本次已落地）

### 3.1 文件与调用点

| 文件 | 作用 |
|---|---|
| common/.../plugin/mixin/HotMixinSupport.java | 编排：幂等身份、类路径注入、可见性校验、注册、select、状态判定 |
| common/.../plugin/mixin/MixinRuntimeAccess.java | Mixin 内部结构反射桥（processor/select/targets/rollback），全部失败转中文异常 |
| common/.../plugin/mixin/HotMixinResult.java | 结果快照（READY / PARTIAL / ALREADY_APPLIED / FAILED / NOT_APPLICABLE） |
| common/.../plugin/HotPluginLoader.java（修改） | scan() 里先 containsMixinConfiguration 再 HotMixinSupport.tryPrepare；hasMixinConfiguration 语义改为"含 mixin 且尚未成功注入" |

没有改 PluginManager / PluginContextImpl / XTweakConfigHandler（另一位同事在改）。
集成方式：PluginManager 原有的"含 mixin 即拒绝"闸门调用的是
HotPluginLoader.hasMixinConfiguration(jar)；现在这个方法的语义是
**"含 mixin 配置且当前不能热加载"**：

- 扫描阶段已成功注入 → isPrepared(jar) == true → 返回 false → 放行加载；
- 注入失败 / 未尝试 / jar 内容变化（路径 + 大小 + mtime 身份变了）→ 返回 true → 仍拒绝并显示原因；
- 不含 mixin → false。

### 3.2 注入流程（8 步，每步失败都会记录中文原因）

1. **取 Mixin 运行期对象**：MixinEnvironment.getCurrentEnvironment() → getActiveTransformer()
   → 反射字段 processor。失败 → "检查 Mixin 运行期：..."。
2. **已生效检测**：读 processor.configs 的配置名集合；若本次配置全在 → 直接返回
   ALREADY_APPLIED（防止重复注册导致**重复织入**）。绝不重复 add。
3. **Knot 类路径注入**：优先 FabricLauncherBase.getLauncher().addToClassPath(jar)
   （先在 getClassPath() 里查重，避免重复加）；失败回退反射 KnotClassLoader.addUrlFwd(URL)。
   不用自建 URLClassLoader 给 Mixin 用——Mixin 只认 Knot 的类/资源视图。
4. **配置资源可见性校验**：MixinService.getService().getResourceAsStream(configName) 必须非 null，
   否则说明 classpath 注入没生效，立即失败（"mixin 配置 X 对 Mixin 不可见"）。
5. **mixin 类可见性校验**：解析配置 JSON 的 package + mixins/client/server 数组，
   逐个 MixinService.getService().getBytecodeProvider().getClassNode(name, false)；不可见即失败。
6. **注册配置**：Mixins.addConfiguration(name, new IMixinConfigSource(){...})
   （公开 API；当前环境不是默认环境时走包私有重载兜底）。异常 → 回滚并失败。
7. **触发 select**：synchronized (processor) { 反射 processor.select(environment); }。
   同步 processor 是因为 applyMixins 是 synchronized(this)，避免与类转换线程竞态。
   失败 → rollback 后失败。
8. **校验 + 目标类检测**：重新读 processor.configs，缺任何配置就回滚 + 失败
   （"配置未被 Mixin 选中，可能 selector/环境不匹配"）；再从每个配置的
   getTargets() 汇总目标类，用 IClassTracker.isClassLoaded / FabricLauncher.isClassLoaded 检查：
   - 全部未加载 → READY（"目标类 N 个将在首次加载时织入"）；
   - 有已加载 → PARTIAL（列出具体类名，"这部分本次会话不会生效，需重启或 javaagent"）。

### 3.3 失败回滚（避免坏配置拖垮整个 Mixin）

MixinRuntimeAccess.rollback 会尽力做：

- 从 processor.pendingConfigs / processor.configs 里摘掉本次的配置对象；
- 从 Mixins.getConfigs() 里移除同名配置；
- 如果处理器 errorState 被置 true，重置为 false（否则后续所有类转换都会停摆）。

失败后插件走原有拒绝路径：PluginCandidate.error 带中文原因 → 界面显示 FAILED，不崩游戏。

### 3.4 为什么不用 sun.misc.Unsafe

Mixin / Fabric 的类都在**无名模块**（classpath），Field#setAccessible(true) 直接可用；
Unsafe 只有在碰 JDK 内部类时才必要。少用一个内部 API 就少一个 JDK 版本风险。
（阶段 B 的 agent 方案里，如果要改 ModLauncher/ClassTracker 之类被强封装的成员，再考虑 Unsafe。）

## 四、能力边界与降级矩阵

| 场景 | 阶段 A 行为 |
|---|---|
| 注入后目标类**尚未加载** | 正常织入（READY） |
| 目标类**已加载**（标题界面常见：Minecraft 核心类） | 不织入，PARTIAL + 中文日志，需重启/agent |
| 插件 jar 被替换/更新（热重载） | 拒绝（mixin 配置不可安全替换），提示重启 |
| 插件被禁用/删除 | 只停回调、卸载类加载器；mixin 已织入的字节**不可撤销** |
| 坏 mixin 配置 / selector 不匹配 | FAILED + 回滚，不崩游戏 |
| 重复扫描 / 重新启用 | 幂等（ALREADY_APPLIED），不会重复织入 |
| 从 GUI "导入插件文件" 安装含 mixin 的 jar | v3 已改为"**先复制进目录、再扫描注入**"（此前会被导入校验提前拒绝的旧流程已废弃）；注入失败从 imported 扣除并在 `PluginImportResult.errors` 给出中文原因 |

**未验证（需实机）**：

- Knot 动态 classpath 注入后，Mixin 的 getResourceAsStream / getClassNode 是否**立即**可见；
- select 之后首次加载的目标类是否真的织入（本机无法在不跑 gradle/不进游戏的情况下验证）；
- 目标类名格式（dotted/slashed）与 isClassLoaded 的实机行为；
- 与其它 mod mixin 共存、多线程类加载时 select 的竞态窗口（已用 synchronized 缩小，但非零）。

## 五、阶段 B：可选自 attach agent（设计，不要求本次落地）

### 5.1 为什么需要 agent

Instrumentation.retransformClasses 是 JVM 里**唯一**能对已加载类重新走 transformer 的入口。
没有它，阶段 A 对已加载目标类无解。

### 5.2 方案骨架

1. **内嵌 agent jar**：构建时把 xtweak-agent.jar 打包进 mod 资源；运行时释放到
   config/xtweak/agent/xtweak-agent.jar。MANIFEST 同时带 Agent-Class（attach 用）
   与 Premain-Class（可选 -javaagent 用）。
2. **自附加（self-attach）**：由于 attach 目标不能是当前 JVM 自身，用 jdk.attach.VirtualMachine：
   - 当前 pid：ProcessHandle.current().pid()；
   - 在同一 mod 里 fork 一个 helper 进程（或直接用另一个 JVM：java -cp ... AttachHelper <pid> <agent.jar>）
     执行 VirtualMachine.attach(pid) → loadAgent(agentJar, args)；
   - agent 的 agentmain 里拿 Instrumentation，转交给游戏侧（agent 与 mod 类加载器不同，
     需要通过 Instrumentation 的 transformer 注册或共享容器交互）。
3. **已加载类重新织入**：
   - 优先让 Mixin 自己走 hot swap：MixinTransformer 构造时 initHotSwapper 在 Option.HOT_SWAP
     开启时创建 HotSwapper（需 agent/Instrumentation 可用），把目标类注册进去后 retransform；
   - 否则自己组合：inst.retransformClasses(targets) + 让 Mixin 的 transformer 重新处理字节，
     再 redefineClasses；
   - **注意 Mixin 0.8.7 的 hot swap 在 Fabric 上默认不可用**（MixinServiceKnot.getTransformers
     返回空、agent 检测不到），需要自己把 Instrumentation 引到 Mixin 侧，或完全自己实现重织入。
4. **schema 变更约束**（本阶段不落地的原因）：
   - JVM redefineClasses 不允许增删方法/字段、不能改签名；
   - mixin 常加方法/字段 → 标准 redefine 会抛 UnsupportedOperationException；
   - 解决办法是 trampoline：把新增成员写进辅助类，再改写已加载类的方法体去调用；
     NeoHotModInjector 的 MixinHotSwap 就是这个思路；Remold 则要求 JetBrains Runtime +
     -XX:+AllowEnhancedClassRedefinition 放宽限制。
5. **mixin 配置层面的重织入**：已加载类要重新应用 mixin，需要
   - 修改 MixinProcessor 的配置集合（不能只加，还要让已 applied 的 mixin 重新走 apply）；
   - 处理 Mixin 的 ClassInfo 缓存 / ClassTracker / 目标类记录（MixinRuntime 用 Unsafe 改
     MixinProcessor、ModLauncher、ClassTracker）；
   - Fabric 没有 NeoForge 的 ModLauncher 插件层，等价能力只能直接在 agent 里操作，
     维护成本随 Fabric 版本升高。
6. **与阶段 A 的关系**：agent 只补"已加载类"与"配置替换"两块；注册/select/校验流程复用阶段 A。
   agent 缺失时阶段 A 照常工作（这是降级基线）。

### 5.3 风险与建议

- Windows 下 PCL2 等启动器可能限制 attach；杀毒软件可能拦截；需要与启动器换 JVM 参数（-javaagent）
  或写 JVM 配置文件，普通玩家门槛高。
- agent 类与游戏类加载器隔离、Instrumentation 传递、退出时释放都要处理；崩溃面显著增大。
- 结论：**做成可选"开发增强包"**（默认关闭，仅开发/高级用户启用），发行主链路依赖阶段 A；
  文档里明确"已经加载的模组类需要重启"这一物理边界。

### 5.4 参考实现（外部）

- MixinRuntime（NeoForge，最接近本方案的实现）：自 attach 内嵌 agent + 运行期注入 mixin 配置 +
  retransform 已加载类；用 Unsafe 改 MixinProcessor / ModLauncher / ClassTracker。
  <https://github.com/yiyuyan/MixinRuntime>
- NeoHotModInjector（NeoForge）：DeferredMixinConfigRegistrationTransformer 延迟注册、
  JVM flag hook、MixinHotSwap trampoline。 <https://github.com/yiyuyan/NeoHotModInjector>
- Remold（Java Agent 热更新 + mixin 重织入文档，开发期工具）：<https://github.com/I-hope1/Remold>
- Fabric 侧 MixinServiceKnot / FabricMixinBootstrap（0.19.5）：classpath 注入后由 Knot 统一提供
  类/资源视图，这是阶段 A 能成立的关键。

## 六、验证记录

- 已静态核对（javap）：本文第二节全部签名；MixinProcessor 字段名与 select 私有方法存在；
  Mixins.addConfiguration(String, IMixinConfigSource) 公开；FabricLauncher 的
  addToClassPath / isClassLoaded / getClassByteArray / getResourceAsStream 公开；
  `IClassTracker` 在 0.8.7 仍存在（`IMixinService.getClassTracker()`），阶段 A 用它判定已加载目标。
- 已编译验证（javac）：plugin/mixin 三个新文件 + 修改后的 HotPluginLoader.java
  在 common/build/classes + mixin/fabric-loader/gson/asm 类路径下编译通过（exit 0）。
- v3 构建：主工程 Gradle 构建 **BUILD SUCCESSFUL**（`:common:compileJava` / `:plugins:seedmap:build` / `:fabric:build`），阶段 A 代码已进入 1.0.5-beta.4 产物。
- 待实机验证：第四节"未验证"清单；重点先测"插件含 mixin + 目标类尚未加载"的真织入，
  再测"目标类已加载 → PARTIAL 且游戏不崩"。

## 七、阶段 B 落地记录（v3.3，1.0.5-beta.4）

### 7.1 组成

| 位置 | 内容 |
|---|---|
| `agent/`（Gradle 子项目） | `XTweakAgent`（agentmain）、`AgentBridge`（宿主↔agent 唯一通信面）、`AgentTransformer`（只处理被点名的 retransform）、`AttachHelper`（短命 attach 子进程） |
| `fabric/build.gradle` | `processResources` 把 `agent.jar` 打进主 jar 的 `xtweak/agent/xtweak-agent.jar` |
| `plugin/mixin/HotMixinAgent.java` | 运行期把内置 agent 释放到 `config/xtweak/agent/`、起 `java -cp ... AttachHelper <pid> <agent-jar>`、反射 `AgentBridge.setTransformer/retransform`、失败翻译成人话 |
| `plugin/mixin/HotMixinSupport.java` | 阶段 A 完成后对已加载目标类逐个 retransform；返回"补上了哪些 / 哪些必须重启" |

### 7.2 为什么必须自 attach

HotSpot 不允许进程 attach 自己（`VirtualMachine.attach(pid)` 会抛
`IOException: Can not attach to current VM`），所以宿主起一个短命子进程，由子进程
`attach` 游戏进程并 `loadAgent`，加载完立刻退出。agent jar 必须带
`Agent-Class` / `Can-Retransform-Classes: true` / `Main-Class`（见 `agent/build.gradle`）。

### 7.3 关键实现细节（都是踩过的坑）

1. **只转换被点名的类**：`AgentTransformer` 注册到 `Instrumentation` 后会收到所有 agent 的
   retransform 请求；用 `AgentBridge.REQUESTED` 集合过滤，避免误改别的 agent 正在处理的类。
2. **Mixin 转换入口**：`IMixinTransformer.transformClassBytes(name, transformedName, bytes)` 在
   `transformedName == null` 时直接返回入参；必须用公开的
   `transformClass(MixinEnvironment, String, byte[])`。
3. **"成功"必须验证字节变化**：转换函数返回原字节引用 = 没织入任何东西；即便
   `retransformClasses` 不抛异常也不能算成功（否则又会出现"显示成功但功能没生效"）。
4. **required 配置的兜底**：Mixin 0.8.7 在 `MixinInfo.readDeclaredTargets` 里对"目标类已加载"分两种：
   required=true → 抛 `MixinTargetAlreadyLoadedException`（整份配置被拒）；required=false → 只记一条
   error 然后继续。阶段 A 遇到 required=true 的失败时，临时把配置的 `required` 字段改成 false 重新
   `select`（其余目标照常 prepare），再交给阶段 B 补织入，最后恢复原值。
5. **"配置已注册"≠"能织入"**：用 `MixinConfig.hasMixinsFor(target)` 判断目标类是否真的准备好了
   mixin。早期只检查"配置在 `processor.configs` 里"，导致 mixin 类加载失败/目标已加载时仍报成功。
6. **JVM 硬限制的翻译**：`UnsupportedOperationException: class redefinition failed: attempted to add a
   method` → "JVM 拒绝重新定义（不能新增方法）……需重启；JBR 可加 `-XX:+AllowEnhancedClassRedefinition`"。
7. **JRE 降级**：若游戏用 JRE 运行（缺 `jdk.attach`），AttachHelper 进程会以非 0 退出/打印
   `NoClassDefFoundError`，`HotMixinAgent.ensure()` 捕获后降级为"需重启"，不影响启动。

### 7.4 验证记录

- 独立 JVM（JDK 21）自 attach + retransform 验证通过：`AttachHelper` 退出码 0，
  `AgentBridge` 由 `AppClassLoader` 载入，`retransform(ArrayList.class)` 返回 null（成功）。
- `agent/build/libs/xtweak-agent.jar` 打进主 jar 资源后，从主 jar 解出再跑同一验证仍通过。
- 游戏内"已加载类"补织入的最终结果取决于 JVM：普通 HotSpot 预计报告"需重启"（日志会写
  `attempted to add a method`）；JBR + 增强重定义才可能成功。

## 八、参考

- sponge-mixin 0.8.7 字节码（本地 jar javap -p -c）
- fabric-loader 0.19.5 字节码（同上）
- MixinRuntime：<https://github.com/yiyuyan/MixinRuntime>
- NeoHotModInjector：<https://github.com/yiyuyan/NeoHotModInjector>
- Remold：<https://github.com/I-hope1/Remold>
- 旧调研：docs/热加载方案调研-Remold与NeoHotModInjector.md
