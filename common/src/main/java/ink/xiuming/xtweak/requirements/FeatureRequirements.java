package ink.xiuming.xtweak.requirements;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import fi.dy.masa.malilib.config.IConfigBase;
import net.fabricmc.loader.api.FabricLoader;

import ink.xiuming.xtweak.compat.MinecraftVersion;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>功能的前置条件（模组 / 版本）判定 + 配置界面标红</b>。
 *
 * <h2>要解决什么</h2>
 *
 * <p>移植/整合包里，功能可能因为<b>前置模组没装</b>或<b>当前版本不兼容</b>而不可用。
 * 静默失效最坏：玩家以为开着，其实没作用。所以这里统一做三件事：</p>
 *
 * <ol>
 *   <li><b>不允许启用</b>：条件不满足时，开关被禁用并强制为"关"（复用 {@code ConfigAvailability}）；</li>
 *   <li><b>标红</b>：配置界面的名字变成红色（{@code §c}），一眼看出"这项现在用不了"；</li>
 *   <li><b>Tooltip 写明原因</b>：列出需要哪些模组（<b>任一个</b>即可的写成"X 或 Y"）、
 *       已满足的项打 ✓、不满足的项打 ✗；版本不兼容时写明兼容的版本。</li>
 * </ol>
 *
 * <h2>口径</h2>
 *
 * <ul>
 *   <li>模组需求按<b>分组</b>组织：同一组内任一存在即满足（2 选 1），组与组之间<b>都要</b>满足；</li>
 *   <li>版本需求用 {@link MinecraftVersion} 比较，不用字符串；</li>
 *   <li>所有判定都是"读一次算一次"，不缓存；只在配置界面刷新时调用，热路径不碰。</li>
 * </ul>
 */
public final class FeatureRequirements
{
    /** 一条模组需求：modId + 展示名。 */
    public record ModNeed(String modId, String displayName)
    {
        public boolean present()
        {
            try
            {
                return FabricLoader.getInstance().isModLoaded(this.modId);
            }
            catch (Throwable ignored)
            {
                return false;
            }
        }
    }

    /** 一个功能的完整条件。 */
    public static final class Spec
    {
        /** 模组需求分组：外层每一项是一组（组内任一即可）；空 = 无模组需求。 */
        public final List<List<ModNeed>> modGroups = new ArrayList<>();

        /** 版本区间（null = 不限制）。 */
        public String minVersion;
        public String maxExclusive;
        public String versionDisplay;

        /** 模组需求豁免（演示：伪模组存在）。 */
        public java.util.function.BooleanSupplier modOverride;

        /** 版本需求豁免（演示：全版本兼容）。 */
        public java.util.function.BooleanSupplier versionOverride;

        /** 额外条件（子项开关等），为空串时忽略。 */
        public java.util.function.BooleanSupplier extra;

        /** 额外条件不满足时的说明。 */
        public String extraNote;
    }

    private static final Map<String, Spec> SPECS = new LinkedHashMap<>();

    /** 被标红过的配置 → 原始名字（用于恢复）。 */
    private static final Map<IConfigBase, String> RED_MARKED = new java.util.IdentityHashMap<>();

    private FeatureRequirements()
    {
    }

    /** 登记一个功能的条件。 */
    public static Spec declare(String featureId)
    {
        Spec spec = new Spec();
        SPECS.put(featureId, spec);

        return spec;
    }

    /** 条件是否全部满足。 */
    public static boolean ok(String featureId)
    {
        Spec spec = SPECS.get(featureId);

        return spec == null || missingLines(spec).isEmpty();
    }

