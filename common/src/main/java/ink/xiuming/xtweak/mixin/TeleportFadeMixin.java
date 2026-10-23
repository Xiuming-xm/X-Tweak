package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.display.TeleportFade;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

/**
 * <b>传送淡入淡出</b>的绘制入口：{@code Gui.render(GuiGraphics, DeltaTracker)} 的 <b>TAIL</b>。
 *
 * <p>选 TAIL 的理由：HUD 全部画完之后才是「最上层」，这样遮罩能盖住血条/物品栏/聊天框，
 * 视觉上才是「整个视野黑下去」。纯绘制，不改任何状态。</p>
 *
 * <p>注入写法照抄本工程已有的 {@code EyeStrongholdHudMixin}（同一个方法、同一个位置）。</p>
 */
@Mixin(Gui.class)
public abstract class TeleportFadeMixin
{
    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("TAIL"))
    private void xtweak$teleportFade(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci)
    {
        TeleportFade.render(graphics);
    }
}
