package ink.xiuming.xtweak.config;

import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;

public final class ContainerFillConfig
{
    private static final ImmutableList<String> DEFAULT_WHITELIST = ImmutableList.of(
            "minecraft:hopper",
            "minecraft:dropper",
            "minecraft:dispenser",
            "minecraft:crafter"
    );

    public static final ConfigHotkey MODE_TOGGLE_HOTKEY = new ConfigHotkey(
            "containerFillModeToggleHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final ConfigHotkey ACTION_HOTKEY = new ConfigHotkey(
            "containerFillActionHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final ConfigHotkey CLEAR_HOTKEY = new ConfigHotkey(
            "containerFillClearHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "")
            .apply("xtweak.config");

    public static final fi.dy.masa.malilib.config.options.ConfigBoolean ONLY_WHEN_SNEAKING =
            new fi.dy.masa.malilib.config.options.ConfigBoolean(
                    "containerFillSneakOnly", true,
                    "")
                    .apply("xtweak.config");

    public static final ConfigOptionList FILL_TYPE = new ConfigOptionList(
            "containerFillType", ConfigEnums.ContainerFillType.SINGLE,
            "")
            .apply("xtweak.config");

    public static final ListConfigBase WHITELIST = new ListConfigBase(
            "containerFillWhitelist",
            "方块白名单 —— 只有名单里的方块容器能被复制/粘贴（默认漏斗 / 投掷器 / 发射器 / 合成器）",
            ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY, DEFAULT_WHITELIST)
            .apply("xtweak.config");

    public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
            MODE_TOGGLE_HOTKEY,
            ACTION_HOTKEY,
            CLEAR_HOTKEY,
            FILL_TYPE,
            ONLY_WHEN_SNEAKING,
            WHITELIST
    );

    private ContainerFillConfig()
    {
    }
}
