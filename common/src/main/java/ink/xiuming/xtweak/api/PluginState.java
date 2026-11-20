package ink.xiuming.xtweak.api;

/**
 * 插件在运行期的状态。GUI 与日志都按这个枚举显示。
 */
public enum PluginState
{
    /** 已发现但没有加载（被用户禁用，或缺少前置）。 */
    DISCOVERED,

    /** 已成功加载并执行过 onLoad。 */
    LOADED,

    /** 用户禁用；已执行 onDisable，注册的回调已停止。 */
    DISABLED,

    /** 加载或运行期失败；只在日志与插件管理器里报一次。 */
    FAILED,

    /** API 版本 / 游戏版本 / X-Tweak 版本不满足要求。 */
    INCOMPATIBLE
}
