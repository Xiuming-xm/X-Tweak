package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.player.LocalPlayer;

/**
 * 「死亡重生」的时机钩子（需求 #19）—— 修掉「跨维度飞行失效」的<b>主动通道之二</b>。
 *
 * <p>javap 实测 {@code LocalPlayer.respawn()} 是 {@code public void respawn()}
 * （不带参数），它在客户端重生流程里被调用，位置与 {@code Minecraft.setLevel}
 * 各自独立，所以这里再补一处：两条时机钩子都指向同一个
 * {@link LocalFlightState#onLevelOrPlayerChanged()}，幂等、重复调用无副作用。</p>
 *
 * <p>「只记一个弱引用」那种做法在这一点上什么都没做：{@code WeakReference<LocalPlayer>} 在重生后仍然指着旧实例，
 * {@code isClientFlying} 从此恒为 false，
 * 而 {@code toggleFlight()} 又只认按键 —— 于是「死一次 / 换个维度，飞行就没了」。
 * 本实现把「用户想飞」与「哪个实例」彻底解耦，因此这里只需要重建实例身份。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalFlightRespawnGuardMixin
{
    @Inject(method = "respawn", at = @At("TAIL"))
    private void xtweak$localFlightRespawn(CallbackInfo ci)
    {
        LocalFlightState.onLevelOrPlayerChanged();
    }
}
