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

/**
 * <b>配置实时生效</b>（需求 #6 后半）—— 界面上改了配置，正在跑的功能/界面立刻跟着变。
 *
 * <h2>根因：值没被缓存，被缓存的是「界面」</h2>
 * <p>先用 javap 核对了 malilib 0.27.20 的真实行为（{@code javap -p -c}）：</p>
 * 
 * <p>也就是说：<b>配置对象里的值本来就是立刻更新的</b>（功能侧读 {@code getBooleanValue()} /
 * {@code getOptionListValue()} 也都能立刻读到新值）。真正「要重开界面才变」的是<b>界面自己</b>：</p>
 * <pre>
 * // ink.xiuming.xtweak.gui.XTweakConfigGui（改造前）
 * ConfigVisibility.register(PersonalConfig.ItemEntityStyle.RENDER_SIDES,
 *         () -> currentDropStyleMode() == ConfigEnums.DropStyleMode.FLAT_2D);
 * // 这个条件只在 GuiConfigsBase#getConfigs() 里被求值，
 * // 而 getConfigs() 只在 initGui() / refreshEntries() 时被调用 ——
 * // 于是「掉落物形式」从 2D 切到物理之后，翻滚速度/空中倍率这些子设置
 * // 仍然按旧模式显示，用户不看日志就会以为「设置没生效」，必须重开界面才刷新。
 * </pre>
 * <p>结论：缺的不是「值同步」，而是<b>一条「配置变了」的广播 + 一次界面重建</b>。</p>
 *
 * <h2>本类的机制（三层，全部不需要动 mixin）</h2>
 * <ol>
 *   <li><b>主通道：挂钩 malilib 的值变更回调。</b>
 *       {@link #install()} 遍历 {@code XTweakConfigs} 的四个列表（含
 *       {@link IConfigWithSettings#getSubSettings()} 递归），对每个配置项调用
 *       {@code IConfigNotifiable#setValueChangeCallback(...)} 打上脏标记。
 *       布尔类（按钮/热键切换）与模式类（下拉循环）走的就是上面那条
 *       {@code setBooleanValue → onValueChanged} / {@code setOptionListValue → onValueChanged}
 *       路径，所以<b>点一下按钮就立刻有反应</b>。</li>
 *   <li><b>兜底：低频指纹轮询。</b> malilib 自己的 {@code WidgetColorIndicator} 会
 *       覆盖掉 {@code ConfigColor} 的回调，另外别的代码也可能直接改值。这里每
 *       {@value #FALLBACK_POLL_INTERVAL_TICKS} tick 对所有配置项取一次指纹，
 *       与上次不同就补一次广播 —— 保证「无论值是怎么变的一定会被发现」。</li>
 *   <li><b>派发：统一在客户端 tick 上做，绝不在改值的那一刻做。</b>
 *       改值发生在按钮的鼠标回调里（那个时刻重建列表控件会把正在处理点击的控件自己删掉），
 *       所以这里只置脏标记，等下一次 {@code Minecraft.tick()} 尾巴上再统一通知监听器。</li>
 * </ol>
 *
 * <h2>监听器能拿它做什么</h2>
 * <ul>
 *   <li>{@code XTweakConfigGui} 用它做「结构指纹变了才 refreshEntries()」——
 *       模式类配置改完，条件可见的子设置立刻换一批，不用重开界面；
 *       而拖滑块（只改数值、不改结构）不会重建列表，拖动不会被中途打断。</li>
 *   <li>功能侧的缓存（例如「按配置预热的表」）可以注册监听器在配置变化时清缓存。</li>
 * </ul>
 *
 * <p><b>崩溃面控制</b>：{@link #install()} 整体 try/catch（挂钩失败最多是「实时性退化」，
 * 绝不影响启动）；tick 派发交给 {@link FeatureGuard} 守（首次出错即隔离，不再重复抛）；
 * 每个监听器单独 try/catch，一个监听器炸了不影响其它监听器。</p>
 */
public final class ConfigLiveUpdate
{
    /** 功能标识（日志 / 故障隔离用）。 */
    public static final String FEATURE = "配置实时生效";

