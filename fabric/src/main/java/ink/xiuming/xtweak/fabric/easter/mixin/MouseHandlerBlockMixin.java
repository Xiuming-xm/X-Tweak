package ink.xiuming.xtweak.fabric.easter.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;

import ink.xiuming.xtweak.feature.easter.GlitchState;

/**
 * 污染区域屏蔽鼠标：噪域盖住屏幕上哪块区域，那块区域里的界面点击与滚轮就不再生效。
 *
 * <p>挂在 {@link MouseHandler} 的 {@code onButton} / {@code onScroll} 入口，所以对所有
 * {@code Screen}（原版、malilib、其它模组）一致生效。鼠标被游戏抓取（没开界面）时不拦，
 * 游戏内的攻击/右键仍由 {@link GlitchState#shouldBlock} 负责。</p>
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerBlockMixin
{
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void xtweak$blockPollutionButton(long window, MouseButtonInfo info, int action, CallbackInfo ci)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.getWindow() == null)
        {
            return;
        }

        MouseHandler self = (MouseHandler) (Object) this;

        if (GlitchState.isScreenPointBlocked(minecraft,
                self.getScaledXPos(minecraft.getWindow()),
                self.getScaledYPos(minecraft.getWindow())))
        {
            ci.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void xtweak$blockPollutionScroll(long window, double xOffset, double yOffset, CallbackInfo ci)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.getWindow() == null)
        {
            return;
        }

        MouseHandler self = (MouseHandler) (Object) this;

        if (GlitchState.isScreenPointBlocked(minecraft,
                self.getScaledXPos(minecraft.getWindow()),
                self.getScaledYPos(minecraft.getWindow())))
        {
            ci.cancel();
        }
    }
}
