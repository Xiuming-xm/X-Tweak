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

/**
 * <b>单功能故障守卫</b>（需求 #24）—— 一个功能出错，不让整个模组跟着炸。
 *
 * <h2>它解决什么</h2>
 * <p>改造前任何功能在自己的 tick / 渲染 / 事件路径里抛异常，都会顺着
 * malilib 或原版的事件调用栈一路冒到 {@code Minecraft.tick()} / 渲染线程的顶层，
 * 然后整局游戏崩掉（本工程已经因为这类问题崩过数次）。</p>
 *
 * <p>本类给出一个「首次执行 → 出事就隔离」的通用闸门：</p>
 * <ol>
 *   <li>功能第一次真正执行时抛异常 ⇒ 打<b>一条</b>带完整堆栈的 ERROR（说明是哪个功能、哪一步、责任方），
 *       把该功能标记为<b>故障</b>；</li>
 *   <li>此后每次调用都<b>直接跳过</b>该功能，不再执行、不再抛、也不再重复打日志；</li>
 *   <li>配置界面把该功能的配置项<b>标黄 + 禁止使用</b>（{@link #labelPrefix} /
 *       {@link #applyCommentNotice} / {@link #shouldDisableControls}），
 *       并把原因写进 tooltip。</li>
 * </ol>
 *
 * <h2>为什么不吞掉致命错误（需求 #24.3）</h2>
 * <ul>
 *   <li>{@link VirtualMachineError}（{@code OutOfMemoryError} / {@code StackOverflowError}）
 *       <b>原样往外抛</b> —— 那是 JVM 级灾难，必须立刻可见。</li>
 *   <li><b>mixin 注入失败不经过本类</b>：注入发生在类加载/字节码改写阶段
 *       （{@code MixinTransformer}），那时我们的功能代码一行都还没跑，
 *       所以 {@code defaultRequire} 找不到注入点之类的启动期致命问题
 *       <b>依然会照常响亮地炸出来</b>，不会被这里静默掉。</li>
 *   <li>启动横幅（{@link XtweakLog#startupBanner}）永远会打印，
 *       并把故障功能一条条列出来，所以「被隔离」不是「被隐藏」。</li>
 * </ul>
 *
 * <h2>怎么用</h2>
 * <pre>
 * // 方式一：包住一个动作（返回值 = 是否真的执行了）
 * if (FeatureGuard.run("浅水游泳", "进入伪游泳", () -> this.doForce(player))) { ... }
 *
 * // 方式二：包住一个取值（出事就用兜底值，且之后不再重试）
 * float value = FeatureGuard.call("掉落物形式", "取翻滚角", () -> compute(state), 0.0F);
 *
 * // 方式三：直接用配置项当功能标识（界面标黄要用这个名字）
 * FeatureGuard.run(XTweakConfigs.Features.SHALLOW_SWIMMING, "进入伪游泳", () -> ...);
 * </pre>
 *
 * <p><b>纯状态类，无任何注入面</b>：放在 {@code feature/} 包（不是 {@code mixin/}），
 * 不写任何字段到别的类上，线程安全（{@link ConcurrentHashMap}）。</p>
 */
public final class FeatureGuard
{
    /** 一条故障记录。 */
    public record Fault(String featureId, String step, String exceptionType, String message, StackTraceElement[] trace)
    {
        /** @return 给玩家看的一句话原因（tooltip / 横幅用） */
        public String describe()
        {
            String detail = (this.message == null || this.message.isBlank()) ? this.exceptionType : this.exceptionType + ": " + this.message;
            return "在「" + this.step + "」步骤抛 " + detail;
        }
    }

    /** 已经判定为故障的功能（键 = 功能标识，通常就是它的总开关配置名）。 */
    private static final Map<String, Fault> FAULTS = new ConcurrentHashMap<>();

    /** 已经提示过「正在跳过」的功能，保证「只记一条日志」。 */
    private static final Set<String> SKIP_NOTED = ConcurrentHashMap.newKeySet();

    /** 配置项 → 它所属功能的标识（按对象身份；懒建，见 {@link #ownerMap()}）。 */
    private static volatile Map<IConfigBase, String> ownerMap;

    private FeatureGuard()
    {
    }

    // ==================================================================
    // 一、执行守卫
    // ==================================================================

