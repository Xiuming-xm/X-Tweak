package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.config.XTweakConfigHandler;

/**
 * 配置界面的布局状态：隐藏项、自定义顺序、自定义显示名与 Tooltip。
 * 顺序与隐藏只在确认时写入配置；预览状态保存在内存里，关闭界面即丢弃。
 */
public final class ConfigUiLayout
{
    private static final char SEP = '\u0001';
    private static final String TOP = "";

    /** 模组默认排序：配置里没有自定义顺序时使用（新装/清空顺序后生效）。 */
    private static final String[] DEFAULT_ORDER = {
            SEP + "configProfiles",
            SEP + "plugins",
            SEP + "yaclStyleConfig",
            SEP + "uiMotion",
            SEP + "editMode",
            SEP + "hudEditing",
            SEP + "breakFree",
            SEP + "boatFreeView",
            SEP + "entityStacking",
            SEP + "entityCountDisplay",
            SEP + "overlayModify",
            SEP + "teleportFade",
            SEP + "dropStyle",
            SEP + "cameraTweaks",
            SEP + "shieldStance",
            SEP + "preciseHearts",
            SEP + "stackedBars",
            SEP + "ridingBarsKeeper",
            SEP + "armorDetailBars",
            SEP + "handTransparency",
            SEP + "armorSeeThrough",
            SEP + "enchantGlint",
            SEP + "cameraOffset",
            SEP + "wingTrail",
            SEP + "entityEyeLine",
            SEP + "nightVisionFade",
            SEP + "screenshotToClipboard",
            SEP + "fasterGuiScrolling",
            SEP + "noCommandConfirm",
            SEP + "crosshairPixelFix",
            SEP + "clientHarvest",
            SEP + "modListScrollMemory",
            SEP + "specialMovement",
            SEP + "noDriftMomentum",
            SEP + "climbTweaks",
            SEP + "climbableNoSlowdown",
            SEP + "attackCanSprint",
            SEP + "freestyle",
            SEP + "buttonFix",
            SEP + "skipPackCompatCheck",
            SEP + "openConfigGui",
            SEP + "openPluginManager",
            SEP + "showExampleTab",
            SEP + "showTestProjects",
            SEP + "showHiddenOptions",
            SEP + "performanceHud",
            SEP + "skipLoadingScreen",
            SEP + "axolotlBucketFix",
            SEP + "armorTrimItemFix",
            SEP + "mergedBlockOutlines",
            SEP + "optionsMemory",
            SEP + "moveRuleNoUsingItemSlowdown",
            SEP + "moveRuleNoSneakSlowdown",
            SEP + "moveRuleNoFluidPush",
            SEP + "moveRuleNoCobwebSlowdown",
            SEP + "moveRuleNoIceSlipperiness",
            SEP + "moveRuleNoSoulSandSlowdown",
            SEP + "moveRuleNoBerrySlowdown",
            SEP + "moveRuleNoHoneySlowdown",
            SEP + "moveRuleNoSlimeSlowdown",
            SEP + "inventorySearchMemory",
            SEP + "malilibTweaks",
            SEP + "cropBreakGuardBreaking",
            SEP + "eyeStrongholdFinder",
            SEP + "tntTimer",
            SEP + "sleepMonsterHighlight",
            SEP + "noFallDamage",
            SEP + "localFlight",
            SEP + "farmAutoFarmer",
            SEP + "farmAutoWeed",
            SEP + "farmAutoFeed",
            SEP + "farmAutoShear",
            SEP + "farmAutoFishing",
            SEP + "enchantTableAutoLapis",
            SEP + "preciseSlabBreaking",
            SEP + "elytraDurability",
            SEP + "elytraBounce",
            SEP + "piglinGoldArmor",
            SEP + "unlockedCamera",
            SEP + "signClickThrough",
            SEP + "blockEntityCulling",
            SEP + "textureOptimization",
            SEP + "blockExploitProbe",
            SEP + "pistonForceBreak",
            SEP + "manualPistonForceBreak",
            SEP + "containerFill",
            SEP + "areaFill",
            SEP + "showMiningTime",
            SEP + "blockHighlightTest",
            SEP + "storageLoadAccel",
            SEP + "mixinSelfCheck",
            SEP + "lpctoolsQuickShulker",
            SEP + "thresholdMining",
            SEP + "crashGuard",
            SEP + "logLevel",
            SEP + "itemFrameOptimization",
            SEP + "optMiniHud",
            SEP + "asyncLitematicaLoad",
            SEP + "irisDebugPipelineFix",
            SEP + "creativeNoBlockCollision",
            SEP + "doubleClickRestoreFix",
            SEP + "keybindRepeatFix",
            SEP + "holdToDropFix",
            SEP + "itemScrollerCreativeCompat",
            SEP + "survivalProjectionTools",
            SEP + "glErrorLogFilter",
            SEP + "spearInteractionFix",
            SEP + "entityScaleGuard",
            SEP + "guiUseFix",
            SEP + "stonecutterClickSoundFix",
            SEP + "bookPageLimitSoundFix",
            SEP + "bookCenter",
            SEP + "tntIgniteSoundFix",
            SEP + "shieldInteractionFix",
            SEP + "dragonEggTeleportHighlight",
            SEP + "crossbowNoCooldown",
            SEP + "forceCrit",
            SEP + "globalItemSupply",
            SEP + "highlightStyle",
            SEP + "forceSprint",
            SEP + "fastQuit",
            SEP + "disableConnectionTimeout",
            SEP + "disablePacketKick",
            SEP + "forceJoinServer",
            SEP + "disableNetworkProtocolError",
            SEP + "stackDeobfuscator",
            SEP + "itemInstancing",
            SEP + "asyncParticles",
            SEP + "bookshelfPreview",
            SEP + "entityRenderOptimization",
            SEP + "packIndexCache",
            SEP + "threadTweak",
            SEP + "serverPingerFix",
            SEP + "startupOptimization",
            SEP + "seedMap",
            SEP + "exampleRequirementDemo",
            SEP + "instanceCurve",
            SEP + "instanceBoolSwitch",
            SEP + "instanceHotkeyBind",
            SEP + "instanceBoolHotkeyed",
            SEP + "instanceIntSlider",
            SEP + "instanceDoubleValue",
            SEP + "instanceFloatValue",
            SEP + "instanceStringInput",
            SEP + "instanceStringList",
            SEP + "instanceOptionList",
            SEP + "instanceColorPicker",
            SEP + "instanceLockedList",
            SEP + "instanceListBlockFilterMode",
            SEP + "instanceListBlock",
            SEP + "instanceListBlockTagFilterMode",
            SEP + "instanceListBlockTag",
            SEP + "instanceListItemFilterMode",
            SEP + "instanceListItem",
            SEP + "instanceListEntityFilterMode",
            SEP + "instanceListEntity",
            SEP + "instanceListParticleFilterMode",
            SEP + "instanceListParticle",
            SEP + "instanceListBiomeFilterMode",
            SEP + "instanceListBiome",
            SEP + "instanceListStructureFilterMode",
            SEP + "instanceListStructure",
            SEP + "instanceIconSizeMode",
            SEP + "instanceIconSize",
            SEP + "particleNetwork",
            SEP + "lanServux",
            SEP + "multiDirectional",
            SEP + "specialMovementAirControl",
            SEP + "specialMovementBunnyHop",
            SEP + "specialMovementMultiJump",
            SEP + "moveRuleNoJumpDelay",
            SEP + "stepHeight",
            SEP + "extraClimbable",
            SEP + "climbAcceleration",
            SEP + "specialMovementWallSlide",
            SEP + "specialMovementSwimBoost",
            SEP + "shallowSwimming",
            SEP + "specialMovementDash",
            SEP + "areaFillSelectMode",
            SEP + "areaFillSelectPointHotkey",
            SEP + "areaFillMode",
            SEP + "areaFillSelectBlockHotkey",
            SEP + "areaFillClearBlockHotkey",
            SEP + "areaFillFillType",
            SEP + "areaFillToggleHotkey",
            SEP + "areaFillVolumeLimit",
            SEP + "areaFillPlacePerTick",
            SEP + "areaFillBreakPerTick",
            SEP + "areaFillRetries",
            SEP + "areaFillHighlight",
            SEP + "pistonForceBreakMode",
            SEP + "pistonForceBreakPickPointHotkey",
            SEP + "pistonForceBreakFilterAxis",
            SEP + "pistonForceBreakToggle",
            SEP + "pistonForceBreakWhitelist",
            SEP + "pistonForceBreakThrottleTicks",
            SEP + "pistonForceBreakSignalSource",
            SEP + "pistonForceBreakTorchMaxMineTicks",
            SEP + "pistonForceBreakMaxRetries",
            SEP + "pistonForceBreakCleanupAcceleration",
            SEP + "pistonForceBreakMineProgressThreshold",
            SEP + "pistonForceBreakFastSupport",
            SEP + "pistonForceBreakSupportBlocks",
            SEP + "pistonForceBreakHighlight",
            SEP + "pistonForceBreakTickInterval",
            SEP + "pistonForceBreakSetCorner1",
            SEP + "pistonForceBreakSetCorner2",
            SEP + "pistonForceBreakFilterAdjust",
            SEP + "pistonForceBreakFilterMax",
            SEP + "pistonForceBreakFilterMin",
            SEP + "pistonForceBreakFilterIncrease",
            SEP + "pistonForceBreakFilterDecrease",
            SEP + "malilibConfigFavorites",
    };

