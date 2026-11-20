package ink.xiuming.xtweak.feature.piston;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class PbPistonPushCheck
{
    public static final int MAX_PUSH = 12;

    public static final int CONSERVATIVE_MAX_PUSH = 10;

    public static String checkPushable(ClientLevel level, BlockPos headPos, Direction pushDir, BlockPos targetPos)
    {
        if (level == null || headPos == null || pushDir == null)
        {
            return "无法判断推动链（世界或坐标为空）";
        }

        if (headPos.equals(targetPos))
        {
            return "活塞头正对目标方块（该方块不可推动）";
        }

        BlockPos cursor = headPos.immutable();

        for (int step = 0; step < CONSERVATIVE_MAX_PUSH; ++step)
        {
            if (cursor.equals(targetPos))
            {
                return "推动链第 " + (step + 1) + " 格是目标方块（不可推动，活塞会推不出来）";
            }

            BlockState state = level.getBlockState(cursor);

            if (state.isAir() || state.canBeReplaced())
            {
                return null;
            }

            if (isPushable(state) == false)
            {
                return "推动链第 " + (step + 1) + " 格是「" + blockName(state)
                        + "」，原版活塞推不动它（整个链会卡住）";
            }

            cursor = cursor.relative(pushDir);
        }

        return "推动链超过 " + CONSERVATIVE_MAX_PUSH + " 格仍未到空气（原版上限 " + MAX_PUSH
                + " 格，且会把沿途方块大幅推走）";
    }

    public static boolean isPushable(BlockState state)
    {
        if (state == null || state.isAir())
        {
            return false;
        }

        if (state.is(Blocks.PISTON) || state.is(Blocks.STICKY_PISTON))
        {
            return true;
        }

        if (state.is(Blocks.BEDROCK)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.END_PORTAL_FRAME)
                || state.is(Blocks.END_PORTAL)
                || state.is(Blocks.END_GATEWAY)
                || state.is(Blocks.REINFORCED_DEEPSLATE)
                || state.is(Blocks.SPAWNER)
                || state.is(Blocks.CHEST)
                || state.is(Blocks.ENDER_CHEST)
                || state.is(Blocks.BARRIER)
                || state.is(Blocks.COMMAND_BLOCK)
                || state.is(Blocks.CHAIN_COMMAND_BLOCK)
                || state.is(Blocks.REPEATING_COMMAND_BLOCK)
                || state.is(Blocks.STRUCTURE_BLOCK)
                || state.is(Blocks.STRUCTURE_VOID)
                || state.is(Blocks.JIGSAW)
                || state.is(Blocks.LIGHT)
                || state.is(Blocks.NETHER_PORTAL))
        {
            return false;
        }

        try
        {
            if (state.hasBlockEntity())
            {
                return false;
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
        }

        return true;
    }

    public static String blockName(BlockState state)
    {
        if (state == null)
        {
            return "?";
        }

        return net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(state.getBlock()).toString();
    }

    public static boolean canHeadOccupy(ClientLevel level, BlockPos headPos)
    {
        if (level == null || headPos == null)
        {
            return false;
        }

        BlockState state = level.getBlockState(headPos);

        return state.isAir() || state.canBeReplaced();
    }

    public static boolean isExtended(BlockState state)
    {
        return state != null && state.is(Blocks.PISTON)
                && state.hasProperty(PistonBaseBlock.EXTENDED)
                && state.getValue(PistonBaseBlock.EXTENDED);
    }

    private PbPistonPushCheck()
    {
    }
}
