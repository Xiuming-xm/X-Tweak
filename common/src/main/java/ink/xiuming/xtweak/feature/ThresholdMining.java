package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.options.ConfigInteger;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.PbGameModeAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

/**
 * <b>阈值挖掘</b>（特殊）—— 全局限用：客户端进度到阈值就提前收尾，不等挖满 100%。
 *
 * <h2>它解决什么</h2>
 *
 * <p>原版客户端要等 {@code destroyProgress >= 1.0} 才在 {@code continueDestroyBlock}
 * 里判定完成并发 STOP，所以进度条必须挖满。但服务端接受 STOP 的门槛<b>是 0.7</b>
 * （{@code ServerPlayerGameMode} 字节码里硬编码的 {@code ldc_w 0.7f → fcmpl → iflt}），
 * 也就是说 <b>70% 就够了</b>。活塞强制破坏里早已用了这个技巧，本功能把它推广到<b>所有挖掘</b>。</p>
 *
 * <h2>做法：只在「即将完成」那一刻把进度推到 1.0</h2>
 *
 * <p>逐 tick 观察 {@code MultiPlayerGameMode.destroyProgress}：</p>
 * <ul>
 *   <li>没在挖 / 换目标 / 玩家松手 ⇒ 什么都不做；</li>
 *   <li>进度已达阈值 ⇒ 把进度写成 <b>1.0</b>（不是写阈值）——
 *       原版完成判定是 {@code >= 1.0}，只写 0.7 会让进度条停在 70% 继续挖；
 *       写满后下一次 {@code continueDestroyBlock} 立刻走原版「完成」分支。</li>
 * </ul>
 *
 * <h2>兼容性（这是本功能最需要小心的部分）</h2>
 *
 * <ol>
 *   <li><b>让开本模组自己发起的挖掘</b>（活塞强制破坏、精确台阶破坏、客户端收割、清理等）：
 *       它们各有自己的进度/时序安排，被我们抢先写成 1.0 会打乱包序。
 *       判据用 {@link SelfActionGuard#isOwned()} —— 有自主动作凭证就让开。</li>
 *   <li><b>让开「服务端还没算够」的时刻</b>：写 1.0 只是本地预测；服务端按
 *       {@code getDestroyProgress × (经过 tick 数 + 1)} 自己估算（javap 实测
 *       {@code ServerPlayerGameMode.method_21716}），若它算出来还不到 0.7，
 *       STOP 会被拒 ⇒ 方块还在、进度却清零（<b>假成功</b>，比慢更糟）。
 *       所以必须等服务端估算也过 0.7 —— 用 {@link #serverReady} 复刻那条公式。</li>
 *   <li><b>创造模式 / 瞬间破坏方块</b>：进度本来就一步到位，不需要干预。</li>
 *   <li><b>不碰破坏延迟</b>（{@code destroyDelay}）：那是原版的防连点节流，
 *       改它会影响节奏观感。本功能只写进度值。</li>
 * </ol>
 *
 * <h2>为什么放在「特殊」分类</h2>
 *
 * <p>它不属于自动化（不替玩家做任何决策），也不算显示/性能 —— 它是一个
 * 「改写原版挖掘完成判定」的独立能力，与「禁用空中破坏降速」同类，所以归 {@code Category.SPECIAL}。</p>
 */
public final class ThresholdMining
{
    private static final String LOG_TAG = "阈值挖掘";

    /** 服务端接受 STOP 的硬门槛（{@code ServerPlayerGameMode} 字节码里的 {@code 0.7f}）。 */
    public static final float SERVER_STOP_THRESHOLD = 0.7F;


    /** 阈值配置（百分比，范围 70~100；默认 70 = 服务端下限）。 */
    public static final ConfigInteger THRESHOLD_PERCENT = new ConfigInteger(
            "thresholdMiningPercent", 70, 70, 100,
            "阈值挖掘阈值[%%] —— 客户端进度到这个百分比就提前发 STOP，不等挖满"
                    + "[默认 70，范围 70~100；不能低于 70，因为服务端 STOP 门槛硬编码就是 70%]")
            .apply("xtweak.config");

    /** 当前是否启用（读配置带兜底）。 */
    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.THRESHOLD_MINING.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    /** 当前阈值（0~1），钳到 0.70~1.00。 */
    public static float threshold()
    {
        try
        {
            int percent = Math.max(70, Math.min(100, THRESHOLD_PERCENT.getIntegerValue()));

            return percent / 100.0F;
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return SERVER_STOP_THRESHOLD;
        }
    }

    // ------------------------------------------------------------------
    // 服务端估算（复刻 ServerPlayerGameMode.method_21716）
    // ------------------------------------------------------------------

