package ink.xiuming.xtweak.config;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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

public class XTweakConfigHandler implements IConfigHandler
{
    /** 折叠分组的展开状态单独存一个对象，避免污染配置项本身的 JSON */
    private static final String EXPANDED_KEY = "expandedGroups";

    /**
     * 当前注册的处理器实例 —— 给「点了就要立刻写盘」的界面动作用
     * （例如配置项收藏夹的 ★ 按钮）。
     *
     * <p>malilib 的 {@code ConfigManager.onConfigsChanged()} 只派发
     * {@link #onConfigsChanged()}、<b>不会</b>写文件；正常落盘发生在游戏退出时。
     * 收藏这种「点一下就该记住」的状态不能等退出，所以这里留一个静态入口。</p>
     */
    private static volatile XTweakConfigHandler instance;

    public XTweakConfigHandler()
    {
        instance = this;

        // 注意：这里**不**做「配置实时生效」的安装。
        //
        // 安装会遍历 XTweakConfigs 的四个列表，从而提前初始化 XTweakConfigs$Features
        // 与一整串 PersonalConfig$* 静态字段（其中 PersonalConfig.ExtraClimbable 的默认值
        // 会遍历 BuiltInRegistries.BLOCK）。本处理器是在 Fabric 客户端入口点被构造的，
        // 那个时刻比 malilib 的 loadAllConfigs()（Minecraft 构造期）更早，
        // 为了不引入新的「启动期类加载顺序」依赖链，安装放到 load() 末尾，
        // 与改造前 load() 里本来就访问这四个列表的时机相同。
    }

    /** 立即把当前配置写进 {@code config/xtweak.json}（供界面动作调用）。 */
    public static void saveNow()
    {
        XTweakConfigHandler handler = instance;

        if (handler != null)
        {
            handler.save();
        }
    }

    /**
     * malilib 在「配置界面关闭且确实改过东西」时回调这里
     * （{@code GuiConfigsBase.method_25432() → ConfigManager.onConfigsChanged(modId)}）。
     *
     * <p>我们用它再补一次「配置变了」广播：界面里那些靠关闭时才落地的输入框，
     * 也能立刻让正在跑的功能/界面跟着刷新。</p>
     */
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

                // 每一组单独守卫：某一组读失败（例如别的模组往配置里塞了脏数据）
                // 只报一条错、跳过这一组，剩下的照样读 —— 不让整个配置加载崩掉
                readGroup(obj, XTweakConfigs.Generic.OPTIONS, "通用");
                readGroup(obj, XTweakConfigs.HudEditing.OPTIONS, "HUD 编辑");
                readGroup(obj, XTweakConfigs.Features.OPTIONS, "功能开关");
                readGroup(obj, XTweakConfigs.Features.HIDDEN_OPTIONS, "内部状态");
                readGroup(obj, XTweakConfigs.Instance.OPTIONS, "示例");

                FeatureGuard.run("配置读取", "折叠分组状态", () -> this.readExpandedState(obj));

                // 存量配置里「额外攀爬白名单」若还是旧的默认两项，就改写成新默认值 ——
                // 这样界面上能看到完整的栅栏/栅栏门/墙/锁链列表，也能逐条删除
                //（功能标识用配置名 extraClimbable，出故障时界面能直接把这一项标黄禁用）
                FeatureGuard.run("extraClimbable", "配置迁移",
                        () -> PersonalConfig.ExtraClimbable.migrateLegacyDefaultList());
            }
        }

        // 配置已经落地，此时才安装「配置实时生效」（幂等；时机与改造前访问这四个列表相同，
        // 不引入任何新的启动期类加载顺序）。之后的每一次改动都会在下一个客户端 tick 上派发出去。
        ConfigLiveUpdate.install();

        // 分类表自查：某一项漏登记分类会让它在界面上消失、重复登记会让它显示两遍、
        // id 写错会让那一行永远不出现。只报错不抛异常 —— 分类表出问题不应该让游戏起不来。
        // 必须放在配置读取之后：这时 Features.OPTIONS 一定已经初始化完成。
        FeatureGuard.run("配置分类", "自查", FeatureCategories::validate);

        logStartupBanner();

        // 「设置功能记忆」的补偿写回：Options.load()（本功能扫描 options.txt 的时机）与
        // Minecraft 构造器里那次 options.save() 都早于 malilib 的 loadAllConfigs()（即本方法），
        // 那次保存时开关还是默认值、补写被跳过，文件里的未识别行可能已经被写掉。
        // 现在配置已经真正读进来，立刻补一次（幂等；异常已在 OptionsKeepUnknown 内部吞掉）。
        OptionsKeepUnknown.repairAfterConfigLoaded();
    }

    /** 一组配置项的读取（带故障隔离：这一组坏了不影响别的组） */
    private void readGroup(JsonObject obj, List<? extends IConfigBase> options, String groupName)
    {
        FeatureGuard.run("配置读取", groupName, () -> this.readOptions(obj, options));
    }

    /**
     * 启动横幅（需求 #24.4）—— 让用户一眼从 {@code latest.log} 看出本模组的状态：
     * 版本、功能总数、哪些开着、哪些因为前置缺失不可用、哪些因为故障被自动禁用。
     *
     * <p>打印时机是配置读完之后、{@code Minecraft} 构造期间，所以<b>即便后面启动失败</b>，
     * 这份状态也已经在日志里了。</p>
     */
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

    /**
     * 取功能的显示名：优先语言文件里的 prettyName，取不到（语言还没加载好）就退回配置名。
     *
     * <p>不看 {@code getPrettyName()} 是不是翻译键，而是看它有没有被解析成中文 ——
     * 解析失败时 malilib 会把键原样返回，那种情况直接用配置 id 更清楚。</p>
     */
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

    /** 递归读取：带子设置的开关，其子设置也要读 */
    private void readOptions(JsonObject obj, List<? extends IConfigBase> options)
    {
        for (IConfigBase config : options)
        {
            if (config instanceof ConfigBase<?> cfg && obj.has(cfg.getName()))
            {
                cfg.setValueFromJsonElement(obj.get(cfg.getName()));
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
                if (expanded.has(config.getName()) && expanded.get(config.getName()).isJsonPrimitive())
                {
                    withSettings.setExpanded(expanded.get(config.getName()).getAsBoolean());
                }

                this.forEachGroup(withSettings.getSubSettings(), expanded);
            }
        }
    }

    @Override
    public void save()
    {
        // 写盘失败（磁盘满 / 被安全软件锁住 / 编码异常）绝不能顺着 malilib 的存档调用链冒到顶层崩游戏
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
    }

    /** 递归写出：带子设置的开关，其子设置也要写 */
    private void writeOptions(JsonObject obj, List<? extends IConfigBase> options)
    {
        for (IConfigBase config : options)
        {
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
            if (config instanceof IConfigWithSettings withSettings)
            {
                out.add(config.getName(), new JsonPrimitive(withSettings.isExpanded()));
                this.collectExpandedState(withSettings.getSubSettings(), out);
            }
        }
    }
}
