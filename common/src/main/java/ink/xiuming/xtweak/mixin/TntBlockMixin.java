package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * 「TNT 点燃音效修复」—— 修 MC-207916。
 *
 * <h2>原版把声音吞在哪</h2>
 *
 * <p>1.21.11 里点燃 TNT 不走 {@code FlintAndSteelItem#useOn}，而是由方块自己的
 * {@code TntBlock#useItemOn} 处理：手上是打火石 / 火焰弹就 {@code prime(...)}，
 * 成功后只播放 {@code TNT_PRIMED}（「嘶——」），<b>不播放物品自己的使用音效</b>
 * （{@code FLINTANDSTEEL_USE} / {@code FIRECHARGE_USE}），所以少了「咔哒」那一下。</p>
 *
 * <p>对比两件物品自己的实现：打火石点营火 / 蜡烛 / 放火时都会
 * {@code level.playSound(player, pos, FLINTANDSTEEL_USE, BLOCKS, 1.0F, 0.8F + rand * 0.4F)}；
 * 火焰弹的 {@code playSound} 是 {@code 1.0F, 1.0F + (rand - rand) * 0.2F}。本 mixin
 * 在 TNT 的 {@code useItemOn} 返回后按同样的参数补播一次。</p>
 *
 * <h2>为什么只在客户端播</h2>
 *
 * <p>{@code useItemOn} 在客户端会被预测执行一次（{@code MultiPlayerGameMode#performUseItemOn}），
 * 服务端随后也会执行。用 {@code level.isClientSide()} 过滤后：</p>
 *
 * <ul>
 *   <li>联机：只有本机客户端播，不会和服务端下发的任何声音叠成两份；</li>
 *   <li>单人：集成服务端的 {@code ServerLevel} 被过滤掉，同样只播一次。</li>
 * </ul>
 *
 * <p>只有返回结果 {@code consumesAction()} 为真（真的点了 TNT）才补声音；
 * 服务端拒绝 / {@code tntExplodes=false} 导致的 {@code PASS} 不会误响。</p>
 */
@Mixin(TntBlock.class)
public abstract class TntBlockMixin
{
    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void xtweak$playItemSoundWhenIgnitingTnt(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (XTweakConfigs.Features.TNT_IGNITE_SOUND_FIX.getBooleanValue() == false)
        {
            return;
        }

        if (level.isClientSide() == false)
        {
            return;
        }

        InteractionResult result = cir.getReturnValue();

        if (result == null || result.consumesAction() == false)
        {
            return;
        }

        RandomSource random = level.getRandom();

        if (stack.is(Items.FLINT_AND_STEEL))
        {
            level.playLocalSound(pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F,
                    0.8F + random.nextFloat() * 0.4F, false);
        }
        else if (stack.is(Items.FIRE_CHARGE))
        {
            level.playLocalSound(pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F,
                    1.0F + (random.nextFloat() - random.nextFloat()) * 0.2F, false);
        }
    }
}
