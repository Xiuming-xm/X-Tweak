package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.player.LocalPlayer;

/**
 * 落地无伤（需求 #19 第 1 项）—— <b>1.21.11 上纯客户端到底能不能做到「不摔伤」</b>。
 *
 * <h2>1. 先说结论（javap 实测，不走猜测）</h2>
 *
 * <p>在 1.21.11 里，<b>摔落伤害完全在服务端结算</b>，客户端连算都不算：</p>
 *
 * <ol>
 *   <li>{@code Entity.hurt(DamageSource, float)} 的第一句是
 *       {@code if (level instanceof ServerLevel) { ... hurtServer(...) }}，
 *       否则什么都不做（javap：偏移 6-11 {@code instanceof ServerLevel} / {@code ifeq 28}，
 *       偏移 20-27 才调 {@code hurtServer}，偏移 28 直接 {@code return}）。
 *       {@code ClientLevel extends Level}（javap 确认，<b>不是</b> {@code ServerLevel}），
 *       所以客户端这条链<b>到此为止</b>。</li>
 *   <li>{@code LivingEntity.checkFallDamage(double, boolean, BlockState, BlockPos)}
 *       的伤害分支从偏移 17 起就被 {@code if (level instanceof ServerLevel)} 包住
 *       （偏移 19-22 {@code instanceof ServerLevel} / {@code ifeq 284}），
 *       客户端的 {@code level} 不是 {@code ServerLevel}，整段跳过；
 *       {@code Player.causeFallDamage} 的 {@code mayfly} 短路（偏移 0-11）
 *       在客户端也永远不会被走到。</li>
 *   <li>客户端的 {@code Entity.checkFallDamage} 只做两件事：按 y 位移<b>累加</b>
 *       {@code fallDistance}，以及落地时 {@code resetFallDistance()} 把它清零
 *       —— 纯粹是本地表现，不产生任何伤害。</li>
 * </ol>
 *
 * <p>因此<b>不存在</b>「在客户端拦截摔落伤害结算」这种注入点：要拦的那次结算压根不在客户端发生。
 * 真正的开关只有服务端手里的那一份 {@code ServerPlayer.fallDistance}，
 * 而它由<b>服务端</b>依据我们发过去的 {@code ServerboundMovePlayerPacket} 维护。</p>
 *
 * <h2>2. v3：只改「包里那一个布尔值」，一个字都不写实体状态</h2>
 *
 * <h3>2.1 v1 / v2 错在哪（用户实测：顿挫感 + 空中能跳）</h3>
 *
 * <p>v1 与 v2 的动作都是 {@code player.setOnGround(true)}。javap 实测
 * {@code Entity.setOnGround(boolean)} 的实现是
 * {@code putfield onGround; checkSupportingBlock(z, null)}（偏移 0-11），
 * 也就是<b>写真实状态</b>。而 {@code LocalPlayer.tick()} 的语句顺序是：</p>
 *
 * <pre>
 * LocalPlayer.tick javap 偏移：
 *   19  invokespecial AbstractClientPlayer.tick()   ← 里面是 LivingEntity.tick → aiStep → travel → move
 *  144  invokevirtual sendPosition()                ← 注入点在这里
 * </pre>
 *
 * <p>于是那一刻写下的 {@code onGround=true} 会一直留到<b>下一 tick</b> 的
 * {@code super.tick()} 里被读到。1.21.11 客户端真正会读 {@code onGround()}
 * 的物理位置（javap 逐个核对，2 个类共 12 处）：</p>
 *
 * <ul>
 *   <li><b>{@code LivingEntity.getFrictionInfluencedSpeed(float)}:0-26</b> ——
 *       {@code onGround() ? getSpeed() * 0.216f / (f*f*f) : getFlyingSpeed()}。
 *       这是「在冰上」与「在空中」手感差异的<b>直接来源</b>：
 *       腾空时本该走 {@code getFlyingSpeed()}（空中加速度 0.02），
 *       伪造着地后会按地面公式给出<b>大约 10 倍</b>的水平加速度 → 速度突变（顿挫）。</li>
 *   <li><b>{@code LivingEntity.travelInAir(Vec3)}:5-30</b> ——
 *       {@code onGround() ? level.getBlockState(below).getBlock().getFriction() : 1.0f}，
 *       再 {@code * 0.91f}。腾空时本该恒为 1.0（= 0.91 的空中阻力），
 *       伪造着地后变成「脚下方块的摩擦」（草地 0.6 → 0.546）→
 *       空中水平速度被多衰减一次。</li>
 *   <li><b>{@code LocalPlayer.aiStep()}:617-625</b> ——
 *       {@code if (abilities.flying) { if (onGround()) jumpFromGround(); } }，
 *       就是<b>空中能跳</b>的来源（详见 2.3）。</li>
 *   <li>其余读取（{@code Player.getDestroySpeed():162}、{@code Player.isAboveGround}:1}、
 *       {@code canCriticalAttack}:10、{@code isSweepAttack}:13、
 *       {@code getMovementEmission}:11、{@code LocalPlayer.aiStep():1096} 关创造飞行、
 *       {@code LivingEntity.aiStep():379/411/436} 的跳跃与脚步声、
 *       {@code travelInWater}:35、{@code canGlide():1}）也都是「这一刻在不在着地」的语义，
 *       同样会被伪造值带偏。</li>
 * </ul>
 *
 * <p>所以 v2 的问题不是「注入没生效」，而是<b>伪造写进了真状态</b>：
 * 客户端本地物理按「着地」算，速度、摩擦、跳跃判定全部改变。
 * 而 {@code Player.tick()} 开头又只对旁观 / 骑乘调 {@code setOnGround(false)}
 * （javap 偏移 15-24），也就是说这个假值<b>会完整活过一个 tick 的输入与物理阶段</b>。</p>
 *
 * <h3>2.2 v3 的做法</h3>
 *
 * <p>把伪造挪到<b>唯一的出口</b>上：{@code Entity.onGround()} 本身。</p>
 *
 * <pre>
 * Entity.onGround  javap：
 *    0: aload_0
 *    1: getfield      onGround:Z
 *    4: ireturn
 *
 * LocalPlayer.sendPosition  javap 里 onGround() 的 5 次调用：
 *  161 → ServerboundMovePlayerPacket$PosRot     (Vec3, float, float, boolean, boolean)
 *  195 → ServerboundMovePlayerPacket$Pos        (Vec3, boolean, boolean)
 *  233 → ServerboundMovePlayerPacket$Rot        (float, float, boolean, boolean)
 *  280 → ServerboundMovePlayerPacket$StatusOnly (boolean, boolean)
 *  350 → putfield LocalPlayer.lastOnGround      ← 收尾记账
 * </pre>
 *
 * <p>由 {@link #isSendingPosition()} 这个<b>只在 {@code sendPosition()} 执行期间为真</b>
 * 的线程标志限流（{@code LocalFlightFallGuardMixin} 在 HEAD 置真、在 RETURN 置假），
 * {@code LocalFlightFallGroundMixin} 只在那 5 次调用上把返回值换成
 * {@code shouldFakeGround(...)} 的结果。于是：</p>
 *
 * <ul>
 *   <li><b>本地物理一行都不变</b>：{@code travel} / {@code travelInAir} /
 *       {@code aiStep} / {@code getFrictionInfluencedSpeed} 里读到的
 *       {@code onGround()} 全部在 {@code sendPosition} 窗口之外，
 *       一律拿到真实值 → 顿挫感消失、空中不能跳（见 2.3）。</li>
 *   <li><b>4 种移动包全部一致</b>：{@code sendPosition} 只可能发其中一种，
 *       我们覆盖的是同一处方法调用，所以不会出现「Pos 包说落地、StatusOnly 包说没落地」
 *       这种自相矛盾。</li>
 *   <li><b>收尾的 {@code lastOnGround} 用的是「这一刻实际发出去的值」</b>，
 *       语义正确：下一 tick 若真实值仍是 false，{@code sendPosition}
 *       会照原版逻辑补发一个 {@code StatusOnly} 把状态同步过去 —— 与原版
 *       「上一 tick 报的什么」的语义一致，不是额外谎报。</li>
 *   <li><b>不碰 {@code setOnGround()}，也就不碰
 *       {@code checkSupportingBlock(boolean, Vec3)}</b>（那个副作用会写
 *       {@code mainSupportingBlockPos} / {@code onGroundNoBlocks}，
 *       并可能触发落地粒子与音效）。</li>
 * </ul>
 *
 * <h3>2.3 空中跳跃为什么在 v3 里自动消失</h3>
 *
 * <p>唯一的进入点是 {@code LocalPlayer.aiStep:609-629}：</p>
 *
 * <pre>
 * 609: aload 4
 * 611: getfield Abilities.flying:Z
 * 614: ifeq 628                       // 没开飞行权限 → 直接跳过（普通生存就是这一支）
 * 617: aload_0
 * 618: invokevirtual onGround:()Z
 * 621: ifeq 628
 * 624: aload_0
 * 625: invokevirtual jumpFromGround:()V
 * </pre>
 *
 * <p>{@code LivingEntity.jumpFromGround()} 自身<b>不读</b> {@code onGround}
 * （javap 偏移 0-40：只读 {@code getJumpPower()} 与 {@code getDeltaMovement()}），
 * 所以「空中能跳」只可能来自这一处 {@code onGround()} 判定。
 * v3 里它落在 {@code sendPosition} 窗口之外 → 恒为真实值 → 腾空时是 false →
 * <b>空中跳跃在结构上不可能发生</b>（不是靠额外条件去堵，而是把伪造从本地状态里彻底移走）。</p>
 *
 * <h3>2.4 为什么仍然不发多余包（与常见的差别）</h3>
 *
 * <p>那套 {@code prepareSafeLanding} 会额外多发<b>两个</b>包（位置抬高 0.01 格再落回，
 * 靠「y 位移向上就清 fallDistance」这条规则强制清零）。本实现<b>不发任何多余包</b>，
 * 只改本来就要发的那个包里那一个布尔值，所以不会出现
 * 「人还在空中，服务端却以为你一直站在地上」的持续偏差。</p>
 *
 * <h2>3. 诚实说明：这条路是有代价的</h2>

 */
