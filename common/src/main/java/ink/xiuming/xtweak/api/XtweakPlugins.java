package ink.xiuming.xtweak.api;

import java.nio.file.Path;
import java.util.List;







public final class XtweakPlugins
{
    
    public static final int API_VERSION = 4;

    
    public static final String ENTRYPOINT_KEY = "xtweak:plugin";

    
    public static final String DESCRIPTOR_FILE = "xtweak-plugin.json";

    private static volatile PluginRuntime runtime;

    private XtweakPlugins()
    {
    }

    
    public static void bind(PluginRuntime pluginRuntime)
    {
        runtime = pluginRuntime;
    }

    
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

    
    public static List<PluginHandle> handles()
    {
        return runtime == null ? List.of() : runtime.handles();
    }

    
    public static PluginHandle handle(String pluginId)
    {
        if (pluginId == null || runtime == null)
        {
            return null;
        }
        return runtime.handle(pluginId);
    }

    
    public static boolean isLoaded(String pluginId)
    {
        PluginHandle handle = handle(pluginId);
        return handle != null && handle.state() == PluginState.LOADED && handle.enabled();
    }

    
    public static boolean setEnabled(String pluginId, boolean enabled)
    {
        return runtime != null && runtime.setEnabled(pluginId, enabled);
    }

    
    public static int reloadHotPlugins()
    {
        return runtime == null ? 0 : runtime.reloadHotPlugins();
    }

    
    public static Path pluginsDirectory()
    {
        return runtime().pluginsDirectory();
    }

    
    public static void openPluginsDirectory()
    {
        runtime().openPluginsDirectory();
    }

    
    public static int revision()
    {
        return runtime == null ? 0 : runtime.revision();
    }

    
    public static PluginImportResult importPluginJars(List<Path> jars)
    {
        if (runtime == null)
        {
            return new PluginImportResult(0, jars == null ? 0 : jars.size(), List.of("插件系统尚未初始化"));
        }

        return runtime.importPluginJars(jars);
    }

    
    public static boolean movePlugin(String pluginId, int delta)
    {
        return runtime != null && runtime.movePlugin(pluginId, delta);
    }

    




    public static Path pluginConfigPath(String pluginId)
    {
        return runtime == null ? null : runtime.pluginConfigPath(pluginId);
    }
}
