package ink.xiuming.xtweak.mixin.opt;

import java.util.concurrent.TimeoutException;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.netty.channel.ChannelHandlerContext;
import ink.xiuming.xtweak.feature.opt.ConnectionTimeoutGuard;
import net.minecraft.network.Connection;

/**
 * <b>禁用连接超时</b>。
 *
 * <p>靶子：{@code Connection.exceptionCaught(ChannelHandlerContext, Throwable)}（javap 实测存在）。</p>
 *
 * <p>只在 {@link TimeoutException} 且开关打开时取消 —— 即「对面一段时间没说话，不因此断开连接」。
 * 其它异常（真正的解码错误、连接被重置等）仍交给原版处理，所以这不是无差别吞异常。
 * 开关关闭时回调直接返回，原版逻辑一行不改。</p>
 */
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
