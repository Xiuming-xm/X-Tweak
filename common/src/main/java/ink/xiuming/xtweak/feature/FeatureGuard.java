package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.IConfigWithSettings;

public final class FeatureGuard
{
    public record Fault(String featureId, String step, String exceptionType, String message, StackTraceElement[] trace)
    {
        public String describe()
        {
            String detail = (this.message == null || this.message.isBlank()) ? this.exceptionType : this.exceptionType + ": " + this.message;
            return "在「" + this.step + "」步骤抛 " + detail;
        }
    }

    private static final Map<String, Fault> FAULTS = new ConcurrentHashMap<>();

    private static final Set<String> SKIP_NOTED = ConcurrentHashMap.newKeySet();

    private static volatile Map<IConfigBase, String> ownerMap;

    private FeatureGuard()
    {
    }


    public static boolean run(String featureId, String step, Runnable body)
    {
        if (isFailed(featureId))
        {
            noteSkipped(featureId);
            return false;
        }

        if (body == null)
        {
            return true;
        }

        try
        {
            body.run();
            return true;
        }
        catch (VirtualMachineError fatal)
        {
            throw fatal;
        }
        catch (Throwable throwable)
        {
            markFailed(featureId, step, throwable);
            return false;
        }
    }

    public static boolean run(IConfigBase feature, String step, Runnable body)
    {
        return run(featureIdOf(feature), step, body);
    }

    public static <T> T call(String featureId, String step, Supplier<T> body, T fallback)
    {
        if (isFailed(featureId))
        {
            noteSkipped(featureId);
            return fallback;
        }

        if (body == null)
        {
            return fallback;
        }

        try
        {
            return body.get();
        }
        catch (VirtualMachineError fatal)
        {
            throw fatal;
        }
        catch (Throwable throwable)
        {
            markFailed(featureId, step, throwable);
            return fallback;
        }
    }

    public static <T> T call(IConfigBase feature, String step, Supplier<T> body, T fallback)
    {
        return call(featureIdOf(feature), step, body, fallback);
    }

    public static void markFailed(String featureId, String step, Throwable throwable)
    {
        String id = (featureId == null || featureId.isBlank()) ? "未知功能" : featureId;

        Fault fault = new Fault(id, step == null ? "-" : step,
                throwable == null ? "Throwable" : throwable.getClass().getName(),
                throwable == null ? "" : XtweakLog.sanitize(throwable.getMessage()),
                throwable == null ? new StackTraceElement[0] : throwable.getStackTrace());

        Fault previous = FAULTS.putIfAbsent(id, fault);

        if (previous != null)
        {
            return;
        }

        XtweakLog.error(id, step == null ? "-" : step,
                "功能首次执行时抛异常 —— 已标记为故障并禁用本功能，之后将直接跳过不再重试"
                        + "（如需恢复：修好问题后重启游戏；该功能在配置界面里显示为黄色且不可操作）",
                throwable);

        announceInChat(id, step == null ? "-" : step);
    }

