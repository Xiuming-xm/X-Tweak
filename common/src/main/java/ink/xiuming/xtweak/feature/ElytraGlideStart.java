package ink.xiuming.xtweak.feature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;

public final class ElytraGlideStart
{
    private ElytraGlideStart()
    {
    }

    public static boolean start(LocalPlayer player)
    {
        if (player == null || player.connection == null)
        {
            return false;
        }

        if (player.isFallFlying())
        {
            return false;
        }

        if (player.tryToStartFallFlying() == false)
        {
            return false;
        }

        player.connection.send(new ServerboundPlayerCommandPacket(player,
                ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));

        return true;
    }
}
