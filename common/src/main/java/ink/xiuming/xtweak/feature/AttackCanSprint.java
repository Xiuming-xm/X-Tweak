package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;

/**
 * 攻击不打断疾跑 —— 挥刀时保持疾跑状态与冲刺速度修饰符。
 *
 * <p><b>另一条实现思路</b>（本工程不采用，因为需要 MixinExtras）：</p>
 *
 * <pre>
 * &#64;WrapWithCondition(method = "attack(Lnet/minecraft/world/entity/Entity;)V",
 *         at = &#64;At(value = "INVOKE",
 *                 target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V"))
 * private boolean preventSprintInvalid(Player instance, boolean isSprinting) {
 *     if (Checks.isVanillaState(Context.get(instance))) { return isSprinting; }
 *     // 返回 false 阻止 setSprinting 运行，从而不打断疾跑
 *     return false;
 * }
 * </pre>
 *
 * <p>它靠 <b>MixinExtras</b> 的 {@code @WrapWithCondition}（能“有条件地取消一次调用”）。
 * X-Tweak 的 common 子项目没有 MixinExtras，所以换成纯 Mixin 的等价手段：
 * 在 {@code Player.causeExtraKnockback} 里 {@code @Redirect} 掉那一次 {@code setSprinting(Z)V}，
 * 开关开启且参数为 {@code false} 时<b>不转发</b>给原方法（见 {@code PlayerAttackSprintMixin}）。</p>
 *
 * <p><b>注入点为什么不是 {@code attack}</b>（1.21.11 官方名 javap 实测，jar 见任务书）：</p>
 * <ul>
 *   <li>{@code Player.attack(Entity)V} 全方法体里<b>没有</b> {@code setSprinting} 调用；
 *       它在偏移 276 调 {@code causeExtraKnockback(Entity,F,Vec3)V}。</li>
 *   <li>{@code Player} 全类唯一的一处 {@code setSprinting(Z)V} 调用在
 *       {@code public void Player.causeExtraKnockback(Entity, float, Vec3)} 的偏移 112-114：
 *       {@code 112: aload_0 / 113: iconst_0 / 114: invokevirtual #1985 // Method setSprinting:(Z)V}
 *       —— 参数恒为 {@code false}（{@code iconst_0}）。</li>
 *   <li>常量池反查确认调用 owner 是 {@code Player} 而不是 {@code Entity}：
 *       {@code #1985 = Methodref #2.#1984 // net/minecraft/world/entity/player/Player.setSprinting:(Z)V}
 *       （{@code #2} = {@code net/minecraft/world/entity/player/Player}）。
 *       所以 {@code @Redirect} 的 target 必须写
 *       {@code Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V}，
 *       写成 {@code Entity} 是匹配不上的。</li>
 *   <li>另一处调用 {@code causeExtraKnockback} 在 {@code Player.stabAttack(EquipmentSlot,Entity,F,Z,Z,Z)Z}
 *       偏移 176（1.21.11 新增的突刺攻击），因为注入在 {@code causeExtraKnockback} 内部，
 *       两条路径<b>一起覆盖</b>。</li>
 *   <li>1.21.11 intermediary：{@code causeExtraKnockback} = {@code method_75122}，
 *       {@code setSprinting} = {@code method_5728}（{@code 1.21.11-mappings.tiny} 实测）。
 *       两者都是 public，会被 remap，mixin 里必须写官方名。</li>
 * </ul>
 *
 * <p><b>为什么拦掉之后必须补发 {@code START_SPRINTING}</b>：疾跑状态是<b>双端各存一份</b>的
 * {@code Entity} 共享标志位（javap：{@code Entity.setSprinting(Z)} 只做
 * {@code setSharedFlag(3, value)}，intermediary {@code method_5728}）。
 * 服务端那边 {@code ServerPlayer.attack} → {@code invokespecial Player.attack} →
 * {@code causeExtraKnockback} → {@code setSprinting(false)} <b>照跑不误</b>
 * （我们只拦客户端这一份，而且用了 {@code instanceof LocalPlayer} 守卫，
 * 单人档里服务端的 {@code ServerPlayer} 不受影响）。</p>
 *
 * <p>客户端的疾跑状态靠 {@code ServerboundPlayerCommandPacket}（START/STOP_SPRINTING）同步给服务端，
 * 而 {@code LocalPlayer.sendIsSprintingIfNeeded()}（intermediary {@code method_46742}）只在
 * <b>本地状态发生变化</b>时才发包。我们既然让本地状态“没变”，它就不会发 ——
 * 于是服务端一直认为你没在疾跑：别人看到的是走路动画，冲刺击退（{@code getKnockback}）也会不一致。
 * 补救就是这里主动补发一次 {@code START_SPRINTING}，让服务端知道自己仍在疾跑。</p>
 *
 * <p>javap 核对过的发包链路：{@code LocalPlayer.connection} 是
 * {@code public final ClientPacketListener connection}；{@code send(Packet)} 声明在父类
 * {@code ClientCommonPacketListenerImpl} 上（{@code public void send(net.minecraft.network.protocol.Packet)}）；
 * 包构造器 {@code public ServerboundPlayerCommandPacket(Entity, Action)}
 * 与枚举常量 {@code Action.START_SPRINTING} 都存在。</p>
 *
 * <p><b>纯客户端</b>：只跳过本地 {@code setSprinting(false)}，再加一个原版本来就有的 C2S 包，
 * 不新增任何自定义协议。</p>
 */
