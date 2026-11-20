package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;

public final class AttackCanSprint
{
    private AttackCanSprint()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ATTACK_CAN_SPRINT.getBooleanValue();
    }

    public static boolean shouldKeepSprinting(LocalPlayer player, boolean sprinting)
    {
        return sprinting == false && isEnabled() && player.isSprinting();
    }

    public static boolean shouldKeepSprintingWhileUsing(LocalPlayer player)
    {
        if (isEnabled() == false || player == null || player.isSprinting() || player.isUsingItem() == false)
        {
            return false;
        }

        if (ink.xiuming.xtweak.config.PersonalConfig.AttackCanSprint.SPEAR_DASH.getBooleanValue() == false)
        {
            return false;
        }

        if (player.input == null || player.input.hasForwardImpulse() == false)
        {
            return false;
        }

        if (player.getFoodData().getFoodLevel() <= 6)
        {
            return false;
        }

        net.minecraft.world.item.ItemStack stack = player.getMainHandItem();

        return stack.isEmpty() == false
                && stack.get(net.minecraft.core.component.DataComponents.ATTACK_RANGE) != null;
    }
    public static void resendStartSprinting(LocalPlayer player)
    {
        if (player.connection == null)
        {
            return;
        }

        player.connection.send(new ServerboundPlayerCommandPacket(
                player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));

        XtweakLog.once("attackCanSprint.startSprintingResent", "攻击不打断疾跑", "首次补包",
                "已补发 START_SPRINTING 通知服务端（本会话只打这一条，后续同类补包不再刷屏）");
    }
}
