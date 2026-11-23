package ink.xiuming.xtweak.feature.seedmap;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import ink.xiuming.xtweak.api.PluginContext;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.feature.XtweakLog;












public final class SeedMapPlugin implements XtweakPlugin
{
    public static final String PLUGIN_ID = "xtweak_seedmap";

    





    private static volatile boolean active;

    
    private static volatile boolean listenersRegistered;

    
    private static final Set<Screen> ATTACHED_SCREENS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    
    private static volatile boolean pendingCurrentScreenAttach;

    public static boolean isActive()
    {
        return active;
    }

    @Override
    public void onLoad(PluginContext context) throws Exception
    {
        context.registerFeatureOption(FeatureCategories.Category.LINKAGE, SeedMapConfigs.SEED_MAP);

        
        
        context.declareConditions(SeedMapConfigs.SEED_MAP)
                .requireAnyOf(SeedMapFeature.REQUIRED_MOD_ID)
                .addCheck("需求系统版本", "Windows x64", NativeSeedMap::isSupportedPlatform)
                .addCheck("原生库", "可用", NativeSeedMap::available);

        context.registerClientTick(SeedMapPlugin::onClientTick);
        registerListeners();

        
        
        pendingCurrentScreenAttach = true;

        if (NativeSeedMap.isSupportedPlatform() == false)
        {
            context.warn("原生库只带 Windows x64，种子地图在该平台上不会绘制");
        }
        else if (SeedMapFeature.hasRequiredMod() == false)
        {
            context.warn("未安装 Xaero's World Map（{}），种子地图不会绘制", SeedMapFeature.REQUIRED_MOD_ID);
        }

        
        active = true;
    }

    @Override
    public void onEnable()
    {
        active = true;
    }

    private static void onClientTick(Minecraft minecraft)
    {
        if (active == false)
        {
            return;
        }

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            SeedMapLocate.onWorldUnavailable();

            return;
        }

        if (pendingCurrentScreenAttach)
        {
            pendingCurrentScreenAttach = false;

            if (minecraft.screen != null && isXaeroMapScreen(minecraft.screen.getClass())
                    && attachOverlayEvents(minecraft.screen))
            {
                XtweakLog.info(SeedMapFeature.LOG_TAG, "叠加层", "插件加载时地图界面已打开，已给当前界面补挂覆盖层事件");
            }
        }

        
        SeedMapCommand.ensureSuggestions(minecraft);
        SeedMapFeature.onClientTick(minecraft);
    }

    
    private static void registerListeners()
    {
        if (listenersRegistered)
        {
            return;
        }

        listenersRegistered = true;

        try
        {
            
            ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) ->
            {
                if (screen != null && isXaeroMapScreen(screen.getClass()))
                {
                    attachOverlayEvents(screen);
                }
            });
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "覆盖层", "注册屏幕渲染事件失败（不影响命令与推算）：{}",
                    throwable.toString());
        }

        
        
        pendingCurrentScreenAttach = true;

        try
        {
            ClientSendMessageEvents.ALLOW_COMMAND.register(SeedMapPlugin::allowCommand);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "命令", "注册发送命令事件失败（/xt sml 命令不可用）：{}",
                    throwable.toString());
        }
    }

    
    private static boolean attachOverlayEvents(Screen screen)
    {
        if (screen == null || isXaeroMapScreen(screen.getClass()) == false)
        {
            return false;
        }

        if (ATTACHED_SCREENS.contains(screen))
        {
            return false;
        }

        try
        {
            ScreenEvents.afterRender(screen).register(
                    (renderedScreen, graphics, mouseX, mouseY, tickDelta) ->
                            onScreenAfterRender(renderedScreen, graphics, mouseX, mouseY));
            ATTACHED_SCREENS.add(screen);
            return true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "覆盖层", "给界面 {} 挂渲染事件失败：{}",
                    screen.getClass().getName(), throwable.toString());
            return false;
        }
    }

    private static void onScreenAfterRender(Screen screen, GuiGraphics graphics, int mouseX, int mouseY)
    {
        if (active == false || screen == null || graphics == null)
        {
            return;
        }

        if (isXaeroMapScreen(screen.getClass()) == false)
        {
            return;
        }

        XaeroMapAccess.View view = XaeroMapAccess.view(screen);

        if (view == null)
        {
            return;
        }

        if (XtweakLog.isFirstTime("seedMap.overlay"))
        {
            XtweakLog.info(SeedMapFeature.LOG_TAG, "叠加层",
                    "已挂到 Xaero 地图（camera {},{} / scale {} / screenScale {} ⇒ 每方块 {} GUI 像素）",
                    view.cameraX(), view.cameraZ(), view.scale(), view.screenScale(), view.guiScalePerBlock());
        }

        SeedMapOverlay.render(graphics, mouseX, mouseY, view);
    }

    private static boolean isXaeroMapScreen(Class<?> type)
    {
        Class<?> current = type;
        int guard = 0;

        while (current != null && guard++ < 16)
        {
            if ("xaero.map.gui.GuiMap".equals(current.getName()))
            {
                return true;
            }

            current = current.getSuperclass();
        }

        return false;
    }

    private static boolean allowCommand(String command)
    {
        if (active == false || command == null)
        {
            return true;
        }

        try
        {
            return SeedMapCommand.intercept(command) == false;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "命令", "处理 /xt sml 时出错（命令按原样发送）：{}",
                    throwable.toString());

            return true;
        }
    }

    @Override
    public void onDisable()
    {
        active = false;

        
        
        SeedMapLocate.reset();
        SeedMapOverlay.reset();
        SeedMapEngine.get().release();
    }

    @Override
    public void onUnload()
    {
        
        onDisable();
    }
}
