package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import fi.dy.masa.malilib.config.IConfigBase;

/**
 * 配置项的<b>条件可见性</b> —— 让"只在某个模式下才有意义的选项"按需显示。
 *
 * <p>malilib 本身没有这个能力（`WidgetListConfigOptions` 会老老实实把 `getConfigs()`
 * 返回的每一项都画出来），所以这里做一层注册表，由 {@code XTweakConfigGui}
 * 在组装列表时跳过"当前不该显示"的项。</p>
 *
 * <p>典型用例：「掉落物形式」选<b>物理</b>时才显示翻滚速度/空中倍率，
 * 选 <b>2D</b> 时才显示"渲染侧面 / 阴影 / 3D 模型"。</p>
 *
 * <p>用 {@link IdentityHashMap}（按对象身份）而不是普通 HashMap：配置项是单例，
 * 而且 malilib 的 {@code ConfigBase#equals} 语义不适合当键。</p>
 */
public final class ConfigVisibility
{
    private static final Map<IConfigBase, BooleanSupplier> CONDITIONS = new IdentityHashMap<>();

    private ConfigVisibility()
    {
    }

    /**
     * 给某个配置项登记可见条件。
     *
     * @param config  目标配置项
     * @param visible 返回 true 时显示、false 时从界面上隐藏
     */
    public static void register(IConfigBase config, BooleanSupplier visible)
    {
        CONDITIONS.put(config, visible);
    }

    /** 该配置项当前是否应该显示（没登记过条件的恒为 true）。 */
    public static boolean isVisible(IConfigBase config)
    {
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
            // 条件求值出问题时宁可直接显示，也不要让配置界面炸掉
            return true;
        }
    }
}