    private static boolean built;
    private static final Map<String, IConfigBase> BY_NAME = new LinkedHashMap<>();
    private static final Map<IConfigBase, String> PARENT = new java.util.IdentityHashMap<>();
    private static final Map<String, List<IConfigBase>> SIBLINGS = new LinkedHashMap<>();
    private static final Map<String, List<String>> ORDER = new LinkedHashMap<>();
    private static final Map<String, String> CUSTOM_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> CUSTOM_TOOLTIPS = new LinkedHashMap<>();
    private static final Map<String, String> CUSTOM_TAB_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> CUSTOM_TAB_TOOLTIPS = new LinkedHashMap<>();
    private static final Set<String> HIDDEN = new LinkedHashSet<>();

    private static boolean editMode;
    private static IConfigBase dragging;

    private ConfigUiLayout()
    {
    }

    private static void ensureBuilt()
    {
        if (built)
        {
            return;
        }

        built = true;
        BY_NAME.clear();
        PARENT.clear();
        SIBLINGS.clear();
        register(XTweakConfigs.Features.OPTIONS, TOP);
        register(XTweakConfigs.Instance.OPTIONS, TOP);
        register(XTweakConfigs.Generic.OPTIONS, TOP);
        register(XTweakConfigs.HudEditing.OPTIONS, TOP);
        reload();
    }

