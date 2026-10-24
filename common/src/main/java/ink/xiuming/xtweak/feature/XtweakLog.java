package ink.xiuming.xtweak.feature;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import fi.dy.masa.malilib.MaLiLib;
import ink.xiuming.xtweak.Reference;
import net.fabricmc.loader.api.FabricLoader;

/**
 * X-Tweak 的<b>统一日志出口</b>（需求 #23）。
 *
 * <h2>为什么需要它</h2>
 * <p>改造前全模组的日志散落在三种写法上，读一条日志很难拼出「谁、哪个功能、哪一步」：</p>
 * <pre>
 * MaLiLib.LOGGER.debug("X-Tweak: 自由泳 —— 已锁定水面 y 速度");   // 手写前缀、无级别、无步骤
 * MaLiLib.LOGGER.warn("强制关闭加载屏幕：抓取上一帧画面失败", e);   // 连模组名都没有
 * MaLiLib.LOGGER.error("Failed to copy screenshot to clipboard", e); // 英文、无功能名
 * </pre>
 *
 * <p>统一之后每一条都是同一个形状（见 {@link #line}），<b>一条日志自带四段信息</b>：</p>
 * <pre>
 * [X-Tweak][DEBUG][自由泳] 生效状态 | 已锁定水面 y 速度
 *  ^^^^^^^^  ^^^^^  ^^^^^^^^  ^^^^^^^^  ^^^^^^^^^^
 *  模组     级别   功能       步骤      正文
 * </pre>
 *
 * <h2>四个 API 族</h2>
 * <ul>
 *   <li>{@link #info}/{@link #warn}/{@link #error}/{@link #debug} —— 普通分级日志；
 *       {@code error} 会额外打印<b>完整堆栈</b>并标注责任方（见 {@link #blameOf}）。</li>
 *   <li>{@link #once} —— <b>整个会话只打一次</b>。用于「首次真正生效」这类
 *       原本写在每帧/每 tick 路径上的自证日志（需求 #23.2：禁止刷屏）。</li>
 *   <li>{@link #onStateChange}/{@link #debugOnStateChange} —— <b>状态变化时打一次</b>。
 *       连续 tick 里反复进入同一状态只留一条，切换时再补一条。</li>
 *   <li>{@link #startupBanner} —— 启动横幅（版本 / 启用了哪些功能 / 哪些被禁用 / 哪些故障）。</li>
 * </ul>
 *
 * <h2>2026-10-24：两级去向 —— 控制台只留 WARN/ERROR，其余进「游戏目录\xtweak\logs\xtweak.log」</h2>
 *
 * <p>用户反馈 latest.log 里 X-Tweak 的 INFO 太多（含已删除的临时鞘翅诊断层），
 * 于是把出口拆成两条：</p>
 *
 * <ul>
 *   <li><b>控制台</b>（仍走 {@link MaLiLib#LOGGER}，即 log4j / latest.log）：
 *       只输出 {@code WARN} / {@code ERROR}。这样「默认配置仅显示错误」，latest.log 保持干净；</li>
 *   <li><b>文件</b>（{@code <游戏目录>/xtweak/logs/xtweak.log}）：
 *       {@code WARN} / {@code ERROR} / {@code INFO} / {@code DEBUG} / {@code TRACE}
 *       全部写入，仍按下面的「日志等级」配置过滤；每行写完立刻 flush，
 *       崩溃时也能留下现场。文件在<b>每次启动的首次写入时以截断方式打开</b>
 *       （{@code new FileWriter(file, false)}），并先写一段版本 / 启动时间头信息。</li>
 * </ul>
 *
 * <p><b>日志本身绝不能让游戏崩</b>：文件目录建不出来 / 打开失败时静默退化为「不写文件」，
 * 控制台那条 WARN/ERROR 仍照常输出；所有出口方法都用 try/catch 兜住。</p>
 *
 * <h2>为什么用 MaLiLib.LOGGER 而不是自己拿 LoggerFactory</h2>
 * <p>malilib 的 {@code LOGGER} 是平台保证存在的 log4j 出口（Fabric/NeoForge 都提供），
 * 自己 {@code LoggerFactory.getLogger} 需要额外依赖；而「一眼看出是谁」这件事
 * 已经由每条日志文本里的 {@code [X-Tweak]} 标签解决 —— 我们不去改别人的 logger 名字，
 * 也就<b>不会把别人的日志误标成我们的</b>（需求 #23.4）。</p>
 *
 * <h2>出错时的归因（需求 #23.3 / #23.4）</h2>
 * <p>{@link #error} 会读异常的第一个栈帧，判断它到底出在谁的代码里，
 * 并把结论写进日志（{@code 责任方=X-Tweak/原版/malilib/外部模组 xxx}）。
 * 这样「别人炸了」不会被记成我们的锅，「我们炸了」也不会甩给别人。</p>
 */