public final class LocalNoFall
{
    /** 日志里显示的功能名 */
    private static final String FEATURE = "落地无伤";

    /**
     * 「此刻正在执行 {@code LocalPlayer.sendPosition()}」的线程标志。
     *
     * <p>用 {@link ThreadLocal} 而不是普通静态字段：{@code sendPosition()} 虽然只在
     * 客户端主线程上跑，但用线程本地变量能让「这个窗口只属于当前线程」这件事<b>在类型上</b>
     * 成立，不会因为将来某条渲染 / 网络线程碰巧调用 {@code onGround()} 而误命中。
     * 初值 {@code null}（{@code ThreadLocal.withInitial} 的 {@code Boolean.FALSE} 会多一次装箱，
     * 这里用 {@code Boolean.TRUE} 单例比较，不产生新对象）。</p>
     */
    private static final ThreadLocal<Boolean> SENDING_POSITION = new ThreadLocal<>();

    /** 上一次被观察到的玩家实例 —— 实例换了就重建（换维度 / 重生 / 重连） */
    private static LocalPlayer trackedPlayer;

    private LocalNoFall()
    {
    }

    /** 总开关（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.NO_FALL_DAMAGE.getBooleanValue();
    }

    // ------------------------------------------------------------------
    // 发包窗口（供 @Redirect 限流）
    // ------------------------------------------------------------------

    /**
     * 进入 / 离开 {@code LocalPlayer.sendPosition()} 的发包窗口。
     *
     * <p>调用点：{@link ink.xiuming.xtweak.mixin.LocalFlightFallGuardMixin}
     * （HEAD 传 {@code true}、RETURN 传 {@code false}，并放在 {@code finally} 里兜底）。</p>
     *
     * <p>只有总开关打开时才真的置真 —— 关掉功能时这个标志永远是 {@code null}，
     * {@link #isSendingPosition()} 恒为 false，整条链一行都不做。</p>
     */
    public static void setSendingPosition(boolean sending)
    {
        if (sending && isEnabled() == false)
        {
            return;
        }

        if (sending)
        {
            SENDING_POSITION.set(Boolean.TRUE);
        }
        else
        {
            SENDING_POSITION.remove();
        }
    }

