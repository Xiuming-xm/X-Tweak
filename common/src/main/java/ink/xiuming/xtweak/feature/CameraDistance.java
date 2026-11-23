package ink.xiuming.xtweak.feature;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;





public final class CameraDistance
{
    private static double scrollDistance = -1.0D;

    private CameraDistance()
    {
    }

    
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

        
        if (configured == null || configured.isFirstPerson())
        {
            return false;
        }

        
        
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