    private static void register(Iterable<? extends IConfigBase> options, String parent)
    {
        for (IConfigBase config : options)
        {
            if (config == null)
            {
                continue;
            }

            String name = config.getName();

            // 插件禁用后重新启用时，同名项可能已经登记过：跳过，避免 BY_NAME / SIBLINGS 出现重复。
            if (BY_NAME.containsKey(name))
            {
                continue;
            }

            BY_NAME.putIfAbsent(name, config);
            PARENT.put(config, parent);
            SIBLINGS.computeIfAbsent(parent, key -> new ArrayList<>()).add(config);

            if (config instanceof IConfigWithSettings group)
            {
                register(group.getSubSettings(), name);
            }
        }
    }

    /**
     * 运行期登记新的配置项（插件注册配置项时调用）。
     *
     * <p>布局已经建立时立即登记进 BY_NAME / PARENT / SIBLINGS（parent 用空串，即顶层）；
     * 尚未建立时不需要处理：ensureBuilt 会把功能表里已有的项全部登记进去。</p>
     */
    public static void registerDynamic(Iterable<? extends IConfigBase> options)
    {
        if (built == false || options == null)
        {
            return;
        }

        register(options, TOP);
    }

    /**
     * 运行期移除配置项登记（插件卸载 / 注册回滚时用）。
     *
     * <p>禁用插件不调用这里：禁用只把配置项从功能表摘除，界面登记保留，重新启用时直接复用。
     * 卸载时旧实例会随类加载器一起废弃，必须清掉登记，否则新实例同名无法重新登记。</p>
     */
    public static void unregisterDynamic(Iterable<? extends IConfigBase> options)
    {
        if (options == null)
        {
            return;
        }

        for (IConfigBase config : options)
        {
            unregister(config);

            if (config instanceof IConfigWithSettings group)
            {
                unregisterDynamic(group.getSubSettings());
            }
        }
    }

    private static void unregister(IConfigBase config)
    {
        if (config == null)
        {
            return;
        }

        BY_NAME.remove(config.getName(), config);
        PARENT.remove(config);

        for (List<IConfigBase> siblings : SIBLINGS.values())
        {
            siblings.removeIf(sibling -> sibling == config);
        }
    }

