package ink.xiuming.xtweak.config;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigFloat;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigLockedList;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.config.options.ConfigStringList;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import ink.xiuming.xtweak.feature.areafill.AreaFillConfig;
import ink.xiuming.xtweak.feature.litematica.preview.gui.widget.SchematicPreviewType;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedRequired;
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedWithSettings;
import ink.xiuming.xtweak.options.ConfigBooleanRequired;
import ink.xiuming.xtweak.options.ConfigActionButton;
import ink.xiuming.xtweak.options.ConfigBooleanWithSettings;
import ink.xiuming.xtweak.options.ConfigCurve;
import ink.xiuming.xtweak.options.ConfigGroup;
import ink.xiuming.xtweak.options.ConfigHotkeyWithSettings;
import ink.xiuming.xtweak.math.Curve;

public class XTweakConfigs
{
    public static final String PREFIX = "xtweak.config";

    public static class Generic
    {
        public static final ConfigHotkey OPEN_CONFIG_GUI = new ConfigHotkey(
                "openConfigGui", "X,T",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, true, false, true),
                ""
        ).apply(PREFIX);

        public static final ConfigHotkey OPEN_PLUGIN_MANAGER = new ConfigHotkey(
                "openPluginManager", "",
                ""
        ).apply(PREFIX);

        /** 位移动画的缓动曲线：复用现有曲线编辑器，可拖动节点自定义。 */
        public static final ConfigCurve UI_MOTION_CURVE = new ConfigCurve(
                "uiMotionCurve",
                "",
                Curve.defaultUiEase()).apply(PREFIX);

        /** 位移动画时长（毫秒）。 */
        public static final ConfigInteger UI_MOTION_MS = new ConfigInteger(
                "uiMotionMs", 160, 40, 600,
                "").apply(PREFIX);

        /** 展开 / 折叠分组、曲线时，下方行的让位与子项滑入动画。 */
        public static final ConfigBoolean SMOOTH_UI_MOTION_EXPAND = new ConfigBoolean(
                "smoothUiMotionExpand", true,
                "").apply(PREFIX);

        /** 逐行错开延迟（毫秒）：让展开/滑动有层次感。 */
        public static final ConfigInteger UI_MOTION_STAGGER_MS = new ConfigInteger(
                "uiMotionStaggerMs", 8, 0, 50,
                "").apply(PREFIX);

        /** 切换分类页时，选项逐行从左侧滑入。 */
        public static final ConfigBoolean UI_MOTION_TAB_SLIDE = new ConfigBoolean(
                "uiMotionTabSlide", true,
                "").apply(PREFIX);

        /** 切换分类页时，内容自上而下逐行"长出来"。 */
        public static final ConfigBoolean UI_MOTION_TAB_REVEAL = new ConfigBoolean(
                "uiMotionTabReveal", true,
                "").apply(PREFIX);

        /** 折叠分组：子项从下往上收回去、下方行顺势上移。 */
        public static final ConfigBoolean UI_MOTION_COLLAPSE = new ConfigBoolean(
                "uiMotionCollapse", true,
                "").apply(PREFIX);

        /** 拖动排序后，行移动到新位置时的过渡。 */
        public static final ConfigBoolean UI_MOTION_REORDER = new ConfigBoolean(
                "uiMotionReorder", true,
                "").apply(PREFIX);

        /**
         * 「界面平滑动画」分组：总开关、展开开关、曲线、时长、逐行错开收进一个可折叠分组。
         * 以前这 5 项直接摊在「通用」页表面上，但页签重排后它们被挪进了调试页，
         * 玩家在「通用」页找不到开关（动画却仍在生效）。分组固定挂到「通用」页。
         */
        /**
         * 「界面平滑动画」：带总开关的分组——行首是勾选框，右侧箭头展开时序参数与各效果开关。
         * 总开关与分组是同一个对象，旧代码里的 SMOOTH_UI_MOTION 继续可用。
         */
        public static final ConfigBooleanWithSettings UI_MOTION_GROUP = new ConfigBooleanWithSettings(
                "uiMotion", true,
                java.util.List.<IConfigBase>of(UI_MOTION_MS, UI_MOTION_CURVE, UI_MOTION_STAGGER_MS,
                        SMOOTH_UI_MOTION_EXPAND, UI_MOTION_COLLAPSE, UI_MOTION_REORDER,
                        UI_MOTION_TAB_REVEAL, UI_MOTION_TAB_SLIDE),
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings SMOOTH_UI_MOTION = UI_MOTION_GROUP;

        /** 仍只出现在调试页的两项热键：示例页默认隐藏，放调试页才能随时修改。 */
        public static final ImmutableList<IConfigBase> HOTKEY_OPTIONS = ImmutableList.of(
                OPEN_CONFIG_GUI, OPEN_PLUGIN_MANAGER);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.<IConfigBase>builder()
                .addAll(HOTKEY_OPTIONS)
                .add(UI_MOTION_GROUP)
                .build();
    }

    public static class HudEditing
    {
        private static final KeybindSettings GUI_SETTINGS = KeybindSettings.create(
                KeybindSettings.Context.GUI, KeyAction.PRESS, false, false, false, false, true);

