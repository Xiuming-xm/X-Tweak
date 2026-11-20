package ink.xiuming.xtweak.feature.containerfill;

import ink.xiuming.xtweak.config.ContainerFillConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SmokerBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class ContainerFillBlockType
{
    private ContainerFillBlockType()
    {
    }

    public static String blockId(BlockState state)
    {
        if (state == null)
        {
            return "";
        }

        Block block = state.getBlock();

        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    public static int containerSlots(BlockState state)
    {
        if (state == null)
        {
            return 0;
        }

        Block block = state.getBlock();

        if (block instanceof HopperBlock)
        {
            return 5;
        }

        if (block instanceof DispenserBlock || block instanceof DropperBlock || block instanceof CrafterBlock)
        {
            return 9;
        }

        if (block instanceof BarrelBlock || block instanceof ShulkerBoxBlock || block instanceof ChestBlock)
        {
            return 27;
        }

        if (block instanceof FurnaceBlock || block instanceof BlastFurnaceBlock || block instanceof SmokerBlock)
        {
            return 3;
        }

        if (block instanceof BrewingStandBlock)
        {
            return 5;
        }

        return 0;
    }

    public static MenuType<?> menuType(BlockState state)
    {
        if (state == null)
        {
            return null;
        }

        Block block = state.getBlock();

        if (block instanceof HopperBlock)
        {
            return MenuType.HOPPER;
        }

        if (block instanceof DispenserBlock || block instanceof DropperBlock)
        {
            return MenuType.GENERIC_3x3;
        }

        if (block instanceof CrafterBlock)
        {
            return MenuType.CRAFTER_3x3;
        }

        if (block instanceof BarrelBlock || block instanceof ChestBlock)
        {
            return MenuType.GENERIC_9x3;
        }

        return null;
    }

    public static boolean isWhitelisted(BlockState state)
    {
        if (state == null)
        {
            return false;
        }

        String id = blockId(state);

        for (String value : ContainerFillConfig.WHITELIST.getStrings())
        {
            if (value != null && value.equalsIgnoreCase(id))
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isSupportedContainer(BlockState state)
    {
        int slots = containerSlots(state);

        return (slots == 5 || slots == 9) && isWhitelisted(state);
    }
}
