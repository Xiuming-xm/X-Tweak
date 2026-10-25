package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.display.DragonEggTeleportHighlight;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;

/**
 * <b>「龙蛋瞬移高亮」的落点识别</b>：{@code ClientPacketListener#handleBlockUpdate} 的 HEAD。
 *
 * <p>龙蛋瞬移在客户端不会改方块（{@code DragonEggBlock#teleport} 的客户端分支只撒粒子），
 * 新位置只能从服务端的方块更新包里读到。这里把「位置 + 新状态」交给
 * {@link DragonEggTeleportHighlight}，由它判断是不是刚刚右键的那颗蛋、要不要高亮。</p>
 *
 * <p>客户端包处理在主线程执行（原版 {@code PacketUtils.ensureRunningOnSameThread}），
 * 所以在这里直接读 {@code Minecraft.level}、发聊天栏消息是安全的。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class DragonEggPacketMixin
{
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void xtweak$onBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci)
    {
        if (packet == null)
        {
            return;
        }

        DragonEggTeleportHighlight.onBlockUpdate(packet.getPos(), packet.getBlockState());
    }
}
