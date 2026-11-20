package ink.xiuming.xtweak.feature;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class PlacementPackets
{
    public static final double MAX_HIT_VEC_OFFSET = 1.0000001D;

    private PlacementPackets()
    {
    }


    public static BlockHitResult atEmpty(BlockPos airPos, Direction face)
    {
        return new BlockHitResult(faceCenter(airPos, face), face, airPos.immutable(), false);
    }

    public static BlockHitResult borrowFace(BlockPos neighbour, Direction face)
    {
        return new BlockHitResult(faceCenter(neighbour, face), face, neighbour.immutable(), false);
    }

    public static Vec3 faceCenter(BlockPos pos, Direction face)
    {
        return Vec3.atCenterOf(pos).add(
                face.getStepX() * 0.5D,
                face.getStepY() * 0.5D,
                face.getStepZ() * 0.5D);
    }


    public static BlockPos clickedPosOf(Level level, BlockHitResult hit)
    {
        if (level == null || hit == null)
        {
            return null;
        }

        BlockPos hitPos = hit.getBlockPos();

        if (level.getBlockState(hitPos).canBeReplaced())
        {
            return hitPos;
        }

        return hitPos.relative(hit.getDirection());
    }

    public static boolean isHitVecAcceptable(BlockHitResult hit)
    {
        if (hit == null || hit.getBlockPos() == null || hit.getLocation() == null)
        {
            return false;
        }

        Vec3 delta = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));

        return Math.abs(delta.x) < MAX_HIT_VEC_OFFSET
                && Math.abs(delta.y) < MAX_HIT_VEC_OFFSET
                && Math.abs(delta.z) < MAX_HIT_VEC_OFFSET;
    }


    public static InteractionResult useItemOnOwned(String ownerId, MultiPlayerGameMode gameMode,
            LocalPlayer player, InteractionHand hand, BlockHitResult hit)
    {
        if (gameMode == null || player == null || hand == null || hit == null)
        {
            return InteractionResult.FAIL;
        }

        InteractionResult[] result = { InteractionResult.FAIL };

        SelfActionGuard.runOwned(ownerId, () ->
                result[0] = gameMode.useItemOn(player, hand, hit));

        return result[0];
    }

    public static String describe(Level level, BlockHitResult hit)
    {
        if (hit == null)
        {
            return "hit=null";
        }

        BlockPos clicked = clickedPosOf(level, hit);

        return "点 " + hit.getBlockPos().toShortString() + " 的 " + hit.getDirection()
                + " 面（落点 " + (clicked == null ? "?" : clicked.toShortString()) + "）";
    }
}
