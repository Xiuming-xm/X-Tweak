package ink.xiuming.xtweak.requirements;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import fi.dy.masa.malilib.config.IConfigBase;
import net.fabricmc.loader.api.FabricLoader;

import ink.xiuming.xtweak.compat.MinecraftVersion;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>功能的前置条件（模组 / 版本）判定 + 配置界面标红与彩色条件块</b>。
 *
 * <h2>界面表现（对齐 Tweakermore 的口径）</h2>
 *
 * <pre>
 * 条件测试                                  ← 不满足时名字标红
 *   测试条件判断                             ← 原 comment 第一行
 *   条件：                                   ← 固定文字（原色）
 *   [版本：1.22                              ← 版本号：满足=绿，不满足=红（其余原色）
 *   模组：(X-Test1/X-Test2)]                 ← 每个模组名各自上色；组内任一存在即满足
 * </pre>
 *
 * <h2>规则</h2>
 * <ul>
 *   <li><b>模组</b>：按分组登记，<b>组内任一存在即满足</b>（所以写成 {@code X-Test1/X-Test2}）；</li>
 *   <li><b>版本</b>：用 {@link MinecraftVersion} 解析比较，不用字符串；</li>
 *   <li><b>只有版本号与模组名上色</b>，{@code 条件：}、{@code [}、{@code ]}、{@code 模组：(} 等结构文字保持原色；</li>
 *   <li><b>不满足 ⇒ 不允许启用</b>：复用 {@code ConfigAvailability}（禁用 + 强制关）；</li>
 *   <li>子项可以豁免条件（演示项：{@code 全版本兼容} / {@code 伪模组存在}）。</li>
 * </ul>
 */
public final class FeatureRequirements
{
    /** 满足 = 绿。 */
    public static final String OK_COLOR = "§a";

    /** 不满足 = 红。 */
    public static final String BAD_COLOR = "§c";

    /** 恢复原色。 */
    public static final String RESET = "§r";

    /** 一条模组需求：modId + 展示名。 */
    public record ModNeed(String modId, String displayName)
    {
    }

    /** 一个功能的完整条件。 */
    public static final class Spec
    {
        /** 模组需求分组：外层每一项是一组（组内任一即可）。 */
        public final List<List<ModNeed>> modGroups = new ArrayList<>();

        /** 版本需求（null = 不限制）。 */
        public String minVersion;
        public String versionDisplay;

        /** 版本豁免（演示：全版本兼容）。 */
        public java.util.function.BooleanSupplier versionOverride;

        /** 伪模组：给定 modId 视为"存在"（演示：伪模组存在只提供 X-Test1）。 */
        public Predicate<String> fakePresent;

        /** 原 comment（用于每次重建 tooltip 时不重复叠加）。 */
        public String baseComment;
    }

    private static final Map<String, Spec> SPECS = new LinkedHashMap<>();

    /** 被改过的配置 → 原始名字（恢复用）。 */
    private static final Map<IConfigBase, String> ORIGINAL_NAMES = new IdentityHashMap<>();

    /** 被改过的配置 → 原始 comment。 */
    private static final Map<IConfigBase, String> ORIGINAL_COMMENTS = new IdentityHashMap<>();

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

    /** 条件是否全部满足（没有登记的按满足处理）。 */
    public static boolean ok(String featureId)
    {
        Spec spec = SPECS.get(featureId);

        return spec == null || unmet(spec).isEmpty();
    }

    /** 某个模组需求此刻是否"存在"（含伪模组与真实安装）。 */
    private static boolean present(Spec spec, ModNeed need)
    {
        if (spec.fakePresent != null && spec.fakePresent.test(need.modId()))
        {
            return true;
        }

        try
        {
            return FabricLoader.getInstance().isModLoaded(need.modId());
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    /** 版本需求此刻是否满足。 */
    private static boolean versionOk(Spec spec)
    {
        if (spec.minVersion == null)
        {
            return true;
        }

        if (spec.versionOverride != null && spec.versionOverride.getAsBoolean())
        {
            return true;
        }

        MinecraftVersion version = MinecraftVersion.current();

        return version.isUnknown() == false && version.isAtLeast(spec.minVersion);
    }

    /** 不满足项清单（供禁用判定与日志使用）。 */
    public static List<String> unmet(Spec spec)
    {
        List<String> lines = new ArrayList<>();

        for (List<ModNeed> group : spec.modGroups)
        {
            if (group.isEmpty())
            {
                continue;
            }

            if (group.stream().anyMatch(need -> present(spec, need)) == false)
            {
                lines.add("模组：" + describe(group, spec, false));
            }
        }

        if (versionOk(spec) == false)
        {
            lines.add("版本：" + spec.versionDisplay);
        }

        return lines;
    }

    private static String describe(List<ModNeed> group, Spec spec, boolean colored)
    {
        StringBuilder builder = new StringBuilder();

        for (ModNeed need : group)
        {
            if (builder.length() > 0)
            {
                builder.append('/');
            }

            if (colored)
            {
                builder.append(present(spec, need) ? OK_COLOR : BAD_COLOR)
                        .append(need.displayName())
                        .append(RESET);
            }
            else
            {
                builder.append(need.displayName());
            }
        }

        return builder.toString();
    }

    /**
     * 生成条件块（带颜色、分行）。
     *
     * <pre>
     * 条件：
     * [版本：1.22
     * 模组：(X-Test1/X-Test2)]
     * </pre>
     *
     * @return 没有可显示的条件时返回空串
     */
    public static String conditionBlock(Spec spec)
    {
        List<String> parts = new ArrayList<>();

        if (spec.minVersion != null)
        {
            parts.add("版本：" + (versionOk(spec) ? OK_COLOR : BAD_COLOR)
                    + spec.versionDisplay + RESET);
        }

        for (List<ModNeed> group : spec.modGroups)
        {
            if (group.isEmpty() == false)
            {
                parts.add("模组：(" + describe(group, spec, true) + ")");
            }
        }

        if (parts.isEmpty())
        {
            return "";
        }

        StringBuilder builder = new StringBuilder("\n条件：");

        for (int i = 0; i < parts.size(); i++)
        {
            builder.append("\n");

            if (i == 0)
            {
                builder.append("[");
            }

            builder.append(parts.get(i));

            if (i == parts.size() - 1)
            {
                builder.append("]");
            }
        }

        return builder.toString();
    }

    /**
     * 刷新一行的显示：名字标红 + tooltip 追加彩色条件块（每次都从原 comment 重建，不会叠加）。
     */
    public static void refresh(IConfigBase config)
    {
        if (config == null)
        {
            return;
        }

        Spec spec = SPECS.get(config.getName());

        if (spec == null)
        {
            return;
        }

        // 第一次见到这个配置时记住原始名字与 comment。
        // 关键：记录前先剥掉我们可能加过的颜色前缀，否则第二次 refresh 会把
        // "§c名字"当成原名再存一次，反复叠加后漂移成键名（实机表现为第一行显示键名）。
        String originalName = ORIGINAL_NAMES.get(config);

        if (originalName == null)
        {
            String current = config.getTranslatedName();

            while (current != null && current.startsWith(BAD_COLOR))
            {
                current = current.substring(BAD_COLOR.length());
            }

            originalName = current == null ? config.getName() : current;
            ORIGINAL_NAMES.put(config, originalName);

            String originalComment = config.getComment();

            ORIGINAL_COMMENTS.put(config, originalComment);
            spec.baseComment = originalComment;
        }

        boolean satisfied = unmet(spec).isEmpty();

        // 名字：不满足 ⇒ 红
        // 始终用"未染色"的原名重建，避免颜色叠加或退化成键名。
        config.setTranslatedName(satisfied ? originalName : BAD_COLOR + originalName);

        // tooltip：原 comment + 条件块（始终重建，避免重复追加）
        String base = ORIGINAL_COMMENTS.getOrDefault(config,
                spec.baseComment == null ? config.getComment() : spec.baseComment);

        config.setComment(base + conditionBlock(spec));
    }

    /** 演示：登记「条件测试」的条件（需要 X-Test1 或 X-Test2，且版本 ≥ 1.22；两个子项可分别豁免）。 */
    public static void registerDemo()
    {
        try
        {
            Spec spec = declare("exampleRequirementDemo");

            List<ModNeed> group = List.of(
                    new ModNeed("xtest1", "X-Test1"),
                    new ModNeed("xtest2", "X-Test2"));

            spec.modGroups.add(group);
            spec.minVersion = "1.22";
            spec.versionDisplay = "1.22";
            spec.versionOverride = () -> XTweakConfigs.Instance.EXAMPLE_REQ_ALL_VERSIONS.getBooleanValue();

            // 「伪模组存在」只提供 X-Test1 的"存在"。
            spec.fakePresent = modId -> "xtest1".equals(modId)
                    && XTweakConfigs.Instance.EXAMPLE_REQ_FAKE_MOD.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            // 演示项失败不影响其它功能。
        }
    }

    /** 启动时注册：带条件的开关接入「不满足 ⇒ 禁用 + 强制关」。 */
    public static void install()
    {
        try
        {
            registerDemo();

            List<IConfigBase> targets = new ArrayList<>(XTweakConfigs.Features.OPTIONS);
            targets.addAll(XTweakConfigs.Instance.OPTIONS);

            for (IConfigBase config : targets)
            {
                if (config == null || SPECS.containsKey(config.getName()) == false)
                {
                    continue;
                }

                String id = config.getName();

                ink.xiuming.xtweak.options.ConfigAvailability.register(config, () -> ok(id));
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