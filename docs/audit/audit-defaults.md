# X-Tweak 默认值审计：首次安装不改配置是否等于原版

范围：`common/src/main/java/ink/xiuming/xtweak/config/PersonalConfig.java`（254 项）、`XTweakConfigs.java`（173 项）、
plugins 与附属配置（AreaFillConfig 11 / PbSharedConfig 8 / ContainerFillConfig 4 / SeedMapConfigs 12 /
ParticleNetworkConfigs 10 / CrashGuard 2 / BookCenter 1 / ThresholdMining 1 = 49 项），合计 **476 项**。
方法：静态解析所有 `new Config*` 构造的默认值，逐个追踪消费点；**未构建、未运行**。
行号均相对仓库根 `F:\X-Series\X-Tweak\main-1.21.11`。

## A. 必须默认关闭但目前是开的

| # | 配置键 | 文件:行 | 当前默认 | 影响（内容/行为/性能） | 建议改为 false 的理由 |
|---|--------|---------|----------|------------------------|----------------------|
| A1 | `itemInstancing` | common/src/main/java/ink/xiuming/xtweak/config/XTweakConfigs.java:822-824 | **true** | 默认启用内置 GPU 物品实例化渲染管线：`ItemInstancingBridge.onClientTick()` 每 tick 把 `ItemInstancing.CONFIG.enabled` 写成该值（fabric/src/main/java/ink/xiuming/xtweak/fabric/compat/ItemInstancingBridge.java:46,49-53，调用点 fabric/src/main/java/ink/xiuming/xtweak/fabric/XTweakFabric.java:31,39）；内置实现默认也是开（fabric/src/main/java/first/iteminstancing/ItemInstancing.java:52），并把掉落物渲染整条管线改走自定义 batch（ItemInstancingBridge.java:61，因 dropStyle 默认 false → `optimizeDroppedItems=true`）。属于「改渲染 + 换渲染路径」，性能可能升也可能降，不满足「首次安装=原版」。 | 首次安装不应更换物品/掉落物渲染管线；测试性渲染优化必须显式开启（且它无默认热键，用户很难发现已被打开）。 |
| A2 | `itemInstancingSkipVisibilityChecks` | common/src/main/java/ink/xiuming/xtweak/config/PersonalConfig.java:2265-2267 | **true** | 实例化渲染跳过可见性检查：`ItemInstancingBridge.java:63-64` 写入 `skipVisibilityChecks`，渲染端据此复用旧帧/跳过剔除（fabric/src/main/java/first/iteminstancing/client/ItemBatchRenderer.java:142,144-153,197）→ 改变剔除与可见性判定，可能出现原版会刷新/剔除的物品不被更新。属「渲染剔除变化」。 | 可见性检查被跳过会带来画面正确性风险，且与「不改渲染」硬约束冲突；应默认 false（不确定时保持原版剔除）。 |
| A3 | `itemInstancingCacheUpdateBudgetMs` | common/src/main/java/ink/xiuming/xtweak/config/PersonalConfig.java:2269-2271 | **2.0** | 每帧给实例化缓存更新的时间片（ItemBatchRenderer.java:193），默认 2ms 是「主动占用主线程每帧预算」的性能参数；仅在 A1 开启时生效，但 A1 默认开 → 首次安装即生效。 | 建议默认 0 / 随 A1 关闭；避免在用户不知情时每帧预留渲染时间。 |

> 说明：A 的影响全部落在 `itemInstancing` 这一默认开启的功能链条上；其余 91 项默认 true 均未发现「不改配置即生效」的代码路径。

## B. 默认开且确实安全（含触发条件）