    /**
     * 生成"不满足项"的说明行（全部满足时返回空表）。
     *
     * <p>格式：{@code 需求：X-Test（未安装）}、{@code 兼容版本：1.22}。</p>
     */
    public static List<String> missingLines(Spec spec)
    {
        List<String> lines = new ArrayList<>();

        for (List<ModNeed> group : spec.modGroups)
        {
            if (group.isEmpty())
            {
                continue;
            }

            boolean any = (spec.modOverride != null && spec.modOverride.getAsBoolean())
                    || group.stream().anyMatch(ModNeed::present);

            if (any == false)
            {
                lines.add("需求：" + describe(group) + "（未安装）");
            }
        }

        if (spec.minVersion != null
                && (spec.versionOverride == null || spec.versionOverride.getAsBoolean() == false))
        {
            MinecraftVersion version = MinecraftVersion.current();

            if (version.isUnknown() == false && version.isAtLeast(spec.minVersion) == false)
            {
                lines.add("兼容版本：" + spec.versionDisplay);
            }
        }

        if (spec.extra != null && spec.extra.getAsBoolean() == false)
        {
            lines.add(spec.extraNote == null ? "条件不满足" : spec.extraNote);
        }

        return lines;
    }

    /** 把一组模组需求写成「X 或 Y」。 */
    private static String describe(List<ModNeed> group)
    {
        StringBuilder builder = new StringBuilder();

        for (ModNeed need : group)
        {
            if (builder.length() > 0)
            {
                builder.append(" 或 ");
            }

            builder.append(need.displayName());
        }

        return builder.toString();
    }

    /**
     * 刷新一个配置行的显示状态：条件不满足 ⇒ 名字标红 + 追加说明；满足 ⇒ 恢复原样。
     *
     * <p>由 {@code XTweakWidgetConfigOption.addConfigOption} 在画每一行之前调用。</p>
     */
    public static void refresh(IConfigBase config)
    {
        if (config == null)
        {
            return;
        }

        Spec spec = SPECS.get(config.getName());
        String original = RED_MARKED.get(config);

        if (spec == null || missingLines(spec).isEmpty())
        {
            if (original != null)
            {
                config.setTranslatedName(original);
                RED_MARKED.remove(config);
            }

            return;
        }

        if (original == null)
        {
            original = config.getTranslatedName();
            RED_MARKED.put(config, original);
        }

        // 标红（保留原始名字，条件恢复时还原）。
        config.setTranslatedName("§c" + original);

        // 说明写进 tooltip（只在还没有写过时追加，避免重复）。
        String notice = "§c✗ " + String.join("\n§c✗ ", missingLines(spec));

        if (config.getComment().contains(notice) == false)
        {
            config.setComment(config.getComment() + "\n" + notice);
        }
    }

    /** 演示：登记「无用」开关的条件（需要 X-Test 模组 + 版本 1.22，两个子项可分别豁免）。 */
    public static void registerDemo()
    {
        try
        {
            Spec spec = declare("exampleRequirementDemo");
            spec.modGroups.add(List.of(new ModNeed("xtest", "X-Test")));
            spec.minVersion = "1.22";
            spec.versionDisplay = "1.22";
            spec.modOverride = () -> XTweakConfigs.Instance.EXAMPLE_REQ_FAKE_MOD.getBooleanValue();
            spec.versionOverride = () -> XTweakConfigs.Instance.EXAMPLE_REQ_ALL_VERSIONS.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            // 演示项失败不影响其它功能。
        }
    }

    /** 启动时注册：为带条件的配置接入「不满足则禁用 + 强制关」。 */
    public static void install()
    {
        try
        {
            registerDemo();

            java.util.List<IConfigBase> installTargets = new java.util.ArrayList<>(XTweakConfigs.Features.OPTIONS);
            installTargets.addAll(XTweakConfigs.Instance.OPTIONS);

            for (IConfigBase config : installTargets)
            {
                if (config == null || SPECS.containsKey(config.getName()) == false)
                {
                    continue;
                }

                String name = config.getName();

                ink.xiuming.xtweak.options.ConfigAvailability.register(config, () -> ok(name));
                ink.xiuming.xtweak.options.ConfigAvailability.registerLock(config, () ->
                {
                    if (config instanceof fi.dy.masa.malilib.config.options.ConfigBoolean bool)
                    {
                        bool.setBooleanValue(false);
                    }
                });
            }
        }
        catch (Throwable ignored)
        {
            // 条件系统绝不能影响启动。
        }
    }
}