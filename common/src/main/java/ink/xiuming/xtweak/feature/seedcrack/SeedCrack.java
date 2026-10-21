package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.List;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundDebugSubscriptionRequestPacket;
import net.minecraft.util.debug.DebugSubscriptions;

/**
 * <b>种子破解</b> —— 门面：开关、订阅、求解调度、状态与提示。
 *
 * <h2>它能做什么 / 不能做什么</h2>
 *
 * <table border="1">
 *   <caption>能力矩阵（诚实版）</caption>
 *   <tr><th>能力</th><th>状态</th></tr>
 *   <tr><td>采集结构位置（DebugSubscription）</td><td>✅ 已实现</td></tr>
 *   <tr><td>采集服务端下发的种子值</td><td>✅ 已实现</td></tr>
 *   <tr><td>给定种子 → 预测结构位置 → 与观测比对</td><td>✅ 已实现（常数级，立刻出结果）</td></tr>
 *   <tr><td>给定种子 → 反推各结构集的 salt</td><td>✅ 已实现（常数级）</td></tr>
 *   <tr><td>48 位候选 → 64 位（种子值终审）</td><td>✅ 已实现（2^16 枚举）</td></tr>
 *   <tr><td>结构观测 → 48 位候选（从零反推世界种子）</td>
 *       <td>⚠ 已实现为<b>纯暴力</b>，最坏 2^48/offset 量级，需长时后台跑</td></tr>
 * </table>
 *
 * <h2>为什么「从零反推」这么贵</h2>
 *
 * <p>结构通道给出的是 48 位种子上的一组「{@code nextInt} 不等式约束」，
 * 要在可接受时间内解出来需要<b>格攻击</b>（LattiCG 之类）或者<b>逐位提升</b>。
 * 本工程不引入新的第三方依赖，所以这里用的是「枚举低 17 位 × 枚举第一条观测的
 * {@code next(31)} 取值」的暴力：<b>数学上完全正确</b>，但最坏要跑几小时。
 * 详见 {@link SeedCrackSolver} 的类注释。</p>
 *
 * <h2>使用边界</h2>
 *
 * <p>本功能用于<b>自建服或已获授权的服务器</b>；多人服上属于作弊向能力。</p>
 */
public final class SeedCrack
{
    private static final String LOG_TAG = "种子破解";

    /** 当前求解器（null = 没在跑）。 */
    private static volatile SeedCrackSolver solver;

    /** 当前求解用到的线程。 */
    private static volatile Thread worker;

    /** 是否已经向服务端请求过结构调试订阅（每次进服一次）。 */
    private static volatile boolean subscribed;

    /** 上次求解的结果摘要。 */
    private static volatile String lastSummary = "还没跑过";

    private SeedCrack()
    {
    }

    // ------------------------------------------------------------------
    // 开关
    // ------------------------------------------------------------------

    /** 总开关是否打开。 */
    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.SEED_CRACK.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 订阅
    // ------------------------------------------------------------------

    /**
     * 每 tick 调用：进服后自动请求「结构调试数据」订阅。
     *
     * <p>1.21.9+ 的 {@code DebugSubscriptionTypes.STRUCTURES} 是<b>免权限</b>的
     * 结构观测通道（服务端 {@code ServerPlayNetworkHandler} 直接接受、不做权限校验），
     * 订阅后服务端会把每个区块的结构包围盒下发下来。</p>
     */
    public static void onClientTick()
    {
        if (isEnabled() == false || subscribed)
        {
            return;
        }

        if (PersonalConfig.SeedCrack.AUTO_SUBSCRIBE.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null || player.connection == null)
        {
            return;
        }

        try
        {
            player.connection.send(new ServerboundDebugSubscriptionRequestPacket(
                    java.util.Set.of(DebugSubscriptions.STRUCTURES)));
            subscribed = true;
            XtweakLog.info(LOG_TAG, "订阅", "已向服务端请求结构调试数据（免权限通道）");
            tell("已订阅结构调试数据，结构位置会陆续自动记录");
        }
        catch (RuntimeException | LinkageError error)
        {
            XtweakLog.warn(LOG_TAG, "订阅", "请求结构调试数据失败：{}", error.toString());
        }
    }

