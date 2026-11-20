package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class CrossbowUseReleaseMixin
{
    @org.spongepowered.asm.mixin.Unique
    private boolean xtweak$useWasDown;

    @Inject(method = "handleKeybinds", at = @At("TAIL"), require = 0)
    private void xtweak$onKeybinds(CallbackInfo ci)
    {
        Minecraft minecraft = (Minecraft) (Object) this;

        if (minecraft.options == null || minecraft.options.keyUse == null)
        {
            return;
        }

        boolean down = minecraft.options.keyUse.isDown();

        if (this.xtweak$useWasDown && down == false)
        {
            CrossbowNoCooldown.onUseKeyReleased();
        }

        this.xtweak$useWasDown = down;
    }
}