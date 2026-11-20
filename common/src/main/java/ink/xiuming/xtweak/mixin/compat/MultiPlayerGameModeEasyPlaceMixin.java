package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Easy Place 防误放：Litematica 的 easy place 走的是 {@code useItemOn}，
 * 这里在真正发包前做一次目标位置校验，拦下“放到已有方块里 / 超出触及距离”的放置。
 * <p>本 mixin 只挂原版类，Litematica 通过反射访问，未安装时整段逻辑不会生效。</p>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeEasyPlaceMixin
{
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$guardEasyPlace(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (player == null || hit == null || easyPlaceGuardDisabled())
        {
            return;
        }

        if (!isEasyPlaceHandling())
        {
            return;
        }

        BlockPos target = hit.getBlockPos().relative(hit.getDirection());
        BlockState state = player.level().getBlockState(target);

        if (state.canBeReplaced() == false)
        {
            reject(cir, "目标位置已被方块占用", target);
            return;
        }

        Vec3 eye = player.getEyePosition();
        double distance = eye.distanceTo(Vec3.atCenterOf(target));

        if (distance > 5.0D)
        {
            reject(cir, "超出触及距离(" + String.format("%.2f", distance) + ")", target);
        }
    }

    private static void reject(CallbackInfoReturnable<InteractionResult> cir, String reason, BlockPos pos)
    {
        cir.setReturnValue(InteractionResult.FAIL);
        XtweakLog.info("EasyPlaceGuard", "拦下一次放置：{} @ {}", reason, pos);
    }

    private static boolean easyPlaceGuardDisabled()
    {
        try
        {
            return XTweakConfigs.Features.LITEMATICA_EASY_PLACE_GUARD.getBooleanValue() == false;
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return true;
        }
    }

    private static boolean isEasyPlaceHandling()
    {
        try
        {
            Class<?> utils = Class.forName("fi.dy.masa.litematica.util.EasyPlaceUtils");
            Object result = utils.getMethod("isHandling").invoke(null);
            return result instanceof Boolean handling && handling;
        }
        catch (ClassNotFoundException e)
        {
            return false;
        }
        catch (ReflectiveOperationException | LinkageError e)
        {
            return false;
        }
    }
}
