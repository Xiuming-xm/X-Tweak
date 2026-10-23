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

/**
 * 「范围填充」的子设置。
 *
 * <p>A/B/C/D 四个动作键默认都不绑，玩家按需配置。模式与填充类型是下拉项，
 * 不额外占热键。</p>
 */
public final class AreaFillConfig
{
    /** 设置/刷新选区第一个/第二个角点（第三次按重新从第一个开始）。 */
    public static final ConfigHotkey SELECT_POINT_HOTKEY = new ConfigHotkey(
            "areaFillSelectPointHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "选区取点 —— 第一次按设第一点，第二次按设第二点；已有两点时再按重新从第一点开始[默认不绑键]")
            .apply("xtweak.config");

    /** 选择方块：普通模式选一种；马赛克模式第一次/第二次各选一种。 */
    public static final ConfigHotkey SELECT_BLOCK_HOTKEY = new ConfigHotkey(
            "areaFillSelectBlockHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "选择方块 —— 普通模式选一种方块；马赛克模式选第一种，再对准另一种方块选第二种；"
                    + "马赛克可瞄准空气选择空气[默认不绑键]")
            .apply("xtweak.config");

    /** 清空已选择的方块（不清选区角点）。 */
    public static final ConfigHotkey CLEAR_BLOCK_HOTKEY = new ConfigHotkey(
            "areaFillClearBlockHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "清空方块选择 —— 只清普通/马赛克已选的方块，不清两个选区角点[默认不绑键]")
            .apply("xtweak.config");

    /** 开始/停止填充。 */
    public static final ConfigHotkey TOGGLE_FILL_HOTKEY = new ConfigHotkey(
            "areaFillToggleHotkey", "",
            KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
            "开始/停止填充 —— 选区与方块都有效时开始；填充中再按则停止[默认不绑键]")
            .apply("xtweak.config");

    /** 普通填充 / 马赛克填充 / 替换填充。 */
    public static final ConfigOptionList MODE = new ConfigOptionList(
            "areaFillMode", ConfigEnums.AreaFillMode.NORMAL,
            "填充模式 —— 普通[整片同一种方块] / 马赛克[两种方块按坐标奇偶交错] / "
                    + "替换[选两种方块：先选替换用的，再选要被替换的；只把后者拆掉换成前者]")
            .apply("xtweak.config");

    /** 只填充空气 / 破坏原有方块。 */
    public static final ConfigOptionList FILL_TYPE = new ConfigOptionList(
            "areaFillFillType", ConfigEnums.AreaFillFillType.AIR_ONLY,
            "填充类型 —— 只填充空气[已有方块不碰] / 破坏原有方块[按格替换：已是目标跳过，不同则破坏再放]")
            .apply("xtweak.config");

    /** 选区体积上限（默认 4096；可调大，但超大选区会显著变慢）。 */
    public static final ConfigInteger VOLUME_LIMIT = new ConfigInteger(
            "areaFillVolumeLimit", 4096, 1, Integer.MAX_VALUE,
            "选区体积上限 —— 超过该格数直接拒绝开始[默认 4096；可调大，超大选区会变慢]")
            .apply("xtweak.config");

    /** 每 tick 最多放置几格（投影打印机式批量）。 */
    public static final ConfigInteger PLACE_PER_TICK = new ConfigInteger(
            "areaFillPlacePerTick", 4, 1, 16,
            "每刻放置数 —— 每游戏刻最多放置几格[默认 4，范围 1~16；过高可能被服务端/反作弊拒绝]")
            .apply("xtweak.config");

    /** 每 tick 最多破坏几格（仅对能秒破/创造模式生效）。 */
    public static final ConfigInteger BREAK_PER_TICK = new ConfigInteger(
            "areaFillBreakPerTick", 4, 1, 16,
            "每刻破坏数 —— 仅对创造/秒破方块批量生效；普通生存方块服务端一次只能挖一个，仍会逐格挖"
                    + "[默认 4，范围 1~16]")
            .apply("xtweak.config");

    /** 单格破坏/放置失败后的重试次数，超过后跳过该格。 */
    public static final ConfigInteger RETRIES = new ConfigInteger(
            "areaFillRetries", 3, 0, 10,
            "失败重试 —— 单格破坏/放置失败后最多重试几次，超过后跳过继续[默认 3，范围 0~10]")
            .apply("xtweak.config");

    /** 填充目标高亮。 */
    public static final ConfigBoolean HIGHLIGHT = new ConfigBoolean(
            "areaFillHighlight", true,
            "填充高亮 —— 选区框、可填充目标格青色、够不到/失败格橙色[默认开；纯客户端渲染]")
            .apply("xtweak.config");

    public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
            SELECT_POINT_HOTKEY,
            SELECT_BLOCK_HOTKEY,
            CLEAR_BLOCK_HOTKEY,
            TOGGLE_FILL_HOTKEY,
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
        // 替换模式本质就是「先把要被替换的方块破坏掉、再放下替换用方块」，
        // 「只填充空气 / 破坏原有方块」这个选择对它没有意义 ⇒ 该模式下把这一项从界面上隐藏。
        ConfigVisibility.register(FILL_TYPE, () ->
        {
            Object value = MODE.getOptionListValue();
            return value != ConfigEnums.AreaFillMode.REPLACE;
        });
    }

    private AreaFillConfig()
    {
    }
}
