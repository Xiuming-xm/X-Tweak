package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraAutoSwitch;
import net.minecraft.client.player.LocalPlayer;

/**
 * <b>鞘翅无限耐久 · 起飞的注入点</b> —— 挂在 {@code LocalPlayer.aiStep()} 里
 * vanilla 调 {@code tryToStartFallFlying()} 的<b>前一条指令</b>。
 *
 * <h2>为什么这个点是对的（javap 实测，1.21.11 官方映射）</h2>
 *
 * <pre>
 * public void aiStep();                       // net.minecraft.client.player.LocalPlayer
 *   ...
 *   640-662: （jump() &amp;&amp; !flag6 &amp;&amp; !flag1）
 *   663: invokevirtual onClimbable()Z
 *   666: ifne 694
 *   669: aload_0
 *   670: invokevirtual tryToStartFallFlying()Z   ← ★ 本 mixin 注入在它之前
 *   673: ifeq 694
 *   676: ... new ServerboundPlayerCommandPacket(this, Action.START_FALL_FLYING)
 *   691: invokevirtual ClientPacketListener.send(Packet)
 *   694: ... isFallFlying() → wasFallFlying
 * </pre>
 *
 * <p>{@code tryToStartFallFlying} 在整个 {@code LocalPlayer} 里<b>只出现这一次</b>，
 * 所以不需要 {@code ordinal}，注入点唯一、精确。</p>
 *
 * <p>⚠️ {@code xtweak-common.mixins.json} 是 {@code "required": true} +
 * {@code defaultRequire: 1}：这个注入点一旦匹配不上，<b>游戏直接崩</b>。
 * 因此 {@code target} 里的 owner 必须是 {@code LocalPlayer} 而不是它的父类
 * {@code Player} —— javac 对 {@code this.tryToStartFallFlying()} 发出的 owner
 * 就是<b>调用点所在类的静态类型</b>（javap 里省掉 owner 前缀 = 与当前类相同）。
 * 这里写成 {@code Lnet/minecraft/client/player/LocalPlayer;tryToStartFallFlying()Z}。</p>
 *
 * <p>注入体只调 {@link ElytraAutoSwitch#onTryStartFallFlying}，它自己判开关、判是否在空中、
 * 判胸甲槽是否已经能滑翔，关闭时第一行就返回 —— 对原版 tick 没有可观测影响。
 * <b>它不发任何包</b>：换装点击排在 vanilla 的 {@code START_FALL_FLYING} 之前，
 * 由同一个 TCP 连接保序，见 {@link ElytraAutoSwitch} 类注释第 2 节。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerElytraSwitchMixin
{
    @Inject(method = "aiStep()V", at = @At(value = "INVOKE", shift = At.Shift.BEFORE,
            target = "Lnet/minecraft/client/player/LocalPlayer;tryToStartFallFlying()Z"))
    private void xtweak$elytraAutoSwitch(CallbackInfo ci)
    {
        ElytraAutoSwitch.onTryStartFallFlying((LocalPlayer) (Object) this);
    }
}
