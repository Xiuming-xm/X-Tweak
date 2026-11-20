package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;

public final class HoldToDropFix
{
    private static boolean wasDown;

    private static long pressAt;

    private static long lastDropAt;

    private HoldToDropFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.HOLD_TO_DROP_FIX.getBooleanValue();
    }

    public static void onHandleKeybinds()
    {
        if (isEnabled() == false)
        {
            reset();

            return;
        }

        FeatureGuard.run(XTweakConfigs.Features.HOLD_TO_DROP_FIX, "按固定节奏连续丢弃",
                HoldToDropFix::compute);
    }

    private static void compute()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.options == null
                || minecraft.options.keyDrop == null)
        {
            reset();

            return;
        }

        KeyMapping drop = minecraft.options.keyDrop;

        boolean hadClick = false;

        while (drop.consumeClick())
        {
            hadClick = true;
        }

        if (minecraft.screen != null || minecraft.player.isSpectator())
        {
            reset();

            return;
        }

        boolean down = drop.isDown();
        long now = Util.getMillis();

        if (down == false)
        {
            if (wasDown == false && hadClick)
            {
                dropOne(minecraft);
            }

            reset();

            return;
        }

        if (wasDown == false)
        {
            wasDown = true;
            pressAt = now;
            lastDropAt = now;
            dropOne(minecraft);

            return;
        }

        long delay = Math.max(0L, PersonalConfig.HoldToDropFix.INITIAL_DELAY_MS.getIntegerValue());

        if (now - pressAt < delay)
        {
            return;
        }

        int perSecond = Math.max(1, PersonalConfig.HoldToDropFix.DROPS_PER_SECOND.getIntegerValue());
        long interval = Math.max(1L, 1000L / perSecond);

        if (now - lastDropAt < interval)
        {
            return;
        }

        lastDropAt = now;
        dropOne(minecraft);
    }

    private static void dropOne(Minecraft minecraft)
    {
        if (minecraft.player.drop(minecraft.hasControlDown()))
        {
            minecraft.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private static void reset()
    {
        wasDown = false;
    }
}
