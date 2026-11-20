package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ExploitProbeGuard;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenMixin
{
    @Shadow
    private SignText text;

    @Shadow
    @Final
    private String[] messages;

    @Inject(
            method = "<init>(Lnet/minecraft/world/level/block/entity/SignBlockEntity;ZZLnet/minecraft/network/chat/Component;)V",
            at = @At("RETURN"))
    private void xtweak$sanitizePrefilledSignLines(SignBlockEntity sign, boolean isFrontText, boolean filtered,
            Component title, CallbackInfo ci)
    {
        ExploitProbeGuard.sanitizeSignLines(this.messages, this.text, filtered);
    }
}
