package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.containerfill.ContainerFillSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 「容器填充」静默开箱的第二道保险：任何路径试图把「我方静默菜单」的容器界面设到屏幕上，
 * 直接在 {@code Minecraft.setScreen} 的 HEAD 取消。
 *
 * <p>只拦 containerId 属于当前静默会话的容器界面；玩家自己打开的背包/其它界面不受影响，
 * 由 {@link ink.xiuming.xtweak.feature.containerfill.ContainerFill} 检测到后主动中止操作。</p>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftSetScreenMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void xtweak$containerFillSuppressScreen(Screen screen, CallbackInfo ci)
    {
        if (ContainerFillSession.shouldSuppressScreen(screen))
        {
            ci.cancel();
        }
    }
}
