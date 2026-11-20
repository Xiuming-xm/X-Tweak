package ink.xiuming.xtweak.mixin.opt;

import java.util.concurrent.TimeoutException;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.netty.channel.ChannelHandlerContext;
import ink.xiuming.xtweak.feature.opt.ConnectionTimeoutGuard;
import net.minecraft.network.Connection;

@Mixin(Connection.class)
public abstract class ConnectionTimeoutMixin
{
    @Inject(method = "exceptionCaught", at = @At("HEAD"), cancellable = true)
    private void xtweak$ignoreReadTimeout(ChannelHandlerContext context, Throwable cause, CallbackInfo ci)
    {
        if (ConnectionTimeoutGuard.shouldIgnore(cause))
        {
            ci.cancel();
        }
    }
}
