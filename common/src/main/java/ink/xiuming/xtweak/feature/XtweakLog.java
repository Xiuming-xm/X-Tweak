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

import ink.xiuming.xtweak.Reference;
import net.fabricmc.loader.api.FabricLoader;

public final class XtweakLog
{
    public static final String TAG = "[X-Tweak]";

    private static final String[] LEGACY_PREFIXES =
            { "X-Tweak: ", "X-Tweak:", "X-Tweak：", "X-Tweak ", "X-Tweak" };

    private static final Set<String> ONCE_KEYS = ConcurrentHashMap.newKeySet();

    private static final Map<String, String> LAST_STATES = new ConcurrentHashMap<>();

    private static final String OWN_PACKAGE = "ink.xiuming.xtweak.";
    private static final String MC_PACKAGE = "net.minecraft.";
    private static final String MOJANG_PACKAGE = "com.mojang.";
    private static final String MALILIB_PACKAGE = "fi.dy.masa.malilib.";

    private static final AtomicBoolean BANNER_PRINTED = new AtomicBoolean(false);


    private static final String LOG_DIR = "x-modlog";

    private static final String LOG_FILE = "x-tweak.log";

    private static final Object FILE_LOCK = new Object();

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final DateTimeFormatter START_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static boolean fileOpenTried;

    private static Writer fileWriter;

    private static final String LINE_SEPARATOR = System.lineSeparator();

    private XtweakLog()
    {
    }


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

    public static void trace(String feature, String step, String message, Object... args)
    {
        log(Level.TRACE, feature, step, message, null, args);
    }

    public static void error(String feature, String step, String message, Object... args)
    {
        log(Level.ERROR, feature, step, message, null, args);
    }

    public static void error(String feature, String step, String message, Throwable throwable, Object... args)
    {
        log(Level.ERROR, feature, step, message, throwable, args);
    }

    public static ink.xiuming.xtweak.config.ConfigEnums.LogLevel level()
    {
        try
        {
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

    private static final ink.xiuming.xtweak.config.ConfigEnums.LogLevel DEFAULT_LEVEL =
            ink.xiuming.xtweak.config.ConfigEnums.LogLevel.NORMAL;

    private static boolean shouldOutput(Level level)
    {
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

    public static boolean isDebugEnabled()
    {
        return shouldOutput(Level.DEBUG);
    }

    public static boolean isTraceEnabled()
    {
        return shouldOutput(Level.TRACE);
    }


    public static boolean isFirstTime(String key)
    {
        return ONCE_KEYS.add(key);
    }

    public static void once(String key, String feature, String step, String message, Object... args)
    {
        if (isFirstTime(key))
        {
            debug(feature, step, message, args);
        }
    }


    public static void onStateChange(String key, String feature, String step, Object state, String message, Object... args)
    {
        if (isStateChanged(key, state))
        {
            info(feature, step, message, args);
        }
    }

    public static void debugOnStateChange(String key, String feature, String step, Object state, String message, Object... args)
    {
        if (isDebugEnabled() && isStateChanged(key, state))
        {
            debug(feature, step, message, args);
        }
    }

    public static void tagged(String tag, String message, Object... args)
    {
        try
        {
            if (shouldOutput(Level.DEBUG) == false)
            {
                return;
            }

            writeToFile(fileLine(Level.DEBUG, tag, "-", message, null, args));
        }
        catch (Throwable ignored)
        {
        }
    }

    public static boolean isStateChanged(String key, Object state)
    {
        String now = String.valueOf(state);

        return now.equals(LAST_STATES.put(key, now)) == false;
    }

    public static void forgetState(String key)
    {
        LAST_STATES.remove(key);
    }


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



    private static void log(Level level, String feature, String step, String message, Throwable throwable, Object... args)
    {
        try
        {
            if (shouldOutput(level) == false)
            {
                return;
            }

            writeToFile(fileLine(level, feature, step, message, throwable, args));
        }
        catch (Throwable ignored)
        {
        }
    }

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
        }
    }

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
                fileWriter = null;

                return null;
            }
        }
    }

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