public final class XtweakLog
{
    /** 统一标签 —— 本模组所有日志行都以它开头。 */
    public static final String TAG = "[X-Tweak]";

    /** 旧代码里手写的模组前缀，写进正文时会去掉，避免出现「X-Tweak: [X-Tweak]」。 */
    private static final String[] LEGACY_PREFIXES =
            { "X-Tweak: ", "X-Tweak:", "X-Tweak：", "X-Tweak ", "X-Tweak" };

    /** {@link #once} 用过的键。 */
    private static final Set<String> ONCE_KEYS = ConcurrentHashMap.newKeySet();

    /** {@link #onStateChange} 记录的「上次状态」。 */
    private static final Map<String, String> LAST_STATES = new ConcurrentHashMap<>();

    private static final String OWN_PACKAGE = "ink.xiuming.xtweak.";
    private static final String MC_PACKAGE = "net.minecraft.";
    private static final String MOJANG_PACKAGE = "com.mojang.";
    private static final String MALILIB_PACKAGE = "fi.dy.masa.malilib.";

    private static final AtomicBoolean BANNER_PRINTED = new AtomicBoolean(false);

    // ------------------------------------------------------------------
    // 文件出口（<游戏目录>/xtweak/logs/xtweak.log）
    // ------------------------------------------------------------------

    /** 日志文件相对游戏目录的位置。 */
    private static final String LOG_DIR = "xtweak/logs";

    /** 日志文件名（每次启动首次写入时截断，见 {@link #openLogFile()}）。 */
    private static final String LOG_FILE = "xtweak.log";

    /** 文件写入锁：多线程（渲染线程 / 主线程 / 网络线程）同时写时不交叉。 */
    private static final Object FILE_LOCK = new Object();

    /** 行首时间戳（{@code [HH:mm:ss]}）。 */
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** 头信息里的启动时间。 */
    private static final DateTimeFormatter START_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 是否已经尝试打开过文件（失败也置 true，避免每行都重试建目录）。 */
    private static boolean fileOpenTried;

    /** 文件出口；{@code null} = 打不开 / 已退化，只走控制台。 */
    private static Writer fileWriter;

    private static final String LINE_SEPARATOR = System.lineSeparator();

    private XtweakLog()
    {
    }

    // ------------------------------------------------------------------
    // 级别
    // ------------------------------------------------------------------

    private enum Level
    {
        TRACE("TRACE"),
        DEBUG("DEBUG"),
        INFO("INFO"),
        WARN("WARN"),
        ERROR("ERROR");

        private final String token;

        Level(String token)
        {
            this.token = token;
        }
    }

    // ------------------------------------------------------------------
    // 1) 分级日志
    // ------------------------------------------------------------------

    public static void info(String feature, String step, String message, Object... args)
    {
        log(Level.INFO, feature, step, message, null, args);
    }

    public static void warn(String feature, String step, String message, Object... args)
    {
        log(Level.WARN, feature, step, message, null, args);
    }

    public static void debug(String feature, String step, String message, Object... args)
    {
        log(Level.DEBUG, feature, step, message, null, args);
    }