    /** 离开世界时复位（下次进服要重新订阅）。 */
    public static void onWorldUnavailable()
    {
        subscribed = false;
        SeedCrackObservations.clear();
    }

    // ------------------------------------------------------------------
    // 求解
    // ------------------------------------------------------------------

    /** 是否正在求解。 */
    public static boolean isRunning()
    {
        return solver != null;
    }

    /** 取消当前求解。 */
    public static void cancel()
    {
        SeedCrackSolver current = solver;

        if (current != null)
        {
            current.cancel();
        }
    }

    /**
     * 启动「结构观测 → 48 位候选」的求解。
     *
     * @param type 要用的结构集参数
     */
    public static void startSolve(StructureSets.Type type)
    {
        if (isEnabled() == false)
        {
            tell("「种子破解」开关没开");

            return;
        }

        if (isRunning())
        {
            tell("已经在跑了，先取消再重新开始");

            return;
        }

        List<SeedCrackObservations.StructureObservation> all = SeedCrackObservations.structures();
        List<SeedCrackObservations.StructureObservation> same = new ArrayList<>();

        // 只取「尺寸与该结构集的可能尺寸一致」的观测
        for (SeedCrackObservations.StructureObservation observation : all)
        {
            if (observation.sizeX <= type.spacing && observation.sizeZ <= type.spacing)
            {
                same.add(observation);
            }
        }

        if (same.size() < 2)
        {
            tell("「" + type.id + "」的可用观测只有 " + same.size()
                    + " 条（至少要 2 条）。先多走走吧，结构位置是自动记录的。");

            return;
        }

        SeedCrackSolver newSolver = new SeedCrackSolver();
        solver = newSolver;

        long budget = PersonalConfig.SeedCrack.BUDGET_MS.getIntegerValue();
        Thread thread = new Thread(() ->
        {
            try
            {
                SeedCrackSolver.Result result = newSolver.solveStructureSeed(same, type, budget,
                        (done, total, message) -> XtweakLog.debug(LOG_TAG, "进度",
                                "{} {}/{}（{}%）", message, done, total,
                                total == 0 ? 0 : done * 100 / total));

                StringBuilder summary = new StringBuilder();

                for (String note : result.notes)
                {
                    summary.append(note).append("；");
                }

                if (result.candidates48.isEmpty() == false)
                {
                    SeedCrackSolver.Result finished = newSolver.completeHighBits(
                            result.candidates48, SeedCrackObservations.serverSeed());

                    for (String note : finished.notes)
                    {
                        summary.append(note).append("；");
                    }

                    if (finished.candidates64.isEmpty() == false)
                    {
                        for (long candidate : finished.candidates64)
                        {
                            tell("★ 找到世界种子：" + candidate);
                        }
                    }
                }

                lastSummary = summary.toString();
                tell(summary.toString());
            }
            catch (RuntimeException | LinkageError error)
            {
                lastSummary = "求解出错：" + error;
                XtweakLog.warn(LOG_TAG, "求解", "出错：{}", error.toString());
            }
            finally
            {
                solver = null;
                worker = null;
            }
        }, "X-Tweak-SeedCrack");

        thread.setDaemon(true);
        worker = thread;
        thread.start();

        tell("开始求解「" + type.id + "」，用 " + same.size() + " 条观测，预算 "
                + (budget / 1000) + " 秒。这是个暴力任务，可能跑不满——跑不满会告诉你。");
    }

