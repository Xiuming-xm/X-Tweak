package ink.xiuming.xtweak.api;

import java.nio.file.Path;
import java.util.List;

/**
 * 插件运行期管理器接口，由 X-Tweak 内核实现，插件与配置界面只通过 {@link XtweakPlugins} 访问它的静态门面。
 */
public interface PluginRuntime
{
    /** 当前发现的所有插件（含禁用的与失败的），顺序稳定。 */
    List<PluginHandle> handles();

    /** 按 id 查一条记录；不存在返回 null。 */
    PluginHandle handle(String pluginId);

    /**
     * 启用/禁用插件并落盘。
     *
     * @return 状态是否有变化；Fabric 插件的禁用只停回调，彻底停用需重启
     */
    boolean setEnabled(String pluginId, boolean enabled);

    /**
     * 重新扫描热加载目录 {@code config/xtweak/plugins/}。
     *
     * <p>新增 jar 会立即加载；被删除的 jar 会调用 onUnload 并标记为缺失。
     * Fabric 插件（mods/ 目录）不参与热扫描，变动后需重启。</p>
     *
     * @return 本次新加载的插件数量
     */
    int reloadHotPlugins();

    /** 热加载插件目录（不存在时会创建）。 */
    Path pluginsDirectory();

    /** 在系统文件管理器里打开热加载插件目录。 */
    void openPluginsDirectory();

    /** 当前插件列表/状态的 revision；任何变化（加载、卸载、启用、禁用、排序、导入）都会自增。 */
    int revision();

    /**
     * 导入 / 覆盖热加载插件 jar（拖拽进游戏窗口或批量选择文件时使用）。
     *
     * <p>逐个校验路径（普通文件、.jar 后缀、有合法描述符），复制到插件目录；含 mixin 的 jar
     * 会在复制后由扫描阶段尝试运行期注入，注入失败则在插件管理器里标记 FAILED 并列入 errors。
     * 同名且已加载的 jar 会强制重载；最后统一重扫。失败原因进返回值的 errors（短文本）。</p>
     */
    PluginImportResult importPluginJars(List<Path> jars);

    /**
     * 调整插件在插件管理器列表中的顺序并落盘。
     *
     * @param delta -1 上移 / +1 下移（更大步长按相对位移处理，越界时钳到两端）
     * @return 顺序是否发生变化
     */
    boolean movePlugin(String pluginId, int delta);

    /**
     * 插件的独立配置目录：{@code <config>/xtweak/plugins/<id>}。
     *
     * <p>插件配置存在该目录下的 config.json 里，不写进主 xtweak.json；插件系统未初始化时
     * 仍返回按当前配置目录推算的路径。</p>
     */
    Path pluginConfigPath(String pluginId);
}
