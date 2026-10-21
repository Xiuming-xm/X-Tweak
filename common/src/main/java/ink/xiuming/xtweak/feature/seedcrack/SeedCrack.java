package ink.xiuming.xtweak.feature.seedcrack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
 * <b>种子破解</b> —— 门面：开关、订阅、采集、求解调度、结果与持久化。
 *
 * <h2>它现在的工作方式（打开开关之后全自动）</h2>
 *
 * <pre>
 * 进服
 *  └─ 自动订阅「结构调试数据」          → 结构位置自动记录
 *  └─ 自动采集基岩 / 群系 / 地表 / 末地柱
 *  └─ 自动求解（后台线程）
 *       ├─ 快路径：把服务端在登录包里下发的「种子值」直接当候选做正向验证
 *       │   （若服务端没混淆，这就是原种子 ⇒ 立刻出答案）
 *       └─ 慢路径：结构通道（低 48 位）—— 纯暴力，需要长时后台跑
 *  └─ 有结果 → 写进「当前服务器种子」+ 落盘到
 *              &lt;版本根&gt;/xtweak/seedcrack/&lt;服务器地址&gt;.txt
 * </pre>
 *
 * <h2>多服务器</h2>
 *
 * <p>用服务器地址（{@code ServerData.ip}）当主键，单机存档记成 {@code singleplayer}。
 * 每个服务器的观测与种子记录都存在自己的文件里，互不干扰。</p>
 *
 * <h2>「当前服务器种子」这一栏</h2>
 *
 * <p>是一个<b>只读</b>的显示项（{@code ConfigAvailability} 置灰），由本模组写入。
 * 它显示的是当前/最后连接的服务器的种子。</p>
 */
public final class SeedCrack
{
    private static final String LOG_TAG = "种子破解";

    /** 当前求解器（null = 没在跑）。 */
    private static volatile SeedCrackSolver solver;

    /** 是否已经向服务端请求过结构调试订阅（每次进服一次）。 */
    private static volatile boolean subscribed;

    /** 上次求解时的观测条数（用来判断「有没有新观测」）。 */
    private static volatile int lastSolvedObservationCount = -1;

    /** 上次求解完成的时间（冷却用）。 */
    private static volatile long lastSolveTime;

    /** 当前服务器标识。 */
    private static volatile String serverKey = "unknown";

    /** 上次求解的结果摘要。 */
    private static volatile String lastSummary = "还没跑过";

    /** 已经报过的答案（避免重复刷屏）。 */
    private static volatile String reportedSeed;

    /** 已经报过「认结构」的观测（避免刷屏）。 */
    private static final java.util.Set<SeedCrackObservations.StructureObservation> reportedIdentifications =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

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
    // 每 tick
    // ------------------------------------------------------------------

    /**
     * 每 tick 调用：订阅 + 采集 + 自动求解调度。
     */
    public static void onClientTick()
    {
        if (isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null || minecraft.level == null)
        {
            return;
        }

        // 服务器标识变了 ⇒ 换了一份观测
        String current = SeedCrackServer.currentKey();

        if (current.equals(serverKey) == false)
        {
            serverKey = current;
            subscribed = false;
            lastSolvedObservationCount = -1;
            SeedCrackObservations.clear();
            SeedCrackCollector.clear();

            // 服务端下发的种子指纹只在「它本来就属于别的服务器」时作废。
            //
            // 2026-10-22 修：登录包到达时连接可能还没建好，currentKey() 可能是
            // "unknown" ⇒ 采集到的指纹带着 "unknown" ⇒ 后来 currentKey() 变成真实地址
            // ⇒ 被当成「别的服务器的指纹」清掉了（连丢三次就是这个原因）。
            // 现在：指纹还没绑定到具体服务器时**不清**，只把绑定补上。
            String seedKey = SeedCrackObservations.serverSeedKey();

            if (seedKey == null || "unknown".equals(seedKey))
            {
                SeedCrackObservations.bindServerKey(current);
            }
            else if (seedKey.equals(current) == false)
            {
                SeedCrackObservations.clearAll();
            }

            refreshCurrentSeedDisplay();
        }

        subscribeIfNeeded(player);
        SeedCrackCollector.onClientTick();

        // 补填结构观测的群系：调试包到达时区块往往还没加载，那会儿取不到群系
        // ⇒ 只能靠尺寸猜类型（用户实测：6 个沉船被判成村庄）。走近了再补一次就准了。
        int filled = SeedCrackCollector.resolveObservationBiomes(minecraft.level);

        if (filled > 0)
        {
            // 群系补到了 ⇒ 类型判定变了 ⇒ 必须重算一次（否则一直用猜错的结果）
            lastSolvedObservationCount = -1;
            XtweakLog.info(LOG_TAG, "群系", "补到了 {} 条结构观测的群系 ⇒ 重新判定类型并重算", filled);
        }

        // 扫方块认结构（本地读，不发包）。认出新的就报一次（不刷屏）。
        int scanned = SeedCrackCollector.scanStructures(minecraft.level);

        if (scanned > 0)
        {
            lastSolvedObservationCount = -1;
            reportIdentifications();
        }

        autoSolve();
    }

