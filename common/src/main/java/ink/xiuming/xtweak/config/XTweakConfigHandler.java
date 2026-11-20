package ink.xiuming.xtweak.config;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigBoolean;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.JsonUtils;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.OptionsKeepUnknown;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedRequired;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import ink.xiuming.xtweak.plugin.PluginManager;

public class XTweakConfigHandler implements IConfigHandler
{
    private static final String EXPANDED_KEY = "expandedGroups";

    private static final String VERSION_KEY = "_configVersion";

    private static volatile XTweakConfigHandler instance;

    public XTweakConfigHandler()
    {
        instance = this;

    }

    public static void saveNow()
    {
        XTweakConfigHandler handler = instance;

        if (handler != null)
        {
            handler.save();
        }
    }

    /** 插件注册配置项后由插件内核调用；实例尚未创建时静默跳过。 */
    public static void reloadPluginOptionsNow()
    {
        XTweakConfigHandler handler = instance;

        if (handler != null)
        {
            handler.reloadPluginOptions();
        }
    }

    /**
     * 重新读取 {@code config/xtweak.json} 里 FeatureCategories 功能表的值。
     *
     * <p>malilib 的配置读取可能早于插件加载，插件注册的配置项会错过那一次读取。
     * 插件配置现在独立存放在 {@code config/xtweak/plugins/<id>/config.json}，本方法会跳过
     * 插件配置项（由插件内核在加载时负责），只重读普通功能项的旧值，不重跑版本迁移、
     * 不重打启动横幅。</p>
     */
    public void reloadPluginOptions()
    {
        FeatureGuard.run("插件配置", "重新读取", () ->
        {
            Path configDir = FileUtils.getConfigDirectoryAsPath();
            File configFile = configDir.resolve(Reference.MOD_ID + ".json").toFile();

            if (configFile.exists() == false || configFile.isFile() == false)
            {
                return;
            }

            JsonElement root = JsonUtils.parseJsonFile(configFile);

            if (root == null || root.isJsonObject() == false)
            {
                return;
            }

            this.readOptions(root.getAsJsonObject(), XTweakConfigs.Features.OPTIONS);
        });
    }

    @Override
    public void onConfigsChanged()
    {
        ConfigLiveUpdate.markChanged();
    }

    @Override
    public void load()
    {
        Path configDir = FileUtils.getConfigDirectoryAsPath();
        File configFile = configDir.resolve(Reference.MOD_ID + ".json").toFile();

        if (configFile.exists() && configFile.isFile())
        {
            JsonElement root = JsonUtils.parseJsonFile(configFile);

            if (root != null && root.isJsonObject())
            {
                JsonObject obj = root.getAsJsonObject();

                readGroup(obj, XTweakConfigs.Generic.OPTIONS, "通用");
                readGroup(obj, XTweakConfigs.HudEditing.OPTIONS, "HUD 编辑");
                readGroup(obj, XTweakConfigs.Features.OPTIONS, "功能开关");
                readGroup(obj, XTweakConfigs.Features.HIDDEN_OPTIONS, "内部状态");
                readGroup(obj, XTweakConfigs.Instance.OPTIONS, "示例");

                FeatureGuard.run("配置读取", "版本检查", () -> this.reportConfigVersion(obj));

                FeatureGuard.run("配置读取", "折叠分组状态", () -> this.readExpandedState(obj));

                FeatureGuard.run("extraClimbable", "配置迁移",
                        () -> PersonalConfig.ExtraClimbable.migrateLegacyDefaultList());
            }
        }

        ConfigLiveUpdate.install();

        FeatureGuard.run("配置分类", "自查", FeatureCategories::validate);

        logStartupBanner();

        OptionsKeepUnknown.repairAfterConfigLoaded();
    }

    private void readGroup(JsonObject obj, List<? extends IConfigBase> options, String groupName)
    {
        FeatureGuard.run("配置读取", groupName, () -> this.readOptions(obj, options));
    }

