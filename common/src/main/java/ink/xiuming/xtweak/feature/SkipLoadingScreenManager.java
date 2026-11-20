package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

public final class SkipLoadingScreenManager
{
    private static final Identifier CAPTURED_FRAME_ID =
            Identifier.fromNamespaceAndPath("xtweak", "captured_frame");

    private static boolean initialJoin = true;

    private SkipLoadingScreenManager()
    {
    }


    public static boolean shouldSkipResourcePackOverlay()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.RESOURCE_PACK.getBooleanValue();
    }

    public static boolean shouldSilenceLoadingBar()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.SILENT_BAR.getBooleanValue();
    }


    private static final long OVERLAY_RENDER_TTL_MS = 250L;

    private static long overlayRenderStartedAt;

    public static void beginLoadingOverlayRender()
    {
        overlayRenderStartedAt = System.currentTimeMillis();
    }

    public static void endLoadingOverlayRender()
    {
        overlayRenderStartedAt = 0L;
    }

    public static boolean isSilencingOverlayDraw()
    {
        return overlayRenderStartedAt != 0L
                && System.currentTimeMillis() - overlayRenderStartedAt < OVERLAY_RENDER_TTL_MS
                && shouldSilenceLoadingBar();
    }

    public static boolean shouldDetachLoadingOverlay()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.CLICKABLE.getBooleanValue();
    }

    public static boolean shouldHideWorldLoadingScreen()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.WORLD_SWITCH.getBooleanValue();
    }

    public static boolean shouldHideReconfigScreen()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.RECONFIG.getBooleanValue();
    }

    public static boolean shouldHideTitleScreenFade()
    {
        return shouldHideReconfigScreen();
    }

    public static boolean isFrameCaptureEnabled()
    {
        return shouldHideReconfigScreen();
    }


    public static boolean isInitialJoin()
    {
        return initialJoin;
    }

    public static void onLevelLoadingScreenClosed()
    {
        if (XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue())
        {
            initialJoin = false;
        }
    }

    public static void onDisconnect()
    {
        initialJoin = true;
        clearCapturedTexture();
    }


    public static void captureLastFrame()
    {
        if (isFrameCaptureEnabled() == false)
        {
            return;
        }

        final Minecraft client = Minecraft.getInstance();

        try
        {
            Screenshot.takeScreenshot(client.getMainRenderTarget(), nativeImage ->
                    client.getTextureManager().register(CAPTURED_FRAME_ID, new DynamicTexture(null, nativeImage)));
        }
        catch (Exception e)
        {
            XtweakLog.warn("强制关闭加载屏幕", "抓取上一帧画面", "截图失败，重配置界面将回退为原版背景（功能其余部分照常）", e);
        }
    }

    public static void clearCapturedTexture()
    {
        try
        {
            Minecraft.getInstance().getTextureManager().release(CAPTURED_FRAME_ID);
        }
        catch (Exception e)
        {
            XtweakLog.warn("强制关闭加载屏幕", "释放截图纹理", "释放桥接界面用的截图纹理失败（断开连接时调用）", e);
        }
    }

    public static Identifier getCapturedFrameId()
    {
        return CAPTURED_FRAME_ID;
    }
}
