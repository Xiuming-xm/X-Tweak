package ink.xiuming.xtweak.feature;

import java.util.List;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 雕纹书架内容预览 —— 准星对准雕纹书架时，显示「瞄着的那个槽位」里的书。
 *
 * <p>数据来源：原版不会把雕纹书架的内容同步给客户端（{@code BlockEntity#getUpdateTag} 默认返回空，
 * 且 setItem 只更新 6 个占用布尔值），所以多人原生服务器上客户端拿不到书本内容。
 * 单人 / 局域网主机可以从集成服务端的方块实体实时读取；客户端方块实体本身若带有内容
 * （单人、以及部分服务端会把 NBT 发下来时）也直接使用。
 * 都拿不到时只显示占位（哪个槽有书 / 内容未同步）。
 */
public final class BookshelfPreview
{
    public record Slot(int index, ItemStack stack, boolean occupied)
    {
    }

    private BookshelfPreview()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BOOKSHELF_PREVIEW.getBooleanValue();
    }

    public static boolean showEnchants()
    {
        return PersonalConfig.BookshelfPreview.SHOW_ENCHANTS.getBooleanValue();
    }

    public static boolean onlySneaking()
    {
        return PersonalConfig.BookshelfPreview.ONLY_SNEAKING.getBooleanValue();
    }

    public static BlockPos targetedShelf(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.level == null || minecraft.hitResult == null
                || minecraft.hitResult.getType() != HitResult.Type.BLOCK
                || (minecraft.hitResult instanceof BlockHitResult) == false)
        {
            return null;
        }

        BlockPos pos = ((BlockHitResult) minecraft.hitResult).getBlockPos();
        BlockState state = minecraft.level.getBlockState(pos);

        return state.is(Blocks.CHISELED_BOOKSHELF) ? pos : null;
    }

    /** 当前瞄着的槽位；没对准雕纹书架 / 没对准可交互面时返回 null。 */
    public static Slot targeted(Minecraft minecraft)
    {
        BlockPos pos = targetedShelf(minecraft);

        if (pos == null || minecraft.level == null)
        {
            return null;
        }

        BlockHitResult hit = (BlockHitResult) minecraft.hitResult;
        BlockState state = minecraft.level.getBlockState(pos);
        int slot = hitSlot(hit, state);

        if (slot < 0)
        {
            return null;
        }

        List<BooleanProperty> properties = ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES;
        boolean occupied = state.getValue(properties.get(slot));
        ItemStack stack = slotStack(minecraft, pos, slot);

        return new Slot(slot, stack, occupied);
    }

    /** 复刻原版 {@code ChiseledBookShelfBlock#getHitSlot}：按朝向与 3×2 分区算槽位。 */
    private static int hitSlot(BlockHitResult hit, BlockState state)
    {
        Direction facing = state.getValue(ChiseledBookShelfBlock.FACING);
        Direction direction = hit.getDirection();

        if (facing != direction)
        {
            return -1;
        }

        BlockPos other = hit.getBlockPos().relative(direction);
        Vec3 location = hit.getLocation().subtract(other.getX(), other.getY(), other.getZ());
        double d0 = location.x();
        double d1 = location.y();
        double d2 = location.z();
        float relativeX;
        float relativeY = (float) d1;

        switch (direction)
        {
            case NORTH -> relativeX = (float) (1.0D - d0);
            case SOUTH -> relativeX = (float) d0;
            case WEST -> relativeX = (float) d2;
            case EAST -> relativeX = (float) (1.0D - d2);
            default -> {
                return -1;
            }
        }

        int row = relativeY >= 0.5F ? 0 : 1;
        int section = relativeX < 0.375F ? 0 : (relativeX < 0.6875F ? 1 : 2);

        return section + row * 3;
    }

    private static ItemStack slotStack(Minecraft minecraft, BlockPos pos, int slot)
    {
        try
        {
            if (minecraft.level != null
                    && minecraft.level.getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity clientShelf)
            {
                ItemStack stack = clientShelf.getItem(slot);

                if (stack.isEmpty() == false)
                {
                    return stack.copy();
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        try
        {
            IntegratedServer server = minecraft.getSingleplayerServer();

            if (server == null || minecraft.level == null)
            {
                return ItemStack.EMPTY;
            }

            ServerLevel level = server.getLevel(minecraft.level.dimension());

            if (level == null)
            {
                return ItemStack.EMPTY;
            }

            BlockEntity blockEntity = level.getBlockEntity(pos);

            if ((blockEntity instanceof ChiseledBookShelfBlockEntity) == false)
            {
                return ItemStack.EMPTY;
            }

            return ((ChiseledBookShelfBlockEntity) blockEntity).getItem(slot).copy();
        }
        catch (Throwable throwable)
        {
            return ItemStack.EMPTY;
        }
    }

    public static String enchantSummary(ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return "";
        }

        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);

        if (enchantments.isEmpty())
        {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        int shown = 0;

        for (var entry : enchantments.entrySet())
        {
            if (shown > 0)
            {
                builder.append(", ");
            }

            if (shown >= 3)
            {
                builder.append("...");
                break;
            }

            builder.append(entry.getKey().value().description().getString())
                    .append(" ").append(enchantments.getLevel(entry.getKey()));
            shown++;
        }

        return builder.toString();
    }
}
