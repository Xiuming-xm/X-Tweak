package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.opt.ProtocolErrorGuard;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;

/**
 * <b>禁用网络协议错误</b>第二层：客户端监听器的 {@code onPacketError} 不再升级成断开。
 *
 * <p>靶子：{@code ClientCommonPacketListenerImpl.onPacketError(Packet, Exception)}
 * （javap 实测，public）。原版在这里把「某个包处理出错」写进断线原因并断开；
 * 开关打开时直接取消，改由 {@link ProtocolErrorGuard} 记一条日志。</p>
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ProtocolErrorListenerMixin
{
    @Inject(method = "onPacketError", at = @At("HEAD"), cancellable = true)
    private void xtweak$ignorePacketError(Packet<?> packet, Exception exception, CallbackInfo ci)
    {
        if (ProtocolErrorGuard.isEnabled())
        {
            ProtocolErrorGuard.onIgnored("监听器", exception);
            ci.cancel();
        }
    }
}
