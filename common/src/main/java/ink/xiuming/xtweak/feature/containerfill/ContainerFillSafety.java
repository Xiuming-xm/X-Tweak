package ink.xiuming.xtweak.feature.containerfill;

import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class ContainerFillSafety
{
    private static final String LOG_TAG = "容器填充";

    private ContainerFillSafety()
    {
    }

    public record Check(String error, BlockPos probePos, BlockPos highlightPos)
    {
    }

    public static Check inspect(ClientLevel level, BlockPos pos, BlockState state, ContainerFillSnapshot snapshot)
    {
        if (level == null || pos == null || state == null || snapshot == null)
        {
            return new Check(null, null, null);
        }

        if (!(state.getBlock() instanceof HopperBlock))
        {
            return new Check(null, null, null);
        }

        if (snapshot.isEmpty())
        {
            return new Check(null, null, null);
        }

        if (state.getValue(HopperBlock.ENABLED) == false)
        {
            return new Check(null, null, null);
        }

        BlockPos outPos = pos.relative(state.getValue(HopperBlock.FACING));
        BlockState outState = level.getBlockState(outPos);

        if (!(level.getBlockEntity(outPos) instanceof Container))
        {
            return new Check(null, null, null);
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null
                || minecraft.player.isWithinBlockInteractionRange(outPos, 0.0D) == false)
        {
            return new Check("下游容器不可达，无法确认是否已满；请靠近后重试", null, outPos);
        }

        return new Check(null, outPos, null);
    }

    public static String evaluateProbe(java.util.List<ItemStack> downstreamSlots, ContainerFillSnapshot snapshot)
    {
        if (downstreamSlots == null || snapshot == null || snapshot.isEmpty())
        {
            return null;
        }

        for (ItemStack want : snapshot.slots())
        {
            if (want == null || want.isEmpty())
            {
                continue;
            }

            int max = want.getMaxStackSize();

            for (ItemStack current : downstreamSlots)
            {
                if (current == null || current.isEmpty())
                {
                    return "下游容器未满，填充会漏下去；请先把它填满或锁住漏斗";
                }

                if (ItemStack.isSameItemSameComponents(current, want) && current.getCount() < max)
                {
                    return "下游容器还能接收 " + want.getHoverName().getString()
                            + "（未满），填充会漏下去；请先把它填满或锁住漏斗";
                }
            }
        }

        return null;
    }
}