    /** 该配置项是否属于插件（主配置不写、不读；插件自己的 config.json 负责）。 */
    private static boolean isPluginOption(IConfigBase config)
    {
        try
        {
            return PluginManager.INSTANCE.isPluginOption(config);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private void logStartupBanner()
    {
        List<XtweakLog.FeatureSummary> enabled = new ArrayList<>();
        List<XtweakLog.FeatureSummary> blocked = new ArrayList<>();

        for (IConfigBase config : XTweakConfigs.Features.OPTIONS)
        {
            try
            {
                if (config instanceof ConfigBooleanHotkeyedRequired required && required.isRequirementSatisfied() == false)
                {
                    blocked.add(new XtweakLog.FeatureSummary(config.getName(), displayName(config),
                            "缺少前置模组 " + required.getMissingModsString()));
                    continue;
                }

                if (config instanceof IConfigBoolean bool && bool.getBooleanValue())
                {
                    enabled.add(new XtweakLog.FeatureSummary(config.getName(), displayName(config), ""));
                }
            }
            catch (Throwable throwable)
            {
                XtweakLog.error("启动", "横幅", "统计功能状态时读取配置项 {} 失败（已跳过该项）",
                        throwable, config.getName());
            }
        }

        List<XtweakLog.FeatureSummary> failed = new ArrayList<>();

        for (FeatureGuard.Fault fault : FeatureGuard.faults())
        {
            failed.add(new XtweakLog.FeatureSummary(fault.featureId(), fault.featureId(), fault.describe()));
        }

        XtweakLog.startupBanner(XtweakLog.modVersion(), XTweakConfigs.Features.OPTIONS.size(), enabled, blocked, failed);
    }

    private static String displayName(IConfigBase config)
    {
        try
        {
            String pretty = config.getPrettyName();

            if (pretty != null && pretty.isBlank() == false && pretty.contains("xtweak.config") == false)
            {
                return pretty;
            }
        }
        catch (Throwable ignored)
        {
        }

        return config.getName();
    }

    /**
     * 记录/对比配置版本：模组版本变化或存在未知配置项时输出日志，
     * 方便升级后确认哪些旧配置已经失效（未知配置项会被忽略，不再生效）。
     */
    private void reportConfigVersion(JsonObject obj)
    {
        final String current = XtweakLog.modVersion();
        String stored = null;

        if (obj.has(VERSION_KEY) && obj.get(VERSION_KEY).isJsonPrimitive())
        {
            try
            {
                stored = obj.get(VERSION_KEY).getAsString();
            }
            catch (Throwable ignored)
            {
            }
        }

        final Set<String> known = new HashSet<>();
        collectKnownNames(XTweakConfigs.Generic.OPTIONS, known);
        collectKnownNames(XTweakConfigs.HudEditing.OPTIONS, known);
        collectKnownNames(XTweakConfigs.Features.OPTIONS, known);
        collectKnownNames(XTweakConfigs.Features.HIDDEN_OPTIONS, known);
        collectKnownNames(XTweakConfigs.Instance.OPTIONS, known);

        final List<String> unknown = new ArrayList<>();

        for (String key : obj.keySet())
        {
            if (VERSION_KEY.equals(key) || EXPANDED_KEY.equals(key) || known.contains(key))
            {
                continue;
            }

            unknown.add(key);
        }

        unknown.sort(String::compareTo);

        final boolean versionChanged = stored != null && stored.equals(current) == false;

        if (versionChanged || unknown.isEmpty() == false)
        {
            final String sample = unknown.isEmpty() ? "无"
                    : String.join(", ", unknown.subList(0, Math.min(30, unknown.size())))
                            + (unknown.size() > 30 ? " …共 " + unknown.size() + " 项" : "");

            XtweakLog.warn("配置", "版本迁移",
                    "配置版本 {} -> {}；未知/失效配置项：{}",
                    stored == null ? "(无记录)" : stored, current, sample);
        }
        else if (stored == null)
        {
            XtweakLog.info("配置", "版本迁移", "旧配置没有版本记录，本次按 {} 读取并会在下次保存时写入", current);
        }
    }

    private static void collectKnownNames(List<? extends IConfigBase> options, Set<String> out)
    {
        for (IConfigBase config : options)
        {
            if (config == null)
            {
                continue;
            }

            out.add(config.getName());

            if (config instanceof IConfigWithSettings withSettings)
            {
                collectKnownNames(withSettings.getSubSettings(), out);
            }
        }
    }

    private void readOptions(JsonObject obj, List<? extends IConfigBase> options)
    {
        for (IConfigBase config : options)
        {
            // 插件配置项的值由插件加载流程从插件自己的 config.json 读取，这里跳过避免旧值覆盖。
            if (isPluginOption(config))
            {
                continue;
            }

            if (config instanceof ConfigBase<?> cfg)
            {
                String name = cfg.getName();
                JsonElement value = obj.get(name);

                // 旧版本键名（改名前的 xtweak.json）：新键缺失时读旧键，保存时自然写成新键。
                if (value == null)
                {
                    String legacy = LegacyConfigNames.resolve(name);

                    if (legacy.equals(name) == false)
                    {
                        value = obj.get(legacy);
                    }
                }

                if (value != null)
                {
                    cfg.setValueFromJsonElement(value);
                }
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                this.readOptions(obj, withSettings.getSubSettings());
            }
        }
    }

    private void readExpandedState(JsonObject root)
    {
        if (root.has(EXPANDED_KEY) == false || root.get(EXPANDED_KEY).isJsonObject() == false)
        {
            return;
        }

        JsonObject expanded = root.getAsJsonObject(EXPANDED_KEY);

        forEachGroup(XTweakConfigs.Generic.OPTIONS, expanded);
        forEachGroup(XTweakConfigs.HudEditing.OPTIONS, expanded);
        forEachGroup(XTweakConfigs.Features.OPTIONS, expanded);
        forEachGroup(XTweakConfigs.Instance.OPTIONS, expanded);
    }

    private void forEachGroup(List<? extends IConfigBase> options, JsonObject expanded)
    {
        for (IConfigBase config : options)
        {
            if (config instanceof IConfigWithSettings withSettings)
            {
                String name = config.getName();
                JsonElement value = expanded.get(name);

                if (value == null)
                {
                    String legacy = LegacyConfigNames.resolve(name);

                    if (legacy.equals(name) == false)
                    {
                        value = expanded.get(legacy);
                    }
                }

                if (value != null && value.isJsonPrimitive())
                {
                    withSettings.setExpanded(value.getAsBoolean());
                }

                this.forEachGroup(withSettings.getSubSettings(), expanded);
            }
        }
    }

    @Override
    public void save()
    {
        FeatureGuard.run("配置保存", "写出 xtweak.json", this::saveInternal);
    }

    private void saveInternal()
    {
        Path configDir = FileUtils.getConfigDirectoryAsPath();

        if (!java.nio.file.Files.exists(configDir))
        {
            try
            {
                java.nio.file.Files.createDirectories(configDir);
            }
            catch (Exception e)
            {
                XtweakLog.error("配置保存", "创建配置目录",
                        "无法创建配置目录 {}，本次不保存（游戏继续运行）", e, configDir.toString());
                return;
            }
        }

        File configFile = configDir.resolve(Reference.MOD_ID + ".json").toFile();
        JsonObject root = new JsonObject();
        root.addProperty(VERSION_KEY, XtweakLog.modVersion());
        writeOptions(root, XTweakConfigs.Generic.OPTIONS);
        writeOptions(root, XTweakConfigs.HudEditing.OPTIONS);
        writeOptions(root, XTweakConfigs.Features.OPTIONS);
        writeOptions(root, XTweakConfigs.Features.HIDDEN_OPTIONS);
        writeOptions(root, XTweakConfigs.Instance.OPTIONS);

        JsonObject expanded = new JsonObject();
        collectExpandedState(XTweakConfigs.Generic.OPTIONS, expanded);
        collectExpandedState(XTweakConfigs.HudEditing.OPTIONS, expanded);
        collectExpandedState(XTweakConfigs.Features.OPTIONS, expanded);
        collectExpandedState(XTweakConfigs.Instance.OPTIONS, expanded);

        if (expanded.size() > 0)
        {
            root.add(EXPANDED_KEY, expanded);
        }

        JsonUtils.writeJsonToFile(root, configFile);

        // 插件配置独立存放：主配置写完后，再按插件把各自的 config.json 写一遍。
        try
        {
            PluginManager.INSTANCE.savePluginConfigs();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("配置保存", "插件配置",
                    "保存插件独立配置失败（已忽略，不影响主配置）：{}", String.valueOf(throwable));
        }
    }

    private void writeOptions(JsonObject obj, List<? extends IConfigBase> options)
    {
        for (IConfigBase config : options)
        {
            // 插件配置不写进主配置（旧版本留下的插件键会在本次保存时自然消失）。
            if (isPluginOption(config))
            {
                continue;
            }

            if (config instanceof ConfigBase<?> cfg)
            {
                obj.add(cfg.getName(), cfg.getAsJsonElement());
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                this.writeOptions(obj, withSettings.getSubSettings());
            }
        }
    }

    private void collectExpandedState(List<? extends IConfigBase> options, JsonObject out)
    {
        for (IConfigBase config : options)
        {
            if (isPluginOption(config))
            {
                continue;
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                out.add(config.getName(), new JsonPrimitive(withSettings.isExpanded()));
                this.collectExpandedState(withSettings.getSubSettings(), out);
            }
        }
    }
}