    /**
     * 执行一段功能代码，出过一次事之后永久跳过。
     *
     * @param featureId 功能标识（建议直接用总开关配置名，例如 {@code "shallowSwimming"}）
     * @param step      这一步在做什么（写进日志与界面提示，例如 {@code "进入伪游泳"}）
     * @param body      功能主体
     * @return 本次<b>真正执行了</b> body 并正常返回 true；该功能已故障（被跳过）返回 false
     */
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
            // OOM / StackOverflow 属于 JVM 级灾难：不隔离、不粉饰，原样上抛
            throw fatal;
        }
        catch (Throwable throwable)
        {
            markFailed(featureId, step, throwable);
            return false;
        }
    }

    /** 便捷重载：直接用配置项当功能标识（界面标黄就是按这个名字查的）。 */
    public static boolean run(IConfigBase feature, String step, Runnable body)
    {
        return run(featureIdOf(feature), step, body);
    }

    /**
     * 执行一段取值代码，出过一次事之后永久返回兜底值。
     *
     * @param fallback 故障时（以及之后每一次）返回的值
     */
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

    /**
     * 把一个功能直接判定为故障（用于「初始化阶段」就已经失败的场景，
     * 例如注册热键 / 建界面 / 读配置时出的错）。
     */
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
            // 已经记过一次：不再重复抛、不再重复打日志（需求 #24.1）
            return;
        }

        XtweakLog.error(id, step == null ? "-" : step,
                "功能首次执行时抛异常 —— 已标记为故障并禁用本功能，之后将直接跳过不再重试"
                        + "（如需恢复：修好问题后重启游戏；该功能在配置界面里显示为黄色且不可操作）",
                throwable);
    }

    /** 该功能是否已被判定为故障。 */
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

    /** @return 给玩家看的一句话原因；没故障返回 null */
    public static String getFailureReason(String featureId)
    {
        Fault fault = getFault(featureId);
        return fault == null ? null : fault.describe();
    }

    /** @return 当前所有故障（按功能标识排序，给启动横幅用） */
    public static List<Fault> faults()
    {
        List<Fault> list = new ArrayList<>(FAULTS.values());
        list.sort((a, b) -> a.featureId().compareTo(b.featureId()));
        return Collections.unmodifiableList(list);
    }

    /** 清空故障（测试 / 手动恢复用；正常运行期不会调用）。 */
    public static void clearAll()
    {
        FAULTS.clear();
        SKIP_NOTED.clear();
    }

    private static void noteSkipped(String featureId)
    {
        // 「不再重复抛」已经由调用方直接 return 保证；这里最多再留一条 DEBUG 说明「跳过了一次」
        if (XtweakLog.isDebugEnabled() && SKIP_NOTED.add(featureId))
        {
            XtweakLog.debug(featureId, "跳过", "该功能已被判定为故障，后续调用全部跳过（本条只打一次）");
        }
    }

    // ==================================================================
    // 二、配置项 ↔ 功能标识
    // ==================================================================

    /**
     * 找出某个配置项属于哪个功能。
     *
     * <p>规则：<b>顶层配置项自己就是一个功能</b>（标识 = 它的配置名，例如 {@code dropStyle}）；
     * 挂在它下面的子设置（{@link IConfigWithSettings#getSubSettings()}）递归地继承同一个标识。
     * 这样功能代码只要用总开关当标识，界面就能把「总开关 + 全部子设置」一起标黄。</p>
     */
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

        // 兜底：没登记到（例如临时构造的配置对象）就把它自己当作一个功能
        return config.getName();
    }

    public static boolean isConfigFailed(IConfigBase config)
    {
        return isFailed(featureIdOf(config));
    }

    /** 界面标题前缀：故障功能返回黄色标记，其余返回空串。 */
    public static String labelPrefix(IConfigBase config)
    {
        return isConfigFailed(config) ? "§e" : "";
    }

    public static boolean shouldDisableControls(IConfigBase config)
    {
        return isConfigFailed(config);
    }

    /** 配置界面上写在 tooltip 里的故障说明标记（用于幂等判断）。 */
    public static final String COMMENT_MARKER = "§e⚠ 该功能加载失败已禁用";

    /**
     * 往配置项的 tooltip（malilib 读的是 {@code config.getComment()}）里追加故障说明。
     *
     * <p>幂等：靠 {@link #COMMENT_MARKER} 判断是否已经追加过，
     * 因此界面反复重建也不会越加越长。</p>
     */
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
            // 只影响提示文本，出错也不能影响界面
        }
    }

    // ------------------------------------------------------------------
    // 懒建「配置项 → 功能标识」表
    // ------------------------------------------------------------------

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
                // 建表失败（例如配置类还没初始化）只影响界面标黄，不能影响游戏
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
