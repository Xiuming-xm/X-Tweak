package ink.xiuming.xtweak.feature.selection;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;






public final class CrosshairPicker
{
    private CrosshairPicker()
    {
    }

    public static BlockPos pointUnderCrosshair(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.level == null || minecraft.player == null)
        {
            return null;
        }

        HitResult hit = minecraft.hitResult;

        if (hit == null || hit.getType() != HitResult.Type.BLOCK || (hit instanceof BlockHitResult) == false)
        {
            return null;
        }

        return ((BlockHitResult) hit).getBlockPos();
    }
}
