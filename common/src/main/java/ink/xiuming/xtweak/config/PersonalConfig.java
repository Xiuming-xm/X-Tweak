package ink.xiuming.xtweak.config;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import ink.xiuming.xtweak.options.ConfigBooleanConflicting;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.config.options.ConfigStringList;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import ink.xiuming.xtweak.feature.piston.PbConfigButton;
import ink.xiuming.xtweak.feature.piston.PbFilterAdjust;
import ink.xiuming.xtweak.feature.piston.PbFilterAxis;
import ink.xiuming.xtweak.feature.piston.PbMode;
import ink.xiuming.xtweak.feature.piston.PbSharedConfig;
import ink.xiuming.xtweak.feature.piston.PbFilter;
import ink.xiuming.xtweak.feature.piston.PbSignalSource;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;
import ink.xiuming.xtweak.hud.HudAnchor;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.options.ConfigActionButton;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedWithSettings;
import ink.xiuming.xtweak.options.ConfigBooleanWithSettings;
import ink.xiuming.xtweak.options.ConfigCompanion;
import ink.xiuming.xtweak.options.ConfigGroup;
import ink.xiuming.xtweak.options.ConfigCurve;
import ink.xiuming.xtweak.options.ConfigHudLayout;
import ink.xiuming.xtweak.options.ConfigVisibility;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;

public class PersonalConfig
{
    public static class MultiDirectionalMovement
    {
        public static final ConfigBoolean CHEAT_MODE = new ConfigBoolean(
                "multiDirectionalCheatMode", false,
                "").apply("xtweak.config");