    /** TRACE 级（最细，需「日志等级」设为 TRACE 才输出）。 */
    public static void trace(String feature, String step, String message, Object... args)
    {
        log(Level.TRACE, feature, step, message, null, args);
    }

    /** 无异常的 error。 */
    public static void error(String feature, String step, String message, Object... args)
    {
        log(Level.ERROR, feature, step, message, null, args);
    }

    /**
     * 带异常的 error —— <b>保留完整堆栈</b>，并在正文里追加责任方与顶层栈帧定位。
     *
     * @param throwable 出错原因；会作为 log4j 的 cause 完整打印（含 suppress/cause 链）
     */
    public static void error(String feature, String step, String message, Throwable throwable, Object... args)
    {
        log(Level.ERROR, feature, step, message, throwable, args);
    }

    /**
     * 当前「日志等级」（本模组自己的档位，见 {@code ConfigEnums.LogLevel}）。
     *
     * <p>与 malilib 的 debug 开关是<b>两件事</b>：malilib 只决定 log4j 是否接收 DEBUG，
     * 而这里决定<b>我们是否发</b>。两层都过才输出。</p>
     *
     * <p>读配置失败时回落到 {@link #DEFAULT_LEVEL}（QUIET 之外还是给它 NORMAL，
     * 保证批量开始/结束这类关键 INFO 可见）。</p>
     */
    public static ink.xiuming.xtweak.config.ConfigEnums.LogLevel level()
    {
        try
        {
            // ⚠️ 2026-10-23 修：这里原本还会先看 Features.LOG_LEVEL（一个布尔「总开关」），
            // 但那个布尔与 PersonalConfig.Debug.LOG_LEVEL（枚举「档位」）**共用同一个配置 id
            // `logLevel`** ⇒ 存到 xtweak.json 里只剩枚举的字符串 "normal"，
            // 布尔读回来是 false ⇒ 整个 level() 恒返回 QUIET ⇒
            // **游戏内所有 INFO 都被静默**（表现：日志里一条本模组 INFO 都没有，
            // 让人误判成「代码没执行」，实机排查被坑了整整两轮）。
            // 现在只认枚举档位：QUIET 本身就是「只 WARN/ERROR」的语义，布尔开关是多余的。
            Object value = ink.xiuming.xtweak.config.PersonalConfig.Debug.LOG_LEVEL.getOptionListValue();

            return value instanceof ink.xiuming.xtweak.config.ConfigEnums.LogLevel level
                    ? level
                    : DEFAULT_LEVEL;
        }
        catch (Throwable ignored)
        {
            return DEFAULT_LEVEL;
        }
    }

    /** 配置读不到时的回落等级（NORMAL：保留关键 INFO，不输出逐格 DEBUG）。 */
    private static final ink.xiuming.xtweak.config.ConfigEnums.LogLevel DEFAULT_LEVEL =
            ink.xiuming.xtweak.config.ConfigEnums.LogLevel.NORMAL;

    /**
     * 这个等级现在会不会输出。
     *
     * <p><b>铁律</b>：{@code WARN} / {@code ERROR} <b>永远输出</b>，不受档位影响 ——
     * 失败原因 / 残留 / 拦截记录这类决定性证据必须始终可见（经验库 cfg-01）。</p>
     */
    private static boolean shouldOutput(Level level)
    {
        // WARN / ERROR 无条件输出：这是排障的最低保障。
        if (level == Level.WARN || level == Level.ERROR)
        {
            return true;
        }

        int rank = switch (level())
        {
            case QUIET -> 0;
            case NORMAL -> 1;
            case VERBOSE -> 2;
            case TRACE -> 3;
        };

        return switch (level)
        {
            case INFO -> rank >= 1;
            case DEBUG -> rank >= 2;
            case TRACE -> rank >= 3;
            default -> true;
        };
    }

    /**
     * 兼容旧调用点：等价于「DEBUG 会不会输出」。
     *
     * <p>注意语义已<b>从</b>「只看 malilib 开关」<b>改为</b>「看本模组日志等级」，
     * 因为前者会导致「关掉开关后日志缺失 ≡ 代码没执行」的误判（cfg-01）。</p>
     */
    public static boolean isDebugEnabled()
    {
        return shouldOutput(Level.DEBUG);
    }

