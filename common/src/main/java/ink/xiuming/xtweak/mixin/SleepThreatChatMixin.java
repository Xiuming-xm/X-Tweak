package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;

@Mixin(ChatListener.class)
public abstract class SleepThreatChatMixin
{
    @Inject(
            method = "handleSystemMessage(Lnet/minecraft/network/chat/Component;Z)V",
            at = @At("HEAD"))
    private void xtweak$sleepMonsterChatTrigger(Component message, boolean overlay, CallbackInfo ci)
    {
        SleepMonsterHighlight.onChatMessage(message);
    }
}
