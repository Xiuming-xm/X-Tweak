package ink.xiuming.xtweak;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import net.minecraft.client.Minecraft;

public class XTweak
{
    public static void init()
    {
        ConfigManager.getInstance().registerConfigHandler(Reference.MOD_ID, new XTweakConfigHandler());

        ink.xiuming.xtweak.feature.ScreenshotClipboard.initialize();
    }

    public static void initClient()
    {
        Registry.CONFIG_SCREEN.registerConfigScreenFactory(
                new ModInfo(Reference.MOD_ID, Reference.MOD_NAME, XTweakConfigGui::new)
        );

        InputEventHandler.getKeybindManager().registerKeybindProvider(new XTweakKeybindProvider());

        ink.xiuming.xtweak.hud.HudElementRegistry.register(
                ink.xiuming.xtweak.feature.EyeStrongholdHudElement.INSTANCE);
        ink.xiuming.xtweak.hud.HudElementRegistry.register(
                ink.xiuming.xtweak.feature.EntityCountHudElement.INSTANCE);
        ink.xiuming.xtweak.hud.HudElementRegistry.register(
                ink.xiuming.xtweak.feature.BookshelfPreviewHudElement.INSTANCE);
        ink.xiuming.xtweak.hud.HudElementRegistry.register(
                ink.xiuming.xtweak.feature.PerformanceHudElement.INSTANCE);

        XTweakConfigs.Generic.OPEN_CONFIG_GUI.getKeybind().setCallback((action, key) ->
        {
            if (ink.xiuming.xtweak.DisclaimerGate.isAccepted() == false)
            {
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new ink.xiuming.xtweak.gui.FirstRunDisclaimerScreen(minecraft.screen));
                return true;
            }

            Minecraft.getInstance().setScreen(new XTweakConfigGui());
            return true;
        });

        XTweakConfigs.Features.EDIT_MODE.getKeybind().setCallback((action, key) ->
        {
            final Minecraft minecraft = Minecraft.getInstance();

            if (minecraft.screen instanceof XTweakConfigGui gui)
            {
                if (gui.isCapturingHotkey())
                {
                    return false;
                }

                gui.toggleEditMode();
            }
            else if (minecraft.screen == null)
            {
                ink.xiuming.xtweak.options.ConfigUiLayout.startEditMode();
                minecraft.setScreen(new XTweakConfigGui());
            }

            return true;
        });

        // 插件内核：扫描 / 加载插件、绑定插件配置项。必须在配置界面创建与热键回调之前完成。
        ink.xiuming.xtweak.plugin.PluginManager.initialize();

        XTweakConfigs.Generic.OPEN_PLUGIN_MANAGER.getKeybind().setCallback((action, key) ->
        {
            if (ink.xiuming.xtweak.DisclaimerGate.isAccepted() == false)
            {
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new ink.xiuming.xtweak.gui.FirstRunDisclaimerScreen(minecraft.screen));
                return true;
            }

            Minecraft.getInstance().setScreen(new ink.xiuming.xtweak.gui.PluginManagerScreen(null));
            return true;
        });
    }
}
