package ink.xiuming.xtweak.config;

import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;

/**
 * 「容器填充」的子设置。
 *
 * <p>四个热键 / 选项：</p>
 * <ul>
 *   <li>模式切换：复制模式 ⇄ 粘贴模式（默认复制）；</li>
 *   <li>复制/粘贴：同一个键，动作由当前模式决定；</li>
 *   <li>清空：清掉已保存快照（AB 片模式同时清 A 和 B）；</li>
 *   <li>填充类型：单类 / AB 片；</li>
 *   <li>方块白名单：沿用工程里的 LPC 式方块列表控件。</li>
 * </ul>
 */
public final class ContainerFillConfig
{
    /** 默认白名单：漏斗 / 投掷器 / 发射器 / 合成器（均原版方块）。 */
    private static final ImmutableList<String> DEFAULT_WHITELIST = ImmutableList.of(
            "minecraft:hopper",
            "minecraft:dropper",
            "minecraft:dispenser",
            "minecraft:crafter"
    );

    /** 模式切换热键（默认不绑键）。 */
    public static final ConfigHotkey MODE_TOGGLE_HOTKEY = new ConfigHotkey(
            "containerFillModeToggleHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "模式切换 —— 在「复制模式」与「粘贴模式」之间切换[默认不绑键；默认复制模式]")
            .apply("xtweak.config");

    /** 复制/粘贴热键：同一个键，按当前模式决定复制还是粘贴。 */
    public static final ConfigHotkey ACTION_HOTKEY = new ConfigHotkey(
            "containerFillActionHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "复制/粘贴 —— 对准星指向的白名单容器执行当前模式的动作[默认不绑键]")
            .apply("xtweak.config");

    /** 清空快照热键。 */
    public static final ConfigHotkey CLEAR_HOTKEY = new ConfigHotkey(
            "containerFillClearHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "清空快照 —— 清掉当前保存的容器数据（AB 片模式同时清 A 与 B）[默认不绑键]")
            .apply("xtweak.config");

    /** 仅在潜行时执行复制/粘贴（默认关）。 */
    public static final fi.dy.masa.malilib.config.options.ConfigBoolean ONLY_WHEN_SNEAKING =
            new fi.dy.masa.malilib.config.options.ConfigBoolean(
                    "containerFillSneakOnly", true,
                    "仅潜行时使用 —— 打开后，只有按住潜行键时才执行复制/粘贴（方便平时正常开容器查看）；"
                            + "潜行开箱需要主手为空，快捷栏没有空格时会提示")
                    .apply("xtweak.config");

    /** 填充类型：单类 / AB 片。 */
    public static final ConfigOptionList FILL_TYPE = new ConfigOptionList(
            "containerFillType", ConfigEnums.ContainerFillType.SINGLE,
            "填充类型 —— 单类[一份快照] / AB 片[保存 A、B 两份快照，粘贴按 A→B→A→B 轮换]")
            .apply("xtweak.config");

    /** 方块白名单（LPC 式列表控件，默认 4 类原版容器）。 */
    public static final ListConfigBase WHITELIST = new ListConfigBase(
            "containerFillWhitelist",
            "方块白名单 —— 只有名单里的方块容器能被复制/粘贴（默认漏斗 / 投掷器 / 发射器 / 合成器）",
            ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY, DEFAULT_WHITELIST)
            .apply("xtweak.config");

    /** 界面顺序：模式切换 → 复制/粘贴 → 清空 → 填充类型 → 白名单。 */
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
