# 热加载方案调研：Remold 与 NeoHotModInjector

> 触发：用户提供两个仓库，问对"插件热加载/开关"是否有帮助。结论写入本文件，供 1.0.5-beta.4 之后决策使用。

## 结论（一句话）

两者都不能直接当作 X-Tweak 的插件运行时加载器：**Remold 是开发期 Java Agent 热更新工具**，**NeoHotModInjector 是 NeoForge 启动器层面的运行期注入模组**；它们反而证实了"纯 fabric mod 无法在游戏内给已加载类新增 mixin"这一边界。X-Tweak 的双通道设计（Fabric 通道带 mixin / 热加载通道不带 mixin）维持不变；Remold 可作为插件**开发期**可选工具写进指南。

## Remold（https://github.com/I-hope1/Remold）

- **定位**：JVM Java Agent（`-javaagent`），监听 `build/classes` 等编译输出，把新字节码原地重定义进运行中的 JVM；支持 Fabric/NeoForge/Mindustry，能重织入 Mixin、热增删 mixin 配置。需要 JetBrains Runtime 且开启 `-XX:+AllowEnhancedClassRedefinition`。
- **适用场景**：模组/插件**开发**闭环——改代码、贴图、mixin 后不重启游戏即可看到效果。
- **不能直接用于插件发行/热加载的原因**：
  1. 需要启动参数和特定 JDK；X-Tweak 不能让普通玩家改 PCL2 启动参数或换 JBR。
  2. 它解决的是"磁盘构建产物 → 已加载类"的重定义，不解决"用户把新 jar 丢进目录 → 发现 → 校验 → 加载 → 注册配置/HUD/回调 → 卸载"这一整套插件生命周期；这些仍由 X-Tweak 的 HotPluginLoader 负责。
  3. 它的 mixin 重织入依赖 Instrumentation 与类加载器权威仲裁（见其 `docs/mixin/01-invariants-and-classloader-authority.md`），是开发工具链能力，不是发行版运行时能力。
- **可采用的用法**：写进《插件开发指南》，作为插件作者的**开发期可选工具**：插件用独立 Gradle 子项目（如 `plugins/seedmap`）构建，配合 Remold 做类热更，避免每次改代码都重启客户端；发行物仍走两个正常通道。

## NeoHotModInjector（https://github.com/yiyuyan/NeoHotModInjector）

- **定位**：NeoForge 侧"运行期注入模组"的模组（`cn.ksmcbrigade.nhmj`）。核心手段包括：ModLauncher 层 transformer、JVM flag hook 原生 dll（`JVMFlagHook.dll`）、`DeferredMixinConfigRegistrationTransformer`（延迟注册 mixin 配置）、`MixinHotSwap`（对"加方法/加字段"的 schema 变更用辅助 trampoline 类重写已加载类，使其满足 HotSpot 的 `redefineClasses` 约束）。
- **结论**：即便在 NeoForge 上，运行期加入"带 mixin 的模组"也需要启动器级侵入（JVM 参数钩子 + 原生库 + 字节码改写）；Fabric 没有等价 ModLauncher 插件层，照搬代价更高、稳定性风险更大。
- **可借鉴的点**：① 延迟注册 mixin 配置，赶在目标类加载之前；② 目标类已加载后必须重新织入（reweave）而非简单追加。两者都要求 agent 权限；X-Tweak 是普通客户端 mod，不能自带 agent。
- **不采用的原因**：引入 agent/原生库会显著提高安装门槛与崩溃面，且当前目标是"游戏内添加插件"，不需要改原版行为的热加载即可覆盖大量功能插件。

## 对"插件热加载开关"的启示

| 插件类型 | 热加载通道能做到 | 需要什么 |
|---|---|---|
| 配置/HUD/tick/事件回调类 | 丢 jar → 重新扫描 → 立即生效；禁用只停回调 | 已有（HotPluginLoader + 插件管理器） |
| 需要 mixin 改原版行为 | 不能运行期加入；只能放 mods/ 重启 | Fabric 通道（已有的 seedmap 插件） |
| 需要"运行期彻底卸载 mixin" | 纯 mod 内做不到（mixin 注入不可安全撤销） | 可选 javaagent（未来"开发增强包"） |

建议路线：1.0.5-beta.4 维持双通道；后续视反馈再加**可选**的 `-javaagent` 开发增强（Remold 式），发行主链路不依赖它。

## 参考

- Remold：https://github.com/I-hope1/Remold （Java Agent 热更新，Apache-2.0）
- NeoHotModInjector：https://github.com/yiyuyan/NeoHotModInjector （NeoForge 运行期注入）
