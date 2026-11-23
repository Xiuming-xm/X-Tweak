package ink.xiuming.xtweak.api;

import java.util.function.BooleanSupplier;















public interface PluginConditions
{
    
    PluginConditions requireMods(String... modIds);

    
    PluginConditions requireAnyOf(String... modIds);

    
    PluginConditions requireModVersion(String modId, String minVersion);

    
    PluginConditions conflictWithMods(String... modIds);

    
    PluginConditions requireGameVersion(String minVersion, String display);

    
    PluginConditions addCheck(String label, String display, BooleanSupplier satisfied);
}
