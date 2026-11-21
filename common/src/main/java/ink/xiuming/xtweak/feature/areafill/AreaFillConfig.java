package ink.xiuming.xtweak.feature.areafill;

import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.ConfigEnums;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import ink.xiuming.xtweak.options.ConfigVisibility;

public final class AreaFillConfig
{
    public static final ConfigHotkey SELECT_POINT_HOTKEY = new ConfigHotkey(
            "areaFillSelectPointHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final ConfigHotkey SELECT_BLOCK_HOTKEY = new ConfigHotkey(
            "areaFillSelectBlockHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final ConfigHotkey CLEAR_BLOCK_HOTKEY = new ConfigHotkey(
            "areaFillClearBlockHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final ConfigHotkey TOGGLE_FILL_HOTKEY = new ConfigHotkey(
            "areaFillToggleHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final ConfigOptionList SELECT_MODE = new ConfigOptionList(
            "areaFillSelectMode", ink.xiuming.xtweak.feature.selection.SelectionMode.BUILTIN,
            "")
            .apply("xtweak.config");

    public static final ConfigOptionList MODE = new ConfigOptionList(
            "areaFillMode", ConfigEnums.AreaFillMode.NORMAL,
            "")
            .apply("xtweak.config");

    public static final ConfigOptionList FILL_TYPE = new ConfigOptionList(
            "areaFillFillType", ConfigEnums.AreaFillFillType.AIR_ONLY,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger VOLUME_LIMIT = new ConfigInteger(
            "areaFillVolumeLimit", 4096, 1, Integer.MAX_VALUE,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger PLACE_PER_TICK = new ConfigInteger(
            "areaFillPlacePerTick", 4, 1, 16,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger BREAK_PER_TICK = new ConfigInteger(
            "areaFillBreakPerTick", 4, 1, 16,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger RETRIES = new ConfigInteger(
            "areaFillRetries", 3, 0, 10,
            "")
            .apply("xtweak.config");

    public static final ConfigBoolean HIGHLIGHT = new ConfigBoolean(
            "areaFillHighlight", true,
            "")
            .apply("xtweak.config");

    public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
            SELECT_POINT_HOTKEY,
            SELECT_BLOCK_HOTKEY,
            CLEAR_BLOCK_HOTKEY,
            TOGGLE_FILL_HOTKEY,
            SELECT_MODE,
            MODE,
            FILL_TYPE,
            VOLUME_LIMIT,
            PLACE_PER_TICK,
            BREAK_PER_TICK,
            RETRIES,
            HIGHLIGHT
    );

    static
    {
        ConfigVisibility.register(FILL_TYPE, () ->
        {
            Object value = MODE.getOptionListValue();
            return value != ConfigEnums.AreaFillMode.REPLACE;
        });

        ConfigVisibility.register(SELECT_POINT_HOTKEY,
                () -> SELECT_MODE.getOptionListValue() == ink.xiuming.xtweak.feature.selection.SelectionMode.BUILTIN);
    }

    private AreaFillConfig()
    {
    }
}
