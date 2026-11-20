package ink.xiuming.xtweak.api;

/**
 * 插件的加载来源。
 *
 * <p>FABRIC_MOD：插件是普通 Fabric 模组，jar 放在 mods/ 目录，由 Fabric Loader 负责类加载，
 * 因此可以携带自己的 mixin 与资源；需要重启游戏才能加入/移除。</p>
 *
 * <p>HOT_FOLDER：插件放在 config/xtweak/plugins/ 目录，由 X-Tweak 自己的类加载器在运行期加载；
 * 带 mixin 的 jar 会先尝试运行期注入（已加载的目标类本次会话不会生效，需重启）。
 * 可在游戏内"重新扫描"后立即生效，无需重启。</p>
 */
public enum PluginSource
{
    /** 普通 Fabric 模组（mods/ 目录，支持 mixin，需要重启）。 */
    FABRIC_MOD,

    /** 热加载插件（config/xtweak/plugins/ 目录，可在线扫描；mixin 依赖运行期注入，已加载目标类本次会话不生效）。 */
    HOT_FOLDER
}