        public static final ConfigHotkey SAVE_AND_EXIT = new ConfigHotkey(
                "hudEditSaveAndExit", "", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey CANCEL = new ConfigHotkey(
                "hudEditCancel", "", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey RESET = new ConfigHotkey(
                "hudEditReset", "R", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey UNDO = new ConfigHotkey(
                "hudEditUndo", "LEFT_CONTROL,Z", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey TOGGLE_GRID = new ConfigHotkey(
                "hudEditToggleGrid", "G", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey TOGGLE_GUIDES = new ConfigHotkey(
                "hudEditToggleGuides", "L", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey TOGGLE_VANILLA = new ConfigHotkey(
                "hudEditToggleVanilla", "V", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigHotkey SNAP_OFF = new ConfigHotkey(
                "hudEditSnapOff", "LEFT_ALT", GUI_SETTINGS,
                "")
                .apply(PREFIX);

        public static final ConfigGroup GROUP = new ConfigGroup(
                "hudEditing",
                "",
                java.util.List.<IConfigBase>of(SAVE_AND_EXIT, CANCEL, RESET, UNDO,
                        TOGGLE_GRID, TOGGLE_GUIDES, TOGGLE_VANILLA, SNAP_OFF))
                .apply(PREFIX);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(GROUP);
    }

    public static class Features
    {
        /** 通用页的"插件"入口：打开插件管理器（拖拽 jar 导入 / 启用禁用 / 调整顺序 / 重新扫描）。 */
        public static final ConfigActionButton PLUGINS = new ConfigActionButton(
                "plugins",
                "",
                "xtweak.config.button.plugins")
                .action(() -> net.minecraft.client.Minecraft.getInstance()
                        .setScreen(new ink.xiuming.xtweak.gui.PluginManagerScreen(null)))
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings MULTI_DIRECTIONAL_MOVEMENT = new ConfigBooleanHotkeyedWithSettings(
                "multiDirectional", false, "", PersonalConfig.MultiDirectionalMovement.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed BREAK_FREE = new ConfigBooleanHotkeyed(
                "breakFree", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed BOAT_VIEW_360 = new ConfigBooleanHotkeyed(
                "boatFreeView", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings STACK_RENDER = new ConfigBooleanHotkeyedWithSettings(
                "entityStacking", false, "", PersonalConfig.EntityStackConfig.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed ENTITY_EYE_LINE = new ConfigBooleanHotkeyed(
                "entityEyeLine", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings NIGHT_VISION_FADE = new ConfigBooleanHotkeyedWithSettings(
                "nightVisionFade", false, "", PersonalConfig.NightVisionFade.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed SCREENSHOT_TO_CLIPBOARD = new ConfigBooleanHotkeyed(
                "screenshotToClipboard", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings FAST_SCROLLING = new ConfigBooleanHotkeyedWithSettings(
                "fasterGuiScrolling", false, "", PersonalConfig.FasterGuiScrolling.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed NO_COMMAND_CONFIRM = new ConfigBooleanHotkeyed(
                "noCommandConfirm", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed CENTERED_CROSSHAIR = new ConfigBooleanHotkeyed(
                "crosshairPixelFix", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings CLIENT_HARVEST = new ConfigBooleanHotkeyedWithSettings(
                "clientHarvest", false, "", PersonalConfig.ClientHarvest.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedRequired MOD_LIST_MEMORY = new ConfigBooleanHotkeyedRequired(
                "modListScrollMemory", false, "", ImmutableList.of(),
                "",
                "modmenu")
        {
            {
                this.apply(PREFIX);
            }
        };

        public static final ConfigBooleanHotkeyedWithSettings STEP_HEIGHT = new ConfigBooleanHotkeyedWithSettings(
                "stepHeight", false, "", PersonalConfig.StepHeight.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings EXTRA_CLIMBABLE = new ConfigBooleanHotkeyedWithSettings(
                "extraClimbable", false, "", PersonalConfig.ExtraClimbable.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings CLIMB_ACCELERATION = new ConfigBooleanHotkeyedWithSettings(
                "climbAcceleration", false, "", PersonalConfig.ClimbAcceleration.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed CLIMBABLE_NO_SLOWDOWN = new ConfigBooleanHotkeyed(
                "climbableNoSlowdown", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings LADDER_AUTO_HANG = new ConfigBooleanHotkeyedWithSettings(
                "climbTweaks", false, "", PersonalConfig.LadderAutoHang.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ATTACK_CAN_SPRINT = new ConfigBooleanHotkeyedWithSettings(
                "attackCanSprint", false, "", PersonalConfig.AttackCanSprint.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings FORCE_SPRINT = new ConfigBooleanHotkeyedWithSettings(
                "forceSprint", false, "", PersonalConfig.ForceSprint.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings SHALLOW_SWIMMING = new ConfigBooleanHotkeyedWithSettings(
                "shallowSwimming", false, "", PersonalConfig.ShallowSwimming.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed FREESTYLE = new ConfigBooleanHotkeyed(
                "freestyle", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed BUTTON_FIX = new ConfigBooleanHotkeyed(
                "buttonFix", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed NO_PACK_COMPAT_CHECK = new ConfigBooleanHotkeyed(
                "skipPackCompatCheck", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ITEM_ENTITY_STYLE = new ConfigBooleanHotkeyedWithSettings(
                "dropStyle", false, "", PersonalConfig.ItemEntityStyle.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AXOLOTL_BUCKET_FIX = new ConfigBooleanHotkeyedWithSettings(
                "axolotlBucketFix", false, "", PersonalConfig.AxolotlIconVariants.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings FORCE_CLOSE_LOADING_SCREEN = new ConfigBooleanHotkeyedWithSettings(
                "skipLoadingScreen", false, "", PersonalConfig.ForceCloseLoadingScreen.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PARTIAL_HEARTS = new ConfigBooleanHotkeyedWithSettings(
                "preciseHearts", false, "", PersonalConfig.PreciseHeartBar.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings MERGED_BLOCK_OUTLINES = new ConfigBooleanHotkeyedWithSettings(
                "mergedBlockOutlines", false, "", PersonalConfig.MergedBlockOutlines.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings REMEMBER_MY_TXT = new ConfigBooleanHotkeyedWithSettings(
                "optionsMemory", false, "", PersonalConfig.OptionsKeepUnknown.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_USING_ITEM_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoUsingItemSlowdown", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_SNEAK_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoSneakSlowdown", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_FLUID_PUSH = new ConfigBooleanHotkeyed(
                "moveRuleNoFluidPush", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_COBWEB_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoCobwebSlowdown", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_ICE_SLIPPERINESS = new ConfigBooleanHotkeyed(
                "moveRuleNoIceSlipperiness", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_SOUL_SAND_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoSoulSandSlowdown", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings MOVE_RULE_NO_HONEY_SLOWDOWN = new ConfigBooleanHotkeyedWithSettings(
                "moveRuleNoHoneySlowdown", false, "", PersonalConfig.MoveRuleHoney.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings MOVE_RULE_NO_SLIME_SLOWDOWN = new ConfigBooleanHotkeyedWithSettings(
                "moveRuleNoSlimeSlowdown", false, "", PersonalConfig.MoveRuleSlime.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_BERRY_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoBerrySlowdown", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_JUMP_DELAY = new ConfigBooleanHotkeyed(
                "moveRuleNoJumpDelay", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PERSISTENT_INVENTORY_SEARCH = new ConfigBooleanHotkeyedWithSettings(
                "inventorySearchMemory", false, "", PersonalConfig.InventorySearchMemory.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings STACKED_STATUS_BARS = new ConfigBooleanHotkeyedWithSettings(
                "stackedBars", false, "", PersonalConfig.StackedStatusBars.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ARMOR_DETAIL = new ConfigBooleanHotkeyedWithSettings(
                "armorDetailBars", false, "", PersonalConfig.ArmorDetail.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings LEAVE_MY_BARS_ALONE = new ConfigBooleanHotkeyedWithSettings(
                "ridingBarsKeeper", false, "",
                PersonalConfig.RidingBarsConfig.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings BLOCK_IMMATURE_CROP_BREAKING = new ConfigBooleanHotkeyedWithSettings(
                "cropBreakGuardBreaking", false, "", PersonalConfig.CropBreakGuard.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings EYE_STRONGHOLD_FINDER = new ConfigBooleanHotkeyedWithSettings(
                "eyeStrongholdFinder", false, "", PersonalConfig.EyeStrongholdFinder.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ENTITY_COUNT_DISPLAY = new ConfigBooleanHotkeyedWithSettings(
                "entityCountDisplay", false, "", PersonalConfig.EntityCount.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings SLEEP_MONSTER_HIGHLIGHT = new ConfigBooleanHotkeyedWithSettings(
                "sleepMonsterHighlight", false, "", PersonalConfig.SleepMonsterHighlight.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ARMOR_TRANSPARENCY = new ConfigBooleanHotkeyedWithSettings(
                "armorSeeThrough", false, "", PersonalConfig.ArmorSeeThrough.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings NO_FALL_DAMAGE = new ConfigBooleanHotkeyedWithSettings(
                "noFallDamage", false, "", PersonalConfig.LocalFlight.NoFall.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings CLIENT_FLIGHT = new ConfigBooleanHotkeyedWithSettings(
                "localFlight", false, "", PersonalConfig.LocalFlight.Flight.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings NO_DRIFT_MOMENTUM = new ConfigBooleanHotkeyedWithSettings(
                "noDriftMomentum", false, "", PersonalConfig.NoDriftMomentum.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_FARMER = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoFarmer", false, "", PersonalConfig.FarmCropRunner.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_WEED = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoWeed", false, "", PersonalConfig.FarmWeedRunner.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_FEED = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoFeed", false, "", PersonalConfig.FarmFeedRunner.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_SHEAR = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoShear", false, "", PersonalConfig.FarmShearRunner.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_FISHING = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoFishing", false, "", PersonalConfig.FarmFishingRunner.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ENCHANT_TABLE_AUTO_LAPIS = new ConfigBooleanHotkeyedWithSettings(
                "enchantTableAutoLapis", false, "", PersonalConfig.EnchantTableAutoLapis.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ELYTRA_TRAIL = new ConfigBooleanHotkeyedWithSettings(
                "wingTrail", false, "", PersonalConfig.WingTrail.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PRECISE_SLAB_BREAKING = new ConfigBooleanHotkeyedWithSettings(
                "preciseSlabBreaking", false, "", PersonalConfig.PreciseSlabBreaking.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ELYTRA_DURABILITY = new ConfigBooleanHotkeyedWithSettings(
                "elytraDurability", false, "", PersonalConfig.ElytraDurability.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PIGLIN_GOLD_ARMOR = new ConfigBooleanHotkeyedWithSettings(
                "piglinGoldArmor", false, "", PersonalConfig.PiglinGoldArmor.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings UNLOCKED_CAMERA = new ConfigBooleanHotkeyedWithSettings(
                "unlockedCamera", false, "", PersonalConfig.UnlockedCamera.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings CLICK_THROUGH_BLOCKS = new ConfigBooleanHotkeyedWithSettings(
                "signClickThrough", false, "", PersonalConfig.SignClickThrough.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ELYTRA_BOUNCE = new ConfigBooleanHotkeyedWithSettings(
                "elytraBounce", false, "", PersonalConfig.ElytraBounce.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings CAMERA_OFFSET = new ConfigBooleanHotkeyedWithSettings(
                "cameraOffset", false, "", PersonalConfig.CameraOffset.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings CAMERA_DISTANCE = new ConfigBooleanHotkeyedWithSettings(
                "cameraTweaks", false, "", PersonalConfig.CameraDistance.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings BLOCK_ENTITY_CULLING = new ConfigBooleanHotkeyedWithSettings(
                "blockEntityCulling", false, "", PersonalConfig.BlockEntityCulling.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedRequired TEXTURE_OPTIMIZATION = new ConfigBooleanHotkeyedRequired(
                "textureOptimization",
                false,
                "",
                ImmutableList.of(),
                "",
                "sodium",
                "fabric-api")
        {
            {
                this.apply(PREFIX);
            }
        };

        public static final ConfigBooleanHotkeyed FORCE_CRIT = new ConfigBooleanHotkeyed(
                "forceCrit", false, "",
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings BLOCK_EXPLOIT_PROBE = new ConfigBooleanHotkeyedWithSettings(
                "blockExploitProbe", false, "", PersonalConfig.ExploitProbe.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings MANUAL_PISTON_FORCE_BREAK = new ConfigBooleanHotkeyedWithSettings(
                "manualPistonForceBreak", false, "", PersonalConfig.ManualPistonForceBreak.OPTIONS,
                "")
                .apply(PREFIX);



        public static final ConfigBooleanHotkeyedWithSettings CONTAINER_FILL = new ConfigBooleanHotkeyedWithSettings(
                "containerFill", false, "", ContainerFillConfig.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings AREA_FILL = new ConfigBooleanHotkeyedWithSettings(
                "areaFill", false, "", AreaFillConfig.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed SHOW_MINING_TIME = new ConfigBooleanHotkeyed(
                "showMiningTime", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings BLOCK_HIGHLIGHT_TEST =
                new ConfigBooleanHotkeyedWithSettings(
                        "blockHighlightTest", false, "", PersonalConfig.BlockHighlightTest.OPTIONS,
                        "")
                        .apply(PREFIX);

        public static final ConfigBoolean SHOW_EXAMPLE_TAB = new ConfigBoolean(
                "showExampleTab", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean YACL_STYLE = new ConfigBoolean(
                "yaclStyleConfig", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean EDIT_MODE_ALL_MALILIB = new ConfigBoolean(
                "editModeAllMalilib", true,
                "")
                .apply(PREFIX);

        public static final ConfigHotkeyWithSettings EDIT_MODE = new ConfigHotkeyWithSettings(
                "editMode", "F7",
                KeybindSettings.create(KeybindSettings.Context.ANY, KeyAction.PRESS, false, false, false, true),
                ImmutableList.of(EDIT_MODE_ALL_MALILIB),
                "")
                .apply(PREFIX);

        public static final ConfigBoolean SHOW_TEST_PROJECTS = new ConfigBoolean(
                "showTestProjects", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings THRESHOLD_MINING = new ConfigBooleanWithSettings(
                "thresholdMining", false,
                ImmutableList.of(ink.xiuming.xtweak.feature.ThresholdMining.THRESHOLD_PERCENT),
                "")
                .apply(PREFIX);


        public static final ConfigBooleanWithSettings CRASH_GUARD = new ConfigBooleanWithSettings(
                "crashGuard", false,
                ImmutableList.of(ink.xiuming.xtweak.feature.fix.CrashGuard.REPRISE_DISTANCE),
                "")
                .apply(PREFIX);


        public static final ConfigBoolean SHOW_HIDDEN = new ConfigBoolean(
                "showHiddenOptions", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean MIXIN_SELF_CHECK = new ConfigBoolean(
                "mixinSelfCheck", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings LOG_LEVEL = new ConfigBooleanWithSettings(
                "logLevel", true, PersonalConfig.Debug.OPTIONS,
                "")
                .apply(PREFIX);


        public static final ConfigBooleanHotkeyedWithSettings ITEM_FRAME_OPTIMIZATION = new ConfigBooleanHotkeyedWithSettings(
                "itemFrameOptimization", false, "", PersonalConfig.ItemFrameOptimization.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed DISABLE_CONNECTION_TIMEOUT = new ConfigBooleanHotkeyed(
                "disableConnectionTimeout", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed DISABLE_PACKET_KICK = new ConfigBooleanHotkeyed(
                "disablePacketKick", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed FORCE_JOIN_SERVER = new ConfigBooleanHotkeyed(
                "forceJoinServer", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed DISABLE_NETWORK_PROTOCOL_ERROR = new ConfigBooleanHotkeyed(
                "disableNetworkProtocolError", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedRequired OPT_MINI_HUD = new ConfigBooleanHotkeyedRequired(
                "optMiniHud", false, "", ImmutableList.of(),
                "",
                "minihud")
        {
            {
                this.apply(PREFIX);
            }
        };

        public static final ConfigBooleanHotkeyedRequired ASYNC_LITEMATICA_LOAD = new ConfigBooleanHotkeyedRequired(
                "asyncLitematicaLoad", false, "", ImmutableList.of(),
                "",
                "litematica")
        {
            {
                this.apply(PREFIX);
            }
        };

        public static final ConfigBooleanHotkeyed IRIS_DEBUG_PIPELINE_FIX = new ConfigBooleanHotkeyed(
                "irisDebugPipelineFix", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed CREATIVE_NO_BLOCK_COLLISION = new ConfigBooleanHotkeyed(
                "creativeNoBlockCollision", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed DOUBLE_CLICK_RESTORE_FIX = new ConfigBooleanHotkeyed(
                "doubleClickRestoreFix", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed KEYBIND_REPEAT_FIX = new ConfigBooleanHotkeyed(
                "keybindRepeatFix", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings HOLD_TO_DROP_FIX = new ConfigBooleanWithSettings(
                "holdToDropFix", false,
                PersonalConfig.HoldToDropFix.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PISTON_FORCE_BREAK = new ConfigBooleanHotkeyedWithSettings(
                "pistonForceBreak", false, "", PersonalConfig.PistonForceBreak.OPTIONS,
                "")
                .apply(PREFIX);


        public static final ConfigBooleanHotkeyedWithSettings HIGHLIGHT_STYLE = new ConfigBooleanHotkeyedWithSettings(
                "highlightStyle", true, "", PersonalConfig.HighlightStyle.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyed EMBEDDED_BLOCK_OVERLAY = new ConfigBooleanHotkeyed(
                "embeddedBlockOverlay", false, "",
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings FIRE_OVERLAY = new ConfigBooleanWithSettings(
                "fireOverlay", false, PersonalConfig.OverlayModify.FIRE_OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings PUMPKIN_OVERLAY = new ConfigBooleanWithSettings(
                "pumpkinOverlay", false, PersonalConfig.OverlayModify.PUMPKIN_OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings OVERLAY_MODIFY = new ConfigBooleanWithSettings(
                "overlayModify", true,
                java.util.List.<IConfigBase>of(EMBEDDED_BLOCK_OVERLAY, FIRE_OVERLAY, PUMPKIN_OVERLAY),
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedRequired ITEMSCROLLER_CREATIVE_COMPAT =
                new ConfigBooleanHotkeyedRequired(
                        "itemScrollerCreativeCompat", true, "", ImmutableList.of(),
                        "",
                        "itemscroller")
                {
                    {
                        this.apply(PREFIX);
                    }
                };

        public static final ConfigBooleanHotkeyedRequired SURVIVAL_TOOL_MODES = new ConfigBooleanHotkeyedRequired(
                "survivalProjectionTools", false, "", ImmutableList.of(),
                "",
                "litematica")
        {
            {
                this.apply(PREFIX);
            }
        };

        public static final ConfigBooleanWithSettings TELEPORT_FADE = new ConfigBooleanWithSettings(
                "teleportFade", false,
                PersonalConfig.TeleportFade.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean GL_ERROR_LOG_FILTER = new ConfigBoolean(
                "glErrorLogFilter", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean STONECUTTER_CLICK_SOUND_FIX = new ConfigBoolean(
                "stonecutterClickSoundFix", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean BOOK_PAGE_LIMIT_SOUND_FIX = new ConfigBoolean(
                "bookPageLimitSoundFix", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings BOOK_CENTER = new ConfigBooleanWithSettings(
                "bookCenter", false,
                ImmutableList.of(ink.xiuming.xtweak.feature.fix.BookCenter.SCALE_PERCENT),
                "")
                .apply(PREFIX);

        public static final ConfigBoolean TNT_IGNITE_SOUND_FIX = new ConfigBoolean(
                "tntIgniteSoundFix", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean SHIELD_INTERACTION_FIX = new ConfigBoolean(
                "shieldInteractionFix", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings DRAGON_EGG_TELEPORT_HIGHLIGHT = new ConfigBooleanWithSettings(
                "dragonEggTeleportHighlight", false, PersonalConfig.DragonEggTeleportHighlight.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean STORAGE_LOAD_ACCEL = new ConfigBoolean(
                "storageLoadAccel", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean SPEAR_INTERACTION_FIX = new ConfigBoolean(
                "spearInteractionFix", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings ENTITY_SCALE_GUARD = new ConfigBooleanWithSettings(
                "entityScaleGuard", false,
                PersonalConfig.EntityScaleGuard.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings GUI_USE_FIX = new ConfigBooleanWithSettings(
                "guiUseFix", false,
                PersonalConfig.GuiUseFix.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings CROSSBOW_NO_COOLDOWN = new ConfigBooleanWithSettings(
                "crossbowNoCooldown", false,
                PersonalConfig.CrossbowNoCooldown.OPTIONS,
                "")
                .apply(PREFIX);


        public static final ConfigBooleanHotkeyedWithSettings SEARCH_BACKPACK = new ConfigBooleanHotkeyedWithSettings(
                "searchBackpack", true, "", ImmutableList.of(),
                "")
                .apply(PREFIX);

        public static final ConfigOptionList SHULKER_PRE_SUPPLY_MODE = new ConfigOptionList(
                "shulkerPreSupplyMode", ConfigEnums.PreSupplyThresholdMode.DYNAMIC,
                "")
                .apply(PREFIX);

        public static final ConfigInteger SHULKER_PRE_SUPPLY_THRESHOLD = new ConfigInteger(
                "shulkerPreSupplyThreshold", 32, 1, 576, true,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings SHULKER_EXTRACT = new ConfigBooleanHotkeyedWithSettings(
                "shulkerExtract", false, "", ImmutableList.of(SHULKER_PRE_SUPPLY_MODE, SHULKER_PRE_SUPPLY_THRESHOLD),
                "")
                .apply(PREFIX);

        public static final ConfigBooleanWithSettings GLOBAL_SUPPLY = new ConfigBooleanWithSettings(
                "globalItemSupply", true,
                ImmutableList.of(SEARCH_BACKPACK, SHULKER_EXTRACT),
                "")
                .apply(PREFIX);

        public static final ConfigBoolean LPCTOOLS_QUICK_SHULKER = new ConfigBoolean(
                "lpctoolsQuickShulker", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ENCHANT_GLINT = new ConfigBooleanHotkeyedWithSettings(
                "enchantGlint", false, "", PersonalConfig.EnchantGlint.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings HAND_TRANSPARENCY = new ConfigBooleanHotkeyedWithSettings(
                "handTransparency", false, "", PersonalConfig.HandTransparency.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean FAST_QUIT = new ConfigBoolean(
                "fastQuit", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean LAN_SERVUX = new ConfigBoolean(
                "lanServux", false,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean STACK_DEOBFUSCATOR = new ConfigBoolean(
                "stackDeobfuscator", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings TNT_TIMER = new ConfigBooleanHotkeyedWithSettings(
                "tntTimer", false, "", PersonalConfig.TntTimer.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBoolean ARMOR_TRIM_ITEM_FIX = new ConfigBoolean(
                "armorTrimItemFix", false,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings BOOKSHELF_PREVIEW = new ConfigBooleanHotkeyedWithSettings(
                "bookshelfPreview", false, "", PersonalConfig.BookshelfPreview.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ENTITY_RENDER_OPTIMIZATION = new ConfigBooleanHotkeyedWithSettings(
                "entityRenderOptimization", false, "", PersonalConfig.EntityRenderOptimization.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings ASYNC_PARTICLES = new ConfigBooleanHotkeyedWithSettings(
                "asyncParticles", false, "", PersonalConfig.AsyncParticles.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings QUICK_PACK = new ConfigBooleanHotkeyedWithSettings(
                "packIndexCache", false, "", PersonalConfig.QuickPack.OPTIONS,
                "").apply(PREFIX);


        public static final ConfigBooleanHotkeyedWithSettings THREAD_TWEAK = new ConfigBooleanHotkeyedWithSettings(
                "threadTweak", false, "", PersonalConfig.ThreadTweak.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings SERVER_PINGER_FIX = new ConfigBooleanHotkeyedWithSettings(
                "serverPingerFix", false, "", PersonalConfig.ServerPingerFix.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings LAZY_DFU = new ConfigBooleanHotkeyedWithSettings(
                "startupOptimization", false, "", PersonalConfig.LazyDfu.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PERFORMANCE_HUD = new ConfigBooleanHotkeyedWithSettings(
                "performanceHud", false, "", PersonalConfig.PerformanceHud.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings SPECIAL_MOVEMENT = new ConfigBooleanHotkeyedWithSettings(
                "specialMovement", false, "",
                ImmutableList.<IConfigBase>builder()
                        .addAll(PersonalConfig.SpecialMovement.OPTIONS)
                        .add(MULTI_DIRECTIONAL_MOVEMENT)
                        .add(STEP_HEIGHT)
                        .add(EXTRA_CLIMBABLE)
                        .add(CLIMB_ACCELERATION)
                        .add(SHALLOW_SWIMMING)
                        .add(MOVE_RULE_NO_JUMP_DELAY)
                        .build(),
                "").apply(PREFIX);



        public static final ConfigBooleanHotkeyedWithSettings ITEM_INSTANCING = new ConfigBooleanHotkeyedWithSettings(
                "itemInstancing", true, "", PersonalConfig.ItemInstancingSettings.OPTIONS,
                "").apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings PVP_BLOCKING = new ConfigBooleanHotkeyedWithSettings(
                "shieldStance", false, "", PersonalConfig.ShieldStance.OPTIONS,
                "")
                .apply(PREFIX);

        public static final ConfigBooleanHotkeyedWithSettings MALILIB_SMOOTH_SCROLL = new ConfigBooleanHotkeyedWithSettings(
                "malilibTweaks", true, "", PersonalConfig.MalilibSmoothScroll.OPTIONS,
                "")
                .apply(PREFIX);

        /** 强行崩溃：开启后用 JVM halt 直接结束，任何崩溃拦截都接不住；关闭则走常规崩溃流程。 */
        public static final ConfigBoolean CRASH_TEST_FORCE = new ConfigBoolean(
                "crashTestForce", false,
                "").apply(PREFIX);

        /** 调试：点一下立刻崩溃，用来测试崩溃拦截与恢复流程。 */
        public static final ink.xiuming.xtweak.options.ConfigActionButton CRASH_TEST =
                new ink.xiuming.xtweak.options.ConfigActionButton(
                        "crashTest", "", "xtweak.gui.button.crashTest",
                        java.util.List.<IConfigBase>of(CRASH_TEST_FORCE))
                        .action(() ->
                        {
                            System.out.println("[X-Tweak] crashTest: 按钮已点击，下一帧抛异常");

                            if (net.minecraft.client.Minecraft.getInstance().player != null)
                            {
                                net.minecraft.client.Minecraft.getInstance().player.displayClientMessage(
                                        net.minecraft.network.chat.Component.literal("[X-Tweak] crashTest 已触发，下一帧崩溃"),
                                        false);
                            }

                            if (CRASH_TEST_FORCE.getBooleanValue())
                            {
                                System.out.println("[X-Tweak] crashTest: 强行崩溃（halt），崩溃拦截无法接管");
                                Runtime.getRuntime().halt(1);
                                return;
                            }

                            // 常规崩溃：走原版 F3+C 同款链路，可被崩溃拦截类模组接管
                            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                            mc.emergencySaveAndCrash(new net.minecraft.CrashReport(
                                    "X-Tweak 调试崩溃（由「触发崩溃测试」触发）",
                                    new IllegalStateException("调试用异常：验证崩溃处理链路")));
                        })
                        .apply(PREFIX);

        /** 投影增强（与 Litematica 联动）：防误放、选区覆盖、列表预览。 */
        public static final ConfigBoolean LITEMATICA_EASY_PLACE_GUARD = new ConfigBoolean(
                "litematicaEasyPlaceGuard", false,
                "").apply(PREFIX);

        /** 保存投影时文件名重复就直接覆盖，不再要求按住 Shift。 */
        public static final ConfigBoolean LITEMATICA_DEFAULT_OVERWRITE = new ConfigBoolean(
                "litematicaDefaultOverwrite", false,
                "").apply(PREFIX);

        /** 投影增强：带总开关的分组（行首开关 + 右侧展开）。 */
        public static final ConfigOptionList LITEMATICA_PREVIEW_TYPE = new ConfigOptionList(
                "litematicaPreviewType", SchematicPreviewType.LIST, "").apply(PREFIX);
        public static final ConfigInteger LITEMATICA_PREVIEW_ENTRY_GAP_X = new ConfigInteger(
                "litematicaPreviewEntryGapX", 2, 0, 10, "").apply(PREFIX);
        public static final ConfigInteger LITEMATICA_PREVIEW_ENTRY_GAP_Y = new ConfigInteger(
                "litematicaPreviewEntryGapY", 2, 0, 10, "").apply(PREFIX);
        public static final ConfigInteger LITEMATICA_PREVIEW_LIST_ENTRY_HEIGHT = new ConfigInteger(
                "litematicaPreviewListEntryHeight", 15, 10, 80, "").apply(PREFIX);
        public static final ConfigInteger LITEMATICA_PREVIEW_LIST_PREVIEW_ENTRY_HEIGHT = new ConfigInteger(
                "litematicaPreviewListPreviewEntryHeight", 35, 15, 80, "").apply(PREFIX);
        public static final ConfigDouble LITEMATICA_PREVIEW_TILE_HEIGHT_RATIO = new ConfigDouble(
                "litematicaPreviewTileHeightRatio", 1.0D, 0.3D, 5.0D, "").apply(PREFIX);
        public static final ConfigInteger LITEMATICA_PREVIEW_MAX_VOLUME = new ConfigInteger(
                "litematicaPreviewMaxVolume", 125000, 0, Integer.MAX_VALUE, "").apply(PREFIX);
        public static final ConfigBoolean LITEMATICA_PREVIEW_RENDER_TILE = new ConfigBoolean(
                "litematicaPreviewRenderTile", true, "").apply(PREFIX);
        public static final ConfigDouble LITEMATICA_PREVIEW_FOV = new ConfigDouble(
                "litematicaPreviewFov", 50.0D, 30.0D, 100.0D, "").apply(PREFIX);
        public static final ConfigDouble LITEMATICA_PREVIEW_ROTATION_Y = new ConfigDouble(
                "litematicaPreviewRotationY", -45.0D, -180.0D, 180.0D, "").apply(PREFIX);
        public static final ConfigDouble LITEMATICA_PREVIEW_ROTATION_X = new ConfigDouble(
                "litematicaPreviewRotationX", 30.0D, -90.0D, 90.0D, "").apply(PREFIX);
        public static final ConfigBooleanWithSettings LITEMATICA_PREVIEW = new ConfigBooleanWithSettings(
                "litematicaPreview", false,
                java.util.List.<IConfigBase>of(LITEMATICA_PREVIEW_TYPE, LITEMATICA_PREVIEW_ENTRY_GAP_X,
                        LITEMATICA_PREVIEW_ENTRY_GAP_Y, LITEMATICA_PREVIEW_LIST_ENTRY_HEIGHT,
                        LITEMATICA_PREVIEW_LIST_PREVIEW_ENTRY_HEIGHT, LITEMATICA_PREVIEW_TILE_HEIGHT_RATIO,
                        LITEMATICA_PREVIEW_MAX_VOLUME, LITEMATICA_PREVIEW_RENDER_TILE, LITEMATICA_PREVIEW_FOV,
                        LITEMATICA_PREVIEW_ROTATION_Y, LITEMATICA_PREVIEW_ROTATION_X),
                "")
                .apply(PREFIX);
        public static final ConfigBooleanWithSettings LITEMATICA_PLUS_GROUP = new ConfigBooleanWithSettings(
                "litematicaPlus", true,
                java.util.List.<IConfigBase>of(LITEMATICA_EASY_PLACE_GUARD, LITEMATICA_DEFAULT_OVERWRITE, LITEMATICA_PREVIEW),
                "")
                .apply(PREFIX);

        /** 预览子项按当前预览类型显示：列表类只留条目高度，瓦片类只留瓦片参数。 */
        private static final boolean PREVIEW_VISIBILITY_REGISTERED = registerPreviewVisibility();

        private static boolean registerPreviewVisibility()
        {
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_ENTRY_GAP_X,
                    () -> previewType().isList());
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_ENTRY_GAP_Y,
                    () -> previewType().isList());
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_LIST_ENTRY_HEIGHT,
                    () -> previewType() == SchematicPreviewType.LIST);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_LIST_PREVIEW_ENTRY_HEIGHT,
                    () -> previewType() == SchematicPreviewType.LIST_PREVIEW);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_TILE_HEIGHT_RATIO,
                    () -> previewType().isTile());
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_RENDER_TILE,
                    () -> previewType().isTile());
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_FOV,
                    () -> previewType().hasPreview());
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_ROTATION_Y,
                    () -> previewType().hasPreview());
            ink.xiuming.xtweak.options.ConfigVisibility.register(LITEMATICA_PREVIEW_ROTATION_X,
                    () -> previewType().hasPreview());

            return true;
        }

        private static SchematicPreviewType previewType()
        {
            Object value = LITEMATICA_PREVIEW_TYPE.getOptionListValue();
            return value instanceof SchematicPreviewType type ? type : SchematicPreviewType.LIST;
        }

        public static final java.util.List<IConfigBase> OPTIONS = new java.util.ArrayList<>(java.util.List.of(
                PLUGINS,
                HIGHLIGHT_STYLE,
                BREAK_FREE,
                BOAT_VIEW_360,
                STACK_RENDER,
                ENTITY_EYE_LINE,
                NIGHT_VISION_FADE,
                SCREENSHOT_TO_CLIPBOARD,
                FAST_SCROLLING,
                NO_COMMAND_CONFIRM,
                CENTERED_CROSSHAIR,
                CLIENT_HARVEST,
                MOD_LIST_MEMORY,
                CLIMBABLE_NO_SLOWDOWN,
                LADDER_AUTO_HANG,
                ATTACK_CAN_SPRINT,
                FREESTYLE,
                BUTTON_FIX,
                NO_PACK_COMPAT_CHECK,
                ITEM_ENTITY_STYLE,
                FORCE_CLOSE_LOADING_SCREEN,
                AXOLOTL_BUCKET_FIX,
                PARTIAL_HEARTS,
                MERGED_BLOCK_OUTLINES,
                REMEMBER_MY_TXT,
                MOVE_RULE_NO_USING_ITEM_SLOWDOWN,
                MOVE_RULE_NO_SNEAK_SLOWDOWN,
                MOVE_RULE_NO_FLUID_PUSH,
                MOVE_RULE_NO_COBWEB_SLOWDOWN,
                MOVE_RULE_NO_ICE_SLIPPERINESS,
                MOVE_RULE_NO_SOUL_SAND_SLOWDOWN,
                MOVE_RULE_NO_HONEY_SLOWDOWN,
                MOVE_RULE_NO_SLIME_SLOWDOWN,
                MOVE_RULE_NO_BERRY_SLOWDOWN,
                PERSISTENT_INVENTORY_SEARCH,
                MALILIB_SMOOTH_SCROLL,
                PVP_BLOCKING,
                STACKED_STATUS_BARS,
                ARMOR_DETAIL,
                LEAVE_MY_BARS_ALONE,
                BLOCK_IMMATURE_CROP_BREAKING,
                EYE_STRONGHOLD_FINDER,
                ENTITY_COUNT_DISPLAY,
                SLEEP_MONSTER_HIGHLIGHT,
                ARMOR_TRANSPARENCY,
                NO_FALL_DAMAGE,
                CLIENT_FLIGHT,
                NO_DRIFT_MOMENTUM,
                AUTO_HARVEST_FARMER,
                AUTO_HARVEST_WEED,
                AUTO_HARVEST_FEED,
                AUTO_HARVEST_SHEAR,
                AUTO_HARVEST_FISHING,
                ENCHANT_TABLE_AUTO_LAPIS,
                ELYTRA_TRAIL,
                PRECISE_SLAB_BREAKING,
                ELYTRA_DURABILITY,
                PIGLIN_GOLD_ARMOR,
                UNLOCKED_CAMERA,
                CLICK_THROUGH_BLOCKS,
                ELYTRA_BOUNCE,
                CAMERA_OFFSET,
                CAMERA_DISTANCE,
                BLOCK_ENTITY_CULLING,
                TEXTURE_OPTIMIZATION,
                FORCE_CRIT,
                BLOCK_EXPLOIT_PROBE,
                PISTON_FORCE_BREAK,
                MANUAL_PISTON_FORCE_BREAK,
                CONTAINER_FILL,
                AREA_FILL,
                SHOW_MINING_TIME,
                BLOCK_HIGHLIGHT_TEST,
                SHOW_EXAMPLE_TAB,
                SHOW_TEST_PROJECTS,
                MIXIN_SELF_CHECK,
                CRASH_TEST,
                // 彩蛋暂时下线：配置项保留（存档兼容），但不再出现在界面里。
                LITEMATICA_PLUS_GROUP,
                SHOW_HIDDEN,
                LPCTOOLS_QUICK_SHULKER,
                YACL_STYLE,
                EDIT_MODE,
                THRESHOLD_MINING,
                CRASH_GUARD,
                LOG_LEVEL,
                ITEM_FRAME_OPTIMIZATION,
                DISABLE_CONNECTION_TIMEOUT,
                DISABLE_PACKET_KICK,
                FORCE_JOIN_SERVER,
                DISABLE_NETWORK_PROTOCOL_ERROR,
                OPT_MINI_HUD,
                ASYNC_LITEMATICA_LOAD,
                IRIS_DEBUG_PIPELINE_FIX,
                CREATIVE_NO_BLOCK_COLLISION,
                DOUBLE_CLICK_RESTORE_FIX,
                KEYBIND_REPEAT_FIX,
                HOLD_TO_DROP_FIX,
                ITEMSCROLLER_CREATIVE_COMPAT,
                OVERLAY_MODIFY,
                SURVIVAL_TOOL_MODES,
                TELEPORT_FADE,
                GL_ERROR_LOG_FILTER,
                STORAGE_LOAD_ACCEL,
                SPEAR_INTERACTION_FIX,
                ENTITY_SCALE_GUARD,
                GUI_USE_FIX,
                STONECUTTER_CLICK_SOUND_FIX,
                BOOK_PAGE_LIMIT_SOUND_FIX,
                BOOK_CENTER,
                TNT_IGNITE_SOUND_FIX,
                SHIELD_INTERACTION_FIX,
                DRAGON_EGG_TELEPORT_HIGHLIGHT,
                CROSSBOW_NO_COOLDOWN,
                GLOBAL_SUPPLY,
                ENCHANT_GLINT,
                HAND_TRANSPARENCY,
                FORCE_SPRINT,
                FAST_QUIT,
                LAN_SERVUX,
                STACK_DEOBFUSCATOR,
                TNT_TIMER,
                ARMOR_TRIM_ITEM_FIX,
                ITEM_INSTANCING,
                ASYNC_PARTICLES,
                BOOKSHELF_PREVIEW,
                SPECIAL_MOVEMENT,
                ENTITY_RENDER_OPTIMIZATION,
                QUICK_PACK,
                THREAD_TWEAK,
                SERVER_PINGER_FIX,
                LAZY_DFU,
                PERFORMANCE_HUD,
                PersonalConfig.ConfigProfiles.MANAGE
        ));

        static
        {
            ink.xiuming.xtweak.feature.piston.PistonForceBreak.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.piston.PistonForceBreak.registerCornerLifecycleTick();
            ink.xiuming.xtweak.feature.containerfill.ContainerFill.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.containerfill.ContainerFill.registerTickHandler();
            ink.xiuming.xtweak.feature.areafill.AreaFill.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.areafill.AreaFill.registerTickHandler();
            ink.xiuming.xtweak.feature.piston.PbBreaker.registerTickHandler();
            ink.xiuming.xtweak.feature.piston.PbQueue.registerTickHandler();
            ink.xiuming.xtweak.feature.debug.BlockHighlightTest.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.opt.OptAvailability.install();
            ink.xiuming.xtweak.options.ConfigCompanion.register(SHULKER_PRE_SUPPLY_MODE, SHULKER_PRE_SUPPLY_THRESHOLD);
            ink.xiuming.xtweak.options.ConfigAvailability.register(SHULKER_PRE_SUPPLY_THRESHOLD,
                    () -> SHULKER_PRE_SUPPLY_MODE.getOptionListValue()
                            == ConfigEnums.PreSupplyThresholdMode.MANUAL);

            // 隐藏开发者模式控制的项：污染（噪域彩蛋）与崩溃测试（含「强行崩溃」子项）。
            // 放在本类自己的静态块里，避免 Instance.<clinit> 提前触发 Features.<clinit> 打乱初始化顺序。
            DeveloperMode.hideUnlessEnabled(CRASH_TEST, CRASH_TEST_FORCE, MIXIN_SELF_CHECK, BLOCK_HIGHLIGHT_TEST,
                PersonalConfig.BlockHighlightTest.COLOR, PersonalConfig.BlockHighlightTest.PENETRATE,
                PersonalConfig.BlockHighlightTest.OUTLINE, PersonalConfig.BlockHighlightTest.FACE,
                PersonalConfig.BlockHighlightTest.CLEAR_ALL);
        }

        public static final ImmutableList<IConfigBase> HIDDEN_OPTIONS = ImmutableList.of(
                PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT,
                PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS,
                PersonalConfig.MalilibScrollMemory.SCROLL_AMOUNT,
                PersonalConfig.InventorySearchMemory.STORED_QUERY,
                PersonalConfig.ConfigFavorites.FAVORITE_IDS,
                PersonalConfig.ConfigFavorites.ONLY_FAVORITES,
                PersonalConfig.UiLayout.TAB_ORDER,
                PersonalConfig.UiLayout.HIDDEN_IDS,
                PersonalConfig.UiLayout.ORDER_IDS,
                PersonalConfig.UiLayout.CUSTOM_NAMES,
                PersonalConfig.UiLayout.CUSTOM_TOOLTIPS,
                PersonalConfig.UiLayout.CUSTOM_TAB_NAMES,
                PersonalConfig.UiLayout.CUSTOM_TAB_TOOLTIPS,
                PersonalConfig.UiLayout.CROSS_MOD_LAYOUT
        );
    }

    public static class Instance
    {
        public static final ConfigBoolean EXAMPLE_REQ_ALL_VERSIONS = new ConfigBoolean(
                "exampleRequirementAllVersions", false,
                "").apply(PREFIX);

        public static final ConfigBoolean EXAMPLE_REQ_FAKE_MOD = new ConfigBoolean(
                "exampleRequirementFakeMod", false,
                "").apply(PREFIX);
        public static final ConfigHotkeyedExampleGroup EXAMPLE_GROUP = new ConfigHotkeyedExampleGroup();

        public static final ConfigCurve CURVE = new ConfigCurve(
                "instanceCurve",
                "",
                Curve.defaultWallSpeed()).apply(PREFIX);

        public static final ConfigBoolean BOOL_SWITCH = new ConfigBoolean(
                "instanceBoolSwitch", false, "").apply(PREFIX);
        public static final ConfigHotkey HOTKEY_BIND = new ConfigHotkey(
                "instanceHotkeyBind", "", KeybindSettings.DEFAULT, "").apply(PREFIX);
        public static final ConfigBooleanHotkeyed BOOL_HOTKEYED = new ConfigBooleanHotkeyed(
                "instanceBoolHotkeyed", false, "", "").apply(PREFIX);
        public static final ConfigInteger INT_SLIDER = new ConfigInteger(
                "instanceIntSlider", 50, 0, 100, true, "").apply(PREFIX);
        public static final ConfigDouble DOUBLE_VALUE = new ConfigDouble(
                "instanceDoubleValue", 1.5, 0.0, 10.0, "").apply(PREFIX);
        public static final ConfigFloat FLOAT_VALUE = new ConfigFloat(
                "instanceFloatValue", 0.75f, 0.0f, 1.0f, "").apply(PREFIX);
        public static final ConfigString STRING_INPUT = new ConfigString(
                "instanceStringInput", "Hello, X-Tweak!", "").apply(PREFIX);
        public static final ConfigStringList STRING_LIST = new ConfigStringList(
                "instanceStringList",
                ImmutableList.of("minecraft:stone", "minecraft:dirt", "minecraft:grass_block"),
                "").apply(PREFIX);
        public static final ConfigOptionList OPTION_LIST = new ConfigOptionList(
                "instanceOptionList", ConfigEnums.ExampleOption.OPTION_A,
                "").apply(PREFIX);
        public static final ConfigColor COLOR_PICKER = new ConfigColor(
                "instanceColorPicker", "#FF00AAFF", "").apply(PREFIX);
        public static final ConfigLockedList LOCKED_LIST = new ConfigLockedList(
                "instanceLockedList", ItemLockedListType.INSTANCE,
                "").apply(PREFIX);


        public static final ConfigOptionList LIST_BLOCK_FILTER_MODE = new ConfigOptionList(
                "instanceListBlockFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_BLOCK = new ListConfigBase(
                "instanceListBlock",
                "方块列表 —— 图标 + 译名 + id；可搜索、可从方块表点选、可上下移动",
                ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of("minecraft:stone", "minecraft:oak_planks"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_BLOCK_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList LIST_BLOCK_TAG_FILTER_MODE = new ConfigOptionList(
                "instanceListBlockTagFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_BLOCK_TAG = new ListConfigBase(
                "instanceListBlockTag",
                "方块 / 标签列表 —— 条目可以是方块 id，也可以是 #minecraft:doors 这种方块标签",
                ListEntryKind.BLOCK_OR_TAG, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of("minecraft:iron_chain", "#minecraft:doors"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_BLOCK_TAG_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList LIST_ITEM_FILTER_MODE = new ConfigOptionList(
                "instanceListItemFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_ITEM = new ListConfigBase(
                "instanceListItem",
                "物品列表 —— 条目是物品注册名（与方块列表分开：有些物品没有对应方块）",
                ListEntryKind.ITEM, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of("minecraft:diamond", "minecraft:elytra"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_ITEM_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList LIST_ENTITY_FILTER_MODE = new ConfigOptionList(
                "instanceListEntityFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_ENTITY = new ListConfigBase(
                "instanceListEntity",
                "实体列表 —— 图标用刷怪蛋；没有刷怪蛋的实体（村民、盔甲架…）退回屏障方块",
                ListEntryKind.ENTITY, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of("minecraft:zombie", "minecraft:villager"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_ENTITY_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList LIST_PARTICLE_FILTER_MODE = new ConfigOptionList(
                "instanceListParticleFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_PARTICLE = new ListConfigBase(
                "instanceListParticle",
                "粒子列表 —— 顺便演示「逗号分隔字符串」的落盘格式；粒子贴图走原始贴图绘制",
                ListEntryKind.PARTICLE, ListConfigBase.ValueFormat.COMMA_STRING,
                ImmutableList.of("minecraft:flame", "minecraft:end_rod"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_PARTICLE_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList LIST_BIOME_FILTER_MODE = new ConfigOptionList(
                "instanceListBiomeFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_BIOME = new ListConfigBase(
                "instanceListBiome",
                "群系列表 —— 图标 + 译名 + id；候选来自本功能的群系表（群系不是注册表项）",
                ListEntryKind.BIOME, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of("minecraft:plains", "minecraft:desert"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_BIOME_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList LIST_STRUCTURE_FILTER_MODE = new ConfigOptionList(
                "instanceListStructureFilterMode", ConfigEnums.ListFilterMode.BLACKLIST,
                "")
                .apply(PREFIX);

        public static final ListConfigBase LIST_STRUCTURE = new ListConfigBase(
                "instanceListStructure",
                "结构列表 —— 条目是结构类型 id（如 village）；候选来自本功能的结构表",
                ListEntryKind.STRUCTURE, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of("village", "stronghold"))
                .withFilterMode(ListConfigBase.toggleOf(LIST_STRUCTURE_FILTER_MODE))
                .apply(PREFIX);

        public static final ConfigOptionList ICON_SIZE_MODE = new ConfigOptionList(
                "instanceIconSizeMode", ConfigEnums.ListIconSizeMode.AUTO,
                "")
                .apply(PREFIX);

        public static final ConfigDouble ICON_SIZE = new ConfigDouble(
                "instanceIconSize", 1.0D, 0.05D, 2.0D,
                "")
                .apply(PREFIX);

        static
        {
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_BIOME_FILTER_MODE, () -> false);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_STRUCTURE_FILTER_MODE, () -> false);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_BLOCK_FILTER_MODE, () -> false);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_BLOCK_TAG_FILTER_MODE, () -> false);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_ITEM_FILTER_MODE, () -> false);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_ENTITY_FILTER_MODE, () -> false);
            ink.xiuming.xtweak.options.ConfigVisibility.register(LIST_PARTICLE_FILTER_MODE, () -> false);

            ink.xiuming.xtweak.options.ConfigAvailability.register(ICON_SIZE,
                    () -> ICON_SIZE_MODE.getOptionListValue() == ConfigEnums.ListIconSizeMode.MANUAL);

            ink.xiuming.xtweak.options.ConfigCompanion.register(ICON_SIZE_MODE, ICON_SIZE);
        }

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                EXAMPLE_GROUP,
                CURVE,
                BOOL_SWITCH,
                HOTKEY_BIND,
                BOOL_HOTKEYED,
                INT_SLIDER,
                DOUBLE_VALUE,
                FLOAT_VALUE,
                STRING_INPUT,
                STRING_LIST,
                OPTION_LIST,
                COLOR_PICKER,
                LOCKED_LIST,
                LIST_BLOCK_FILTER_MODE,
                LIST_BLOCK,
                LIST_BLOCK_TAG_FILTER_MODE,
                LIST_BLOCK_TAG,
                LIST_ITEM_FILTER_MODE,
                LIST_ITEM,
                LIST_ENTITY_FILTER_MODE,
                LIST_ENTITY,
                LIST_PARTICLE_FILTER_MODE,
                LIST_PARTICLE,
                LIST_BIOME_FILTER_MODE,
                LIST_BIOME,
                LIST_STRUCTURE_FILTER_MODE,
                LIST_STRUCTURE,
                ICON_SIZE_MODE,
                ICON_SIZE
        );

        public static final class ConfigHotkeyedExampleGroup extends ConfigBooleanHotkeyedWithSettings
        {
            private ConfigHotkeyedExampleGroup()
            {
                super("exampleRequirementDemo", false, "",
                        ImmutableList.of(EXAMPLE_REQ_ALL_VERSIONS, EXAMPLE_REQ_FAKE_MOD),
                        "测试条件判断");
                this.apply(PREFIX);
            }
        }
    }
}