    private static void reload()
    {
        ORDER.clear();
        List<String> savedOrder = PersonalConfig.UiLayout.ORDER_IDS.getStrings();

        if (savedOrder.isEmpty())
        {
            savedOrder = java.util.Arrays.asList(DEFAULT_ORDER);
        }

        for (String entry : savedOrder)
        {
            int index = entry.indexOf(SEP);

            if (index < 0)
            {
                continue;
            }

            String parent = ink.xiuming.xtweak.config.LegacyConfigNames.resolve(entry.substring(0, index));
            String child = entry.substring(index + 1);
            child = ink.xiuming.xtweak.config.LegacyConfigNames.resolve(child);

            if (child.isEmpty() == false)
            {
                List<String> siblings = ORDER.computeIfAbsent(parent, key -> new ArrayList<>());

                if (siblings.contains(child) == false)
                {
                    siblings.add(child);
                }
            }
        }

        HIDDEN.clear();
        String hidingLockedName = XTweakConfigs.Features.SHOW_HIDDEN.getName();

        for (String entry : PersonalConfig.UiLayout.HIDDEN_IDS.getStrings())
        {
            // 兜底：即使旧配置或手动编辑把“显示隐藏项目”写进了隐藏列表，也永远不让它真正隐藏。
            if (entry != null && entry.isEmpty() == false && entry.equals(hidingLockedName) == false)
            {
                HIDDEN.add(ink.xiuming.xtweak.config.LegacyConfigNames.resolve(entry));
            }
        }

        CUSTOM_NAMES.clear();
        readMap(PersonalConfig.UiLayout.CUSTOM_NAMES.getStrings(), CUSTOM_NAMES);

        CUSTOM_TOOLTIPS.clear();
        readMap(PersonalConfig.UiLayout.CUSTOM_TOOLTIPS.getStrings(), CUSTOM_TOOLTIPS);

        CUSTOM_TAB_NAMES.clear();
        readMap(PersonalConfig.UiLayout.CUSTOM_TAB_NAMES.getStrings(), CUSTOM_TAB_NAMES);

        CUSTOM_TAB_TOOLTIPS.clear();
        readMap(PersonalConfig.UiLayout.CUSTOM_TAB_TOOLTIPS.getStrings(), CUSTOM_TAB_TOOLTIPS);
    }

    private static void readMap(List<String> entries, Map<String, String> destination)
    {
        for (String entry : entries)
        {
            int index = entry.indexOf(SEP);

            if (index <= 0)
            {
                continue;
            }

            String name = entry.substring(0, index);
            String text = entry.substring(index + 1);

            destination.put(ink.xiuming.xtweak.config.LegacyConfigNames.resolve(name), text);
        }
    }

    public static List<IConfigBase> sorted(List<? extends IConfigBase> input, String parent)
    {
        ensureBuilt();

        List<IConfigBase> list = new ArrayList<>(input);

        if (list.size() < 2)
        {
            return list;
        }

        List<String> order = ORDER.getOrDefault(parent, List.of());
        Map<String, Integer> index = new LinkedHashMap<>();

        for (int i = 0; i < order.size(); i++)
        {
            index.put(order.get(i), i);
        }

        Map<IConfigBase, Integer> original = new java.util.IdentityHashMap<>();

        for (int i = 0; i < list.size(); i++)
        {
            original.put(list.get(i), i);
        }

        list.sort((a, b) ->
        {
            int ai = index.getOrDefault(a.getName(), Integer.MAX_VALUE);
            int bi = index.getOrDefault(b.getName(), Integer.MAX_VALUE);

            if (ai != bi)
            {
                return Integer.compare(ai, bi);
            }

            return Integer.compare(original.getOrDefault(a, 0), original.getOrDefault(b, 0));
        });

        return list;
    }

    public static boolean isHidden(IConfigBase config)
    {
        ensureBuilt();

        return config != null && HIDDEN.contains(config.getName());
    }

    public static boolean showHidden()
    {
        return XTweakConfigs.Features.SHOW_HIDDEN.getBooleanValue();
    }

    /** “显示隐藏项目”是找回其他隐藏项的唯一入口，禁止被隐藏，否则会造成界面锁死。 */
    public static boolean isHidingLocked(IConfigBase config)
    {
        return config != null && XTweakConfigs.Features.SHOW_HIDDEN.getName().equals(config.getName());
    }

    public static void toggleHidden(IConfigBase config)
    {
        ensureBuilt();

        if (config == null || isHidingLocked(config))
        {
            return;
        }

        String name = config.getName();
        Set<String> next = new LinkedHashSet<>(HIDDEN);

        if (next.remove(name) == false)
        {
            next.add(name);
        }

        HIDDEN.clear();
        HIDDEN.addAll(next);

        // 编辑模式下只改内存，点「保存位置」才算数；取消时 reload() 会恢复。
        if (editMode == false)
        {
            persistHidden();
            XTweakConfigHandler.saveNow();
        }

        if (dragging == config)
        {
            dragging = null;
        }
    }

