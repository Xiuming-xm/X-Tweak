package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * <b>鞘翅弹跳</b>（2026-10-17 新增）—— 滑翔中擦到地面时给一个「向上 + 向前」的速度脉冲，
 * 让你像打水漂一样贴着地面继续滑翔，而不是直接落地。
 *
 * <h2>1. 本功能的形态（客户端速度脉冲）</h2>
 *
 * <p>核心是「不改滑翔标志、只改速度」：擦地那一刻给一个向上的速度脉冲把人重新抬离地面，
 * 让原版的鞘翅滑翔物理继续照常计算，玩家自己靠俯仰角控制贴地飞行。</p>
 *
 * <p>不改标志的理由（javap 实测，见 {@link #onClientTick()} 的 javadoc）：共享标志 7 是
 * 服务端 → 客户端的同步数据，客户端改了服务端不认，下一帧同步就被覆盖回去；
 * 而且 {@code setSharedFlag} 与原版/其它模组抢同一条指令，属于高冲突面注入。</p>
 *
 * <ul>
 *   <li>注入点：{@code LivingEntity.travelFallFlying(Vec3)} 的 <b>HEAD</b>（记下进入本 tick 前的
 *       水平速度）与 <b>RETURN</b>（此时 {@code move()} 已跑完，{@code onGround()} 是本次移动后的
 *       真实结果）。两个都是方法边界，不写任何 {@code target=}；</li>
 *   <li>判定：只对 {@code LocalPlayer}、只在客户端、{@code onGround()} 为 true、进入本 tick 前
 *       的水平速度 ≥ 「最小触发速度」时触发；</li>
 *   <li>脉冲：{@code setDeltaMovement(水平方向 × 前推量, 强度, …)}，其中水平方向优先用
 *       {@code getLookAngle()}（滑翔时视线就是飞行方向），退化时用当前速度方向；</li>
 *   <li>保留滑翔（<b>2026-10-17 ③、2026-10-18 修正判据</b>）：<b>不</b>用 {@code @Invoker} 改
 *       客户端本地的共享标志 7 —— 那条路服务端根本不知道，下一帧服务端同步就把本地预测覆盖回去，
 *       表现就是「弹起后没有继续滑翔」。现在走与自动切换同一套三步：
 *       {@code tryToStartFallFlying()} 成功后发
 *       {@code ServerboundPlayerCommandPacket(START_FALL_FLYING)}（见 {@link ElytraGlideStart}）。
 *       弹跳那一刻人还踩在地上（{@code canGlide()} 为 false），所以当刻尝试多半失败；
 *       本类记下待办，由 {@link #onClientTick()}（{@code MinecraftTickMixin} 的 {@code Minecraft.tick()} TAIL）
 *       等到「服务端清掉滑翔标志的同步到达 + 人已被脉冲抬离地面」之后再重试，最多
 *       {@value #REGLIDE_RETRY_TICKS} 刻 —— <b>不能</b>拿「本地标志仍为 true」当成功判据，
 *       那是服务端还没同步过来的过期值（详见 {@link #onClientTick()} 的 javadoc）；</li>
 *   <li>冷却：{@code 5 tick} 内不重复脉冲，避免贴地抖动时每 tick 叠加。</li>
 * </ul>
 *
 * <h2>3. 安全阀（强制生效，不可关）</h2>
 *
 * <p>满足任一条件就<b>不弹</b>：</p>
 * <ul>
 *   <li>玩家周围 5×4×5 范围内存在<b>岩浆</b>方块；</li>
 *   <li>玩家 Y 坐标低于当前维度最低建筑高度 + 4 格（虚空边缘）。</li>
 * </ul>
 * <p>这两个判定比「弹起来」更重要：一次误弹进岩浆/虚空是不可逆的。</p>
 *
 * <h2>4. 已知限制</h2>
 *
 * <ul>
 *   <li><b>纯客户端预测</b>：服务端眼里你仍然在触地那一刻停止了滑翔，脉冲带来的位移
 *       会被服务端的「拉回」抵消一部分，表现为弹起高度比单机低、或在服务器上完全无效；</li>
 *   <li>续滑翔走「{@code tryToStartFallFlying()} + 发包」，所以能不能继续滑翔最终由
 *       <b>服务端</b>决定：服务端若因为「它那边还认为你在地上」拒绝，本类会重试到窗口用完，
 *       然后打一条明确的失败日志（不会假装成功）；</li>
 *   <li>「免摔伤」子设置只能清客户端的 {@code fallDistance}，<b>摔落伤害由服务端结算</b>，
 *       客户端开关免不了服务端的伤害（默认关闭）；</li>
 *   
 * </ul>
 */
public final class ElytraBounce
{
    /** 功能标识 —— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "elytraBounce";

    /** 同一次弹跳后的冷却（ tick）。 */
    private static final int COOLDOWN_TICKS = 5;

    /**
     * 弹起后「重进滑翔」最多重试几刻（2026-10-17 ③；2026-10-18 由 10 提到 20）。
     *
     * <p>这个预算现在必须同时覆盖两段等待：①「服务端清掉滑翔标志 → 同步包到达客户端」的
     * 网络往返（本地/低延迟 1~3 刻，高延迟服务器可能更久），②之后再等人被脉冲抬离地面。
     * 原来的 10 刻在同步稍慢时会被 ① 吃光，于是根本没机会走到发包那一步 —— 这也是
     * 旧实现「偶尔能好、多数不行」的放大器。</p>
     */
    private static final int REGLIDE_RETRY_TICKS = 20;

    /** 岩浆检测半径（水平格数）。 */
    private static final int LAVA_RADIUS = 2;

    /** 虚空保护：低于维度最低高度 + 该值时不弹。 */
    private static final double VOID_MARGIN = 4.0D;

    /** 上一次成功弹跳的 tick（{@code LocalPlayer.tickCount}）；-1 表示还没弹过。 */
    private static int lastBounceTick = -1;

    /** 「弹起后重进滑翔」还剩多少刻的重试预算（0 = 没有待办）。 */
    private static int reglideTicks;

    /** 最近一次弹跳发生在哪个 {@code tickCount}（弹跳那一 tick 还带着旧的滑翔标志，别急着判成功）。 */
    private static int reglideArmedTick = -1;

    /** 本次待办里 {@code START_FALL_FLYING} 包发出去了没有 —— 只用于「成功日志不重复打」。 */
    private static boolean reglideSent;

    private ElytraBounce()
    {
    }

    /** 总开关（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue();
    }

    /**
     * 处理 {@code travelFallFlying} 的 RETURN。
     *
     * @param player  本次移动的实体（非 {@code LocalPlayer} 直接忽略）
     * @param preSpeed 进入本 tick 前的水平速度（HEAD 注入记录）
     * @return {@code true} 表示本次触发了弹跳（调用方只据此决定要不要记一次脉冲，
     *         滑翔标志位一律由 {@code ElytraGlideStart} 那条路负责，本方法不写标志）
     */
    public static boolean onFallFlyingTravelReturn(LocalPlayer player, double preSpeed)
    {
        if (isEnabled() == false || player == null)
        {
            return false;
        }

        if (player.level().isClientSide() == false)
        {
            return false;
        }

        if (player.onGround() == false)
        {
            return false;
        }

        if (PersonalConfig.ElytraBounce.ONLY_WHILE_GLIDING.getBooleanValue() && player.isFallFlying() == false)
        {
            return false;
        }

        // 「蹲下时停止弹跳」（2026-10-19 新增，默认开）：按着潜行键落地就不弹。
        // 读物理按键而不是 isCrouching()：滑翔中 isCrouching() 可能因服务端同步 /
        // 「能否潜行」而不成立，而这里要的正是「玩家按没按那个键」。
        if (PersonalConfig.ElytraBounce.STOP_WHEN_SNEAKING.getBooleanValue() && player.isShiftKeyDown())
        {
            return false;
        }

        double minSpeed = PersonalConfig.ElytraBounce.MIN_SPEED.getDoubleValue();

        if (preSpeed < minSpeed)
        {
            return false;
        }

        if (player.tickCount - lastBounceTick < COOLDOWN_TICKS)
        {
            return false;
        }

        if (isNearLavaOrVoid(player))
        {
            return false;
        }

        Vec3 delta = player.getDeltaMovement();
        Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);

        if (flat.lengthSqr() < 1.0E-6D)
        {
            Vec3 look = player.getLookAngle();
            flat = new Vec3(look.x, 0.0D, look.z);
        }

        if (flat.lengthSqr() > 1.0E-6D)
        {
            flat = flat.normalize();
        }

        double strength = PersonalConfig.ElytraBounce.STRENGTH.getDoubleValue();
        // 前推量跟着进入速度走，但同样封顶，避免高速时越弹越快
        double forward = Math.min(preSpeed, 1.0D) * 0.25D + 0.05D;

        player.setDeltaMovement(
                delta.x * 0.5D + flat.x * forward,
                strength,
                delta.z * 0.5D + flat.z * forward
        );

        if (PersonalConfig.ElytraBounce.NO_FALL_DAMAGE.getBooleanValue())
        {
            player.resetFallDistance();
        }

        lastBounceTick = player.tickCount;

        // ③（2026-10-17）：弹起后「续滑翔」必须走发包这条路（tryToStartFallFlying + 包）。
        // 此刻 move() 刚跑完、人还踩在地上（onGround=true），canGlide() 必然为 false，
        // 所以当刻尝试多半会失败；记下待办，由 onClientTick() 在真的离地之后重试。
        boolean sent = ElytraGlideStart.start(player);
        reglideTicks = sent ? 0 : REGLIDE_RETRY_TICKS;
        reglideArmedTick = player.tickCount;
        reglideSent = sent;

        return true;
    }

    /**
     * 客户端 tick 入口（由 {@code MinecraftTickMixin} 在 {@code Minecraft.tick()} 的 TAIL 调用）——
     * 处理「弹起后重新进入滑翔」的重试（2026-10-17 ③，2026-10-18 修正判据）。
     *
     * <p>为什么不能只在 {@link #onFallFlyingTravelReturn} 里做：那个回调发生在
     * {@code travelFallFlying} 的 RETURN，此时 {@code move()} 刚结束、人已经触地，
     * {@code tryToStartFallFlying()} 里的 {@code canGlide()}（含 {@code !onGround()}）为 false。
     * 速度脉冲要等下一 tick 才把人抬起来，所以重试必须发生在「客户端已经离地」之后的某个 tick。</p>
     *
     * <h2>【2026-10-18 修正】为什么原来「弹起后不重新滑翔」</h2>
     *
     * <p>旧判据是 {@code if (player.isFallFlying()) { reglideTicks = 0; return; }} ——
     * 只要<b>本地</b>滑翔标志是 true 就算「续上了，收工」。但 javap 实测这条标志在本工程里
     * 客户端<b>根本不清</b>：{@code LivingEntity.updateFallFlying()} 在
     * {@code level().isClientSide()} 为 true 时（偏移 4-11）直接跳到 return，
     * 只有服务端会走 {@code canGlide() == false → setSharedFlag(7, false)}。
     * 也就是说客户端的标志 7 完全来自服务端同步，<b>服务端清掉之后要等同步包到达才变 false</b>，
     * 中间有一段「过期 true」窗口。</p>
     *
     * <p>时序（弹跳发生在 tick N）：N 那 tick {@code onGround} 仍为 true → {@code start()} 必然失败，
     * 待办挂上；N+1 的钩子里本地标志还是过期的 true → 旧代码判定成功、
     * {@code reglideTicks} 归零、<b>一个包都没发</b>；N+2 服务端同步到达、标志变 false，
     * 但重试代码已经不再执行 ⇒ 人开始下落。低延迟下同步恰好早到就会「偶尔能好」，表现为竞态。</p>
     *
     * <p>因此不能删 {@link ElytraGlideStart#start} 里 {@code isFallFlying()} 那道护栏：
     * javap 显示服务端 {@code handlePlayerCommand} 的 action 7 分支在
     * {@code ServerPlayer.tryToStartFallFlying()} 返回 false 时会调 {@code stopFallFlying()}，
     * 而 {@code tryToStartFallFlying()} 的第一个条件就是「不得已在滑翔」——
     * 无脑重发反而会把正在进行的滑翔掐断。</p>
     *
     * <p><b>修法</b>：把「本地标志 true」拆成两种含义 ——
     * 发过包且标志持续 true ⇒ 服务端确实接受了；<b>没发过包时标志为 true 不代表成功</b>，
     * 只继续等同步（这期间一个包都不发，保住护栏），等它真的变 false 且已离地，
     * 才 {@code try + 发包}。等不到就明确报失败，不假装成功。</p>
     */
    public static void onClientTick()
    {
        if (reglideTicks <= 0)
        {
            return;
        }

        if (isEnabled() == false)
        {
            reglideTicks = 0;

            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            reglideTicks = 0;

            return;
        }

        // 弹跳那一 tick：共享标志 7 还是弹跳前的值，先让一 tick 再判。
        // （tickCount 变小 = 换了玩家实体 / 重生，旧的待办作废。）
        if (player.tickCount <= reglideArmedTick)
        {
            if (player.tickCount < reglideArmedTick)
            {
                reglideTicks = 0;
            }

            return;
        }

        if (player.isFallFlying())
        {
            // 本地标志为 true。分两种含义：
            //   ① 我们已经发过 START_FALL_FLYING ⇒ 服务端接受了续滑翔，本次待办完成；
            //   ② 还没发过包 ⇒ **无法区分**「服务端本来就还在滑翔」与「服务端已清标志、
            //      同步包未到」。绝不能在这里收工（旧代码正是在这里静默放弃的），
            //      也不发包（护栏要求：无脑重发会掐断滑翔）。只消耗预算继续等同步翻成 false。
            if (reglideSent)
            {
                reglideTicks = 0;

                return;
            }

            // 等足窗口仍是 true ⇒ 认定服务端那边还在滑翔，本次弹跳不需要插手。
            // 这不是失败：滑翔还在。
            --reglideTicks;

            return;
        }

        // 到这里本地标志已经是 false（服务端把玩家移出滑翔了，或本地预测还没生效）。
        if (reglideSent)
        {
            // 已经发过包：**绝不能重发**。javap 实测服务端 action 7 分支在
            // ServerPlayer.tryToStartFallFlying() 返回 false 时会调 stopFallFlying() 掐断滑翔，
            // 而它的第一个条件就是「不得已在滑翔」—— 重发有可能正好撞上这个分支。
            // 只留预算等本地标志翻回 true（或明确超时）。
            if (--reglideTicks <= 0)
            {
                giveUpReglide("已发 START_FALL_FLYING，但 " + REGLIDE_RETRY_TICKS
                        + " 刻内本地仍未回到滑翔状态（服务端可能拒绝了：它那边认为你仍在地上 / 没有可用的鞘翅）");
            }

            return;
        }

        if (player.onGround())
        {
            // 还在地上：脉冲还没把人抬起来（或已经真正落地）——等，别发无效包。
            if (--reglideTicks <= 0)
            {
                giveUpReglide("弹起后 " + REGLIDE_RETRY_TICKS + " 刻仍在地面（脉冲没把人抬起来 / 已落地）");
            }

            return;
        }

        if (ElytraGlideStart.start(player))
        {
            reglideSent = true;

            XtweakLog.debug("鞘翅弹跳", "续滑翔",
                    "弹起后第 {} 刻重进滑翔成功（已发 START_FALL_FLYING）",
                    player.tickCount - reglideArmedTick);

            return;
        }

        if (--reglideTicks <= 0)
        {
            giveUpReglide("弹起后离地，但 " + REGLIDE_RETRY_TICKS + " 刻内都没能重新进入滑翔");
        }
    }

    /** 续滑翔失败的明确日志（只打一次，不刷屏）。 */
    private static void giveUpReglide(String reason)
    {
        reglideTicks = 0;

        XtweakLog.once("elytraBounce.reglideFailed", "鞘翅弹跳", "续滑翔",
                "{}：tryToStartFallFlying() 一直没成功（服务端可能仍认为你在地上 / 身上没有可用鞘翅）。"
                        + "本次弹跳不会假装成功；如果还在空中，按一下跳跃键即可重新滑翔",
                reason);
    }

    /** 安全阀：附近有岩浆，或已经在虚空边缘时不弹。 */
    private static boolean isNearLavaOrVoid(LocalPlayer player)
    {
        Level level = player.level();

        if (player.getY() < level.getMinY() + VOID_MARGIN)
        {
            return true;
        }

        BlockPos center = player.blockPosition();

        for (int dx = -LAVA_RADIUS; dx <= LAVA_RADIUS; dx++)
        {
            for (int dy = -2; dy <= 1; dy++)
            {
                for (int dz = -LAVA_RADIUS; dz <= LAVA_RADIUS; dz++)
                {
                    if (level.getBlockState(center.offset(dx, dy, dz)).is(Blocks.LAVA))
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }
}
