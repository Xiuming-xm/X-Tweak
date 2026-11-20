package ink.xiuming.xtweak.requirements;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.StringUtils;
import net.fabricmc.loader.api.FabricLoader;

import ink.xiuming.xtweak.compat.MinecraftVersion;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigUiLayout;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.util.Texts;

public final class FeatureRequirements
{
    public static final String OK_COLOR = "§a";

    public static final String BAD_COLOR = "§c";

    public static final String GRAY = "§7";

    public static final String RESET = "§r";

    /** 条件区块的起始标记；固定使用灰色，方便从旧 tooltip 中识别并重新生成。 */
    private static final String CONDITION_HEADER = "\n" + GRAY + "条件：";

    /** 旧版本写入过的无色区块，读取旧配置/旧说明时仍要能剥离。 */
    private static final String LEGACY_CONDITION_HEADER = "\n条件：";

    public record ModNeed(String modId, String displayName)
    {
    }

    /** 一个模组的最低版本要求（当前只支持“大于等于”）。 */
    public record ModVersionNeed(String modId, String displayName, String minVersion)
    {
        public String displayRequirement()
        {
            return "≥" + this.minVersion;
        }
    }

    /** 与本功能互斥的另一个 X-Tweak 功能。 */
    public record FeatureConflict(String featureId, String displayName, java.util.function.BooleanSupplier active)
    {
    }

    public record Check(String label, String display, java.util.function.BooleanSupplier test)
    {
    }

    public static final class Spec
    {
        /** 任意一组满足其中一个模组即可；组内是“或”的关系。 */
        public final List<List<ModNeed>> modGroups = new ArrayList<>();

        /** 同一功能要求全部安装的模组；显示为 [模组a, 模组b]，不再拆成多行“需求模组”。 */
        public final List<ModNeed> allRequiredMods = new ArrayList<>();

        /** 每个模组单独的最低版本要求。 */
        public final List<ModVersionNeed> modVersions = new ArrayList<>();

        /** 安装了其中任意一个模组就会与本功能冲突。 */
        public final List<ModNeed> incompatibleMods = new ArrayList<>();

        /** 另一个 X-Tweak 功能开启时与本功能冲突。 */
        public final List<FeatureConflict> incompatibleFeatures = new ArrayList<>();

        public final List<Check> checks = new ArrayList<>();

        /** 需求游戏版本（Minecraft）。 */
        public String minVersion;
        public String versionDisplay;

        public java.util.function.BooleanSupplier versionOverride;

        /** 需求系统版本（例如 Windows 10 / Java 21）；由 SystemVersion 比较。 */
        public String minSystemVersion;
        public String systemVersionDisplay;

        public java.util.function.BooleanSupplier systemVersionOverride;

        public Predicate<String> fakePresent;

    }

    private static final Map<String, Spec> SPECS = new LinkedHashMap<>();

    private static final Map<IConfigBase, String> ORIGINAL_NAMES = new IdentityHashMap<>();

    private FeatureRequirements()
    {
    }

    public static Spec declare(String featureId)
    {
        Spec spec = new Spec();
        SPECS.put(featureId, spec);

        return spec;
    }

    public static boolean ok(String featureId)
    {
        Spec spec = SPECS.get(featureId);

        return spec == null || unmet(spec).isEmpty();
    }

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

    private static boolean systemVersionOk(Spec spec)
    {
        if (spec.minSystemVersion == null)
        {
            return true;
        }

        if (spec.systemVersionOverride != null && spec.systemVersionOverride.getAsBoolean())
        {
            return true;
        }

        String required = spec.minSystemVersion.trim();

        if (required.isEmpty())
        {
            return true;
        }

        String actual;

        if (required.regionMatches(true, 0, "java", 0, 4))
        {
            actual = System.getProperty("java.version", "");
        }
        else
        {
            actual = System.getProperty("os.version", "");
        }

        if (actual.isEmpty())
        {
            return false;
        }

        MinecraftVersion currentVersion = MinecraftVersion.parse(actual);
        MinecraftVersion requiredVersion = MinecraftVersion.parse(required);

        if (currentVersion.isUnknown() || requiredVersion.isUnknown())
        {
            return actual.contains(required);
        }

        return currentVersion.isAtLeast(required);
    }

    private static String systemVersionText(Spec spec)
    {
        if (spec.systemVersionDisplay != null && spec.systemVersionDisplay.isEmpty() == false)
        {
            return spec.systemVersionDisplay;
        }

        return spec.minSystemVersion;
    }

