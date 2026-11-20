package ink.xiuming.xtweak.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class FeatureCategories
{
    public enum Category
    {
        ALL,

        GENERAL,
        AUTO,
        MOVEMENT,
        DISPLAY,
        OPERATION,
        FIX,
        LINKAGE,
        SPECIAL,
        SECURITY,
        PERFORMANCE,
        DEBUG;

        public String translationKey()
        {
            return "xtweak.gui.tab." + this.name().toLowerCase(java.util.Locale.ROOT);
        }

        public String hotkeyCategoryKey()
        {
            return "xtweak.hotkeys.category." + this.name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Map<Category, List<String>> BY_CATEGORY = build();

    /** 运行期通过 registerOptionName 登记过的配置项名（插件配置项）：validate 自查时据此豁免。 */
    private static final java.util.Set<String> REGISTERED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private FeatureCategories()
    {
    }

    private static Map<Category, List<String>> build()
    {
        Map<Category, ImmutableList<String>> map = new LinkedHashMap<>();

        map.put(Category.GENERAL, ImmutableList.of(
                "highlightStyle",
                "globalItemSupply",
                "yaclStyleConfig",
                "editMode",
                "configProfiles",
                "plugins"
        ));

        map.put(Category.AUTO, ImmutableList.of(
                "clientHarvest",
                "farmAutoFarmer",
                "farmAutoWeed",
                "farmAutoFeed",
                "farmAutoShear",
                "farmAutoFishing",
                "enchantTableAutoLapis",
                "preciseSlabBreaking",
                "elytraDurability",
                "piglinGoldArmor",
                "elytraBounce",
                "manualPistonForceBreak",
                "pistonForceBreak",
                "containerFill",
                "areaFill"
        ));

        map.put(Category.MOVEMENT, ImmutableList.of(
                "climbableNoSlowdown",
                "climbTweaks",
                "specialMovement",
                "noDriftMomentum",
                "freestyle",
                "moveRuleNoUsingItemSlowdown",
                "moveRuleNoSneakSlowdown",
                "moveRuleNoFluidPush",
                "moveRuleNoCobwebSlowdown",
                "moveRuleNoIceSlipperiness",
                "moveRuleNoSoulSandSlowdown",
                "moveRuleNoHoneySlowdown",
                "moveRuleNoSlimeSlowdown",
                "moveRuleNoBerrySlowdown",
                "creativeNoBlockCollision"
        ));

        map.put(Category.DISPLAY, ImmutableList.of(
                "cameraTweaks",
                "cameraOffset",
                "entityEyeLine",
                "entityCountDisplay",
                "nightVisionFade",
                "crosshairPixelFix",
                "dropStyle",
                "axolotlBucketFix",
                "preciseHearts",
                "mergedBlockOutlines",
                "shieldStance",
                "stackedBars",
                "armorDetailBars",
                "ridingBarsKeeper",
                "sleepMonsterHighlight",
                "armorSeeThrough",
                "wingTrail",
                "overlayModify",
                "teleportFade",
                "dragonEggTeleportHighlight",
                "enchantGlint",
                "handTransparency",
                "tntTimer",
                "armorTrimItemFix",
                "bookshelfPreview"
        ));

        map.put(Category.OPERATION, ImmutableList.of(
                "breakFree",
                "boatFreeView",
                "screenshotToClipboard",
                "fasterGuiScrolling",
                "cropBreakGuardBreaking",
                "signClickThrough",
                "attackCanSprint",
                "forceSprint"
        ));

        map.put(Category.FIX, ImmutableList.of(
                "noCommandConfirm",
                "buttonFix",
                "skipPackCompatCheck",
                "guiUseFix",
                "spearInteractionFix",
                "doubleClickRestoreFix",
                "keybindRepeatFix",
                "holdToDropFix",
                "optionsMemory",
                "inventorySearchMemory",
                "glErrorLogFilter",
                "stonecutterClickSoundFix",
                "bookPageLimitSoundFix",
                "bookCenter",
                "tntIgniteSoundFix"
        ));

        map.put(Category.SPECIAL, ImmutableList.of(
                "crossbowNoCooldown",
                "eyeStrongholdFinder",
                "noFallDamage",
                "localFlight",
                "unlockedCamera",
                "forceCrit",
                "thresholdMining",
                "disableConnectionTimeout",
                "disablePacketKick",
                "forceJoinServer",
                "disableNetworkProtocolError",
                "shieldInteractionFix",
                "fastQuit"
        ));

        map.put(Category.LINKAGE, ImmutableList.of(
                "lpctoolsQuickShulker",
                "itemScrollerCreativeCompat",
                "survivalProjectionTools",
                "modListScrollMemory",
                "malilibTweaks",
                "litematicaPlus",
                "malilibConfigFavorites",
                "lanServux"
        ));

        map.put(Category.DEBUG, ImmutableList.of(
                "performanceHud",
                "showMiningTime",
                "blockHighlightTest",
                "logLevel",
                "showExampleTab",
                "showTestProjects",
                "mixinSelfCheck",
                "crashTest",
                "glitchEasterEgg",


                "showHiddenOptions",
                "storageLoadAccel",
                "skipLoadingScreen",
                "stackDeobfuscator"
        ));

        map.put(Category.SECURITY, ImmutableList.of(
                "blockExploitProbe",
                "entityScaleGuard",
                "crashGuard"
        ));

        map.put(Category.PERFORMANCE, ImmutableList.of(
                "itemInstancing",
                "entityRenderOptimization",
                "asyncParticles",
                "packIndexCache",
                "threadTweak",
                "serverPingerFix",
                "startupOptimization",
                "entityStacking",
                "blockEntityCulling",
                "textureOptimization",
                "itemFrameOptimization",
                "optMiniHud",
                "asyncLitematicaLoad",
                "irisDebugPipelineFix"
        ));


         java.util.List<String> allIds = new java.util.ArrayList<>();


         for (Category category : Category.values())

         {

             if (category == Category.ALL)

             {

                 continue;

             }


             ImmutableList<String> ids = map.get(category);


             if (ids != null)

             {

                 allIds.addAll(ids);

             }

         }


         map.put(Category.ALL, ImmutableList.copyOf(allIds));

         // 运行期需要给分类表追加插件配置项，这里统一转成可变 List；ALL 也在其中，注册时同步追加。
         Map<Category, List<String>> mutable = new LinkedHashMap<>();

         for (Map.Entry<Category, ImmutableList<String>> entry : map.entrySet())
         {
             mutable.put(entry.getKey(), new ArrayList<>(entry.getValue()));
         }

         return mutable;
    }

    public static ImmutableList<String> idsOf(Category category)
    {
        List<String> ids = BY_CATEGORY.get(category);

        return ids == null ? ImmutableList.of() : ImmutableList.copyOf(ids);
    }

    public static ImmutableList<Category> allCategories()
    {
        return ImmutableList.copyOf(BY_CATEGORY.keySet());
    }

    /**
     * 运行期登记一个配置项名到分类表（插件注册配置项时调用）。
     *
     * <p>注册时立即写进对应分类（并把非 ALL 分类项同步追加进 ALL），
     * 因此 {@link #validate()} 不会把插件配置项当成"分类表里找不到"。</p>
     */
    public static synchronized void registerOptionName(Category category, String name)
    {
        if (category == null || name == null || name.isBlank())
        {
            return;
        }

        REGISTERED.add(name);

        List<String> ids = BY_CATEGORY.computeIfAbsent(category, key -> new ArrayList<>());

        if (ids.contains(name) == false)
        {
            ids.add(name);
        }

        if (category != Category.ALL)
        {
            List<String> all = BY_CATEGORY.computeIfAbsent(Category.ALL, key -> new ArrayList<>());

            if (all.contains(name) == false)
            {
                all.add(name);
            }
        }
    }

    public static List<IConfigBase> optionsOf(Category category, List<? extends IConfigBase> all)
    {
        ImmutableList<String> ids = idsOf(category);
        List<IConfigBase> out = new ArrayList<>(ids.size());

        if (all == null)
        {
            return out;
        }

        for (String id : ids)
        {
            IConfigBase found = findById(all, id);

            if (found != null)
            {
                out.add(found);
            }
        }

        return out;
    }

    public static void validate()
    {
        List<? extends IConfigBase> all = XTweakConfigs.Features.OPTIONS;
        Map<String, Integer> seen = new LinkedHashMap<>();
        List<String> unknown = new ArrayList<>();

        for (Category category : allCategories())
{
if (category == Category.ALL)
{
    continue;
}

for (String id : idsOf(category))
            {
                seen.merge(id, 1, Integer::sum);

                if (findById(all, id) == null)
                {
                    unknown.add(category.name() + ":" + id);
                }
            }
        }

        for (String id : unknown)
        {
            XtweakLog.error("配置分类", "自查",
                    "分类表里的 id [{}] 在功能表里找不到（拼错了？），该项不会出现在界面上", id);
        }

        for (Map.Entry<String, Integer> e : seen.entrySet())
        {
            if (e.getValue() > 1)
            {
                XtweakLog.error("配置分类", "自查",
                        "功能 [{}] 被登记进 {} 个分类，它会在界面上显示 {} 遍",
                        e.getKey(), e.getValue(), e.getValue());
            }
        }

        java.util.Set<String> childNames = new java.util.HashSet<>();
        java.util.Set<IConfigBase> parents = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        for (IConfigBase config : all)
        {
            collectChildNames(config, childNames, parents);
        }

        for (IConfigBase config : all)
        {
            if (config != null && seen.containsKey(config.getName()) == false
                    && REGISTERED.contains(config.getName()) == false
                    && childNames.contains(config.getName()) == false)
            {
                XtweakLog.error("配置分类", "自查",
                        "功能 [{}] 没有登记进任何分类，它不会出现在配置界面上", config.getName());
            }
        }
    }

    private static void collectChildNames(IConfigBase config, java.util.Set<String> out, java.util.Set<IConfigBase> parents)
    {
        if (config instanceof ink.xiuming.xtweak.options.IConfigWithSettings group
                && parents.add(config))
        {
            for (IConfigBase child : group.getSubSettings())
            {
                if (child != null)
                {
                    out.add(child.getName());
                    collectChildNames(child, out, parents);
                }
            }
        }
    }

    private static IConfigBase findById(List<? extends IConfigBase> all, String id)
    {
        for (IConfigBase config : all)
        {
            if (config != null && id.equals(config.getName()))
            {
                return config;
            }
        }

        return null;
    }
}