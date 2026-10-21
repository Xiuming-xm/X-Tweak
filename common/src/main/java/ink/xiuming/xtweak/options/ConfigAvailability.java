package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import fi.dy.masa.malilib.config.IConfigBase;

/**
 * 配置项的<b>条件可用性</b>（需求 #5）—— 让某个配置项在「条件不满足时」表现为
 * <b>不可用 / 不可编辑</b>，而不是从界面上消失。
 *
 * <p>与 {@link ConfigVisibility} 是<b>兄弟关系、互不干扰</b>：</p>
 * <ul>
 *   <li>{@link ConfigVisibility} 决定「这一行<b>在不在</b>」（不满足就整行不显示）；</li>
 *   <li>本类决定「这一行<b>能不能动</b>」（不满足时整行照常显示，但控件全部禁用；
 *       有登记锁定动作的还会把值收敛回锁定值，保证「显示出来的就是真正生效的值」）。</li>
 * </ul>
 *
 * <p>典型用例：步高增强的「步高（格）」—— 不开启子设置里的「作弊模式」时，
 * 步高被强制锁定在 1.0，界面上这一行应该是灰的、点不动、也改不了
 * （见 {@code PersonalConfig.StepHeight} 的注册）。</p>
 *
 * <p><b>怎么被用</b>：{@code gui.XTweakWidgetConfigOption} 在建每一行时问一次
 * {@link #isDisabled(IConfigBase)}，为 true 就吞掉这一行的鼠标 / 键盘输入、
 * 并禁用行内按钮（开关、重置、滑块 / 文本框切换……），只保留左侧的折叠箭头；
 * {@code gui.XTweakConfigGui} 的结构指纹里也带上这个状态，
 * 所以「条件满足 / 不满足」一变，配置界面会在下一次客户端 tick 自动重建那一行
 * （复用「配置实时生效」那条通道），不需要用户重开界面。</p>
 *
 * <p><b>为什么要 {@link #registerLock} 这个「锁定动作」</b>：只置灰不改值的话，
 * 界面上显示的仍是配置里存着的旧值（例如上次作弊档留下的 5.0），
 * 与「实际生效值」不一致。登记一个幂等的收敛动作后，界面建这一行之前会先跑它，
 * 于是显示值恒等于锁定值（1.0）。这个动作只在「建行」时执行，不参与条件求值，
 * 所以指纹计算那条只读路径不会被写入副作用污染。</p>
 *
 * <p>用 {@link IdentityHashMap}（按对象身份）而不是普通 {@code HashMap}：
 * 配置项是单例，而且 malilib 的 {@code ConfigBase#equals} 语义不适合当键 ——
 * 与 {@link ConfigVisibility} 同一套理由。注册发生在配置类的静态初始化里，
 * 读取发生在客户端线程，两边都不加锁（与 {@link ConfigVisibility} 一致）。</p>
 */
public final class ConfigAvailability
{
    /** 配置项 → 「当前可用吗」的条件。 */
    private static final Map<IConfigBase, BooleanSupplier> CONDITIONS = new IdentityHashMap<>();

    /** 配置项 → 不可用时把值收敛回锁定值的动作（可选）。 */
    private static final Map<IConfigBase, Runnable> LOCK_ACTIONS = new IdentityHashMap<>();

    private ConfigAvailability()
    {
    }

    /**
     * 给某个配置项登记「可用条件」。
     *
     * @param config    目标配置项
     * @param available 返回 true 时可以调整；返回 false 时界面上置灰不可编辑
     */
    public static void register(IConfigBase config, BooleanSupplier available)
    {
        CONDITIONS.put(config, available);
    }

    /**
     * 给某个配置项登记「锁定动作」—— 该项不可用时把配置里的值收敛回锁定值。
     *
     * <p>动作必须是<b>幂等</b>且<b>无副作用</b>的（除了写回那一个配置项），
     * 因为它会在每次界面建这一行时被执行一次。没登记过锁定动作的项只置灰、不改值。</p>
     */
    public static void registerLock(IConfigBase config, Runnable lockAction)
    {
        LOCK_ACTIONS.put(config, lockAction);
    }

    /** 该配置项当前是否可用（没登记过条件的恒为 true）。 */
    public static boolean isAvailable(IConfigBase config)
    {
        if (config == null)
        {
            return true;
        }

        BooleanSupplier condition = CONDITIONS.get(config);

        if (condition == null)
        {
            return true;
        }

        try
        {
            return condition.getAsBoolean();
        }
        catch (Throwable ignored)
        {
            // 条件求值出问题时按「可用」处理：宁可能调，也不要让配置界面炸掉或整行变灰
            return true;
        }
    }

    /** 该配置项当前是否应该置灰（{@link #isAvailable} 的取反，方便调用方读）。 */
    public static boolean isDisabled(IConfigBase config)
    {
        return isAvailable(config) == false;
    }

    /**
     * 若该项当前不可用，就执行它的锁定动作（把值收敛回锁定值）。
     *
     * <p>由界面在「建这一行之前」调用，因此这里<b>只会</b>在已经要显示这一行的时候跑；
     * 没有登记锁定动作、或该项当前可用时什么都不做。</p>
     */
    public static void enforceLock(IConfigBase config)
    {
        if (config == null || isDisabled(config) == false)
        {
            return;
        }

        Runnable lockAction = LOCK_ACTIONS.get(config);

        if (lockAction == null)
        {
            return;
        }

        try
        {
            lockAction.run();
        }
        catch (Throwable ignored)
        {
            // 收敛失败最多是「显示值与生效值不一致」，不能让界面炸掉
        }
    }
}
