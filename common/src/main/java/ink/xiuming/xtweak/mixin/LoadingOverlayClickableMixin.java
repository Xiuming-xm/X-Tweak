package ink.xiuming.xtweak.mixin;

import java.util.Optional;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ClickableLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayClickableMixin
{
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private ReloadInstance reload;

    @Shadow
    @Final
    private Consumer<Optional<Throwable>> onFinish;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void xtweak$detachForClickableLoading(CallbackInfo ci)
    {
        if (ClickableLoading.isEnabled() == false)
        {
            return;
        }

        if (ClickableLoading.begin(this.reload, this.onFinish) == false)
        {
            return;
        }

        this.minecraft.setOverlay(null);
    }
}