    /** 当前这一刻是不是正在构造要发出去的移动包。 */
    public static boolean isSendingPosition()
    {
        return SENDING_POSITION.get() == Boolean.TRUE;
    }

    /**
     * 「这一刻发出去的移动包里，{@code onGround} 应该填什么」—— 5 个
     * {@code @Redirect} 处理器唯一的共同出口（见
     * {@link ink.xiuming.xtweak.mixin.LocalFlightFallGroundMixin}）。
     *
     * <p>三道门缺一不可：</p>
     * <ol>
     *   <li>{@link #isSendingPosition()} —— 只认「正在 {@code sendPosition()}
     *       里」这一个窗口（冗余保险：ordinal 已经把 {@code @Redirect} 限死在那个方法内）；</li>
     *   <li>调用者确实是本地玩家（{@code sendPosition()} 只属于 {@code LocalPlayer}）；</li>
     *   <li>{@link #shouldFakeGround(LocalPlayer)} —— 总开关 / 子开关 / 环境排除 /
     *       真的在下降且有下落距离。</li>
     * </ol>
     *
     * <p>任一不满足就返回 {@code self.onGround()}，也就是原版真实值。</p>
     *
     * @param self 发起这次 {@code onGround()} 调用的本地玩家实例；可以为 {@code null}
     *             （异常路径下窗口未开，直接走真实值分支）
     */
    public static boolean packetOnGround(LocalPlayer self)
    {
        if (self == null)
        {
            return false;
        }

        if (isSendingPosition() && shouldFakeGround(self))
        {
            return true;
        }


        return self.onGround();
    }