    private static String gameVersionText(Spec spec)
    {
        if (spec.versionDisplay != null && spec.versionDisplay.isEmpty() == false)
        {
            return spec.versionDisplay;
        }

        return spec.minVersion;
    }

    private static String status(boolean ok)
    {
        return ok ? OK_COLOR : BAD_COLOR;
    }

    private static String conditionLine(String label, String body)
    {
        return GRAY + label + "：" + body;
    }

    private static boolean modVersionOk(ModVersionNeed need)
    {
        return ink.xiuming.xtweak.options.ModRequirements.isVersionAtLeast(need.modId(), need.minVersion());
    }

    private static String modVersionBody(ModVersionNeed need)
    {
        String current = ink.xiuming.xtweak.options.ModRequirements.getVersion(need.modId());

        if (current == null)
        {
            return BAD_COLOR + "未安装 " + need.displayName()
                    + "（要求 " + need.displayRequirement() + "）" + RESET;
        }

        if (modVersionOk(need))
        {
            return OK_COLOR + need.displayName() + " " + need.displayRequirement() + RESET;
        }

        return BAD_COLOR + need.displayName() + " " + need.displayRequirement()
                + "（当前 " + current + "）" + RESET;
    }

    private static String modGroupBody(Spec spec, List<ModNeed> group)
    {
        StringBuilder builder = new StringBuilder();

        for (ModNeed need : group)
        {
            if (builder.length() > 0)
            {
                builder.append(GRAY).append(" / ").append(RESET);
            }

            builder.append(status(present(spec, need)))
                    .append(need.displayName())
                    .append(RESET);
        }

        return builder.toString();
    }

    private static String allRequiredModsText(Spec spec)
    {
        List<String> names = new ArrayList<>();

        for (ModNeed need : spec.allRequiredMods)
        {
            names.add(need.displayName());
        }

        return "[" + String.join(",", names) + "]";
    }

    private static String allRequiredModsBody(Spec spec)
    {
        StringBuilder builder = new StringBuilder(GRAY + "[" + RESET);

        for (int i = 0; i < spec.allRequiredMods.size(); i++)
        {
            if (i > 0)
            {
                builder.append(GRAY).append(",").append(RESET);
            }

            ModNeed need = spec.allRequiredMods.get(i);
            builder.append(status(present(spec, need)))
                    .append(need.displayName())
                    .append(RESET);
        }

        return builder.append(GRAY).append("]").append(RESET).toString();
    }