    private static void subscribeIfNeeded(LocalPlayer player)
    {
        if (subscribed || PersonalConfig.SeedCrack.AUTO_SUBSCRIBE.getBooleanValue() == false)
        {
            return;
        }

        if (player.connection == null)
        {
            return;
        }

        try
        {
            player.connection.send(new ServerboundDebugSubscriptionRequestPacket(
                    java.util.Set.of(DebugSubscriptions.STRUCTURES)));
            subscribed = true;
            XtweakLog.info(LOG_TAG, "订阅", "已向服务端请求结构调试数据（免权限通道）");
        }
        catch (RuntimeException | LinkageError error)
        {
            XtweakLog.warn(LOG_TAG, "订阅", "请求结构调试数据失败：{}", error.toString());
        }
    }

    /**
     * 自动求解调度：观测变多且冷却过了就跑一次。
     */
    private static void autoSolve()
    {
        if (PersonalConfig.SeedCrack.AUTO_SOLVE.getBooleanValue() == false || isRunning())
        {
            return;
        }

        int count = SeedCrackObservations.structureCount();

        if (count == lastSolvedObservationCount)
        {
            return;
        }

        if (System.currentTimeMillis() - lastSolveTime < 30_000L)
        {
            return;
        }

        if (count < 2)
        {
            return;
        }

        lastSolvedObservationCount = count;
        lastSolveTime = System.currentTimeMillis();
        startSolve();
    }

    /** 离开世界时复位（下次进服要重新订阅、重新采集）。 */
    public static void onWorldUnavailable()
    {
        subscribed = false;
        lastSolvedObservationCount = -1;
        SeedCrackObservations.clear();
        SeedCrackCollector.clear();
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
     * 启动求解（自动挑观测最多的结构集）。
     */
    public static void startSolve()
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

        StructureSets.Type type = guessBestType();

        if (type == null)
        {
            tell("没有可用观测。先在世界里多走走，结构位置会自动记录"
                    + "（当前 " + SeedCrackObservations.structureCount() + " 条）");

            return;
        }

        List<SeedCrackObservations.StructureObservation> same = new ArrayList<>();

        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
        {
            if (observation.sizeX <= type.spacing && observation.sizeZ <= type.spacing)
            {
                same.add(observation);
            }
        }

        SeedCrackSolver newSolver = new SeedCrackSolver();
        solver = newSolver;

        long budget = PersonalConfig.SeedCrack.BUDGET_MS.getIntegerValue();
        Thread thread = new Thread(() ->
        {
            try
            {
                StringBuilder summary = new StringBuilder();

                // ---- 第一步：先看看有没有服务端的种子指纹 ----
                // 服务端下发的是 SHA-256(种子) 的前 8 字节；它不可逆，但可以当校验器用。
                Long serverSeed = SeedCrackObservations.serverSeed();

                if (serverSeed != null)
                {
                    summary.append("已记录服务端的种子指纹。");
                }
                else
                {
                    summary.append("没拿到服务端的种子指纹（先进一次服务器就会有）。");
                }

                // ---- 第二步：结构通道 ----
                long[] lastReport = { 0L };
                SeedCrackSolver.Result result = newSolver.solveAllTypes(budget,
                        (done, total, message) ->
                        {
                            XtweakLog.debug(LOG_TAG, "进度", "{} {}/{}（{}%）", message, done, total,
                                    total == 0 ? 0 : done * 100 / total);

                            // 聊天栏最多报 3 次，免得刷屏
                            long now = System.currentTimeMillis();

                            if (now - lastReport[0] > 20_000L && lastReport[0] > 0L)
                            {
                                lastReport[0] = now;
                                tell("还在找…（已经找到 " + newSolver.candidateCount() + " 个可能答案）");
                            }
                        });

                for (String note : result.notes)
                {
                    XtweakLog.info(LOG_TAG, "分类型结果", "{}", note);
                }

                summary.append("用结构位置反推，")
                        .append(result.candidates48.isEmpty() ? "暂时没找到可能的种子。" : "找到 "
                                + result.candidates48.size() + " 个可能的种子。");

                if (result.candidates48.isEmpty() == false)
                {
                    List<Long> low = new ArrayList<>(result.candidates48);
                    StringBuilder preview = new StringBuilder();

                    for (int i = 0; i < Math.min(5, low.size()); i++)
                    {
                        preview.append(i == 0 ? "" : "、").append(low.get(i));
                    }

                    summary.append("低 48 位候选：").append(preview).append(low.size() > 5 ? " …" : "");

                    SeedCrackSolver.Result finished = newSolver.completeHighBits(
                            result.candidates48, serverSeed);

                    for (String note : finished.notes)
                    {
                        XtweakLog.info(LOG_TAG, "种子值终审", "{}", note);
                    }

                    for (long candidate : finished.candidates64)
                    {
                        reportSeed(candidate, "结构位置 + 服务端种子指纹");
                    }

                    // 低 48 位候选里出现 0 时，高 16 位多半也是 0
                    if (low.contains(0L))
                    {
                        reportSeed(0L, "结构位置（低 48 位 = 0）");
                    }
                }
                else
                {
                    // 人话：告诉他「不是算错了，是同一种结构的观测还不够」
                    Map<String, Integer> counts = SeedCrackSolver.observationCounts();
                    StringBuilder advice = new StringBuilder();

                    for (Map.Entry<String, Integer> entry : counts.entrySet())
                    {
                        if (advice.length() > 0)
                        {
                            advice.append("、");
                        }

                        int need = SeedCrackSolver.MIN_OBSERVATIONS - entry.getValue();

                        advice.append(entry.getKey()).append(' ').append(entry.getValue()).append(" 条")
                                .append(need > 0 ? "（还差 " + need + " 条）" : "（够了）");
                    }

                    summary.append("没找到。");

                    if (advice.length() > 0)
                    {
                        summary.append("同一种结构的观测还不够：").append(advice).append("。");
                        summary.append("每条观测只给约 9 位信息，48 位要 6 条以上。");
                    }
                    else
                    {
                        summary.append("还没有能用的结构观测（观测要按结构类型归类，"
                                + "目前一条也没匹配上）。");
                    }
                }

                lastSummary = summary.toString();
                tell(lastSummary);
            }
            catch (RuntimeException | LinkageError error)
            {
                lastSummary = "出错了：" + error;
                XtweakLog.warn(LOG_TAG, "求解", "出错：{}", error.toString());
                tell("出错了，详情看日志。");
            }
            finally
            {
                solver = null;
            }
        }, "X-Tweak-SeedCrack");

        thread.setDaemon(true);
        thread.start();
    }

