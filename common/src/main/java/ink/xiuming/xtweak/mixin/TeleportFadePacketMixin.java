package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.display.TeleportFade;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

/**
 * <b>传送淡入淡出的扣包点</b>：{@code ClientPacketListener.handleMovePlayer} 的 HEAD。
 *
 * <p>这个方法就是「服务端下发 {@code ClientboundPlayerPositionPacket}（传送/位置纠正）」的处理器
 * （{@code method_11157(net.minecraft.class_2708)}，全类只有 1 个重载；
 * 本工程 {@code CreativeNoBlockCollisionPacketMixin} 里有它的 javap 依据）。</p>
 *
 * <h2>为什么这次要 {@code ci.cancel()}</h2>
 *
 * <p>目标顺序是「相机停在原地 → 淡入 → 转移 → 淡出」，所以位置包<b>不能</b>在这里就处理掉：
 * 先扣住（cancel），等 {@link TeleportFade} 在淡入到全黑那一刻再把包<b>原样交回</b>
 * {@link ClientPacketListener#handleMovePlayer(ClientboundPlayerPositionPacket)} ——
 * 写的还是原版那套逻辑（坐标 + 接受传送回执 + 位置重报），只是晚了几百毫秒。</p>
 *
 * <p>开关关闭、淡入时长为 0、或还没进世界时，{@link TeleportFade#holdTeleport} 返回
 * {@code false}，本注入什么都不做 —— 逐字节等价于原版。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class TeleportFadePacketMixin
{
    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void xtweak$teleportFade(ClientboundPlayerPositionPacket packet, CallbackInfo ci)
    {
        if (TeleportFade.holdTeleport(packet))
        {
            // 先扣住：相机停在旧位置（脚下还是旧区块），由 TeleportFade 在淡入结束时放行。
            ci.cancel();
        }
    }
}