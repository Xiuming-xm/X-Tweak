package ink.xiuming.xtweak.feature.piston;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

public final class PbAirMiningFix
{
    public static final float AIR_PENALTY = 5.0F;

    public static final float WATER_PENALTY = 5.0F;

    public static boolean isPenalized(LocalPlayer player)
    {
        if (player == null)
        {
            return false;
        }

        return player.onGround() == false || player.isEyeInFluid(FluidTags.WATER);
    }

    public static float compensate(float vanillaSpeed, LocalPlayer player, boolean enabled)
    {
        if (enabled == false || vanillaSpeed <= 0.0F || player == null)
        {
            return vanillaSpeed;
        }

        float result = vanillaSpeed;

        if (player.onGround() == false)
        {
            result *= AIR_PENALTY;
        }

        if (player.isEyeInFluid(FluidTags.WATER))
        {
            result *= WATER_PENALTY;
        }

        return result;
    }

    public static float compensateProgress(float vanillaProgress, LocalPlayer player, boolean enabled)
    {
        return compensate(vanillaProgress, player, enabled);
    }

    public static int compensatedMineTicks(float vanillaProgressPerTick, LocalPlayer player, boolean enabled)
    {
        return PbInstantBreak.mineTicks(compensateProgress(vanillaProgressPerTick, player, enabled));
    }

    public static String penaltyReason(LocalPlayer player)
    {
        if (player == null)
        {
            return "无玩家";
        }

        StringBuilder reason = new StringBuilder();

        if (player.onGround() == false)
        {
            reason.append("离地");
        }

        if (player.isEyeInFluid(FluidTags.WATER))
        {
            if (reason.length() > 0)
            {
                reason.append(" + ");
            }

            reason.append("眼在水里");
        }

        return reason.length() == 0 ? "无惩罚" : reason.toString();
    }

    private PbAirMiningFix()
    {
    }
}