    /**
     * 报告刚认出来的结构（<b>每个结构只报一次</b>，不刷屏）。
     */
    private static void reportIdentifications()
    {
        for (SeedCrackObservations.StructureObservation observation : SeedCrackObservations.structures())
        {
            if (observation.identified() == false || reportedIdentifications.contains(observation))
            {
                continue;
            }

            reportedIdentifications.add(observation);

            String biome = observation.biome == null || observation.biome.isEmpty()
                    ? "未知（走到附近会自动补）" : observation.biome;
            StructureSets.Type type = StructureSets.byId(observation.identifiedType);

            StringBuilder line = new StringBuilder();
            line.append("🔎 扫方块：最像 ")
                    .append(type == null ? observation.identifiedType : type.structure)
                    .append("（置信度 ").append(Math.round(observation.confidence * 100)).append("%）")
                    .append("｜群系 ").append(biome)
                    .append("｜区块 ").append(observation.chunkX).append(',').append(observation.chunkZ)
                    .append("｜仅供参考，类型以配置里选的为准");

            tell(line.toString());
            XtweakLog.info(LOG_TAG, "认结构", "{}", line);
        }
    }

    /**
     * 报告一个找到的种子：写配置显示、落盘、聊天栏输出（同一个种子只报一次）。
     */
    private static void reportSeed(long seed, String source)
    {
        String text = String.valueOf(seed);

        if (text.equals(reportedSeed))
        {
            return;
        }

        reportedSeed = text;

        try
        {
            PersonalConfig.SeedCrack.CURRENT_SEED.setStringValue(text);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 写不进去不影响记录
        }

        SeedCrackServer.append(SeedCrackServer.currentKey(), "seed", seed, source);
        tell("★ 找到世界种子：" + seed + "（来源：" + source + "）；已记入 "
                + SeedCrackServer.fileFor(SeedCrackServer.currentKey()).getName());
    }

