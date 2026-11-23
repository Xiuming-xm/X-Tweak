package ink.xiuming.xtweak.api;

import java.nio.file.Path;
import java.util.List;




public interface PluginRuntime
{
    
    List<PluginHandle> handles();

    
    PluginHandle handle(String pluginId);

    




    boolean setEnabled(String pluginId, boolean enabled);

    







    int reloadHotPlugins();

    
    Path pluginsDirectory();

    
    void openPluginsDirectory();

    
    int revision();

    






    PluginImportResult importPluginJars(List<Path> jars);

    





    boolean movePlugin(String pluginId, int delta);

    





    Path pluginConfigPath(String pluginId);
}
