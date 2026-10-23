package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.options.TestProjects;

/**
 * 子设置标题的缩进 + 故障功能的黄色前缀 —— 对应常见的“三级列表”效果。
 *
 * <p>常见的做法（1.21.11 分支，代码对照）：</p>
 *
 * <pre>
 * // ILPCConfig.java
 * default void refreshName(){
 *     setTranslatedName(getAlignedNameTranslation());
 *     ...
 * }
 * default String getAlignedNameTranslation(){
 *     return " ".repeat(indentSpaces.getAsInt() * getAlignLevel()) + getNameTranslation();
 * }
 *
 * // generic/GenericConfigs.java
 * public static final IntegerConfig indentSpaces = addIntegerConfig("indentSpaces", 4, 0, 20);
 * </pre>
 *
 * <p>也就是说：<b>缩进不是靠布局偏移，而是在显示名前面拼空格</b>，
 * 每级 {@code indentSpaces} 个（默认 4），层级由 {@code getAlignLevel()} 决定。
 * 我们这里同样是“改显示名”，区别只是 malilib 的配置对象没法重写
 * {@code getTranslatedName()}，所以由本类在构建列表时把缩进写进
 * {@code translatedName}（本工程的做法：在构建列表时把缩进拼进显示名）。</p>
 *
 * <p>本方法是幂等的：每次都从语言键重新取原文再拼缩进/前缀，
 * 因此不会因为重复构建列表而越缩越多、也不会把 {@code §e} 叠成两层。</p>
 *
 * <p><b>黄色前缀（需求 #24.2）</b>：功能被 {@link FeatureGuard} 判定为故障时，
 * 在标题前面加 {@code §e}（malilib 的 {@code WidgetConfigOption.addConfigOption()}
 * 把 {@code getConfigGuiDisplayName()} 直接交给 {@code addLabel(...)}，
 * 原版字体渲染器会解析格式码），与 {@code ConfigBooleanHotkeyedRequired}
 * 的红色前缀 {@code §c} 是同一套机制。故障时为了拿到“解析好的原文”，
 * 层级 0 也要主动解析一次语言键（正常项保持原来的“留键给 malilib 解析”行为）。</p>
 *
 * <p><b>蓝色前缀（测试项目）</b>：功能属于 {@link TestProjects}（尚未完成 / 已知有问题）
 * 且「显示测试项目」打开时，加 {@code §9}。两者同时成立时<b>黄色优先</b>：
 * 「坏了」比「它是测试项目」更该先被看到。</p>
 */
public final class ConfigIndent
{
    /** 每级缩进的空格数，对应常见的 indentSpaces 默认值 4 */
    public static final int SPACES_PER_LEVEL = 4;

    private ConfigIndent()
    {
    }

    public static void applyIndent(IConfigBase config, int level)
    {
        // 故障标黄优先 —— 「这个功能坏了」比「这是测试项目」更该先被看到
        String faultPrefix = FeatureGuard.labelPrefix(config);
        String prefix = faultPrefix.isEmpty() ? TestProjects.labelPrefix(config) : faultPrefix;

        // 普通项 + 顶层：保持原行为（translatedName 仍是语言键，由 malilib 自己解析）
        if (level <= 0 && prefix.isEmpty())
        {
            return;
        }

        if (!(config instanceof ConfigBase<?> configBase))
        {
            return;
        }

        // apply(...) 之后 translatedName 就是语言键 <prefix>.name.<配置名>，
        // 这里重新解析成当前语言的文本，再按层级拼空格、按故障/测试项目状态拼前缀。
        String key = XTweakConfigs.PREFIX + ".name." + configBase.getCleanName();
        String text = StringUtils.getTranslatedOrFallback(key, configBase.getName());
        String spaces = level > 0 ? " ".repeat(SPACES_PER_LEVEL * level) : "";

        configBase.setTranslatedName(spaces + prefix + text);
    }
}
