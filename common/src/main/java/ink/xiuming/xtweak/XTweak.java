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

        // 截图到剪贴板要用 AWT，Windows 上必须先关掉 headless
        ink.xiuming.xtweak.feature.ScreenshotClipboard.initialize();
    }

    public static void initClient()
    {
        // 主动注册配置界面工厂：
        // 1) 提供的是 "new XTweakConfigGui()" 而不是先前那种 "() -> 最早那个实例"，
        //    避免 malilib 右上角模组切换器跳到本模组时复用到一个状态过期的旧界面实例；
        // 2) 顺带让切换器里显示的名字是 "X-Tweak" 而不是 "xtweak"。
        Registry.CONFIG_SCREEN.registerConfigScreenFactory(
                new ModInfo(Reference.MOD_ID, Reference.MOD_NAME, XTweakConfigGui::new)
        );

        InputEventHandler.getKeybindManager().registerKeybindProvider(new XTweakKeybindProvider());

        // HUD 布局注册表：编辑界面按 id 找元素，配置行只负责打开界面
        ink.xiuming.xtweak.hud.HudElementRegistry.register(
                ink.xiuming.xtweak.feature.EyeStrongholdHudElement.INSTANCE);
        ink.xiuming.xtweak.hud.HudElementRegistry.register(
                ink.xiuming.xtweak.feature.EntityCountHudElement.INSTANCE);

        XTweakConfigs.Generic.OPEN_CONFIG_GUI.getKeybind().setCallback((action, key) ->
        {
            Minecraft.getInstance().setScreen(new XTweakConfigGui());
            return true;
        });
    }
}
