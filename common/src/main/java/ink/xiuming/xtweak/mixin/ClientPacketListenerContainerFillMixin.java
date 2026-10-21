package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.containerfill.ContainerFillSession;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;

/**
 * 「容器填充」的静默开箱钩子。
 *
 * <p>把 {@code ClientPacketListener.handleOpenScreen} 里创建容器界面的
 * {@code MenuScreens.create(...)} 拦掉，改由 {@link ContainerFillSession} 手动建一份客户端菜单镜像
 * （不设 {@code Minecraft.screen}，所以玩家看不到 GUI），随后照常收内容包 / 点击 / 关闭。</p>
 *
 * <p>同时把内容包、单槽包与关闭包转给会话，驱动「等全量同步」「服务端关菜单」两条状态。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerContainerFillMixin
{
    /**
     * 不碰 {@code MenuScreens.create}（避免和其它模组的 {@code @Redirect} 冲突），
     * 只在原版已经建好菜单之后通知会话「服务端开的 containerId/type 是什么」。
     *
     * <p>GUI 的抑制交给 {@code MinecraftSetScreenMixin} 在 {@code setScreen} 阶段做：
     * 此时 {@code player.containerMenu} 已被原版设好，取消 {@code setScreen} 即可。</p>
     */
    @Inject(method = "handleOpenScreen", at = @At("TAIL"))
    private void xtweak$containerFillOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci)
    {
        ContainerFillSession.onOpenScreenPacket(packet.getContainerId(), packet.getType());
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void xtweak$containerFillContent(net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket packet,
            CallbackInfo ci)
    {
        ContainerFillSession.onContentPacket(packet.containerId());
    }

    @Inject(method = "handleContainerClose", at = @At("HEAD"))
    private void xtweak$containerFillClose(ClientboundContainerClosePacket packet, CallbackInfo ci)
    {
        ContainerFillSession.onClosePacket(packet.getContainerId());
    }
}
