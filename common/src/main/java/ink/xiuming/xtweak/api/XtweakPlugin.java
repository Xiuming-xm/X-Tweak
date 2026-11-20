package ink.xiuming.xtweak.api;

/**
 * 插件主类接口。
 *
 * <p>热加载插件：在 {@code xtweak-plugin.json} 的 {@code main} 里写实现类全名，类必须有无参构造。<br>
 * Fabric 模组插件：在 {@code fabric.mod.json} 里声明入口点
 * {@code "entrypoints": {"xtweak:plugin": ["包名.主类"]}}。</p>
 *
 * <p>生命周期：onLoad（注册）→ onEnable（可选）→ [运行期] → onDisable → onUnload。
 * 插件被禁用时只调用 onDisable（回调停止）；彻底卸载需要重启游戏。</p>
 */
public interface XtweakPlugin
{
    /**
     * 加载：注册配置项 / HUD / tick 回调。
     *
     * <p>此时不要访问世界、实体或渲染资源；抛异常会被记为插件加载失败，并回滚本次注册。</p>
     */
    void onLoad(PluginContext context) throws Exception;

    /** 启用：插件被用户重新启用后调用（首次加载时 onLoad 之后也会调用一次）。 */
    default void onEnable()
    {
    }

    /** 禁用：插件被用户禁用时调用；实现里应停止一切外部副作用。 */
    default void onDisable()
    {
    }

    /** 卸载：仅当插件被移出热加载目录、且当前会话不再使用时调用。 */
    default void onUnload()
    {
    }
}
