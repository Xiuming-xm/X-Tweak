package ink.xiuming.xtweak.api;

import java.nio.file.Path;
import java.util.List;

/**
 * 插件系统的静态门面：插件、配置界面、其他模组都从这里访问插件系统。
 *
 * <p>API 版本为 {@link #API_VERSION}。插件应声明 {@code apiVersion}，
 * X-Tweak 只加载 {@code apiVersion <= API_VERSION} 的插件。</p>
 */
public final class XtweakPlugins
{
    /** 当前插件 API 版本。加方法 = +1；改已有方法语义 = +1。 */
    public static final int API_VERSION = 4;

    /** 插件入口点键名（Fabric 模组插件用）。 */
    public static final String ENTRYPOINT_KEY = "xtweak:plugin";

    /** 热加载插件描述文件名（jar 根目录）。 */
    public static final String DESCRIPTOR_FILE = "xtweak-plugin.json";

    private static volatile PluginRuntime runtime;

    private XtweakPlugins()
    {
    }

    /** 由 X-Tweak 内核在启动时绑定；插件不要调用。 */
    public static void bind(PluginRuntime pluginRuntime)
    {
        runtime = pluginRuntime;
    }

    /** 插件系统是否已就绪。 */
    public static boolean isReady()
    {
        return runtime != null;
    }

    private static PluginRuntime runtime()
    {
        PluginRuntime current = runtime;
        if (current == null)
        {
            throw new IllegalStateException("X-Tweak 插件系统尚未初始化");
        }
        return current;
    }

    /** 所有已发现插件（含禁用/失败）。 */
    public static List<PluginHandle> handles()
    {
        return runtime == null ? List.of() : runtime.handles();
    }

    /** 按 id 查插件记录；不存在返回 null。 */
    public static PluginHandle handle(String pluginId)
    {
        if (pluginId == null || runtime == null)
        {
            return null;
        }
        return runtime.handle(pluginId);
    }

    /** 插件是否处于"已加载并启用"状态。 */
    public static boolean isLoaded(String pluginId)
    {
        PluginHandle handle = handle(pluginId);
        return handle != null && handle.state() == PluginState.LOADED && handle.enabled();
    }

    /** 启用/禁用插件并落盘。 */
    public static boolean setEnabled(String pluginId, boolean enabled)
    {
        return runtime != null && runtime.setEnabled(pluginId, enabled);
    }

    /** 重新扫描热加载插件目录，返回新加载数量。 */
    public static int reloadHotPlugins()
    {
        return runtime == null ? 0 : runtime.reloadHotPlugins();
    }

    /** 热加载插件目录。 */
    public static Path pluginsDirectory()
    {
        return runtime().pluginsDirectory();
    }

    /** 打开热加载插件目录。 */
    public static void openPluginsDirectory()
    {
        runtime().openPluginsDirectory();
    }

    /** 当前插件列表/状态 revision；界面轮询它判断是否要刷新列表。 */
    public static int revision()
    {
        return runtime == null ? 0 : runtime.revision();
    }

    /** 导入 / 覆盖热加载插件 jar（拖拽进游戏窗口）。 */
    public static PluginImportResult importPluginJars(List<Path> jars)
    {
        if (runtime == null)
        {
            return new PluginImportResult(0, jars == null ? 0 : jars.size(), List.of("插件系统尚未初始化"));
        }

        return runtime.importPluginJars(jars);
    }

    /** 调整插件顺序（-1 上移 / +1 下移）；插件系统未就绪时返回 false。 */
    public static boolean movePlugin(String pluginId, int delta)
    {
        return runtime != null && runtime.movePlugin(pluginId, delta);
    }

    /**
     * 插件的独立配置目录（{@code <config>/xtweak/plugins/<id>}）。
     *
     * <p>插件配置存在该目录的 config.json 里，不再写进主 xtweak.json；插件系统未就绪时返回 null。</p>
     */
    public static Path pluginConfigPath(String pluginId)
    {
        return runtime == null ? null : runtime.pluginConfigPath(pluginId);
    }
}
