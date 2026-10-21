package ink.xiuming.xtweak.mixin.debug;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.debug.MiningTimeDisplay;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;

/**
 * <b>挖掘计时的事件源</b>（给「显示挖掘耗时」用）。
 *
 * <h2>为什么不能只轮询 {@code isDestroying}</h2>
 *
 * <p>上一版在每 tick 尾部读 {@code MultiPlayerGameMode.isDestroying}，
 * 结果「用镐子秒破的方块不显示耗时」。原因是秒破（单 tick 挖穿）的时序：</p>
 *
 * <pre>
 * tick N:
 *   startDestroyBlock(pos)      ← 内部 predict，进度直接到 1.0
 *   ... 同一次调用里就调用 destroyBlock 完成 ...
 *   isDestroying 一直没机会被我们读到 true
 * tick N 末尾（我们的轮询点）: isDestroying == false  ⇒ 判定"没在挖"
 * </pre>
 *
 * <p>也就是说「正在挖」这个状态在秒破场景下<b>持续时间为 0 个 tick 边界</b>，
 * 轮询天然看不到。必须换成<b>事件驱动</b>：直接钩原版的两个入口。</p>
 *
 * <h2>做法</h2>
 *
 * <p>用 {@code @Inject} 在 {@code startDestroyBlock} / {@code continueDestroyBlock}
 * 的 HEAD 与 RETURN 各打一次点，把「进入挖掘」与「这次调用结束」告诉
 * {@link MiningTimeDisplay}，由它自己累计 tick 并判定完成。</p>
 *
 * <p>这样：</p>
 * <ul>
 *   <li><b>秒破</b>：HEAD 记为开始 → RETURN 时发现进度已满/方块已空 ⇒ <b>立刻结算</b>（耗时 1 tick）；</li>
 *   <li><b>慢慢挖</b>：HEAD 记开始，每 tick 的 continue 都推进 → 完成时结算；</li>
 *   <li><b>挖到一半松手</b>：下一 tick 没有 continue 到来 ⇒ 由 tick 回调检测「超过 N tick 没推进」超时丢弃
 *       （或者由 {@code stopDestroyBlock} 明确告知）。</li>
 * </ul>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MiningTimeDisplayMixin
{
    /**
     * 开始挖一个新方块（原版在这里记录 {@code destroyBlockPos} 并重置进度）。
     *
     * @param pos    目标方块
     * @param face   命中面
     * @param cir    原版返回值
     */
    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void xtweak$onStartDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.onStartDestroy(pos);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 观测功能绝不影响原版挖掘。
        }
    }

    /**
     * 开始挖掘之后：秒破会在这一次调用里就完成，所以这里立刻检查一次是否已结束。
     */
    @Inject(method = "startDestroyBlock", at = @At("RETURN"))
    private void xtweak$afterStartDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.afterDestroyCall();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 同上
        }
    }

    /**
     * 继续挖（每 tick 调用）。秒破也可能发生在第一次 continue 里，所以 HEAD 记目标、
     * RETURN 检查是否已完成。
     */
    @Inject(method = "continueDestroyBlock", at = @At("HEAD"))
    private void xtweak$onContinueDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.onContinueDestroy(pos);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 同上
        }
    }

    /** 这次 continue 调用之后：检查方块是否已经被挖掉。 */
    @Inject(method = "continueDestroyBlock", at = @At("RETURN"))
    private void xtweak$afterContinueDestroy(net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction face,
            CallbackInfoReturnable<Boolean> cir)
    {
        try
        {
            MiningTimeDisplay.afterDestroyCall();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 同上
        }
    }

    /** 明确停止挖掘（松手 / 切物品 / 打开界面）。 */
    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void xtweak$onStopDestroy(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci)
    {
        try
        {
            MiningTimeDisplay.onStopDestroy();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 同上
        }
    }
}
