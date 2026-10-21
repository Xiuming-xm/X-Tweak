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

/**
 * 容器方块的类型判断 / 白名单。
 *
 * <p>白名单是 LPC 式方块列表（注册名），复制与粘贴两侧都会检查；同时限制槽数必须与
 * 快照一致（避免「记录是 5 槽漏斗、实际打开的是 9 槽发射器」这种错位）。</p>
 */
public final class ContainerFillBlockType
{
    private ContainerFillBlockType()
    {
    }

    /** 方块注册名。 */
    public static String blockId(BlockState state)
    {
        if (state == null)
        {
            return "";
        }

        Block block = state.getBlock();

        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    /** 该方块对应几种容器槽；0 = 不是支持的容器。 */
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

    /** 方块打开后对应的原版菜单类型；未知返回 null。 */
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

    /** 是否在配置白名单里。 */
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

    /** 复制/粘贴只允许白名单里的原版 4 类。 */
    public static boolean isSupportedContainer(BlockState state)
    {
        int slots = containerSlots(state);

        return (slots == 5 || slots == 9) && isWhitelisted(state);
    }
}
