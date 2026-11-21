package ink.xiuming.xtweak.feature.selection;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 准星取方块：所有「点两个角点」的入口共用同一条射线。
 * 不额外限制距离——能不能指到由游戏自身的交互距离决定（生存 4.5 格 / 创造 5 格），
 * 所以选区大小不受这里影响，只有「眼睛到目标方块」这一层物理限制。
 */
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
