package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * 「关卡换了」的时机钩子（需求 #19）—— 修掉「跨维度飞行失效」的<b>主动通道之一</b>。
 *
 * <h2>为什么挂这里</h2>
 *
 * <p>换维度 / 死亡重生 / 重新进世界 / 换服务器，在客户端都会走到
 * {@code Minecraft.setLevel(ClientLevel)}（javap 实测签名
 * {@code public void setLevel(net.minecraft.client.multiplayer.ClientLevel)}）——
 * 这是「旧 {@code ClientLevel} 被换成新实例」的唯一收口，也是那套
 * 「弱引用里的 {@code LocalPlayer} 已经不再是 {@code Minecraft.player}」发生的那一刻。</p>
 *
 * <p>本 mixin 在 TAIL 调 {@link LocalFlightState#onLevelOrPlayerChanged()}：
 * 它<b>只重建实例级状态</b>（跟踪的玩家引用、能力改写时间戳、代发包标记），
 * <b>绝不清除用户的飞行意图</b> —— 意图必须跨维度活下来，这正是「只记一个弱引用」那种做法丢掉的那一半。
 * 随后同一帧的 {@code LocalPlayer.tick()} TAIL（{@code LocalFlightPlayerMixin}）
 * 会把意图重新施加到新实例上。</p>
 *
 * <p><b>为什么还要一个 {@code tick} 兜底通道</b>：{@code setLevel} 不是一个
 * 有文档保证的「玩家实例已就绪」时点（登录过程中玩家可能还没创建），
 * 而 {@code LocalFlightState.onClientTick()} 每 tick 做一次实例身份比较，
 * 因此即使这个钩子在某种加载顺序下漏掉了，最迟下一 tick 也会自愈。
 * 两条通道互不依赖，任一可用即可。</p>
 */
@Mixin(Minecraft.class)
public abstract class LocalFlightLevelGuardMixin
{
    @Inject(method = "setLevel", at = @At("TAIL"))
    private void xtweak$localFlightLevelChanged(ClientLevel level, CallbackInfo ci)
    {
        if (level == null)
        {
            return;
        }

        LocalFlightState.onLevelOrPlayerChanged();
    }
}
