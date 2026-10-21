package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;

/**
 * 「服务端收回了飞行权限」的观察点（需求 #19）—— 解决「修好跨维度」之后浮现的第二个问题。
 *
 * <h2>这个包做了什么（javap 实测）</h2>
 *
 * <p>{@code ClientPacketListener.handlePlayerAbilities(ClientboundPlayerAbilitiesPacket)}
 * 一次性把服务端声明的六个字段写进<b>本地玩家那一个 {@code Abilities} 对象</b>：
 * {@code flying}（偏移 28 {@code putfield}）、{@code instabuild}（偏移 39）、
 * {@code invulnerable}（偏移 50）、<b>{@code mayfly}（偏移 61，全方法唯一一次）</b>、
 * 以及两个速度值。也就是说：<b>服务端每次发这个包，都会把我们客户端侧
 * 强行打开的飞行权限按它的说法覆写一遍</b>。</p>
 *
 * <h2>为什么不能简单地把这个包里的 mayfly 钉成 true</h2>
 *
 * <p>那样会变成另一种坏：本地永远在飞，服务端每 tick 做移动校验都发现对不上，
 * 于是持续下发 {@code ClientboundPlayerPositionPacket} 把你拉回 ——
 * 表现是角色自己往回跳 / 卡顿。所以本 mixin <b>只观察，不改包</b>：
 * 在 TAIL 上把服务端声明的 {@code mayfly} 交给
 * {@link LocalFlightState#handleServerAbilities(boolean)} 判断。</p>
 *
 * <h2>判断逻辑（细节见状态类）</h2>
 *
 * <ul>
 *   <li>服务端声明 mayfly = <b>true</b> ⇒ 什么都不做；</li>
 *   <li>服务端声明 mayfly = <b>false</b>，但
 *       <b>玩家实例刚换过</b>（换维度 / 重生 / 重连 —— 那只是服务端对新实例的例行同步，
 *       不是拒绝）或<b>我们刚刚（20 tick 内）自己改写过 mayfly</b>（那是我们触发的回声包）
 *       ⇒ 不当作撤销，保持用户意图；</li>
 *   
 * </ul>
 *
 * <p>这一条「回声抑制」是「跨维度修好」与「不产生持续拉扯」能同时成立的关键：
 * 换维度后收到的 false 被归入第一类，所以飞行照旧保留；
 * 而一个真的把飞行禁掉的服务器会在静默期之后再次发 false，那时才跟随。
 * （没有这一层的话，能力包被服务端覆写之后就只能等用户再按一次热键。）</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class LocalFlightAbilityMixin
{
    @Inject(method = "handlePlayerAbilities", at = @At("TAIL"))
    private void xtweak$localFlightAbilities(ClientboundPlayerAbilitiesPacket packet, CallbackInfo ci)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null)
        {
            return;
        }

        boolean serverMayfly = player.getAbilities().mayfly;

        if (LocalFlightState.handleServerAbilities(serverMayfly))
        {
            LocalFlightState.setDesiredMayfly(false);
        }
    }
}
