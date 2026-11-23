package ink.xiuming.xtweak.feature.selection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;





public final class SelectionLifecycle
{
    private ClientPacketListener lastConnection;
    private ResourceKey<Level> lastDimension;

    public String poll(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return null;
        }

        ClientPacketListener connection = minecraft.getConnection();
        ResourceKey<Level> dimension = minecraft.level.dimension();

        if (this.lastConnection != null && connection != null && this.lastConnection != connection)
        {
            this.lastConnection = connection;
            this.lastDimension = dimension;

            return "重新连接";
        }

        if (this.lastDimension != null && dimension != null && this.lastDimension.equals(dimension) == false)
        {
            this.lastConnection = connection;
            this.lastDimension = dimension;

            return "切换维度";
        }

        this.lastConnection = connection;
        this.lastDimension = dimension;

        return null;
    }
}