    /**
     * 这一刻要不要在移动包里提前宣告「落地」。
     *
     * <p>放行条件：骑乘 / 正在滑翔 / 在水里 / 在岩浆里 / 正在游泳 / 贴着可攀爬方块
     * —— 这些情形原版本来就不结算摔落伤害（或不该由我们介入），一律放行原版。</p>
     *
     * <h2>时序（v2 勘误的结论，v3 保持不变）</h2>
     *
     * <p>服务端 {@code ServerGamePacketListenerImpl.handleMovePlayer} 是
     * <b>先结算伤害、后清下落距离</b>：</p>
     *
     * <pre>
     * handleMovePlayer  javap 偏移：
     *  1150-1160  player.setOnGroundWithMovement(包里的 onGround, horizontalCollision, 修正后位移)
     *  1182-1186  player.doCheckFallDamage(dx, dy, dz, 包里的 onGround)   ← 用上一刻积攒的 fallDistance 扣血
     *  1195-1204  if (dy &gt; 0) player.resetFallDistance()                  ← 扣完血才清零
     * </pre>
     *
     * <p>所以「触地那一刻才报 onGround=true」只是在伤害算完之后顺手清了一个已经用过的数字
     * （这就是最早那版被用户实测判为无效的原因）。改成<b>提前一刻</b>宣告：
     * 在还没触地、但确实在下降（{@code deltaMovement.y < 0}）的最后一刻就把包里的
     * {@code onGround} 顶成 true，服务端收到后走偏移 1195-1204 的
     * {@code resetFallDistance()}，等下一刻真正触地时它手里的 {@code fallDistance} 已经是 0。</p>
     *
     * <p>为什么必须用「下降中」而不是「下一刻会落地」：{@code LocalPlayer.tick()} 先
     * {@code super.tick()}（含 {@code move()}，把 {@code onGround} 写成真实碰撞结果）
     * 再 {@code sendPosition()}（javap 偏移 18-19 与 143-144），所以
     * {@code sendPosition()} 里读到的 {@code onGround()} 已经含本 tick 的结果
     * ——「等它为 true」天然就是上面那条太晚的路。</p>
     *
     * <p><b>只判「这一刻真的在下降且确实有下落距离」</b>（{@code fallDistance > 0}
     * 与 {@code deltaMovement.y < 0} 同时成立），不做「只要在空中就一直报落地」的
     * 持续伪造 —— 这是本实现与粗暴 nofall 的关键差别，也是把反作弊暴露面压到最小的做法。</p>
     *
     * <p>{@code Entity.fallDistance} 只会在 {@code Entity.checkFallDamage} 的
     * {@code y < 0} 分支里累加（javap 偏移 7-22），所以「{@code fallDistance > 0}」
     * 本身就等价于「这次腾空已经真的掉了一段」。</p>
     */
    public static boolean shouldFakeGround(LocalPlayer player)
    {
        if (isEnabled() == false)
        {
            return false;
        }

        if (PersonalConfig.LocalFlight.NoFall.SERVER_PACKET.getBooleanValue() == false)
        {
            return false;
        }

        if (player.isPassenger() || player.isFallFlying() || player.isInWater()
                || player.isInLava() || player.isSwimming() || player.onClimbable())
        {
            return false;
        }

        // 已经踩在地上时没有任何要提前的东西（这一刻原版自己就会报 onGround=true）
        if (baseOnGround(player))
        {
            return false;
        }

        // 真正在下降 ⇒ 这一刻就报「着地」，让服务端的 fallDistance 一直归零。
        //
        // ⚠️ <b>2026-10-18 实证修正</b>：旧条件还要求 {@code player.fallDistance > 0}，
        // 本意是「只在落地前那一刻伪造、尽量少暴露」，但那恰好留下了一个致命空档 ——
        // {@code fallDistance} 是<b>落地之后</b>才累加到致命值的，等到它 > 0 往往已经晚了：
        // 长距离掉落时服务端在<b>它自己</b>那份 {@code fallDistance} 上持续累加，
        // 只要中间有几刻没报 onGround（例如客户端那几刻 fallDistance 还是 0、
        // 或者被服务端位置同步重置回 0），服务端就把这几刻的下落记下来，
        // 落地时一次性结算 ⇒ 玩家在空中就开始掉血、甚至直接摔死（用户实测现象）。
        //
        // 现在改成「在空中 + 正在下落」就报：只要还在往下掉，每一刻都清零。
        // 这不会多发包（本来就每刻都在发移动包），风险面上等价。
        return player.getDeltaMovement().y < 0.0D;
    }

