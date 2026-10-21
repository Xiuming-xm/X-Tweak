package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 自由泳 —— 浮在水面游泳时不再被水的浮力上下颠。
 *
 * <p><b>做法</b>（本工程目标版本 1.21.11；每 tick 驱动一次）：</p>
 *
 * <pre>
 * public static void handle(Player player) {
 *     if (!canFreestyle(player)) return;
 *     Vec3 motion = player.getDeltaMovement();
 *     player.setDeltaMovement(motion.x, 0, motion.z);
 * }
 *
 * public static boolean canFreestyle(Player player) {
 *     if (不是原版状态 || !开关 || !player.isSwimming() || player.isUnderWater()
 *             || !可执行动作) return false;
 *     return player.getDeltaMovement().y &gt;= 0;
 * }
 * </pre>
 *
 * <p><b>依赖 1.6 的本地游泳状态</b>：水面（{@code !isUnderWater()}）本来<b>进不去</b>原版游泳状态
 * （见 {@link ShallowSwimming} 里 {@code Entity.updateSwimming()} 的 javap 分析），
 * 所以只有先开「浅水游泳」把 {@code swimming} 置起来，本功能才有 {@code isSwimming()} 可判。
 * 两者是<b>上下游依赖</b>：关掉浅水游泳时，本功能在浅水里基本不会触发。</p>
 *
 * <p><b>为什么只锁 y</b>：水里游泳时 {@code LivingEntity.travel()} → {@code travelInWater}
 * 每 tick 给 y 叠加浮力（{@code += 0.04} 之类的 buoyancy）再扣重力，于是水面上下颠。
 * 这里把 y 直接清零、x/z 原样保留 —— 不碰 {@code travel()}、不碰 {@code Pose}。</p>
 *
 * <p><b>会不会被服务端拉回</b>：改的是<b>速度</b>不是位置。原版服务端唯一的距离校验阈值是
 * “100 格/包（鞘翅 300）× 本 tick 收到的移动包数”，游泳量级根本触发不了；
 * 而且水里 {@code noBlocksAround()} 为 false（该判定用 {@code isAir}），不会累计悬空 tick 被踢。
 * 详见分析报告 §7。</p>
 *
 * <p><b>纯客户端</b>：{@code getDeltaMovement()/setDeltaMovement(Vec3)} 都是本地模拟量，
 * 随位置包上报，不发额外协议包。</p>
 */
public final class FreestyleSwim
{
    /** 日志里的功能名（与配置项显示名一致，一条日志就能看出是哪个功能）。 */
    private static final String FEATURE = "自由泳";

    /** 故障隔离用的功能标识（= 配置文件名 {@code freestyle}，界面标黄按它匹配）。 */
    private static final String FEATURE_ID = "freestyle";

    private FreestyleSwim()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.FREESTYLE.getBooleanValue();
    }

    /**
     * 每客户端 tick 调一次（由 {@code MinecraftTickMixin} 在 {@code Minecraft.tick()}
     * 的 TAIL 处驱动；那时玩家本 tick 的 {@code aiStep()/travel()/move()} 已经跑完，
     * 是最早能可信地写 {@code deltaMovement} 的落点，写下的值供下一 tick 使用）。
     */
    public static void onClientTick()
    {
        // 本方法是 Mixin（MinecraftTickMixin）每 tick 直接调进来的入口：
        // 一旦这里抛异常，就会顺着原版 Minecraft.tick() 冒到顶层把游戏打崩。
        // 交给 FeatureGuard 隔离 —— 首次出错打一条带堆栈的 ERROR 并禁用本功能，之后直接跳过。
        FeatureGuard.run(FEATURE_ID, "锁水面 y 速度", FreestyleSwim::tickInternal);
    }

    private static void tickInternal()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            return;
        }

        // 只对本地玩家生效
        if ((player instanceof LocalPlayer) == false)
        {
            return;
        }

        if (isEnabled() == false)
        {
            // 功能被关掉时清掉「已锁定」状态，下次开启会重新打一条状态变化日志
            XtweakLog.forgetState("freestyle.lockedY");
            return;
        }

        if (minecraft.isPaused())
        {
            return;
        }

        // 四个判定，逐个对应到 1.21.11 官方名（javap 已核：
        // Entity.isSwimming()/isUnderWater()/getDeltaMovement()/setDeltaMovement(Vec3) 全是 public 保留名）
        if (player.isSwimming() == false || player.isUnderWater())
        {
            XtweakLog.debugOnStateChange("freestyle.lockedY", FEATURE, "生效状态", false,
                    "已退出「锁定水面 y 速度」状态");
            return;
        }

        Vec3 motion = player.getDeltaMovement();

        // 只在“没有往下掉”的时候锁 y：正在下潜时保持原版，玩家照样能潜下去
        if (motion.y < 0.0D)
        {
            XtweakLog.debugOnStateChange("freestyle.lockedY", FEATURE, "生效状态", false,
                    "已退出「锁定水面 y 速度」状态（正在下潜，保持原版）");
            return;
        }

        player.setDeltaMovement(motion.x, 0.0D, motion.z);

        // 这里原本是每 tick 一条 debug（20 条/秒的刷屏源），现在改成「状态变化时一条」：
        // 连续锁水面 y 只在第一次与中途断开后重新锁定时各留一条日志。
        XtweakLog.debugOnStateChange("freestyle.lockedY", FEATURE, "生效状态", true,
                "已锁定水面 y 速度（浮在水面游泳时不再被水的浮力上下颠）");
    }
}