public final class AttackCanSprint
{
    private AttackCanSprint()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ATTACK_CAN_SPRINT.getBooleanValue();
    }

    /**
     * 判断这一次 {@code setSprinting(Z)} 该不该被拦下。
     *
     * <p>三个条件缺一不可：</p>
     * <ol>
     *   <li>开关开启；</li>
     *   <li>参数是 {@code false} —— 只拦“关掉疾跑”，原版若有 {@code setSprinting(true)} 一律放行，
     *       绝不把本来没疾跑的玩家强行变成疾跑；</li>
     *   <li><b>攻击前确实在疾跑</b>（{@code isSprinting()} 在调用点上还是旧值，
     *       因为 {@code setSprinting(false)} 尚未执行）—— 否则既不拦也不补发包。</li>
     * </ol>
     */
    public static boolean shouldKeepSprinting(LocalPlayer player, boolean sprinting)
    {
        return sprinting == false && isEnabled() && player.isSprinting();
    }

    /**
     * <b>长矛类武器的「冲刺攻击」不打断疾跑</b>（2026-10-23 新增）。
     *
     * <p>原版 {@code LocalPlayer.aiStep()} 里有 4 处 {@code setSprinting}：
     * 两处 {@code true}（起跑）与两处 {@code false}（其中一处就是「正在使用物品 ⇒ 停疾跑」）。
     * 长矛的右键冲刺攻击属于「使用物品」，所以按下右键的瞬间疾跑被清掉。</p>
     *
     * <p>这里不逐点去拦那 4 处调用（序号脆弱），而是在 {@code aiStep} <b>结束后</b>
     * 判断「该不该还在疾跑」，必要时补回状态 —— 与 {@link #resendStartSprinting} 同一套思路。
     * 四个条件缺一不可：</p>
     *
     * <ol>
     *   <li>开关开启（沿用「攻击不打断疾跑」）；</li>
     *   <li>本地玩家<b>当前没在疾跑</b>（在疾跑就不用管），且<b>正在使用物品</b>；</li>
     *   <li>有<b>前进输入</b>（原版疾跑也要求朝前走）；饱食度 &gt; 6（原版疾跑门槛）；</li>
     *   <li>主手物品带 {@code ATTACK_RANGE} 组件（长矛类武器的标记）——
     *       <b>只在长矛类武器上生效</b>，普通吃东西/拉弓/举盾不会变成"疾跑中使用"。</li>
     * </ol>
     */
    public static boolean shouldKeepSprintingWhileUsing(LocalPlayer player)
    {
        if (isEnabled() == false || player == null || player.isSprinting() || player.isUsingItem() == false)
        {
            return false;
        }

        // 子项：默认关 —— 只在你明确打开时才让长矛冲刺也保持疾跑。
        if (ink.xiuming.xtweak.config.PersonalConfig.AttackCanSprint.SPEAR_DASH.getBooleanValue() == false)
        {
            return false;
        }

        if (player.input == null || player.input.hasForwardImpulse() == false)
        {
            return false;
        }

        if (player.getFoodData().getFoodLevel() <= 6)
        {
            return false;
        }

        net.minecraft.world.item.ItemStack stack = player.getMainHandItem();

        return stack.isEmpty() == false
                && stack.get(net.minecraft.core.component.DataComponents.ATTACK_RANGE) != null;
    }
    /**
     * 补发一次 {@code ServerboundPlayerCommandPacket(player, Action.START_SPRINTING)}，
     * 把“我还在疾跑”告诉服务端（原因见类 javadoc）。
     *
     * <p>服务端 {@code handlePlayerCommand} → {@code ServerPlayer.setSprinting(true)} 是幂等的，
     * 重复收到不会有副作用。</p>
     */
    public static void resendStartSprinting(LocalPlayer player)
    {
        if (player.connection == null)
        {
            return;
        }

        player.connection.send(new ServerboundPlayerCommandPacket(
                player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));

        // 这里原本是每打一下一条 debug（PvP 里等于每秒好几条刷屏）。
        // 它只是「注入点确实命中了」的自证日志，所以压成整个会话一条。
        XtweakLog.once("attackCanSprint.startSprintingResent", "攻击不打断疾跑", "首次补包",
                "已补发 START_SPRINTING 通知服务端（本会话只打这一条，后续同类补包不再刷屏）");
    }
}
