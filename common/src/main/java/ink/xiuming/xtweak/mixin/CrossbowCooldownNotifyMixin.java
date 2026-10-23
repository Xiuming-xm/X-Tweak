package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;

/**
 * <b>「无冷却弩」子项：服务端冷却可视化</b>。
 *
 * <p>靶点：{@code ClientPacketListener.handleItemCooldown(ClientboundCooldownPacket)}
 * （javap 实测 {@code method_11087}，包 {@code class_2656} 的记录组件是
 * {@code cooldownGroup()} = 冷却组 id、{@code duration()} = 时长 tick）。</p>
 *
 * <p>{@code ClientboundCooldownPacket} 是<b>服务端权威</b>的冷却通知 —— 它是判断
 * "无冷却弩到底有没有被服务端接受"的唯一诚实信号：收到包说明服务端仍然记了冷却
 * （功能只改善了本地手感），收不到说明服务端也没记（真正生效）。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class CrossbowCooldownNotifyMixin
{
    @Inject(method = "handleItemCooldown", at = @At("HEAD"), require = 0)
    private void xtweak$onServerCooldown(ClientboundCooldownPacket packet, CallbackInfo ci)
    {
        CrossbowNoCooldown.diag("服务端冷却包", null);
        if (packet == null)
        {
            return;
        }

        try
        {
            CrossbowNoCooldown.onServerCooldown(packet.cooldownGroup(), packet.duration());
        }
        catch (Throwable ignored)
        {
            // 纯提示，出错也不能影响包处理。
        }
    }
}