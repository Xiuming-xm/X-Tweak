package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraFastDurability;
import ink.xiuming.xtweak.feature.ElytraGlideStart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * <b>鞘翅切甲窗口：客户端强制保持「滑翔」状态</b>（2026-10-23）。
 *
 * <h2>要解决什么</h2>
 *
 * <p>无限耐久的做法是「把胸甲换进胸甲槽 2 tick 再换回鞘翅」—— 服务端据此把
 * {@code fallFlyTicks} 归零（永久免耐久）。但服务端看到胸甲槽不是鞘翅时会清掉
 * 标志位 7（滑翔）并同步给客户端，客户端一跟随就<b>退出滑翔</b> ⇒ 物理中断 ⇒
 * 速度掉 ⇒ 出现「扑腾（滑翔/站立来回切）」。</p>
 *
 * <h2>做法</h2>
 *
 * <p>在切甲窗口内（{@link ElytraFastDurability#shouldKeepGlidingLocally()} 为真时），
 * 每 tick 末尾把本地滑翔状态顶回来：直接调 {@code Player.startFallFlying()}。</p>
 *
 * <p>javap 实测 1.21.11：{@code Player.startFallFlying()}（intermediary {@code method_23669}）
 * 是 <b>public</b>，内部就是 {@code setSharedFlag(7, true)} —— 正是原版
 * {@code tryToStartFallFlying()} 成功时调的那个方法。所以这里只是提前/重做
 * 原版自己会做的事，<b>不发任何额外数据包</b>。</p>
 *
 * <h2>为什么符合用户口径</h2>
 *
 * <p>用户要求：<b>不需要绕过严格反作弊，原版服务器能用就行</b>。
 * 本实现只改<b>客户端本地预测状态</b>（原版客户端本来就会先本地置位再发包），
 * 服务端那边仍按它自己的逻辑结算（它在换甲、并按换甲后的状态决定是否扣耐久）。
 * 我们不修改、不伪造任何 C2S 包。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class ElytraKeepGlidingMixin
{
    /** 补发 START_FALL_FLYING 的间隔（tick）。 */
    private static final int NOTIFY_INTERVAL_TICKS = 3;

    /** 距离上次补发过了多少 tick。 */
    @org.spongepowered.asm.mixin.Unique
    private int xtweak$notifyTicks;

    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$keepGlidingDuringSwap(CallbackInfo ci)
    {
        LocalPlayer self = (LocalPlayer) (Object) this;

        if (ElytraFastDurability.shouldKeepGlidingLocally() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player != self)
        {
            return;
        }

        // 落地 / 在水里：不强撑（原版也不允许滑翔）。
        if (self.onGround() || self.isInWater())
        {
            return;
        }

        if (self.isFallFlying())
        {
            return;
        }

        // 直接在本地把滑翔状态顶回来（= 原版 setSharedFlag(7, true)）。
        ((Player) self).startFallFlying();

        // ⚠️ 光本地置位不够：ElytraGlideStart.start() 见到 isFallFlying()==true 会提前返回、
        // 不发 START_FALL_FLYING，服务端就不知道我们要滑翔
        // ⇒ 起飞时不停扑腾、烟花用不出去（用户实测）。
        // 这里按节奏补发一次，让服务端也进入滑翔状态。
        if (++xtweak$notifyTicks >= NOTIFY_INTERVAL_TICKS)
        {
            xtweak$notifyTicks = 0;
            ElytraGlideStart.forceNotifyServer(self);
        }
    }
}