    /** 兜底轮询间隔（ tick）。4 tick = 5Hz，人眼分辨不出延迟，开销可忽略。 */
    private static final int FALLBACK_POLL_INTERVAL_TICKS = 4;

    /** 配置变化监听器（会在客户端 tick 线程上被调用）。 */
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    /** 已经挂过回调的配置项（按身份去重）。 */
    private static final Set<IConfigBase> HOOKED = Collections.newSetFromMap(new IdentityHashMap<>());

    /** 配置版本号：每发现一次变化 +1。 */
    private static final AtomicLong REVISION = new AtomicLong();

    /** 有变化待派发。 */
    private static volatile boolean pending;

    private static volatile boolean installed;

    /** 被监视的配置项与它们上次的指纹。 */
    private static List<IConfigBase> watched = List.of();
    private static String[] fingerprints = new String[0];

    private static int tickCounter;

    private ConfigLiveUpdate()
    {
    }

    // ==================================================================
    // 安装
    // ==================================================================

    /**
     * 安装「配置实时生效」机制。可重复调用（幂等）。
     *
     * <p>调用点：{@code XTweakConfigHandler.load()} 的末尾 —— 那是改造前就已经访问
     * {@code XTweakConfigs} 四个列表的位置（malilib 的 {@code loadAllConfigs()}，
     * 在 {@code Minecraft} 构造期），所以这里<b>不会</b>引入新的启动期类加载顺序；
     * 而 {@code XTweakConfigHandler} 的构造函数（Fabric 客户端入口点，更早）
     * 刻意不做安装，避免提前初始化 {@code XTweakConfigs$Features} /
     * {@code PersonalConfig$*} 那一整串静态字段。</p>
     */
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
                // 挂钩失败只是「实时性退化」，绝不能影响启动
                XtweakLog.error(FEATURE, "安装", "挂钩配置回调失败，配置实时生效可能不完整（功能本身不受影响）", throwable);
            }

            XtweakLog.debug(FEATURE, "安装", "已挂钩 {} 个配置项的值变更回调，并注册客户端 tick 派发", count);
        }
    }

    /** 注册一个「配置变了」的监听器（会在客户端 tick 线程上被调用）。 */
    public static void addListener(Runnable listener)
    {
        if (listener != null && LISTENERS.contains(listener) == false)
        {
            LISTENERS.add(listener);
        }
    }

    /** 当前配置版本号（每次变化 +1）。 */
    public static long revision()
    {
        return REVISION.get();
    }

    public static boolean isPending()
    {
        return pending;
    }

    /**
     * 外部（非本类回调路径）确认「配置变了」时调用 ——
     * 例如 malilib 在关闭配置界面时回调 {@code IConfigHandler#onConfigsChanged()}。
     */
    public static void markChanged()
    {
        REVISION.incrementAndGet();
        pending = true;
    }

    // ==================================================================
    // 客户端 tick：兜底轮询 + 派发
    // ==================================================================

    private static void onClientTick()
    {
        if (FeatureGuard.isFailed(FEATURE))
        {
            // 派发链路已经故障：只清标记，不再重试、不再刷日志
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
                // 单个监听器出错不影响其它监听器，也不影响游戏
                XtweakLog.error(FEATURE, "监听器", "一个配置变化监听器抛异常，已忽略该监听器（其它监听器不受影响）", throwable);
            }
        }

        XtweakLog.debug(FEATURE, "派发", "配置变化已派发（revision={}，监听器 {} 个）", revision, LISTENERS.size());
    }

    /** 兜底：低频指纹比对，捕获「回调被覆盖 / 值被第三方直接改写」的情况。 */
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

    // ==================================================================
    // 挂钩与取值
    // ==================================================================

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
                // 泛型擦除后签名是 setValueChangeCallback(IValueChangeCallback)，直接强转即可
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

    /** 收集全部配置项（含子设置；隐藏项也算，它们同样是「值」）。 */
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

    /**
     * 取一个配置项的「指纹」—— 变了就说明配置变了。
     *
     * <p>刻意跳过字符串/锁定列表：它们的内容可以由功能自己高频写入
     * （例如滚动位置记忆），取值也不便宜，而它们不参与界面结构，
     * 完全不需要触发重建。</p>
     */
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
