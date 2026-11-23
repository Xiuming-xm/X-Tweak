package ink.xiuming.xtweak.plugin;

import java.nio.file.Path;

import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.api.PluginSource;
import ink.xiuming.xtweak.api.XtweakPlugin;







record PluginCandidate(
        PluginDescriptor descriptor,
        PluginSource source,
        Path jarPath,
        String error,
        EntrypointContainer<XtweakPlugin> entrypoint)
{
    
    boolean valid()
    {
        return this.error == null;
    }
}
