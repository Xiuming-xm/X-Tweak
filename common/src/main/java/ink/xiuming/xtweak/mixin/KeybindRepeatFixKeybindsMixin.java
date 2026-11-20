package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.fix.KeybindRepeatFix;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class KeybindRepeatFixKeybindsMixin
{
    @Redirect(
            require = 0,
            method = "handleKeybinds",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_304;method_1436()Z",
                    ordinal = 14,
                    remap = false))
    private static boolean xtweak$capAttackClicks(KeyMapping mapping)
    {
        return KeybindRepeatFix.consumeCapped(mapping);
    }

    @Redirect(
            require = 0,
            method = "handleKeybinds",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_304;method_1436()Z",
                    ordinal = 15,
                    remap = false))
    private static boolean xtweak$capUseClicks(KeyMapping mapping)
    {
        return KeybindRepeatFix.consumeCapped(mapping);
    }
}
