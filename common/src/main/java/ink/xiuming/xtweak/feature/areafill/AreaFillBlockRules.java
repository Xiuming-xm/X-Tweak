package ink.xiuming.xtweak.feature.areafill;

import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.BushBlock;

/**
 * 范围填充的「可作为目标方块」规则。
 *
 * <p>只允许能独立放在空气里的方块。门、床、梯子、火把、按钮、拉杆、铁轨、
 * 红石线、告示牌、旗帜、头颅等需要附着/特殊放置的方块一律拒绝；箱子允许，
 * 但只记录朝向，不记录单箱/双箱连接状态。</p>
 */
public final class AreaFillBlockRules
{
    private AreaFillBlockRules()
    {
    }

    public static boolean isAllowed(BlockState state)
    {
        if (state == null || state.isAir())
        {
            return false;
        }

        Block block = state.getBlock();

        if (block.asItem() == net.minecraft.world.item.Items.AIR)
        {
            return false;
        }

        return (block instanceof DoorBlock) == false
                && (block instanceof BedBlock) == false
                && (block instanceof LadderBlock) == false
                && (block instanceof TorchBlock) == false
                && (block instanceof ButtonBlock) == false
                && (block instanceof LeverBlock) == false
                && (block instanceof RailBlock) == false
                && (block instanceof RedStoneWireBlock) == false
                && (block instanceof DiodeBlock) == false
                && (block instanceof PressurePlateBlock) == false
                && (block instanceof TripWireBlock) == false
                && (block instanceof TripWireHookBlock) == false
                && (block instanceof FlowerBlock) == false
                && (block instanceof BushBlock) == false
                && (block instanceof CactusBlock) == false
                && (block instanceof SugarCaneBlock) == false
                && (block instanceof ChorusPlantBlock) == false
                && (block instanceof ChorusFlowerBlock) == false
                && (block instanceof SignBlock) == false
                && (block instanceof BannerBlock) == false
                && (block instanceof SkullBlock) == false
                && (block instanceof LanternBlock) == false
                && (block instanceof ChainBlock) == false
                && (block instanceof TrapDoorBlock) == false;
    }
}