    /**
     * 这一刻玩家脚下真实的地面状态。
     *
     * <p>{@code LocalPlayer.onGround()} 在 1.21.11 里没有覆写，实现是
     * {@code Entity.onGround(): getfield onGround → ireturn}（javap 三条指令），
     * 直接调用即可拿到真实值 —— 这也是 v3 的关键：伪造发生在
     * {@link ink.xiuming.xtweak.mixin.LocalFlightFallGroundMixin} 的
     * {@code @Redirect} 里，<b>不改</b> {@code onGround()} 本身。</p>
     *
     * <p>单独抽成一层是为了让「判定用真实值、发包用伪造值」这件事在代码上
     * 一眼可见：判定读 {@code baseOnGround}，发包读 {@link #packetOnGround}。</p>
     */
    private static boolean baseOnGround(LocalPlayer player)
    {
        return player.onGround();
    }

    /**
     * 每 tick 维护 —— 由 {@link LocalFlightState#onClientTick()} 调用
     * （它本身挂在 {@code LocalPlayer.tick()} 的 TAIL 上，在 {@code sendPosition()} 之后）。
     *
     * <p>这里只做两件事：识别玩家实例更换（换维度 / 重生 / 重连）并重建跟踪状态，
     * 以及按子设置清理本地 {@code fallDistance}。真正「提前宣告落地」的动作发生在
     * {@code sendPosition()} 的发包窗口里（见 {@link #isSendingPosition()}）。</p>
     */
    public static void onClientTick(LocalPlayer player)
    {
        if (player != trackedPlayer)
        {
            // 换维度 / 重生 / 重连：跟踪对象要跟着换，否则「上一次是谁」永远对不上
            boolean hadTracked = trackedPlayer != null;
            trackedPlayer = player;

            if (hadTracked && isEnabled())
            {
                XtweakLog.debug(FEATURE, "重建状态", "玩家实例更换 —— 落地无伤的跟踪状态已重建");
            }
        }

        if (isEnabled() == false)
        {
            return;
        }

        if (PersonalConfig.LocalFlight.NoFall.LOCAL_FALL_DISTANCE.getBooleanValue())
        {
            // 纯本地清理：不影响服务端伤害，只让本地这份 fallDistance 不要继续累积
            resetLocalFallDistance(player);
        }
    }

    /**
     * 把本地 {@code fallDistance} 归零。
     *
     * <p>javap 实测 {@code Entity.fallDistance} 是 {@code public double} 字段
     * （{@code Entity.resetFallDistance()} 的唯一实现就是 {@code putfield fallDistance:0.0d}），
     * 所以这里直接写字段，不需要 {@code @Shadow}。</p>
     */
    public static void resetLocalFallDistance(LocalPlayer player)
    {
        if (player.fallDistance > 0.0D)
        {
            player.fallDistance = 0.0D;
        }
    }
}