    /** 聊天栏点名出错的功能：玩家据此去配置里关掉它，而不是只留下一行日志。 */
    private static void announceInChat(String featureId, String step)
    {
        try
        {
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

            if (minecraft == null)
            {
                return;
            }

            String prettyName = net.minecraft.network.chat.Component
                    .translatable("xtweak.config.prettyName." + featureId).getString();

            if (prettyName.startsWith("xtweak."))
            {
                prettyName = featureId;
            }

            final String message = "§e[X-Tweak] 「" + prettyName + "」执行「" + step
                    + "」时出错,已自动停用";

            minecraft.execute(() ->
            {
                if (minecraft.player != null)
                {
                    minecraft.player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(message), false);
                }
            });
        }
        catch (Throwable ignored)
        {
        }
    }

    public static boolean isFailed(String featureId)
    {
        return featureId != null && FAULTS.containsKey(featureId);
    }

    public static boolean isFailed(IConfigBase feature)
    {
        return isFailed(featureIdOf(feature));
    }

    public static Fault getFault(String featureId)
    {
        return featureId == null ? null : FAULTS.get(featureId);
    }

    public static String getFailureReason(String featureId)
    {
        Fault fault = getFault(featureId);
        return fault == null ? null : fault.describe();
    }

    public static List<Fault> faults()
    {
        List<Fault> list = new ArrayList<>(FAULTS.values());
        list.sort((a, b) -> a.featureId().compareTo(b.featureId()));
        return Collections.unmodifiableList(list);
    }

    public static void clearAll()
    {
        FAULTS.clear();
        SKIP_NOTED.clear();
    }

    private static void noteSkipped(String featureId)
    {
        if (XtweakLog.isDebugEnabled() && SKIP_NOTED.add(featureId))
        {
            XtweakLog.debug(featureId, "跳过", "该功能已被判定为故障，后续调用全部跳过（本条只打一次）");
        }
    }


    public static String featureIdOf(IConfigBase config)
    {
        if (config == null)
        {
            return null;
        }

        Map<IConfigBase, String> map = ownerMap();

        if (map != null)
        {
            String owner = map.get(config);

            if (owner != null)
            {
                return owner;
            }
        }

        return config.getName();
    }

    public static boolean isConfigFailed(IConfigBase config)
    {
        return isFailed(featureIdOf(config));
    }

    public static String labelPrefix(IConfigBase config)
    {
        return isConfigFailed(config) ? "§e" : "";
    }

    public static boolean shouldDisableControls(IConfigBase config)
    {
        return isConfigFailed(config);
    }

    public static final String COMMENT_MARKER = "§e⚠ 该功能加载失败已禁用";

    public static void applyCommentNotice(IConfigBase config)
    {
        if (config == null || isConfigFailed(config) == false)
        {
            return;
        }

        String featureId = featureIdOf(config);
        String reason = getFailureReason(featureId);

        try
        {
            String comment = config.getComment();

            if (comment != null && comment.contains(COMMENT_MARKER))
            {
                return;
            }

            String notice = COMMENT_MARKER + "（" + featureId + "）\n"
                    + "§7原因：§f" + (reason == null ? "见日志" : reason) + "\n"
                    + "§7该功能已被自动跳过，开关不可用；详细信息见 §flogs/latest.log §7中 §f[X-Tweak][ERROR][" + featureId + "] §7条目";

            config.setComment((comment == null || comment.isBlank()) ? notice : comment + "\n" + notice);
        }
        catch (Throwable ignored)
        {
        }
    }


    private static Map<IConfigBase, String> ownerMap()
    {
        Map<IConfigBase, String> map = ownerMap;

        if (map != null)
        {
            return map;
        }

        synchronized (FeatureGuard.class)
        {
            if (ownerMap != null)
            {
                return ownerMap;
            }

            Map<IConfigBase, String> built = new IdentityHashMap<>();

            try
            {
                collectOwners(built, XTweakConfigs.Generic.OPTIONS);
                collectOwners(built, XTweakConfigs.Features.OPTIONS);
                collectOwners(built, XTweakConfigs.Features.HIDDEN_OPTIONS);
                collectOwners(built, XTweakConfigs.Instance.OPTIONS);
            }
            catch (Throwable throwable)
            {
                XtweakLog.error("故障守卫", "建立配置归属表",
                        "读取配置列表失败，功能标黄可能不完整（功能隔离本身不受影响）", throwable);
            }

            ownerMap = built;
            return built;
        }
    }

    private static void collectOwners(Map<IConfigBase, String> out, Iterable<? extends IConfigBase> options)
    {
        if (options == null)
        {
            return;
        }

        for (IConfigBase config : options)
        {
            if (config == null)
            {
                continue;
            }

            String owner = config.getName();
            out.put(config, owner);

            if (config instanceof IConfigWithSettings group)
            {
                collectSubOwners(out, group.getSubSettings(), owner);
            }
        }
    }

    private static void collectSubOwners(Map<IConfigBase, String> out, Iterable<? extends IConfigBase> options, String owner)
    {
        if (options == null)
        {
            return;
        }

        for (IConfigBase config : options)
        {
            if (config == null)
            {
                continue;
            }

            out.put(config, owner);

            if (config instanceof IConfigWithSettings group)
            {
                collectSubOwners(out, group.getSubSettings(), owner);
            }
        }
    }
}
