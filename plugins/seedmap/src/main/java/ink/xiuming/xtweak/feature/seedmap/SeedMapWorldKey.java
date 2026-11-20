package ink.xiuming.xtweak.feature.seedmap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

public record SeedMapWorldKey(String world, String dimension)
{
    public static SeedMapWorldKey current()
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.level == null)
        {
            return null;
        }

        String world = worldId(client);

        if (world == null)
        {
            return null;
        }

        String dimension;

        try
        {
            dimension = client.level.dimension().identifier().toString();
        }
        catch (Throwable ignored)
        {
            return null;
        }

        return new SeedMapWorldKey(world, dimension);
    }

    private static String worldId(Minecraft client)
    {
        try
        {
            IntegratedServer server = client.getSingleplayerServer();

            if (server != null)
            {
                String folder = server.getWorldPath(LevelResource.ROOT).getFileName().toString();

                if (folder != null && folder.isBlank() == false)
                {
                    return "save:" + folder;
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        try
        {
            ServerData data = client.getCurrentServer();

            if (data != null && data.ip != null && data.ip.isBlank() == false)
            {
                return "server:" + data.ip;
            }
        }
        catch (Throwable ignored)
        {
        }

        return null;
    }

    public String id()
    {
        return this.world + "|" + this.dimension;
    }
}
