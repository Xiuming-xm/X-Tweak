package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShulkerExtraction;
import ink.xiuming.xtweak.feature.containerfill.ContainerFillSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

@Mixin(Minecraft.class)
public abstract class MinecraftSetScreenMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void xtweak$containerFillSuppressScreen(Screen screen, CallbackInfo ci)
    {
        if (ContainerFillSession.shouldSuppressScreen(screen))
        {
            ci.cancel();

            return;
        }

        // 兜底：潜影盒取物的静默菜单不允许任何路径再渲染成界面。
        if (screen instanceof AbstractContainerScreen<?> containerScreen
                && containerScreen.getMenu() != null
                && ShulkerExtraction.shouldSuppressScreen(containerScreen.getMenu().containerId))
        {
            ci.cancel();
        }
    }
}
