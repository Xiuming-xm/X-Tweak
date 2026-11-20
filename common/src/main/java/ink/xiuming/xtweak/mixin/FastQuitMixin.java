package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.FastQuit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

@Mixin(Minecraft.class)
public abstract class FastQuitMixin
{
    @Redirect(
            require = 0,
            method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/server/IntegratedServer;isShutdown()Z"))
    private boolean xtweak$fastQuit(IntegratedServer server)
    {
        return FastQuit.shouldStopWaiting(server);
    }
}