    /**
     * 清空当前服务器的记录（观测 + 文件 + 显示）。
     */
    public static void clearCurrentServer()
    {
        String key = SeedCrackServer.currentKey();

        SeedCrackObservations.clear();
        SeedCrackCollector.clear();
        SeedCrackServer.clear(key);
        reportedSeed = null;
        lastSolvedObservationCount = -1;
        refreshCurrentSeedDisplay();

        tell("已清空「" + key + "」的记录，可以重新采集、重新计算");
    }

    /** 刷新「当前服务器种子」这一栏（读已落盘的记录）。 */
    public static void refreshCurrentSeedDisplay()
    {
        String key = SeedCrackServer.currentKey();
        Long seed = SeedCrackServer.lastSeed(key);

        try
        {
            PersonalConfig.SeedCrack.CURRENT_SEED.setStringValue(seed == null ? "" : String.valueOf(seed));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 写不进去不影响功能
        }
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

        // 最快的确认：服务端下发的是 SHA-256(种子)，比对一下就知道这个种子对不对
        for (String note : local.checkAgainstServerSeed(seed,
                SeedCrackObservations.serverSeed()).notes)
        {
            tell(note);
        }

        for (String note : local.verifySeed(seed).notes)
        {
            tell(note);
        }

        for (String note : local.deriveSalt(seed).notes)
        {
            tell(note);
        }
    }

    /** 当前状态摘要。 */
    public static String status()
    {
        StringBuilder out = new StringBuilder();

        out.append("服务器：").append(SeedCrackServer.currentKey()).append('\n');
        out.append("目标结构：").append(StructureSets.forcedType() == null
                        ? "自动判断（按群系+尺寸猜）" : StructureSets.forcedType().id)
                .append("　—— 在配置里选定了类型就没有歧义").append('\n');
        out.append("结构观测：").append(SeedCrackObservations.structureCount()).append(" 条")
                .append("（可用的 ").append(SeedCrackObservations.preciseStructures().size())
                .append(" 条，定位不准 ").append(SeedCrackObservations.impreciseCount()).append(" 条）").append('\n');
        out.append("群系已知：").append(SeedCrackObservations.biomeKnownCount()).append(" 条")
                .append("（未知 ").append(SeedCrackObservations.biomeUnknownCount())
                .append(" 条 —— 走到那些结构附近、区块加载后会自动补上）").append('\n');
        out.append("观测尺寸：").append(SeedCrackObservations.byBlockSize()).append('\n');
        out.append("按结构类型：").append(SeedCrackSolver.observationCounts())
                .append("（每种要 " + SeedCrackSolver.MIN_OBSERVATIONS + " 条以上才够）").append('\n');
        out.append("其它采集：").append(SeedCrackCollector.summary()).append('\n');
        out.append("服务端种子指纹：")
                .append(SeedCrackObservations.serverSeed() == null
                        ? "未拿到" : String.valueOf(SeedCrackObservations.serverSeed()))
                .append('\n');
        out.append("正在查找：").append(isRunning() ? "是" : "否").append('\n');
        out.append("上次结果：").append(lastSummary);

        return out.toString();
    }

    // ------------------------------------------------------------------
    // 热键回调
    // ------------------------------------------------------------------

    /**
     * 挂上热键回调（由 {@code XTweakConfigs} 的静态块调用）。
     */
    public static void installHotkeyCallbacks()
    {
        PersonalConfig.SeedCrack.SOLVE.getKeybind().setCallback((action, key) ->
        {
            StructureSets.Type type = guessBestType();

            if (type == null)
            {
                tell("没有可用观测。先在世界里多走走，结构位置会自动记录"
                        + "（当前 " + SeedCrackObservations.structureCount() + " 条）");

                return true;
            }

            tell("选用结构集「" + type.id + "」，可用观测 "
                    + SeedCrackObservations.structureCount() + " 条");

            startSolve();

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

        PersonalConfig.SeedCrack.CLEAR.getKeybind().setCallback((action, key) ->
        {
            clearCurrentServer();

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

        return best;
    }

    // ------------------------------------------------------------------
    // 提示
    // ------------------------------------------------------------------

    /**
     * 在聊天栏提示一行。
     *
     * <p><b>面向普通玩家</b>：一次只说一件事，不堆术语、不把内部过程倒给用户。
     * 需要技术细节的（每个结构集类型各跑了多少）全部写进日志，不占聊天栏。</p>
     */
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
            // 多行就分多条发，聊天栏里一行一件事
            for (String line : message.split("\n"))
            {
                if (line.isBlank())
                {
                    continue;
                }

                player.displayClientMessage(
                        Component.literal("【种子破解】" + line).withStyle(ChatFormatting.AQUA), false);
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 提示失败不影响功能
        }
    }
}
