package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;

public final class ConfigGate
{
    private ConfigGate()
    {
    }

    public static boolean isConfigReady()
    {
        return Minecraft.getInstance() != null;
    }
}