    public static String customName(IConfigBase config)
    {
        ensureBuilt();

        return config == null ? null : CUSTOM_NAMES.get(config.getName());
    }

    public static String customTooltip(IConfigBase config)
    {
        ensureBuilt();

        return config == null ? null : CUSTOM_TOOLTIPS.get(config.getName());
    }

    public static void setCustomText(IConfigBase config, String name, String tooltip)
    {
        ensureBuilt();

        if (config == null)
        {
            return;
        }

        String key = config.getName();
        String cleanName = name == null ? null : name.trim();
        String cleanTooltip = tooltip == null ? "" : tooltip.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\\n");

        if (cleanName == null)
        {
            CUSTOM_NAMES.remove(key);
        }
        else
        {
            CUSTOM_NAMES.put(key, cleanName);
        }

        if (cleanTooltip.isEmpty())
        {
            CUSTOM_TOOLTIPS.remove(key);
        }
        else
        {
            CUSTOM_TOOLTIPS.put(key, cleanTooltip);
        }

        if (editMode == false)
        {
            persistCustomText();
            XTweakConfigHandler.saveNow();
        }
    }

    public static void resetCustomText(IConfigBase config)
    {
        ensureBuilt();

        if (config == null)
        {
            return;
        }

        CUSTOM_NAMES.remove(config.getName());
        CUSTOM_TOOLTIPS.remove(config.getName());

        if (editMode == false)
        {
            persistCustomText();
            XTweakConfigHandler.saveNow();
        }
    }

    /** 分类（顶部分页）的自定义显示名；返回 null 表示用默认翻译。 */
    public static String customTabName(String tabKey)
    {
        ensureBuilt();
        return tabKey == null ? null : CUSTOM_TAB_NAMES.get(tabKey);
    }

    /** 分类的自定义 Tooltip；返回 null 表示没有。 */
    public static String customTabTooltip(String tabKey)
    {
        ensureBuilt();
        return tabKey == null ? null : CUSTOM_TAB_TOOLTIPS.get(tabKey);
    }

    /** 修改分类显示名 / Tooltip；空名会退回默认翻译，空 Tooltip 表示不显示。 */
    public static void setCustomTabText(String tabKey, String name, String tooltip)
    {
        if (tabKey == null || tabKey.isBlank())
        {
            return;
        }

        ensureBuilt();

        final String cleanName = name == null ? "" : name.trim();

        if (cleanName.isEmpty())
        {
            CUSTOM_TAB_NAMES.remove(tabKey);
        }
        else
        {
            CUSTOM_TAB_NAMES.put(tabKey, cleanName);
        }

        final String encoded = tooltip == null ? "" : tooltip.replace("\r\n", "\n")
                .replace('\r', '\n').replace("\n", "\\n");

        if (encoded.isEmpty())
        {
            CUSTOM_TAB_TOOLTIPS.remove(tabKey);
        }
        else
        {
            CUSTOM_TAB_TOOLTIPS.put(tabKey, encoded);
        }

        if (editMode == false)
        {
            persistCustomTabText();
            XTweakConfigHandler.saveNow();
        }
    }

    public static String originalName(IConfigBase config)
    {
        ensureBuilt();

        return ConfigNames.resolveBaseName(config);
    }

private static void persistHidden()
    {
        PersonalConfig.UiLayout.HIDDEN_IDS.setStrings(new ArrayList<>(HIDDEN));
        PersonalConfig.UiLayout.HIDDEN_IDS.setModified();
    }

    private static void persistCustomText()
    {
        PersonalConfig.UiLayout.CUSTOM_NAMES.setStrings(encodeMap(CUSTOM_NAMES));
        PersonalConfig.UiLayout.CUSTOM_NAMES.setModified();
        PersonalConfig.UiLayout.CUSTOM_TOOLTIPS.setStrings(encodeMap(CUSTOM_TOOLTIPS));
        PersonalConfig.UiLayout.CUSTOM_TOOLTIPS.setModified();
    }

