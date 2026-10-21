package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.SelfActionGuard;
import ink.xiuming.xtweak.feature.piston.PbBreaker;
import net.minecraft.client.Minecraft;

/**
 * 「活塞强制破坏」运行期间的<b>玩家攻击输入保险</b>。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>单格破方块核心是「客户端自己按节拍调用挖掘入口」来挖活塞的。原版玩家按住左键时，
 * {@code Minecraft.startAttack} / {@code continueAttack} 每 tick 都会用<b>准星指着的方块</b>
 * 调一次挖掘 —— 那通常是目标方块本身。于是客户端刚设好的「正在挖活塞」状态被覆盖成
 * 「正在挖目标」，进度永远走不完，整个装置卡死。</p>
 *
 * <p>所以：核心挖活塞 / 清理残留期间，直接拦掉玩家的攻击输入。松开后一切照常，
 * 不影响其它任何场景。</p>
 *
 * <p><b>不拦自己人</b>：带 {@link SelfActionGuard} 凭证的动作（状态机自己发起的挖掘、
 * 清理）直接放行。目前状态机是绕过这两个入口直接调 {@code gameMode} 的，这里再加一道
 * 放行只是防御 —— 未来若有路径经过玩家输入入口，也不会被自己的守卫拦住。</p>
 *
 * <h2>只拦「本模组自己正在操作」的窗口</h2>
 *
 * <p>{@link PbBreaker#shouldBlockPlayerAttack()} 为 true 的窗口只有两个：</p>
 * <ol>
 *   <li>正在挖活塞（否则玩家一按左键就覆盖挖掘目标）；</li>
 *   <li>替换活塞刚放好的极短保护窗口，且准星正指着它（防止原版立刻把新活塞挖掉）。</li>
 * </ol>
 */
@Mixin(Minecraft.class)
public abstract class PbAttackGuardMixin
{
    /** 拦下「按下左键」的第一次攻击。 */
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void pb$guardStartAttack(CallbackInfoReturnable<Boolean> cir)
    {
        // 本模组自己发起的动作（带凭证）一律放行：状态机的清理挖掘绝不能
        // 被自己的攻击守卫拦掉，否则「拉杆拆不掉」会再换一种形式复现。
        if (SelfActionGuard.isOwned())
        {
            return;
        }

        if (PbBreaker.shouldBlockPlayerAttack())
        {
            cir.setReturnValue(Boolean.FALSE);
        }
    }

    /** 拦下「按住左键」的连续挖掘。 */
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void pb$guardContinueAttack(boolean down, CallbackInfo ci)
    {
        if (SelfActionGuard.isOwned())
        {
            return;
        }

        if (PbBreaker.shouldBlockPlayerAttack())
        {
            ci.cancel();
        }
    }
}
