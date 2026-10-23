package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.Minecraft;

/**
 * <b>「无冷却弩 · 瞬间装填」的真正落点</b>：{@code Minecraft.startUseItem()}（intermediary
 * {@code method_1583}，javap 实测 {@code private void}）的 HEAD。
 *
 * <h2>为什么必须在这里（实机两次失败的教训）</h2>
 *
 * <ul>
 *   <li><b>不能自己调 {@code CrossbowItem.performShooting}</b>：那是纯客户端本地调用，
 *       不发 {@code ServerboundUseItemPacket}，服务端不知道你射了 ——
 *       实机表现就是"长按也射不出去"（客户端自己以为射了，服务端没认）。</li>
 *   <li><b>不能每 tick 主动 {@code useItem} 补装填</b>：原版起手后立刻因"使用键未按下"
 *       取消 ⇒ 反复起手/取消 = 抽搐。</li>
 * </ul>
 *
 * <p>正确姿势：在<b>原版正要开始使用物品之前</b>，先把弩补成"已装填"
 * （{@code tryLoadProjectiles} 写入组件，不进入任何使用状态）。
 * 于是紧接着的原版 {@code use} 立刻命中它的"已装填 ⇒ performShooting"分支，
 * <b>由原版自己发包</b>，服务端正常结算 —— 我们只是把"装填"这一步提前做了。</p>
 *
 * <p>只在客户端、只在持弩时动作；开关关掉时一行不改。</p>
 */
@Mixin(Minecraft.class)
public abstract class CrossbowInstantLoadMixin
{
    @Inject(method = "method_1583", at = @At("HEAD"), remap = false, require = 0)
    private void xtweak$preloadBeforeUse(CallbackInfo ci)
    {
        CrossbowNoCooldown.preloadHeldCrossbow((Minecraft) (Object) this);
    }
}