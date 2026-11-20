package ink.xiuming.xtweak.feature.fix;

import org.lwjgl.glfw.GLFW;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.input.KeyEvent;

public final class KeybindRepeatFix
{
    private static final String LOG_TAG = "按键绑定连点修复";

    private static final int GLFW_ACTION_REPEAT = GLFW.GLFW_REPEAT;

    private static final long STATS_INTERVAL_MS = 60_000L;

    private static int attackConsumeTick = Integer.MIN_VALUE;

    private static int useConsumeTick = Integer.MIN_VALUE;

    private static int skippedRepeatClicks;

    private static int cappedClicks;

    private static long lastStatsAt;

    private static boolean bindingsLogged;

    private static boolean firstCatchLogged;

    private KeybindRepeatFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.KEYBIND_REPEAT_FIX.getBooleanValue();
    }

    public static boolean shouldSuppressRepeatClick(int action, KeyEvent event)
    {
        if (isEnabled() == false || action != GLFW_ACTION_REPEAT)
        {
            return false;
        }

        return FeatureGuard.call(XTweakConfigs.Features.KEYBIND_REPEAT_FIX, "屏蔽键盘重复的多余点击",
                () -> wouldSpamClick(event), Boolean.FALSE);
    }

    private static boolean wouldSpamClick(KeyEvent event)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return false;
        }

        if (minecraft.screen != null)
        {
            return false;
        }

        Options options = minecraft.options;

        if (options == null)
        {
            return false;
        }

        return isHeldRepeat(options.keyAttack, event) || isHeldRepeat(options.keyUse, event);
    }

    private static boolean isHeldRepeat(KeyMapping mapping, KeyEvent event)
    {
        if (mapping == null)
        {
            return false;
        }

        return mapping.isDown() && mapping.matches(event);
    }


    public static boolean consumeCapped(KeyMapping mapping)
    {
        if (mapping == null)
        {
            return false;
        }

        if (isEnabled() == false)
        {
            return mapping.consumeClick();
        }

        try
        {
            return computeCapped(mapping);
        }
        catch (VirtualMachineError fatal)
        {
            throw fatal;
        }
        catch (Throwable throwable)
        {
            FeatureGuard.markFailed(XTweakConfigs.Features.KEYBIND_REPEAT_FIX.getName(),
                    "每 tick 限制一次按键点击", throwable);

            return mapping.consumeClick();
        }
    }

    private static boolean computeCapped(KeyMapping mapping)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.options == null)
        {
            return mapping.consumeClick();
        }

        Options options = minecraft.options;
        boolean attack = mapping == options.keyAttack;
        boolean use = mapping == options.keyUse;

        if (attack == false && use == false)
        {
            return mapping.consumeClick();
        }

        int tick = minecraft.player.tickCount;
        int lastTick = attack ? attackConsumeTick : useConsumeTick;

        if (lastTick == tick)
        {
            int dropped = 0;

            while (mapping.consumeClick())
            {
                dropped++;
            }

            cappedClicks += Math.max(dropped, 1);
            logStatsIfDue(options);

            return false;
        }

        boolean consumed = mapping.consumeClick();

        if (consumed)
        {
            if (attack)
            {
                attackConsumeTick = tick;
            }
            else
            {
                useConsumeTick = tick;
            }
        }

        logStatsIfDue(options);

        return consumed;
    }


    private static void logStatsIfDue(Options options)
    {
        long now = System.currentTimeMillis();

        if (now - lastStatsAt < STATS_INTERVAL_MS)
        {
            return;
        }

        lastStatsAt = now;

        if (bindingsLogged == false)
        {
            bindingsLogged = true;
            XtweakLog.info(LOG_TAG, "绑定",
                    "攻击键={}，交互键={}（只有绑到非鼠标键时才可能出现重复点击）",
                    keyName(options.keyAttack), keyName(options.keyUse));
        }

        if (skippedRepeatClicks == 0 && cappedClicks == 0)
        {
            return;
        }

        if (firstCatchLogged == false)
        {
            firstCatchLogged = true;
            XtweakLog.info(LOG_TAG, "首次拦截",
                    "已拦下第一次超额点击（跳过键盘自动重复 {} 次、每 tick 限额丢弃 {} 次）；"
                            + "之后每 {} 秒的累计统计只在 DEBUG 级记录",
                    skippedRepeatClicks, cappedClicks, STATS_INTERVAL_MS / 1000L);

            skippedRepeatClicks = 0;
            cappedClicks = 0;

            return;
        }

        XtweakLog.debug(LOG_TAG, "统计",
                "近 {} 秒：跳过键盘自动重复的多余点击 {} 次、每 tick 限额丢弃 {} 次",
                STATS_INTERVAL_MS / 1000L, skippedRepeatClicks, cappedClicks);

        skippedRepeatClicks = 0;
        cappedClicks = 0;
    }

    public static void countSkippedRepeatClick()
    {
        skippedRepeatClicks++;
    }

    private static String keyName(KeyMapping mapping)
    {
        if (mapping == null)
        {
            return "<null>";
        }

        try
        {
            return mapping.getTranslatedKeyMessage().getString() + "(" + mapping.saveString() + ")";
        }
        catch (Throwable ignored)
        {
            return "<unknown>";
        }
    }
}
