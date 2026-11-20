package ink.xiuming.xtweak.feature.piston;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class PbInstantBreak
{
    public static final int DEFAULT_MAX_MINE_TICKS = 8;

    public static float pistonProgressPerTick(LocalPlayer player, ClientLevel level)
    {
        if (player == null || level == null)
        {
            return 0.0F;
        }

        int slot = candidateToolSlot(player);

        return slot < 0 ? 0.0F : progressForSlot(player, slot);
    }

    private static float progressForSlot(LocalPlayer player, int slot)
    {
        if (player == null || slot < 0)
        {
            return 0.0F;
        }

        Inventory inventory = player.getInventory();
        int previous = inventory.getSelectedSlot();
        boolean switched = slot != previous;

        if (switched)
        {
            inventory.setSelectedSlot(slot);
        }

        try
        {
            return vanillaProgress(player);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return 0.0F;
        }
        finally
        {
            if (switched)
            {
                inventory.setSelectedSlot(previous);
            }
        }
    }

    private static float vanillaProgress(LocalPlayer player)
    {
        BlockState piston = Blocks.PISTON.defaultBlockState();
        net.minecraft.core.BlockPos pos = player.blockPosition();
        float progress = piston.getDestroyProgress(player, player.level(), pos);

        if (progress <= 0.0F)
        {
            return 0.0F;
        }

        if (player.onGround() == false)
        {
            progress *= 5.0F;
        }

        if (player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER))
        {
            progress *= 5.0F;
        }

        return progress;
    }

    public static int mineTicks(float progressPerTick)
    {
        if (progressPerTick <= 0.0F)
        {
            return Integer.MAX_VALUE;
        }

        return (int) Math.ceil(1.0F / progressPerTick);
    }

    public static boolean isInstantProgress(float progressPerTick)
    {
        return mineTicks(progressPerTick) <= maxMineTicks();
    }

    public static boolean canInstantlyBreakPiston(LocalPlayer player, ClientLevel level)
    {
        return isInstantProgress(pistonProgressPerTick(player, level));
    }

    public static int maxMineTicks()
    {
        try
        {
            return Math.max(2, Math.min(20, PbSharedConfig.TORCH_MAX_MINE_TICKS.getIntegerValue()));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return DEFAULT_MAX_MINE_TICKS;
        }
    }

    public static String torchRefusalMessage(float progress)
    {
        int ticks = mineTicks(progress);
        String ticksText = ticks == Integer.MAX_VALUE ? "无法估算" : ("约 " + ticks + " tick");

        return "红石火把模式需要能秒破活塞（当前最好的镐挖活塞 " + ticksText
                + "，每刻进度 " + String.format(java.util.Locale.ROOT, "%.2f", progress)
                + "，上限 " + maxMineTicks() + " tick）；请改用拉杆模式，或换上更好的镐 / 叠上急迫效果后重试";
    }

    public static String torchRefusalReason(LocalPlayer player, ClientLevel level)
    {
        float progress = pistonProgressPerTick(player, level);

        return isInstantProgress(progress) ? null : torchRefusalMessage(progress);
    }

    private static int candidateToolSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        BlockState piston = Blocks.PISTON.defaultBlockState();
        int bestSlot = -1;
        float bestSpeed = -1.0F;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack == null || stack.isEmpty() || stack.isCorrectToolForDrops(piston) == false)
            {
                continue;
            }

            float speed = stack.getDestroySpeed(piston);

            if (speed > bestSpeed)
            {
                bestSpeed = speed;
                bestSlot = i;
            }
        }

        if (bestSlot >= 0)
        {
            return bestSlot;
        }

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }

        return inventory.getSelectedSlot();
    }

    private PbInstantBreak()
    {
    }
}
