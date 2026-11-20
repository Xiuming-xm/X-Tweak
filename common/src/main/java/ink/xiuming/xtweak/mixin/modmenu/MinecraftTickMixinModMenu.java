package ink.xiuming.xtweak.mixin.modmenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ModListScrollMemoryFeature;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MinecraftTickMixinModMenu
{
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void xtweak$modListScrollMemoryTick(CallbackInfo ci)
    {
        ModListScrollMemoryFeature.onClientTick();
    }
}
