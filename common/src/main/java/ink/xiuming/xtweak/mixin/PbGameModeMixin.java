package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.SelfActionGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.piston.PbBreaker;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;

/**
 * 「活塞强制破坏」的<b>包序钩子</b>。
 *
 * <h2>为什么必须钩在这里</h2>
 *
 * <p>无头活塞特性要求在<b>同一 tick</b> 内让服务端按「断信号 → 挖掉活塞 → 放一台朝向目标的新活塞」
 * 的顺序处理。这三件事里有两次是「客户端预测触发的发包」，没法从一个普通的每 tick 回调里
 * 精确插进它们中间 —— 但原版有唯一一个必经点：</p>
 *
 * <ul>
 *   <li><b>{@code destroyBlock}</b>：慢速挖掘进度满、以及瞬间破坏特判，两条路径最终都调它。
 *       它的 HEAD 是「本次破坏还没发包」的最后时刻，正好用来<b>先切断拉杆</b>；</li>
 *   <li><b>{@code startPrediction}</b>：客户端预测系统的统一发包入口，方法返回时
 *       「断信号包 / 破坏包」都已经发出去了。它的 RETURN 是「紧跟在破坏包之后」的发包时机，
 *       正好用来<b>放替换活塞</b>。</li>
 * </ul>
 *
 * <p>两处都只做转发，真正的状态判断（是不是我们的目标、该不该处理）在
 * {@link PbBreaker} 里。这样本 mixin 只有一个职责：把「正确的时机」暴露出来。</p>
 *
 * <h2>为什么 {@code startPrediction} 的回调不接参数</h2>
 *
 * <p>回调只关心「一次预测刚发完」这件事，不需要预测系统的内部对象；Mixin 允许回调省略
 * 目标方法的参数。</p>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class PbGameModeMixin
{
    /**
     * 破坏开始之前：捕获场景并切断充能。
     *
     * <p>{@code pos} 是被挖的方块位置；{@link PbBreaker#onBlockBreakStarted(BlockPos)}
     * 只在「正在挖本轮装置里的那台活塞」时才做任何事，其余情况原样放行。</p>
     *
     * <p><b>凭证条件</b>：只有本模组自己发起的动作（{@link SelfActionGuard} 凭证）才继续往下走。
     * {@code destroyBlock} 是所有挖掘的公共出口 —— 玩家挖、其它功能挖、我们清理阶段挖自家
     * 活塞 / 拉杆都会经过它；不加这一条的话，清理时的挖掘会再次触发「断信号 + 放替换活塞」，
     * 状态机就会自己打断自己、永远清不完。</p>
     */
    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void pb$captureSceneAndCutPower(BlockPos pos, CallbackInfoReturnable<Boolean> cir)
    {
        if (SelfActionGuard.isOwned() == false)
        {
            // 凭证缺失是 P0 级异常：这里额外用「状态机正在挖这台活塞」做二次判据并记日志，
            // 既能证明是不是凭证丢了，又不会因为一次凭证异常就把「同 tick 放替换活塞」整条链跳过。
            if (PbBreaker.isMiningOurPiston(pos))
            {
                XtweakLog.warn("活塞强制破坏", "凭证", "destroyBlock HEAD 没有自主动作凭证（但正在挖本模组的活塞），仍捕获场景");
                PbBreaker.onBlockBreakStarted(pos);
            }

            return;
        }

        PbBreaker.onBlockBreakStarted(pos);
    }

    /**
     * 一次预测发包结束后：如果刚才是我们的破坏包，就在这里紧跟一台替换活塞。
     *
     * <p>断信号本身也会触发一次预测，{@link PbBreaker} 内部用「正在断信号」的标记
     * 跳过那次 RETURN，避免替换活塞被提前放置。</p>
     *
     * <p>同样只处理带凭证的预测：清理阶段挖自家方块的预测绝不能补放替换活塞。</p>
     */
    @Inject(method = "startPrediction", at = @At("RETURN"))
    private void pb$placeReplacementAfterBreakPacket(CallbackInfo ci)
    {
        if (SelfActionGuard.isOwned() == false)
        {
            if (PbBreaker.shouldPlaceReplacement())
            {
                XtweakLog.warn("活塞强制破坏", "凭证", "startPrediction RETURN 没有自主动作凭证（但有待放场景），仍补放替换活塞");
                PbBreaker.onPredictionSent();
            }

            return;
        }

        PbBreaker.onPredictionSent();
    }
}