    private static void persistCustomTabText()
    {
        PersonalConfig.UiLayout.CUSTOM_TAB_NAMES.setStrings(encodeMap(CUSTOM_TAB_NAMES));
        PersonalConfig.UiLayout.CUSTOM_TAB_NAMES.setModified();
        PersonalConfig.UiLayout.CUSTOM_TAB_TOOLTIPS.setStrings(encodeMap(CUSTOM_TAB_TOOLTIPS));
        PersonalConfig.UiLayout.CUSTOM_TAB_TOOLTIPS.setModified();
    }

    private static List<String> encodeMap(Map<String, String> map)
    {
        List<String> result = new ArrayList<>(map.size());

        for (Map.Entry<String, String> entry : map.entrySet())
        {
            result.add(entry.getKey() + SEP + entry.getValue());
        }

        return result;
    }

    public static String displayName(IConfigBase config, String fallback)
    {
        String custom = customName(config);

        return custom == null ? fallback : custom;
    }

    public static String parentKey(IConfigBase config)
    {
        ensureBuilt();

        return config == null ? TOP : PARENT.getOrDefault(config, TOP);
    }

    public static boolean sameParent(IConfigBase first, IConfigBase second)
    {
        return parentKey(first).equals(parentKey(second));
    }

    public static boolean isEditMode()
    {
        return editMode;
    }

    /** 进入编辑模式：不绑定某个选项，任何可见选项都可以拖动。 */
    public static void startEditMode()
    {
        ensureBuilt();
        editMode = true;
        dragging = null;
    }

    public static void beginDrag(IConfigBase config)
    {
        ensureBuilt();

        if (config != null && editMode)
        {
            dragging = config;
        }
    }

    public static boolean isDragging()
    {
        return dragging != null;
    }

    public static IConfigBase dragging()
    {
        return dragging;
    }

    public static void finishDrag()
    {
        dragging = null;
    }

    /** 把当前拖动目标放进预览顺序，不写配置。 */
    public static boolean moveTo(IConfigBase target)
    {
        ensureBuilt();

        IConfigBase dragged = dragging;

        if (editMode == false || dragged == null || target == null || dragged == target)
        {
            return false;
        }

        String parent = parentKey(dragged);

        if (parent.equals(parentKey(target)) == false)
        {
            return false;
        }

        List<IConfigBase> group = SIBLINGS.get(parent);

        if (group == null)
        {
            return false;
        }

        List<IConfigBase> ordered = sorted(group, parent);
        int from = ordered.indexOf(dragged);
        int to = ordered.indexOf(target);

        if (from < 0 || to < 0)
        {
            return false;
        }

        ordered.remove(from);
        int targetAfter = ordered.indexOf(target);
        int insert = targetAfter + (from < to ? 1 : 0);
        insert = Math.max(0, Math.min(insert, ordered.size()));
        ordered.add(insert, dragged);
        setOrder(parent, ordered);

        return true;
    }

    private static void setOrder(String parent, List<IConfigBase> ordered)
    {
        List<String> names = new ArrayList<>(ordered.size());

        for (IConfigBase config : ordered)
        {
            names.add(config.getName());
        }

        ORDER.put(parent, names);
    }

    /** 确认位置：把预览顺序写入配置。 */
    public static void confirmEditMode()
    {
        ensureBuilt();

        if (editMode == false)
        {
            return;
        }

        List<String> serialized = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : ORDER.entrySet())
        {
            for (String child : entry.getValue())
            {
                serialized.add(entry.getKey() + SEP + child);
            }
        }

        PersonalConfig.UiLayout.ORDER_IDS.setStrings(serialized);
        PersonalConfig.UiLayout.ORDER_IDS.setModified();

        // 编辑模式里的隐藏 / 改名 / Tooltip / 分类名同样是"预览"，确认时一起写入。
        persistHidden();
        persistCustomText();
        persistCustomTabText();
        XTweakConfigHandler.saveNow();
        editMode = false;
        dragging = null;
    }

    /** 取消编辑：丢弃预览，恢复已保存顺序。 */
    public static void cancelEditMode()
    {
        editMode = false;
        dragging = null;
        ORDER.clear();
        HIDDEN.clear();
        CUSTOM_NAMES.clear();
        CUSTOM_TOOLTIPS.clear();
        CUSTOM_TAB_NAMES.clear();
        CUSTOM_TAB_TOOLTIPS.clear();
        reload();
    }

    /** 导入 / 切换配置档案后，重新读取布局配置，避免界面继续使用旧缓存。 */
    public static void reloadFromConfig()
    {
        if (built)
        {
            dragging = null;
            editMode = false;
            reload();
        }
    }
}