    /** TRACE 会不会输出。 */
    public static boolean isTraceEnabled()
    {
        return shouldOutput(Level.TRACE);
    }

    // ------------------------------------------------------------------
    // 2) 首次一次（防刷屏）
    // ------------------------------------------------------------------

    /** @return 该键是否是第一次出现（第一次调用返回 true） */
    public static boolean isFirstTime(String key)
    {
        return ONCE_KEYS.add(key);
    }

    /** 整个会话只打一次（DEBUG 级）。用于原本写在每帧 / 每 tick 路径上的「已生效」自证日志。 */
    public static void once(String key, String feature, String step, String message, Object... args)
    {
        if (isFirstTime(key))
        {
            debug(feature, step, message, args);
        }
    }

    // ------------------------------------------------------------------
    // 3) 状态变化时一次（防刷屏）
    // ------------------------------------------------------------------

    /**
     * 状态<b>变化</b>时打一条 INFO；同一状态连续调用只留变化那一刻的那条。
     *
     * @param key   该状态自己的键（例如 {@code "shallowSwimming.engaged"}）
     * @param state 本轮状态（会被 {@code String.valueOf} 后与上次比较）
     */
    public static void onStateChange(String key, String feature, String step, Object state, String message, Object... args)
    {
        if (isStateChanged(key, state))
        {
            info(feature, step, message, args);
        }
    }

    /** 同 {@link #onStateChange}，但走 DEBUG 级（用于每 tick 都会求值的高频路径）。 */
    public static void debugOnStateChange(String key, String feature, String step, Object state, String message, Object... args)
    {
        if (isDebugEnabled() && isStateChanged(key, state))
        {
            debug(feature, step, message, args);
        }
    }

    /**
     * <b>固定前缀日志</b>：{@code [功能名] 步骤 | 正文}，级别 INFO。
     *
     * <p>给「用户会把日志贴回来」的诊断功能用：玩家在日志文件里按 {@code [功能名]}
     * 就能把整段输出一次性找出来。2026-10-24 起它与普通 INFO 走同一条去向 ——
     * <b>只写文件、不写控制台</b>（见类注释「两级去向」），仍然经过本类的
     * {@code sanitize/format} 与统一出口，不自己拿 LoggerFactory。</p>
     *
     * @param tag   稳定标签（例如「鞘翅耐久」）
     * @param message 正文（支持 {@code {}} 占位）
     */
    public static void tagged(String tag, String message, Object... args)
    {
        try
        {
            // 与普通 INFO 同级：QUIET 档位下也不写文件。
            if (shouldOutput(Level.DEBUG) == false)
            {
                return;
            }

            writeToFile(fileLine(Level.DEBUG, tag, "-", message, null, args));
        }
        catch (Throwable ignored)
        {
            // 同 log()：日志出口自己出问题就静默
        }
    }

    /** @return 该状态与上次记录的不同（是首次记录也算不同） */
    public static boolean isStateChanged(String key, Object state)
    {
        String now = String.valueOf(state);

        return now.equals(LAST_STATES.put(key, now)) == false;
    }

    /** 忘掉某个状态（例如功能被关闭时），下次进入还会打一条。 */
    public static void forgetState(String key)
    {
        LAST_STATES.remove(key);
    }

    // ------------------------------------------------------------------
    // 4) 启动横幅（需求 #24.4）
    // ------------------------------------------------------------------

    /** 横幅里的一项功能。 */
    public record FeatureSummary(String id, String displayName, String note)
    {
        @Override
        public String toString()
        {
            return (this.note == null || this.note.isEmpty())
                    ? this.displayName
                    : this.displayName + "（" + this.note + "）";
        }
    }

