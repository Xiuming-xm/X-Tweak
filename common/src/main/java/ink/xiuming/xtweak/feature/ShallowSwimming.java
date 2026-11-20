package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class ShallowSwimming
{
    private static final String FEATURE = "浅水游泳";

    private static final String FEATURE_ID = "shallowSwimming";

    private static boolean engaged = false;

    private ShallowSwimming()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue()
                && XTweakConfigs.Features.SHALLOW_SWIMMING.getBooleanValue();
    }

    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.isPaused())
        {
            return;
        }

        if (isEnabled() == false)
        {
            engaged = false;
            return;
        }

        if ((player instanceof LocalPlayer) == false)
        {
            return;
        }

        if (canForce(player))
        {
            force(player);
        }
    }

    public static void onUpdateSwimmingTail(LocalPlayer player)
    {
        if (isEnabled() == false)
        {
            engaged = false;
            return;
        }

        if (canForce(player))
        {
            force(player);
        }
    }

    private static boolean canForce(LocalPlayer player)
    {
        if (player.getAbilities().flying)
        {
            return false;
        }

        if (player.isInWater() == false)
        {
            return false;
        }

        boolean aggressive = PersonalConfig.ShallowSwimming.AGGRESSIVE.getBooleanValue();
        boolean wantsSprint = aggressive
                || Minecraft.getInstance().options.keySprint.isDown()
                || player.isSprinting();

        if (wantsSprint == false)
        {
            return false;
        }


        if (player.input == null)
        {
            return false;
        }

        return player.input.getMoveVector().length() > 0.0F;
    }

    private static void force(LocalPlayer player)
    {
        FeatureGuard.run(FEATURE_ID, "设置伪游泳状态", () -> forceInternal(player));
    }

    private static void forceInternal(LocalPlayer player)
    {
        player.setSprinting(true);

        if (player.isSwimming())
        {
            return;
        }

        player.setSwimming(true);

        if (engaged == false)
        {
            engaged = true;
            XtweakLog.onStateChange("shallowSwimming.engaged", FEATURE, "进入状态", true,
                    "已进入伪游泳状态（纯客户端，服务端不同步；真实 2 格水中会自动过渡为原版游泳）");
        }
    }
}
