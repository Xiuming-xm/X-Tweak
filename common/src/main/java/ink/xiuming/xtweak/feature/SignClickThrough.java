package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SignClickThrough
{
    public static final String FEATURE_ID = "signClickThrough";

    private static final String LOG_TAG = "穿牌开箱";

    private static final double STEP_EPSILON = 0.03D;

    private static final int MAX_SKIP_STEPS = 8;

    private static final double FIXED_MAX_DISTANCE = 2.0D;

    private SignClickThrough()
    {
    }

    public static BlockHitResult modifyHit(LocalPlayer player, BlockHitResult hitResult)
    {
        if (SelfActionGuard.isOwned())
        {
            return hitResult;
        }

        if (XTweakConfigs.Features.CLICK_THROUGH_BLOCKS.getBooleanValue() == false)
        {
            return hitResult;
        }

        if (hitResult == null || hitResult.getType() != HitResult.Type.BLOCK)
        {
            return hitResult;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.screen != null || player == null || player != minecraft.player)
        {
            return hitResult;
        }

        if (PersonalConfig.SignClickThrough.BYPASS_HOTKEY.getKeybind().isKeybindHeld())
        {
            return hitResult;
        }

        if (handScopeAllows(player) == false)
        {
            return hitResult;
        }

        ClientLevel level = minecraft.level;

        if (level == null)
        {
            return hitResult;
        }

        BlockPos signPos = hitResult.getBlockPos();
        BlockState signState = level.getBlockState(signPos);

        if (isPassThrough(signState) == false)
        {
            return hitResult;
        }

        BlockHitResult behind = findBehind(player, level, hitResult);

        if (behind == null)
        {
            return hitResult;
        }

        BlockPos behindPos = behind.getBlockPos();

        if (behindPos.equals(signPos))
        {
            return hitResult;
        }

        BlockState behindState = level.getBlockState(behindPos);

        if (isPassThrough(behindState) || isInteractable(level, behindPos, behindState) == false)
        {
            return hitResult;
        }

        if (player.isWithinBlockInteractionRange(behindPos, 1.0D) == false)
        {
            XtweakLog.once("signClickThrough.tooFar." + signPos.asLong() + "." + behindPos.asLong(),
                    LOG_TAG, "距离校验", "告示牌 {} 后面命中了 {}，但它超出交互距离，保持原版",
                    signPos.toShortString(), behindPos.toShortString());

            return hitResult;
        }

        XtweakLog.once("signClickThrough.pass." + signPos.asLong() + "." + behindPos.asLong(),
                LOG_TAG, "穿透", "右键 {}（告示牌）改为作用在它后面的 {}（{}）",
                signPos.toShortString(), behindPos.toShortString(),
                behindState.getBlock().toString());

        return refineHit(player, level, behind);
    }

    private static boolean handScopeAllows(LocalPlayer player)
    {
        ConfigEnums.SignClickThroughScope scope =
                (ConfigEnums.SignClickThroughScope) PersonalConfig.SignClickThrough.SCOPE.getOptionListValue();

        return switch (scope)
        {
            case EMPTY_HAND -> player.getMainHandItem().isEmpty();
            case HOLDING_ITEM -> player.getMainHandItem().isEmpty() == false;
            case BOTH -> true;
        };
    }

    private static BlockHitResult refineHit(LocalPlayer player, ClientLevel level, BlockHitResult behind)
    {
        BlockState state = level.getBlockState(behind.getBlockPos());

        if (state.isAir())
        {
            return behind;
        }

        VoxelShape shape = state.getCollisionShape(level, behind.getBlockPos());

        if (shape.isEmpty())
        {
            return behind;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 end = eye.add(look.scale(player.blockInteractionRange() + 1.0D));
        BlockHitResult precise = shape.clip(eye, end, behind.getBlockPos());

        return precise == null ? behind : precise;
    }

    private static BlockHitResult findBehind(LocalPlayer player, ClientLevel level, BlockHitResult signHit)
    {
        Vec3 look = player.getViewVector(1.0F).normalize();
        double budget = FIXED_MAX_DISTANCE;
        double travelled = 0.0D;
        Vec3 cursor = signHit.getLocation().add(look.scale(STEP_EPSILON));

        for (int step = 0; step < MAX_SKIP_STEPS && travelled < budget; ++step)
        {
            double remaining = budget - travelled;
            Vec3 end = cursor.add(look.scale(remaining));
            BlockHitResult probe = level.clip(
                    new ClipContext(cursor, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

            if (probe.getType() != HitResult.Type.BLOCK)
            {
                return null;
            }

            BlockState state = level.getBlockState(probe.getBlockPos());

            if (isPassThrough(state) == false)
            {
                return probe;
            }

            double advanced = cursor.distanceTo(probe.getLocation()) + STEP_EPSILON;
            travelled += advanced;
            cursor = probe.getLocation().add(look.scale(STEP_EPSILON));
        }

        return null;
    }

    private static boolean isPassThrough(BlockState state)
    {
        return state.is(BlockTags.ALL_SIGNS);
    }

    private static boolean isInteractable(ClientLevel level, BlockPos pos, BlockState state)
    {
        if (state.getMenuProvider(level, pos) != null)
        {
            return true;
        }

        if (state.is(BlockTags.BUTTONS) || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.BEDS)
                || state.is(BlockTags.CANDLES) || state.is(BlockTags.CANDLE_CAKES))
        {
            return true;
        }

        return state.getBlock() instanceof LeverBlock
                || state.getBlock() instanceof NoteBlock
                || state.getBlock() instanceof JukeboxBlock
                || state.getBlock() instanceof BellBlock;
    }
}
