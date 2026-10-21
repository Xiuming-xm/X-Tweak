package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalNoFall;
import net.minecraft.client.player.LocalPlayer;

/**
 * 「落地无伤」的<b>发包窗口</b>（需求 #19 第 1 项，v3）。
 *
 * <h2>它为什么必须是「改移动包」而不是「拦伤害结算」</h2>
 *
 * <p>1.21.11 的客户端<b>根本不结算摔落伤害</b>，所以「拦 {@code hurt} / {@code causeFallDamage}」
 * 这一类注入点在客户端是死路（javap 实测）：</p>
 * <ul>
 *   <li>{@code Entity.hurt(DamageSource, float)} 偏移 6-27：
 *       只有 {@code level instanceof ServerLevel} 才调 {@code hurtServer}，否则直接 {@code return}；
 *       而 {@code ClientLevel extends Level}（<b>不是</b> {@code ServerLevel}）。</li>
 *   <li>{@code LivingEntity.checkFallDamage(...)} 偏移 19-22：
 *       {@code instanceof ServerLevel} / {@code ifeq 284}，伤害分支整段被服务端判断挡住。</li>
 *   <li>客户端 {@code Entity.checkFallDamage} 只累加 / 清零本地 {@code fallDistance}，不产生伤害。</li>
 * </ul>
 *
 * <p>所以唯一能影响服务端伤害的手段，是让<b>我们自己发出去的移动包</b>带上
 * {@code onGround = true}，让服务端把它的 {@code fallDistance} 清掉。</p>
 *
 * <h2>v3：本 mixin 只负责「开窗 / 关窗」，改包的是 {@code LocalFlightFallGroundMixin}</h2>
 *
 * <p>靶子方法是 {@code LocalPlayer.sendPosition()}：</p>
 * <pre>
 * javap -p LocalPlayer        →  private void sendPosition();
 * javap -p -c LocalPlayer     →  其中 onGround() 被现场读取 5 次：偏移 161 / 195 / 233 / 280 / 350
 * </pre>
 * <p>它们<b>不从任何局部变量取值</b>，所以没有可以改的局部变量；
 * 要么写实体状态（v1 / v2 的做法，会污染本地物理），
 * 要么改这 5 次 {@code onGround()} 调用的返回值（v3 的做法，见
 * {@code LocalFlightFallGroundMixin}）。</p>
 *
 * <p>本 mixin 的职责只有一件：把「现在正在发包」这件事告诉
 * {@link LocalNoFall#setSendingPosition(boolean)}，让那个
 * {@code @Redirect} 能精确地只在这 5 次调用上生效。</p>
 *
 * <h2>靶子确认（javap -p -c，1.21.11 官方映射）</h2>
 *
 * <ul>
 *   <li>{@code net.minecraft.client.player.LocalPlayer} 的类声明是
 *       {@code public class LocalPlayer extends AbstractClientPlayer} —— <b>class</b>
 *       （不是 interface），所以本 mixin 写成 {@code abstract class}。</li>
 *   <li>该类里名为 {@code sendPosition} 的方法<b>只有 1 个</b>
 *       （{@code private void sendPosition();}）。这里仍然把<b>完整描述符</b>写进
 *       {@code method}（硬约束 2 的要求），免得以后原版加重载时匹配到别的方法。</li>
 *   <li>靶子方法是 {@code void}，所以回调收 {@code CallbackInfo}（硬约束 2）。</li>
 *   <li>两处注入都只写 {@code @At("HEAD")} / {@code @At("RETURN")} —— <b>没有
 *       {@code target = "Lnet/minecraft/..."}</b>（硬约束 4）；
 *       {@code HEAD} 与 {@code RETURN} 在同一方法里各天然唯一，<b>不需要 ordinal</b>。</li>
 * </ul>
 *
 * <p><b>为什么要两个出口都收，而不是用 {@code @At("RETURN")} 一处收</b>：
 * {@code sendPosition()} 的字节码里有<b>两处</b> {@code return} —— 偏移 10 的早退
 * （{@code if (!connection.hasClientLoaded()) return;}）与偏移 293 的正常出口
 * （javap 偏移 364-372 之后还有 {@code options} 那段，真正的 {@code return} 在其后）。
 * 注入器在同一个 {@code method} 上写两遍 {@code @At("RETURN")} 会命中<b>同一个</b>注入点、
 * 造成重复回调；所以「关窗」用一个独立的、同时挂在 {@code HEAD} 上的
 * {@code @Inject}，它在每次进入时先把上一次可能残留的窗口清掉 —— 效果等价于
 * 「异常路径也不会留窗」（{@code sendPosition} 是本 tick 内同步执行完的，
 * 下一次进入时清掉即可，中间不会有别的代码读 {@code onGround()}）。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalFlightFallGuardMixin
{
    /**
     * 进入 {@code sendPosition()}：先清掉可能残留的窗口，再打开新窗口。
     *
     * <p>「先清」这一句是为了异常兜底：万一上一次 {@code sendPosition()} 在
     * 关窗前抛了异常，窗口会一直为真，从而污染之后所有本地 {@code onGround()} 读取
     * —— 那正是 v1 / v2 手感问题的另一种形态。每次进入时无条件清理即可根除。</p>
     */
    @Inject(method = "sendPosition()V", at = @At("HEAD"))
    private void xtweak$localFlightOpenSendWindow(CallbackInfo ci)
    {
        LocalNoFall.setSendingPosition(false);
        LocalNoFall.setSendingPosition(true);
    }

    /** 正常离开 {@code sendPosition()}：关闭窗口。 */
    @Inject(method = "sendPosition()V", at = @At("RETURN"))
    private void xtweak$localFlightCloseSendWindow(CallbackInfo ci)
    {
        LocalNoFall.setSendingPosition(false);
    }
}