    private static List<String> activeFeatureConflicts(Spec spec)
    {
        List<String> names = new ArrayList<>();

        for (FeatureConflict conflict : spec.incompatibleFeatures)
        {
            try
            {
                if (conflict.active() != null && conflict.active().getAsBoolean())
                {
                    names.add(conflict.displayName());
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        return names;
    }

    public static List<String> unmet(Spec spec)
    {
        List<String> lines = new ArrayList<>();

        if (versionOk(spec) == false)
        {
            lines.add("需求游戏版本：" + gameVersionText(spec));
        }

        if (systemVersionOk(spec) == false)
        {
            lines.add("需求系统版本：" + systemVersionText(spec));
        }

        for (ModVersionNeed need : spec.modVersions)
        {
            if (modVersionOk(need) == false)
            {
                lines.add("需求模组版本：" + need.displayName() + " " + need.displayRequirement());
            }
        }

        for (ModNeed need : spec.allRequiredMods)
        {
            if (present(spec, need) == false)
            {
                lines.add("需求模组：" + allRequiredModsText(spec));
                break;
            }
        }

        for (List<ModNeed> group : spec.modGroups)
        {
            if (group.isEmpty())
            {
                continue;
            }

            if (group.stream().anyMatch(need -> present(spec, need)) == false)
            {
                lines.add("需求模组：" + describe(group, spec, false));
            }
        }

        String[] incompatibleIds = spec.incompatibleMods.stream()
                .map(ModNeed::modId)
                .toArray(String[]::new);

        if (incompatibleIds.length > 0 && ink.xiuming.xtweak.options.ModRequirements.areAnyLoaded(incompatibleIds))
        {
            lines.add("不兼容模组：" + String.join("、",
                    ink.xiuming.xtweak.options.ModRequirements.getLoadedMods(incompatibleIds)));
        }

        List<String> conflicts = activeFeatureConflicts(spec);

        if (conflicts.isEmpty() == false)
        {
            lines.add("不兼容功能：" + String.join("、", conflicts));
        }

        for (Check check : spec.checks)
        {
            if (satisfied(check) == false)
            {
                lines.add(check.label() + "：" + check.display());
            }
        }

        return lines;
    }

    private static boolean satisfied(Check check)
    {
        try
        {
            return check.test().getAsBoolean();
        }
        catch (Throwable ignored)
        {
            return false;
        }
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
     * 生成追加在 tooltip 末尾的条件区块。
     *
     * <p>条件本身按“需求游戏版本、需求系统版本、需求模组版本、需求模组、
     * 不兼容模组、不兼容功能”的顺序逐行追加；标签和分隔符统一灰色，
     * 满足要求显示绿色，不满足显示红色。</p>
     */
    public static String conditionBlock(Spec spec)
    {
        if (spec == null)
        {
            return "";
        }

        List<String> parts = new ArrayList<>();

        if (spec.minVersion != null)
        {
            parts.add(conditionLine("需求游戏版本",
                    status(versionOk(spec)) + gameVersionText(spec) + RESET));
        }

        if (spec.minSystemVersion != null)
        {
            parts.add(conditionLine("需求系统版本",
                    status(systemVersionOk(spec)) + systemVersionText(spec) + RESET));
        }

        for (ModVersionNeed need : spec.modVersions)
        {
            parts.add(conditionLine("需求模组版本", modVersionBody(need)));
        }

        if (spec.allRequiredMods.isEmpty() == false)
        {
            parts.add(conditionLine("需求模组", allRequiredModsBody(spec)));
        }

        for (List<ModNeed> group : spec.modGroups)
        {
            if (group.isEmpty() == false)
            {
                parts.add(conditionLine("需求模组", modGroupBody(spec, group)));
            }
        }

        if (spec.incompatibleMods.isEmpty() == false)
        {
            StringBuilder ids = new StringBuilder();
            StringBuilder names = new StringBuilder();

            for (ModNeed need : spec.incompatibleMods)
            {
                if (ids.length() > 0)
                {
                    ids.append(',');
                    names.append('、');
                }

                ids.append(need.modId());
                names.append(need.displayName());
            }

            List<String> loaded = ink.xiuming.xtweak.options.ModRequirements
                    .getLoadedMods(ids.toString().split(","));
            String body = loaded.isEmpty()
                    ? OK_COLOR + "无" + RESET
                    : BAD_COLOR + "已安装 " + String.join("、", loaded) + RESET;

            parts.add(conditionLine("不兼容模组", body));
        }

        if (spec.incompatibleFeatures.isEmpty() == false)
        {
            List<String> conflicts = activeFeatureConflicts(spec);
            String body = conflicts.isEmpty()
                    ? OK_COLOR + "无" + RESET
                    : BAD_COLOR + "已开启 " + String.join("、", conflicts) + RESET;

            parts.add(conditionLine("不兼容功能", body));
        }

        for (Check check : spec.checks)
        {
            parts.add(conditionLine(check.label(),
                    status(satisfied(check)) + check.display() + RESET));
        }

        if (parts.isEmpty())
        {
            return "";
        }

        StringBuilder builder = new StringBuilder(CONDITION_HEADER);

        for (String part : parts)
        {
            builder.append("\n").append(part);
        }

        return builder.toString();
    }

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

        String customName = ConfigUiLayout.customName(config);

        if (customName != null)
        {
            // 自定义显示名已经由 ConfigIndent 连同缩进/隐藏灰色一起写入，这里不要覆盖。
            return;
        }

        if (ConfigUiLayout.isHidden(config))
        {
            // 隐藏项打开“显示隐藏选项”时由 ConfigIndent 写成灰色，这里不要覆盖。
            return;
        }

        String originalName = ORIGINAL_NAMES.get(config);

        if (originalName == null)
        {
            String current = config.getTranslatedName();

            while (current != null && current.startsWith(BAD_COLOR))
            {
                current = current.substring(BAD_COLOR.length());
            }

            if (config instanceof ConfigBase<?> base)
            {
                current = ink.xiuming.xtweak.options.ConfigNames.resolveBaseName(base);
            }

            if (current == null || current.startsWith("xtweak."))
            {
                return;
            }

            originalName = current;
            ORIGINAL_NAMES.put(config, originalName);
        }

        boolean satisfied = unmet(spec).isEmpty();
        String testPrefix = ink.xiuming.xtweak.options.TestProjects.labelPrefix(config);

        // ConfigIndent 已经把「缩进空格 + 颜色前缀 + 名字」写进 translatedName；
        // 本方法在控件创建时还会再设置一次标题，这里只替换颜色前缀，必须保留缩进，
        // 否则像「潜影盒内取物」这种既有需求条件、又是 GLOBAL_SUPPLY 子项的配置会顶格显示。
        String decorated = config.getTranslatedName();

        if (decorated == null || decorated.isEmpty())
        {
            decorated = originalName;
        }

        int indentEnd = 0;

        while (indentEnd < decorated.length() && decorated.charAt(indentEnd) == ' ')
        {
            indentEnd++;
        }

        String indent = decorated.substring(0, indentEnd);
        String text = decorated.substring(indentEnd);

        while (text.startsWith(BAD_COLOR))
        {
            text = text.substring(BAD_COLOR.length());
        }

        if (testPrefix.isEmpty() == false)
        {
            while (text.startsWith(testPrefix))
            {
                text = text.substring(testPrefix.length());
            }
        }

        if (text.isEmpty())
        {
            text = originalName;
        }

        config.setTranslatedName(indent + (satisfied ? testPrefix : BAD_COLOR) + text);
    }

    public static String originalHoverInfo(IConfigBase config)
    {
        return hoverInfo(config, false);
    }

    public static String hoverInfo(IConfigBase config)
    {
        return hoverInfo(config, true);
    }

    private static int conditionIndex(String text)
    {
        if (text == null)
        {
            return -1;
        }

        int index = text.indexOf(CONDITION_HEADER);

        if (index < 0)
        {
            index = text.indexOf(LEGACY_CONDITION_HEADER);
        }

        return index;
    }

    private static String hoverInfo(IConfigBase config, boolean useCustom)
    {
        if (config == null)
        {
            return null;
        }

        String base;
        String existingBlock = null;
        String raw = commentOf(config);
        int blockIndex = conditionIndex(raw);

        if (blockIndex >= 0)
        {
            existingBlock = raw.substring(blockIndex);
            raw = raw.substring(0, blockIndex);
        }

        String custom = useCustom ? ConfigUiLayout.customTooltip(config) : null;

        if (custom != null && custom.isEmpty() == false)
        {
            base = custom.replace("\\n", "\n");
        }
        else
        {
            base = cleanComment(raw, config);
        }

        Spec spec = SPECS.get(config.getName());
        String block = spec == null ? existingBlock : conditionBlock(spec);

        if (spec != null && (block == null || block.isEmpty()))
        {
            block = existingBlock;
        }

        if (block == null || block.isEmpty())
        {
            return base;
        }

        if (base == null || base.isEmpty())
        {
            // 条件区块以换行开始；没有正文时去掉开头换行，避免 tooltip 顶部空一行
            return block.startsWith("\n") ? block.substring(1) : block;
        }

        return base + block;
    }

    private static String stripConditionBlock(String comment)
    {
        if (comment == null)
        {
            return null;
        }

        int index = conditionIndex(comment);

        if (index < 0)
        {
            return comment;
        }

        String head = comment.substring(0, index);

        return head.isEmpty() ? null : head;
    }

    private static String cleanComment(String comment, IConfigBase config)
    {
        if (comment == null || comment.isEmpty())
        {
            return null;
        }

        if (looksLikeKey(comment) == false)
        {
            return comment;
        }

        String retried = Texts.tr(comment, "");

        if (retried != null && retried.isEmpty() == false && looksLikeKey(retried) == false)
        {
            return retried;
        }

        XtweakLog.onStateChange("tooltip-key-" + config.getName(), "前置条件", "tooltip",
                comment, "配置 {} 的说明取不到翻译（键 {}，I18n.exists={}），已退回显示名字",
                config.getName(), comment, Boolean.valueOf(Texts.exists(comment)));

        try
        {
            return config.getPrettyName();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static boolean looksLikeKey(String text)
    {
        if (text == null || text.startsWith("xtweak.") == false)
        {
            return false;
        }

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (c == '.' || c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9'))
            {
                continue;
            }

            return false;
        }

        return true;
    }

    public static String hoverInfo(fi.dy.masa.malilib.gui.interfaces.IConfigGui host, IConfigBase config)
    {
        if (config == null)
        {
            return null;
        }

        if (host != null)
        {
            try
            {
                String info = hoverInfo(host.getHoverInfoProvider(), config);

                if (info != null)
                {
                    return info;
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        return hoverInfo(config);
    }

    public static String hoverInfo(fi.dy.masa.malilib.gui.interfaces.IConfigInfoProvider provider, IConfigBase config)
    {
        if (config == null)
        {
            return null;
        }

        if (provider != null)
        {
            try
            {
                String info = provider.getHoverInfo(config);

                if (info != null)
                {
                    return info;
                }
            }
            catch (Throwable ignored)
            {
            }
        }

        return hoverInfo(config);
    }

    private static String commentOf(IConfigBase config)
    {
        try
        {
            return config.getComment();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    /** 必装模组：每个模组都必须存在，所以每个单独成一组（组间是“与”的关系）。 */
    public static String modConditionBlock(String... modIds)
    {
        if (modIds == null || modIds.length == 0)
        {
            return "";
        }

        Spec spec = new Spec();

        for (String modId : modIds)
        {
            spec.allRequiredMods.add(
                    new ModNeed(modId, ink.xiuming.xtweak.options.ModRequirements.getDisplayName(modId)));
        }

        return conditionBlock(spec);
    }

    /** 冲突模组提示：安装了任意一个就不再推荐/自动禁用本功能。 */
    public static String conflictBlock(String... modIds)
    {
        if (modIds == null || modIds.length == 0)
        {
            return "";
        }

        Spec spec = new Spec();

        for (String modId : modIds)
        {
            spec.incompatibleMods.add(
                    new ModNeed(modId, ink.xiuming.xtweak.options.ModRequirements.getDisplayName(modId)));
        }

        return conditionBlock(spec);
    }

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
            spec.minSystemVersion = "10.0";
            spec.systemVersionDisplay = "Windows 10+ / 当前系统";
            spec.modVersions.add(new ModVersionNeed("xtest1", "X-Test1", "1.0"));
            spec.incompatibleMods.add(new ModNeed("sodium", "Sodium"));
            spec.incompatibleFeatures.add(new FeatureConflict(
                    "exampleRequirementDemo", "示例互斥功能", () -> Boolean.FALSE));

        }
        catch (Throwable ignored)
        {
        }
    }

    /** 全局取物/联动功能的 tooltip 条件。 */
    public static void registerSupply()
    {
        try
        {
            Spec shulker = declare("shulkerExtract");
            shulker.minVersion = "1.21.11";
            shulker.versionDisplay = "1.21.11";
            shulker.modGroups.add(List.of(
                    new ModNeed("quickshulker", "快捷潜影盒 QuickShulker")));

            Spec lpctools = declare("lpctoolsQuickShulker");
            lpctools.minVersion = "1.21.11";
            lpctools.versionDisplay = "1.21.11";
            lpctools.allRequiredMods.add(new ModNeed("lpctools", "LPCTools"));
            lpctools.allRequiredMods.add(
                    new ModNeed("quickshulker", "快捷潜影盒 QuickShulker"));
            lpctools.modVersions.add(new ModVersionNeed("lpctools", "LPCTools", "0.5.4"));
        }
        catch (Throwable ignored)
        {
        }
    }

    /**
     * 给单个配置项挂上条件：注册可用性 / 强制关闭动作，并刷新名称颜色与 Tooltip。
     *
     * <p>内置功能由 {@link #install()} 统一调用；插件注册配置项后由插件内核单独调用。</p>
     *
     * @param config 已经声明过条件（SPECS 里有同名 Spec）的配置项；没有声明时直接返回
     */
    public static void attach(IConfigBase config)
    {
        if (config == null)
        {
            return;
        }

        final String id = config.getName();

        if (SPECS.containsKey(id) == false)
        {
            return;
        }

        try
        {
            ink.xiuming.xtweak.options.ConfigAvailability.register(config, () -> ok(id));
            ink.xiuming.xtweak.options.ConfigAvailability.registerLock(config, () ->
            {
                if (config instanceof fi.dy.masa.malilib.config.options.ConfigBoolean bool
                        && bool.getBooleanValue())
                {
                    bool.setBooleanValue(false);
                    ink.xiuming.xtweak.options.ConfigLiveUpdate.markPassiveChanged();
                }
            });
        }
        catch (Throwable ignored)
        {
            return;
        }

        if (canRefreshTooltipNow())
        {
            try
            {
                refresh(config);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    /**
     * 客户端启动早期（世界尚未加载）配置可能还没读入，
     * 此时 refresh 会顺带提前建立 ConfigUiLayout，把已保存的隐藏项 / 顺序丢掉；
     * 配置界面创建控件时还会再调用一次 refresh，所以这里先跳过是安全的。
     */
    private static boolean canRefreshTooltipNow()
    {
        try
        {
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

            return minecraft != null && minecraft.level != null;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static void install()
    {
        try
        {
            registerDemo();
            registerSupply();

            List<IConfigBase> targets = new ArrayList<>(XTweakConfigs.Features.OPTIONS);

            for (IConfigBase config : targets)
            {
                attach(config);
            }
        }
        catch (Throwable ignored)
        {
        }
    }
}