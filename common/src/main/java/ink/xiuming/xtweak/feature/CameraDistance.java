package ink.xiuming.xtweak.feature;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/**
 * 人称相机修改 —— 第三人称相机无视方块碰撞，保持固定距离。
 * 按住滚轮调整热键滚动滚轮，可以临时拉近/拉远。
 */
public final class CameraDistance
{
    private static double scrollDistance = -1.0D;

    private CameraDistance()
    {
    }

    /** 当前希望使用的第三人称距离（格）；无效时返回 -1。 */
    public static double currentDistance()
    {
        if (scrollDistance >= 0.0D)
        {
            return scrollDistance;
        }

        return ink.xiuming.xtweak.config.PersonalConfig.CameraDistance.DISTANCE.getDoubleValue();
    }

    public static void setScrollDistance(double distance)
    {
        scrollDistance = Math.max(0.0D, Math.min(1024.0D, distance));
    }

    public static void reset()
    {
        scrollDistance = -1.0D;
    }

    public static boolean hasScrollDistance()
    {
        return scrollDistance >= 0.0D;
    }

    /**
     * 滚轮调整：必须开启功能与「滚轮调整距离」，并且按住该配置的热键。
     * 返回 true 表示本次滚轮已被相机距离消费。
     */
    public static boolean onScroll(double scrollDelta)
    {
        if (ink.xiuming.xtweak.config.XTweakConfigs.Features.CAMERA_DISTANCE.getBooleanValue() == false)
        {
            return false;
        }

        if (ink.xiuming.xtweak.config.PersonalConfig.CameraDistance.SCROLL.getBooleanValue() == false
                || ink.xiuming.xtweak.config.PersonalConfig.CameraDistance.SCROLL_HOTKEY
                        .getKeybind().isKeybindHeld() == false)
        {
            return false;
        }

        final Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.screen != null
                || isThirdPerson() == false)
        {
            return false;
        }

        final double step = ink.xiuming.xtweak.config.PersonalConfig.CameraDistance.SCROLL_STEP.getDoubleValue();
        final double base = hasScrollDistance() ? scrollDistance
                : ink.xiuming.xtweak.config.PersonalConfig.CameraDistance.DISTANCE.getDoubleValue();

        setScrollDistance(base + (scrollDelta > 0.0D ? -step : step));
        return true;
    }

    public static boolean isThirdPerson()
    {
        final Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.options == null)
        {
            return false;
        }

        final CameraType configured = minecraft.options.getCameraType();

        // 选项层先判一次，避免第一人称下按住热键滚轮仍然改到第三人称距离。
        if (configured == null || configured.isFirstPerson())
        {
            return false;
        }

        // 再以实际渲染相机的类型兜底：F5 切换那一瞬间选项和相机可能不同步，
        // 此时宁可这次滚轮不生效，也不要写进一个之后才生效的怪异距离。
        if (minecraft.gameRenderer != null)
        {
            final Camera camera = minecraft.gameRenderer.getMainCamera();

            if (camera != null && camera.isInitialized() && camera.isDetached() == false)
            {
                return false;
            }
        }

        return true;
    }
}
