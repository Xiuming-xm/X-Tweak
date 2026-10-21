package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 浅水游泳 —— 一格深的水里也能进入游泳姿态。
 *
 * <p><b>做法</b>（本工程目标版本 1.21.11；每 tick 驱动一次）：
 * 满足「想疾跑 + 有前进输入」时客户端 {@code setSprinting(true) + setSwimming(true)}。</p>
 *
 * <p><b>为什么“强制置一次”就能被原版接住</b>（1.21.11 {@code Entity.updateSwimming()V}，
 * intermediary {@code method_5790}，javap 实测）：</p>
 * <pre>
 *  0: isSwimming() 为真 → 维持分支
 *     9-34: setSwimming(isSprinting() &amp;&amp; isInWater() &amp;&amp; !isPassenger())
 * 40: isSwimming() 为假 → 进入分支
 *    42-87: setSwimming(isSprinting() &amp;&amp; isUnderWater() &amp;&amp; !isPassenger()
 *                          &amp;&amp; level().getFluidState(blockPosition()).is(FluidTags.WATER))
 * </pre>
 * <p>一格深的水里 {@code isUnderWater()}（眼睛没入水中）恒为 false，所以原版永远进不去；
 * 但只要被强制置一次，下一 tick 的维持分支就会把它保住。</p>
 *
 * <p><b>为什么必须挂在 {@code Player.updateSwimming()} 的 TAIL，而不能只靠 {@code Minecraft.tick()} 结尾</b>：
 * {@code Entity.updateSwimming()} 是在 {@code Entity.baseTick()}（<b>每 tick 开头</b>）里调的，
 * 而 {@code Minecraft.tick()} 的 TAIL 已经是本 tick 的最末尾 —— 两者之间隔着玩家自己的
 * {@code LocalPlayer} 疾跑逻辑（水里会 {@code setSprinting(false)}）。
 * 于是「结尾置上 → 下一 tick 判断点发现 {@code isSprinting()==false} → 立刻清掉」，
 * 表现为<b>完全没反应</b>（第一版就是这个毛病）。挂在 {@code updateSwimming} 的 TAIL
 * 就是在<b>判断点本身</b>覆盖结果，而且它在 {@code travel()} 之前，
 * 当 tick 的游泳物理立刻生效。</p>
 *
 * <p>本功能写入的是<b>伪游泳状态，需玩家处于真实2格水中才能自动进入真实游泳状态</b>
 * —— 玩家真的进入 2 格水（{@code isUnderWater()} 成立）时，原版会自己进入<b>真实</b>游泳状态，
 * 服务端也会认可，伪状态自然过渡过去。</p>
 *
 * <p><b>按用户明确要求：不做任何服务端同步。</b>MC 没有 C2S 姿态/游泳包，
 * 服务端的 {@code Player.updateSwimming()} 仍按 {@code isUnderWater()} 判定，
 * 所以服务端命中箱 / {@code Pose} 依旧是站立；钻 1 格缝隙时可能被
 * {@code isEntityCollidingWithAnythingNew} → {@code teleport(lastGood…)} 拉回。</p>
 */
public final class ShallowSwimming
{
    /** 日志里的功能名 */
    private static final String FEATURE = "浅水游泳";

    /** 故障隔离用的功能标识（= 配置文件名 {@code shallowSwimming}） */
    private static final String FEATURE_ID = "shallowSwimming";

    /** 是否已经置入过伪游泳（只用来把日志从"每 tick"压成"每次进入一次"） */
    private static boolean engaged = false;

    private ShallowSwimming()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SHALLOW_SWIMMING.getBooleanValue();
    }

    /** 每客户端 tick 调一次（{@code MinecraftTickMixin} 驱动）——“进入”路径。 */
    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.isPaused())
        {
            return;
        }

        if (isEnabled() == false)
        {
            engaged = false;
            return;
        }

        // 只对本地玩家生效（单人档里同一个 JVM 还有服务端实体）
        if ((player instanceof LocalPlayer) == false)
        {
            return;
        }

        if (canForce(player))
        {
            force(player);
        }
    }

    /**
     * {@code Player.updateSwimming()} 的 TAIL 处调用 —— <b>真正起作用的那一次</b>。
     *
     * <p>它覆盖的正是原版刚刚算出来的 {@code swimming}，而且早于本 tick 的 {@code travel()}，
     * 所以不依赖任何跨 tick 的状态残留。</p>
     */
    public static void onUpdateSwimmingTail(LocalPlayer player)
    {
        if (isEnabled() == false)
        {
            engaged = false;
            return;
        }

        if (canForce(player))
        {
            force(player);
        }
    }

    private static boolean canForce(LocalPlayer player)
    {
        // 创造飞行时 Player.updateSwimming() 第一件事就是 setSwimming(false)，别跟它对着干
        if (player.getAbilities().flying)
        {
            return false;
        }

        if (player.isInWater() == false)
        {
            return false;
        }

        // 常见的 wantsSprint：按住疾跑键 或 当前已在疾跑。
        // 子设置「更激进」打开后不再要求疾跑键（仍会强制疾跑，因为原版"维持"分支要求 isSprinting()）。
        boolean aggressive = PersonalConfig.ShallowSwimming.AGGRESSIVE.getBooleanValue();
        boolean wantsSprint = aggressive
                || Minecraft.getInstance().options.keySprint.isDown()
                || player.isSprinting();

        if (wantsSprint == false)
        {
            return false;
        }

        // 常见实现还有 hasEnoughFoodToStartSprinting()：那是"能不能开始疾跑"的前置，
        // 交给原版自己的疾跑逻辑处理即可，这里不再拦（否则饥饿值低时会莫名其妙失效）。

        // 常见实现用 hasForwardImpulse()（只认前进）；这里放宽成"任意方向有输入"，
        // 侧向/斜向在水里也应该能进游泳状态。1.21.11 的 LocalPlayer.input 是 ClientInput，
        // getMoveVector() 返回 Vec2（有 length()）。
        if (player.input == null)
        {
            return false;
        }

        return player.input.getMoveVector().length() > 0.0F;
    }

    /**
     * 真正的状态写入（两个入口 {@link #onClientTick()} 与
     * {@link #onUpdateSwimmingTail(LocalPlayer)} 都汇总到这里）。
     *
     * <p>外面套一层 {@link FeatureGuard}：这个方法每 tick 都会被 Mixin 直接驱动，
     * 一旦抛异常就会顺着原版 {@code Minecraft.tick()} 把游戏打崩。
     * 首次出错 ⇒ 打一条带完整堆栈的 ERROR、禁用本功能，之后直接跳过。</p>
     */
    private static void force(LocalPlayer player)
    {
        FeatureGuard.run(FEATURE_ID, "设置伪游泳状态", () -> forceInternal(player));
    }

    private static void forceInternal(LocalPlayer player)
    {
        player.setSprinting(true);

        if (player.isSwimming())
        {
            return;
        }

        player.setSwimming(true);

        if (engaged == false)
        {
            engaged = true;
            // 只在「从未进入 → 进入」这一刻打一条（原本靠 engaged 标志手工去重，现在统一走日志门面）
            XtweakLog.onStateChange("shallowSwimming.engaged", FEATURE, "进入状态", true,
                    "已进入伪游泳状态（纯客户端，服务端不同步；真实 2 格水中会自动过渡为原版游泳）");
        }
    }
}
