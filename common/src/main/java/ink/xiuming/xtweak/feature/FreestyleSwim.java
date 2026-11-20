package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

public final class FreestyleSwim
{
    private static final String FEATURE = "自由泳";

    private static final String FEATURE_ID = "freestyle";

    private FreestyleSwim()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.FREESTYLE.getBooleanValue();
    }

    public static void onClientTick()
    {
        FeatureGuard.run(FEATURE_ID, "锁水面 y 速度", FreestyleSwim::tickInternal);
    }

    private static void tickInternal()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            return;
        }

        if ((player instanceof LocalPlayer) == false)
        {
            return;
        }

        if (isEnabled() == false)
        {
            XtweakLog.forgetState("freestyle.lockedY");
            return;
        }

        if (minecraft.isPaused())
        {
            return;
        }

        if (player.isSwimming() == false || player.isUnderWater())
        {
            XtweakLog.debugOnStateChange("freestyle.lockedY", FEATURE, "生效状态", false,
                    "已退出「锁定水面 y 速度」状态");
            return;
        }

        Vec3 motion = player.getDeltaMovement();

        if (motion.y < 0.0D)
        {
            XtweakLog.debugOnStateChange("freestyle.lockedY", FEATURE, "生效状态", false,
                    "已退出「锁定水面 y 速度」状态（正在下潜，保持原版）");
            return;
        }

        player.setDeltaMovement(motion.x, 0.0D, motion.z);

        XtweakLog.debugOnStateChange("freestyle.lockedY", FEATURE, "生效状态", true,
                "已锁定水面 y 速度（浮在水面游泳时不再被水的浮力上下颠）");
    }
}
