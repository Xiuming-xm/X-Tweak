package ink.xiuming.xtweak.api;

/**
 * 插件管理器（游戏内界面）看到的一条插件记录：元数据 + 运行期状态快照。
 *
 * <p>该对象不可变；状态变化后由 {@link XtweakPlugins#handles()} 返回新的快照。</p>
 */
public record PluginHandle(
        PluginDescriptor descriptor,
        PluginSource source,
        PluginState state,
        boolean enabled,
        String error,
        String jarName,
        boolean hotLoadable,
        boolean needsRestart)
{
    public String id()
    {
        return this.descriptor.id();
    }

    public String displayName()
    {
        String name = this.descriptor.name();
        return name == null || name.isBlank() ? this.descriptor.id() : name;
    }

    public boolean hasError()
    {
        return this.error != null && this.error.isBlank() == false;
    }
}
