package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigBoolean;
import fi.dy.masa.malilib.config.IConfigLockedList;
import fi.dy.masa.malilib.config.IConfigNotifiable;
import fi.dy.masa.malilib.config.IConfigOptionList;
import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.config.IConfigStringList;
import fi.dy.masa.malilib.config.IConfigValue;
import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.interfaces.IValueChangeCallback;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class ConfigLiveUpdate
{
    public static final String FEATURE = "配置实时生效";

    private static final int FALLBACK_POLL_INTERVAL_TICKS = 4;

    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private static final Set<IConfigBase> HOOKED = Collections.newSetFromMap(new IdentityHashMap<>());

    private static final AtomicLong REVISION = new AtomicLong();

    private static volatile boolean pending;

    private static volatile boolean passive;

    private static volatile boolean installed;

    private static List<IConfigBase> watched = List.of();
    private static String[] fingerprints = new String[0];

    private static int tickCounter;

    private ConfigLiveUpdate()
    {
    }


    public static void install()
    {
        if (installed)
        {
            return;
        }

        synchronized (ConfigLiveUpdate.class)
        {
            if (installed)
            {
                return;
            }

            installed = true;

            int count = 0;

            try
            {
                List<IConfigBase> all = collectAllConfigs();

                for (IConfigBase config : all)
                {
                    hook(config);
                }

                watched = all;
                fingerprints = new String[all.size()];

                for (int i = 0; i < all.size(); ++i)
                {
                    fingerprints[i] = fingerprint(all.get(i));
                }

                count = all.size();

                TickHandler.getInstance().registerClientTickHandler(mc -> onClientTick());
            }
            catch (Throwable throwable)
            {
                XtweakLog.error(FEATURE, "安装", "挂钩配置回调失败，配置实时生效可能不完整（功能本身不受影响）", throwable);
            }

            XtweakLog.debug(FEATURE, "安装", "已挂钩 {} 个配置项的值变更回调，并注册客户端 tick 派发", count);
        }
    }

    public static void addListener(Runnable listener)
    {
        if (listener != null && LISTENERS.contains(listener) == false)
        {
            LISTENERS.add(listener);
        }
    }

    public static long revision()
    {
        return REVISION.get();
    }

    public static boolean isPending()
    {
        return pending;
    }

    public static void markChanged()
    {
        REVISION.incrementAndGet();
        pending = true;
    }

    /** 标记一次“不是玩家点击，而是代码被动修改配置”的变化。 */
    public static void markPassiveChanged()
    {
        passive = true;
        markChanged();
    }

    /** 读取并清空被动修改标记（只有配置界面需要消费）。 */
    public static boolean consumePassiveChanged()
    {
        final boolean value = passive;
        passive = false;
        return value;
    }


    private static void onClientTick()
    {
        if (FeatureGuard.isFailed(FEATURE))
        {
            pending = false;
            return;
        }

        FeatureGuard.run(FEATURE, "客户端 tick 派发", () ->
        {
            pollFallback();

            if (pending)
            {
                pending = false;
                dispatch();
            }
        });
    }

    private static void dispatch()
    {
        long revision = REVISION.get();

        for (Runnable listener : LISTENERS)
        {
            try
            {
                listener.run();
            }
            catch (Throwable throwable)
            {
                XtweakLog.error(FEATURE, "监听器", "一个配置变化监听器抛异常，已忽略该监听器（其它监听器不受影响）", throwable);
            }
        }

        XtweakLog.debug(FEATURE, "派发", "配置变化已派发（revision={}，监听器 {} 个）", revision, LISTENERS.size());
    }

    private static void pollFallback()
    {
        if (watched.isEmpty())
        {
            return;
        }

        if ((++tickCounter % FALLBACK_POLL_INTERVAL_TICKS) != 0)
        {
            return;
        }

        for (int i = 0; i < watched.size(); ++i)
        {
            String now = fingerprint(watched.get(i));

            if (now.equals(fingerprints[i]) == false)
            {
                fingerprints[i] = now;
                markChanged();
            }
        }
    }


    @SuppressWarnings("unchecked")
    private static void hook(IConfigBase config)
    {
        if (config == null || HOOKED.add(config) == false)
        {
            return;
        }

        try
        {
            if (config instanceof IConfigNotifiable<?>)
            {
                IValueChangeCallback<IConfigBase> callback = changed -> markChanged();
                ((IConfigNotifiable<IConfigBase>) (Object) config).setValueChangeCallback(callback);
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(FEATURE, "挂钩", "配置项 {} 无法挂钩值变更回调，将由兜底轮询覆盖：{}",
                    config.getName(), throwable.toString());
        }

        if (config instanceof IConfigWithSettings group)
        {
            for (IConfigBase child : group.getSubSettings())
            {
                hook(child);
            }
        }
    }

    private static List<IConfigBase> collectAllConfigs()
    {
        List<IConfigBase> all = new ArrayList<>();

        collectInto(all, XTweakConfigs.Generic.OPTIONS);
        collectInto(all, XTweakConfigs.Features.OPTIONS);
        collectInto(all, XTweakConfigs.Features.HIDDEN_OPTIONS);
        collectInto(all, XTweakConfigs.Instance.OPTIONS);

        return all;
    }

    private static void collectInto(List<IConfigBase> out, Iterable<? extends IConfigBase> options)
    {
        if (options == null)
        {
            return;
        }

        for (IConfigBase config : options)
        {
            if (config == null || out.contains(config))
            {
                continue;
            }

            out.add(config);

            if (config instanceof IConfigWithSettings group)
            {
                collectInto(out, group.getSubSettings());
            }
        }
    }

    private static String fingerprint(IConfigBase config)
    {
        try
        {
            if (config instanceof IConfigStringList || config instanceof IConfigLockedList)
            {
                return "";
            }

            if (config instanceof IConfigOptionList optionList)
            {
                IConfigOptionListEntry value = optionList.getOptionListValue();
                return value == null ? "" : value.getStringValue();
            }

            if (config instanceof IConfigBoolean bool)
            {
                return bool.getBooleanValue() ? "1" : "0";
            }

            if (config instanceof IConfigValue value)
            {
                return String.valueOf(value.getStringValue());
            }

            return "";
        }
        catch (Throwable ignored)
        {
            return "";
        }
    }
}