        public static final ConfigOptionList SETTING_TYPE = new ConfigOptionList(
                "multiDirectionalType", ConfigEnums.DirectionalSpeedSettingType.OMNI,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble MULTI_DIRECTIONAL_SHARED_SPEED = new ConfigDouble(
                "multiDirectionalSharedSpeed", 1.5D, 0.0, 10.0,
                "").apply("xtweak.config");

        public static final ConfigDouble FORWARD_MULTIPLIER = new ConfigDouble(
                "multiDirectionalForward", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble BACKWARD_MULTIPLIER = new ConfigDouble(
                "multiDirectionalBackward", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble LEFT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalLeft", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble RIGHT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalRight", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble FORWARD_LEFT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalForwardLeft", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble FORWARD_RIGHT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalForwardRight", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble BACKWARD_LEFT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalBackwardLeft", 2.0D, 0.0, 10.0, "").apply("xtweak.config");
        public static final ConfigDouble BACKWARD_RIGHT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalBackwardRight", 2.0D, 0.0, 10.0, "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                CHEAT_MODE, SETTING_TYPE, MULTI_DIRECTIONAL_SHARED_SPEED,
                FORWARD_MULTIPLIER, BACKWARD_MULTIPLIER, LEFT_MULTIPLIER, RIGHT_MULTIPLIER,
                FORWARD_LEFT_MULTIPLIER, FORWARD_RIGHT_MULTIPLIER,
                BACKWARD_LEFT_MULTIPLIER, BACKWARD_RIGHT_MULTIPLIER);

        static
        {
            ConfigVisibility.register(SETTING_TYPE, CHEAT_MODE::getBooleanValue);
            ConfigVisibility.register(MULTI_DIRECTIONAL_SHARED_SPEED, MultiDirectionalMovement::usesSharedDirectionSpeed);
            ConfigVisibility.register(FORWARD_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(BACKWARD_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(LEFT_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(RIGHT_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(FORWARD_LEFT_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(FORWARD_RIGHT_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(BACKWARD_LEFT_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
            ConfigVisibility.register(BACKWARD_RIGHT_MULTIPLIER, MultiDirectionalMovement::usesPerDirection);
        }

        private static boolean usesSharedDirectionSpeed()
        {
            return CHEAT_MODE.getBooleanValue()
                    && SETTING_TYPE.getOptionListValue() == ConfigEnums.DirectionalSpeedSettingType.OMNI;
        }

        private static boolean usesPerDirection()
        {
            return CHEAT_MODE.getBooleanValue()
                    && SETTING_TYPE.getOptionListValue() == ConfigEnums.DirectionalSpeedSettingType.DIRECTIONAL;
        }
    }

    public static class EntityStackConfig
    {
        public static final ConfigInteger THRESHOLD = new ConfigInteger(
                "entityStackingThreshold", 3, 2, 64,
                "").apply("xtweak.config");

        public static final ConfigDouble RADIUS = new ConfigDouble(
                "entityStackingRadius", 1.0D, 0.5, 32.0,
                "").apply("xtweak.config");

        public static final ConfigBoolean SEPARATE_SIZES = new ConfigBoolean(
                "entityStackingSeparateSizes", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean ITEMS_ONLY = new ConfigBoolean(
                "entityStackingItemsOnly", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean STACK_DIFFERENT_TYPES = new ConfigBoolean(
                "stackDifferentEntityTypes", false,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                THRESHOLD, RADIUS, SEPARATE_SIZES, ITEMS_ONLY, STACK_DIFFERENT_TYPES);
    }

    public static class NightVisionFade
    {
        public static final ConfigInteger FADE_SECONDS = new ConfigInteger(
                "nightVisionFadeSeconds", 5, 1, 60,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(FADE_SECONDS);
    }

    public static class BlockHighlightTest
    {
        public static final ConfigColor COLOR = new ConfigColor(
                "blockHighlightColor", "#FF00E5FF",
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean PENETRATE = new ConfigBoolean(
                "blockHighlightPenetrate", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean OUTLINE = new ConfigBoolean(
                "blockHighlightOutline", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean FACE = new ConfigBoolean(
                "blockHighlightFace", false,
                "")
                .apply("xtweak.config");

        public static final ConfigHotkey CLEAR_ALL = new ConfigHotkey(
                "blockHighlightClear", "",
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                COLOR, PENETRATE, OUTLINE, FACE, CLEAR_ALL);
    }

    public static class HighlightStyle
    {

        public static final ConfigColor SELECTION_COLOR = new ConfigColor(
                "highlightSelectionColor", "#FFFFFFFF",
                "").apply("xtweak.config");

        public static final ConfigDouble SELECTION_WIDTH = new ConfigDouble(
                "highlightSelectionWidth", 2.0D, 0.5D, 10.0D,
                "").apply("xtweak.config");

        public static final ConfigBoolean SELECTION_PENETRATE = new ConfigBoolean(
                "highlightSelectionPenetrate", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean SELECTION_FACE = new ConfigBoolean(
                "highlightSelectionFace", false,
                "").apply("xtweak.config");


        public static final ConfigColor WORKING_COLOR = new ConfigColor(
                "highlightWorkingColor", "#FF00E5FF",
                "").apply("xtweak.config");

        public static final ConfigDouble WORKING_WIDTH = new ConfigDouble(
                "highlightWorkingWidth", 2.0D, 0.5D, 10.0D,
                "").apply("xtweak.config");

        public static final ConfigBoolean WORKING_PENETRATE = new ConfigBoolean(
                "highlightWorkingPenetrate", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean WORKING_FACE = new ConfigBoolean(
                "highlightWorkingFace", false,
                "").apply("xtweak.config");


        public static final ConfigColor ERROR_COLOR = new ConfigColor(
                "highlightErrorColor", "#FFFF8C00",
                "").apply("xtweak.config");

        public static final ConfigDouble ERROR_WIDTH = new ConfigDouble(
                "highlightErrorWidth", 2.0D, 0.5D, 10.0D,
                "").apply("xtweak.config");

        public static final ConfigBoolean ERROR_PENETRATE = new ConfigBoolean(
                "highlightErrorPenetrate", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean ERROR_FACE = new ConfigBoolean(
                "highlightErrorFace", false,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SELECTION_COLOR, SELECTION_WIDTH, SELECTION_PENETRATE, SELECTION_FACE,
                WORKING_COLOR, WORKING_WIDTH, WORKING_PENETRATE, WORKING_FACE,
                ERROR_COLOR, ERROR_WIDTH, ERROR_PENETRATE, ERROR_FACE);
    }

    public static class FasterGuiScrolling
    {
        public static final ConfigInteger MULTIPLIER = new ConfigInteger(
                "fasterGuiScrollingMultiplier", 3, 2, 20,
                "").apply("xtweak.config");

        public static final ConfigHotkey HOTKEY = new ConfigHotkey(
                "fasterGuiScrollingHotkey", "",
                KeybindSettings.create(KeybindSettings.Context.ANY, fi.dy.masa.malilib.hotkeys.KeyAction.PRESS, false, false, false, true),
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MULTIPLIER, HOTKEY);
    }

    public static class ClientHarvest
    {
        public static final ConfigBoolean AUTO_SEED = new ConfigBoolean(
                "harvestAutoSeed", true,
                "").apply("xtweak.config");


        public static final ConfigBoolean AUTO_SWAP_BACK = new ConfigBoolean(
                "harvestSwapBack", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(AUTO_SEED, AUTO_SWAP_BACK);
    }

    public static class ModListScrollMemory
    {
        public static final ConfigDouble SCROLL_AMOUNT = new ConfigDouble(
                "modListScrollMemoryAmount", 772.0D, -1.0, 100000.0,
                "").apply("xtweak.config");
    }

    public static class MalilibScrollMemory
    {
        public static final ConfigStringList SCROLL_POSITIONS = new ConfigStringList(
                "malilibScrollMemoryPositions",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigDouble SCROLL_AMOUNT = new ConfigDouble(
                "malilibScrollMemoryScrollAmount", 12.0D, -1.0, 100000.0,
                "").apply("xtweak.config");
    }

    public static class MalilibSmoothScroll
    {
        public static final ConfigDouble SMOOTHNESS = new ConfigDouble(
                "malilibSmoothScrollSmoothness", 0.95D, 0.0D, 0.95D,
                "")
                .apply("xtweak.config");

        /** 平滑滚动：开关本身带展开，子项是平滑程度。 */
        public static final ConfigBooleanWithSettings SMOOTH_ENABLED = new ConfigBooleanWithSettings(
                "malilibSmoothScrollEnabled", true,
                ImmutableList.<IConfigBase>of(SMOOTHNESS),
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean SCROLL_MEMORY = new ConfigBoolean(
                "malilibScrollMemory", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean SEARCH_ENHANCE = new ConfigBoolean(
                "malilibSearchEnhance", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean CONFIG_FAVORITES = new ConfigBoolean(
                "malilibConfigFavorites", true,
                "")
                .apply("xtweak.config");

        /** 拖动滚动松手后的惯性。 */
        public static final ConfigBoolean DRAG_INERTIA = new ConfigBoolean(
                "malilibDragInertia", true,
                "")
                .apply("xtweak.config");

        /** 惯性强度：减速时间常数(毫秒)。越大滑得越远。 */
        public static final ConfigDouble DRAG_INERTIA_STRENGTH = new ConfigDouble(
                "malilibDragInertiaStrength", 220.0D, 40.0D, 600.0D,
                "")
                .apply("xtweak.config");

        /** 惯性速度上限(格/毫秒)。 */
        public static final ConfigDouble DRAG_INERTIA_MAX = new ConfigDouble(
                "malilibDragInertiaMaxSpeed", 0.5D, 0.05D, 2.0D,
                "")
                .apply("xtweak.config");

        /** 低于这个预计滑行距离就不触发惯性。 */
        public static final ConfigDouble DRAG_INERTIA_MIN = new ConfigDouble(
                "malilibDragInertiaMinDistance", 2.0D, 0.0D, 40.0D,
                "")
                .apply("xtweak.config");

        /** 惯性的减速曲线：横轴是滑行进度，纵轴是已滑行距离比例。 */
        public static final ConfigCurve DRAG_INERTIA_CURVE = new ConfigCurve(
                "malilibDragInertiaCurve",
                "",
                ink.xiuming.xtweak.math.Curve.defaultUiEase()).apply("xtweak.config");

        /** 拖动滚动：开关 + 它自己的惯性参数，惯性不再是平级项。 */
        public static final ConfigBooleanWithSettings DRAG_SCROLL = new ConfigBooleanWithSettings(
                "malilibDragScroll", true,
                ImmutableList.<IConfigBase>of(DRAG_INERTIA, DRAG_INERTIA_STRENGTH, DRAG_INERTIA_MAX,
                        DRAG_INERTIA_MIN, DRAG_INERTIA_CURVE),
                "")
                .apply("xtweak.config");

        /** 滚动修改：总开关 + 平滑滚动 / 拖动滚动 / 滚动位置记忆。 */
        public static final ConfigBooleanWithSettings SCROLL_MODS = new ConfigBooleanWithSettings(
                "malilibScroll", true,
                ImmutableList.<IConfigBase>of(SMOOTH_ENABLED, DRAG_SCROLL, SCROLL_MEMORY),
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SCROLL_MODS, SEARCH_ENHANCE, CONFIG_FAVORITES);

        static
        {
            ConfigAvailability.register(SMOOTH_ENABLED, SCROLL_MODS::getBooleanValue);
            ConfigAvailability.register(SMOOTHNESS, SMOOTH_ENABLED::getBooleanValue);
            ConfigAvailability.register(DRAG_SCROLL, SCROLL_MODS::getBooleanValue);
            ConfigAvailability.register(SCROLL_MEMORY, SCROLL_MODS::getBooleanValue);
            ConfigAvailability.register(DRAG_INERTIA, DRAG_SCROLL::getBooleanValue);
            ConfigAvailability.register(DRAG_INERTIA_STRENGTH, DRAG_SCROLL::getBooleanValue);
            ConfigAvailability.register(DRAG_INERTIA_MAX, DRAG_SCROLL::getBooleanValue);
            ConfigAvailability.register(DRAG_INERTIA_MIN, DRAG_SCROLL::getBooleanValue);
            ConfigAvailability.register(DRAG_INERTIA_CURVE, DRAG_SCROLL::getBooleanValue);
        }
    }

    public static class StepHeight
    {
        private static final double LOCKED_HEIGHT_NO_CHEAT = 1.0D;

        public static final ConfigBoolean CHEAT_MODE = new ConfigBoolean(
                "stepHeightCheatMode", false,
                "").apply("xtweak.config");

        public static final ConfigDouble HEIGHT = new ConfigDouble(
                "stepHeightValue", 1.0, 0.0, 5.0,
                "").apply("xtweak.config");

        public static final ConfigOptionList ACTIVE_WHEN = new ConfigOptionList(
                "stepHeightActiveWhen", ConfigEnums.StepHeightTiming.ALWAYS,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(CHEAT_MODE, HEIGHT, ACTIVE_WHEN);

        static
        {
            ConfigAvailability.register(HEIGHT, StepHeight::cheatModeEnabled);
            ConfigAvailability.registerLock(HEIGHT, StepHeight::lockHeightToNoCheatValue);
        }

        private static boolean cheatModeEnabled()
        {
            return CHEAT_MODE.getBooleanValue();
        }

        private static void lockHeightToNoCheatValue()
        {
            if (Math.abs(HEIGHT.getDoubleValue() - LOCKED_HEIGHT_NO_CHEAT) > 1.0E-6D)
            {
                HEIGHT.setDoubleValue(LOCKED_HEIGHT_NO_CHEAT);
            }
        }
    }

    public static class ExtraClimbable
    {
        public static final ConfigDouble SPEED = new ConfigDouble(
                "extraClimbableSpeed", 0.2, 0.05, 0.5,
                "").apply("xtweak.config");

        public static final ConfigBoolean ALL_TYPES = new ConfigBoolean(
                "extraClimbableAllTypes", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean JUMP_TO_CLIMB = new ConfigBoolean(
                "extraClimbableJumpToClimb", false,
                "").apply("xtweak.config");

        private static final ImmutableList<String> LEGACY_DEFAULT_BLOCKS =
                ImmutableList.of("minecraft:end_rod", "minecraft:iron_chain");

        private static ImmutableList<String> buildDefaultBlocks()
        {
            List<String> ids = new ArrayList<>();

            for (Block block : BuiltInRegistries.BLOCK)
            {
                if (block instanceof FenceBlock || block instanceof FenceGateBlock || block instanceof WallBlock
                        || block instanceof ChainBlock)
                {
                    ids.add(BuiltInRegistries.BLOCK.getKey(block).toString());
                }
            }

            ids.add("minecraft:end_rod");
            ids.add("minecraft:iron_chain");

            return ImmutableList.copyOf(ids);
        }

        public static final ListConfigBase BLOCKS = new ListConfigBase(
                "extraClimbableBlocks",
                "方块列表 —— 方块注册名（如 minecraft:iron_chain）。竖直相连的铁链/栅栏/栏杆按方块类型整列匹配，"
                        + "一个注册名就够；藤蔓这类没有碰撞箱的方块挡不住你，写了也不会生效",
                ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY,
                buildDefaultBlocks()).apply("xtweak.config")
                .hideWhen(ALL_TYPES::getBooleanValue);

        public static List<String> getEffectiveBlockList()
        {
            migrateLegacyDefaultList();

            return BLOCKS.getStrings();
        }

        public static void migrateLegacyDefaultList()
        {
            if (BLOCKS.getStrings().equals(LEGACY_DEFAULT_BLOCKS))
            {
                BLOCKS.setStrings(buildDefaultBlocks());
            }
        }

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SPEED, JUMP_TO_CLIMB, BLOCKS, ALL_TYPES);

        static
        {
            ConfigVisibility.register(JUMP_TO_CLIMB, ALL_TYPES::getBooleanValue);
            ConfigAvailability.register(BLOCKS, () -> ALL_TYPES.getBooleanValue() == false);
        }
    }

    public static class ClimbAcceleration
    {
        public static final ConfigDouble MULTIPLIER = new ConfigDouble(
                "climbAccelerationMultiplier", 1.5, 1.0, 1.5,
                "").apply("xtweak.config");

        public static final ConfigDouble MAX_SPEED = new ConfigDouble(
                "climbAccelerationMaxSpeed", 0.3, 0.1, 0.6,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MULTIPLIER, MAX_SPEED);
    }

    public static class LadderAutoHang
    {
        public static final ConfigBoolean SHIFT_DESCEND = new ConfigBoolean(
                "ladderAutoHangShiftDescend", true,
                "").apply("xtweak.config");

        public static final ConfigDouble DESCEND_SPEED = new ConfigDouble(
                "ladderAutoHangDescendSpeed", 0.15, 0.05, 0.30,
                "").apply("xtweak.config");

        public static final ConfigBoolean LINK_EXTRA_CLIMBABLE = new ConfigBoolean(
                "ladderAutoHangLinkExtraClimbable", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SHIFT_DESCEND, DESCEND_SPEED, LINK_EXTRA_CLIMBABLE);

        static
        {
            ConfigVisibility.register(DESCEND_SPEED, SHIFT_DESCEND::getBooleanValue);
        }
    }

    public static class ItemEntityStyle
    {
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "dropStyleMode", ConfigEnums.DropStyleMode.PHYSICS,
                "").apply("xtweak.config");

        public static final ConfigDouble ROTATE_SPEED = new ConfigDouble(
                "dropStyleRotateSpeed", 0.5D, 0.0, 10.0,
                "").apply("xtweak.config");

        public static final ConfigDouble AIR_ROTATE_MULTIPLIER = new ConfigDouble(
                "dropStyleAirRotateMultiplier", 2.0, 1.0, 6.0,
                "").apply("xtweak.config");

        public static final ConfigBoolean OLD_ROTATION = new ConfigBoolean(
                "dropStyleOldRotation", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean RENDER_SIDES = new ConfigBoolean(
                "dropStyleRenderSides", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean CAST_SHADOWS = new ConfigBoolean(
                "dropStyleCastShadows", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean AFFECT_3D_MODELS = new ConfigBoolean(
                "dropStyleAffect3DModels", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MODE,
                ROTATE_SPEED, AIR_ROTATE_MULTIPLIER, OLD_ROTATION,
                RENDER_SIDES, CAST_SHADOWS, AFFECT_3D_MODELS);
    }

    public static class ShallowSwimming
    {
        public static final ConfigBoolean AGGRESSIVE = new ConfigBoolean(
                "shallowSwimmingAggressive", false,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(AGGRESSIVE);
    }

    public static class ForceCloseLoadingScreen
    {
        public static final ConfigBoolean RESOURCE_PACK = new ConfigBoolean(
                "skipLoadingScreenResourcePack", true,
                "").apply("xtweak.config");

          public static final ConfigBoolean SILENT_BAR = new ConfigBoolean(
                  "skipLoadingScreenSilentBar", false,
                  "")
                  .apply("xtweak.config");

          public static final ConfigBoolean CLICKABLE = new ConfigBoolean(
                  "skipLoadingScreenClickable", false,
                  "")
                  .apply("xtweak.config");

        public static final ConfigBoolean WORLD_SWITCH = new ConfigBoolean(
                "skipLoadingScreenWorldSwitch", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean RECONFIG = new ConfigBoolean(
                "skipLoadingScreenReconfig", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RESOURCE_PACK, SILENT_BAR, CLICKABLE, WORLD_SWITCH, RECONFIG);
    }

    public static class AxolotlIconVariants
    {
        public static final ConfigBoolean BABY = new ConfigBoolean(
                "axolotlVariantsBaby", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(BABY);
    }

    public static class PreciseHeartBar
    {
        public static final ConfigBoolean ABSORPTION = new ConfigBoolean(
                "preciseHeartsAbsorption", true,
                "").apply("xtweak.config");

        public static final ConfigInteger MIN_PIXELS = new ConfigInteger(
                "preciseHeartsMinPixels", 1, 0, 4,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(ABSORPTION, MIN_PIXELS);
    }

    public static class MergedBlockOutlines
    {
        public static final ConfigBoolean MERGE_DIFFERENT_BLOCKS = new ConfigBoolean(
                "mergedOutlinesMergeDifferent", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean INCLUDE_FULL_BLOCKS = new ConfigBoolean(
                "mergedOutlinesIncludeFull", false,
                "").apply("xtweak.config");

        public static final ConfigBoolean ONLY_WHEN_SELECTED = new ConfigBoolean(
                "mergedOutlinesOnlySelected", true,
                "").apply("xtweak.config");

        public static final ListConfigBase BLACKLIST = new ListConfigBase(
                "mergedOutlinesBlacklist",
                "方块黑名单 —— 每行一个方块注册名（minecraft:glass）或方块标签（#minecraft:doors），"
                        + "命中的方块既不作为合并起点也不被并入",
                ListEntryKind.BLOCK_OR_TAG, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of()).apply("xtweak.config");

        public static final ConfigInteger MAX_BLOCKS = new ConfigInteger(
                "mergedOutlinesMaxBlocks", 1500, 16, 20000,
                "").apply("xtweak.config");

        public static final ConfigBoolean FAST_CACHE = new ConfigBoolean(
                "mergedOutlinesFastCache", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MERGE_DIFFERENT_BLOCKS, INCLUDE_FULL_BLOCKS, ONLY_WHEN_SELECTED,
                BLACKLIST, MAX_BLOCKS, FAST_CACHE);
    }

    public static class OptionsKeepUnknown
    {
        public static final ConfigBoolean LOG_KEYS = new ConfigBoolean(
                "optionsKeepUnknownLogKeys", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean ANNOUNCE = new ConfigBoolean(
                "optionsKeepUnknownAnnounce", false,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LOG_KEYS, ANNOUNCE);
    }

    public static class MoveRuleHoney
    {
        public static final ConfigBoolean STICK = new ConfigBoolean(
                "moveRuleNoHoneyStick", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(STICK);
    }

    public static class MoveRuleSlime
    {
        public static final ConfigBoolean BOUNCE = new ConfigBoolean(
                "moveRuleNoSlimeBounce", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(BOUNCE);
    }

    public static class InventorySearchMemory
    {
        public static final ConfigBoolean RESTORE_ON_TAB_SWITCH = new ConfigBoolean(
                "inventorySearchMemoryTabSwitch", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean PERSIST_ACROSS_RESTART = new ConfigBoolean(
                "inventorySearchMemoryPersist", false,
                "").apply("xtweak.config");

        public static final ConfigString STORED_QUERY = new ConfigString(
                "inventorySearchMemoryStoredQuery", "",
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RESTORE_ON_TAB_SWITCH, PERSIST_ACROSS_RESTART);
    }

    public static class ShieldStance
    {
        public static final ConfigDouble OFFSET_X = new ConfigDouble(
                "shieldStanceOffsetX", 0.0, -1.0, 1.0,
                "").apply("xtweak.config");

        public static final ConfigDouble OFFSET_Y = new ConfigDouble(
                "shieldStanceOffsetY", 0.0, -1.0, 1.0,
                "").apply("xtweak.config");

        public static final ConfigDouble OFFSET_Z = new ConfigDouble(
                "shieldStanceOffsetZ", 0.0, -1.0, 1.0,
                "").apply("xtweak.config");

        public static final ConfigDouble ANIM_SPEED = new ConfigDouble(
                "shieldStanceAnimSpeed", 1.0, 0.0, 4.0,
                "").apply("xtweak.config");

        public static final ConfigBoolean AUTO_HOLD = new ConfigBoolean(
                "shieldStanceAutoHold", false,
                "").apply("xtweak.config");

        public static final ConfigDouble RANGE = new ConfigDouble(
                "shieldStanceRange", 3.0, 2.0, 6.0,
                "").apply("xtweak.config");

        public static final ConfigBoolean HIDE_SHIELD_WITH_SWORD = new ConfigBoolean(
                "shieldStanceHideShieldWithSword", false,
                "").apply("xtweak.config");

        public static final ConfigBooleanWithSettings DISABLE_SHIELD_BLOCK_WITH_SWORD =
                new ConfigBooleanWithSettings(
                        "shieldStanceDisableShieldBlockWithSword", false,
                        ImmutableList.of(HIDE_SHIELD_WITH_SWORD),
                        "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                OFFSET_X, OFFSET_Y, OFFSET_Z, ANIM_SPEED, AUTO_HOLD, RANGE, DISABLE_SHIELD_BLOCK_WITH_SWORD);
    }

    public static class StackedStatusBars
    {
        public static final ConfigBoolean STACK_HEALTH = new ConfigBoolean(
                "stackedBarsHealth", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean STACK_ARMOR = new ConfigBoolean(
                "stackedBarsArmor", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean SHOW_NUMBERS = new ConfigBoolean(
                "stackedBarsNumbers", true,
                "").apply("xtweak.config");

        public static final ConfigInteger MAX_ROWS = new ConfigInteger(
                "stackedBarsMaxRows", 0, 0, 20,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STACK_HEALTH, STACK_ARMOR, SHOW_NUMBERS);
    }

    public static class ArmorDetail
    {
        public static final ConfigBoolean DURABILITY_WARN = new ConfigBoolean(
                "stackedBarsDurabilityWarn", true,
                "").apply("xtweak.config");

        public static final ConfigInteger DURABILITY_WARN_LEVEL = new ConfigInteger(
                "stackedBarsDurabilityWarnLevel", 3, 0, 4,
                "").apply("xtweak.config");

        public static final ConfigBoolean ENCHANT_INDICATOR = new ConfigBoolean(
                "stackedBarsEnchantIndicator", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean MENDING_INDICATOR = new ConfigBoolean(
                "stackedBarsMendingIndicator", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean THORNS_INDICATOR = new ConfigBoolean(
                "stackedBarsThornsIndicator", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                DURABILITY_WARN, DURABILITY_WARN_LEVEL,
                ENCHANT_INDICATOR, MENDING_INDICATOR, THORNS_INDICATOR);
    }

    public static class RidingBarsConfig
    {
        public static final ConfigBoolean FOOD_LEVEL = new ConfigBoolean(
                "ridingBarsKeeperFood", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean EXPERIENCE_BAR = new ConfigBoolean(
                "ridingBarsKeeperExperience", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(FOOD_LEVEL, EXPERIENCE_BAR);
    }

    public static class CropBreakGuard
    {
        public static final ConfigBoolean SNEAK_BYPASS = new ConfigBoolean(
                "cropBreakGuardBreakingSneakBypass", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean MESSAGE = new ConfigBoolean(
                "cropBreakGuardBreakingMessage", false,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SNEAK_BYPASS, MESSAGE);
    }

    public static class EyeStrongholdFinder
    {
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "eyeStrongholdMode", ConfigEnums.EyeStrongholdMode.DOUBLE,
                "").apply("xtweak.config");

        public static final ConfigBoolean CROSS_CHECK = new ConfigBoolean(
                "eyeStrongholdCrossCheck", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean CHAT = new ConfigBoolean(
                "eyeStrongholdChat", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean ACTION_BAR = new ConfigBoolean(
                "eyeStrongholdActionBar", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean HUD = new ConfigBoolean(
                "eyeStrongholdHud", true,
                "")
                .apply("xtweak.config");

        public static final ConfigHudLayout HUD_LAYOUT = new ConfigHudLayout(
                "eyeStrongholdHudLayout",
                "",
                "eyeStronghold",
                HudLayout.defaultTopLeft())
                .apply("xtweak.config");

        public static final ConfigBoolean RESET_AFTER_SOLVE = new ConfigBoolean(
                "eyeStrongholdResetAfterSolve", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean DIRECTION_ARROW = new ConfigBoolean(
                "eyeStrongholdDirectionArrow", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MODE, CROSS_CHECK, CHAT, ACTION_BAR, HUD, HUD_LAYOUT, RESET_AFTER_SOLVE, DIRECTION_ARROW);
    }

    public static class EntityCount
    {
        public static final ConfigHudLayout HUD_LAYOUT = new ConfigHudLayout(
                "entityCountHudLayout",
                "",
                "entityCount",
                new HudLayout(HudAnchor.TOP_RIGHT, 1.0D - 4.0D / 1920.0D, 4.0D / 1080.0D, 1.0D))
                .apply("xtweak.config");

        public static final ConfigOptionList MODE = new ConfigOptionList(
                "entityCountMode", ConfigEnums.EntityCountMode.ALL,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger MAX_ROWS = new ConfigInteger(
                "entityCountMaxRows", 0, 0, 64,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList FILTER_MODE = new ConfigOptionList(
                "entityCountFilterMode", ConfigEnums.EntityCountFilterMode.BLACKLIST,
                "")
                .apply("xtweak.config");

        public static final ListConfigBase FILTER_LIST = new ListConfigBase(
                "entityCountFilterList",
                "过滤列表 —— 每行一个实体注册名（如 minecraft:zombie），可搜索、增删、排序；"
                        + "只在显示模式为「过滤实体」时生效",
                ListEntryKind.ENTITY, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of())
                .withFilterMode(ListConfigBase.toggleOf(FILTER_MODE))
                .apply("xtweak.config");

        public static final ConfigColor TEXT_COLOR = new ConfigColor(
                "entityCountTextColor", "#FFFFFFFF",
                "")
                .apply("xtweak.config");

        public static final ConfigColor BACKGROUND_COLOR = new ConfigColor(
                "entityCountBackgroundColor", "#80000000",
                "")
                .apply("xtweak.config");

        public static final ConfigColor ITEM_COLOR = new ConfigColor(
                "entityCountItemColor", "#FFFFFF00",
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                HUD_LAYOUT, MODE, MAX_ROWS, FILTER_MODE, FILTER_LIST,
                TEXT_COLOR, BACKGROUND_COLOR, ITEM_COLOR);

        static
        {
            ConfigVisibility.register(FILTER_MODE, () -> false);
            ConfigVisibility.register(FILTER_LIST, EntityCount::isFiltering);
        }

        private static boolean isFiltering()
        {
            return MODE.getOptionListValue() == ConfigEnums.EntityCountMode.FILTERED;
        }
    }

    public static class SleepMonsterHighlight
    {
        public static final ConfigOptionList STYLE = new ConfigOptionList(
                "sleepMonsterHighlightStyle", ConfigEnums.SleepMonsterHighlightStyle.OUTLINE,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble RANGE = new ConfigDouble(
                "sleepMonsterHighlightRange", 8.0, 1.0, 32.0,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean NIGHT_ONLY = new ConfigBoolean(
                "sleepMonsterHighlightNightOnly", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean BED_ONLY = new ConfigBoolean(
                "sleepMonsterHighlightBedOnly", false,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger HIGHLIGHT_DURATION = new ConfigInteger(
                "sleepMonsterHighlightDuration", 60, 1, 1200,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STYLE, RANGE, HIGHLIGHT_DURATION, NIGHT_ONLY, BED_ONLY);
    }

    public static class ArmorSeeThrough
    {
        private static final int OPAQUE = 100;

        private static final String PIECE_TAIL =
                "；这一项属于「单独」那一套数值（只有上面的「类型」选「单独」时才显示与生效）："
                        + "只影响这一个部位，和「全套」的两个总档各存各的、互不影响；"
                        + "出厂默认 100 = 原版完全不透明、0 = 完全隐藏；"
                        + "0~9% 落在原版半透明管线的 ALPHA_CUTOUT 死区里，本模组对这一段直接不绘制，"
                        + "所以视觉上等于隐藏";

        private static final String LEVEL_TAIL =
                "；这一项属于「全套」那一套数值（只有上面的「类型」选「全套」时才显示与生效）："
                        + "整套盔甲（头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅）共用一个值，"
                        + "和「单独」那 10 个逐部位项各存各的、互不影响；"
                        + "0~9% 落在原版半透明管线的 ALPHA_CUTOUT 死区里，本模组对这一段直接不绘制，"
                        + "所以视觉上等于隐藏";

        public static final ConfigOptionList TYPE = new ConfigOptionList(
                "armorSeeThroughType", ConfigEnums.ArmorSeeThroughType.FULL,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger SELF = new ConfigInteger(
                "armorSeeThroughSelf", 10, 0, 100,
                ""
                        + LEVEL_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger OTHERS = new ConfigInteger(
                "armorSeeThroughOthers", OPAQUE, 0, 100,
                ""
                        + LEVEL_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger SELF_HEAD = new ConfigInteger(
                "armorSeeThroughSelfHead", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger SELF_CHEST = new ConfigInteger(
                "armorSeeThroughSelfChest", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger SELF_LEGS = new ConfigInteger(
                "armorSeeThroughSelfLegs", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger SELF_FEET = new ConfigInteger(
                "armorSeeThroughSelfFeet", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger SELF_ELYTRA = new ConfigInteger(
                "armorSeeThroughSelfElytra", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger OTHERS_HEAD = new ConfigInteger(
                "armorSeeThroughOthersHead", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger OTHERS_CHEST = new ConfigInteger(
                "armorSeeThroughOthersChest", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger OTHERS_LEGS = new ConfigInteger(
                "armorSeeThroughOthersLegs", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger OTHERS_FEET = new ConfigInteger(
                "armorSeeThroughOthersFeet", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ConfigInteger OTHERS_ELYTRA = new ConfigInteger(
                "armorSeeThroughOthersElytra", OPAQUE, 0, 100,
                "" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                TYPE,
                SELF, OTHERS,
                SELF_HEAD, SELF_CHEST, SELF_LEGS, SELF_FEET, SELF_ELYTRA,
                OTHERS_HEAD, OTHERS_CHEST, OTHERS_LEGS, OTHERS_FEET, OTHERS_ELYTRA);

        static
        {
            ConfigVisibility.register(SELF, ArmorSeeThrough::usesFullSet);
            ConfigVisibility.register(OTHERS, ArmorSeeThrough::usesFullSet);
            ConfigVisibility.register(SELF_HEAD, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(SELF_CHEST, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(SELF_LEGS, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(SELF_FEET, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(SELF_ELYTRA, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(OTHERS_HEAD, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(OTHERS_CHEST, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(OTHERS_LEGS, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(OTHERS_FEET, ArmorSeeThrough::usesPerPiece);
            ConfigVisibility.register(OTHERS_ELYTRA, ArmorSeeThrough::usesPerPiece);
        }

        public static ConfigEnums.ArmorSeeThroughType currentType()
        {
            Object value = TYPE.getOptionListValue();

            return value instanceof ConfigEnums.ArmorSeeThroughType type
                    ? type
                    : ConfigEnums.ArmorSeeThroughType.FULL;
        }

        private static boolean usesFullSet()
        {
            return currentType() == ConfigEnums.ArmorSeeThroughType.FULL;
        }

        private static boolean usesPerPiece()
        {
            return currentType() == ConfigEnums.ArmorSeeThroughType.PER_PIECE;
        }
    }

    public static class LocalFlight
    {
        public static class NoFall
        {
            public static final ConfigBoolean SERVER_PACKET = new ConfigBoolean(
                    "clientNoFallServerPacket", true,
                    "")
                    .apply("xtweak.config");

            public static final ConfigBoolean LOCAL_FALL_DISTANCE = new ConfigBoolean(
                    "clientNoFallLocalFallDistance", true,
                    "")
                    .apply("xtweak.config");

            public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                    SERVER_PACKET, LOCAL_FALL_DISTANCE);
        }

        public static class Flight
        {
            public static final ConfigBoolean REVOKE_ON_SERVER_FALSE = new ConfigBoolean(
                    "localFlightFollowServerRevoke", true,
                    "")
                    .apply("xtweak.config");

            public static final ConfigBoolean ANTI_CHEAT_COMPAT = new ConfigBoolean(
                    "localFlightAntiCheatCompat", false,
                    "").apply("xtweak.config");

            public static final ConfigInteger ANTI_CHEAT_INTERVAL = new ConfigInteger(
                    "localFlightAntiCheatInterval", 40, 5, 200, true,
                    "")
                    .apply("xtweak.config");

            public static final ConfigDouble ANTI_CHEAT_DISTANCE = new ConfigDouble(
                    "localFlightAntiCheatFallDistance", 0.05, 0.01, 0.08,
                    "")
                    .apply("xtweak.config");

            public static final ConfigBoolean ANTI_CHEAT_RESTORE = new ConfigBoolean(
                    "localFlightAntiCheatRestore", true,
                    "")
                    .apply("xtweak.config");
            public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                    REVOKE_ON_SERVER_FALSE,
                    ANTI_CHEAT_COMPAT, ANTI_CHEAT_INTERVAL, ANTI_CHEAT_DISTANCE, ANTI_CHEAT_RESTORE);
        }
    }

    public static class FarmCropRunner
    {


        public static final ConfigInteger RANGE_FARMER = new ConfigInteger(
                "farmAutoRangeFarmer", 4, 0, 30,
                "")
                .apply("xtweak.config");


        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoFarmerTicksPerAction", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoFarmerActionsPerTick", 6, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoFarmerAutoSwitchHotbar", true,
                "")
                .apply("xtweak.config");


        public static final ConfigBoolean REPLANT = new ConfigBoolean(
                "farmAutoReplant", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean BONEMEAL = new ConfigBoolean(
                "farmAutoBonemeal", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean BONEMEAL_NETHER_WART = new ConfigBoolean(
                "farmAutoBonemealNetherWart", false,
                "")
                .apply("xtweak.config");


        public static final ConfigOptionList HAND_MODE = new ConfigOptionList(
                "farmAutoFarmerHandMode", ConfigEnums.FarmHandMode.OFF_HAND,
                "")
                .apply("xtweak.config");

        public static final ConfigString BACKPACK_SLOT_WHITELIST = new ConfigString(
                "farmAutoFarmerBackpackSlots", "9",
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean RESTORE_OFFHAND = new ConfigBoolean(
                "farmAutoFarmerRestoreOffhand", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_FARMER,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                HAND_MODE, BACKPACK_SLOT_WHITELIST, RESTORE_OFFHAND,
                REPLANT, BONEMEAL, BONEMEAL_NETHER_WART);

        public static boolean usesOffHand()
        {
            return HAND_MODE.getOptionListValue() instanceof ConfigEnums.FarmHandMode mode
                    && mode == ConfigEnums.FarmHandMode.OFF_HAND;
        }

        static
        {
            ConfigVisibility.register(BACKPACK_SLOT_WHITELIST, () -> !usesOffHand());
            ConfigVisibility.register(RESTORE_OFFHAND, PersonalConfig.FarmCropRunner::usesOffHand);
        }
    }

    public static class FarmWeedRunner
    {
        public static final ConfigInteger RANGE_WEED = new ConfigInteger(
                "farmAutoRangeWeed", 4, 0, 30,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoWeedTicksPerAction", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoWeedActionsPerTick", 6, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean WEED_FLOWERS = new ConfigBoolean(
                "farmAutoWeedFlowers", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_WEED,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                WEED_FLOWERS);

    }

    public static class FarmFeedRunner
    {
        public static final ConfigInteger RANGE_FEED = new ConfigInteger(
                "farmAutoRangeFeed", 4, 0, 30,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoFeedTicksPerAction", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoFeedActionsPerTick", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoFeedAutoSwitchHotbar", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean FEED_BREEDABLE_ONLY = new ConfigBoolean(
                "farmAutoFeedBreedableOnly", true,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger FEED_COOLDOWN = new ConfigInteger(
                "farmAutoFeedCooldown", 5, 1, 60,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList HAND_MODE = new ConfigOptionList(
                "farmAutoFeedHandMode", ConfigEnums.FarmHandMode.OFF_HAND,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean RESTORE_OFFHAND = new ConfigBoolean(
                "farmAutoFeedRestoreOffhand", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_FEED,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                HAND_MODE, RESTORE_OFFHAND,
                FEED_BREEDABLE_ONLY, FEED_COOLDOWN);

        public static boolean usesOffHand()
        {
            return HAND_MODE.getOptionListValue() instanceof ConfigEnums.FarmHandMode mode
                    && mode == ConfigEnums.FarmHandMode.OFF_HAND;
        }

        static
        {
            ConfigVisibility.register(RESTORE_OFFHAND, PersonalConfig.FarmFeedRunner::usesOffHand);
        }
    }

    public static class FarmShearRunner
    {
        public static final ConfigInteger RANGE_SHEAR = new ConfigInteger(
                "farmAutoRangeShear", 4, 0, 30,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoShearTicksPerAction", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoShearActionsPerTick", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoShearAutoSwitchHotbar", true,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList HAND_MODE = new ConfigOptionList(
                "farmAutoShearHandMode", ConfigEnums.FarmHandMode.OFF_HAND,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean RESTORE_OFFHAND = new ConfigBoolean(
                "farmAutoShearRestoreOffhand", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_SHEAR,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                HAND_MODE, RESTORE_OFFHAND);

        public static boolean usesOffHand()
        {
            return HAND_MODE.getOptionListValue() instanceof ConfigEnums.FarmHandMode mode
                    && mode == ConfigEnums.FarmHandMode.OFF_HAND;
        }

        static
        {
            ConfigVisibility.register(RESTORE_OFFHAND, PersonalConfig.FarmShearRunner::usesOffHand);
        }
    }

    public static class FarmFishingRunner
    {
        public static final ConfigInteger RANGE_FISHING = new ConfigInteger(
                "farmAutoRangeFishing", 2, 0, 30,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoFishingTicksPerAction", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoFishingActionsPerTick", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoFishingAutoSwitchHotbar", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean KEEP_ROD_ALIVE = new ConfigBoolean(
                "farmAutoKeepFishingRodAlive", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean MULTI_ROD = new ConfigBoolean(
                "farmAutoFishingMultiRod", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean PERSISTENT_MODE = new ConfigBoolean(
                "farmAutoFishingPersistentMode", true,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger STABLE_DELAY = new ConfigInteger(
                "farmAutoFishingStableDelay", 30, 0, 100,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble HORIZONTAL_THRESHOLD = new ConfigDouble(
                "farmAutoFishingHorizontalThreshold", 0.01D, 0.0D, 1.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble DEPTH_THRESHOLD = new ConfigDouble(
                "farmAutoFishingDepthThreshold", 0.06D, 0.0D, 1.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList DETECTION_MODE = new ConfigOptionList(
                "farmAutoFishingDetectionMode", ConfigEnums.FarmFishingDetection.ENTITY,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger CAST_DELAY = new ConfigInteger(
                "farmAutoFishingCastDelay", 2, 0, 100,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger RECAST_RANDOM_PERCENT = new ConfigInteger(
                "farmAutoFishingRecastRandomPercent", 0, 0, 100,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger REEL_IN_DELAY = new ConfigInteger(
                "farmAutoFishingReelInDelay", 0, 0, 100,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger REEL_IN_COUNT = new ConfigInteger(
                "farmAutoFishingReelInCount", 1, 1, 5,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean OPEN_WATER_DETECT = new ConfigBoolean(
                "farmAutoFishingOpenWaterDetect", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean OPEN_WATER_ONLY = new ConfigBoolean(
                "farmAutoFishingOpenWaterOnly", false,
                "")
                .apply("xtweak.config");

        public static final ConfigString FLUID = new ConfigString(
                "farmAutoFishingFluid", "minecraft:water",
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_TURN_VIEW = new ConfigBoolean(
                "farmAutoFishingAutoTurnView", false,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TURN_ANGLE = new ConfigInteger(
                "farmAutoFishingTurnAngle", 30, 0, 180,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TURN_DURATION = new ConfigInteger(
                "farmAutoFishingTurnDuration", 10, 0, 200,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean ARM_SWING = new ConfigBoolean(
                "farmAutoFishingArmSwing", true,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList NOTIFY = new ConfigOptionList(
                "farmAutoFishingNotify", ConfigEnums.FarmFishingNotify.ACTIONBAR,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList WEATHER = new ConfigOptionList(
                "farmAutoFishingWeather", ConfigEnums.FarmFishingWeather.ANY,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList DIMENSION = new ConfigOptionList(
                "farmAutoFishingDimension", ConfigEnums.FarmFishingDimension.ANY,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_FISHING,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                KEEP_ROD_ALIVE, MULTI_ROD, PERSISTENT_MODE,
                STABLE_DELAY, HORIZONTAL_THRESHOLD, DEPTH_THRESHOLD,
                DETECTION_MODE,
                CAST_DELAY, RECAST_RANDOM_PERCENT, REEL_IN_DELAY, REEL_IN_COUNT,
                OPEN_WATER_DETECT, OPEN_WATER_ONLY, FLUID,
                AUTO_TURN_VIEW, TURN_ANGLE, TURN_DURATION, ARM_SWING,
                NOTIFY, WEATHER, DIMENSION);

        static
        {
            ConfigVisibility.register(HORIZONTAL_THRESHOLD,
                    () -> DETECTION_MODE.getOptionListValue() == ConfigEnums.FarmFishingDetection.MOTION);
            ConfigVisibility.register(DEPTH_THRESHOLD,
                    () -> DETECTION_MODE.getOptionListValue() == ConfigEnums.FarmFishingDetection.MOTION);
        }
    }

    public static class WingTrail
    {
        public static final ConfigOptionList COLOR_MODE = new ConfigOptionList(
                "wingTrailColorMode", ConfigEnums.WingTrailColorMode.SOLID,
                "")
                .apply("xtweak.config");

        public static final ConfigColor COLOR = new ConfigColor(
                "wingTrailColor", "#FFFFFFFF",
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList STYLE = new ConfigOptionList(
                "wingTrailStyle", ConfigEnums.WingTrailStyle.RIBBON,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger PARTICLES = new ConfigInteger(
                "wingTrailParticles", 24, 3, 80,
                "")
                .apply("xtweak.config");


        public static final ConfigInteger SEGMENT_INTERVAL = new ConfigInteger(
                "wingTrailSegmentInterval", 1, 1, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger LIFETIME = new ConfigInteger(
                "wingTrailLifetime", 100, 5, 400,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble SPREAD = new ConfigDouble(
                "wingTrailSpread", 1.0, 0.0, 3.0,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList SPAN = new ConfigOptionList(
                "wingTrailSpan", ConfigEnums.WingTrailSpan.SELF,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean GLIDE_ONLY = new ConfigBoolean(
                "wingTrailGlideOnly", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean FOLLOW_WING_TIP = new ConfigBoolean(
                "wingTrailFollowWingTip", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                COLOR_MODE, COLOR, STYLE, PARTICLES,
                SEGMENT_INTERVAL, LIFETIME, SPREAD, SPAN, GLIDE_ONLY, FOLLOW_WING_TIP);

        static
        {
            ConfigVisibility.register(COLOR, WingTrail::isSolidColorMode);
            ConfigVisibility.register(SPREAD,
                    () -> STYLE.getOptionListValue() == ConfigEnums.WingTrailStyle.PUFF);
        }

        private static boolean isSolidColorMode()
        {
            return COLOR_MODE.getOptionListValue() instanceof ConfigEnums.WingTrailColorMode mode
                    && mode == ConfigEnums.WingTrailColorMode.SOLID;
        }
    }

    public static class PreciseSlabBreaking
    {
        public static final ConfigBoolean RESTORE_TOOL = new ConfigBoolean(
                "preciseSlabRestoreTool", true,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TIMEOUT = new ConfigInteger(
                "preciseSlabTimeout", 20, 5, 100,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList MODIFIER = new ConfigOptionList(
                "preciseSlabModifier", ConfigEnums.ModifierKey.SHIFT,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS =
                ImmutableList.of(RESTORE_TOOL, TIMEOUT, MODIFIER);
    }

    public static class ElytraDurability
    {
        public static final ConfigBoolean AUTO_SWITCH = new ConfigBoolean(
                "elytraDurabilityAutoSwitch", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean ADAPTIVE_RATE = new ConfigBoolean(
                "elytraDurabilityAdaptiveRate", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean RESTORE_VELOCITY = new ConfigBoolean(
                "elytraDurabilityRestoreVelocity", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean PSEUDO_SMOOTH = new ConfigBoolean(
                "elytraDurabilityPseudoSmooth", false,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger SWAP_INTERVAL = new ConfigInteger(
                "elytraDurabilitySwapInterval", 17, 4, 40,
                "")
                .apply("xtweak.config");

        static
        {
            ink.xiuming.xtweak.options.ConfigVisibility.register(SWAP_INTERVAL,
                    () -> ADAPTIVE_RATE.getBooleanValue() == false);
        }
        public static final ImmutableList<IConfigBase> OPTIONS =
                ImmutableList.of(AUTO_SWITCH, SWAP_INTERVAL, ADAPTIVE_RATE, RESTORE_VELOCITY, PSEUDO_SMOOTH);
    }

    public static class PiglinGoldArmor
    {
        public static final ConfigInteger RANGE = new ConfigInteger(
                "piglinGoldArmorRange", 14, 4, 32,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean HELMET = new ConfigBoolean(
                "piglinGoldArmorHelmet", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean CHESTPLATE = new ConfigBoolean(
                "piglinGoldArmorChestplate", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean LEGGINGS = new ConfigBoolean(
                "piglinGoldArmorLeggings", false,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean BOOTS = new ConfigBoolean(
                "piglinGoldArmorBoots", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS =
                ImmutableList.of(RANGE, HELMET, CHESTPLATE, LEGGINGS, BOOTS);
    }

    public static class ConfigFavorites
    {
        public static final ConfigStringList FAVORITE_IDS = new ConfigStringList(
                "configFavoriteIds",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigBoolean ONLY_FAVORITES = new ConfigBoolean(
                "configFavoritesOnly", false,
                "").apply("xtweak.config");
    }

    public static class UnlockedCamera
    {
        public static final ConfigInteger PITCH_LIMIT = new ConfigInteger(
                "unlockedCameraPitchLimit", 180, 90, 1800,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_FLIP = new ConfigBoolean(
                "unlockedCameraAutoFlip", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(PITCH_LIMIT, AUTO_FLIP);
    }

    public static class SignClickThrough
    {
        public static final ConfigOptionList SCOPE = new ConfigOptionList(
                "signClickThroughScope", ConfigEnums.SignClickThroughScope.BOTH,
                "")
                .apply("xtweak.config");

        public static final ConfigHotkey BYPASS_HOTKEY = new ConfigHotkey(
                "signClickThroughBypassHotkey", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SCOPE, BYPASS_HOTKEY);
    }

    public static class ElytraBounce
    {
        public static final ConfigDouble STRENGTH = new ConfigDouble(
                "elytraBounceStrength", 0.42D, 0.1D, 2.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble MIN_SPEED = new ConfigDouble(
                "elytraBounceMinSpeed", 0.0D, 0.0D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean ONLY_WHILE_GLIDING = new ConfigBoolean(
                "elytraBounceOnlyGliding", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean STOP_WHEN_SNEAKING = new ConfigBoolean(
                "elytraBounceStopWhenSneaking", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean AUTO_SWITCH = new ConfigBoolean(
                "elytraBounceAutoSwitch", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean NO_FALL_DAMAGE = new ConfigBoolean(
                "elytraBounceNoFallDamage", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STRENGTH, MIN_SPEED, ONLY_WHILE_GLIDING, STOP_WHEN_SNEAKING, AUTO_SWITCH, NO_FALL_DAMAGE);
    }

    public static class CameraOffset
    {
        public static final ConfigDouble STRENGTH = new ConfigDouble(
                "cameraOffsetStrength", 0.6D, 0.0D, 2.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble PITCH = new ConfigDouble(
                "cameraOffsetPitch", 0.5D, 0.0D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble ROLL = new ConfigDouble(
                "cameraOffsetRoll", 0.5D, 0.0D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble TURN = new ConfigDouble(
                "cameraOffsetTurn", 0.7D, 0.0D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble SWAY = new ConfigDouble(
                "cameraOffsetSway", 0.3D, 0.0D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble SMOOTHING = new ConfigDouble(
                "cameraOffsetSmoothing", 0.0D, 0.0D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean FIRST_PERSON = new ConfigBoolean(
                "cameraOffsetFirstPerson", true,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean THIRD_PERSON = new ConfigBoolean(
                "cameraOffsetThirdPerson", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STRENGTH, PITCH, ROLL, TURN, SWAY, SMOOTHING, FIRST_PERSON, THIRD_PERSON);
    }

    public static class CameraDistance
    {
        public static final ConfigBoolean THROUGH_BLOCKS = new ConfigBoolean(
                "cameraDistanceThroughBlocks", true,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble DISTANCE = new ConfigDouble(
                "cameraDistanceValue", 4.0D, 0.0D, 1024.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean SCROLL = new ConfigBoolean(
                "cameraDistanceScroll", true,
                "")
                .apply("xtweak.config");

        public static final ConfigHotkey SCROLL_HOTKEY = new ConfigHotkey(
                "cameraDistanceScrollHotkey", "",
                "")
                .apply("xtweak.config");

        public static final ConfigDouble SCROLL_STEP = new ConfigDouble(
                "cameraDistanceScrollStep", 0.5D, 0.1D, 3.0D,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                THROUGH_BLOCKS, DISTANCE, SCROLL, SCROLL_HOTKEY, SCROLL_STEP);
    }

    public static class BlockEntityCulling
    {
        public static final ConfigInteger DISTANCE = new ConfigInteger(
                "blockEntityCullingDistance", 64, 16, 256,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean SKIP_SPECIAL = new ConfigBoolean(
                "blockEntityCullingSkipSpecial", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(DISTANCE, SKIP_SPECIAL);
    }

    public static class ExploitProbe
    {
        public static final ConfigBoolean LOG_BLOCKED = new ConfigBoolean(
                "blockExploitProbeLog", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LOG_BLOCKED);
    }

    public static class PistonForceBreak
    {
        private static final int COORDINATE_MIN = -30000000;
        private static final int COORDINATE_MAX = 30000000;

        public static final ConfigHotkey TOGGLE_BATCH = new ConfigHotkey(
                "pistonForceBreakToggle", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "")
                .apply("xtweak.config");

        public static final ConfigInteger TICK_INTERVAL = new ConfigInteger(
                "pistonForceBreakTickInterval", 0, 0, 20,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList MODE = new ConfigOptionList(
                "pistonForceBreakMode", PbMode.CORNER,
                "")
                .apply("xtweak.config");


        public static final ConfigInteger CORNER_1X = new ConfigInteger(
                "pistonForceBreakCornerAX", 0, COORDINATE_MIN, COORDINATE_MAX,
                "").apply("xtweak.config");

        public static final ConfigInteger CORNER_1Y = new ConfigInteger(
                "pistonForceBreakCornerAY", 0, COORDINATE_MIN, COORDINATE_MAX,
                "").apply("xtweak.config");

        public static final ConfigInteger CORNER_1Z = new ConfigInteger(
                "pistonForceBreakCornerAZ", 0, COORDINATE_MIN, COORDINATE_MAX,
                "").apply("xtweak.config");

        public static final ConfigInteger CORNER_2X = new ConfigInteger(
                "pistonForceBreakCornerBX", 0, COORDINATE_MIN, COORDINATE_MAX,
                "").apply("xtweak.config");

        public static final ConfigInteger CORNER_2Y = new ConfigInteger(
                "pistonForceBreakCornerBY", 0, COORDINATE_MIN, COORDINATE_MAX,
                "").apply("xtweak.config");

        public static final ConfigInteger CORNER_2Z = new ConfigInteger(
                "pistonForceBreakCornerBZ", 0, COORDINATE_MIN, COORDINATE_MAX,
                "").apply("xtweak.config");

        public static final PbConfigButton SET_CORNER_1 = new PbConfigButton(
                "pistonForceBreakSetCorner1",
                "设置角点1为玩家位置 —— 点一下把角点1设为玩家当前方块坐标；展开后可手动微调 X / Y / Z",
                "xtweak.gui.button.pistonSetCorner1",
                ImmutableList.of(CORNER_1X, CORNER_1Y, CORNER_1Z))
                .apply("xtweak.config");

        public static final PbConfigButton SET_CORNER_2 = new PbConfigButton(
                "pistonForceBreakSetCorner2",
                "设置角点2为玩家位置 —— 点一下把角点2设为玩家当前方块坐标；展开后可手动微调 X / Y / Z",
                "xtweak.gui.button.pistonSetCorner2",
                ImmutableList.of(CORNER_2X, CORNER_2Y, CORNER_2Z))
                .apply("xtweak.config");


        public static final ConfigOptionList FILTER_AXIS = new ConfigOptionList(
                "pistonForceBreakFilterAxis", PbFilterAxis.OFF,
                "")
                .apply("xtweak.config");

        public static final ConfigOptionList FILTER_ADJUST = new ConfigOptionList(
                "pistonForceBreakFilterAdjust", PbFilterAdjust.MAX,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger FILTER_MAX_COORD = new ConfigInteger(
                "pistonForceBreakFilterMax", 0, COORDINATE_MIN, COORDINATE_MAX,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger FILTER_MIN_COORD = new ConfigInteger(
                "pistonForceBreakFilterMin", 0, COORDINATE_MIN, COORDINATE_MAX,
                "")
                .apply("xtweak.config");

        public static final ConfigHotkey PICK_POINT = new ConfigHotkey(
                "pistonForceBreakPickPointHotkey", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "")
                .apply("xtweak.config");

        public static final ConfigHotkey FILTER_INCREASE = new ConfigHotkey(
                "pistonForceBreakFilterIncrease", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "")
                .apply("xtweak.config");

        public static final ConfigHotkey FILTER_DECREASE = new ConfigHotkey(
                "pistonForceBreakFilterDecrease", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                TOGGLE_BATCH,
                PbSharedConfig.WHITELIST,
                PbSharedConfig.THROTTLE_TICKS,
                PbSharedConfig.SIGNAL_SOURCE,
                PbSharedConfig.TORCH_MAX_MINE_TICKS,
                PbSharedConfig.MAX_RETRIES,
                PbSharedConfig.CLEANUP_ACCELERATION,
                PbSharedConfig.MINE_PROGRESS_THRESHOLD,
                PbSharedConfig.FAST_SUPPORT,
                PbSharedConfig.SUPPORT_BLOCKS,
                PbSharedConfig.HIGHLIGHT,
                TICK_INTERVAL,
                MODE,
                PICK_POINT,
                SET_CORNER_1, SET_CORNER_2,
                FILTER_AXIS, FILTER_ADJUST, FILTER_MAX_COORD, FILTER_MIN_COORD,
                FILTER_INCREASE, FILTER_DECREASE);

        static
        {
            ConfigVisibility.register(PICK_POINT, PistonForceBreak::isCornerMode);
            // 选区统一走「按键框选」：旧的「设为玩家位置」按钮不再出现在界面上（数值仍保留以便兼容旧存档）。
            ConfigVisibility.register(SET_CORNER_1, () -> false);
            ConfigVisibility.register(SET_CORNER_2, () -> false);
            ConfigVisibility.register(CORNER_1X, PistonForceBreak::isCornerMode);
            ConfigVisibility.register(CORNER_1Y, PistonForceBreak::isCornerMode);
            ConfigVisibility.register(CORNER_1Z, PistonForceBreak::isCornerMode);
            ConfigVisibility.register(CORNER_2X, PistonForceBreak::isCornerMode);
            ConfigVisibility.register(CORNER_2Y, PistonForceBreak::isCornerMode);
            ConfigVisibility.register(CORNER_2Z, PistonForceBreak::isCornerMode);

            ConfigVisibility.register(PbSharedConfig.FAST_SUPPORT,
                    () -> PbSharedConfig.SIGNAL_SOURCE.getOptionListValue() != PbSignalSource.TORCH);
            ConfigVisibility.register(PbSharedConfig.SUPPORT_BLOCKS,
                    () -> PbSharedConfig.FAST_SUPPORT.getBooleanValue()
                            && PbSharedConfig.SIGNAL_SOURCE.getOptionListValue() != PbSignalSource.TORCH);
            ConfigVisibility.register(FILTER_ADJUST,
                    () -> PistonForceBreak.currentMode().isFilterMode() && PbFilter.axis().isOff() == false);
            ConfigVisibility.register(FILTER_AXIS, PistonForceBreak::isFilterMode);
            ConfigVisibility.register(FILTER_MAX_COORD, PistonForceBreak::isFilterAxisActive);
            ConfigVisibility.register(FILTER_MIN_COORD, PistonForceBreak::isFilterAxisActive);
            ConfigVisibility.register(FILTER_INCREASE, PistonForceBreak::isFilterAxisActive);
            ConfigVisibility.register(FILTER_DECREASE, PistonForceBreak::isFilterAxisActive);

            ConfigAvailability.register(FILTER_AXIS, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_ADJUST, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_MAX_COORD, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_MIN_COORD, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_INCREASE, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_DECREASE, PistonForceBreak::isFilterModeAvailable);
        }

        private static PbMode currentMode()
        {
            Object value = MODE.getOptionListValue();

            return value instanceof PbMode mode ? mode : PbMode.CORNER;
        }

        private static boolean isCornerMode()
        {
            return currentMode() == PbMode.CORNER;
        }

        private static boolean isFilterMode()
        {
            return currentMode().isFilterMode();
        }

        private static boolean isFilterAxisActive()
        {
            if (isFilterMode() == false)
            {
                return false;
            }

            Object value = FILTER_AXIS.getOptionListValue();

            return value instanceof PbFilterAxis axis && axis.isOff() == false;
        }

        private static boolean isFilterModeAvailable()
        {
            return currentMode().isAvailable();
        }
    }

    public static class ManualPistonForceBreak
    {
        public static final ConfigHotkey MANUAL_TRIGGER = new ConfigHotkey(
                "manualPistonForceBreakTrigger", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                PbSharedConfig.THROTTLE_TICKS,
                PbSharedConfig.SIGNAL_SOURCE,
                PbSharedConfig.TORCH_MAX_MINE_TICKS,
                PbSharedConfig.MAX_RETRIES,
                PbSharedConfig.CLEANUP_ACCELERATION,
                PbSharedConfig.MINE_PROGRESS_THRESHOLD,
                PbSharedConfig.FAST_SUPPORT,
                PbSharedConfig.SUPPORT_BLOCKS,
                PbSharedConfig.HIGHLIGHT,
                MANUAL_TRIGGER);
    }

    public static class ItemFrameOptimization
    {
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "itemFrameRenderMode", ConfigEnums.ItemFrameRenderMode.MAPS_ONLY,
                "")
                .apply("xtweak.config");

        public static final ConfigBoolean HIDE_FIRE = new ConfigBoolean(
                "itemFrameHideFire", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MODE, HIDE_FIRE);
    }

    public static class Debug
    {
        public static final fi.dy.masa.malilib.config.options.ConfigOptionList LOG_LEVEL =
                new fi.dy.masa.malilib.config.options.ConfigOptionList(
                        "logLevel", ConfigEnums.LogLevel.NORMAL,
                        "")
                        .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LOG_LEVEL);
    }

    /**
     * 隐藏的开发者模式开关：永远不在配置界面显示，只能靠标题连点 5 次切换。
     * 放在 PersonalConfig 里是为了让它跟其他个人设置一起持久化。
     */
    public static final fi.dy.masa.malilib.config.options.ConfigBoolean DEVELOPER_MODE =
            new fi.dy.masa.malilib.config.options.ConfigBoolean("developerMode", false, "");

    /** 配置界面的内部布局状态：隐藏项、顺序、自定义显示名与 Tooltip。 */
    public static class UiLayout
    {
        public static final ConfigStringList TAB_ORDER = new ConfigStringList(
                "configUiTabOrder",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigStringList HIDDEN_IDS = new ConfigStringList(
                "configUiHiddenIds",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigStringList ORDER_IDS = new ConfigStringList(
                "configUiOrderIds",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigStringList CUSTOM_NAMES = new ConfigStringList(
                "configUiCustomNames",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigStringList CUSTOM_TOOLTIPS = new ConfigStringList(
                "configUiCustomTooltips",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigStringList CUSTOM_TAB_NAMES = new ConfigStringList(
                "configUiCustomTabNames",
                ImmutableList.of(),
                "").apply("xtweak.config");

        /** 跨模组编辑模式的排列/改名/Tooltip/隐藏，编码成 page\u0001kind\u0001key\u0001value。 */
        public static final ConfigStringList CROSS_MOD_LAYOUT = new ConfigStringList(
                "crossModLayout",
                ImmutableList.of(),
                "").apply("xtweak.config");

        public static final ConfigStringList CUSTOM_TAB_TOOLTIPS = new ConfigStringList(
                "configUiCustomTabTooltips",
                ImmutableList.of(),
                "").apply("xtweak.config");
    }

    public static class HoldToDropFix
    {
        public static final fi.dy.masa.malilib.config.options.ConfigInteger INITIAL_DELAY_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "holdToDropInitialDelayMs", 300, 0, 2000, true,
                        "")
                        .apply("xtweak.config");

        public static final fi.dy.masa.malilib.config.options.ConfigInteger DROPS_PER_SECOND =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "holdToDropPerSecond", 20, 1, 20,
                        "")
                        .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                INITIAL_DELAY_MS, DROPS_PER_SECOND);
    }

    public static class CrossbowNoCooldown
    {
        public static final ConfigBoolean AUTO_FIRE = new ConfigBoolean(
                "crossbowAutoFire", true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(AUTO_FIRE);
    }

    public static class GuiUseFix
    {
        public static final ConfigBoolean CLEAR_QUEUED = new ConfigBoolean(
                "guiUseFixClearQueued", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean RELEASE_USING = new ConfigBoolean(
                "guiUseFixReleaseUsing", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(CLEAR_QUEUED, RELEASE_USING);
    }
    public static class EntityScaleGuard
    {
        public static final ConfigInteger LIMIT = new ConfigInteger(
                "entityScaleGuardLimit", 64, 8, 4096, true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LIMIT);
    }
    public static class AttackCanSprint
    {
        public static final ConfigBoolean SPEAR_DASH = new ConfigBoolean(
                "attackCanSprintSpearDash", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SPEAR_DASH);
    }
    public static class TeleportFade
    {
        public static final ConfigBoolean ENDER_PEARL = new ConfigBoolean(
                "teleportFadeEnderPearl", false,
                "")
                .apply("xtweak.config");

        public static final fi.dy.masa.malilib.config.options.ConfigColor COLOR =
                new fi.dy.masa.malilib.config.options.ConfigColor(
                        "teleportFadeColor", "#FF000000",
                        "")
                        .apply("xtweak.config");

        public static final fi.dy.masa.malilib.config.options.ConfigInteger FADE_IN_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "teleportFadeInMs", 200, 0, 2000, true,
                        "")
                        .apply("xtweak.config");

        public static final fi.dy.masa.malilib.config.options.ConfigInteger HOLD_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "teleportFadeHoldMs", 80, 0, 1000, true,
                        "")
                        .apply("xtweak.config");

        public static final fi.dy.masa.malilib.config.options.ConfigInteger FADE_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "teleportFadeMs", 400, 50, 2000, true,
                        "")
                        .apply("xtweak.config");

                public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(COLOR, FADE_IN_MS, HOLD_MS, FADE_MS,
                ENDER_PEARL);
    }

    public static class EnchantTableAutoLapis
    {
        public static final ConfigInteger REFILL_THRESHOLD = new ConfigInteger(
                "enchantTableAutoLapisThreshold", 3, 3, 63, true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(REFILL_THRESHOLD);
    }

    public static class DragonEggTeleportHighlight
    {
        public static final ConfigInteger DURATION_SECONDS = new ConfigInteger(
                "dragonEggTeleportHighlightSeconds", 15, 1, 300, true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(DURATION_SECONDS);
    }

    public static class EnchantGlint
    {
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "enchantGlintMode", ConfigEnums.GlintMode.FIXED,
                "")
                .apply("xtweak.config");

        public static final ConfigColor COLOR = new ConfigColor(
                "enchantGlintColor", "#FF66CCFF",
                "")
                .apply("xtweak.config");

        public static final ConfigInteger RAINBOW_SPEED = new ConfigInteger(
                "enchantGlintRainbowSpeed", 20, 1, 100, true,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MODE, COLOR, RAINBOW_SPEED);

        static
        {
            ConfigVisibility.register(COLOR, EnchantGlint::isFixed);
            ConfigVisibility.register(RAINBOW_SPEED, EnchantGlint::isRainbow);
        }

        public static ConfigEnums.GlintMode currentMode()
        {
            Object value = MODE.getOptionListValue();

            return value instanceof ConfigEnums.GlintMode mode ? mode : ConfigEnums.GlintMode.FIXED;
        }

        private static boolean isFixed()
        {
            return currentMode() == ConfigEnums.GlintMode.FIXED;
        }

        private static boolean isRainbow()
        {
            return currentMode() == ConfigEnums.GlintMode.RAINBOW;
        }
    }

    public static class HandTransparency
    {
        public static final ConfigInteger MAIN_HAND = new ConfigInteger(
                "handTransparencyMain", 100, 0, 100,
                "")
                .apply("xtweak.config");

        public static final ConfigInteger OFF_HAND = new ConfigInteger(
                "handTransparencyOff", 100, 0, 100,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MAIN_HAND, OFF_HAND);
    }

    public static class TntTimer
    {
        public static final ConfigColor COLOR = new ConfigColor(
                "tntTimerColor", "#FFFF5555",
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(COLOR);
    }

    public static class ForceSprint
    {
        public static final ConfigBoolean NO_HUNGER_LIMIT = new ConfigBoolean(
                "forceSprintNoHunger", false,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(NO_HUNGER_LIMIT);
    }

    public static class NoDriftMomentum
    {
        public static final ConfigBoolean IN_FLIGHT = new ConfigBoolean(
                "noDriftInFlight", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean ON_CLIMBABLE = new ConfigBoolean(
                "noDriftOnClimbable", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean AIR_STABLE = new ConfigBoolean(
                "noDriftAirStable", true,
                "").apply("xtweak.config");

        public static final ConfigDouble RETENTION = new ConfigDouble(
                "noDriftRetention", 0.0D, 0.0D, 100.0D,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                IN_FLIGHT, ON_CLIMBABLE, AIR_STABLE, RETENTION);
    }

    public static class AsyncParticles
    {
        public static final ConfigInteger MIN_PARTICLES = new ConfigInteger(
                "asyncParticlesMinParticles", 200, 0, 5000,
                "").apply("xtweak.config");

        public static final ConfigInteger THREADS = new ConfigInteger(
                "asyncParticlesThreads", 2, 1, 4,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MIN_PARTICLES, THREADS);
    }

    public static class ItemInstancingSettings
    {
        public static final ConfigBoolean SKIP_VISIBILITY_CHECKS = new ConfigBoolean(
                "itemInstancingSkipVisibilityChecks", true,
                "").apply("xtweak.config");

        public static final ConfigDouble CACHE_UPDATE_BUDGET_MS = new ConfigDouble(
                "itemInstancingCacheUpdateBudgetMs", 2.0D, 0.0D, 20.0D,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SKIP_VISIBILITY_CHECKS, CACHE_UPDATE_BUDGET_MS);
    }

    public static class BookshelfPreview
    {
        public static final ConfigHudLayout HUD_LAYOUT = new ConfigHudLayout(
                "bookshelfPreviewHudLayout",
                "",
                "bookshelfPreview",
                new HudLayout(HudAnchor.CENTER_RIGHT, 0.68D, 0.5D, 1.0D))
                .apply("xtweak.config");

        public static final ConfigBoolean SHOW_ENCHANTS = new ConfigBoolean(
                "bookshelfPreviewShowEnchants", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean ONLY_SNEAKING = new ConfigBoolean(
                "bookshelfPreviewOnlySneaking", false,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(HUD_LAYOUT, SHOW_ENCHANTS, ONLY_SNEAKING);
    }



    public static class SpecialMovement
    {
        public static final ConfigDouble AIR_WISH_SPEED = new ConfigDouble(
                "specialMovementAirWishSpeed", 0.25D, 0.05D, 1.0D,
                "").apply("xtweak.config");

        public static final ConfigDouble AIR_ACCELERATE = new ConfigDouble(
                "specialMovementAirAccelerate", 2.5D, 0.5D, 10.0D,
                "").apply("xtweak.config");

        public static final ConfigBooleanHotkeyedWithSettings AIR_CONTROL = new ConfigBooleanHotkeyedWithSettings(
                "specialMovementAirControl", true, "", ImmutableList.of(AIR_WISH_SPEED, AIR_ACCELERATE),
                "").apply("xtweak.config");

        public static final ConfigDouble SOFT_CAP = new ConfigDouble(
                "specialMovementSoftCap", 0.5D, 0.1D, 1.5D,
                "").apply("xtweak.config");

        public static final ConfigDouble HARD_CAP = new ConfigDouble(
                "specialMovementHardCap", 1.25D, 0.5D, 3.0D,
                "").apply("xtweak.config");

        public static final ConfigBoolean HARD_TURN = new ConfigBoolean(
                "specialMovementHardTurn", false,
                "").apply("xtweak.config");

        public static final ConfigBooleanHotkeyedWithSettings BUNNY_HOP = new ConfigBooleanHotkeyedWithSettings(
                "specialMovementBunnyHop", true, "", ImmutableList.of(SOFT_CAP, HARD_CAP, HARD_TURN),
                "").apply("xtweak.config");

        public static final ConfigHotkey DASH_HOTKEY = new ConfigHotkey(
                "specialMovementDashHotkey", "",
                KeybindSettings.create(KeybindSettings.Context.ANY, fi.dy.masa.malilib.hotkeys.KeyAction.PRESS, false, false, false, true),
                "").apply("xtweak.config");

        public static final ConfigDouble DASH_SPEED = new ConfigDouble(
                "specialMovementDashSpeed", 0.6D, 0.1D, 1.5D,
                "").apply("xtweak.config");

        public static final ConfigInteger DASH_COOLDOWN = new ConfigInteger(
                "specialMovementDashCooldown", 10, 0, 100,
                "").apply("xtweak.config");

        public static final ConfigInteger DASH_CHARGES = new ConfigInteger(
                "specialMovementDashCharges", 1, 1, 5, false,
                "").apply("xtweak.config");

        public static final ConfigBoolean DASH_INFINITE = new ConfigBoolean(
                "specialMovementDashInfinite", false,
                "").apply("xtweak.config");

        public static final ConfigInteger JUMP_COUNT = new ConfigInteger(
                "specialMovementJumpCount", 2, 1, 10,
                "").apply("xtweak.config");

        public static final ConfigDouble JUMP_POWER = new ConfigDouble(
                "specialMovementJumpPower", 1.0D, 0.5D, 2.0D,
                "").apply("xtweak.config");

        public static final ConfigBoolean JUMP_INFINITE = new ConfigBoolean(
                "specialMovementJumpInfinite", false,
                "").apply("xtweak.config");

        public static final ConfigBooleanHotkeyedWithSettings MULTI_JUMP = new ConfigBooleanHotkeyedWithSettings(
                "specialMovementMultiJump", false, "",
                ImmutableList.of(JUMP_COUNT, JUMP_POWER, JUMP_INFINITE),
                "").apply("xtweak.config");

        public static final ConfigBooleanHotkeyedWithSettings DASH = new ConfigBooleanHotkeyedWithSettings(
                "specialMovementDash", true, "",
                ImmutableList.of(DASH_SPEED, DASH_COOLDOWN, DASH_CHARGES, DASH_INFINITE, DASH_HOTKEY),
                "").apply("xtweak.config");

        public static final ConfigDouble SWIM_MULTIPLIER = new ConfigDouble(
                "specialMovementSwimMultiplier", 1.5D, 1.0D, 4.0D,
                "").apply("xtweak.config");

        public static final ConfigBooleanHotkeyedWithSettings SWIM_BOOST = new ConfigBooleanHotkeyedWithSettings(
                "specialMovementSwimBoost", false, "", ImmutableList.of(SWIM_MULTIPLIER),
                "").apply("xtweak.config");

        public static final ConfigBoolean WALL_FX = new ConfigBoolean(
                "specialMovementWallFx", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean WALL_FACE_ONLY = new ConfigBoolean(
                "specialMovementWallFaceOnly", true,
                "").apply("xtweak.config");

        public static final ConfigDouble WALL_SPEED = new ConfigDouble(
                "specialMovementWallSpeed", 20.0D, 10.0D, 30.0D,
                "").apply("xtweak.config");

        public static final ConfigBoolean WALL_MOMENTUM = new ConfigBoolean(
                "specialMovementWallMomentum", true,
                "").apply("xtweak.config");

        public static final ConfigDouble WALL_ACCEL_TIME = new ConfigDouble(
                "specialMovementWallAccelTime", 0.8D, 0.1D, 5.0D,
                "").apply("xtweak.config");

        public static final ConfigDouble WALL_DECEL_TIME = new ConfigDouble(
                "specialMovementWallDecelTime", 0.8D, 0.1D, 5.0D,
                "").apply("xtweak.config");

        public static final ConfigCurve WALL_ACCEL_CURVE = new ConfigCurve(
                "specialMovementWallAccelCurve",
                "",
                ink.xiuming.xtweak.math.Curve.defaultWallSpeed()).apply("xtweak.config");

        public static final ConfigCurve WALL_DECEL_CURVE = new ConfigCurve(
                "specialMovementWallDecelCurve",
                "",
                ink.xiuming.xtweak.math.Curve.defaultWallSpeed()).apply("xtweak.config");

        public static final ConfigBoolean WALL_SIDE_JUMP_KEEP = new ConfigBoolean(
                "specialMovementWallSideJumpKeep", true,
                "").apply("xtweak.config");

        public static final ConfigBooleanWithSettings WALL_SLIDE_JUMP = new ConfigBooleanWithSettings(
                "specialMovementWallJump", true, ImmutableList.of(WALL_SIDE_JUMP_KEEP),
                "")
                .apply("xtweak.config");

        public static final ConfigBooleanHotkeyedWithSettings WALL_SLIDE = new ConfigBooleanHotkeyedWithSettings(
                "specialMovementWallSlide", false, "",
                ImmutableList.of(WALL_SPEED, WALL_ACCEL_TIME, WALL_ACCEL_CURVE, WALL_DECEL_TIME, WALL_DECEL_CURVE, WALL_MOMENTUM, WALL_SLIDE_JUMP, WALL_FACE_ONLY, WALL_FX),
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                AIR_CONTROL, BUNNY_HOP, DASH, MULTI_JUMP, SWIM_BOOST, WALL_SLIDE);

        static
        {
            ConfigVisibility.register(WALL_SPEED, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_FACE_ONLY, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_FX, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_ACCEL_TIME, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_DECEL_TIME, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_ACCEL_CURVE, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_DECEL_CURVE, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_MOMENTUM, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_SLIDE_JUMP, WALL_SLIDE::getBooleanValue);
            ConfigVisibility.register(WALL_SIDE_JUMP_KEEP, () -> WALL_SLIDE.getBooleanValue()
                    && WALL_SLIDE_JUMP.getBooleanValue());
        }
    }

    public static class PerformanceHud
    {
        public static final ConfigHudLayout HUD_LAYOUT = new ConfigHudLayout(
                "performanceHudLayout",
                "",
                "performanceHud",
                new HudLayout(HudAnchor.TOP_LEFT, 0.01D, 0.01D, 1.0D))
                .apply("xtweak.config");

        public static final ConfigBoolean SHOW_FPS = new ConfigBoolean(
                "performanceHudShowFps", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean SHOW_ENTITIES = new ConfigBoolean(
                "performanceHudShowEntities", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean SHOW_PARTICLES = new ConfigBoolean(
                "performanceHudShowParticles", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean SHOW_PACKETS = new ConfigBoolean(
                "performanceHudShowPackets", true,
                "").apply("xtweak.config");

        public static final ConfigBoolean SHOW_ITEM_INSTANCING = new ConfigBoolean(
                "performanceHudShowItemInstancing", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                HUD_LAYOUT, SHOW_FPS, SHOW_ENTITIES, SHOW_PARTICLES, SHOW_PACKETS, SHOW_ITEM_INSTANCING);
    }

    public static class QuickPack
    {
        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of();
    }


    public static class EntityRenderOptimization
    {
        public static final ConfigBooleanConflicting OCCLUSION = makeOcclusion();

        private static ConfigBooleanConflicting makeOcclusion()
        {
            ConfigBooleanConflicting config = new ConfigBooleanConflicting(
                    "entityRenderOcclusion", true,
                    "",
                    "entityculling", "liubai");
            config.apply("xtweak.config");
            return config;
        }

        public static final ConfigInteger CHECKS_PER_FRAME = new ConfigInteger(
                "occlusionCullingChecksPerFrame", 32, 1, 512,
                "").apply("xtweak.config");

        public static final ConfigInteger CONFIRM_FRAMES = new ConfigInteger(
                "occlusionCullingConfirmFrames", 2, 1, 10,
                "").apply("xtweak.config");

        public static final ConfigInteger MIN_DISTANCE = new ConfigInteger(
                "occlusionCullingMinDistance", 4, 0, 64,
                "").apply("xtweak.config");

        public static final ConfigInteger NAMETAG_DISTANCE = new ConfigInteger(
                "renderDetailNameTagDistance", 48, 0, 256,
                "").apply("xtweak.config");

        public static final ConfigInteger SHADOW_DISTANCE = new ConfigInteger(
                "renderDetailShadowDistance", 24, 0, 256,
                "").apply("xtweak.config");

        public static final ConfigInteger PARTICLE_LIMIT = new ConfigInteger(
                "renderDetailParticleLimit", 4096, 0, 20000,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                OCCLUSION, CHECKS_PER_FRAME, CONFIRM_FRAMES, MIN_DISTANCE,
                NAMETAG_DISTANCE, SHADOW_DISTANCE, PARTICLE_LIMIT);
    }

    public static class ThreadTweak
    {
        public static final ConfigInteger MAIN_PRIORITY = new ConfigInteger(
                "threadTweakMainPriority", 10, 1, 10,
                "").apply("xtweak.config");

        public static final ConfigInteger SERVER_PRIORITY = new ConfigInteger(
                "threadTweakServerPriority", 8, 1, 10,
                "").apply("xtweak.config");

        public static final ConfigInteger BOOTSTRAP_PRIORITY = new ConfigInteger(
                "threadTweakBootstrapPriority", 10, 1, 10,
                "").apply("xtweak.config");

        public static final ConfigBoolean GC_AFTER_BOOTSTRAP = new ConfigBoolean(
                "threadTweakGcAfterBootstrap", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MAIN_PRIORITY, SERVER_PRIORITY, BOOTSTRAP_PRIORITY, GC_AFTER_BOOTSTRAP);
    }

    public static class ServerPingerFix
    {
        public static final ConfigInteger KEEP_ALIVE_SECONDS = new ConfigInteger(
                "serverPingerFixKeepAliveSeconds", 30, 1, 300,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(KEEP_ALIVE_SECONDS);
    }

    public static class LazyDfu
    {
        public static final ConfigBoolean GC_AFTER_INIT = new ConfigBoolean(
                "lazyDfuGcAfterInit", true,
                "").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(GC_AFTER_INIT);
    }

    public static class OverlayModify
    {
        public static final ConfigDouble FIRE_HEIGHT = new ConfigDouble(
                "fireOverlayHeight", 1.0D, 0.25D, 2.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble FIRE_OPACITY = new ConfigDouble(
                "fireOverlayOpacity", 0.9D, 0.0D, 1.0D,
                "")
                .apply("xtweak.config");

        public static final ConfigDouble PUMPKIN_OPACITY = new ConfigDouble(
                "pumpkinOverlayOpacity", 1.0D, 0.0D, 1.0D,
                "")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> FIRE_OPTIONS = ImmutableList.of(
                FIRE_HEIGHT, FIRE_OPACITY);

        public static final ImmutableList<IConfigBase> PUMPKIN_OPTIONS = ImmutableList.of(
                PUMPKIN_OPACITY);
    }

    public static class ConfigProfiles
    {
        public static final ConfigActionButton MANAGE = new ConfigActionButton(
                "configProfiles",
                "",
                "xtweak.config.button.configProfiles")
                .apply("xtweak.config")
                .action(() -> net.minecraft.client.Minecraft.getInstance()
                        .setScreen(new ink.xiuming.xtweak.gui.ConfigProfilesScreen()));

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MANAGE);
    }
}
