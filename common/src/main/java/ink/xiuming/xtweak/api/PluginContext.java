package ink.xiuming.xtweak.api;

import java.nio.file.Path;
import java.util.function.Consumer;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.hud.HudElement;
import net.minecraft.client.Minecraft;














public interface PluginContext
{
    
    PluginDescriptor descriptor();

    
    String id();

    
    boolean isEnabled();

    









    <T extends IConfigBase> T registerFeatureOption(FeatureCategories.Category category, T option);

    








    PluginConditions declareConditions(IConfigBase option);

    
    void registerHudElement(HudElement element);

    
    void registerClientTick(Consumer<Minecraft> task);

    
    void registerClientTickEnd(Runnable task);

    







    void registerConfigBackground(ConfigBackgroundRenderer renderer);

    void info(String message, Object... args);

    void warn(String message, Object... args);

    void error(String message, Object... args);

    void error(String message, Throwable throwable, Object... args);

    
    Path gameDirectory();

    
    Path configDirectory();
}
