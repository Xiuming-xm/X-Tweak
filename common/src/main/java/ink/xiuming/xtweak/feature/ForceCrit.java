package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class ForceCrit
{
    public static final String FEATURE_ID = "forceCrit";

    public static final double FAKE_FALL_DISTANCE = 0.1D;

    public static final float REQUIRED_ATTACK_STRENGTH = 0.9F;

    private static boolean pending;

    private static boolean sprintStopped;

    private ForceCrit()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.FORCE_CRIT.getBooleanValue();
    }

    public static boolean shouldApply(LocalPlayer player, Entity target)
    {
        if (isEnabled() == false || player == null || target == null || player.connection == null)
        {
            return false;
        }

        if (player.isAlive() == false || player.isDeadOrDying() || player.isSpectator())
        {
            return false;
        }

        if (player.isPassenger() || player.isFallFlying() || player.isInWater() || player.onClimbable())
        {
            return false;
        }

        if (player.getAttackStrengthScale(0.5F) < REQUIRED_ATTACK_STRENGTH)
        {
            return false;
        }

        return target instanceof LivingEntity living && living.isAlive() && target.isAttackable();
    }

    public static boolean begin(LocalPlayer player, Entity target)
    {
        if (pending)
        {
            restore(player);
        }

        if (shouldApply(player, target) == false)
        {
            return false;
        }

        if (player.isSprinting())
        {
            player.connection.send(new ServerboundPlayerCommandPacket(
                    player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));

            player.setSprinting(false);
            sprintStopped = true;
        }

        player.connection.send(new ServerboundMovePlayerPacket.Pos(
                player.getX(), player.getY() - FAKE_FALL_DISTANCE, player.getZ(), false, false));

        pending = true;

        XtweakLog.once(FEATURE_ID + ".firstFake", "强制暴击", "首次伪造",
                "已在攻击前发出「下降 {} 格 + onGround=false」的位置包（本会话只打这一条）",
                FAKE_FALL_DISTANCE);

        return true;
    }

    public static boolean hasPending()
    {
        return pending;
    }

    public static void restore(LocalPlayer player)
    {
        if (pending == false)
        {
            return;
        }

        pending = false;

        if (player == null || player.connection == null)
        {
            sprintStopped = false;
            return;
        }

        player.connection.send(new ServerboundMovePlayerPacket.Pos(
                player.getX(), player.getY(), player.getZ(),
                player.onGround(), player.horizontalCollision));

        if (sprintStopped)
        {
            sprintStopped = false;

            player.setSprinting(true);
            player.connection.send(new ServerboundPlayerCommandPacket(
                    player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
        }
    }
}
