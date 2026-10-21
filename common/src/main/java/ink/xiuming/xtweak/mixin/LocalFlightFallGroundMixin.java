package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import ink.xiuming.xtweak.feature.LocalNoFall;
import net.minecraft.client.player.LocalPlayer;

/**
 * 「落地无伤」v3 的<b>唯一改动点</b>：只替换 {@code LocalPlayer.sendPosition()} 里读到的
 * {@code onGround()}，一个字都不写实体状态（需求 #2 要求解决「顿挫感 + 空中能跳」）。
 *
 * <h2>v1 / v2 的根因（为什么写实体状态一定会毁手感）</h2>
 *
 * <p>{@code Entity.setOnGround(boolean)} 的实现是
 * {@code putfield onGround; checkSupportingBlock(z, null)}（javap 偏移 0-11）
 * —— 写的<b>就是本地该真状态</b>。而 {@code LocalPlayer.tick()} 的顺序是
 * 「先 {@code super.tick()}（{@code LivingEntity.tick → aiStep → travel → move}），
 * 再 {@code sendPosition()}」（javap 偏移 18-19 与 143-144），
 * 所以 v2 在 {@code sendPosition()} 入口写下的 {@code onGround=true}
 * <b>会完整活过下一 tick 的输入与物理阶段</b>，直到 {@code Entity.move()} 偏移 468
 * 的 {@code setOnGroundWithMovement(...)} 用真实碰撞结果覆盖它为止
 * （{@code Player.tick()} 开头只在旁观 / 骑乘时调 {@code setOnGround(false)}，
 * 普通生存玩家走不到那一支）。</p>
 *
 * <p>1.21.11 客户端里读 {@code onGround()} 的物理位置（javap 逐个核对）：</p>
 *
 * <pre>
 * LivingEntity.getFrictionInfluencedSpeed(F)   0-26   onGround() ? getSpeed()*0.216/(f^3) : getFlyingSpeed()
 * LivingEntity.travelInAir(Vec3)               5-30   onGround() ? 脚下方块.getFriction() : 1.0f   → 再 *0.91
 * LivingEntity.aiStep()                        436    onGround() 为假时走「跳跃 / 落地」的另一支
 * LivingEntity.aiStep()                      379/411 水中 / 岩浆里的跳跃门槛读 onGround()
 * LivingEntity.knockback(DDD)                   135   读 onGround()
 * LivingEntity.travelInWater(Vec3,D,Z,D)         35   读 onGround()
 * LocalPlayer.aiStep()                       617-625  if (abilities.flying && onGround()) jumpFromGround()
 * LocalPlayer.aiStep()                      1096-1133 着地时自动关掉创造飞行
 * Player.getDestroySpeed(BlockState)             162   读 onGround()
 * Player.isAboveGround(F) / canCriticalAttack / isSweepAttack / getMovementEmission
 * </pre>
 *
 * <ul>
 *   <li>{@code getFrictionInfluencedSpeed}：腾空本该 {@code getFlyingSpeed()}（0.02 级），
 *       伪造着地后按地面公式给出<b>大约 10 倍</b>的水平加速度 → 速度突变。</li>
 *   <li>{@code travelInAir}：腾空本该恒为 {@code 1.0f} 空气摩擦，伪造着地后取
 *       <b>脚下方块的摩擦</b>（草地 0.6）→ 空中水平速度被多衰减一次。</li>
 *   <li>{@code LivingEntity.aiStep():436-463}：{@code jumping} 为真且
 *       {@code onGround()} 为真且 {@code noJumpDelay == 0} 时，
 *       偏移 463 直接 {@code jumpFromGround()}；而 {@code jumpFromGround()} 自己
 *       <b>不读</b> {@code onGround}（javap 偏移 0-40 只读 {@code getJumpPower()} 与
 *       {@code getDeltaMovement()}）—— 所以「空中能跳」正是这一处读了被污染的
 *       {@code onGround()}。按住跳跃键在空中下落时，每一 tick 都会重新满足条件。</li>
 * </ul>
 *
 * <h2>v3：{@code @Redirect} 只落在 {@code sendPosition()} 的 6 个 {@code onGround()} 调用点上</h2>
 *
 * <pre>
 * LocalPlayer.sendPosition()  javap 里 onGround() 的 6 次调用（字节码偏移）：
 *  161 → ServerboundMovePlayerPacket$PosRot     (Vec3, float, float, boolean, boolean)
 *  195 → ServerboundMovePlayerPacket$Pos        (Vec3, boolean, boolean)
 *  233 → ServerboundMovePlayerPacket$Rot        (float, float, boolean, boolean)
 *  254 → 只被 StatusOnly 那条 {@code if_icmpne} 的比较读（不发包，只判定）
 *  280 → ServerboundMovePlayerPacket$StatusOnly (boolean, boolean)
 *  350 → 落到 putfield LocalPlayer.lastOnGround（收尾记账）
 * </pre>
 *
 * <h2>v3.1 勘误：{@code ordinal=N} 是<b>候选表下标</b>，「候选」由 {@code @At} 自己决定</h2>
 *
 * <p>v3 第一版用 {@code @At(value = "INVOKE", ordinal = 0..4)} 点名这 6 处，
 * 这是一个<b>致命的误解</b>：{@code ordinal} 数的是「该 {@code method} 里
 * <b>匹配这条 {@code @At} 的指令</b>按字节码顺序的第 N 条」。
 * 关键在于 {@code @At(value="INVOKE")} <b>不写 target</b> 时，
 * 候选集就是<b>全部 INVOKE</b>，于是候选表前 5 条是：</p>
 *
 * <pre>
 *  ordinal 0 → 偏移   1  invokevirtual sendIsSprintingIfNeeded:()V      ← 返回 void
 *  ordinal 1 → 偏移   5  invokevirtual isControlledCamera:()Z
 *  ordinal 2 → 偏移  12  invokevirtual getX:()D
 *  ordinal 3 → 偏移  22  invokevirtual getY:()D
 *  ordinal 4 → 偏移  32  invokevirtual getZ:()D
 * </pre>
 *
 * <p>也就是说 v3 第一版真正的错误<b>不是</b>「ordinal 算错了 4 位」，而是
 * 「候选集里混进了 5 条无关 INVOKE」（偏移 1 / 5 / 12 / 22 / 32）。
 * 于是 {@code ordinal = 0} 落到了 {@code sendIsSprintingIfNeeded()V} 上 ——
 * 启动期实测崩溃（{@code logs/latest.log} 21:57:14）：</p>
 *
 * <pre>
 * InvalidInjectionException: @Redirect handler method class_746::xtweak$noFallGroundPosRot
 *   has an invalid signature. Found unexpected return type boolean, expected void.
 *   Handler signature: (Lnet/minecraft/class_746;)Z
 *   Expected signature: (Lnet/minecraft/class_746;)V
 * → 展开：Mixin [xtweak-common.mixins.json:LocalFlightFallGroundMixin] FAILED during APPLY
 * </pre>
 *
 * <p>{@code expected void} 正是 {@code sendIsSprintingIfNeeded()V} 的返回类型，
 * 与 {@code javap} 数出来的 ordinal 表逐字对上 —— 这就是「ordinal 指错指令」的完整证据链。</p>
 *
 * <h2>v3.3 修法（本轮根因）：{@code target} 不写 owner，只写成员选择器</h2>
 *
 * <p><b>v3.2 为什么仍然 0 命中</b>（{@code logs/latest.log} 22:15:41，第 901 行）：
 * v3.2 猜的 owner 是 {@code Entity}，而 {@code javac} 发出的 {@code invokevirtual}
 * 的 owner 是<b>接收者的编译期静态类型</b>。在 {@code LocalPlayer.sendPosition()} 里
 * 接收者是 {@code this}，所以 owner 是 {@code class_746}（{@code LocalPlayer}），
 * <b>不是</b>声明类 {@code class_1297}（{@code Entity}）。</p>
 *
 * <p>本轮不再靠 named jar 推断，而是直接对 <b>intermediary 命名空间</b>的
 * {@code class_746.class} 做 {@code javap -p -c}（来源：
 * {@code %USERPROFILE%\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\}
 * {@code minecraft-merged-intermediary\1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\...jar}，
 * 即 Loom 运行期真正使用的 intermediary Minecraft）。结果：</p>
 *
 * <pre>
 * private void method_3136();                       // = LocalPlayer.sendPosition()V
 *  161: invokevirtual #355  // Method method_24828:()Z
 *  195: invokevirtual #355  // Method method_24828:()Z
 *  233: invokevirtual #355  // Method method_24828:()Z
 *  254: invokevirtual #355  // Method method_24828:()Z
 *  280: invokevirtual #355  // Method method_24828:()Z
 *  350: invokevirtual #355  // Method method_24828:()Z
 *
 * #355 = Methodref #2.#354  // net/minecraft/class_746.method_24828:()Z
 * </pre>
 *
 * <p>{@code javap} 打印的 {@code // Method method_24828:()Z} 是<b>省略 owner 的简写</b>；
 * 真正的 owner 要看常量池那一项：{@code net/minecraft/class_746}。
 * 6 条指令共用同一个常量池项 {@code #355}，所以它们的 owner / name / descriptor
 * 相同。</p>
 *
 * <p>本轮把 target 写成 <b>不带 owner 的成员选择器</b>，并用 {@code ordinal}
 * 把 6 条指令逐条点名（<b>6 个 {@code @At}</b>，ordinal = 0..5）：</p>
 *
 * <pre>
 * ordinal 0 → 偏移 161 → ServerboundMovePlayerPacket$PosRot     (Vec3,float,float,Z,Z)
 * ordinal 1 → 偏移 195 → ServerboundMovePlayerPacket$Pos        (Vec3,Z,Z)
 * ordinal 2 → 偏移 233 → ServerboundMovePlayerPacket$Rot        (float,float,Z,Z)
 * ordinal 3 → 偏移 254 → StatusOnly 分支的 if_icmpne 比较读（不发包）
 * ordinal 4 → 偏移 280 → ServerboundMovePlayerPacket$StatusOnly (Z,Z)
 * ordinal 5 → 偏移 350 → putfield LocalPlayer.lastOnGround      （收尾记账）
 * </pre>
 *
 * <h3>为什么必须用 ordinal 逐条点名，而不是让一个 {@code @At} 命中 6 次</h3>
 *
 * <p>{@code @Redirect} 是「一条指令换一次调用」的注入器，一个 {@code @At}
 * 只绑定<b>一条</b>目标指令。本工程 21:57:14 那次的崩溃日志正好把这件事钉死了：</p>
 *
 * <pre>
 * &#64;At(value = "INVOKE")          // 不写 target：候选 = method_3136() 体内全部 INVOKE
 * ordinal = 0  → 偏移 1  invokevirtual sendIsSprintingIfNeeded:()V
 * InvalidInjectionException: handler has an invalid signature.
 *   Found unexpected return type boolean, expected void.
 * </pre>
 *
 * <p>{@code ordinal = 0} 落到「候选表第 0 条」而不是「第 0 条 onGround」，
 * 并且 Mixin 只拿<b>那一条</b>指令去校验签名 —— 这同时证明了
 * (a) ordinal 是<b>候选表下标</b>、(b)「一个 {@code @At} = 一条指令」。
 * 所以 6 处调用点必须由 6 个带 ordinal 的 {@code @At} 分别接管。</p>
 *
 * <p>本轮不再靠 named jar / 常量池推断 ordinal，而是直接在
 * <b>intermediary 运行期命名空间</b>里数：{@code method_3136()V} 体内
 * {@code method_24828()Z} 共 <b>6</b> 次调用（同一个常量池项 {@code #355}），
 * 候选表长度 = 6，下标连续 0..5。构建产物可在 {@code xtweak-fabric.jar} 里
 * 用 {@code javap -v} 逐个复核（{@code atRemap=false}、{@code ordinal} 原样保留）。</p>
 *
 * <p>这不是「另一种猜测」，而是 Mixin 自己的匹配语义决定的：{@code javap -c} 反汇编
 * {@code org.spongepowered.asm.mixin.injection.selectors.TargetSelector} 与之配套的
 * {@code MemberInfo.matches(String owner, String name, String desc)} 是</p>
 *
 * <pre>
 * if (this.desc != null &amp;&amp; desc != null &amp;&amp; !this.desc.equals(desc)) return NONE;
 * if (this.owner != null &amp;&amp; owner != null &amp;&amp; !this.owner.equals(owner)) return NONE;
 * if (this.name != null &amp;&amp; name != null) { ... name.equals(...) ... }
 * return EXACT_MATCH;
 * </pre>
 *
 * <p>—— {@code owner == null} 时那条 {@code owner} 检查<b>整条被 {@code ifnull} 跳过</b>，
 * 于是任意 owner 的同名同描述符调用都会命中。所以「不写 owner」在 Mixin 0.8.7
 * （本工程 {@code mixin_version=0.17.4+mixin.0.8.7}）下是受支持的写法，
 * 而且它让「owner 猜错」这一类风险<b>结构性归零</b>：
 * v3.2 写死的 {@code Lnet/minecraft/class_1297;} 换成 owner-less 之后，
 * 即使将来原版把 {@code onGround()} 的接收者类型改掉，这里也不会再 0 命中。</p>
 *
 * <p>配套加 {@code remap = false}：{@code method_24828()Z} 本来就是<b>运行期
 * intermediary 名字</b>，没有任何东西需要再被重映射。写成 owner-less 之后如果被
 * 注解处理器补上 owner（历史上出现过补成 {@code class_1297} 再整体重映射回
 * {@code class_1297} 的情况），就会重演 v3.2 的 0 命中；{@code remap = false}
 * 明确关掉这条路径，并让构建期可静态核对（见下）。</p>
 *
 * <p>为什么不用 Mojang 名写 target：本工程曾因 target 字符串被二次加前缀变成
 * {@code LLnet/minecraft/...} 而在 PREPARE 阶段崩过；intermediary 名本来就是
 * 运行期真正存在的名字，属于本项目硬约束 4 里「优先用 intermediary target 字符串」
 * 的那一档。</p>
 *
 * <p>第 6 处（偏移 350，写 {@code lastOnGround}）<b>也在这 6 处之内、也一起被接管</b>，
 * 这是刻意的：{@code lastOnGround} 的语义就是「<b>这一刻实际发给服务端的是什么</b>」
 * （它只被 {@code sendPosition()} 偏移 250-268 的 {@code StatusOnly} 判定读），
 * 让它与发出去的值一致才是正确的；否则会出现
 * 「包已经报了 true、记账还写着 false」的错位，下一 tick 白补一个 {@code StatusOnly}。
 * 注意这里被替换的是 {@code invokevirtual onGround()} 这一条<b>读取</b>指令，
 * 写字段的 {@code putfield lastOnGround:Z}（偏移 353）<b>原样保留</b>，
 * 只是它拿到的值来自被接管的读取。</p>
 *
 * <p>这 6 处<b>必须全部接管</b>，不能只接管其中一条：{@code sendPosition()}
 * 的四条发包分支（PosRot / Pos / Rot / StatusOnly）各自读一次 {@code onGround()}，
 * 只接管其中一条就会留下「包里报的是真值、{@code lastOnGround} 记的是伪造值」这类
 * 自相矛盾。{@code injectors.defaultRequire = 1} 只保证「≥1 命中」，
 * 「6 处都中」靠的是 6 个 ordinal 各自唯一命中，由构建期 javap 逐个核对。</p>
 *
 * <p>{@link LocalNoFall#isSendingPosition()} 这个窗口是<b>冗余保险</b>：
 * ordinal 已经把范围限死在 {@code sendPosition()} 内，但多一道
 * 「确认此刻正在发包」的门，可以让「将来原版给 {@code sendPosition()} 加重载 /
 * 挪动调用顺序」这类漂移至少不会变成「本地物理被伪造」。
 * 窗口由 {@link LocalFlightFallGuardMixin} 在该方法的 HEAD / RETURN 上开关。
 * 另外它天然让 {@code StatusOnly} 分支里 {@code lastOnGround != onGround()}
 * 那条比较不会自己跟自己打架 —— 两次读取拿到的是同一份被替换后的值。</p>
 *
 * <p>还有一点必须说清楚：{@code sendPosition()} 的 6 次 {@code onGround()}
 * 在<b>运行期 intermediary 命名空间</b>里全部是
 * {@code invokevirtual net/minecraft/class_746.method_24828:()Z}
 * （同一个常量池项 {@code #355}；{@code class_746} 自己<b>没有</b>覆写
 * {@code method_24828}，它继承自 {@code class_1297}，但 {@code javac} 发出的
 * {@code invokevirtual} owner 是<b>接收者的静态类型</b> = {@code class_746}），
 * 所以 {@code @Redirect} 的处理方法签名必须是 {@code (LocalPlayer)Z} ——
 * 即「目标调用的接收者 + 目标调用自己的参数表」，再返回目标指令的返回类型。
 * 这里的调用来自 {@code sendPosition()}，接收者就是 {@code this}，参数表为空。</p>
 *
 * <h2>靶子确认（javap -p -c，<b>intermediary 运行期命名空间</b>）</h2>
 *
 * <p>证据来源：{@code %USERPROFILE%\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\}
 * {@code minecraft-merged-intermediary\1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\}
 * {@code minecraft-merged-intermediary-....jar}（Loom 运行期真正加载的那一份，
 * SHA-256 {@code F21689D0...BE5B}），对 {@code net/minecraft/class_746.class}
 * 执行 {@code javap -p -c} / {@code javap -p -v}。</p>
 *
 * <ul>
 *   <li>{@code net.minecraft.class_746} 的类声明是
 *       {@code public class class_746 extends class_742} —— <b>class</b>
 *       （不是 interface），所以本 mixin 写成 {@code abstract class}。</li>
 *   <li>该类里 {@code method_3136}（= {@code sendPosition()}）<b>只有 1 个</b>
 *       （{@code private void method_3136();}），所以 {@code method} 里写
 *       <b>完整描述符</b> {@code method_3136()V} 是唯一命中（硬约束 2 的要求）。</li>
 *   <li>本文件的 6 个 {@code @At} <b>都没有 owner</b>，只有成员选择器
 *       {@code target = "method_24828()Z"} 加一个 {@code ordinal}；字符串里
 *       {@code Lnet/minecraft/...} 出现 <b>0 次</b>，从结构上不可能退化成
 *       {@code LLnet/minecraft/...}。</li>
 *   <li>被接管的指令返回 {@code boolean}、接收者是 {@code this}、参数表为空，
 *       所以 6 个 {@code @Redirect} 处理方法都返回 {@code boolean}、第一个参数是
 *       {@code LocalPlayer} —— 签名不匹配是 APPLY 阶段启动崩溃的第一大原因
 *       （本项目硬约束 2），这里对应。</li>
 * </ul>
 *
 * <h2>关闭开关时的等价性</h2>
 *
 * <p>{@link LocalNoFall#setSendingPosition(boolean)} 在总开关关闭时<b>直接返回</b>，
 * 线程标志永远是 {@code null} → {@link LocalNoFall#isSendingPosition()} 恒 false
 * → 这 6 处读取全部走 {@link LocalNoFall#packetOnGround(LocalPlayer)} 里的
 * {@code return self.onGround();} 那一支（而 {@code SERVER_PACKET} 子开关关着时，
 * {@code shouldFakeGround} 也会返回 false，同样落到这一支），
 * 逐字节等价于没有这个 mixin（参数表为空、返回值就是原调用结果）。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalFlightFallGroundMixin
{
    /**
     * {@code sendPosition()} 里 6 次 {@code onGround()} 读取代理的<b>共同出口</b>。
     *
     * <p>名字只用于区分 6 个 handler，行为相同；下面 6 个 {@code @At} 是
     * 同一个成员选择器 {@code method_24828()Z} 配 6 个不同的 {@code ordinal}。</p>
     */
    private boolean xtweak$noFallGround(LocalPlayer self)
    {
        return LocalNoFall.packetOnGround(self);
    }

    /** ordinal 0 → 偏移 161：{@code ServerboundMovePlayerPacket$PosRot} 的第 4 个参数。 */
    @Redirect(method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 0, remap = false))
    private boolean xtweak$noFallGround0(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    /** ordinal 1 → 偏移 195：{@code ServerboundMovePlayerPacket$Pos} 的第 2 个参数。 */
    @Redirect(method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 1, remap = false))
    private boolean xtweak$noFallGround1(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    /** ordinal 2 → 偏移 233：{@code ServerboundMovePlayerPacket$Rot} 的第 3 个参数。 */
    @Redirect(method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 2, remap = false))
    private boolean xtweak$noFallGround2(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    /** ordinal 3 → 偏移 254：{@code lastOnGround != onGround()} 的 {@code if_icmpne} 比较读（不发包）。 */
    @Redirect(method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 3, remap = false))
    private boolean xtweak$noFallGround3(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    /** ordinal 4 → 偏移 280：{@code ServerboundMovePlayerPacket$StatusOnly} 的第 1 个参数。 */
    @Redirect(method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 4, remap = false))
    private boolean xtweak$noFallGround4(LocalPlayer self) { return this.xtweak$noFallGround(self); }

    /**
     * ordinal 5 → 偏移 350：{@code putfield LocalPlayer.lastOnGround} 的取值。
     *
     * <p>{@code lastOnGround} 的语义就是「这一刻实际发给服务端的是什么」，
     * 必须与发出去的值一致，否则会出现「包已经报了 true、记账还写着 false」的错位，
     * 下一 tick 白补一个 {@code StatusOnly}。注意被替换的是
     * {@code invokevirtual method_24828()} 这一条<b>读取</b>指令，
     * 写字段的 {@code putfield lastOnGround:Z}（偏移 353）<b>原样保留</b>，
     * 只是它拿到的值来自被接管的读取。</p>
     */
    @Redirect(method = "sendPosition()V", at = @At(value = "INVOKE",
            target = "method_24828()Z", ordinal = 5, remap = false))
    private boolean xtweak$noFallGround5(LocalPlayer self) { return this.xtweak$noFallGround(self); }
}
