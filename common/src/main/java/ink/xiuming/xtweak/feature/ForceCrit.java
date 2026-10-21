package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * <b>强制暴击（欺骗版）</b>（2026-10-17 新增）—— 每次攻击前给服务端「我正从 0.1 格高处落下」
 * 的假象，让服务端的暴击判定成立；攻击包发出后立刻把真实坐标与疾跑状态补回去。
 *
 * <h2>1. 为什么必须骗服务端（javap 实证，1.21.11 官方映射）</h2>
 *
 * <p>暴击是<b>服务端</b>算的：{@code ServerPlayer.attack} → {@code Player.attack(Entity)V}，
 * 其中伤害倍率在字节码里是</p>
 *
 * <pre>
 * // net.minecraft.world.entity.player.Player#attack(Entity)V
 *  44: aload_0 / 45: ldc_w 0.5f / 48: invokevirtual getAttackStrengthScale:(F)F
 *  53: fload 5 / 55: ...
 * 101: fload 5 / 103: ldc_w 0.9f / 106: fcmpl / 107: ifle 114     // fullCharge = scale &gt; 0.9f
 * 159: iload 7 / 161: ifeq 176
 * 164: aload_0 / 165: aload_1 / 166: invokevirtual canCriticalAttack:(Lnet/minecraft/world/entity/Entity;)Z
 * 169: ifeq 176 / 172: iconst_1 / 177: istore 9                    // critical = fullCharge &amp;&amp; canCriticalAttack
 * 179: iload 9 / 181: ifeq 190
 * 184: fload_2 / 185: ldc_w 1.5f / 188: fmul / 189: fstore_2         // 伤害 ×1.5
 * </pre>
 *
 * <p>而 {@code canCriticalAttack} 的字节码（同一份 javap）是：</p>
 *
 * <pre>
 *  0: aload_0 / 1: getfield fallDistance:D / 4: dconst_0 / 5: dcmpl / 6: ifle 62      // fallDistance &gt; 0
 *  9: aload_0 / 10: invokevirtual onGround:()Z / 13: ifne 62                          // !onGround
 * 16: invokevirtual onClimbable:()Z / 20: ifne 62                                     // !onClimbable
 * 23: invokevirtual isInWater:()Z / 27: ifne 62                                       // !isInWater
 * 30: invokevirtual isMobilityRestricted:()Z / 34: ifne 62
 * 37: invokevirtual isPassenger:()Z / 41: ifne 62                                     // !isPassenger
 * 44: aload_1 / 45: instanceof LivingEntity / 48: ifeq 62                             // 目标是生物
 * 51: invokevirtual isSprinting:()Z / 55: ifne 62                                     // !isSprinting
 * 58: iconst_1 / 63: ireturn
 * </pre>
 *
 * <p>也就是说服务端要同时看到：{@code fallDistance > 0}、{@code !onGround}、{@code !isSprinting}、
 * 目标存活、冷却够。这三样客户端都能用原版包「喂」给服务端。</p>
 *
 * <h2>2. 服务端这两个值从哪来（javap 实证）</h2>
 *
 * <p>{@code ServerGamePacketListenerImpl.handleMovePlayer(ServerboundMovePlayerPacket)} 是
 * <b>唯一</b>处理移动包的地方，顺序是（偏移为 javap 实测）：</p>
 *
 * <pre>
 * 1107..1144: knownMovement = new Vec3(player.getX() - packetX, player.getY() - packetY, player.getZ() - packetZ)
 * 1146..1160: player.setOnGroundWithMovement(packet.isOnGround(), packet.horizontalCollision(), knownMovement)
 * 1163..1186: player.doCheckFallDamage(knownMovement.x, knownMovement.y, knownMovement.z, packet.isOnGround())
 * 1195..1204: if (dy &gt; 0) player.resetFallDistance()      // 往上走才清零
 * </pre>
 *
 * <ul>
 *   <li><b>{@code onGround}</b>：<b>直接用包里那个布尔</b>（{@code packet.isOnGround()} →
 *       {@code ServerPlayer.setOnGroundWithMovement}），不重新做碰撞判定；</li>
 *   <li><b>{@code fallDistance}</b>：{@code Entity.doCheckFallDamage(DDDZ)} → {@code checkFallDamage(dy, onGround, ...)}，
 *       其字节码为 {@code if (!isInWater() &amp;&amp; dy &lt; 0) fallDistance -= dy;} 然后
 *       {@code if (onGround) { ...; resetFallDistance(); }} —— 下落时按 {@code -dy} 累加，
 *       落地才清零。所以「发一个 y 比真实值低 0.1 的 Pos 包」= 服务端 {@code dy = -0.1}
 *       ⇒ {@code fallDistance += 0.1}，而且 {@code onGround=false} 不会触发清零。</li>
 *   <li><b>{@code isSprinting}</b>：来自 {@code ServerboundPlayerCommandPacket(STOP_SPRINTING)}
 *       （{@code ServerGamePacketListenerImpl.handlePlayerCommand} → {@code ServerPlayer.setSprinting(false)}）。
 *       服务端一旦判定你在疾跑，{@code canCriticalAttack} 直接 false —— 所以攻击包之前必须先停疾跑。</li>
 * </ul>
 *
 * <h2>3. 包序（全部是原版包，没有自定义协议）</h2>
 *
 * <p>{@code MultiPlayerGameMode.attack(Player, Entity)V} 的 HEAD 发①②，
 * 原版方法体里发 Interaction/attack 包，RETURN 发③④：</p>
 *
 * <pre>
 * [HEAD]   ① 若在疾跑：STOP_SPRINTING（并把客户端 sprint 置 false）
 *          ② ServerboundMovePlayerPacket.Pos(x, y - 0.1, z, onGround=false, horizontalCollision=false)
 * [原版]   ServerboundInteractPacket(ATTACK) 等
 * [RETURN] ③ Pos(真实 x, y, z, onGround=真实值, horizontalCollision=真实值)
 *          ④ 若①停过疾跑：客户端 setSprinting(true) + START_SPRINTING
 * </pre>
 *
 * <p>服务端按到达顺序处理：②让 {@code fallDistance=0.1, onGround=false}，③之前到达的攻击包
 * 正好落在「0.1 格下落中 + 没疾跑」这一小段窗口里，于是 {@code canCriticalAttack} 为真；
 * ③把坐标与 onGround 拨回真实值，并把 {@code fallDistance} 清掉（{@code dy>0} 分支
 * 会调 {@code resetFallDistance()}），④把疾跑状态恢复。整个过程玩家位置只被挪动 0.1 格
 * （服务端 {@code Entity.move} 走一步再被③拉回）。</p>
 *
 * <h2>4. 只有「值得做」的时候才做（内部逻辑，不是配置项）</h2>
 *
 * <ul>
 *   <li>攻击冷却 {@code getAttackStrengthScale(0.5F) >= 0.9F}：低于这个值服务端本来就
 *       不判暴击（见上面 {@code fcmpl 0.9f}），再发包只是白花包量与反作弊风险；</li>
 *   <li>目标必须是<b>存活的生物</b>（{@code instanceof LivingEntity} 与
 *       {@code isAttackable()}）—— 方块、船、盔甲架、已死实体直接不做；</li>
 *   <li>旁观 / 死亡 / 骑乘 / 游泳 / 攀爬 / 正在滑翔 / 连接为空时不做（这些情况
 *       原版也不会给暴击，或者发包只会制造异常）；</li>
 *   <li>伪造下落量固定 {@link #FAKE_FALL_DISTANCE} = 0.1 格，<b>没有配置项</b>。</li>
 * </ul>
 *
 * <h2>5. 已知风险（必读）</h2>
 *
 * <ul>
 *   <li><b>服务端可能拉回</b>：服务端确实会把你的位置向下挪 0.1 格再被③挪回来；
 *       若脚下正好有方块，0.1 格的下移会先被碰撞挡住、产生最大 0.1 格的「moved wrongly」
 *       残差（javap：{@code handleMovePlayer} 里残差判据是 {@code 0.0625 = 0.25²}，
 *       所以 0.1 通常不触发；但服务端若因别的原因已经在核对位置，仍可能把你
 *       {@code teleport} 回 {@code lastGood}，表现为轻微回弹）；</li>
 *   <li><b>反作弊风险</b>：这是标准的「位置欺骗 + 疾跑状态欺骗」，任何检查
 *       「攻击瞬间 fallDistance 是否可信」或「同 tick 内移动包数量」的反作弊都可能标记；</li>
 *   <li><b>极小概率摔落伤害</b>：如果③丢包（断线/踢出瞬间），服务端会保留
 *       {@code fallDistance=0.1} 与 {@code onGround=false}；下一次真实落地时这点距离
 *       远小于 3 格摔伤门槛，正常不会掉血，但若与真实坠落叠加则可能多算 0.1 格；</li>
 *   
 * </ul>
 *
 * <p><b>未实机验证</b>：本类只经过 javap 证据、静态注入点审计与编译验证，
 * 没有进游戏打过一次怪；「服务端是否给暴击」的最终确认只能靠实机。</p>
 */
public final class ForceCrit
{
    /** 功能标识（日志 / 界面用）—— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "forceCrit";

    /**
     * 伪造的下落量（格）。
     *
     * <p>固定常量，<b>不给配置</b>。0.1 的两个理由：① 足以让 {@code fallDistance > 0}；
     * ② 低于服务端 {@code handleMovePlayer} 的 {@code moved wrongly} 残差门槛
     * {@code 0.0625 = 0.25²}，几乎不会触发回弹。</p>
     */
    public static final double FAKE_FALL_DISTANCE = 0.1D;

    /**
     * 攻击冷却门槛。
     *
     * <p>原版字节码是 {@code fcmpl 0.9f / ifle}（严格大于 0.9 才算满充能），
     * 这里按需求写成 {@code >= 0.9}，边界上多发一次包（服务端不会给暴击），
     * 属于已知的无害浪费。</p>
     */
    public static final float REQUIRED_ATTACK_STRENGTH = 0.9F;

    /** HEAD 已发过前置包、等 RETURN 收尾。 */
    private static boolean pending;

    /** 前置包里是否停过疾跑（RETURN 要补 START_SPRINTING）。 */
    private static boolean sprintStopped;

    private ForceCrit()
    {
    }

    /** 总开关。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.FORCE_CRIT.getBooleanValue();
    }

    /**
     * 这一次攻击值不值得伪造。
     *
     * <p>所有条件都在「原版一定不会给暴击」或「发了也没用」的时候返回 false，
     * 因此关掉开关时本功能的注入点只是多一次布尔判断，行为与原版等价。</p>
     */
    public static boolean shouldApply(LocalPlayer player, Entity target)
    {
        if (isEnabled() == false || player == null || target == null || player.connection == null)
        {
            return false;
        }

        if (player.isAlive() == false || player.isDeadOrDying() || player.isSpectator())
        {
            return false;
        }

        if (player.isPassenger() || player.isFallFlying() || player.isInWater() || player.onClimbable())
        {
            return false;
        }

        if (player.getAttackStrengthScale(0.5F) < REQUIRED_ATTACK_STRENGTH)
        {
            return false;
        }

        return target instanceof LivingEntity living && living.isAlive() && target.isAttackable();
    }

    /**
     * HEAD：发前置包（①停疾跑 ②伪造下落）。
     *
     * @return 是否真的发了前置包（调用方可以不看，RETURN 用 {@link #hasPending()} 判断）
     */
    public static boolean begin(LocalPlayer player, Entity target)
    {
        // 上一次没走到 RETURN（例如 attack 抛异常）：先按当前状态补齐，避免疾跑一直停着
        if (pending)
        {
            restore(player);
        }

        if (shouldApply(player, target) == false)
        {
            return false;
        }

        if (player.isSprinting())
        {
            player.connection.send(new ServerboundPlayerCommandPacket(
                    player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));

            // 客户端也临时置 false：避免本地 attack() 里的暴击/击退分支按「在疾跑」算，
            // 同时让下一 tick 的疾跑同步逻辑看到「没变过」
            player.setSprinting(false);
            sprintStopped = true;
        }

        player.connection.send(new ServerboundMovePlayerPacket.Pos(
                player.getX(), player.getY() - FAKE_FALL_DISTANCE, player.getZ(), false, false));

        pending = true;

        XtweakLog.once(FEATURE_ID + ".firstFake", "强制暴击", "首次伪造",
                "已在攻击前发出「下降 %.2f 格 + onGround=false」的位置包（本会话只打这一条）",
                FAKE_FALL_DISTANCE);

        return true;
    }

    /** @return 前置包是否已经发出、还在等 RETURN 收尾 */
    public static boolean hasPending()
    {
        return pending;
    }

    /**
     * RETURN：发恢复包（③真实坐标 + 真实 onGround ④恢复疾跑）。
     *
     * <p>没有前置包时<b>第一行就 return</b>，一个包都不发。</p>
     */
    public static void restore(LocalPlayer player)
    {
        if (pending == false)
        {
            return;
        }

        pending = false;

        if (player == null || player.connection == null)
        {
            sprintStopped = false;
            return;
        }

        player.connection.send(new ServerboundMovePlayerPacket.Pos(
                player.getX(), player.getY(), player.getZ(),
                player.onGround(), player.horizontalCollision));

        if (sprintStopped)
        {
            sprintStopped = false;

            player.setSprinting(true);
            player.connection.send(new ServerboundPlayerCommandPacket(
                    player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
        }
    }
}