    /** @return 模组版本（优先取 Fabric 元数据，取不到退回编译期常量） */
    public static String modVersion()
    {
        try
        {
            return FabricLoader.getInstance()
                    .getModContainer(Reference.MOD_ID)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse(Reference.MOD_VERSION);
        }
        catch (Throwable ignored)
        {
            return Reference.MOD_VERSION;
        }
    }

    /**
     * 打印本模组的启动横幅（一个会话只打一次）。
     *
     * <p>目的是「用户一眼看出状态」：版本、一共多少个功能、哪些开着、
     * 哪些因为前置缺失不可用、哪些因为故障被自动禁用。</p>
     */
    public static void startupBanner(String version, int totalFeatures,
            List<FeatureSummary> enabled, List<FeatureSummary> blocked, List<FeatureSummary> failed)
    {
        if (BANNER_PRINTED.compareAndSet(false, true) == false)
        {
            return;
        }

        try
        {
            info("启动", "横幅", "==================== X-Tweak v{} 已加载 ====================", version);
            info("启动", "横幅", "功能总数 {} | 已启用 {} | 未启用 {} | 前置缺失 {} | 故障已禁用 {}",
                    totalFeatures, size(enabled), Math.max(0, totalFeatures - size(enabled) - size(blocked) - size(failed)),
                    size(blocked), size(failed));
            info("启动", "横幅", "已启用：{}", joinOrDefault(enabled, "无"));
            info("启动", "横幅", "前置缺失（红字，不可开启）：{}", joinOrDefault(blocked, "无"));
            info("启动", "横幅", "故障已禁用（黄字，见下方报错）：{}", joinOrDefault(failed, "无"));
            info("启动", "横幅", "==========================================================");
        }
        catch (Throwable ignored)
        {
            // 横幅只是方便用户，打不出来也不能影响启动
        }
    }

    private static int size(List<FeatureSummary> list)
    {
        return list == null ? 0 : list.size();
    }

    private static String joinOrDefault(List<FeatureSummary> list, String fallback)
    {
        if (list == null || list.isEmpty())
        {
            return fallback;
        }

        StringBuilder builder = new StringBuilder();

        for (FeatureSummary summary : list)
        {
            if (builder.length() > 0)
            {
                builder.append('、');
            }

            builder.append(summary);
        }

        return builder.toString();
    }

    // ------------------------------------------------------------------
    // 内部：排版与归因
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // 内部：出口分流（控制台 / 文件）
    // ------------------------------------------------------------------

    /**
     * 统一出口：先按等级闸门过滤 → 写文件（所有级别）→ 只有 WARN/ERROR 再写控制台。
     *
     * <p>这就是 2026-10-24 用户要求的「默认配置仅显示错误」：latest.log 里 X-Tweak
     * 只剩 WARN/ERROR，INFO 及以下都进 {@code <游戏目录>/xtweak/logs/xtweak.log}。</p>
     */
    private static void log(Level level, String feature, String step, String message, Throwable throwable, Object... args)
    {
        try
        {
            // 等级闸门：WARN/ERROR 永远放行；INFO/DEBUG/TRACE 由「日志等级」配置决定。
            if (shouldOutput(level) == false)
            {
                return;
            }

            // ---- 去向 1：日志文件（所有级别，仍受上面的等级闸门过滤）----
            writeToFile(fileLine(level, feature, step, message, throwable, args));

            // ---- 去向 2：控制台（只留 WARN/ERROR）----
            if (level != Level.WARN && level != Level.ERROR)
            {
                return;
            }

            String text = line(level, feature, step, message, throwable, args);

            if (level == Level.WARN)
            {
                MaLiLib.LOGGER.warn(text);
            }
            else if (throwable != null)
            {
                // 完整堆栈（含 cause 链）由 log4j 打印，我们不再自己 printStackTrace
                MaLiLib.LOGGER.error(text, throwable);
            }
            else
            {
                MaLiLib.LOGGER.error(text);
            }
        }
        catch (Throwable ignored)
        {
            // 日志出口自己出问题（例如 log4j 被关掉）时静默，绝不再抛
        }
    }

