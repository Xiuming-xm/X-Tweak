package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.EyeStrongholdHudRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 末影之眼定位要塞 —— <b>HUD 绘制钩子</b>（需求 #18「可选渲染一个指示」）。
 *
 * <h2>注入点考证（javap -p -c 实测 1.21.11 官方映射 jar）</h2>
 * <pre>
 * public class net.minecraft.client.gui.Gui {                 // 是 class，不是 interface
 *     public void render(net.minecraft.client.gui.GuiGraphics, net.minecraft.client.DeltaTracker);
 * }
 * </pre>
 * <p>该方法字节码里共有 <b>2 个 {@code return}</b>：偏移 {@code 13}（
 * {@code screen instanceof LevelLoadingScreen} 的提前返回）与偏移 {@code 181}
 * （方法末尾，方法体最后一条指令）。{@code @At("TAIL")} 的语义是
 * 「<b>方法末尾</b>那个 return」—— 它匹配的是「后面不再有可返回指令」的 RETURN，
 * 所以候选<b>唯一</b>就是偏移 181 那个，{@code defaultRequire: 1} 下既不会
 * 「找不到」也不会「撞多候选」。</p>
 *
 * <p>用完整描述符而不是裸方法名，是为了防止 {@code render} 将来出现重载
 * （1.21.11 里 {@code Gui.render} 只有这一个，javap 实测；写全描述符更稳），
 * 且同样不涉及 {@code target = "Lnet/minecraft/..."}。</p>
 *
 * <p>与工程里其它 {@code Gui} mixin（{@code GuiMixin} /
 * {@code RidingBarsGuiMixin}）的关系：它们各自 Redirect / ModifyVariable
 * 到 {@code renderHearts} / {@code nextContextualInfoState} 等<b>别的方法</b>上，
 * 与本类的 TAIL 注入点既不重叠也不冲突；Mixin 允许多个 mixin 类注入同一个目标类。</p>
 *
 * <h2>为什么在这里画</h2>
 * <p>TAIL 意味着原版 HUD（含聊天栏、字幕、Boss 条）都已经画完，
 * 我们画在最上层，不会被任何原版元素盖掉；{@code hideGui}（F1）时原版
 * {@code Gui.render} 会提前 return 到字幕分支，但我们的面板仍会画 ——
 * 这一点与工程其它 HUD 功能一致（HUD 面板有独立开关，玩家可以自己关）。</p>
 *
 * <p>纯绘制：不改任何状态、不发包、不碰服务端。</p>
 */
@Mixin(Gui.class)
public abstract class EyeStrongholdHudMixin
{
    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("TAIL"))
    private void xtweak$eyeStrongholdHud(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci)
    {
        EyeStrongholdHudRenderer.render(graphics);
    }
}
