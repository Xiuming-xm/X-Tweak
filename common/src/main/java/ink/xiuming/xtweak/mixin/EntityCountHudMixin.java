package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.EntityCountHudRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 实体数量显示 —— <b>HUD 绘制钩子</b>。
 *
 * <h2>注入点</h2>
 * <p>与 {@code EyeStrongholdHudMixin} 完全一致：{@code Gui.render(GuiGraphics, DeltaTracker)}
 * 的 {@code @At("TAIL")}。该方法只有一个末尾 RETURN，{@code defaultRequire: 1} 下候选唯一；
 * 用完整描述符而不是裸方法名，避免将来出现重载时撞多候选。</p>
 *
 * <p>TAIL 意味着原版 HUD 已全部画完，本面板在最上层，不会被快捷栏 / 聊天栏盖住。</p>
 *
 * <p>与 {@code EyeStrongholdHudMixin} 是<b>两个独立 mixin 类</b>：Mixin 允许同一个
 * 目标方法的多个 TAIL 注入，按登记顺序各自执行，互不覆盖。这样两个功能各自
 * 开关、各自让位给编辑界面，符合工程「一个功能一套注入」的约定。</p>
 *
 * <p>纯绘制：不遍历区块存储、不发包、不写世界状态。</p>
 */
@Mixin(Gui.class)
public abstract class EntityCountHudMixin
{
    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("TAIL"))
    private void xtweak$entityCountHud(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci)
    {
        EntityCountHudRenderer.render(graphics);
    }
}