    /** 统一形状：{@code [X-Tweak][级别][功能] 步骤 | 正文}（控制台用） */
    private static String line(Level level, String feature, String step, String message, Throwable throwable, Object... args)
    {
        StringBuilder builder = new StringBuilder(160);

        builder.append(TAG)
               .append('[').append(level.token).append(']')
               .append('[').append(blankTo(feature, "通用")).append(']')
               .append(' ').append(blankTo(step, "-"))
               .append(" | ").append(format(sanitize(message), args));

        if (throwable != null)
        {
            builder.append(" | ").append(describeThrowable(throwable));
        }

        return builder.toString();
    }

    /**
     * 文件里的一行（<b>不带</b> {@code [X-Tweak]} 前缀、<b>不带</b>时间戳）：
     * {@code [级别] [功能] 步骤 | 正文}。
     *
     * <p>时间戳由 {@link #writeToFile(String)} 统一加在最前面，这样「每行一个时间」
     * 的地方只有一处。</p>
     */
    private static String fileLine(Level level, String feature, String step, String message, Throwable throwable, Object... args)
    {
        StringBuilder builder = new StringBuilder(160);

        builder.append('[').append(level.token).append("] ")
               .append('[').append(blankTo(feature, "通用")).append("] ")
               .append(blankTo(step, "-"))
               .append(" | ").append(format(sanitize(message), args));

        if (throwable != null)
        {
            builder.append(" | ").append(describeThrowable(throwable));
        }

        return builder.toString();
    }

    // ------------------------------------------------------------------
    // 内部：日志文件（<游戏目录>/xtweak/logs/xtweak.log）
    // ------------------------------------------------------------------

    /**
     * 写一行到日志文件：{@code [HH:mm:ss] [级别] [功能] 步骤 | 正文}，<b>写完立刻 flush</b>。
     *
     * <p>文件打不开 / 写失败时静默跳过 —— 绝不能因为日志崩游戏；
     * 控制台那条 WARN/ERROR 仍然照常输出。</p>
     */
    private static void writeToFile(String text)
    {
        try
        {
            Writer writer = openLogFile();

            if (writer == null)
            {
                return;
            }

            synchronized (FILE_LOCK)
            {
                writer.write('[');
                writer.write(LocalDateTime.now().format(TIME_FORMAT));
                writer.write("] ");
                writer.write(text);
                writer.write(LINE_SEPARATOR);
                writer.flush();
            }
        }
        catch (Throwable ignored)
        {
            // 写文件失败只影响日志，不影响游戏
        }
    }

    /**
     * 首次写入时打开日志文件，<b>截断并写头信息</b>。
     *
     * <p>截断靠 {@code new FileWriter(file, false)}：每次启动的清空语义就来自它。
     * 目录建不出来 / 文件被占用时返回 {@code null} 并只尝试一次（{@link #fileOpenTried}），
     * 之后所有日志静默走「不写文件」，绝不在每行重试建目录。</p>
     */
    private static Writer openLogFile()
    {
        synchronized (FILE_LOCK)
        {
            if (fileOpenTried)
            {
                return fileWriter;
            }

            fileOpenTried = true;

            try
            {
                Path dir = FabricLoader.getInstance().getGameDir().resolve(LOG_DIR);
                Files.createDirectories(dir);
                Path file = dir.resolve(LOG_FILE);

                Writer writer = new BufferedWriter(
                        new FileWriter(file.toFile(), StandardCharsets.UTF_8, false));
                fileWriter = writer;

                writer.write(header());
                writer.flush();

                return writer;
            }
            catch (Throwable ignored)
            {
                // 目录不可写 / 路径被占：退化为「不写文件」，控制台 WARN/ERROR 不受影响
                fileWriter = null;

                return null;
            }
        }
    }