    /** 当前正在观察的目标 / 开始刻度 / 每 tick 进度，用来估算服务端那边的值。 */
    private static BlockPos trackedPos;
    private static long startTicks;
    private static float progressPerTick;
    private static long ticks;

    /**
     * 每 tick 调用。
     *
     * <p>本方法必须<b>不做任何事</b>当：功能关 / 不在挖 / 是本模组自己的动作 /
     * 服务端估算还没到门槛。任何一条不满足就直接返回，绝不"顺手"改别人的状态。</p>
     */
    public static void onClientTick()
    {
        ++ticks;

        if (isEnabled() == false)
        {
            reset();

            return;
        }

        // 本模组自己发起的挖掘（PB / 精确台阶 / 收割 / 清理……）：完全让开。
        // 它们各自管进度与时序，我们插手会打乱包序。
        if (SelfActionGuard.isOwned())
        {
            reset();

            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        if (player == null || gameMode == null || level == null)
        {
            reset();

            return;
        }

        // 创造模式不干预（进度一步到位，改写没有意义）。
        if (player.isCreative())
        {
            reset();

            return;
        }

        PbGameModeAccessor access = accessOf(gameMode);

        if (access == null)
        {
            reset();

            return;
        }

        float progress;
        BlockPos destroyingPos;
        boolean destroying;

        try
        {
            progress = access.getDestroyProgress();
            destroyingPos = access.getDestroyBlockPos();
            destroying = access.isDestroyingBlock();
        }
        catch (RuntimeException | LinkageError e)
        {
            reset();

            return;
        }

        // 没在挖 ⇒ 清状态。
        if (destroying == false || destroyingPos == null)
        {
            reset();

            return;
        }

        BlockPos pos = destroyingPos.immutable();

        // 换目标 ⇒ 重新开始跟踪（进度归零，服务端也从这一刻重新计时）。
        if (trackedPos == null || trackedPos.equals(pos) == false)
        {
            trackedPos = pos;
            startTicks = ticks;

            // 用「当前进度」估每 tick 增量：此刻进度可能是 0，就先留 0 等下一 tick 修正。
            progressPerTick = progress > 0.0F ? progress : 0.0F;

            return;
        }

        // 每 tick 更新「每 tick 进度」的估计：取「已积累进度 / 已经过 tick 数」。
        long elapsed = ticks - startTicks;

        if (elapsed > 0 && progress > 0.0F)
        {
            progressPerTick = progress / (float) elapsed;
        }

        float threshold = threshold();

        // 客户端还没到阈值 ⇒ 什么都不做（让原版自己推进）。
        if (progress < threshold)
        {
            return;
        }

        // 服务端估算必须也过 0.7，否则写满会造成假成功。
        if (serverProgressReady(elapsed) == false)
        {
            return;
        }

        // 已经 >= 1.0：原版下一次 continue 就会完成，不需要我们写。
        if (progress >= 1.0F)
        {
            return;
        }

        try
        {
            // 写 1.0：原版完成判定是 >= 1.0，下一次 continueDestroyBlock 立刻完成并发 STOP。
            access.setDestroyProgress(1.0F);

            XtweakLog.debug(LOG_TAG, "提前收尾",
                    "方块={} 客户端进度={} 阈值={} 服务端估算已就绪 ⇒ 写满收尾",
                    pos.toShortString(),
                    String.format(java.util.Locale.ROOT, "%.2f", progress),
                    String.format(java.util.Locale.ROOT, "%.2f", threshold));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 写不了就退回原版行为（挖满为止），不影响正确性。
        }
    }

    /**
     * 服务端那边的估算是否已经过门槛。
     *
     * <p>复刻 {@code ServerPlayerGameMode.method_21716}（javap 实测）：
     * <pre>
     * getDestroyProgress(player, level, pos) × (经过的 tick 数 + 1)
     * </pre>
     * 只要 ≥ {@link #SERVER_STOP_THRESHOLD} 就会被接受。</p>
     */
    private static boolean serverProgressReady(long elapsedTicks)
    {
        if (progressPerTick <= 0.0F)
        {
            return false;
        }

        float theoretical = progressPerTick * (elapsedTicks + 1.0F);

        // 留一点余量：服务端的 tick 计数与本地的 elapsed 不一定严格对齐。
        return theoretical >= SERVER_STOP_THRESHOLD + 0.05F;
    }

    private static PbGameModeAccessor accessOf(MultiPlayerGameMode gameMode)
    {
        try
        {
            return (PbGameModeAccessor) (Object) gameMode;
        }
        catch (ClassCastException e)
        {
            return null;
        }
    }

    private static void reset()
    {
        trackedPos = null;
        startTicks = 0L;
        progressPerTick = 0.0F;
    }

    private ThresholdMining()
    {
    }

}
