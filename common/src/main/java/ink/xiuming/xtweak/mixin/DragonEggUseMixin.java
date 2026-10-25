package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.display.DragonEggTeleportHighlight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * <b>「龙蛋瞬移高亮」的起点记录</b>：{@code DragonEggBlock#useWithoutItem} 的 HEAD。
 *
 * <p>只做记录，<b>不 cancel、不改返回值</b>：原版的瞬移预测（客户端撒粒子）和发包一字不动。
 * 真正的新位置由 {@link DragonEggPacketMixin} 从方块更新包里拿。</p>
 */
@Mixin(DragonEggBlock.class)
public abstract class DragonEggUseMixin
{
    @Inject(method = "useWithoutItem", at = @At("HEAD"))
    private void xtweak$recordEggUse(BlockState state, Level level, BlockPos pos, Player player,
                                     BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir)
    {
        DragonEggTeleportHighlight.onUse(level, pos);
    }
}