    /**
     * 验证玩家手填的种子：正向比对结构位置 + 反推各结构集的 salt。
     */
    public static void verifyManualSeed()
    {
        if (isEnabled() == false)
        {
            tell("「种子破解」开关没开");

            return;
        }

        String raw = PersonalConfig.SeedCrack.SEED.getStringValue();

        if (raw == null || raw.isBlank())
        {
            tell("先在配置里填一个要验证的种子");

            return;
        }

        long seed;

        try
        {
            seed = Long.parseLong(raw.trim());
        }
        catch (NumberFormatException error)
        {
            tell("种子填的是数字吗？「" + raw + "」解析不了");

            return;
        }

        SeedCrackSolver local = new SeedCrackSolver();
        SeedCrackSolver.Result verify = local.verifySeed(seed);
        SeedCrackSolver.Result salt = local.deriveSalt(seed);

        for (String note : verify.notes)
        {
            tell(note);
        }

        for (String note : salt.notes)
        {
            tell(note);
        }
    }

    /** 当前状态摘要。 */
    public static String status()
    {
        StringBuilder out = new StringBuilder();

        out.append("结构观测 ").append(SeedCrackObservations.structureCount()).append(" 条；");
        out.append("服务端种子值：")
                .append(SeedCrackObservations.serverSeed() == null
                        ? "未采集" : String.valueOf(SeedCrackObservations.serverSeed()))
                .append("（来源：").append(SeedCrackObservations.serverSeedSource()).append("）；");
        out.append("正在求解：").append(isRunning() ? "是" : "否").append("；");
        out.append("上次结果：").append(lastSummary);

        return out.toString();
    }

    // ------------------------------------------------------------------
    // 热键回调
    // ------------------------------------------------------------------

    /**
     * 挂上热键回调（由 {@code XTweakConfigs} 的静态块调用）。
     *
     * <p>「启动求解」这一项需要选结构集：没指定时用<b>观测最多</b>的那个
     * （观测多 ⇒ 约束多 ⇒ 求解快），并在提示里说清用的是哪个。</p>
     */
    public static void installHotkeyCallbacks()
    {
        PersonalConfig.SeedCrack.SOLVE.getKeybind().setCallback((action, key) ->
        {
            StructureSets.Type type = guessBestType();

            if (type == null)
            {
                tell("没有可用观测。先在世界里多走走，结构位置会自动记录（"
                        + "当前 " + SeedCrackObservations.structureCount() + " 条）");

                return true;
            }

            startSolve(type);

            return true;
        });

        PersonalConfig.SeedCrack.CANCEL.getKeybind().setCallback((action, key) ->
        {
            cancel();
            tell("已请求取消");

            return true;
        });

        PersonalConfig.SeedCrack.VERIFY.getKeybind().setCallback((action, key) ->
        {
            verifyManualSeed();

            return true;
        });

        PersonalConfig.SeedCrack.STATUS.getKeybind().setCallback((action, key) ->
        {
            tell(status());

            return true;
        });
    }

    /**
     * 猜一个最值得用的结构集：优先「可用观测最多」且「可做约束求解」的类型。
     */
    private static StructureSets.Type guessBestType()
    {
        StructureSets.Type best = null;
        int bestCount = 0;

        for (StructureSets.Type type : StructureSets.solvable())
        {
            int count = 0;

            for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
            {
                if (observation.sizeX <= type.spacing && observation.sizeZ <= type.spacing)
                {
                    ++count;
                }
            }

            if (count > bestCount)
            {
                bestCount = count;
                best = type;
            }
        }

        if (best != null)
        {
            tell("选用结构集「" + best.id + "」，可用观测 " + bestCount + " 条");
        }

        return best;
    }

    // ------------------------------------------------------------------
    // 提示
    // ------------------------------------------------------------------

    /** 在聊天栏提示一行。 */
    private static void tell(String message)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            XtweakLog.info(LOG_TAG, "提示", message);
            return;
        }

        try
        {
            player.displayClientMessage(
                    Component.literal("【种子破解】" + message).withStyle(ChatFormatting.AQUA), false);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 提示失败不影响功能
        }
    }
}