    /** 日志文件头：启动时间 / 游戏版本 / 模组版本（方便与 latest.log 对齐）。 */
    private static String header()
    {
        StringBuilder builder = new StringBuilder(200);

        builder.append("==================== X-Tweak 日志 ====================").append(LINE_SEPARATOR);
        builder.append("启动时间: ").append(LocalDateTime.now().format(START_FORMAT)).append(LINE_SEPARATOR);
        builder.append("游戏版本: ").append(gameVersion()).append(LINE_SEPARATOR);
        builder.append("模组版本: ").append(modVersion()).append(LINE_SEPARATOR);
        builder.append("=====================================================").append(LINE_SEPARATOR);

        return builder.toString();
    }

    /** 游戏版本（Fabric 的 {@code minecraft} 模组元数据；取不到写「未知」）。 */
    private static String gameVersion()
    {
        try
        {
            return FabricLoader.getInstance()
                    .getModContainer("minecraft")
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("未知");
        }
        catch (Throwable ignored)
        {
            return "未知";
        }
    }


    /** 出错定位：{@code 责任方=... 异常=... 顶层帧=类.方法(文件:行)} */
    private static String describeThrowable(Throwable throwable)
    {
        StringBuilder builder = new StringBuilder(128);

        builder.append("责任方=").append(blameOf(throwable));
        builder.append(" 异常=").append(throwable.getClass().getName());

        String detail = throwable.getMessage();

        if (detail != null && detail.isEmpty() == false)
        {
            builder.append(": ").append(sanitize(detail));
        }

        StackTraceElement[] frames = throwable.getStackTrace();

        if (frames != null && frames.length > 0)
        {
            builder.append(" 顶层帧=").append(frames[0]);
        }

        return builder.toString();
    }

    /**
     * 判断异常到底出在谁的代码里 —— 只看异常的<b>第一个栈帧</b>（异常被抛出的位置）。
     *
     * <p>这样我们既不会把别的模组抛的异常写成「X-Tweak 出错」，
     * 也不会在自己出错时把锅甩给原版 / 其它模组。</p>
     */
    public static String blameOf(Throwable throwable)
    {
        try
        {
            StackTraceElement[] frames = throwable.getStackTrace();

            if (frames == null || frames.length == 0)
            {
                return "未知（无栈帧）";
            }

            String top = frames[0].getClassName();

            if (top.startsWith(OWN_PACKAGE))
            {
                return "X-Tweak 自身（" + top + "）";
            }

            if (top.startsWith(MC_PACKAGE) || top.startsWith(MOJANG_PACKAGE))
            {
                return "原版 Minecraft（" + top + "）";
            }

            if (top.startsWith(MALILIB_PACKAGE))
            {
                return "malilib（" + top + "）";
            }

            return "外部模组（" + top + "）";
        }
        catch (Throwable ignored)
        {
            return "未知";
        }
    }

    /** 去掉正文里旧写法遗留的 {@code "X-Tweak: "} 前缀，避免前缀重复。 */
    public static String sanitize(String message)
    {
        if (message == null)
        {
            return "";
        }

        String result = message.trim();

        for (String prefix : LEGACY_PREFIXES)
        {
            if (result.startsWith(prefix))
            {
                result = result.substring(prefix.length()).trim();
                break;
            }
        }

        return result;
    }

    /** 只替换前 N 个 {@code {}}；没有参数时原样返回（正文里真的写了大括号也不会被吃掉）。 */
    private static String format(String message, Object... args)
    {
        if (message == null)
        {
            return "";
        }

        if (args == null || args.length == 0)
        {
            return message;
        }

        StringBuilder builder = new StringBuilder(message.length() + 32);
        int argIndex = 0;
        int cursor = 0;

        while (cursor < message.length())
        {
            int brace = message.indexOf("{}", cursor);

            if (brace < 0 || argIndex >= args.length)
            {
                builder.append(message, cursor, message.length());
                break;
            }

            builder.append(message, cursor, brace).append(stringOf(args[argIndex++]));
            cursor = brace + 2;
        }

        return builder.toString();
    }

    private static String stringOf(Object value)
    {
        try
        {
            return String.valueOf(value);
        }
        catch (Throwable ignored)
        {
            return "<toString 抛异常>";
        }
    }

    private static String blankTo(String value, String fallback)
    {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