1. `logLevel`（XTweakConfigs.java:507-510，true）：纯本地日志。该布尔本身无代码消费（`Features.LOG_LEVEL` 零命中），实际级别由 `PersonalConfig.Debug.LOG_LEVEL=NORMAL`（PersonalConfig.java:1982-1986）决定，读取处 XtweakLog.java:107-148 只写游戏日志文件，WARN/ERROR 恒输出。不影响画面/行为/发包。
2. `editModeAllMalilib`（XTweakConfigs.java:466-469，true）：仅 `CrossModEdit.enabled()`（options/CrossModEdit.java:66）在**本模组配置 GUI** 中使用；触发条件：用户主动打开配置 GUI。无游戏内、HUD、渲染副作用。
3. `highlightStyle`（XTweakConfigs.java:590-593，true）：只决定本模组自带高亮渲染器的颜色（feature/highlight/HighlightStyles.java:48-58；调用方 AreaFillRenderer.java:106、ContainerFillHighlight.java:128、SleepMonsterHighlight.java:309、PbHighlightRenderer.java:82）。触发条件：对应功能（areaFill/containerFill/pistonForceBreak/sleepMonsterHighlight，主开关默认 false，如 XTweakConfigs.java:441、585）开启后才绘制。不改变原版方块描边。
4. `overlayModify`（XTweakConfigs.java:610-614，true）：只是子项主开关，三个子项 `embeddedBlockOverlay`/`fireOverlay`/`pumpkinOverlay` 默认 false（XTweakConfigs.java:596,601,606）；唯一行为路径 `OverlayModify.fireEnabled()`（feature/display/OverlayModify.java:28-31）要求子项开，mixin 侧仅 mixin/FireOverlayMixin.java:22 调用 → 默认无任何效果。
5. `globalItemSupply`（XTweakConfigs.java:728-732，true）：`SupplySettings.globalEnabled()`（feature/SupplySettings.java:12-15）仅被默认关闭功能的取物逻辑调用（FarmAutomationController.java:334、AreaFillTask.java:743、PreciseSlabBreaking.java:316、PbBreakSession.java:2940、ShulkerExtraction.java:113,297,323）。触发条件：开启上述功能后才读背包补给。
6. `searchBackpack`（XTweakConfigs.java:708-711，true）：`SupplySettings.backpackEnabled()`（feature/SupplySettings.java:17-20，且要求 globalItemSupply 开）同上，无主动行为。
7. `itemScrollerCreativeCompat`（XTweakConfigs.java:616-625，true）：需安装 ItemScroller + 用户按下其「丢弃同类」键 + 在创造模式背包内才生效（feature/ItemScrollerCreativeCompat.java:43-60,57）。纯按键触发。
8. `malilibTweaks`（XTweakConfigs.java:831-834，true）及其 5 个子项 `malilibSmoothScrollEnabled`/`malilibDragScroll`/`malilibScrollMemory`/`malilibSearchEnhance`/`malilibConfigFavorites`（PersonalConfig.java:289,299,304,309,314，均 true）：只改 malilib 列表控件（MalilibSmoothScroll.java:29-33、MalilibDragScroll.java:24-29、MalilibScrollMemoryFeature.java:41、ConfigFavorites.java:44、XTweakWidgetListConfigOptions.java:29,85、CrossModListMixin.java:95）。触发条件：打开 malilib 风格 GUI（本模组或其它 malilib 模组）；**原版没有该界面**，不影响世界渲染/HUD/游戏行为。若 Lead 以最严口径把「GUI 交互」也算改原版，可把这 6 项移入 A。
9. 默认按键（不绑功能开关，仅按键时触发）：`openConfigGui = X,T`（XTweakConfigs.java:37-41）、`editMode = F7`（XTweakConfigs.java:471-474）；`hudEditReset/Undo/ToggleGrid/Guides/Vanilla/SnapOff = R / Ctrl+Z / G / L / V / Alt` 仅 GUI 上下文（XTweakConfigs.java:66-94）。全部 73 个 `ConfigBooleanHotkeyedWithSettings` 与 30 个 `ConfigBooleanHotkeyed` 的默认热键均为空（PersonalConfig 中非空默认键 0 个）。X/T/F7 非原版绑定键，不劫持原版操作；但建议 `X,T` 默认留空，避免连按 X→T 误开配置界面。

## C. 默认值正确（原本关闭/无副作用）的汇总与抽样

- 布尔项共 **273**：默认 false **182**，默认 true **91**。
- 91 项默认 true 的归属：A 实际生效 **2** 项；B 安全/被主开关挡住 **21** 项；其余 **68** 项虽默认 true，但属于默认 false 主开关的子项，首次安装无任何副作用（如 `entityRenderOcclusion`=true 但 `entityRenderOptimization`=false：PersonalConfig.java:1720 / XTweakConfigs.java:779；`clientNoFall*` 但 `noFallDamage`=false：PersonalConfig.java:1031,1036 / XTweakConfigs.java:318；`specialMovement*` 但 `specialMovement`=false：XTweakConfigs.java:807；`stackedBars*` 但 `stackedBars`=false：XTweakConfigs.java:283；Farm/飞行/穿墙/自动攻击等同类项均如此）。
- 非布尔参数 **203** 项（倍率、速度、预算、HUD 布局、颜色等）全部挂在默认关闭的功能开关下，首次安装不生效。
- 关键性能/行为开关抽样（默认均 false，正确）：`multiDirectional` XTweakConfigs.java:118；`blockEntityCulling` XTweakConfigs.java:400；`entityRenderOptimization` XTweakConfigs.java:779；`asyncParticles` XTweakConfigs.java:782；`threadTweak` XTweakConfigs.java:792；`performanceHud` XTweakConfigs.java:803；`entityStacking` XTweakConfigs.java:129；`areaFill` XTweakConfigs.java:441；`pistonForceBreak` XTweakConfigs.java:585；`seedMap` plugins/seedmap/src/main/java/ink/xiuming/xtweak/feature/seedmap/SeedMapConfigs.java:99；`particleNetwork` plugins/particlenetwork/src/main/java/ink/xiuming/xtweak/feature/particlenetwork/ParticleNetworkConfigs.java:65；`crashGuard` common/src/main/java/ink/xiuming/xtweak/feature/fix/CrashGuard.java:35。
- 结论：除 A1-A3（同一功能链条）外，首次安装、不改配置时未发现会改变内容/行为/HUD/渲染/游戏交互或带来可感知性能下降的默认值；其余默认 true 项要么只在本模组/malilib GUI 内、要么被默认关闭的主开关挡住。
