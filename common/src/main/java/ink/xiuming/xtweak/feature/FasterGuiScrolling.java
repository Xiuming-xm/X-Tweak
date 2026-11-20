package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;

public final class FasterGuiScrolling
{
    private static final long WHEEL_EVENT_WINDOW_NANOS = 5_000_000L;

    private static volatile long lastScaledWheelNanos;

    private FasterGuiScrolling()
    {
    }

    public static int getMultiplier()
    {
        if (isWheelDeltaAlreadyScaled())
        {
            return 1;
        }

        return getMalilibMultiplier();
    }

    public static int getMalilibMultiplier()
    {
        if (XTweakConfigs.Features.FAST_SCROLLING.getBooleanValue() == false)
        {
            return 1;
        }

        var hotkey = PersonalConfig.FasterGuiScrolling.HOTKEY.getKeybind();

        if (hotkey.getKeys().isEmpty() == false && hotkey.isKeybindHeld() == false)
        {
            return 1;
        }

        return Math.max(1, PersonalConfig.FasterGuiScrolling.MULTIPLIER.getIntegerValue());
    }

    public static double scaleWheelDelta(double delta)
    {
        if (delta == 0.0D)
        {
            return delta;
        }

        int multiplier = getMalilibMultiplier();

        if (multiplier <= 1)
        {
            return delta;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.screen == null)
        {
            return delta;
        }

        lastScaledWheelNanos = System.nanoTime();

        return delta * multiplier;
    }

    private static boolean isWheelDeltaAlreadyScaled()
    {
        long last = lastScaledWheelNanos;

        return last != 0L && (System.nanoTime() - last) < WHEEL_EVENT_WINDOW_NANOS;
    }
}
