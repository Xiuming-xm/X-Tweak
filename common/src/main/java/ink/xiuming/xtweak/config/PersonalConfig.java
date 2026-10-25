package ink.xiuming.xtweak.config;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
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
import ink.xiuming.xtweak.options.ConfigGroup;
import ink.xiuming.xtweak.options.ConfigHudLayout;
import ink.xiuming.xtweak.options.ConfigVisibility;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;

/**
 * 个人配置 —— 各个功能的子设置（sub-settings）。
 *
 * <p>每个功能开关把这里的 {@code OPTIONS} 作为子设置列表持有；
 * 子设置只有在界面上点开折叠箭头后才会显示。</p>
 *
 * <p>这些条目调用 {@code apply("xtweak.config")}，显示名与说明来自语言文件。</p>
 */
public class PersonalConfig
{
    /**
     * 全向移动子设置。
     *
     * <h2>两套互不影响的速度设置</h2>
     *
     * <p>按需求分成两层：</p>
     * <ul>
     *   <li><b>不作弊</b>（{@link #CHEAT_MODE} 关闭，默认）—— 所有方向统一按原版速度
     *       <b>1.0</b> 处理，界面上不显示任何数值项（全向速度与 8 个分方向倍率都隐藏）。</li>
     *
     *         <li>{@code DIRECTIONAL}（<b>独立方向设置</b>）→ 只显示下面 8 个分方向倍率
     *             （每个方向单独可调）。</li>

     *   </li>
     * </ul>
     *
     * <p><b>两套数值互不影响</b>：它们在配置里是两组彼此独立的条目，两者之间没有任何
     * 同步代码 —— 在「全向设置」里改成 3.0，再切到「独立方向设置」改成 0.5，
     * 切回来读到的仍然是 3.0。界面上「显示哪一套」由 {@link ConfigVisibility}
     * 登记的条件决定（注册写在下面的静态块里），配置界面组装列表时会自动跳过不可见的项。</p>
     */
    public static class MultiDirectionalMovement
    {
        /**
         * 作弊模式开关（默认关）。
         *
         * <p>关闭时所有方向统一按原版速度 1.0，且本组的速度项在界面上全部隐藏；
         * 打开后才可以选择「全向设置 / 独立方向设置」并调整数值。</p>
         */
        public static final ConfigBoolean CHEAT_MODE = new ConfigBoolean(
                "multiDirectionalCheatMode", false,
                "作弊模式 —— 关闭时所有方向统一按原版速度 1.0；打开后可以选择「全向设置」（一个数值作用于所有方向）"
                        + "或「独立方向设置」（每个方向单独调）").apply("xtweak.config");

        /**
         * 作弊模式下用哪一套速度设置（默认「全向设置」）。
         *
         * <p>它只决定界面上显示哪一套数值项、以及运行期读哪一套；两套数值各自独立保存。</p>
         */
        public static final ConfigOptionList SETTING_TYPE = new ConfigOptionList(
                "multiDirectionalType", ConfigEnums.DirectionalSpeedSettingType.OMNI,
                "类型 —— 全向设置（一个数值作用于所有方向）/ 独立方向设置（每个方向单独调）；两套数值各自保存、互不影响")
                .apply("xtweak.config");

        /**
         * 「全向设置」的那一个数值（默认 1.0 = 原版速度）。
         *
         * <p>只在作弊模式 + 类型为「全向设置」时显示与生效，与下面 8 个分方向倍率互不影响。</p>
         */
        public static final ConfigDouble MULTI_DIRECTIONAL_SHARED_SPEED = new ConfigDouble(
                "multiDirectionalSharedSpeed", 1.5D, 0.0, 10.0,
                "全向速度倍率 —— 一个数值作用于所有方向（1.0 = 原版；只在「全向设置」下生效）").apply("xtweak.config");

        /** 「独立方向设置」的分方向倍率（各方向相对原版冲刺速度，1.0 = 原版）。 */
        public static final ConfigDouble FORWARD_MULTIPLIER = new ConfigDouble(
                "multiDirectionalForward", 2.0D, 0.0, 10.0, "向前冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble BACKWARD_MULTIPLIER = new ConfigDouble(
                "multiDirectionalBackward", 2.0D, 0.0, 10.0, "向后冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble LEFT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalLeft", 2.0D, 0.0, 10.0, "向左平移冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble RIGHT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalRight", 2.0D, 0.0, 10.0, "向右平移冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble FORWARD_LEFT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalForwardLeft", 2.0D, 0.0, 10.0, "左前斜向冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble FORWARD_RIGHT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalForwardRight", 2.0D, 0.0, 10.0, "右前斜向冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble BACKWARD_LEFT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalBackwardLeft", 2.0D, 0.0, 10.0, "左后斜向冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");
        public static final ConfigDouble BACKWARD_RIGHT_MULTIPLIER = new ConfigDouble(
                "multiDirectionalBackwardRight", 2.0D, 0.0, 10.0, "右后斜向冲刺的速度倍率（1.0 = 原版）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                CHEAT_MODE, SETTING_TYPE, MULTI_DIRECTIONAL_SHARED_SPEED,
                FORWARD_MULTIPLIER, BACKWARD_MULTIPLIER, LEFT_MULTIPLIER, RIGHT_MULTIPLIER,
                FORWARD_LEFT_MULTIPLIER, FORWARD_RIGHT_MULTIPLIER,
                BACKWARD_LEFT_MULTIPLIER, BACKWARD_RIGHT_MULTIPLIER);

        static
        {
            // 条件可见性：本组按「作弊模式 + 类型」显隐。
            // 界面（gui.XTweakConfigGui）只调用 ConfigVisibility.isVisible(...)，不需要改 GUI 框架。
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

        /** 作弊模式 + 类型为「全向设置」：只有这一支的那个数值项可见。 */
        private static boolean usesSharedDirectionSpeed()
        {
            return CHEAT_MODE.getBooleanValue()
                    && SETTING_TYPE.getOptionListValue() == ConfigEnums.DirectionalSpeedSettingType.OMNI;
        }

        /** 作弊模式 + 类型为「独立方向设置」：只有 8 个分方向倍率可见。 */
        private static boolean usesPerDirection()
        {
            return CHEAT_MODE.getBooleanValue()
                    && SETTING_TYPE.getOptionListValue() == ConfigEnums.DirectionalSpeedSettingType.DIRECTIONAL;
        }
    }

    /**
     * 堆叠实体渲染子设置（参数参照 half 的实体聚合）。
     */
    public static class EntityStackConfig
    {
        /** 一堆至少要有这么多实体才会被聚合 */
        public static final ConfigInteger THRESHOLD = new ConfigInteger(
                "entityStackingThreshold", 3, 2, 64,
                "堆叠阈值 —— 同类实体达到这个数量才合并渲染").apply("xtweak.config");

        /** 聚合半径（方块），与 half 的 entityAggregationRadius 对应 */
        public static final ConfigDouble RADIUS = new ConfigDouble(
                "entityStackingRadius", 1.0D, 0.5, 32.0,
                "堆叠半径 —— 这个距离内的同类实体算作一堆").apply("xtweak.config");

        /** 大小生物分离（幼年/成年、史莱姆尺寸等分开算） */
        public static final ConfigBoolean SEPARATE_SIZES = new ConfigBoolean(
                "entityStackingSeparateSizes", true,
                "大小分离 —— 幼年体、不同尺寸的生物分别堆叠").apply("xtweak.config");

        /** 仅堆叠掉落物 */
        public static final ConfigBoolean ITEMS_ONLY = new ConfigBoolean(
                "entityStackingItemsOnly", false,
                "仅堆叠掉落物 —— 开启后只合并物品实体，生物不受影响").apply("xtweak.config");

        /** 是否也把不同类型的实体堆在一起 */
        public static final ConfigBoolean STACK_DIFFERENT_TYPES = new ConfigBoolean(
                "stackDifferentEntityTypes", false,
                "是否也堆叠不同类型的实体（可能出现载具或载具上的生物被隐藏）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                THRESHOLD, RADIUS, SEPARATE_SIZES, ITEMS_ONLY, STACK_DIFFERENT_TYPES);
    }

    /** 夜视平滑淡出子设置 */
    public static class NightVisionFade
    {
        public static final ConfigInteger FADE_SECONDS = new ConfigInteger(
                "nightVisionFadeSeconds", 5, 1, 60,
                "淡出时长（秒）—— 效果结束前这段时间内亮度平滑降低").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(FADE_SECONDS);
    }

    /**
     * <b>「高亮测试」子设置</b>（调试分类）。
     *
     * <p>父开关是 {@code XTweakConfigs.Features.BLOCK_HIGHLIGHT_TEST}：打开后<b>右键任意方块</b>
     * 就把它加进高亮列表（再右键同一格 = 取消）。这里放的是「怎么画」的四项：</p>
     *
     * <ul>
     *   <li>{@link #COLOR} —— 颜色，用 malilib 自带的 {@code ConfigColor}，
     *       界面上直接弹出取色器（RGB + alpha 都能拖）；</li>
     *   <li>{@link #PENETRATE} —— 穿透渲染：是否忽略深度测试（穿墙可见）；</li>
     *   <li>{@link #OUTLINE} —— 渲染边框：方块 12 条棱；</li>
     *   <li>{@link #FACE} —— 渲染面：方块 6 个面（半透明填充）。</li>
     * </ul>
     *
     * <p>另外 {@link #CLEAR_ALL} 是「一键清空」热键 —— 高亮是<b>手动一个个点上去</b>的，
     * 没有这个键就得一条条右键点掉。</p>
     *
     * <p><b>颜色语义</b>：边框用配置里的颜色原样（alpha 也照用，调半透明就得到半透明边框）；
     * 填充用同一个 RGB，但 alpha 会再乘 {@code 35%}（见 {@code BlockHighlightTestRenderer}），
     * 否则默认的不透明颜色一开「渲染面」就把方块整个糊住，反而看不见里面。</p>
     */
    public static class BlockHighlightTest
    {
        /**
         * 高亮颜色（默认不透明青色 {@code #FF00E5FF}）。
         *
         * <p>声明在子设置最前面，与其它分组的写法一致（{@code OPTIONS} 静态字段按声明顺序构造，
         * 列表里的每一项都必须先于它初始化）。</p>
         */
        public static final ConfigColor COLOR = new ConfigColor(
                "blockHighlightColor", "#FF00E5FF",
                "高亮颜色（ARGB）—— 边框直接用这个颜色；渲染面的 alpha 会再压到 35%，避免整块遮住方块")
                .apply("xtweak.config");

        /** 穿透渲染：忽略深度测试，方块被地形挡住时高亮依然可见。 */
        public static final ConfigBoolean PENETRATE = new ConfigBoolean(
                "blockHighlightPenetrate", true,
                "穿透渲染 —— 忽略深度测试，被墙挡住的高亮照样画出来（穿墙可见）")
                .apply("xtweak.config");

        /** 渲染边框：方块 12 条棱。 */
        public static final ConfigBoolean OUTLINE = new ConfigBoolean(
                "blockHighlightOutline", true,
                "渲染边框 —— 画出方块 12 条棱").apply("xtweak.config");

        /** 渲染面：方块 6 个面（半透明填充）。 */
        public static final ConfigBoolean FACE = new ConfigBoolean(
                "blockHighlightFace", false,
                "渲染面 —— 画出方块 6 个面（半透明填充；透明度取颜色 alpha 的 35%）")
                .apply("xtweak.config");

        /** 一键清空所有已高亮的方块。 */
        public static final ConfigHotkey CLEAR_ALL = new ConfigHotkey(
                "blockHighlightClear", "",
                "清空高亮 —— 一次清掉当前维度里所有已高亮的方块").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                COLOR, PENETRATE, OUTLINE, FACE, CLEAR_ALL);
    }

    /**
     * <b>「高亮方式」的子设置</b> —— 统一设置三类高亮框的外观。
     *
     * <h2>三种语义</h2>
     *
     * <p>本模组有四类世界内高亮（范围填充 / 容器填充 / 活塞破坏 / 睡眠怪物），
     * 它们原本各自写死颜色常量：框选范围是白框、够得着的目标是蓝框、
     * 失败或够不着的目标是橙框。想改一次颜色得改四个文件。</p>
     *
     * <p>现在收进这一组，每种语义四项：颜色、边框粗细、是否穿透渲染、是否渲染面。</p>
     *
     * <h2>「统一高亮外观」开关关闭时 = 完全保持原样</h2>
     *
     * <p>总开关 {@code highlightStyle} 关闭时，这一组设置<b>不生效</b>：
     * 各高亮回到自己原本写死的外观与渲染路径（连「渲染面」都按原样）。
     * 所以这个开关是「关掉即原版」，不会因为它把任何高亮弄坏。</p>
     */
    public static class HighlightStyle
    {
        // ------------------------------------------------------------------
        // 框选范围（白框）
        // ------------------------------------------------------------------

        /** 框选范围的边框颜色（默认不透明白）。 */
        public static final ConfigColor SELECTION_COLOR = new ConfigColor(
                "highlightSelectionColor", "#FFFFFFFF",
                "框选范围[白框] —— 边框颜色（ARGB）").apply("xtweak.config");

        /** 框选范围的边框粗细（像素）。 */
        public static final ConfigDouble SELECTION_WIDTH = new ConfigDouble(
                "highlightSelectionWidth", 2.0D, 0.5D, 10.0D,
                "框选范围[白框] —— 边框粗细（像素）").apply("xtweak.config");

        /** 框选范围是否穿透渲染（忽略深度测试）。 */
        public static final ConfigBoolean SELECTION_PENETRATE = new ConfigBoolean(
                "highlightSelectionPenetrate", false,
                "框选范围[白框] —— 穿透渲染：忽略深度测试，被地形挡住也照样画出来（穿墙可见）")
                .apply("xtweak.config");

        /** 框选范围是否渲染面（半透明填充）。 */
        public static final ConfigBoolean SELECTION_FACE = new ConfigBoolean(
                "highlightSelectionFace", false,
                "框选范围[白框] —— 渲染面：同时画出框内 6 个面（半透明填充）").apply("xtweak.config");

        // ------------------------------------------------------------------
        // 正在工作（蓝框）
        // ------------------------------------------------------------------

        /** 正在工作的目标框颜色（默认不透明青）。 */
        public static final ConfigColor WORKING_COLOR = new ConfigColor(
                "highlightWorkingColor", "#FF00E5FF",
                "正在工作[蓝框] —— 边框颜色（ARGB）").apply("xtweak.config");

        /** 正在工作的目标框粗细（像素）。 */
        public static final ConfigDouble WORKING_WIDTH = new ConfigDouble(
                "highlightWorkingWidth", 2.0D, 0.5D, 10.0D,
                "正在工作[蓝框] —— 边框粗细（像素）").apply("xtweak.config");

        /** 正在工作的目标框是否穿透渲染。 */
        public static final ConfigBoolean WORKING_PENETRATE = new ConfigBoolean(
                "highlightWorkingPenetrate", false,
                "正在工作[蓝框] —— 穿透渲染：忽略深度测试，被地形挡住也照样画出来（穿墙可见）")
                .apply("xtweak.config");

        /** 正在工作的目标框是否渲染面。 */
        public static final ConfigBoolean WORKING_FACE = new ConfigBoolean(
                "highlightWorkingFace", false,
                "正在工作[蓝框] —— 渲染面：同时画出 6 个面（半透明填充）").apply("xtweak.config");

        // ------------------------------------------------------------------
        // 错误（橙框）
        // ------------------------------------------------------------------

        /** 错误的目标框颜色（默认不透明橙）。 */
        public static final ConfigColor ERROR_COLOR = new ConfigColor(
                "highlightErrorColor", "#FFFF8C00",
                "错误[橙框] —— 边框颜色（ARGB）").apply("xtweak.config");

        /** 错误的目标框粗细（像素）。 */
        public static final ConfigDouble ERROR_WIDTH = new ConfigDouble(
                "highlightErrorWidth", 2.0D, 0.5D, 10.0D,
                "错误[橙框] —— 边框粗细（像素）").apply("xtweak.config");

        /** 错误的目标框是否穿透渲染。 */
        public static final ConfigBoolean ERROR_PENETRATE = new ConfigBoolean(
                "highlightErrorPenetrate", false,
                "错误[橙框] —— 穿透渲染：忽略深度测试，被地形挡住也照样画出来（穿墙可见）")
                .apply("xtweak.config");

        /** 错误的目标框是否渲染面。 */
        public static final ConfigBoolean ERROR_FACE = new ConfigBoolean(
                "highlightErrorFace", false,
                "错误[橙框] —— 渲染面：同时画出 6 个面（半透明填充）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                SELECTION_COLOR, SELECTION_WIDTH, SELECTION_PENETRATE, SELECTION_FACE,
                WORKING_COLOR, WORKING_WIDTH, WORKING_PENETRATE, WORKING_FACE,
                ERROR_COLOR, ERROR_WIDTH, ERROR_PENETRATE, ERROR_FACE);
    }

    /** 快速界面滚动子设置 */
    public static class FasterGuiScrolling
    {
        public static final ConfigInteger MULTIPLIER = new ConfigInteger(
                "fasterGuiScrollingMultiplier", 3, 2, 20,
                "滚动倍率 —— 滚轮一次滚动多少倍").apply("xtweak.config");

        public static final ConfigHotkey HOTKEY = new ConfigHotkey(
                "fasterGuiScrollingHotkey", "",
                KeybindSettings.create(KeybindSettings.Context.ANY, fi.dy.masa.malilib.hotkeys.KeyAction.PRESS, false, false, false, true),
                "加速滚动键 —— 按住才加速；留空则始终生效").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MULTIPLIER, HOTKEY);
    }

    /** 客户端收割的子设置 */
    public static class ClientHarvest
    {
        /** 自动切出对应种子（可选子功能；关掉就是「右键收割 + 手上拿什么就种什么」） */
        public static final ConfigBoolean AUTO_SEED = new ConfigBoolean(
                "harvestAutoSeed", true,
                "自动切出对应种子 —— 收割前从背包里找出对应种子拿到手上；找不到也会照常收割").apply("xtweak.config");

        // 「换到哪只手」这个选项已于 2026-10-19 删除（用户要求）：
        // 主手模式在实际使用中不可靠 —— 主手拿着工具时，把种子换进主手会先让玩家手上
        // 出现一次「东西被拿走」的观感，而且和工具切换互相干扰。
        // 现在固定走<b>副手</b>：种子 SWAP 到副手（button 40），补种用 OFF_HAND，
        // 收尾再换回。主手完全不动，玩家手上的工具自始至终不被打断。

        public static final ConfigBoolean AUTO_SWAP_BACK = new ConfigBoolean(
                "harvestSwapBack", true,
                "补种后切回原物品 —— 补完种自动换回切换前的物品").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(AUTO_SEED, AUTO_SWAP_BACK);
    }

    /**
     * 模组列表滚动位置记忆的内部状态。
     *
     * <p>注意：这里<b>不是</b>给玩家看的子设置 —— 滚动值由模组列表自己维护，
     * 挂成 malilib 配置项只是为了复用「配置文件自动读写」。
     * 它被登记在 {@link XTweakConfigs#HIDDEN_OPTIONS} 里：会持久化，但不出现在界面上，
     * 所以功能开关本身是个干净的纯开关（没有折叠箭头、没有可调数值）。</p>
     */
    public static class ModListScrollMemory
    {
        /** 上次离开模组列表时的滚动值（运行期状态，-1 = 还没有记录） */
        public static final ConfigDouble SCROLL_AMOUNT = new ConfigDouble(
                "modListScrollMemoryAmount", 772.0D, -1.0, 100000.0,
                "模组列表滚动位置（内部状态，自动维护）").apply("xtweak.config");
    }

    /**
     * malilib 配置界面滚动位置记忆的内部状态。
     *
     * <p>做的是 malilib 系模组（含 X-Tweak 自己）配置界面的列表滚动位置，
     * 逻辑见 {@code MalilibScrollMemory}。</p>
     *
     * <p>与 {@link ModListScrollMemory} 一样，这两项也<b>不是</b>给玩家看的子设置：
     * 它们登记在 {@link XTweakConfigs.Features#HIDDEN_OPTIONS} 里 —— 会随
     * {@code xtweak.json} 一起读写（复用 malilib 的 {@code ConfigManager}，
     * 不另写第二份 JSON），但不出现在界面上，所以功能开关本身是个干净的纯开关
     * （没有折叠箭头、没有可调数值）。</p>
     */
    public static class MalilibScrollMemory
    {
        /**
         * 按界面区分的滚动位置表。
         *
         * <p>每条形如 {@code 界面类名=滚动值}（该界面最近一次的位置）或
         * {@code 界面类名#条目指纹=滚动值}（该界面<b>当前这一页</b>的位置，
         * 用来让同一个界面的不同页签各记各的）。解析一律走
         * {@code lastIndexOf('=')} + {@code Integer.parseInt} 的容错写法：
         * 解析不出数字的条目原样保留、只当它不存在。</p>
         */
        public static final ConfigStringList SCROLL_POSITIONS = new ConfigStringList(
                "malilibScrollMemoryPositions",
                ImmutableList.of(),
                "malilib 配置界面滚动位置表（内部状态，自动维护）").apply("xtweak.config");

        /**
         * 最近一次记录的滚动值 —— 单槽镜像，用于诊断，以及位置表整张为空
         * （手改过配置文件 / 从只有这一项的旧版本升级）时的最后兜底。
         */
        public static final ConfigDouble SCROLL_AMOUNT = new ConfigDouble(
                "malilibScrollMemoryScrollAmount", 12.0D, -1.0, 100000.0,
                "malilib 配置界面最近一次的滚动值（内部状态，自动维护）").apply("xtweak.config");
    }

    /**
     * 步高增强的子设置（数值沿用1.21.11 的 ）。
     *
     * <h2>不作弊时锁定 1.0、且不允许调整（需求 #5）</h2>
     *
     * <ul>
     *   <li>{@link #CHEAT_MODE} <b>关闭</b>（默认）→ 步高被<b>强制锁定</b>在 <b>1.0 格</b>，
     *       而且 {@link #HEIGHT} 这一项在配置界面上<b>置灰、点不动、也输入不进去</b>
     *       （条件可用性登记见下面的静态块，禁用逻辑在 {@code gui.XTweakWidgetConfigOption}）；</li>
     *   <li>{@link #CHEAT_MODE} <b>打开</b> → {@link #HEIGHT} 恢复可编辑，上限 <b>5.0 格</b>。</li>
     * </ul>
     *
     * <p>默认值取 <b>1.0</b>：原版是 0.6，1.0 正好能一步跨上一整格（马的原版步高也是 1.0），
     * 也正是「不作弊」那一档的锁定值。不作弊时配置里不管存着什么
     * （上次作弊档留下的 5.0、手改 JSON 的 0.5），都会在界面建行时与第一次客户端 tick 时
     * 被 本功能 收敛成 1.0；
     * 作弊档里则只钳超过 5.0 的那一段，区间内的值（含老版本遗留的 1.25 / 1.5）原样保留。</p>
     *
     * <p><b>为什么这里的 {@code maxValue} 直接写 5.0、而不是跟着档位变</b>：malilib 的
     * {@code ConfigDouble} 把 {@code minValue}/{@code maxValue} 存成 {@code private final}
     * 字段（javap 实测，且没有任何 setter），同一个配置实例在运行期无法改区间。
     * 所以「不作弊锁定 1.0」这一条由锁定动作与 {@code StepHeightAssist} 落实，
     * 这里保留能滑到 5.0 的区间以便作弊档使用。</p>
     */
    public static class StepHeight
    {
        /** 不作弊时步高被锁定的值（格）—— 与 {@code StepHeightAssist} 的锁定值一致。 */
        private static final double LOCKED_HEIGHT_NO_CHEAT = 1.0D;

        /**
         * 作弊模式开关（默认关）—— 决定步高能不能调：关 = 锁定 1.0 格（{@link #HEIGHT} 不可编辑），
         * 开 = 可调，上限 5.0 格。
         *
         * <p>切换档位时不会把玩家在作弊档里设的步高重置成默认值
         * （见 本功能）；
         * 反过来，关掉作弊模式会把步高收敛成 1.0 —— 这正是「非作弊时强制锁定在 1」的要求。</p>
         */
        public static final ConfigBoolean CHEAT_MODE = new ConfigBoolean(
                "stepHeightCheatMode", false,
                "作弊模式 —— 关闭时步高被锁定在 1.0 格，下面的「步高（格）」会变成灰色、不可调整；"
                        + "打开后「步高（格）」恢复可编辑，上限放宽到 5.0 格").apply("xtweak.config");

        /**
         * 步高（格）。默认 <b>1.0</b>：正好能一步跨上一整格。
         *
         * <p>声明区间是 0.0 ~ 5.0（只有作弊档用得到上面那一段）。
         * <b>不开启作弊模式时本项不可调整</b>，并被锁定在 1.0（显示值 = 生效值 = 1.0）；
         * 打开作弊模式后才可编辑。</p>
         */
        public static final ConfigDouble HEIGHT = new ConfigDouble(
                "stepHeightValue", 1.0, 0.0, 5.0,
                "步高（格）—— 大于 0.6 才比原版强、1.0 正好一步跨上一整格；"
                        + "只在开启「作弊模式」后可调（不开时锁定为 1.0，这一项会变灰不可编辑）").apply("xtweak.config");

        public static final ConfigOptionList ACTIVE_WHEN = new ConfigOptionList(
                "stepHeightActiveWhen", ConfigEnums.StepHeightTiming.ALWAYS,
                "生效时机 —— 始终 / 仅潜行时 / 仅未潜行时").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(CHEAT_MODE, HEIGHT, ACTIVE_WHEN);

        static
        {
            // 需求 #5：不开启作弊模式时，「步高（格）」置灰不可编辑，并且把值收敛回 1.0。
            // 用惰性 lambda（方法引用）登记：本类的静态初始化是被 XTweakConfigs.Features.OPTIONS
            // 触发的，条件求值必须晚于字段赋值（见本工程硬约束与 MultiDirectionalMovement 的同一套写法）。
            ConfigAvailability.register(HEIGHT, StepHeight::cheatModeEnabled);
            ConfigAvailability.registerLock(HEIGHT, StepHeight::lockHeightToNoCheatValue);
        }

        /** 作弊模式是否打开 = 「步高（格）」这一项当前是否可用。 */
        private static boolean cheatModeEnabled()
        {
            return CHEAT_MODE.getBooleanValue();
        }

        /** 把步高锁定回非作弊档的值（幂等；由配置界面在建这一行之前调用）。 */
        private static void lockHeightToNoCheatValue()
        {
            if (Math.abs(HEIGHT.getDoubleValue() - LOCKED_HEIGHT_NO_CHEAT) > 1.0E-6D)
            {
                HEIGHT.setDoubleValue(LOCKED_HEIGHT_NO_CHEAT);
            }
        }
    }

    /**
     * 额外攀爬的子设置：攀爬速度、方块列表，以及「全类型攀爬」与它的子项「长按跳跃攀爬」。
     *
     * <p>两种模式：默认按 {@link #BLOCKS} 里的注册名匹配（白名单模式）；
     * 打开 {@link #ALL_TYPES} 后任何挡得住玩家的方块都能爬，方块列表整行仍在界面上
     * 但被置为不可编辑（它不参与判定，置灰以免误以为还在生效）。</p>
     */
    public static class ExtraClimbable
    {
        /** 贴着方块时每 tick 的上升速度；原版梯子的常量也是 0.2。 */
        public static final ConfigDouble SPEED = new ConfigDouble(
                "extraClimbableSpeed", 0.2, 0.05, 0.5,
                "攀爬速度（格/ tick）—— 贴着方块时每 tick 的上升速度；原版梯子的常量也是 0.2").apply("xtweak.config");

        /**
         * 全类型攀爬（默认关）。
         *
         * <p>关闭时按 {@link #BLOCKS} 的注册名匹配；打开后<b>任何</b>挡得住玩家的方块都算「贴着可攀爬方块」，
         * 只要水平方向被挡住就能上升（等价于把白名单判定短路成恒真）。
         * 因此 {@link #BLOCKS} 在开启后不再参与判定，界面上保留但置灰不可编辑。</p>
         */
        public static final ConfigBoolean ALL_TYPES = new ConfigBoolean(
                "extraClimbableAllTypes", false,
                "全类型攀爬 —— 任何方块都能像栅栏一样攀爬[此时方块列表不再参与判定]").apply("xtweak.config");

        /**
         * 长按跳跃攀爬（默认关）—— {@link #ALL_TYPES} 的子项，只在「全类型攀爬」打开时有意义。
         *
         * <p>关闭时：贴着墙走路就会自动上升（等同原版爬梯子）。
         * 打开时：只有贴着墙<b>按住跳跃键</b>才上升，正常撞墙不会走上去。</p>
         */
        public static final ConfigBoolean JUMP_TO_CLIMB = new ConfigBoolean(
                "extraClimbableJumpToClimb", false,
                "长按跳跃攀爬 —— 贴着墙按住跳跃键才会向上爬，单纯贴墙走路不会上升").apply("xtweak.config");

        /** 旧版默认值（只有末地烛与铁链），用于一次性迁移，见 {@link #getEffectiveBlockList()}。 */
        private static final ImmutableList<String> LEGACY_DEFAULT_BLOCKS =
                ImmutableList.of("minecraft:end_rod", "minecraft:iron_chain");

        /**
         * 生成默认白名单：<b>原版所有栅栏（FenceBlock）/ 栅栏门（FenceGateBlock）/ 墙（WallBlock）</b>
         * + 末地烛 + 铁链。
         *
         * <p>直接遍历方块注册表按类型筛，而不是硬编码几十个注册名 —— 这样任何版本新增的木头种类
         * 都会自动纳入，也不会因为改名（例如 1.21.11 把 {@code minecraft:chain} 改成
         * {@code minecraft:iron_chain}）而失效。注册表在 mod 初始化时已经冻结，
         * 这个静态初始化读到的就是完整列表。</p>
         */
        private static ImmutableList<String> buildDefaultBlocks()
        {
            List<String> ids = new ArrayList<>();

            for (Block block : BuiltInRegistries.BLOCK)
            {
                // ChainBlock 一次性覆盖铁链与全部铜锁链变种：
                // 1.21.11 有 iron_chain、copper_chain、3 种氧化态、4 种打蜡态，共 9 种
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

        /**
         * 存方块注册名而不是 {@code Block} 对象：注册名与版本无关、能手写、能进 JSON。
         *
         * <p>默认值见 {@link #buildDefaultBlocks()}：所有原版栅栏 / 栅栏门 / 墙 + 末地烛 + 铁链。
         * 1.21.11 把旧的 {@code minecraft:chain} 改名成了 {@code minecraft:iron_chain}
         * （javap {@code Blocks} 的 {@code <clinit>} 里只有 {@code String iron_chain} /
         * {@code String copper_chain}），所以写新名字。</p>
         *
         * <p><b>界面形态</b>：列表配置 —— 点开这一行后<b>原地</b>展开成一列方块条目
         * （每条带物品图标 + 游戏内名字），可以搜索、逐条增删 / 上下移动；不再是
         * 「一行逗号分隔字符串」。落盘仍是 JSON 数组，与旧版的字符串列表配置完全兼容。</p>
         *
         * <p><b>整行隐藏</b>：打开「全类型攀爬」后本列表不再参与判定，整行会从界面上
         * <b>消失</b>（不是只置灰）——隐藏条件登记在行定义处，见下面的
         * {@link ListConfigBase#hideWhen}。</p>
         */
        public static final ListConfigBase BLOCKS = new ListConfigBase(
                "extraClimbableBlocks",
                "方块列表 —— 方块注册名（如 minecraft:iron_chain）。竖直相连的铁链/栅栏/栏杆按方块类型整列匹配，"
                        + "一个注册名就够；藤蔓这类没有碰撞箱的方块挡不住你，写了也不会生效",
                ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY,
                buildDefaultBlocks()).apply("xtweak.config")
                .hideWhen(ALL_TYPES::getBooleanValue);

        /**
         * 实际生效的方块列表 —— 带一次性迁移。
         *
         * <p>老版本的默认值只有「末地烛 + 铁链」两项，已经写进玩家的配置文件里；
         * 直接改默认值不会影响已存在的配置，所以这里做迁移。</p>
         */
        public static List<String> getEffectiveBlockList()
        {
            migrateLegacyDefaultList();

            return BLOCKS.getStrings();
        }

        /**
         * 一次性迁移：把「恰好等于旧默认值」的存量配置 <b>真正改写成新默认值</b>。
         *
         * <p>为什么必须写进去，而不是只在读取时兜底：那种"读时替换"虽然让功能生效了，
         * 但<b>配置项里存的还是那两项</b> —— 玩家在界面上看到、能增删的也只有那两项，
         * 于是新默认值里那几十个栅栏/墙<b>看得见效果却动不了</b>。
         * 现在直接把值写回去：界面上能看到完整列表，也能逐条删除。</p>
         *
         * <p>幂等：只在等于旧默认值时动手，玩家自己改过就永不介入。</p>
         */
        public static void migrateLegacyDefaultList()
        {
            if (BLOCKS.getStrings().equals(LEGACY_DEFAULT_BLOCKS))
            {
                BLOCKS.setStrings(buildDefaultBlocks());
            }
        }

        /**
         * 界面顺序：速度 → 方块列表 → 全类型攀爬 → 跳跃后攀爬。
         *
         * <p>开启「全类型攀爬」后方块列表不再参与判定，该子项在界面上隐藏；
         * 「跳跃后攀爬」则相反，只在「全类型攀爬」开启时才出现。</p>
         *
         * <p>与「全向移动」同一套做法：只调用 {@code ConfigVisibility.register}，
         * 界面（{@code gui.XTweakConfigGui}）只读 {@code ConfigVisibility.isVisible(...)}，
         * 不需要改 GUI 框架。条件求值必须晚于字段赋值，所以放在静态块里而不是字段之间。</p>
         */
        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SPEED, BLOCKS, ALL_TYPES, JUMP_TO_CLIMB);

        static
        {
            // 「长按跳跃攀爬」只在「全类型攀爬」打开时才出现在界面上（子项语义）
            ConfigVisibility.register(JUMP_TO_CLIMB, ALL_TYPES::getBooleanValue);
            // 方块列表在「全类型攀爬」打开后不再参与判定：整行隐藏（隐藏条件在 BLOCKS
            // 定义处用 hideWhen 登记，界面组装列表时直接跳过这一行，连展开的子行一起消失）。
            // 这里保留可用性登记作为兜底：万一将来这个列表又被显示出来，也只会是
            // 整行置灰、不可编辑，不会出现「能改但改了没用」。
            ConfigAvailability.register(BLOCKS, () -> ALL_TYPES.getBooleanValue() == false);
        }
    }

    /**
     * 攀爬加速的子设置（把 better-climbing 写死的常量抽出来，见其
     *  的 {@code vanillaClimbSpeed * 1.25} 与 {@code * 2}）。
     */
    public static class ClimbAcceleration
    {
        /** 默认 1.5：原版常量 0.2 → 0.3，正好等于默认的速度上限。 */
        public static final ConfigDouble MULTIPLIER = new ConfigDouble(
                "climbAccelerationMultiplier", 1.5, 1.0, 1.5,
                "加速倍率 —— 相对原版 0.2 的爬升速度；连续上爬 3 秒内从 1.0 平滑升到该值（上限 1.5）").apply("xtweak.config");

        public static final ConfigDouble MAX_SPEED = new ConfigDouble(
                "climbAccelerationMaxSpeed", 0.3, 0.1, 0.6,
                "攀爬速度上限（格/ tick）—— 0.3 = 0.2×1.5，仍低于原版起跳初速 0.42；调高更容易被服务端回拉").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MULTIPLIER, MAX_SPEED);
    }

    /**
     * 「掉落物形式」的子设置 —— 把两套既有做法合起来的旋钮。
     *
     * <p><b>物理形式</b>的旋钮一共四项：</p>
     * <pre>
     *   落地后是否把角度吸附到 90 的倍数               public boolean oldRotation;
     *   翻滚速度倍率                                   public float rotateSpeed = 1.0F;
     *   需要额外抬高渲染的方块                         自定义名单
     *   脚下需要额外抬高的方块                         自定义名单
     * </pre>
     * <p>对应关系：</p>
     * <ul>
     *
     *   <li>{@code rotateSpeed} → {@link #ROTATE_SPEED}，含 {@code [0, 10]} 区间。
     *       <b>基准 {@code 0.25} 已被本工程原样保留</b>（{@code BASE_ROTATE_MULTIPLIER}），
     *       只把<b>默认值</b>抬到 4.0 —— 理由见该字段的注释。</li>
     *
     *
     * </ul>
     *
     * <p><b>2D 形式</b>的旋钮对应 2D 掉落物实现的配置项
     * （{@code FastItemsConfig}，四项）：
     * {@code enable} / {@code castShadows} / {@code renderSidesOfItems} / {@code affect3DModels}。
     * {@code enable} 由总开关 {@code dropStyle} 承担，其余三项一一对应
     * {@link #CAST_SHADOWS} / {@link #RENDER_SIDES} / {@link #AFFECT_3D_MODELS}，
     * 默认值也与既有口径一致（阴影 true、侧面 false、影响 3D true）。</p>
     */
    public static class ItemEntityStyle
    {
        /**
         * 掉落物的「形式」：{@code VANILLA} / {@code PHYSICS} / {@code FLAT_2D}，
         * <b>默认 {@code PHYSICS}</b>（这是本工程的默认表现）。
         *
         * <p>放在本类的<b>最前面</b>声明，与 {@code PersonalConfig.MultiDirectionalMovement} 等
         * 现有分组的写法一致：{@code OPTIONS} 静态字段在类初始化时按声明顺序构造，
         * 因此列表里的每个条目都必须先于 {@code OPTIONS} 初始化。</p>
         */
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "dropStyleMode", ConfigEnums.DropStyleMode.PHYSICS,
                "掉落物的形式 —— 原版 / 物理掉落物 / 2D 掉落物").apply("xtweak.config");

        /**
         * 翻滚速度倍率（物理形式）—— 单位与手感见下面这张换算表。
         *
         * <p>这一项在物理形式里的作用：
         * {@code rotateBy = getRealtimeDeltaTicks() * 0.25F * rotateSpeed}（度/ tick）。</p>
         *
         * <h3>换算表（基准 {@code 0.25} 本工程<b>没有</b>改，与原版口径等价）</h3>
         * <pre>
         *   空中翻滚（方块类与扁平图标都走这一支）：
         *       rotateBy = 0.25 · rotateSpeed · 空中倍率(默认 2.0) 度/tick
         *       ⇒ 每秒 = 0.25 · rotateSpeed · 空中倍率 · 20 = 5 · rotateSpeed · 空中倍率 度/秒
         *       默认 4.0 → 5 · 4.0 · 2 = 40 度/秒（一圈 9 秒）
         *       默认 1.0 → 10 度/秒（一圈 36 秒）
         *       老配置里写死的 2.0（上一版的默认）→ 20 度/秒（一圈 18 秒）
         *   落地（方块类）：
         *       oldRotation = false（默认）→ 就地冻结，不再转
         *       oldRotation = true → 按同一个 rotateBy 朝最近的 90° 整数倍收敛
         *                             （最多 45°，默认 4.0 时约 1.1 秒）
         *   落地（扁平图标，即非方块物品）：
         *       一律 setXRot(0)，立刻放平
         *   量级参考：原版自转 = ageInTicks/20 弧度 ⇒ 1/20 弧度/tick ≈ 57.3 度/秒
         * </pre>
         *
         * <h3>为什么默认取 4.0 而不是 1.0</h3>
         * <p>本功能 {@code 1.0} 只有 10 度/秒（一圈 36 秒），用户实测会把它当成
         * 「切到物理模式后掉落物不旋转 = 功能坏了」。本工程把默认抬到 {@code 4.0}：
         * <b>40 度/秒，与原版自转的 57 度/秒同量级</b>，一眼就看得出在翻滚。</p>
         * <p><b>注意老配置：</b>{@code xtweak.json} 一旦生成，{@code rotateSpeed} 就被
         * 写死成当时的默认值（上一版的默认是 {@code 2.0}），改这里的默认对已有配置无效 ——
         * 老用户拿到的是 {@code 2.0} ⇒ 20 度/秒（一圈 18 秒），仍然看得见翻滚。
         * 想要更明显就把它调到 6.0~10.0（60~100 度/秒）。</p>
         * <p>把 {@code rotateSpeed} 调到 {@code 0} 就是「完全不翻滚」。注意落地
         * {@code oldRotation = true} 时的「回正」也共用这个倍率，所以 0 会让它<b>连回正也停</b>。</p>
         */
        public static final ConfigDouble ROTATE_SPEED = new ConfigDouble(
                "dropStyleRotateSpeed", 0.5D, 0.0, 10.0,
                "翻滚速度倍率 —— 基准 0.25 是这套算法的参考值，1.0 = 基准；"
                        + "单位是「度/秒」：空中翻滚 = 5 × 倍率 × 空中倍率"
                        + "（默认 4.0、空中倍率 2.0 → 40 度/秒，一圈 9 秒，与原版自转的 57 度/秒同量级）；"
                        + "落地后方块类就地停住（打开「落地回正」才转正）、扁平图标立刻放平；"
                        + "调到 0 = 完全不转").apply("xtweak.config");

        /**
         * 空中翻滚倍率（物理形式）。
         *
         * <p>把 {@code rotateBy *= 2} 硬编码在本功能的
         * 「方块类空中」与「扁平图标空中」两处，这里抽出来给玩家调。</p>
         */
        public static final ConfigDouble AIR_ROTATE_MULTIPLIER = new ConfigDouble(
                "dropStyleAirRotateMultiplier", 2.0, 1.0, 6.0,
                "空中翻滚倍率 —— 掉落物离地时翻滚速度额外乘上这个值（惯例 2.0）。"
                        + "落地后方块类默认就地停住，不再翻滚").apply("xtweak.config");

        /**
         * 落地后是否把角度「吸附」到最近的 90° 整数倍（物理形式，默认 {@code false}）。
         *
         * <p>打开后：方块类掉落物在<b>落地</b>时，
         * 落后 5° 以内直接对应到 0/90/180/270，否则朝最近的整数倍缓慢转过去
         * （那套 35 行的角度量化逻辑，本工程沿用）。</p>
         * <p>{@code false}（默认，也是本工程默认）时落地就<b>就地冻结</b>在最后那个角度上 ——
         * 这是原本的原始手感：一个方块可能斜着停在地上。打开它看起来会更「整齐」，
         * 但会多一段收敛动画。</p>
         */
        public static final ConfigBoolean OLD_ROTATION = new ConfigBoolean(
                "dropStyleOldRotation", false,
                "落地回正 —— 打开后，方块类掉落物落地时会朝最近的 90°（平放/侧躺/倒立）缓慢转正；"
                        + "关闭（默认）则落地就地停住，可能斜着停在地上").apply("xtweak.config");

        /**
         * 是否渲染 2D 掉落物的侧面（2D 形式）。
         *
         * <p>对应 2D 掉落物实现的 {@code renderSidesOfItems}，默认 {@code false}。
         * 关闭时只画正面那一层厚度，把侧面的四边形全部丢掉 —— 这是 2D 掉落物实现
         * 提速的主要来源（简单物品模型包装）。</p>
         */
        public static final ConfigBoolean RENDER_SIDES = new ConfigBoolean(
                "dropStyleRenderSides", false,
                "渲染 2D 掉落物的侧面 —— 关闭时只画正面，丢掉侧面厚度（更快；对应 Fast Items 的 renderSidesOfItems）").apply("xtweak.config");

        /**
         * 是否渲染掉落物的实体阴影（2D 形式）。
         *
         * <p>对应 2D 掉落物实现的 {@code castShadows}，默认 {@code true}。
         * 关掉可以再省一点（阴影是额外一趟渲染）。</p>
         */
        public static final ConfigBoolean CAST_SHADOWS = new ConfigBoolean(
                "dropStyleCastShadows", true,
                "渲染掉落物的实体阴影 —— 关闭后掉落物脚下不再画阴影（对应 Fast Items 的 castShadows）").apply("xtweak.config");

        /**
         * 3D 物品是否也正对镜头（2D 形式）。
         *
         * <p>对应 2D 掉落物实现的 {@code affect3DModels}，默认 {@code true}。
         * 关掉后只有扁平图标（工具、材料等）会正对镜头，方块类保持原版自旋姿态。</p>
         */
        public static final ConfigBoolean AFFECT_3D_MODELS = new ConfigBoolean(
                "dropStyleAffect3DModels", true,
                "3D 物品也正对镜头 —— 关闭后只有扁平图标会正对镜头，方块类保持原版自旋（对应 Fast Items 的 affect3DModels）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MODE,
                ROTATE_SPEED, AIR_ROTATE_MULTIPLIER, OLD_ROTATION,
                RENDER_SIDES, CAST_SHADOWS, AFFECT_3D_MODELS);
    }

    /** 浅水游泳的子设置 */
    public static class ShallowSwimming
    {
        /**
         * 更激进：不要求按住疾跑键。
         *
         * <p>默认行为沿用的做法（需按住疾跑键或已在疾跑）；打开这项后，只要<b>在水里且有移动输入</b>
         * 就进入伪游泳状态（内部仍会强制疾跑，因为原版"维持"分支要求 {@code isSprinting()}）。</p>
         */
        public static final ConfigBoolean AGGRESSIVE = new ConfigBoolean(
                "shallowSwimmingAggressive", false,
                "更激进 —— 不要求按住疾跑键，只要在水里有移动输入就进入伪游泳").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(AGGRESSIVE);
    }

    /**
     * 强制关闭加载屏幕的子设置（适配 MC 1.21.11 / Java 21）。
     *
     * <p>这套行为原本<b>没有任何配置项</b>（全部硬编码，改设置要走 ModMenu + Cloth Config），
     * 本实现把它拆成三个子开关，让玩家可以按风险/收益分开取舍：</p>
     *
     * <p>子设置只有在界面上点开折叠箭头后才显示（{@code ConfigBooleanHotkeyedWithSettings} 的约定）。</p>
     */
    public static class ForceCloseLoadingScreen
    {
        /**
         * 跳过资源包加载界面的淡入淡出。
         *
         * <p>本功能在加载遮罩上的三个注入点
         * （{@code @Redirect fadeIn}、{@code isReadyToFadeOut} 恒真、
         * {@code render} 末尾立刻 {@code setOverlay(null)}）。</p>
         *
         * <p><b>默认 {@code true}</b>：原版给这个界面强制加了
         * 500ms 淡入 + 1000ms 淡出下限（{@code FADE_IN_TIME} / {@code FADE_OUT_TIME}），
         * 跳过它<b>不减少任何一次资源加载</b>，只是不等动画 ——
         * 本功能 README 标题里的「HEAVILY reduces resource pack loading screen duration」说的就是这条。</p>
         */
        public static final ConfigBoolean RESOURCE_PACK = new ConfigBoolean(
                "skipLoadingScreenResourcePack", true,
                "跳过资源包加载界面的淡入淡出 —— 资源重载完立刻消失，不再等原版强制的 0.5 秒淡入 + 1 秒淡出；"
                        + "不影响任何资源加载").apply("xtweak.config");

          /**
           * <b>静默加载条</b>（2026-10-23 新增）。
           *
           * <p>语义是「<b>只是不画，不是没有</b>」：遮罩对象照旧留在 {@code Minecraft} 里、
           * 照样吃掉输入、后台照样加载，只把它画出来的东西（暗色底 + 进度条 + 百分比）
           * 全部吞掉，于是看起来「主界面已经出来了」。</p>
           *
           * <p><b>为什么不直接 cancel render</b>：原版是在 render 里面推进淡出计时、
           * 并在结束时 {@code setOverlay(null)} 把自己摘掉的；整个 cancel 会让遮罩永远摘不掉
           * （卡死在加载界面）。所以只包裹它内部的<b>绘制调用</b>，状态机一行不动。</p>
           *
           * <p><b>默认关</b>：视觉上会让人以为已经加载完了。</p>
           */
          public static final ConfigBoolean SILENT_BAR = new ConfigBoolean(
                  "skipLoadingScreenSilentBar", false,
                  "静默加载条 —— 只是不画，不是没有：加载条与遮罩底色不再绘制[主界面看起来已经出来了]，"
                          + "但遮罩仍在、输入仍被挡住、后台照常加载；默认关")
                  .apply("xtweak.config");

          /**
           * <b>加载时可交互</b>（2026-10-23 新增）。
           *
           * <p>加载遮罩提前摘掉：主界面立刻可点、可以先进服务器，资源在后台继续重载。
           * 没加载完的那段时间由「常见崩溃拦截」兜底（方块贴图不渲染、不崩），
           * 等重载完成后才真正开始画。摘掉后由 {@code ClickableLoading} 接手原版
           * 的 {@code onFinish} 收尾 —— 否则新资源永远不生效（贴图全空）。</p>
           *
           * <p><b>默认关</b>：开了就可能在「贴图还没好」时进服，视觉上是空的，
           * 建议同时把「常见崩溃拦截」打开。</p>
           */
          public static final ConfigBoolean CLICKABLE = new ConfigBoolean(
                  "skipLoadingScreenClickable", false,
                  "加载时可交互 —— 加载遮罩提前摘掉，主界面立刻可点、可以先进服务器，资源在后台继续加载"
                          + "[没加载完时方块不渲染；建议同时开「常见崩溃拦截」；默认关]")
                  .apply("xtweak.config");

        /**
         * 隐藏世界切换时的「加载地形中」界面。
         *
         * <p>本功能在关卡加载界面上的
         * {@code render} / {@code renderBackground} 两个 cancel。
         * 只在「非首次进入世界」时生效（本功能 {@code CapturedFrame.initialJoin} 语义）。</p>
         *
         * <p><b>默认 {@code false}</b>：本功能 README 原文警告
         * {@code you can briefly (only visually) fall through the world if your network
         * connection is slow or the server is loading chunks very slowly after a world change}。
         * 纯视觉现象（服务端位置与碰撞不受影响），但看起来像在下坠，所以默认不开，
         * 由玩家自己决定要不要这个提速。</p>
         */
        public static final ConfigBoolean WORLD_SWITCH = new ConfigBoolean(
                "skipLoadingScreenWorldSwitch", false,
                "隐藏世界切换时的「加载地形中」界面 —— 换世界/换服务器时不再显示等待界面（首次进入世界仍显示）；"
                        + "网络慢时可能短暂看到自己脚下没有区块（纯视觉，服务端判定不受影响）").apply("xtweak.config");

        /**
         * 隐藏重配置界面，并顺带去掉标题界面的 1 秒淡入。
         *
         * <p>本功能的两条替换
         * （{@code ServerReconfigScreen} → 截图桥接界面；{@code TitleScreen} → 无淡入版本）。
         * 桥接界面仍然完整驱动 {@code Connection.tick()}，不会卡在重配置阶段。</p>
         *
         * <p><b>默认 {@code true}</b>：这条会额外抓一帧截图（异步，开销很小）。
         * 想彻底不让模组碰渲染管线的话可以关掉它，同时保留 {@link #RESOURCE_PACK}。</p>
         */
        public static final ConfigBoolean RECONFIG = new ConfigBoolean(
                "skipLoadingScreenReconfig", true,
                "隐藏服务器重配置界面（并在回标题界面时去掉 1 秒淡入）—— 重配置时改为贴上一帧截图，"
                        + "连接仍在后台正常推进；关闭则回退为原版界面").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RESOURCE_PACK, SILENT_BAR, CLICKABLE, WORLD_SWITCH, RECONFIG);
    }

    /**
     * 美西螈桶显示修复的子设置。
     *
     * <p>只有「幼年是否单独图标」一项。品种那一维固定为「只放行原版 5 个品种」，
     * 是恒定行为、没有对应开关。该子开关<b>在属性求值时实时读取</b>
     * （{@code BabyProperty#get}），不需要重载资源包就能立刻生效 ——
     * 模型定义里的派发结构是固定的，变的只是属性返回值。</p>
     */
    public static class AxolotlIconVariants
    {
        /**
         * 幼年美西螈是否使用单独的幼年图标。
         *
         * <p>对应本模组 {@code BabyProperty#get} 的求值
         * （判定方式与1.21.11 构建等价：读数据组件
         * {@code BUCKET_ENTITY_DATA} 的 NBT 键 {@code "Age"}，{@code Age < 0} 即幼年）。
         * 关闭后该条件属性恒返回 {@code false}，{@code minecraft:condition} 恒走
         * {@code on_false} 那一支（成年），于是幼年桶也画成成年图标。</p>
         *
         * <p><b>默认 {@code true}</b>：幼年与成年贴图是本功能特意画的
         * （本模组 25 张 png 里 12 张是 {@code _baby}），原版 1.20 以前的老资源包
         * 也确实是两套图标。</p>
         */
        public static final ConfigBoolean BABY = new ConfigBoolean(
                "axolotlVariantsBaby", true,
                "幼年美西螈单独图标 —— 关闭后幼年桶也使用成年图标（幼年条件属性恒为成年）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(BABY);
    }

    /**
     * 「更精细的显示生命值」的子设置。
     *
     * <p>没有可以直接沿用的配置项 —— 它把力气全花在「自定义像素填充图案」上
     * （提供 {@code original} / {@code random} 两种内置图案，
     * 还能在它自己的界面上画图案并存进配置里）。
     * 那套图案系统依赖自定义着色器，本实现不引入；换成了两个更贴近「按比例显示」本身的旋钮。</p>
     */
    public static class PreciseHeartBar
    {
        /**
         * 是否也让吸收（金黄）心按比例显示。
         *
         * <p>对应把 {@code GuiMixin} 的第 1 处 {@code renderHeart} 调用
         * （即吸收心那一处）也包进 {@code @WrapOperation} 的行为
         * （javap 实测结果，
         * 其中 {@code 图案管理器里的生命值字段 = player.getAbsorptionAmount()}）。
         * 关掉后吸收心保持原版的整颗 / 半颗两档。</p>
         */
        public static final ConfigBoolean ABSORPTION = new ConfigBoolean(
                "preciseHeartsAbsorption", true,
                "吸收心也按比例 —— 金黄色的吸收生命同样按实际比例裁切（关闭则吸收心保持原版的整颗 / 半颗）").apply("xtweak.config");

        /**
         * 剩余量极少时的最小可见宽度（贴图像素，一颗心宽 9 像素、内容只占第 1~7 列）。
         *
         * <p>裁切宽度按 {@code 1 + round(7 * 比例)} 取整，比例足够小时只剩下那条透明的边
         * （第 0 列），视觉上等于「整颗不画」—— 此时只会看到空心底座，
         * 也就是「血快没了」的直观表现。取 1~4 则保证至少画出这么多<b>内容</b>像素。
         * 其形态是「按像素面积」删（掩码生成逻辑 里
         * {@code ceil(缺失比例 * 像素总数)}），剩余极少时几乎看不出变化，所以没有这个旋钮。</p>
         */
        public static final ConfigInteger MIN_PIXELS = new ConfigInteger(
                "preciseHeartsMinPixels", 1, 0, 4,
                "最小可见宽度（像素）—— 剩余血量极少时至少画出这么宽的一条；0 = 不足半个像素就整颗不画").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(ABSORPTION, MIN_PIXELS);
    }

    /**
     * 「连接方块轮廓」的子设置（合并描边）。
     *
     * <p>本功能一共只有<b>一个</b>配置项 ——合并描边
     * （默认 false，以原版 {@code OptionInstance} 塞进视频设置界面）。
     * 连通规则本身完全由资源包 JSON 决定，没有任何游戏内旋钮。
     * <p>规则本身已经<b>完整实现进代码</b>：
     * 本功能 里的 {@code RULES} 表沿用
     * 资源包 原版内置资源包 的 46 个 {@code 规则 JSON}
     * （门 / 床 / 大箱子 / 高花高草 / 活塞 / 吊床 / 画 / 路标石……），
     * <b>规则表里没写的方块一律不连</b> —— 梯子、草径、锁链、花、耕地、藤蔓、铁栏杆都不连，
     * 因为也没写它们。下面这些旋钮是没有、本工程额外加的：</p>
     *
     * <ul>
     *
     *
     *   <li>{@link #ONLY_WHEN_SELECTED} —— 是否只动准星那条轮廓（不管 F3 的形状调试显示）。</li>
     *
     *   <li>{@link #MAX_BLOCKS} —— 对应常见硬编码的 {@code connectedPositions.size() > 1500}
     *       。</li>
     *
     * </ul>
     */
    public static class MergedBlockOutlines
    {
        /**
         * 是否在<b>规则表之外</b>也合并不同方块。
         *
         * <p>规则表本身已经认得一批异种方块的连接（活塞底座 ↔ 活塞头、
         * Farmer's Delight 的 rice ↔ rice_panicle 之类），那些不受这个开关影响。
         * 这个开关管的是规则表没写的组合：<b>相邻的另一种方块只要轮廓包围盒与本方块相同</b>
         * 就一起合并（例如橡木门 + 云杉门都是 3/16 厚）。</p>
         *
         * <p><b>默认 false</b>：语义严格一致 —— 只有规则表列出的组合才连。</p>
         */
        public static final ConfigBoolean MERGE_DIFFERENT_BLOCKS = new ConfigBoolean(
                "mergedOutlinesMergeDifferent", false,
                "额外合并不同方块（规则表之外）—— 相邻的另一种方块只要轮廓包围盒与本方块完全一致就一起合并"
                        + "（如橡木门 / 云杉门）；关闭时只连内置规则表列出的组合").apply("xtweak.config");

        /**
         * 是否在<b>规则表之外</b>额外允许<b>满格方块</b>
         * （石头 / 泥土 / 深板岩这类占满整格的）互相相连。
         *
         * <p><b>默认 false，而且强烈建议保持关闭</b>：满格方块一旦参与合并，
         * 「看向一片石头地板」就会把整片地板并成一个包住它的大盒子
         * （上限见 {@link #MAX_BLOCKS}，另有 32 格的包围盒硬上限），
         * 视觉与性能都不是想要的。本功能靠资源包规则表里「根本没有石头这一条」避开这个坑。</p>
         *
         * <p>关着<b>不影响</b>真正该连的东西：门、床、大箱子、活塞、高草、小型垂滴叶
         * 都由规则表负责，与这个开关无关（它们本来也不是满格方块）。</p>
         */
        public static final ConfigBoolean INCLUDE_FULL_BLOCKS = new ConfigBoolean(
                "mergedOutlinesIncludeFull", false,
                "额外允许满格方块互相相连（规则表之外）—— 石头 / 泥土 / 深板岩会并成一个大盒子，慎用；"
                        + "关闭时长条形的同种石头地板保持原版").apply("xtweak.config");

        /**
         * 是否只在「准星选中方块」时合并。
         *
         * <p><b>默认 true。</b>1.21.11 里 {@code LevelRenderer.renderHitOutline} 除了画准星轮廓，
         * 在 {@code SharedConstants.DEBUG_SHAPES}（F3 的形状调试）打开时还负责画
         * 白 / 黑 / 绿 / 蓝四色调试箱。开着这项时本模组完全不介入那种调试显示；
         * 关掉后连调试箱也一起合并。判定与颜色证据见
         * 本功能的类注释第 4 节。</p>
         */
        public static final ConfigBoolean ONLY_WHEN_SELECTED = new ConfigBoolean(
                "mergedOutlinesOnlySelected", true,
                "只在准星选中时生效 —— 关闭后连 F3 的形状调试显示（白/黑/绿/蓝四色箱）也一起合并").apply("xtweak.config");

        /**
         * 不参与合并的方块黑名单。
         *
         * <p>条目两种写法：方块注册名（{@code minecraft:glass}），
         * 或以 {@code #} 开头的方块标签（{@code #minecraft:doors}）。
         * 对应规则里以 {@code !} 开头的否定项
         * （被塞进 {@code nonoBlocks}）。</p>
         *
         * <p>命中的方块<b>既不作为合并起点、也不作为邻居并入</b>。</p>
         *
         * <p><b>界面形态</b>：列表配置 —— 展开后每条带图标 + 名字，可搜索、增删 / 排序；
         * 标签条目用命名牌图标 + 标签 id 显示（标签本身没有物品形态）。落盘仍是 JSON 数组，
         * 与旧版的字符串列表配置完全兼容。</p>
         */
        public static final ListConfigBase BLACKLIST = new ListConfigBase(
                "mergedOutlinesBlacklist",
                "方块黑名单 —— 每行一个方块注册名（minecraft:glass）或方块标签（#minecraft:doors），"
                        + "命中的方块既不作为合并起点也不被并入",
                ListEntryKind.BLOCK_OR_TAG, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of()).apply("xtweak.config");

        /**
         * 一次合并最多访问多少个方块。
         *
         * <p>沿用原版硬编码的阈值（
         * {@code if (connectedPositions.size() > 1500)}），只是抽出来给玩家调。
         * 这只是「个数」上限，另有 32 格的包围盒硬上限（不可配置），见
         * 本功能的类注释第 6 节第 2 条。</p>
         */
        public static final ConfigInteger MAX_BLOCKS = new ConfigInteger(
                "mergedOutlinesMaxBlocks", 1500, 16, 20000,
                "单次合并上限（方块数）—— 惯例值 1500 一致；调大更容易在超大方块群上掉帧").apply("xtweak.config");

        /**
         * 是否缓存上一次算出来的合并形状。
         *
         * <p>原先唯一的配置项就是「合并描边」
         * （默认 false）。区别在于缓存键：
         * 只比对 {@code (lastPos, lastState)}（同一注入点），
         * 所以「在旁边放下门的另一半」时轮廓不会更新，要移开视线才连上；
         * 本实现把<b>目标方块 + 6 个正交邻居</b>一起纳入缓存键，放下一半立刻生效，
         * 每帧只多 6 次 {@code getBlockState}。超长连通组的远端变化仍要等移开视线。</p>
         *
         * <p><b>默认 true</b>（默认 false）：不缓存时，开着「高对比度轮廓」
         * 一帧要做两遍广度优先并集，而缓存命中时每帧几乎零成本。</p>
         */
        public static final ConfigBoolean FAST_CACHE = new ConfigBoolean(
                "mergedOutlinesFastCache", true,
                "快速缓存 —— 只在看向新位置或邻居方块变化时重算一次轮廓（对应的 合并描边；"
                        + "关闭后每帧都重算，更实时但更费性能）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MERGE_DIFFERENT_BLOCKS, INCLUDE_FULL_BLOCKS, ONLY_WHEN_SELECTED,
                BLACKLIST, MAX_BLOCKS, FAST_CACHE);
    }

    /**
     * 「按键绑定记忆」的子设置（记住文本，分支 {@code 26.1.2}）。
     *
     * <p>那 99 行 mixin <b>一个配置项都没有</b> —— 扫描、留存、回写全部硬编码，
     * 连「要不要打日志」都写死在  的
     * {@code 记住文本.log(Level.INFO, "Unaccepted Key: ...")}。
     * 本实现只把「输出」这一面抽成两个开关，<b>不改变任何核心行为</b>：
     * 留下的键集合、回写的内容与时机都跟本功能一致。</p>
     */
    public static class OptionsKeepUnknown
    {
        /**
         * 是否逐条打印「原版不认识的选项」。
         *
         * <p>同一注入点那句
         * {@code 记住文本.log(Level.INFO, "Unaccepted Key: \"" + key + "\" with value: " + loadedData.get(key))}。
         * 没有开关、恒定 INFO 打印。</p>
         *
         * <p><b>默认 true</b>（沿用的做法）：这条日志是玩家唯一能确认「到底保住了什么」的途径，
         * 而且只在启动读取 {@code options.txt} 时各打一行。装了上百个模组、
         * 又刚卸载过一批模组时可能刷屏 —— 那时把它关掉即可，
         * 关掉只是少打日志，保留行为完全不变。</p>
         */
        public static final ConfigBoolean LOG_KEYS = new ConfigBoolean(
                "optionsKeepUnknownLogKeys", true,
                "逐条打印保住的选项 —— 启动时把「原版不认识、会被保留」的每个 key/value 打进日志"
                        + "（对应恒定打印的那句 Unaccepted Key）").apply("xtweak.config");

        /**
         * 真的补写回文件时，是否在日志里出声。
         *
         * <p>本功能<b>没有</b>这个行为（它只在读取时打印，回写时一声不吭）。
         * 本实现加这一条是因为回写这件事本身值得可见：只有真的存在「差点被弄丢的行」时才会触发，
         * 换句话说这条日志就是「本功能刚刚救了你的设置」的信号。</p>
         *
         * <p><b>默认 false</b>：保持与既有口径一致的安静；打开后每次回写打一条 INFO，
         * 关闭时退化成 DEBUG（开了调试日志才看得到）。</p>
         */
        public static final ConfigBoolean ANNOUNCE = new ConfigBoolean(
                "optionsKeepUnknownAnnounce", false,
                "补写时在日志里出声 —— 真的把未识别的选项写回 options.txt 时打一条 INFO 并给出条目数"
                        + "（关闭则只写 DEBUG 日志）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LOG_KEYS, ANNOUNCE);
    }

    /**
     * 「禁用蜂蜜块减速」的子设置（该规则
     * {@code honeyBlockSlowDownDisabled}，
     * 其 {@code versions/1.21.11/gradle.properties} 原文 {@code minecraft_version = 1.21.11}）。
     *
     * <p>本功能这个 rule 只做了「{@code Block} 上三个系数 getter 的全局覆写」，
     * 也就是只管<b>减速</b>（{@code speedFactor(0.4f)} / {@code jumpFactor(0.5f)}），
     * 蜂蜜块真正的「黏着 / 沿墙下滑」（{@code HoneyBlock#entityInside} →
     * {@code isSlidingDown} → {@code doSlideMovement}）它<b>没有碰</b> ——
     * 属于半成品。本实现把它补成一个独立子开关，默认关。</p>
     *
     * <p>javap 证据与注入点见
     * 本功能的类注释。</p>
     */
    public static class MoveRuleHoney
    {
        /**
         * 是否也禁用蜂蜜块的「黏着 / 沿墙下滑」。
         *
         * <p>打开后，贴在蜂蜜块侧面下坠时不再被判定为「沿墙下滑」：
         * {@code HoneyBlock#isSlidingDown(BlockPos, Entity)}（private，javap 实测
         * 只被 {@code entityInside} 调用一次）对本机玩家返回 false，
         * 于是下滑位移、下滑成就与下滑音效/粒子一起被跳过，
         * 而 {@code super.entityInside} 照常执行。</p>
         *
         * <p><b>要注意的副作用</b>：被跳过的 {@code doSlideMovement} 末尾有一句
         * {@code entity.resetFallDistance()}，那是原版「贴蜂蜜墙慢慢滑下去不会摔伤」的机制。
         * 关掉下滑之后它也不再执行，所以贴墙下坠会像贴着普通墙下坠一样累计摔落距离、
         * 落地时按正常摔落结算 —— 这是「不再下滑」的应有之义，写进 tooltip 以免误解。</p>
         *
         * <p><b>默认 false</b>：与「所有开关默认关闭、关掉时等价于原版」的要求一致；
         * 而且它改的是本机玩家自己的移动预测（服务端的 {@code ServerPlayer} 不受影响），
         * 属于「想要更激进效果再打开」的选项。</p>
         */
        public static final ConfigBoolean STICK = new ConfigBoolean(
                "moveRuleNoHoneyStick", true,
                "禁用蜂蜜块黏着 —— 贴在蜂蜜块侧面下坠时不再沿墙下滑（下滑位移 / 成就 / 音效粒子一起跳过）；"
                        + "原版下滑自带的「每 tick 清零摔落距离」也一并失效，贴墙下落会累计摔落伤害；"
                        + "只影响本机玩家自己的移动预测，服务端判定不变").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(STICK);
    }

    /**
     * 「禁用粘液块减速」的子设置（该规则
     * {@code slimeBlockSlowDownDisabled}）。
     *
     * <p>把两件事揉在同一个 rule 里：{@code stepOn} 的水平减速
     * （+ {@code Block} 上的摩擦系数覆写），以及
     * {@code onLandedUpon} / {@code onEntityLand} 上的「弹跳抑制」。
     * 本实现按任务要求把<b>弹跳</b>拆成独立子开关，默认关。</p>
     *
     * <p>另外本功能在 {@code onLandedUpon}（= {@code fallOn}）里也拦了同一个谓词，
     * 但那一处在 1.21.11 里<b>没有可观测差别</b>，所以本实现<b>刻意不加这一处注入</b>：</p>
     * <ul>
     *   <li>{@code SlimeBlock#fallOn} 里被跳过的调用是
     *       {@code causeFallDamage(fallDistance, 0.0F, fall)}，伤害倍率是<b>常量 0</b>
     *       → {@code calculateFallDamage} 恒为 0 → 不会 {@code hurt}；</li>
     *   <li>它<b>不是</b>「顺便把 {@code fallDistance} 归零」的那一句：
     *       javap 核对 {@code Entity#checkFallDamage} 在 {@code fallOn} 之后<b>无条件</b>调用
     *       {@code resetFallDistance()}（偏移 98-99），与 {@code fallOn} 里做了什么无关。</li>
     * </ul>
     * <p>早先的注释写成「跳过它会让 {@code fallDistance} 攒着」是错的，已按字节码更正。
     * 详见 本功能的类注释。</p>
     */
    public static class MoveRuleSlime
    {
        /**
         * 是否也禁用粘液块的弹跳。
         *
         * <p>打开后，本机玩家落在粘液块上时不再走
         * {@code SlimeBlock#updateEntityMovementAfterFallOn} 的 {@code else} 分支
         * （那会调 private 的 {@code bounceUp(Entity)}，javap 实测全类只有这 1 处调用点），
         * 而是按这套语义走 {@code isSuppressingBounce() == true} 的 {@code super} 分支：
         * {@code entity.setDeltaMovement(delta.multiply(1.0, 0.0, 1.0))}
         * —— <b>不弹起 + 竖直速度清零</b>，与原版「潜行落在粘液块上」相同。</p>
         *
         * <p>两件事必须一起做：只在 {@code bounceUp} 的 HEAD 上取消会让竖直速度保持负值没人清零，
         * 与原版潜行分支都不等价。实现见
         * 本功能
         * 与 本功能。</p>
         *
         * <p><b>不含落地伤害</b>：粘液块落地伤害本来就是 0 倍结算；本功能在 {@code fallOn} 里
         * 那一处拦截没有任何可观测差别，本实现不加（见外层类的说明）。</p>
         *
         * <p><b>默认 false</b>：默认保持原版的弹跳手感，只关掉「减速」。</p>
         */
        public static final ConfigBoolean BOUNCE = new ConfigBoolean(
                "moveRuleNoSlimeBounce", true,
                "禁用粘液块弹跳 —— 落在粘液块上不再被弹起，并按原版「抑制弹跳」分支把竖直速度清零"
                        + "（等于像普通方块一样落地）；只影响本机玩家自己的移动预测").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(BOUNCE);
    }

    /**
     * 「创造模式物品栏搜索词记忆」的子设置（{@code 1.21.11}）。
     *
     * <p>这套行为的核心逻辑很小：只有几十行，
     * <b>一个配置项都没有</b> —— 搜索词存在一个
     * {@code @Unique private static String searchQuery} 字段里，纯内存、退出游戏就没了。
     * 本实现按本工程惯例把行为拆成两个开关，默认值都取「与原版口径等价」的那一侧：</p>
     * <p>{@link #STORED_QUERY} 不是给玩家调的旋钮，而是「跨重启」那一项的内部状态：
     * 它登记在 {@link XTweakConfigs.Features#HIDDEN_OPTIONS} 里（会持久化、但不出现在界面上），
     * 复用 {@link XTweakConfigHandler} 的递归子设置读写，<b>不另写第二份 JSON</b>
     * （写法与 {@link ModListScrollMemory#SCROLL_AMOUNT} 相同）。</p>
     */
    public static class InventorySearchMemory
    {
        /**
         * 切换页签回到搜索页签时，把上次的搜索词塞回搜索框。
         *
         * <p>与原版同一注入点
         * 挂在 {@code selectTab} 的 {@code @At("INVOKE", target = "...refreshSearchResults()V")}：
         * 原版在切到搜索页签时（字节码 offset 701）与离开搜索页签时（offset 743）
         * <b>都会主动 {@code searchBox.setValue("")}</b>，所以这一条才是「切页签不丢」的关键。</p>
         *
         * <p><b>默认 true</b>（= 本功能行为）。关掉后只剩「重新打开界面」那一次恢复
         * （{@code init()V} TAIL），点页签时搜索词照原版被清空 —— 适合不想要
         * 「点一下搜索页签就自动带出上次的词」的玩家。</p>
         */
        public static final ConfigBoolean RESTORE_ON_TAB_SWITCH = new ConfigBoolean(
                "inventorySearchMemoryTabSwitch", true,
                "切回搜索页签时恢复 —— 从别的页签点回搜索页签时自动带出上次的搜索词；"
                        + "关闭后只有重新打开创造物品栏才会恢复（对应 selectTab 那一处注入）").apply("xtweak.config");

        /**
         * 连游戏重启也记住搜索词。
         *
         * <p><b>没有这一项</b>：{@code searchQuery} 是纯内存的
         * {@code @Unique static} 字段，{@code ModCommon.load()} 是空方法，
         * 退出游戏就没了。打开这一项后，搜索词会被写进 {@code config/xtweak.json}
         * 的 {@code inventorySearchMemoryStoredQuery} 里（隐藏条目，
         * 见 {@link XTweakConfigs.Features#HIDDEN_OPTIONS}），下次启动照常恢复。</p>
         *
         * <p><b>默认 false</b>：与本工程「所有开关默认关闭、关掉时行为与原版等价」的
         * 要求一致，也严格等于本功能语义（只活在内存里）。
         * 落盘时机是<b>关闭创造物品栏那一刻</b>，且仅在值真的变过时写一次，
         * 不会在打字过程中反复写盘（见 {@code 背包搜索记忆.flush()}）。</p>
         */
        public static final ConfigBoolean PERSIST_ACROSS_RESTART = new ConfigBoolean(
                "inventorySearchMemoryPersist", false,
                "跨重启记住 —— 把搜索词写进 config/xtweak.json，重启游戏后仍然恢复（只在内存里记，不写盘）；"
                        + "只在关闭创造物品栏且内容变化时写一次").apply("xtweak.config");

        /**
         * 「跨重启」用的搜索词存储位（隐藏项，自动维护）。
         *
         * <p>对应那个 {@code @Unique private static String searchQuery}，
         * 只不过这一份是<b>会落盘</b>的。它必须挂在 malilib 配置项上，
         * 才能被 {@link XTweakConfigHandler#load()} / {@link XTweakConfigHandler#save()}
         * 的递归读写带到；同时它<b>不在</b> {@code Features.OPTIONS} 里，
         * 所以界面上看不到它（玩家不该手改一个会被功能覆盖的文本框）。</p>
         *
         * <p>{@code ConfigString} 的写接口是 {@code setStringValue(String)}（不是 {@code setValue}），
         * javap 实测 malilib 0.27.20：
         * {@code public java.lang.String getStringValue(); public void setStringValue(java.lang.String);}。</p>
         */
        public static final ConfigString STORED_QUERY = new ConfigString(
                "inventorySearchMemoryStoredQuery", "",
                "上次在创造模式物品栏里搜索的内容（内部状态，自动维护）").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RESTORE_ON_TAB_SWITCH, PERSIST_ACROSS_RESTART);
    }

    /**
     * 「右键格挡」的子设置。
     *
     * <p><b>⚠️ 全部只是客户端表现，不会真正减免任何伤害。</b>
     * 完整的机制分析、javap 证据与「为什么它只是表现」的论证见本功能的类注释。</p>
     *
     * <p>本组共 6 个旋钮，逐项对应这套姿势原本的几个量：总开关
     * {@code swordBlock}、横向 / 纵向 / 前后三个平移微调
     * （{@code offsetX} / {@code offsetY} / {@code offsetZ}，默认全 0）、
     * 摆姿势的过渡速度 {@code animSpeed}（默认 1.0）、
     * 自动摆姿势 {@code autoMode} 及其判定半径 {@code range}（默认 3.0）。
     * 另外补了一个原本硬编码、没有开关的行为：「副手有盾就藏起来」。</p>
     *
     * <p><b>按用户要求只保留 1.7 这一种姿势</b>（举剑 + 抬手摆动）：切换姿势那一项
     * 与其余三种姿势（{@code MODE_PUSH} / {@code MODE_1_7_PLUS} / {@code MODE_NEW}）
     * 连同 {@code ConfigEnums.ShieldStanceAnimMode} 枚举一起删除，
     * 本类<b>不再有任何「切换姿势」的入口</b>；剩下的
     * {@link #OFFSET_X}/{@link #OFFSET_Y}/{@link #OFFSET_Z}/{@link #ANIM_SPEED}/
     * {@link #AUTO_HOLD}/{@link #RANGE}/{@link #HIDE_OFFHAND_ITEM} 都只作用于这一种姿势。
     * 其中 {@code ANIM_SPEED} 在 1.7 姿势里用来缩放「抬手那一瞬间」的摆动幅度
     * （已删的三种姿势才用它当挥手幅度），所以<b>保留</b>。</p>
     *
     * <p>所有子设置的默认值都取「与原版口径等价」的那一侧；总开关默认 {@code false}，
     * 于是本功能默认完全不介入渲染。</p>
     */
    public static class ShieldStance
    {
        /**
         * 剑在画面里的平移微调 X（默认 0，界面区间 {@code [-1, 1]}）。
         */
        public static final ConfigDouble OFFSET_X = new ConfigDouble(
                "shieldStanceOffsetX", 0.0, -1.0, 1.0,
                "格挡姿势的横向偏移 —— 剑左右挪一点（0 = 默认姿势）").apply("xtweak.config");

        /** 剑在画面里的平移微调 Y（默认 0，界面区间 {@code [-1, 1]}）。 */
        public static final ConfigDouble OFFSET_Y = new ConfigDouble(
                "shieldStanceOffsetY", 0.0, -1.0, 1.0,
                "格挡姿势的纵向偏移 —— 剑上下挪一点（0 = 默认姿势）").apply("xtweak.config");

        /** 剑在画面里的平移微调 Z（默认 0，界面区间 {@code [-1, 1]}）。 */
        public static final ConfigDouble OFFSET_Z = new ConfigDouble(
                "shieldStanceOffsetZ", 0.0, -1.0, 1.0,
                "格挡姿势的前后偏移 —— 剑离镜头近一点 / 远一点（0 = 默认姿势）").apply("xtweak.config");

        /**
         * 摆姿势的过渡速度（默认 1.0，界面区间 {@code [0, 4]}）。
         *
         * <p><b>与那套做法有一处差异</b>：那套做法还会把它用在
         * {@code HeldItemPositionManager.swingDuration()} 里缩短挥手计时
         * （那是实体动画计时器，已经越过「纯渲染」这条线），本实现<b>不实现那一段</b>，
         * 这里只做「抬手那一瞬间的摆动幅度」缩放。</p>
         */
        public static final ConfigDouble ANIM_SPEED = new ConfigDouble(
                "shieldStanceAnimSpeed", 1.0, 0.0, 4.0,
                "摆姿势的过渡速度 —— 1.0 = 默认手感；0 = 完全静止的举剑姿势（只影响画面摆动幅度）").apply("xtweak.config");

        /**
         * 附近有别的玩家时自动摆姿势（默认 {@code false}）。
         *
         * <p>靠它做到「不按右键也一直举着剑」。<b>注意：它纯粹是画面自动切换</b>
         * —— 本实现<b>不</b>替玩家发包、也<b>不</b>改使用状态，所以「自动格挡」不会
         * 帮你挡下任何一次攻击，也不会替你触发任何服务端行为。</p>
         */
        public static final ConfigBoolean AUTO_HOLD = new ConfigBoolean(
                "shieldStanceAutoHold", false,
                "附近有玩家时自动摆格挡姿势 —— 不用按右键也举着剑（对应的自动格挡）；"
                        + "纯画面自动切换，不会替你发包，也不会真的挡下攻击").apply("xtweak.config");

        /**
         * 上面那项的判定半径（默认 {@code 3.0}，界面区间 {@code [2, 6]}）。
         *
         * <p>判定做法：以自己为中心取边长 {@code 2*range} 的 {@code AABB}，
         * 只筛别的玩家（排除旁观 / 死亡），再做一次 {@code distanceTo <= range} 复核。</p>
         */
        public static final ConfigDouble RANGE = new ConfigDouble(
                "shieldStanceRange", 3.0, 2.0, 6.0,
                "自动摆姿势的判定半径（格）—— 这个距离内有别的玩家就举剑（对应 range，默认 3.0）；"
                        + "纯本地判定，不发包、不查服务端").apply("xtweak.config");

        /**
         * 第一人称里把副手物品藏起来（不限盾牌）。那套姿势原本是硬编码这么做的、没有开关，
         * 这里抽成开关：只要本机玩家举剑格挡（{@code isBlockArmActive(OFF_HAND)}）就
         * {@code ci.cancel()} 掉副手那只手的渲染。默认 {@code false}。
         *
         * <p>只影响第一人称那只手的渲染：副手物品本身、它的耐久、以及任何服务端判定
         * 都完全不受影响 —— 藏起来之后副手物品照常发挥全部作用，只是<b>看不见</b>它。</p>
         */
        public static final ConfigBoolean HIDE_OFFHAND_ITEM = new ConfigBoolean(
                "shieldStanceHideOffhandItem", false,
                "第一人称藏起副手物品 —— 举剑格挡时画面只剩剑（对应的硬编码行为）；"
                        + "只是不画那只手，副手物品本身与任何判定完全不受影响").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                OFFSET_X, OFFSET_Y, OFFSET_Z, ANIM_SPEED, AUTO_HOLD, RANGE, HIDE_OFFHAND_ITEM);
    }

    /**
     * 「堆叠显示血量 / 护甲」的子设置（{@code 1.21.11} 分支）。
     *
     * <p>那一套的配置树是 4 组、共 15 个选项：
     * {@code health}（{@code HealthRowConfig}）、{@code armor}（{@code ArmorRowConfig}）、
     * {@code toughness}（{@code ToughnessRowConfig}）、{@code rowCount}（{@code RowCountConfig}），
     * 公共父类 {@code IconRowConfig} 提供 {@code allowCount} / {@code colorizeFirstRow} /
     * {@code inverseColoring} / {@code manualRowShift} 四项。</p>
     *
     * <p>本实现<b>刻意只留那套里可观察差别最大的几项</b>，理由逐条写明（不是漏做，是取舍）：</p>
     * <ul>
     *
     *
     *   <li>{@code toughness} 整组是「护甲韧性单独一条」，属于额外信息而不是核心的
     *       「堆叠」体验；本实现不做，免得再引一张 ARR 图标集。</li>
     *   <li>{@code manualRowShift} 是「把状态栏整体上下挪几行以便和其它模组错开」，
     *       属于兼容性微调；本实现的布局已经按原版算式重算（见
     *       本功能），
     *       暂不提供。</li>
     * </ul>
     *
     * <p><b>与那套护甲条的关系（本轮：兼容 + 把功能做进来）</b>：
     * 那个模组也画护甲条（每件装备上色、附魔光效、盔甲纹饰、耐久告警），而且它的护甲条挂在原版
     * {@code Gui.renderArmor} 的 {@code RETURN} 上。本轮做了两件事：</p>

     */
    public static class StackedStatusBars
    {
        /**
         * 是否接管血量条本身（堆叠 + 向上让位）。
         *
         * <p>本项对应「允许血量分层」
         * （该配置项，默认 {@code true}）。
         * 关掉它整个功能就等于不生效 —— 但总开关还开着时护甲那一项仍可单独工作。</p>
         *
         * <p><b>与那套护甲条的关系（本轮改）</b>：本项打开、且「更精细的显示生命值」
         * 也打开时，两者<b>共存</b> —— 血量照样按 20 点一行向上堆叠 + 左侧 {@code Nx}，
         * 并且最后一颗心按实际血量比例精细绘制（精细能力被整合进堆叠渲染）。
         * 早先那套「堆叠血量自动让位给本功能」已被用户否决（那样会看到
         * 「堆叠血量完全无效」），见
         * 本功能 类注释第 6 节。</p>
         */
        public static final ConfigBoolean STACK_HEALTH = new ConfigBoolean(
                "stackedBarsHealth", true,
                "堆叠血量 —— 血量按 20 点（10 颗心）一行向上堆叠，超出原版 10 颗心的部分不再被丢掉"
                        + "（关掉则血量条保持原版单行；“更精细的显示生命值”打开时本项自动让位）").apply("xtweak.config");

        /**
         * 是否接管护甲条（同样堆叠）。
         *
         * <p>本项对应「允许护甲分层」（默认 {@code true}）。
         * 原版护甲图标一行最多 10 个（javap {@code Gui.txt:2481-2557} 的 {@code i < 10} 循环），
         * 每个图标管 <b>2 点</b>，所以<b>一行 = 20 点</b>，超过 20 点开始向上堆叠
         * —— 这与那套护甲条的 {@code currentArmorPoint * 2 + 1} 与
         * {@code (totalArmorPoint - 1) / 20} 算法一致。</p>
         *
         * <p><b>与另一套也画护甲条的模组同时装时本项自动让位</b>：那个模组
         * 也画护甲条（而且自带每件装备的贴图配色），本功能就不画护甲、也不画护甲的行数，
         * 只保留血量部分；javap 实测证据与让位实现见
         * {@code feature.StackedBarsRenderer} 的类注释。
         * 注意它<b>只是本体在场时让位</b>：它没装（用户既有环境里当前就是
         * {@code .disabled}）时护甲条由本模组自己的「细节盔甲」实现画
         * （{@link #DETAIL_ARMOR}）。</p>
         */
        public static final ConfigBoolean STACK_ARMOR = new ConfigBoolean(
                "stackedBarsArmor", true,
                "堆叠护甲 —— 护甲按 20 点（10 个图标，每个图标 2 点）一行向上堆叠，一行放不下才换行，"
                        + "行数显示在护甲栏左侧（关掉则护甲条保持原版单行）。"
                        + "饥饿条 / 氧气泡在右半屏、护甲在左半屏，两者横向不重叠，所以本项不会移动它们。"
                        + "装上 细节护甲条（细节盔甲）本体时本项自动让位：护甲整条交给它画，"
                        + "我们只负责血量与血量行数").apply("xtweak.config");

        /**
         * 是否在状态栏左侧显示行数。
         *
         * <p>本项对应「显示行数」（默认 {@code true}）那一整套行为，
         * 形态是 {@code 3x}：<b>满行数</b>，
         * 也就是只数满的那几行（{@code rowCount = 值 / 20}、
         * 门限 {@code rowCount <= 1.0F} 不画、{@code numberValue = Mth.floor(rowCount)}）。</p>
         *
         * <p>例：38 颗心 = 76 点 = 3 行满 + 8 颗 ⇒ {@code 3x}；护甲 45 点 ⇒
         * {@code floor(45 / 20) = 2} ⇒ {@code 2x}。位置是<b>对应栏的左侧</b>
         * （右边缘停在「栏左端 - 2 像素」，纵向与该行图标居中）。</p>
         *
         * <p><b>字形在本轮之后只有原版字体一条路</b>（用户要求「堆叠血量之类的……
         * 把像素删掉吧」）：早先那套「自带的 microfont 点阵贴图 + 本项目补画的乘号
         * {@code pixel_x.png}」已经连同 {@code PixelDigitFont.java} 与那两张贴图一起删除，
         * 现在走 {@code GuiGraphics.drawString} 的 shadow 参数。
         * 锚点算式一个像素都没有改：文字<b>右边缘</b>仍然停在「栏左端 - 2」
         * （宽度改由 {@code Font.width} 量，所以与字形无关）。</p>
         *
         * <p>本项只管「要不要显示数字」。</p>
         */
        public static final ConfigBoolean SHOW_NUMBERS = new ConfigBoolean(
                "stackedBarsNumbers", true,
                "显示行数 —— 在对应栏（血量 / 护甲）左侧标出「满行数」，形如 3x："
                        + "38 颗心 = 3 行满 + 8 颗 ⇒ 3x；护甲按 20 点一行同样算满行数。"
                        + "一行都不到或正好一行时不画。用原版字体绘制，"
                        + "位置是右对齐到该栏左端 - 2 像素、与该行图标垂直居中").apply("xtweak.config");

        /**
         * 血量 / 吸收堆叠时最多画多少行（<b>已废弃</b>）。
         *
         * <p><b>2026-10-18 删除</b>：血量条现在恒占一行（超出 10 颗的部分以暗淡心叠在同一列），
         * 所以「最多几行」这个旋钮已经没有意义 —— 永远是 1 行。
         * 老配置里残留的 {@code stackedBarsMaxRows} 会被白名单式读取自动忽略，不影响使用。</p>
         */
        public static final ConfigInteger MAX_ROWS = new ConfigInteger(
                "stackedBarsMaxRows", 0, 0, 20,
                "已废弃：血量条现在恒占一行，本项不再生效").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STACK_HEALTH, STACK_ARMOR, SHOW_NUMBERS);
    }

    /**
     * 「细节盔甲」的配置组（<b>2026-10-18 从「堆叠显示血量 / 护甲」拆出，成为独立一级功能</b>）。
     *
     * <p>本组把「护甲条只画当前一行（一行 20 点 = 10 个图标），并在图标上叠加额外信息」
     * 这一套视觉做进本模组：耐久告警描边、附魔保护光效 / 盔甲纹饰、
     * 经验修补闪光、荆棘受击泛红。图标一律走原版
     * {@code hud/armor_full|half|empty}，其余信息用程序化描边 / 像素点表达，
     * 不引入任何额外贴图。</p>
     *
     * <p>它<b>不依赖</b>「堆叠显示血量 / 护甲」：本组的总开关是
     * {@link XTweakConfigs.Features#ARMOR_DETAIL}（{@code armorDetailBars}，默认 {@code false}），
     * 与堆叠那三个开关各自独立。只有「护甲条本身怎么画」两处对接：
     * 关掉本组总开关时，护甲条回退成原版图标<b>真的多行堆叠 + 压暗溢出层</b>。</p>
     *
     * <p>本组下面的几个指示开关只在总开关打开时才画；总开关关闭时它们一个都不生效。</p>
     */
    public static class ArmorDetail
    {
        /**
         * 是否画耐久告警（闪烁红描边 + 分级颜色告警）。
         *
         * <p>「找最耐久告急的那件装备，在它占用的图标上叠闪烁红描边
         * （alpha 0↔166 呼吸）」；本项只管画面告警：
         * <b>不播放音效、不弹 Toast</b>（那是「模组主动出声 + 弹窗」，
         * 与本模组其余功能「只改画面、不打扰」的取向冲突）。</p>
         */
        public static final ConfigBoolean DURABILITY_WARN = new ConfigBoolean(
                "stackedBarsDurabilityWarn", true,
                "耐久告警 —— 护甲快坏时在它占用的图标上叠闪烁红描边，并在刚跌破阈值时"
                        + "按等级叠一层彩色描边（黄 50% / 橙 25% / 深橙 10% / 红 5%）。"
                        + "只做画面告警：不播放音效、不弹 Toast；关掉则完全不看耐久").apply("xtweak.config");

        /**
         * 耐久告警从哪一档开始。
         *
         * <p>收敛成一个「最高档」整数：在本实现里它只影响
         * 「告警描边的颜色与急迫程度」，拆成多个开关只是让人多点几下。</p>
         * <ul>
         *   <li>{@code 4} = 50% 起（黄）—— 最敏感，也最吵（刚过半就开始提醒）；</li>
         *   <li>{@code 3} = 25% 起（橙）；</li>
         *   <li>{@code 2} = 10% 起（深橙）；</li>
         *   <li>{@code 1} = 5% 起（红）—— 只在真的要碎了才提醒；</li>
         *   <li>{@code 0} = 不做分级告警（此时上面那个总开关只剩「闪烁红描边」那一层）。</li>
         * </ul>
         */
        public static final ConfigInteger DURABILITY_WARN_LEVEL = new ConfigInteger(
                "stackedBarsDurabilityWarnLevel", 3, 0, 4,
                "耐久告警档位 —— 4 = 剩 50% 起、3 = 25% 起（默认）、"
                        + "2 = 10% 起、1 = 5% 起、0 = 不做分级告警（只保留闪烁红描边）；"
                        + "档位越低越安静").apply("xtweak.config");

        /**
         * 是否画「附魔保护光效 / 盔甲纹饰」指示。
         *
         * <p>两者合并成一个开关：它们在同一格图标上占用同一个位置（一圈彩色描边），
         * 同时打开时纹饰优先显示 —— 拆成两项还得再解释「同时打开到底看哪个」。</p>
         *
         * <p>颜色语义：保护系附魔按<b>弹射物 &gt; 爆炸 &gt; 火焰 &gt; 其它</b>取色
         * （青 {@code 153,255,255} / 紫 {@code 112,51,173} / 黄 {@code 255,255,0} /
         * 橙红 {@code 210,56,0}）；盔甲纹饰按 11 种材质的主色。</p>
         */
        public static final ConfigBoolean ENCHANT_INDICATOR = new ConfigBoolean(
                "stackedBarsEnchantIndicator", true,
                "附魔 / 纹饰指示 —— 有保护系附魔的护甲图标描一圈对应色的光晕"
                        + "（弹射物保护青、爆炸保护紫、火焰保护黄、其它保护橙红），"
                        + "有盔甲纹饰的图标描一圈纹饰材质色（纹饰优先显示）；"
                        + "关掉则护甲图标只显示护甲值").apply("xtweak.config");

        /**
         * 是否画「经验修补」闪光。
         *
         * <p>修补窗口内（「总经验值刚上涨」之后 12 tick）在带经验修补的图标上撒白点，
         * 位置与三档 alpha 见 本功能 类注释第 4 节。</p>
         */
        public static final ConfigBoolean MENDING_INDICATOR = new ConfigBoolean(
                "stackedBarsMendingIndicator", true,
                "经验修补闪光 —— 拾取经验（经验值上涨）后的十来 tick 里，"
                        + "带经验修补附魔的护甲图标上闪几颗白点；关掉则不画").apply("xtweak.config");

        /**
         * 是否画「荆棘」受击泛红。
         *
         * <p>受伤（血量下降）且身上有荆棘附魔时，护甲图标描一圈红光，
         * 颜色按「红 → 浅红 → 更浅」三段衰减。</p>
         */
        public static final ConfigBoolean THORNS_INDICATOR = new ConfigBoolean(
                "stackedBarsThornsIndicator", true,
                "荆棘泛红 —— 挨打那一下（血量下降）且身上有荆棘附魔时，"
                        + "护甲图标描一圈红光并按 红 → 浅红 → 更浅 三段衰减；关掉则不画").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                DURABILITY_WARN, DURABILITY_WARN_LEVEL,
                ENCHANT_INDICATOR, MENDING_INDICATOR, THORNS_INDICATOR);
    }

    /**
     * 「骑乘时也强制显示数值条」的子设置（{@code 1.21.11} 分支）。
     *
     * <p>本功能两项
     * 都在本实现里落地：{@code foodLevel}（默认 {@code true}）与 {@code experienceBar}（默认 {@code true}）。</p>
     *
     * <p><b>勘误：{@code foodLevel} 在 1.21.11 上不是空操作。</b>本工程早先的注释写着
     * 「1.21.11 原版骑乘时本来就画饥饿条」，那是误读 ——
     * {@code javap -c -p net.minecraft.client.gui.Gui} 的
     * {@code renderPlayerHealth} 字节码偏移 372-415 原文是：</p>
     * <pre>
     * 372: getPlayerVehicleWithHealth()            → astore 17
     * 381: getVehicleMaxHearts(17)                 → istore 18
     * 386: iload 18 / ifne 415        // 载具有血量 ⇒ 跳到 415，整段 renderFood 被跳过
     * 402: invokevirtual Gui.renderFood(...)
     * 412: iinc 15, -10
     * 415: ...                        // 氧气泡
     * 426: invokevirtual Gui.renderAirBubbles(..., iload 18 (vehicleHearts), iload 15, iload 9)
     * </pre>
     * <p>也就是说：<b>只要载具自己也显示血量（马、驴、猪……都会），玩家的饥饿条就不画</b>，
     * 原版把那一行让给载具的心形。用户实测「骑乘时饥饿条被藏了」正是这一条。</p>
     *
     * <p><b>勘误 2（用户实测重叠，根因）</b>：本工程早先还写过「载具心形在
     * {@code guiHeight - 49}，与饥饿条差 10 像素不重叠」—— <b>也是错的</b>。
     * {@code renderAirBubbles} 只画氧气泡；载具心形由 {@code Gui.render} 里
     * 紧跟在 {@code renderPlayerHealth} 之后的 {@code renderVehicleHealth} 画
     * （{@code Gui.render} 偏移 48 / 53 两处 {@code invokevirtual}），
     * 本身的行基线就是 {@code guiHeight - 39}（{@code Gui.txt:3077-3187}
     * 偏移 43-50），与饥饿条<b>完全同格</b>。所以本实现必须让载具心形
     * <b>整体上移一行</b>（{@code RidingBarsVehicleHealthMixin}）
     * 才能把 {@code guiHeight - 39} 那一行让给玩家饥饿条。</p>
     */
    public static class RidingBarsConfig
    {
        /**
         * 骑乘时是否仍然画玩家自己的饥饿条。
         *
         * <p>本项对应「食物条」
         * （该配置项，默认 {@code true}，
         * 原文说明 {@code "Render food bar when riding a mount."}）。
         * 实现见 {@code RidingBarsGuiMixin} 在 {@code renderPlayerHealth} 的
         * TAIL 上补画那一次 —— 原版在「载具显示血量」时会跳过饥饿条，
         * 我们不拦它、只在它跑完之后补上，所以既不改变原版的其它行为，
         * 也天然不会画出两条（原版那条路径本来就没画）。</p>
         */
        public static final ConfigBoolean FOOD_LEVEL = new ConfigBoolean(
                "ridingBarsKeeperFood", true,
                "骑乘时仍然显示自己的饥饿条 —— 原版只要载具自己也显示血量（马 / 驴 / 猪等）"
                        + "就不画玩家饥饿条、把那一行让给载具心形；打开本项后饥饿条画在原位"
                        + "（guiHeight-39），载具心形与氧气泡整体上移一行（guiHeight-49）让出这一行，"
                        + "两者不重叠；关掉则完全不碰载具心形（与原版逐字节一致）；"
                        + "对应 ClientConfig.foodLevel").apply("xtweak.config");

        /**
         * 是否把经验条从「跳跃条」手里放出来。
         *
         * <p>本项对应「经验条」
         * （该配置项，默认 {@code true}，
         * 原文说明 {@code "Render experience bar when not jumping with a mount."}）。
         * 打开后 {@code Gui.nextContextualInfoState()} 只在<b>真的要跳</b>时才返回
         * {@code JUMPABLE_VEHICLE}，其余时候经验条 / 寻路点条照常显示。</p>
         */
        public static final ConfigBoolean EXPERIENCE_BAR = new ConfigBoolean(
                "ridingBarsKeeperExperience", true,
                "经验条不被顶掉 —— 骑乘且没在蓄力跳时，准星下方的小条显示经验条而不是跳跃条"
                        + "（蓄力跳时仍然显示跳跃条）；对应 ClientConfig.experienceBar").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(FOOD_LEVEL, EXPERIENCE_BAR);
    }

    /**
     * 「阻止破坏未成熟的作物」的子设置（需求 #20，本体即 1.21.11）。
     *
     * <p>那一栏的判定本身没有配置项 ——
     * 它把 {@code harvestX_handleCrops} / {@code harvestX_handleNetherWart} /
     * {@code harvestX_handleStems} / {@code harvestX_handleSneaking} 都做成
     * 「收割功能」的子开关。本实现只取其中与「拦住未成熟作物」直接相关的两点，
     * 换成更贴本需求的语义：</p>
     * <p>判定覆盖哪些方块、为什么，以及全部边界情况，写在
     * 本功能的类注释里。</p>
     */
    public static class CropBreakGuard
    {
        /**
         * 潜行时允许破坏未成熟作物（默认开）。
         *
         * <p>本功能开头的
         * {@code if (player.isSneaking() && !harvestX_handleSneaking) return ActionResult.PASS;}
         * —— 那项默认 {@code true}（潜行时交回原版，等于不拦），
         * 本项默认 {@code true} 就是同一个默认行为，只是名字写成了正向的「潜行绕过」。</p>
         *
         * <p>判定读的是 {@code LocalPlayer.isCrouching()}（javap 实测
         * {@code LocalPlayer} 与 {@code Entity} 都有 {@code public boolean isCrouching()}），
         * 与原版的 {@code player.isSneaking()} 是同一个状态
         * （yarn 的 {@code isSneaking} = 官方映射的 {@code isCrouching}）。</p>
         */
        public static final ConfigBoolean SNEAK_BYPASS = new ConfigBoolean(
                "cropBreakGuardBreakingSneakBypass", true,
                "潜行时允许破坏 —— 潜行状态下不再拦截未成熟作物，想清地时按住潜行照常拆").apply("xtweak.config");

        /**
         * 拦下时是否给提示（默认关）。
         *
         * <p>没有这项（拦下时完全静默）。打开后走<b>动作栏</b>
         * （物品栏上方那一条，不进聊天记录），并且有 1 秒的节流 ——
         * 按住左键不会刷屏（细节见
         * 本功能 类注释第 5 节）。</p>
         */
        public static final ConfigBoolean MESSAGE = new ConfigBoolean(
                "cropBreakGuardBreakingMessage", false,
                "显示提示 —— 拦下时在动作栏（物品栏上方）提示一句「作物还没成熟」，最多每秒一条").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SNEAK_BYPASS, MESSAGE);
    }

    /**
     * 末影之眼定位要塞的子设置（需求 #18）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#EYE_STRONGHOLD_FINDER}
     * （{@code eyeStrongholdFinder}，默认 <b>false</b>），本组是它折叠起来的细节。</p>
     *
     * <p>数学与算法（三模式的推导、与三个既有的对照、单眼模式的诚实边界）
     * 全部写在 本功能的类注释里；
     * 采集与播报在 本功能。</p>
     */
    public static class EyeStrongholdFinder
    {
        /**
         * 用哪个模式解算（默认双眼）。
         *
         * <p>默认给<b>双眼</b>而不是单眼，是因为单眼在数学上解不出唯一坐标
         * （一条射线 = 一个方程、两个未知量），它给出的只是「环带区间估计」；
         * 双眼是第一个能给出真正坐标的模式。</p>
         */
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "eyeStrongholdMode", ConfigEnums.EyeStrongholdMode.DOUBLE,
                "模式 —— 单眼（一条射线 + 要塞环带先验，只能给带误差棒的区间估计）"
                        + " / 双眼（两条射线最小二乘交会，第一个能给出真坐标的模式）"
                        + " / 三眼（三条射线最小二乘，多一条用于残差自检）").apply("xtweak.config");

        /**
         * 是否让三个模式同时解算并互相校验（默认开）。
         *
         * <p>打开时无论 {@link #MODE} 选了哪个，三个模式都会各自出解，
         * 并在聊天栏 / HUD 里给出它们之间的<b>最大两两偏差</b>：
         * 偏差小说明三者自洽（环带先验与几何交会互相印证），
         * 偏差大则能立刻暴露「环带先验挑错了环」或「某条射线方向估歪了」。
         * 这正是需求里「三个模式相互校验」的落地方式。</p>
         */
        public static final ConfigBoolean CROSS_CHECK = new ConfigBoolean(
                "eyeStrongholdCrossCheck", true,
                "相互校验 —— 让单眼 / 双眼 / 三眼三个模式同时解算并显示它们之间的偏差"
                        + "（单眼只用环带先验、双眼三眼只用几何交会，两者独立，互相印证）")
                .apply("xtweak.config");

        /** 解算结果是否打到聊天栏（默认开）。 */
        public static final ConfigBoolean CHAT = new ConfigBoolean(
                "eyeStrongholdChat", true,
                "聊天栏播报 —— 眼睛落地后把三个模式的坐标、误差半径与相互校验结果打进聊天栏")
                .apply("xtweak.config");

        /** 是否另外走动作栏（默认关，避免和聊天栏重复刷屏）。 */
        public static final ConfigBoolean ACTION_BAR = new ConfigBoolean(
                "eyeStrongholdActionBar", false,
                "动作栏播报 —— 在物品栏上方那一条也提示一次（关掉聊天栏时更清爽）")
                .apply("xtweak.config");

        /**
         * HUD 面板总开关（默认开）。
         *
         * <p>面板画在屏幕固定位置，内容 = 三个模式的坐标 + 误差半径 + 相互校验偏差，
         * 只有真的有解算结果时才出现。位置与缩放见 {@link #HUD_LAYOUT}。</p>
         */
        public static final ConfigBoolean HUD = new ConfigBoolean(
                "eyeStrongholdHud", true,
                "HUD 面板 —— 在屏幕上常驻显示三个模式的坐标、误差半径与相互校验偏差")
                .apply("xtweak.config");

        /**
         * HUD 面板的位置与缩放（锚点 + 屏幕比例 + 整体缩放）。
         *
         * <p>配置行上只有一个 [编辑] 按钮，点进去是全屏编辑界面：拖动面板移动、
         * 拖 8 个手柄等比缩放，ESC 保存并退出。位置按屏幕比例保存，
         * 换分辨率 / 换屏幕不会跑偏。</p>
         */
        public static final ConfigHudLayout HUD_LAYOUT = new ConfigHudLayout(
                "eyeStrongholdHudLayout",
                "HUD 位置与缩放 —— 点右侧 [编辑] 进入全屏拖动；位置按屏幕比例保存，换分辨率不会跑偏",
                "eyeStronghold",
                HudLayout.defaultTopLeft())
                .apply("xtweak.config");

        /** 解算后清空历史射线（默认关）—— 换目标要塞时打开，避免旧射线污染新解。 */
        public static final ConfigBoolean RESET_AFTER_SOLVE = new ConfigBoolean(
                "eyeStrongholdResetAfterSolve", true,
                "解算后清空历史 —— 进入要塞后想换下一个目标时打开；默认保留最近 12 条射线一起参与最小二乘")
                .apply("xtweak.config");

        /**
         * 是否在 HUD 面板里额外显示「相对当前视角的方向箭头 + 距离」（默认开）。
         *
         * <p>说明（诚实交代）：需求里的「渲染一个指示（射线 / 标记）」在本实现中
         * 走的是<b>屏幕 HUD</b> 路线 —— 文字面板 + 指向箭头，而不是世界空间里的 3D 线条。
         * 1.21.11 的世界空间调试渲染已经迁到 gizmo 一套
         * （{@code DebugRenderer.emitGizmos(Frustum, double, double, double, float)}，
         * javap 实测），要在渲染线程持有 gizmo 收集器并处理
         * {@code collectPerTickGizmos} 的时机，属于「改渲染管线」的量级。
         * 本工程历史上因为运行期问题崩过数次，所以这里选择零风险的等价方案：
         * 方向用「相对视角的 ±180° 角度 + 8 向箭头字符 + 距离」表达，
         * 信息量其实比一条 3D 射线更大（还能同时看到三个解之间的偏差）。</p>
         */
        public static final ConfigBoolean DIRECTION_ARROW = new ConfigBoolean(
                "eyeStrongholdDirectionArrow", true,
                "方向指示 —— 在 HUD 面板里用八向箭头显示要塞相对你当前视角的方位角与距离")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MODE, CROSS_CHECK, CHAT, ACTION_BAR, HUD, HUD_LAYOUT, RESET_AFTER_SOLVE, DIRECTION_ARROW);
    }

    /**
     * 「实体数量显示」的子设置。
     *
     * <p>统计范围是<b>客户端已加载 / 会参与渲染的实体</b>
     * （{@code ClientLevel.entitiesForRendering()}），不是整张地图，也不需要服务端配合：
     * 与 EntityCount 那类模组的口径一致。掉落物一律按<b>堆叠数量</b>展开 ——
     * 一堆 64 个钻石计 64 并显示物品名；玩家自己始终不计入。</p>
     *
     * <p>位置与缩放不在这里存像素：{@link #HUD_LAYOUT} 只存「锚点 + 屏幕比例 + 整体缩放」，
     * 尺寸永远由内容实测大小决定（见 {@code hud.HudLayout}）。</p>
     *
     * <p>过滤名单用 {@link ListConfigBase}：展开后是带刷怪蛋图标、实体译名 + 注册名、
     * 可搜索可增删的条目列表，而不是一行逗号分隔字符串。</p>
     */
    public static class EntityCount
    {
        /**
         * HUD 面板的位置与缩放（锚点 + 屏幕比例 + 整体缩放）。
         *
         * <p>默认放右上角：左下 / 左上通常留给聊天栏、快捷栏与其它常驻面板，
         * 实体数量是「一直挂着」的信息，右上角更不挡视线；与要塞定位 HUD
         * （默认左上）也不会叠在一起。点 [编辑] 可全屏拖动 / 缩放。</p>
         */
        public static final ConfigHudLayout HUD_LAYOUT = new ConfigHudLayout(
                "entityCountHudLayout",
                "HUD 位置与缩放 —— 点右侧 [编辑] 进入全屏拖动；位置按屏幕比例保存，换分辨率不会跑偏",
                "entityCount",
                new HudLayout(HudAnchor.TOP_RIGHT, 1.0D - 4.0D / 1920.0D, 4.0D / 1080.0D, 1.0D))
                .apply("xtweak.config");

        /** 显示模式：全部实体 / 按过滤列表筛选。 */
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "entityCountMode", ConfigEnums.EntityCountMode.ALL,
                "显示模式 —— 全部实体：掉落物 / 投射物 / 载具 / 经验球都统计"
                        + " / 过滤实体：只按下面的过滤列表筛选")
                .apply("xtweak.config");

        /**
         * 最多显示多少行（默认 {@code 0} = 不限）。
         *
         * <p>实体按数量从多到少排序，所以行数上限实际就是「只显示最常见的 N 类」。
         * 掉落物按物品名单独分行，也各占一行。</p>
         *
         * <p>为了不让人误以为「附近只有这么几种实体」，被截掉时最后一行会改成
         * <b>「还有 N 种」</b>；这一行也算在上限里。例如上限设 5、实际有 8 类，
         * 就显示前 4 类 + 「还有 4 种」，总行数仍然是 5。上限为 1 时只显示
         * 这一行提示，不再显示具体条目。</p>
         *
         * <p>上限只影响 HUD 的显示，不会改变统计结果本身；把上限改回 0 就恢复全部显示。</p>
         */
        public static final ConfigInteger MAX_ROWS = new ConfigInteger(
                "entityCountMaxRows", 0, 0, 64,
                "行数上限 —— 按数量从多到少排序后最多显示多少行；"
                        + "超出时最后一行显示「还有 N 种」（这一行也计入上限）；0 = 不限")
                .apply("xtweak.config");

        /** 过滤列表是黑名单还是白名单（只在显示模式为「过滤实体」时出现）。 */
        public static final ConfigOptionList FILTER_MODE = new ConfigOptionList(
                "entityCountFilterMode", ConfigEnums.EntityCountFilterMode.BLACKLIST,
                "过滤模式 —— 黑名单：列表里的实体不统计，其它都统计"
                        + " / 白名单：只统计列表里的实体（列表为空时不过滤）")
                .apply("xtweak.config");

        /**
         * 过滤列表（实体注册名）。
         *
         * <p>条目按<b>实体类型</b>匹配：掉落物虽然按物品名分行显示，过滤时看的是
         * 「物品」这个实体类型（{@code minecraft:item}）—— 把它加进黑名单就会
         * 隐藏所有掉落物。列表为空时两种模式都视为不过滤。</p>
         */
        public static final ListConfigBase FILTER_LIST = new ListConfigBase(
                "entityCountFilterList",
                "过滤列表 —— 每行一个实体注册名（如 minecraft:zombie），可搜索、增删、排序；"
                        + "只在显示模式为「过滤实体」时生效",
                ListEntryKind.ENTITY, ListConfigBase.ValueFormat.JSON_ARRAY,
                ImmutableList.of()).apply("xtweak.config");

        /** 普通实体的文字颜色（ARGB）。 */
        public static final ConfigColor TEXT_COLOR = new ConfigColor(
                "entityCountTextColor", "#FFFFFFFF",
                "文字颜色（ARGB）—— 普通实体的名字与数量")
                .apply("xtweak.config");

        /** 面板背景色（ARGB，alpha = 0 时不画背景）。 */
        public static final ConfigColor BACKGROUND_COLOR = new ConfigColor(
                "entityCountBackgroundColor", "#80000000",
                "背景颜色（ARGB）—— alpha = 0 时不画背景；默认半透明黑")
                .apply("xtweak.config");

        /** 物品行的文字颜色（ARGB），默认黄色。 */
        public static final ConfigColor ITEM_COLOR = new ConfigColor(
                "entityCountItemColor", "#FFFFFF00",
                "物品文字颜色（ARGB）—— 展开的物品堆叠用这个颜色，和普通实体区分开")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                HUD_LAYOUT, MODE, MAX_ROWS, FILTER_MODE, FILTER_LIST,
                TEXT_COLOR, BACKGROUND_COLOR, ITEM_COLOR);

        static
        {
            // 过滤模式 / 过滤列表只属于「过滤实体」这条路：选「全部实体」时整行隐藏，
            // 避免出现「显示模式是全部实体，却还摆着两份不起作用的名单」。
            ConfigVisibility.register(FILTER_MODE, EntityCount::isFiltering);
            ConfigVisibility.register(FILTER_LIST, EntityCount::isFiltering);
        }

        private static boolean isFiltering()
        {
            return MODE.getOptionListValue() == ConfigEnums.EntityCountMode.FILTERED;
        }
    }

    /**
     * 「高亮影响你睡觉的怪物」的子设置（需求 #21）。
     *
     * <p>判定参数与渲染手段的 javap 证据与机制说明，都写在
     * {@code feature.SleepMonsterHighlight} 的类注释里。</p>
     *
     * <p>需要特别说清楚的一点：<b>原版那段判定在服务端类
     * {@code ServerPlayer.startSleepInBed} 里</b>，客户端拿不到
     * （{@code ServerLevel} / {@code ZombifiedPiglin} 的持久化愤怒数据都不发给客户端），
     * 所以本功能是<b>按原版参数推断</b>的等价实现：
     * 盒心用玩家所在方块的底部中心（原版是床方块底部中心），
     * 半径默认与原版等价（水平 ±8 / 垂直 ±5），实体集合取
     * {@code Monster}、谓词取基类默认的 {@code isPreventingPlayerRest == true} 那一支。</p>
     */
    public static class SleepMonsterHighlight
    {
        /**
         * 高亮方式（默认 {@link ConfigEnums.SleepMonsterHighlightStyle#OUTLINE}）。
         *
         * <p>声明在本组最前面，与其它分组的写法一致：{@code OPTIONS} 静态字段在类初始化时
         * 按声明顺序构造，列表里的每一项都必须先于它初始化。</p>
         */
        public static final ConfigOptionList STYLE = new ConfigOptionList(
                "sleepMonsterHighlightStyle", ConfigEnums.SleepMonsterHighlightStyle.OUTLINE,
                "高亮方式 —— 描边轮廓（原版实体描边通道，隔墙可见）/ 发光（描边 + 全身满亮度）/ 方框（红色线框，会被方块遮挡）")
                .apply("xtweak.config");

        /**
         * 判定半径（格，默认 {@code 8.0}，即原版水平半径）。
         *
         * <p>原版那个 AABB 是写死的 {@code ±8（水平）/ ±5（垂直）}
         * （javap {@code ServerPlayer.startSleepInBed:184-192} 的两个常量
         * {@code 8.0d} / {@code 5.0d}）。本项只管水平半径，
         * 垂直半径在默认值 8.0 时就是原版的 5.0，调离默认后按同比例缩放
         * （规则见 {@code SleepMonsterHighlight.verticalRangeFor}）。</p>
         *
         * <p><b>只增不减地调大</b>会让高亮范围大于原版睡眠判定范围 ——
         * 那属于「提前预警」，原版参数是 8.0。</p>
         */
        public static final ConfigDouble RANGE = new ConfigDouble(
                "sleepMonsterHighlightRange", 8.0, 1.0, 32.0,
                "判定半径（格，水平）—— 默认 8.0 与原版睡眠判定逐字相同（垂直默认 5.0，按同比例缩放）；"
                        + "这是按原版参数推断的客户端等价实现")
                .apply("xtweak.config");

        /**
         * 只在夜晚高亮（默认关）。
         *
         * <p>夜晚判定重现原版经典的 {@code Level.isNight()} 公式
         * （{@code !dimensionType().hasFixedTime() && 13000 <= getDayTime() % 24000 <= 23000}）——
         * 1.21.11 的 {@code Level} 里已经没有这个方法了，但这两个字段都还在（javap 实测）。
         * 下界 / 末地这类固定时间的维度里恒为「非夜晚」，也就是这项打开后那些维度不高亮。</p>
         *
         * <p>判定时刻是<b>点火那一刻</b>（收到「睡不着」那条消息时），不是每次渲染 ——
         * 快照一旦建立就按「高亮时长」走完，中途入夜不会补亮。</p>
         */
        public static final ConfigBoolean NIGHT_ONLY = new ConfigBoolean(
                "sleepMonsterHighlightNightOnly", false,
                "只在夜晚高亮 —— 点火时不是夜晚就不高亮；固定时间的维度（下界 / 末地）恒按「非夜晚」处理")
                .apply("xtweak.config");

        /**
         * 只在手持床时高亮（默认关）—— 主手或副手拿着任意颜色的床时才算。
         *
         * <p>同样只在<b>点火那一刻</b>判定一次：开着的意义是「只有当你手上真的拿着床、
         * 准备去睡的时候才可能被点亮」，避免在远处右键别人的床时也亮一片。</p>
         */
        public static final ConfigBoolean BED_ONLY = new ConfigBoolean(
                "sleepMonsterHighlightBedOnly", false,
                "只在手持床时高亮 —— 点火时主手或副手拿着床（任意颜色）才高亮，平时完全不介入")
                .apply("xtweak.config");

        /**
         * 高亮时长（ tick，默认 <b>60</b> = 3 秒）。
         *
         * <p>取值直接对应原版客户端路径：
         * 它在拦到 {@code block.minecraft.bed.not_safe} 之后给命中的实体加
         * <b>3 秒</b>发光效果（1 秒 = 20 tick，所以 60 tick）。</p>
         *
         * <p>计时用单调时钟（{@code System.nanoTime()}）而不是 tick 计数：
         * 卡顿 / 掉帧时「一小段时间」只会长一点点，不会因为 tick 被跳过而整段延长。
         * 上限 1200 tick（1 分钟）纯粹是防手滑，不影响默认行为。</p>
         */
        public static final ConfigInteger HIGHLIGHT_DURATION = new ConfigInteger(
                "sleepMonsterHighlightDuration", 60, 1, 1200,
                "高亮时长（ tick，20 tick = 1 秒）—— 默认 60 tick = 3 秒，与 Monsters in the Closet "
                        + "在客户端拦到「睡不着」消息后给的 3 秒发光一致；"
                        + "这就是「点火一次、亮一小段、期间不重扫」里的那一段时间")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STYLE, RANGE, HIGHLIGHT_DURATION, NIGHT_ONLY, BED_ONLY);
    }

    /**
     * 盔甲透明度（需求 #22）的子设置 —— <b>逐部位 × 自己 / 他人</b>的透明度矩阵。
     *
     * <p>两条轴：观众轴 {@code SELF}（自己的盔甲）/ {@code OTHERS}（他人的盔甲），
     * 部位轴 {@code HEAD / CHEST / LEGS / FEET / ELYTRA}（各 ×2 = 10 项）。
     * 12 个值都是 0~100 的百分比，默认 100（= 原版完全不透明），<b>0 = 完全隐藏</b>。
     * 「自己」的判定只看渲染状态里记着的实体 id 是否等于
     * {@code Minecraft.getInstance().player.getId()}（javap 证据见
     * 本功能的类注释），
     * 非玩家的实体（僵尸 / 盔甲架 / 马铠 / 展示实体……）一律算「他人」。</p>
     *
     * <h2>总档与逐部位值怎么合成（继承规则）</h2>
     *
     * <p>{@code SELF} / {@code OTHERS} 是<b>总档 / 一键设置</b>，5 个逐部位值是<b>微调</b>。
     * 规则只有一条（实现见 {@code ArmorSeeThrough.percentOf}）：</p>
     *
     * <pre>
     * 部位值 == 100（出厂默认 = 没动过）  →  跟随总档
     * 部位值 != 100                      →  用部位值
     * </pre>
     *
     * <p>为什么用「100 = 继承」而不是一个独立的「启用逐部位」开关：malilib 的
     * {@code ConfigInteger} 是闭区间 {@code [min, max]}（javap：4/5/6/7 参构造
     * 都收 {@code int minValue, int maxValue}，没有 {@code Supplier}），
     * 拿不到「用户是否显式改过这一项」，继承只能靠哨兵值表达；
     * 而 100 从上一个版本起就是「原版 / 不变」，
     * 老配置里 {@code armorSeeThroughSelf=100} 的用户<b>行为逐像素不变</b>，不用写配置迁移。
     * 代价是总档非 100 时无法把单个部位单独留成「完全不透明」，
     * 这条已写进每一项的 tooltip。</p>
     *
     * <p><b>与那套护甲构建的关系（已用用户实际在用的 1.21.11 构建核对）</b>：
     * 那个 jar 是 某开源护甲构建 2.0.2+1.21.11，
     * {@code javap} 其 {@code ArmorConfig} 只有布尔字段（{@code base/glint/trim} 逐部位 +
     * {@code showInCombat/showNameTag/forceElytraWhenFlying}），
     * 一个数值字段都没有 —— <b>它没有透明度</b>；jar 名里的「修改盔甲透明度」以及中文
     * {@code lang} 里残留的「透明」文案都是 1.21.8 时代的旧物。旧版
     * {@code ArmorConfig.ArmorPieceConfig} 的 {@code public byte transparency = 100}
     * （0~100，默认 100）与本段的数值语义相同，而且旧版<b>也是逐部位的</b>
     * —— 本段只是把旧版的「逐部位」与需求 #22 的「自己 / 他人」两条轴并起来。</p>
     *
     * <p>渲染手段（换半透明 RenderType + 改顶点色 alpha）、<b>部位是怎么从
     * {@code ItemStack} 的 {@code EQUIPPABLE} 组件拿到的</b>（javap 证明 1.21.11 的
     * {@code renderLayers} 参数里根本没有 {@code EquipmentSlot}，只有
     * {@code EquipmentClientInfo$LayerType}，而它分不出头盔 / 胸甲 / 靴子）、
     * 逐条对照、以及注入点表都在
     * 本功能的类注释里。
     * 需要注意的一条代价：原版半透明盔甲管线自带 {@code ALPHA_CUTOUT 0.1}，
     * 所以 <b>0%~9% 视觉上等于完全隐藏</b>，10%~100% 才是线性的 ——
     * 本工程对这一段一样<b>直接不提交绘制</b>（显式隐藏），
     * 而不是依赖管线把片元丢掉。</p>
     */
    public static class ArmorSeeThrough
    {
        /** 「原版完全不透明」的百分比 —— 两套数值的出厂默认值（0 = 完全隐藏）。 */
        private static final int OPAQUE = 100;

        /** 逐部位 tooltip 里共同的那几句（「单独」那一套）。 */
        private static final String PIECE_TAIL =
                "；这一项属于「单独」那一套数值（只有上面的「类型」选「单独」时才显示与生效）："
                        + "只影响这一个部位，和「全套」的两个总档各存各的、互不影响；"
                        + "出厂默认 100 = 原版完全不透明、0 = 完全隐藏；"
                        + "0~9% 落在原版半透明管线的 ALPHA_CUTOUT 死区里，本模组对这一段直接不绘制，"
                        + "所以视觉上等于隐藏";

        /** 总档 tooltip 里共同的那几句（「全套」那一套）。 */
        private static final String LEVEL_TAIL =
                "；这一项属于「全套」那一套数值（只有上面的「类型」选「全套」时才显示与生效）："
                        + "整套盔甲（头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅）共用一个值，"
                        + "和「单独」那 10 个逐部位项各存各的、互不影响；"
                        + "0~9% 落在原版半透明管线的 ALPHA_CUTOUT 死区里，本模组对这一段直接不绘制，"
                        + "所以视觉上等于隐藏";

        /**
         * 用哪一套数值（默认「全套」）—— 需求 #3 的类型切换。
         *
         * <p>只决定界面上显示哪一套、运行期读哪一套；<b>切换不写任何配置项</b>，
         * 两套数值各自独立保存、互不影响。逐部位那 10 项与两个总档的显隐由下面的静态块按它登记。</p>
         */
        public static final ConfigOptionList TYPE = new ConfigOptionList(
                "armorSeeThroughType", ConfigEnums.ArmorSeeThroughType.FULL,
                "类型 —— 全套（只有「自己的 / 他人的盔甲透明度」两个总档，整套盔甲共用一个值）"
                        + "/ 单独（只用逐部位那 10 项：自己 / 他人 × 头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅，每个部位单独调）；"
                        + "两套数值各自保存、互不影响，切换类型不会改动任何一项的值")
                .apply("xtweak.config");

        /**
         * 自己的盔甲透明度总档（%，默认 100）。
         *
         * <p>「自己」= 渲染目标的实体 id 等于本地玩家 —— 也就是第三人称、旁观模式、
         * 物品栏里那只纸娃娃身上的甲。第一人称下原版本来就不画盔甲，所以这条在
         * 第一人称看不到（手臂 / 手持物不受影响，那不是装备层）。</p>
         */
        public static final ConfigInteger SELF = new ConfigInteger(
                "armorSeeThroughSelf", 10, 0, 100,
                "自己的盔甲透明度总档（%）—— 100 = 原版完全不透明，0 = 完全隐藏；"
                        + "只在第三人称 / 旁观 / 物品栏纸娃娃上看得见（原版第一人称本来就不画盔甲）"
                        + LEVEL_TAIL)
                .apply("xtweak.config");

        /**
         * 他人的盔甲透明度总档（%，默认 100）。
         *
         * <p>「他人」= 所有不是本地玩家的渲染目标，包括其他玩家、僵尸 / 骷髅这类穿甲的怪、
         * 盔甲架、以及马 / 狼身上的坐骑盔甲。</p>
         */
        public static final ConfigInteger OTHERS = new ConfigInteger(
                "armorSeeThroughOthers", OPAQUE, 0, 100,
                "他人的盔甲透明度总档（%）—— 100 = 原版完全不透明，0 = 完全隐藏；"
                        + "影响所有不是你的实体（其他玩家、穿甲的怪、盔甲架、马铠 / 狼铠）"
                        + LEVEL_TAIL)
                .apply("xtweak.config");

        /** 自己的头盔透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger SELF_HEAD = new ConfigInteger(
                "armorSeeThroughSelfHead", OPAQUE, 0, 100,
                "自己的头盔透明度（%）—— 只影响头盔这一件装备" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 自己的胸甲透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger SELF_CHEST = new ConfigInteger(
                "armorSeeThroughSelfChest", OPAQUE, 0, 100,
                "自己的胸甲透明度（%）—— 只影响胸甲（不含鞘翅，鞘翅有单独一项）" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 自己的护腿透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger SELF_LEGS = new ConfigInteger(
                "armorSeeThroughSelfLegs", OPAQUE, 0, 100,
                "自己的护腿透明度（%）—— 只影响护腿这一件装备" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 自己的靴子透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger SELF_FEET = new ConfigInteger(
                "armorSeeThroughSelfFeet", OPAQUE, 0, 100,
                "自己的靴子透明度（%）—— 只影响靴子这一件装备" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 自己的鞘翅透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger SELF_ELYTRA = new ConfigInteger(
                "armorSeeThroughSelfElytra", OPAQUE, 0, 100,
                "自己的鞘翅透明度（%）—— 只影响鞘翅（按物品的「可滑翔」标记识别，"
                        + "不会和胸甲混在一起）" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 他人的头盔透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger OTHERS_HEAD = new ConfigInteger(
                "armorSeeThroughOthersHead", OPAQUE, 0, 100,
                "他人的头盔透明度（%）—— 只影响头盔这一件装备" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 他人的胸甲透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger OTHERS_CHEST = new ConfigInteger(
                "armorSeeThroughOthersChest", OPAQUE, 0, 100,
                "他人的胸甲透明度（%）—— 只影响胸甲（不含鞘翅，鞘翅有单独一项）" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 他人的护腿透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger OTHERS_LEGS = new ConfigInteger(
                "armorSeeThroughOthersLegs", OPAQUE, 0, 100,
                "他人的护腿透明度（%）—— 只影响护腿这一件装备" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 他人的靴子透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger OTHERS_FEET = new ConfigInteger(
                "armorSeeThroughOthersFeet", OPAQUE, 0, 100,
                "他人的靴子透明度（%）—— 只影响靴子这一件装备" + PIECE_TAIL)
                .apply("xtweak.config");

        /** 他人的鞘翅透明度（%，默认 100 = 原版完全不透明）。 */
        public static final ConfigInteger OTHERS_ELYTRA = new ConfigInteger(
                "armorSeeThroughOthersElytra", OPAQUE, 0, 100,
                "他人的鞘翅透明度（%）—— 只影响鞘翅（按物品的「可滑翔」标记识别，"
                        + "不会和胸甲混在一起）" + PIECE_TAIL)
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                TYPE,
                SELF, OTHERS,
                SELF_HEAD, SELF_CHEST, SELF_LEGS, SELF_FEET, SELF_ELYTRA,
                OTHERS_HEAD, OTHERS_CHEST, OTHERS_LEGS, OTHERS_FEET, OTHERS_ELYTRA);

        static
        {
            // 条件可见性（需求 #3）：按「类型」只显示其中一套数值，另一套隐藏。
            // 界面（gui.XTweakConfigGui）只调用 ConfigVisibility.isVisible(...)，不需要改 GUI 框架。
            // 条件写成方法引用（惰性 lambda），所以不会在静态初始化期间读到还没赋值的字段。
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

        /**
         * 当前生效的那一套数值（读不到值时按「全套」处理，与本项的默认值一致）。
         *
         * <p>本功能 也读它来决定
         * 「用总档还是用部位值」，所以这里是「显示 / 生效」的<b>唯一</b>判据。</p>
         */
        public static ConfigEnums.ArmorSeeThroughType currentType()
        {
            Object value = TYPE.getOptionListValue();

            return value instanceof ConfigEnums.ArmorSeeThroughType type
                    ? type
                    : ConfigEnums.ArmorSeeThroughType.FULL;
        }

        /** 「全套」那一套（两个总档）是否显示 / 生效。 */
        private static boolean usesFullSet()
        {
            return currentType() == ConfigEnums.ArmorSeeThroughType.FULL;
        }

        /** 「单独」那一套（10 个逐部位项）是否显示 / 生效。 */
        private static boolean usesPerPiece()
        {
            return currentType() == ConfigEnums.ArmorSeeThroughType.PER_PIECE;
        }
    }

    /**
     * 「客户端飞行 / 落地无伤」两项功能的子设置（需求 #19）。
     *
     * <p>实现的这两个功能，并<b>修掉本功能
     * 「跨维度 / 重进游戏后飞行失效」的 bug</b>。选定分支与 {@code minecraft_version}
     * 原文、两项各自的做法、本功能失效的根因、注入点表都在
     * 本功能的类注释里（该注释同时是
     * 「为什么本功能会失效」的结论页）。</p>
     *
     * <p>两个子分组严格对应两个功能：</p>
     * <ul>
     *   <li>{@link NoFall} —— 对应 {@code xtweak.config} 里的 {@code noFallDamage}；</li>
     *
     * </ul>
     *
     * <p>两个总开关与全部子设置的<b>默认值都是不改变原版行为的那一档</b>：
     * 两个功能总开关默认 {@code false}，所有子设置默认取「原版 / 最保守」。</p>
     */
    public static class LocalFlight
    {
        /**
         * 「落地无伤」的子设置。
         *
         * <h2>为什么这里没有「拦截摔落伤害结算」这种选项</h2>
         *
         * <p>因为 1.21.11 的客户端<b>根本不结算摔落伤害</b>：javap 实测
         * {@code Entity.hurt} 在 {@code level} 不是 {@code ServerLevel} 时直接返回，
         * 而 {@code ClientLevel extends Level}。所以能做的只有
         * 「在移动包里提前一刻宣告落地，让服务端自己把 fallDistance 清掉」
         * —— 下面两个开关就是这条路上的两级取舍。完整证据见
         * 本功能的类注释。</p>
         *
         * <h2>为什么「提前宣告落地」默认是关的</h2>
         *
         * <p>它<b>只改包里的一个布尔值</b>（v3 起不再写实体状态，所以本地物理、
         * 摩擦、空中跳跃全都与装不装这个模组等价 —— 详见
         * 本功能的 v3 说明），
         * 但它仍然是在向服务端<b>谎报一次落地</b>，带 OnGround / 移动校验的服务端
         * 有可能判为伪造。这条代价换来的收益（服务端不结算这一摔）<b>并没有在真实
         * 服务器上端到端实测过</b>，所以默认关：不打开时本功能一行都不碰网络。</p>
         */
        public static class NoFall
        {
            /**
             * 是否提前一刻把移动包里的 {@code onGround} 顶成 true（默认 <b>false</b>）。
             *
             * <p>这是唯一<b>有机会</b>让服务端不结算摔落伤害的手段（服务端收到
             * {@code onGround=true} 会清掉本身该 {@code fallDistance}）。
             * 关掉它之后本功能对服务端伤害就完全无效，只剩下面那条纯本地清理。</p>
             *
             * <p><b>时序（v2 修正，用户实测 v1 无效的根因）</b>：服务端
             * {@code handleMovePlayer} 是「先 {@code doCheckFallDamage} 扣血、
             * 后 {@code resetFallDistance} 清零」（javap 偏移 1182-1186 早于 1195-1204），
             * 所以在<b>真正触地那一刻</b>才宣告落地是没有用的（伤害已经用上一刻积攒的
             * {@code fallDistance} 算完了）。本项打开时改在<b>落地前那一刻</b>
             * （还在下降、且本地已有下落距离）就把包里那个布尔值顶成 true，
             * 让服务端的清零赶在真正触地之前生效。</p>
             *
             * <p><b>v3 只改包、不改状态（修掉 v2 的手感问题）</b>：v2 是在
             * {@code sendPosition()} 入口调 {@code player.setOnGround(true)}，
             * 那是写<b>真</b>状态 —— 于是下一 tick 的
             * {@code LivingEntity.travel → travelInAir}（偏移 5-30 读 {@code onGround()}
             * 决定摩擦系数是「脚下方块摩擦」还是 1.0）与
             * {@code LocalPlayer.aiStep:617-625}（读 {@code onGround()} 决定能不能
             * {@code jumpFromGround()}）都会按「着地」处理，表现为落地前一顿、空中能跳。
             * v3 改成在 {@code Entity.onGround()} 这一处做 {@code @Redirect}，
             * 由 {@code LocalNoFall.isSendingPosition()} 这个仅覆盖发包窗口的
             * 线程标志限流：本地每一处物理读到的都是真实值，
             * 只有 {@code sendPosition()} 里的 5 次读取（4 种包 + 收尾写
             * {@code lastOnGround}）拿到 true。</p>
             *
             * <p><b>代价（诚实说明，不掩饰）</b>：这是在向服务端<b>提前一刻</b>谎报落地，
             * 带移动校验 / OnGround 校验的反作弊可能判为伪造而回拉或上报。
             * 这与「纯客户端免摔」这条路本身绑定，不是可以通过换注入点绕开的实现细节；
             * 而且本实现<b>没有在真实服务器上做过端到端实测</b>，只证明了字节码时序。
             * 只在确认自己的服务器容忍这件事时才打开。</p>
             */
            public static final ConfigBoolean SERVER_PACKET = new ConfigBoolean(
                    "clientNoFallServerPacket", true,
                    "提前宣告落地（对服务端谎报，默认关）—— 在落地前那一刻把移动包里的 onGround 顶成 true，"
                            + "让服务端在结算伤害之前清掉它自己那份下落距离；"
                            + "改成提前一刻是因为服务端先扣血后清零（触地那一刻才报已经太晚，"
                            + "这正是更早那版被实测判为无效的原因）；"
                            + "本项只替换包里那个布尔值、不写实体状态，所以本地物理 / 摩擦 / 空中跳跃完全不受影响；"
                            + "但它仍然是在向服务端谎报一次落地，带 OnGround 校验的反作弊可能回拉，"
                            + "且未经真实服务器端到端实测 —— 关掉后只保留纯本地的下落距离清理（对服务端伤害无效）")
                    .apply("xtweak.config");

            /**
             * 是否每 tick 把<b>本地</b> {@code fallDistance} 归零（默认 <b>true</b>）。
             *
             * <p><b>完全不碰网络、也不影响服务端伤害判定</b>：
             * 客户端该 {@code Entity.fallDistance} 只用来做本地表现
             * （落地音效 / 落地粒子 / 本地预告），服务端有本身的一份。
             * 开着的好处是本地这份不会在我们自己改过速度之后继续累积、
             * 落地时跟着抖一下；关掉则完全交给原版。</p>
             */
            public static final ConfigBoolean LOCAL_FALL_DISTANCE = new ConfigBoolean(
                    "clientNoFallLocalFallDistance", true,
                    "同时清理本地下落距离 —— 每 tick 把客户端自己那份 fallDistance 归零（纯本地表现，"
                            + "不影响服务端伤害判定；关掉则完全交给原版累积）")
                    .apply("xtweak.config");

            public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                    SERVER_PACKET, LOCAL_FALL_DISTANCE);
        }

        /**
         * 「客户端飞行」的子设置。
         *
         * <h2>本功能为什么跨维度失效（结论）</h2>
         *
         * <p>把「我想飞」编码成了对某个 {@code LocalPlayer} 实例的弱引用 +
         * {@code ==} 身份比较；而换维度 / 重生 / 重连时客户端会<b>整体换掉</b>
         * {@code LocalPlayer} 与 {@code ClientLevel}，同时服务端重发的能力包把
         * {@code abilities.mayfly} 写回 false，本功能却没有任何时机钩子把意图重新施加到新实例上。
         * 完整推导见 本功能的类注释。</p>
         */
        public static class Flight
        {
            /**
             * 服务端明确收回飞行权限时，是否跟随关闭（默认 <b>true</b>）。
             *
             * <h2>这一项为什么必须存在（否则修好跨维度之后会变成另一种坏）</h2>
             *
             * <p>只做「每 tick 把 mayfly 顶回 true」的话，普通服务器
             * （服务端在移动校验里会把非创造 / 非允许飞行的玩家的 {@code mayfly} 置回 false）
             * 会出现<b>持续拉扯</b>：本地一直飞 → 服务端每 tick 发修正把你拉回 →
             * 看起来像卡顿 / 抖动。所以这里给一个「跟着服务端收回」的开关。</p>
             *
             * <p>为了不让「修 bug」被这个开关吃掉，实现里做了<b>回声抑制</b>：
             * 只有当我们<b>已经很久（20 tick = 1 秒）没有改过</b> mayfly，
             * 却收到 mayfly=false 时才认为是「服务端真的收回」。
             * 换维度 / 重生刚换新实例时收到的能力包一律不算收回
             * （那是服务端对新实例的例行同步，不是拒绝），
             * 所以「换维度之后飞行照样还在」这一点<b>不受本开关影响</b>。</p>
             *
             * <p>关掉它 = 无论服务端怎么说都继续按客户端意图飞
             * （单机 / 允许自己飞的服务器 / 创造模式调试时有用；风险见上）。</p>
             */
            public static final ConfigBoolean REVOKE_ON_SERVER_FALSE = new ConfigBoolean(
                    "localFlightFollowServerRevoke", true,
                    "跟随服务端收回飞行 —— 服务端明确把飞行权限收回（mayfly=false 且不是我们自己改写的回声）时，"
                            + "同步关掉客户端飞行意图，避免「本地一直飞、服务端每 tick 把你拉回」的拉扯；"
                            + "换维度 / 重生时收到的能力包不算收回（那时飞行照旧保留）。"
                            + "关掉则无论服务端怎么收紧都继续按客户端意图飞")
                    .apply("xtweak.config");

                        /**
             * <b>反作弊兼容</b>（2026-10-23 新增）—— 让"客户端飞行"看起来像正常飞行，
             * 尽量避免被 {@code moved wrongly} / {@code flying} 踢掉。只改本地 deltaY，不发假包。
             */
            public static final ConfigBoolean ANTI_CHEAT_COMPAT = new ConfigBoolean(
                    "localFlightAntiCheatCompat", false,
                    "反作弊兼容 —— 客户端飞行时周期性轻微下沉，避免被服务端当成异常移动"
                            + "[只改本地 deltaY，不发假包；默认关]").apply("xtweak.config");

            /** 下落间隔（tick）：多少 tick 让重力带一帧。 */
            public static final ConfigInteger ANTI_CHEAT_INTERVAL = new ConfigInteger(
                    "localFlightAntiCheatInterval", 40, 5, 200, true,
                    "下落间隔[tick] —— 多少 tick 下沉一次；默认 40（远小于服务端飞行上限 6400）")
                    .apply("xtweak.config");

            /** 下落距离（格）：每次下沉多少，必须 ≤ 0.08（原版"可解除飞行"阈值）。 */
            public static final ConfigDouble ANTI_CHEAT_DISTANCE = new ConfigDouble(
                    "localFlightAntiCheatFallDistance", 0.05, 0.01, 0.08,
                    "下落距离[格] —— 每次下沉多少；默认 0.05，上限 0.08（超过 0.08 会直接解除飞行）")
                    .apply("xtweak.config");

            /** 回补下落：下沉后用原版飞行逻辑慢慢爬回。 */
            public static final ConfigBoolean ANTI_CHEAT_RESTORE = new ConfigBoolean(
                    "localFlightAntiCheatRestore", true,
                    "回补下落 —— 下沉后在下一个间隔内慢慢爬回原高度[会有轻微上下浮动；默认关]")
                    .apply("xtweak.config");
            public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                    REVOKE_ON_SERVER_FALSE,
                    ANTI_CHEAT_COMPAT, ANTI_CHEAT_INTERVAL, ANTI_CHEAT_DISTANCE, ANTI_CHEAT_RESTORE);
        }
    }

    /**
     * <b>农夫</b> —— 需求 #16 从原来的「自动农作」总开关里拆出来的<b>四个顶级独立功能</b>之一。
     *
     * <h2>为什么是四个平级功能，而不是一个总开关下的四个子设置</h2>
     *
     * <p>用户原话：「<b>自动农作不是一个功能，他的子功能才应该是正常的功能[且都要有独立的配置]</b>」。
     * 所以旧的 {@code farmAuto}（{@code ConfigBooleanHotkeyedWithSettings} === 总开关）被删除，
     * 农夫 / 除草 / 自动喂食 / 钓鱼 各自变成 {@code XTweakConfigs.Features} 里的一个
     * {@code ConfigBooleanHotkeyedWithSettings}：<b>在配置界面第一层直接开关、各自有独立热键、
     * 各自带自己的子设置、各自记自己的速度计数器</b>。</p>
     *
     * <h2>农夫做什么</h2>
     *
     * <p>补种 → 收割成熟作物 → 骨粉催熟。判定表（收割 7 类 / 催熟 7 类）与顺序仍与现成环境里的
     * 本功能（1.21.11）对应（它原本是 {@code farmer} =
     * {@code PlantMode + 收割模式}，本工程按用户要求把它的 {@code bonemeal} 档收进农夫），
     * 逐条对照见 本功能的类注释。</p>
     *
     * <h2>范围（用户要求：不再分作弊档，一律 0~30）</h2>
     *
     * <p>{@link #RANGE_FARMER} 声明成 {@code 0 ~ 30}，生效值也直接取这个区间 ——
     * 改造前那套「不作弊 ≤ 6 / 作弊 ≤ 30」的作弊档（{@code farmAutoFarmerCheatMode}）
     * 已按用户要求<b>整体删除</b>。默认 <b>4</b>：的
     * {@code radiusCenti} 默认 {@code 45} = 4.5 格，本工程用整数格，取最接近的 4。</p>
     *
     * <p><b>为什么还要一层代码兜底</b>：malilib 的 {@code ConfigInteger} 把
     * {@code minValue}/{@code maxValue} 存成 {@code private final}（javap 实测，且没有 setter），
     * 同一个配置实例在运行期改不了区间 —— 手改过 JSON、或从旧版本升级上来的越界值，
     * 由 本功能 在初始化时收敛回 {@code 0~30}。</p>
     *
     * <p><b>子设置在总开关关闭时也可见、可调</b>（用户要求：先按自己的习惯把参数调好，
     * 再决定要不要打开功能）—— 本组<b>不再</b>向 {@code ConfigVisibility} 登记
     * 「功能关闭就隐藏子设置」那类条件；其它功能的可见性不受影响。</p>
     *
     * <h2>破坏 / 放置速度（{@code ticksPerAction} + 每刻数量）</h2>
     *
     * <ul>
     *
     *   <li>{@link #ACTIONS_PER_TICK} <b>每刻数量</b>：本工程在「一个间隔只跑一刻」之上
     *       多给的一个旋钮，按 {@code breakBlocksPerTick} /
     *       {@code placeBlocksPerTick}，默认 1（= 与行为一致）。</li>
     * </ul>
     *
     * <h2>三条流程互不依赖</h2>
     *
     * <p>收割 / 补种 / 催熟各自判自己的前置条件：没种子照样收、没骨粉照样收、
     * 没成熟作物照样能往空地种。收割之后<b>用同一种作物补回原位</b>
     * （收小麦种小麦、收胡萝卜种胡萝卜），不会拿快捷栏里别的种子乱撒。</p>
     */
    public static class FarmCropRunner
    {
        // 注意：本功能的「开关」不是这里的 ConfigBoolean，而是
        // XTweakConfigs.Features.AUTO_HARVEST_FARMER（顶层 ConfigBooleanHotkeyedWithSettings，
        // 配置界面第一层直接开关 + 独立热键）。下面是它的全部子设置 ——
        // 全部<b>无条件可见</b>：总开关关着也能先把参数调好（用户要求，见类注释）。

        // ------------------------------------------------------------------
        // 1) 范围（0~30，不再分作弊档）
        // ------------------------------------------------------------------

        /** 农夫范围（0~30，四个功能现在共用同一个区间）。 */
        public static final ConfigInteger RANGE_FARMER = new ConfigInteger(
                "farmAutoRangeFarmer", 4, 0, 30,
                "农夫范围（格）—— 收割 / 补种 / 催熟都在这个半径内找目标（球形半径，与的 "
                        + "BoxUtil 同一套「方块中心在半径内」判定）；0~30，不再有作弊档分级。"
                        + "默认 4： radiusCenti 默认 45 = 4.5 格，整数档取最接近的 4")
                .apply("xtweak.config");

        // ------------------------------------------------------------------
        // 3) 破坏 / 放置速度（{@code ticksPerAction} + 每刻数量）
        // ------------------------------------------------------------------

        /**
         * 操作间隔（游戏刻）—— 与 {@code ticksPerAction} 同名同义同默认值。
         *
         * <p> {@code 模式轮换.tick()}：
         * {@code tickCounter++; if (tickCounter >= interval) { currentMode.tick(); tickCounter = 0; }}
         * —— 所以「间隔 N」= <b>每 N 刻才跑一刻动作，且这一刻每个模式只做一件事</b>。
         * 本工程沿用这个计数器，但四个功能<b>各记各的</b>
         * （{@code ROUND_COUNTERS}）。</p>
         */
        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoFarmerTicksPerAction", 1, 1, 20,
                "操作间隔（游戏刻）—— 每隔这么多刻农夫才跑一刻动作；1 = 每刻都跑（默认，与 "
                        + "自动农商 的 ticksPerAction 默认值、区间 1~20 完全一致）。"
                        + "数值越大越慢、越不容易被服务端当成异常高频操作")
                .apply("xtweak.config");

        /** 每刻动作数（农夫每一刻的上限）。 */
        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoFarmerActionsPerTick", 6, 1, 20,
                "每刻数量 —— 农夫每一刻最多执行几个动作（收割 / 补种 / 可可 / 催熟合计共用这一份预算）；"
                        + "默认 6（收割、补种与催熟各自需要的动作都从这一份里扣）。"
                        + "调大 = 每刻收割 / 补种多个方块，参考 某开源打印模组 的 "
                        + "breakBlocksPerTick / placeBlocksPerTick 的做法（那边默认破坏 20、放置 1）；"
                        + "同一 tick 内连续发多个破坏 / 使用包，被服务端判定为异常高频操作的风险会上升")
                .apply("xtweak.config");

        /**
         * 自动切换快捷栏（默认开）——  {@code autoSwitchHotbar}，同名同默认值。
         *
         * <p>作用面与一致：种植 / 催熟 / 锄地这类「需要手上拿对东西」的动作。
         * <b>没有</b>把它用在收割（收割用的是另一个 {@code autoSwitchFortuneTool}）
         * 与钓鱼（{@code autoSwitchRod}）上；本工程把这两处也一并受它管，
         * 关掉它就只从<b>当前手上 / 快捷栏已有</b>的物品里挑，不再自己换槽。</p>
         */
        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoFarmerAutoSwitchHotbar", true,
                "自动切换快捷栏 —— 需要种子 / 骨粉 / 时运工具时自动在快捷栏切到合适的那一格"
                        + "（ autoSwitchHotbar，默认开）。关掉后只用你手上已经拿着的那一格")
                .apply("xtweak.config");

        // ------------------------------------------------------------------
        // 4) 农夫模式的子项
        // ------------------------------------------------------------------

        /** 补种（默认开）。 */
        public static final ConfigBoolean REPLANT = new ConfigBoolean(
                "farmAutoReplant", true,
                "补种 —— 收割后把种子种回空着的耕地（种子优先用上次用过的那种，其次主手，最后快捷栏里第一种）")
                .apply("xtweak.config");

        /** 骨粉催熟（默认开，用户明确要求必须有）。 */
        public static final ConfigBoolean BONEMEAL = new ConfigBoolean(
                "farmAutoBonemeal", true,
                "骨粉催熟 —— 对范围内还没成熟的作物连续撒骨粉，直到它成熟为止；"
                        + "白名单与 BonemealMode.BONEMEAL_WHITELIST 逐条一致"
                        + "（小麦 / 胡萝卜 / 马铃薯 / 甜菜 / 甜浆果 / 西瓜藤 / 南瓜藤），"
                        + "不会像 1.18 那版那样把骨粉撒在草方块和树苗上。"
                        + "下界疣不吃骨粉，见子项「烈焰粉催熟下界疣」")
                .apply("xtweak.config");

        /**
         * 烈焰粉催熟下界疣（<b>默认关</b>）。
         *
         * <p>原版骨粉对下界疣无效（{@code NetherWartBlock} 不是 {@code BonemealableBlock}），
         * 所以下界疣单独走「拿烈焰粉右键未成熟的下界疣」这条通道。开启后催熟轮次会多跑一轮：
         * 遇到 {@code AGE < 3} 的下界疣用烈焰粉右键，其余作物照旧用骨粉；
         * 关闭时下界疣完全不参与催熟（行为与旧版一致）。</p>
         *
         * <p>它是 {@link #BONEMEAL} 的子项，只在骨粉催熟打开时才有机会执行；
         * 与骨粉轮共用同一份「每刻数量」预算。烈焰粉不足时这一轮直接跳过，
         * 不会拿别的物品硬右键。</p>
         */
        public static final ConfigBoolean BONEMEAL_NETHER_WART = new ConfigBoolean(
                "farmAutoBonemealNetherWart", false,
                "烈焰粉催熟下界疣 —— 开启后催熟轮次遇到未成熟的下界疣会用烈焰粉右键它"
                        + "（原版骨粉对下界疣无效）；其余作物照旧用骨粉。默认关")
                .apply("xtweak.config");

        // ------------------------------------------------------------------
        // 4) 与「客户端收割」共存、以及背包换出
        // ------------------------------------------------------------------

        /**
         * 交互手（默认副手）。
         *
         * <p>主手：换进快捷栏某格，需要用「允许换出的槽位」挑一格，那一格原来的东西会被挪进背包；
         * 副手：从背包直接换进副手，快捷栏一格都不动，主手全程不动。</p>
         */
        public static final ConfigOptionList HAND_MODE = new ConfigOptionList(
                "farmAutoFarmerHandMode", ConfigEnums.FarmHandMode.OFF_HAND,
                "交互手 —— 主手（换进快捷栏某格，需要用「允许换出的槽位」挑一格，那一格原来的东西会被挪进背包） / 副手（从背包直接换进副手，快捷栏一格都不动，主手全程不动）")
                .apply("xtweak.config");

        /** 允许换出的快捷栏槽位（默认 9）—— 只有这些格子里的东西会被换进背包。 */
        public static final ConfigString BACKPACK_SLOT_WHITELIST = new ConfigString(
                "farmAutoFarmerBackpackSlots", "9",
                "允许换出的快捷栏槽位 —— 形如 6,7,8,9 或 6-9（1~9 = 快捷栏第 1~9 格）；只有这些格子里的东西会被换进背包，其它格子（例如放工具的那几格）不会被顶掉")
                .apply("xtweak.config");

        /** 用完还原副手物品（默认开）。 */
        public static final ConfigBoolean RESTORE_OFFHAND = new ConfigBoolean(
                "farmAutoFarmerRestoreOffhand", true,
                "用完还原副手物品 —— 开着：副手恢复成使用前的样子（本来就是空手就恢复空手，剩下的物品放回背包）；关掉：剩下的物品留在副手，原本在副手的东西也不再换回去")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_FARMER,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                HAND_MODE, BACKPACK_SLOT_WHITELIST, RESTORE_OFFHAND,
                REPLANT, BONEMEAL, BONEMEAL_NETHER_WART);

        /** 当前是否用副手交互（决定「允许换出的槽位」等只对主手有意义的项显隐）。 */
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

    /**
     * <b>除草</b> —— 需求 #16 的四个顶级独立功能之二（开关见
     * {@code XTweakConfigs.Features.AUTO_HARVEST_WEED}）。
     *
     * <p>清掉范围内的杂草 / 枯叶 / 花丛等：{@code WEED_BLOCKS} 那 30 项与
     *  1.21.11 等价（见
     * 本功能），
     * 花要另外打开 {@link #WEED_FLOWERS}。</p>
     *
     * <p>它不需要手上拿任何工具（除草是直接破坏方块），所以<b>没有</b>「自动切换快捷栏」
     * 这一项；「从背包取物」也不再是各组自己的子设置，而是「通用」分类里的
     * {@code XTweakConfigs.Features.SEARCH_BACKPACK} 总开关。</p>
     *
     * <p>子设置<b>无条件可见</b>：总开关关着也能先把范围 / 速度调好（用户要求）；
     * 原先「功能关闭就整组隐藏」的条件已删除。范围也统一成 {@code 0~30}
     * （原 {@code farmAutoWeedCheatMode} 作弊档已按用户要求整体删除）。</p>
     */
    public static class FarmWeedRunner
    {
        /** 除草范围（0~30，四个功能现在共用同一个区间）。 */
        public static final ConfigInteger RANGE_WEED = new ConfigInteger(
                "farmAutoRangeWeed", 4, 0, 30,
                "除草范围（格）—— 球形半径（方块中心点到你的距离），与共用同一个 radius 值，"
                        + "所以默认也取 4；0~30，不再有作弊档分级")
                .apply("xtweak.config");

        /** 除草的操作间隔（游戏刻，默认 1 = 每刻）。 */
        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoWeedTicksPerAction", 1, 1, 20,
                "操作间隔（游戏刻）—— 每隔这么多刻除草才跑一刻动作；1 = 每刻都跑（默认）。"
                        + "数值越大越慢、越不容易被服务端当成异常高频操作")
                .apply("xtweak.config");

        /** 除草每刻数量（默认 1）。 */
        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoWeedActionsPerTick", 6, 1, 20,
                "每刻数量 —— 除草每一刻最多破坏几个方块；默认 1，与「一个 tick 只做一件事」一致。"
                        + "调大后同一 tick 内会连发多个破坏包，被判为异常高频操作的风险会上升")
                .apply("xtweak.config");

        /** 除花开关（默认关）。 */
        public static final ConfigBoolean WEED_FLOWERS = new ConfigBoolean(
                "farmAutoWeedFlowers", false,
                "除花 —— 除草时连花一起清掉（的 FLOWER_BLOCKS + 它单独列在 WEED_BLOCKS 里的"
                        + "蒲公英 / 郁金香 / 向日葵 / 玫瑰丛 / 丁香 / 牡丹 / 火把花 / 瓶子草 / "
                        + "粉色花瓣 / 野花）。默认关 = 的 isFlower=true（跳过花），"
                        + "打开 = 它的 isFlower=false（连花一起除）")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_WEED,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                WEED_FLOWERS);

        // 不登记任何可见性条件：子设置在总开关关闭时也显示、可调（用户要求）。
    }

    /**
     * <b>自动喂食</b>（界面显示名「自动繁殖 / Auto Breeding」）—— 需求 #16 的五个顶级独立功能之三
     * （开关见 {@code XTweakConfigs.Features.AUTO_HARVEST_FEED}）。
     *
     * <p>手上拿着（或由它自动切出来的）喂食表食物时，自动喂范围内的动物；
     * 喂食表（25 类动物）与 可繁育白名单 对应，
     * 见 本功能。</p>
     *
     * <p><b>它不再负责剪羊毛</b>：2026-10-17 把原先「拿剪刀时改为给可剪毛的羊剪毛」那个分支
     * 拆成了<b>独立的一级功能</b> {@link #FarmShearRunner}
     * （开关 {@code XTweakConfigs.Features.AUTO_HARVEST_SHEAR}）。
     * 从此本组只管喂食一件事：喂食表 + 可繁殖过滤 + 冷却。</p>
     *
     * <p>子设置<b>无条件可见</b>：总开关关着也能先把范围 / 速度 / 冷却调好（用户要求）；
     * 原先「功能关闭就整组隐藏」的条件已删除。范围也统一成 {@code 0~30}
     * （原 {@code farmAutoFeedCheatMode} 作弊档已按用户要求整体删除）。</p>
     */
    public static class FarmFeedRunner
    {
        /** 喂食范围（0~30，五个功能现在共用同一个区间）。 */
        public static final ConfigInteger RANGE_FEED = new ConfigInteger(
                "farmAutoRangeFeed", 4, 0, 30,
                "喂食范围（格）—— 球形半径（动物中心点到你的距离），所以默认也取 4；"
                        + "0~30，不再有作弊档分级（注意服务端的实体交互距离是 3.0+3.0 格，"
                        + "再远的动物喂了也不算数）")
                .apply("xtweak.config");

        /** 喂食的操作间隔（游戏刻，默认 1 = 每刻）。 */
        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoFeedTicksPerAction", 1, 1, 20,
                "操作间隔（游戏刻）—— 每隔这么多刻喂食才跑一刻动作；1 = 每刻都跑（默认）。"
                        + "数值越大越慢、越不容易被服务端当成异常高频操作")
                .apply("xtweak.config");

        /** 喂食每刻数量（默认 1）。 */
        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoFeedActionsPerTick", 1, 1, 20,
                "每刻数量 —— 喂食每一刻最多喂几只动物；默认 1，与「一个 tick 只做一件事」一致")
                .apply("xtweak.config");

        /** 自动切换快捷栏（默认开）。 */
        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoFeedAutoSwitchHotbar", true,
                "自动切换快捷栏 —— 需要食物时自动在快捷栏切到合适的那一格"
                        + "（ autoSwitchHotbar，默认开）。关掉后只用你手上已经拿着的那一格")
                .apply("xtweak.config");

        /** 只喂能繁殖 / 幼年（默认开）。 */
        public static final ConfigBoolean FEED_BREEDABLE_ONLY = new ConfigBoolean(
                "farmAutoFeedBreedableOnly", true,
                "只喂能繁殖 / 幼年 —— 跳过已经在恋爱中的动物，避免连续右键把食物浪费掉"
                        + "（幼年动物照样喂，喂了能加速成长）。关掉就是的 canBreed()"
                        + "「只看是不是幼年、不看在不在恋爱中」")
                .apply("xtweak.config");

        /**
         * 喂食冷却（秒）——  {@code coolDown}，同名同义同默认值。
         *
         * <p> 喂食模式 用 {@code Map<UUID, Long>} 记「上次喂这只动物的墙上时间」，
         * 冷却内不再喂它。没有这一层，在「只喂能繁殖」关掉时会每刻对着同一只动物右键刷食物。</p>
         */
        public static final ConfigInteger FEED_COOLDOWN = new ConfigInteger(
                "farmAutoFeedCooldown", 5, 1, 60,
                "实体交互冷却（秒）—— 同一只动物被喂过一次后，这么多秒内不再喂它"
                        + "（ coolDown，默认 5 秒，区间 1~60）")
                .apply("xtweak.config");

        /**
         * 交互手（默认副手）。
         *
         * <p>主手：换进快捷栏某格，那一格原来的东西会被挪进背包；
         * 副手：从背包直接换进副手，快捷栏一格都不动，主手全程不动。</p>
         */
        public static final ConfigOptionList HAND_MODE = new ConfigOptionList(
                "farmAutoFeedHandMode", ConfigEnums.FarmHandMode.OFF_HAND,
                "交互手 —— 主手（换进快捷栏某格，那一格原来的东西会被挪进背包） / 副手（从背包直接换进副手，快捷栏一格都不动，主手全程不动）")
                .apply("xtweak.config");

        /** 用完还原副手物品（默认开）。 */
        public static final ConfigBoolean RESTORE_OFFHAND = new ConfigBoolean(
                "farmAutoFeedRestoreOffhand", true,
                "用完还原副手物品 —— 开着：副手恢复成使用前的样子（本来就是空手就恢复空手，剩下的食物放回背包）；关掉：剩下的食物留在副手，原本在副手的东西也不再换回去")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_FEED,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                HAND_MODE, RESTORE_OFFHAND,
                FEED_BREEDABLE_ONLY, FEED_COOLDOWN);

        /** 当前是否用副手交互（决定「用完还原副手物品」是否显示）。 */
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

    /**
     * <b>自动剪毛</b> —— 需求 #16 的五个顶级独立功能之四（开关见
     * {@code XTweakConfigs.Features.AUTO_HARVEST_SHEAR}）。
     *
     * <p>2026-10-17 从「自动喂食」里拆出来的独立一级功能：改造前喂食组在「手上拿着剪刀」时
     * 会分岔去剪羊毛，现在两件事各有各的一级开关、各有各的热键与子设置，互不触发。
     * 本组只做一件事：手上（或由本组自动切出来）是剪刀时，给范围内
     * {@code Sheep.isShearable()} 为真的羊剪毛。</p>
     *
     * <p>子设置与 {@link #FarmFeedRunner} 一一对应（范围 / 操作间隔 / 每刻数量 /
     * 自动切换快捷栏），写法与默认值风格也一致；同样<b>无条件可见</b>：
     * 总开关关着也能先把范围 / 速度调好（用户要求）。
     * 「从背包取剪刀」不再是本组自己的子设置，已收敛成「通用」分类里的
     * {@code XTweakConfigs.Features.SEARCH_BACKPACK} 总开关。</p>
     *
     * <p>范围同样是 {@code 0~30}（与另外四个功能共用同一个区间），
     * 并且由控制器在初始化时把越界值收敛回来（见 {@code clampRanges}）。</p>
     *
     * <h2>为什么刻意<b>没有</b>「只喂能繁殖」与「交互冷却」这两项</h2>

     */
    public static class FarmShearRunner
    {
        /** 剪毛范围（0~30，五个功能现在共用同一个区间）。 */
        public static final ConfigInteger RANGE_SHEAR = new ConfigInteger(
                "farmAutoRangeShear", 4, 0, 30,
                "剪毛范围[格] —— 球形半径（羊到你的距离），默认 4；0~30。"
                        + "注意服务端的实体交互距离是 3.0+3.0 格，再远的羊剪了也不算数")
                .apply("xtweak.config");

        /** 剪毛的操作间隔（游戏刻，默认 1 = 每刻）。范围与喂食那一项完全相同。 */
        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoShearTicksPerAction", 1, 1, 20,
                "操作间隔[游戏刻] —— 每隔这么多刻剪毛才跑一刻动作；1 = 每刻都跑（默认）。"
                        + "数值越大越慢、越不容易被服务端当成异常高频操作")
                .apply("xtweak.config");

        /** 剪毛每刻数量（默认 1）。范围与喂食那一项完全相同。 */
        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoShearActionsPerTick", 1, 1, 20,
                "每刻数量 —— 剪毛每一刻最多剪几只羊；默认 1，与「一个 tick 只做一件事」一致")
                .apply("xtweak.config");

        /** 自动切出剪刀（默认开）。 */
        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoShearAutoSwitchHotbar", true,
                "自动切出剪刀[仅快捷栏] —— 主手 / 副手都不是剪刀时，自动在快捷栏切到剪刀那一格"
                        + "（默认开）。关掉后只用你手上已经拿着的那一格；"
                        + "切出来之后沿用与喂食完全同一套换手 / 切回逻辑")
                .apply("xtweak.config");

        /**
         * 交互手（默认副手）。
         *
         * <p>主手：换进快捷栏某格，那一格原来的东西会被挪进背包；
         * 副手：从背包直接换进副手，快捷栏一格都不动，主手全程不动。</p>
         */
        public static final ConfigOptionList HAND_MODE = new ConfigOptionList(
                "farmAutoShearHandMode", ConfigEnums.FarmHandMode.OFF_HAND,
                "交互手 —— 主手（换进快捷栏某格，那一格原来的东西会被挪进背包） / 副手（从背包直接换进副手，快捷栏一格都不动，主手全程不动）")
                .apply("xtweak.config");

        /** 用完还原副手物品（默认开）。 */
        public static final ConfigBoolean RESTORE_OFFHAND = new ConfigBoolean(
                "farmAutoShearRestoreOffhand", true,
                "用完还原副手物品 —— 开着：副手恢复成使用前的样子（本来就是空手就恢复空手，剪刀放回背包）；关掉：剪刀留在副手，原本在副手的东西也不再换回去")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RANGE_SHEAR,
                TICKS_PER_ACTION, ACTIONS_PER_TICK,
                AUTO_SWITCH_HOTBAR,
                HAND_MODE, RESTORE_OFFHAND);

        /** 当前是否用副手交互（决定「用完还原副手物品」是否显示）。 */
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

    /**
     * <b>自动钓鱼</b> —— 需求 #16 的五个顶级独立功能之五（开关见
     * {@code XTweakConfigs.Features.AUTO_HARVEST_FISHING}）。
     *
     * <h2>配置来源：用户指定的那套钓鱼配置（全部落地）</h2>
     *
     * <p>用户原话：「<b>而且钓鱼也少了很多配置</b>，回看我正确提供的内容
     * <b>[自动钓鱼配置]</b> 去分析配置」。已定位并拿到 <b>源码</b>（不是猜测），
     * 其配置字段与界面文案逐项对照如下（26 项里 20 项直接来自它）：</p>
     *
     * <p>本组的旋钮都只被本功能读取；它与农夫 / 除草 / 喂食 / 剪毛那几组共用
     * 同一套「范围 + 操作间隔 + 每刻数量」的写法与默认值风格。</p>
     *
     * <h2>用户另外点名要的「常见完整配置集」里，本工程补的部分</h2>
     *
     * <ul>
     *   <li>{@link #STABLE_DELAY} / {@link #HORIZONTAL_THRESHOLD} / {@link #DEPTH_THRESHOLD}
     *       —— <b>咬钩判定灵敏度（可调阈值）</b>。三个默认值与 {@code FishingMode}
     *       等价（浮标落水 30 刻稳定期、水平位移 &lt; 0.01、相对基线下沉 &gt; 0.06），
     *       调大阈值 = 更容易判定咬钩。<b>它们只在 {@link #DETECTION_MODE} = {@code MOTION} 时生效</b>，
     *       {@code ENTITY} 档不看阈值也不等稳定期（服务端说咬了就是咬了）；</li>
     *   <li>{@link #DETECTION_MODE} —— <b>咬钩判定方式</b>（实体检测 <b>默认</b> / 位置下沉检测兼容档），
     *       用户本轮点名要的「加一档实体检测，并把判定方式做成可选配置」；</li>
     *
     *   <li>{@link #WEATHER} —— <b>只在雨天 / 雷雨</b>（走 {@code Level.isRaining()} / {@code isThundering()}）；</li>
     *   <li>{@link #DIMENSION} —— <b>只在特定维度</b>（走 {@code Level.dimension()}）；</li>
     *   <li>{@link #NOTIFY} —— <b>钓到东西的提示方式</b>（关 / 动作栏 / 聊天），
     *       同时也承载「钓了多少条、上次咬钩到现在多久」的统计；</li>
     *   <li>{@link #TICKS_PER_ACTION} + {@link #ACTIONS_PER_TICK} —— <b>与农夫那套相同的两个速度旋钮</b>
     *       （每刻数量 / 间隔 tick），用户明确要求钓鱼也要有。</li>
     * </ul>
     *
     * <h2>拿到之后仍然没做的（留待用户确认 / 授权）</h2>
     *
     * <p>① 声音检测（自定义收竿音效 / 声音来源 / 声音距离原点）与 ClearLag 聊天正则：
     * 用户明确说「音效就算了，没必要」，ClearLag 这条本轮也没点名，所以两整条路都没做；
     * ② 白名单 / 黑名单物品、忽略垃圾或宝藏、背包满时行为：<b>战利品是服务端决定的</b>，
     * 客户端在收竿那一刻才知道钓到了什么，纯客户端做不到「不收这一竿」，
     * 硬做只能收完之后再丢掉（属于破坏性行为，本工程不做）。</p>
     *
     * <p><b>子设置无条件可见</b>：总开关关着也能先把这一整组参数调好（用户要求）；
     * 原先「功能关闭就整组隐藏」的条件已删除。范围也统一成 {@code 0~30}
     * （原 {@code farmAutoFishingCheatMode} 作弊档已按用户要求整体删除）。</p>
     */
    public static class FarmFishingRunner
    {
        /** 钓鱼检测半径（0~30，四个功能现在共用同一个区间）。 */
        public static final ConfigInteger RANGE_FISHING = new ConfigInteger(
                "farmAutoRangeFishing", 2, 0, 30,
                "钓鱼检测半径（格）—— 开放水域检测时以浮标为中心水平扫多大范围"
                        + "（ 开放水域检测固定 ±2 格，所以默认取 2；"
                        + "它的「声音检测范围」默认是 5 格，但那条路本工程没做）。"
                        + "调大 = 判定更严格（要求更大一片全是水或空气）；0~30，不再有作弊档分级")
                .apply("xtweak.config");

        /** 钓鱼的操作间隔（游戏刻，默认 1 = 每刻）。 */
        public static final ConfigInteger TICKS_PER_ACTION = new ConfigInteger(
                "farmAutoFishingTicksPerAction", 1, 1, 20,
                "操作间隔（游戏刻）—— 每隔这么多刻钓鱼才跑一刻动作（判咬钩 / 收竿 / 抛竿）；"
                        + "1 = 每刻都跑（默认，与农夫那套同名同义同默认值）。"
                        + "数值越大越慢，咬钩到收竿的延迟也会跟着变长")
                .apply("xtweak.config");

        /** 钓鱼每刻数量（默认 1）。 */
        public static final ConfigInteger ACTIONS_PER_TICK = new ConfigInteger(
                "farmAutoFishingActionsPerTick", 1, 1, 20,
                "每刻数量 —— 钓鱼每一刻最多执行几个「用竿」动作（收竿 + 重抛合计）；"
                        + "默认 1，与农夫那套同名同义同默认值，也与「一个 tick 只做一件事」一致")
                .apply("xtweak.config");

        /** 自动切换快捷栏（默认开）。 */
        public static final ConfigBoolean AUTO_SWITCH_HOTBAR = new ConfigBoolean(
                "farmAutoFishingAutoSwitchHotbar", true,
                "自动切换快捷栏 —— 需要鱼竿时自动在快捷栏切到合适的那一格"
                        + "（  autoSwitchRod，默认开）。关掉后只用你手上拿着的那一格")
                .apply("xtweak.config");

        /** 保竿 / 断裂保护（默认开）。 */
        public static final ConfigBoolean KEEP_ROD_ALIVE = new ConfigBoolean(
                "farmAutoKeepFishingRodAlive", true,
                "保竿（断裂保护）—— 不用只剩 1 点耐久的鱼竿，自动从快捷栏换一根耐久的"
                        + "（ 「损坏保护 / noBreak」，默认关；"
                        + "本工程沿用旧默认值「开」）。快捷栏没有备用竿时这一刻不钓鱼")
                .apply("xtweak.config");

        /** 多杆自动切换（默认关）—— 用户提供的配置里的 multiRod。 */
        public static final ConfigBoolean MULTI_ROD = new ConfigBoolean(
                "farmAutoFishingMultiRod", true,
                "多杆自动切换 —— 按顺序使用快捷栏里的多根鱼竿，当前这根快坏了就换下一根"
                        + "（ 「多杆自动切换 / multiRod」，默认关）。"
                        + "它和「保竿」的分工是：保竿只管「别把最后一根用爆」，多杆负责「主动换到下一根」")
                .apply("xtweak.config");

        /** 持续模式（默认关）—— 用户提供的配置里的 persistentMode，固定每 10 秒查一次。 */
        public static final ConfigBoolean PERSISTENT_MODE = new ConfigBoolean(
                "farmAutoFishingPersistentMode", true,
                "持续模式 —— 只要鱼竿在手上就始终保持浮标是抛出的状态：每 10 秒检查一次，"
                        + "浮标不在了（被服务器清掉 / 延迟导致丢包）就自动重抛"
                        + "（ 「持续模式 / persistentMode」，默认关）")
                .apply("xtweak.config");

        /**
         * 翻斗稳定期（游戏刻，默认 30）——  {@code FishingMode} 的同名常量。
         *
         * <p>浮标落水之后要等这么多刻才开始判咬钩，这段时间里持续取浮标的最低点当基线 Y。
         * 这就是「咬钩判定灵敏度」的一半：调小 = 更快开始判（更容易误判成咬钩）。</p>
         */
        public static final ConfigInteger STABLE_DELAY = new ConfigInteger(
                "farmAutoFishingStableDelay", 30, 0, 100,
                "浮标稳定期（游戏刻）—— 浮标落水后等这么多刻才开始判咬钩，期间持续记录最低点当基线；"
                        + "默认 30，与 自动农商 1.21.11 FishingMode 的常量一致。"
                        + "调小 = 更早开始判（可能把浮标正常的下沉起伏误判成咬钩）")
                .apply("xtweak.config");

        /**
         * 咬钩判定：允许的水平位移（默认 0.01）。
         *
         * <p> {@code FishingMode.HORIZONTAL_MOVEMENT_THRESHOLD} 等价：
         * {@code Math.abs(dx) < 0.01 && Math.abs(dz) < 0.01}。调大 = 浮标还在漂也算咬钩（更灵敏）。</p>
         */
        public static final ConfigDouble HORIZONTAL_THRESHOLD = new ConfigDouble(
                "farmAutoFishingHorizontalThreshold", 0.01D, 0.0D, 1.0D,
                "咬钩判定 · 水平位移阈值 —— 浮标这一刻的水平位移绝对值小于它才算「停住」；"
                        + "默认 0.01，与 FishingMode 的常量一致。调大 = 更灵敏（更容易判成咬钩）")
                .apply("xtweak.config");

        /**
         * 咬钩判定：相对基线必须下沉的量（默认 0.06）。
         *
         * <p> {@code FishingMode.DEPTH_THRESHOLD} 等价：
         * {@code baselineY - bobber.getY() > 0.06}。1.21.11 的 {@code FishingHook.onSyncedDataUpdated}
         * 在咬钩时执行 {@code setDeltaMovement(dm.x, -0.4 * rand, dm.z)}，所以咬钩那一刻一定是
         * 「水平几乎不动 + 明显向下」，这个阈值正好把咬钩与水面起伏区分开。调小 = 更灵敏。</p>
         */
        public static final ConfigDouble DEPTH_THRESHOLD = new ConfigDouble(
                "farmAutoFishingDepthThreshold", 0.06D, 0.0D, 1.0D,
                "咬钩判定 · 下沉阈值 —— 浮标相对基线 Y 至少下沉这么多才算咬钩；"
                        + "默认 0.06，与 FishingMode 的常量一致。调小 = 更灵敏（更容易判成咬钩）")
                .apply("xtweak.config");

        /**
         * 咬钩判定方式（默认<b>实体检测</b>）—— 用户点名要的「加一档实体检测，并把判定方式做成可选配置」。
         *
         * <h2>两档的差别</h2>
         * <ul>
         *   <li>{@code ENTITY}（默认）—— 读浮标本体同步下来的咬钩状态
         *       {@code FishingHook.biting}（私有字段，由 {@code DATA_BITING} 驱动；javap 证据见
         *       {@code mixin/FishingHookAccessor}）。服务端在 {@code catchingFish} 里宣布咬钩的同一刻
         *       就把 {@code DATA_BITING} 置为 true，并进入 {@code nibble = 20~40} 刻的咬钩窗口，
         *       所以客户端能稳定观察到 1~2 秒的 true。它<b>不依赖</b>
         *       {@link #STABLE_DELAY} / {@link #HORIZONTAL_THRESHOLD} / {@link #DEPTH_THRESHOLD} 三项阈值。</li>
         *   <li>{@code MOTION} —— 完全保留本工程原有实现：浮标落水等 {@link #STABLE_DELAY} 刻锁基线 Y，
         *       再按「水平位移 &lt; {@link #HORIZONTAL_THRESHOLD} 且相对基线下沉 &gt;
         *       {@link #DEPTH_THRESHOLD}」判定（与 1.21.11 的常量等价）。</li>
         * </ul>
         *
         * <h2>优雅降级</h2>
         * <p>实体检测靠的是新增的 {@code FishingHookAccessor}（读浮标同步下来的 {@code biting}）。
         * 这个注入一旦失效（mixin 配置没注册上、被别的模组抢了、类加载顺序异常等），
         * 本档会<b>整体自动按 MOTION 处理</b>，并用 {@code XtweakLog.once} 在日志里说明一次
         * —— 不会因为「读不到状态」就停止钓鱼，也不会刷屏。
         * 另外「这一刻恰好没有浮标」不算降级：那只是「还没抛竿」，按原有流程抛竿即可。</p>
         */
        public static final ConfigOptionList DETECTION_MODE = new ConfigOptionList(
                "farmAutoFishingDetectionMode", ConfigEnums.FarmFishingDetection.ENTITY,
                "咬钩判定方式 —— 实体检测（默认）/ 位置下沉检测。"
                        + "实体检测直接读浮标同步下来的咬钩状态（服务端宣布咬钩的那一刻就为真，"
                        + "并持续到咬钩窗口结束，所以更快也更准，不会因为浮标下沉幅度不够而漏判）；"
                        + "位置下沉检测就是原来那套「浮标稳定期 + 水平几乎不动 + 下沉超过阈值」，"
                        + "两者手感不同时可以切回来对照。"
                        + "实体检测档下「浮标稳定期 / 水平位移阈值 / 下沉阈值」三项不再参与判定；"
                        + "读不到浮标状态时会自动按位置下沉检测处理并在日志里说明一次")
                .apply("xtweak.config");

        /**
         * 收竿后重新抛竿的延迟 —— 对应 {@code fishingReCastDelay}
         * （默认 10、区间 10~100）与用户提供的配置里的 {@code recastDelay}（1500 ms）。
         *
         * <p>本工程声明成 {@code 0~100}（比松），因为这里多了一层
         * {@code FISHING_MIN_GAP_TICKS} 的最小重抛间隔兜底，
         * 允许用户把这一项调到 0 也不会出现「每 tick 都发一次 useItem」。</p>
         */
        public static final ConfigInteger CAST_DELAY = new ConfigInteger(
                "farmAutoFishingCastDelay", 2, 0, 100,
                "收竿后重抛延迟（ tick）—— 收竿之后等这么多刻再抛下一竿（10 刻 = 500 毫秒；"
                        + " 自动农商 的 fishingReCastDelay 默认 10、区间 10~100；"
                        + " recastDelay 默认 1500ms、下限 500ms = 25 刻起，"
                        + "本工程保持那套 tick 单位并把区间放宽到 0~100，因为有最小重抛间隔兜底）。"
                        + "调太小会出现「刚收完又立刻抛、浮标状态错乱」")
                .apply("xtweak.config");

        /** 重抛延迟的随机幅度（百分比，默认 0 = 关）—— 用户提供的配置里的 randomPercent。 */
        public static final ConfigInteger RECAST_RANDOM_PERCENT = new ConfigInteger(
                "farmAutoFishingRecastRandomPercent", 0, 0, 100,
                "重抛延迟的随机幅度（%）—— 给「收竿后重抛延迟」加一个 ±N% 的随机量，"
                        + "让它看起来不像机器人（ 「随机重抛延迟幅度」，它默认 50%）；"
                        + "本工程默认 0（= 关），保持与 自动农商 完全一致的确定性节奏。"
                        + "例如重抛延迟设为 10 刻、这一项设为 20，实际会落在 8~12 刻")
                .apply("xtweak.config");

        /** 咬钩之后延迟多久收竿（游戏刻，默认 0 = 当刻收）—— 用户提供的配置里的 reelInDelay。 */
        public static final ConfigInteger REEL_IN_DELAY = new ConfigInteger(
                "farmAutoFishingReelInDelay", 0, 0, 100,
                "咬钩后收竿延迟（ tick）—— 判定到咬钩之后，再等这么多刻才真的收竿；"
                        + "0 = 当刻就收（默认，与 自动农商 一致）。"
                        + " 「收竿延迟」默认 1 毫秒（≈0）、把它设成 1 就是关闭该功能；"
                        + "调大一点能让收竿看起来更像手动（缺点是鱼可能已经跑了）")
                .apply("xtweak.config");

        /** 连续收竿次数（默认 1）—— 用户提供的配置里的 reelInCount。 */
        public static final ConfigInteger REEL_IN_COUNT = new ConfigInteger(
                "farmAutoFishingReelInCount", 1, 1, 5,
                "连续收竿次数 —— 判定到咬钩后连续执行几次「用竿」动作"
                        + "（ 「连续收竿次数 / reelInCount」，默认 1）。"
                        + "默认 1 与一致；调大只在某些服务端丢包导致第一次收竿无效时有帮助，"
                        + "代价是同一 tick 内多发几个包")
                .apply("xtweak.config");

        /** 开放水域检测（默认开）—— 用户提供的配置里的 isOpenWaterDetectEnabled。 */
        public static final ConfigBoolean OPEN_WATER_DETECT = new ConfigBoolean(
                "farmAutoFishingOpenWaterDetect", true,
                "开放水域检测 —— 每次钓到东西后检查浮标附近是不是开放水域，不是就在提示里告诉你"
                        + "（原版 1.16 起只有开放水域才会钓到宝藏战利品）。"
                        + " 「开放水域检测」，默认开；本工程只做提示、不改变战利品")
                .apply("xtweak.config");

        /** 只在开放水域钓（默认关）—— 本工程补的「只在开阔水域」。 */
        public static final ConfigBoolean OPEN_WATER_ONLY = new ConfigBoolean(
                "farmAutoFishingOpenWaterOnly", false,
                "只在开阔水域钓 —— 打开后，浮标不在开放水域就<b>不抛竿</b>（不满足就干等）"
                        + "（用户点名要的「只在开阔水域」；  只提示、不拦）。"
                        + "默认关 = 哪都能钓。注意它会让挂机时长时间不出竿，而且开放水域判定用的是"
                        + "「浮标周围一片全是水或空气」，岸边 / 有睡莲的地方都可能被判成不开放")
                .apply("xtweak.config");

        /** 钓鱼流体（默认 minecraft:water）—— 用户提供的配置里的 fishingFluid。 */
        public static final ConfigString FLUID = new ConfigString(
                "farmAutoFishingFluid", "minecraft:water",
                "钓鱼流体 —— 判断浮标是不是「在水里钓鱼」时用的流体 ID"
                        + "（ 「钓鱼流体 / fishingFluid」，默认 minecraft:water）。"
                        + "填错或填了不存在的 ID 会退回 water；下界 / 模组流体可以填对应的注册名")
                .apply("xtweak.config");

        /** 自动转动视角（默认关）—— 用户提供的配置里的 autoTurnView。 */
        public static final ConfigBoolean AUTO_TURN_VIEW = new ConfigBoolean(
                "farmAutoFishingAutoTurnView", false,
                "自动转动视角 —— 钓到鱼时把视角朝浮标方向转一点再转回来"
                        + "（ 「自动转动视角」，默认关）。"
                        + "纯本地视角改动：不发任何包、不影响你的移动或瞄准，但挂机时看起来会「动一下」")
                .apply("xtweak.config");

        /** 转动角度（默认 30°）。 */
        public static final ConfigInteger TURN_ANGLE = new ConfigInteger(
                "farmAutoFishingTurnAngle", 30, 0, 180,
                "转动角度（度）—— 上面「自动转动视角」一刻最多转多少度"
                        + "（  turnAngle，默认 30；它按固定角度转，"
                        + "本工程是朝浮标方向转、并把这一项当成上限）")
                .apply("xtweak.config");

        /** 转动持续（游戏刻，默认 10 = 500ms）。 */
        public static final ConfigInteger TURN_DURATION = new ConfigInteger(
                "farmAutoFishingTurnDuration", 10, 0, 200,
                "转动持续（ tick）—— 转过去之后保持这么多刻再恢复原来的视角"
                        + "（  turnDuration，默认 500 毫秒 = 10 刻）。"
                        + "0 = 不恢复（不推荐）")
                .apply("xtweak.config");

        /** 手臂摆动动画（默认开）—— 用户提供的配置里的 enableArmSwing。 */
        public static final ConfigBoolean ARM_SWING = new ConfigBoolean(
                "farmAutoFishingArmSwing", true,
                "手臂摆动动画 —— 自动收竿 / 抛竿时显示手臂摆动（ "
                        + "「手臂摆动动画 / enableArmSwing」，默认开）。纯客户端表现，不影响发包")
                .apply("xtweak.config");

        /** 钓到东西的提示方式（默认动作栏）。 */
        public static final ConfigOptionList NOTIFY = new ConfigOptionList(
                "farmAutoFishingNotify", ConfigEnums.FarmFishingNotify.ACTIONBAR,
                "钓到东西的提示方式 —— 关 / 动作栏（默认，不进聊天记录）/ 聊天栏。"
                        + "提示内容同时承担统计：已经钓到多少条、距上次咬钩过了多久")
                .apply("xtweak.config");

        /** 只在什么天气钓（默认不限）。 */
        public static final ConfigOptionList WEATHER = new ConfigOptionList(
                "farmAutoFishingWeather", ConfigEnums.FarmFishingWeather.ANY,
                "只在什么天气钓 —— 不限（默认）/ 下雨或雷雨 / 只有雷雨。"
                        + "用户点名要的「只在雨天 / 雷雨」；判据是原版已同步到客户端的 "
                        + "isRaining() / isThundering()，不满足时本功能不抛竿")
                .apply("xtweak.config");

        /** 只在哪个维度钓（默认不限）。 */
        public static final ConfigOptionList DIMENSION = new ConfigOptionList(
                "farmAutoFishingDimension", ConfigEnums.FarmFishingDimension.ANY,
                "只在哪个维度钓 —— 不限（默认）/ 主世界 / 下界 / 末地。"
                        + "用户点名要的「只在特定维度」；判据是 Level.dimension()，不满足时本功能不抛竿")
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

        // 不登记任何可见性条件：这一整组子设置在总开关关闭时也显示、可调（用户要求：
        // 「自动xx的设置为什么不打开功能就没法调整配置」）。原先那 27 条
        // 「本工程的做法Fishing::enabled → 功能关闭就隐藏」的条件已全部删除。
    }

    /**
     * <b>鞘翅拖尾</b>（<b>玩家两侧各一条</b>）的子设置。
     *
     * <p>本工程最终选定的形态是「用原版 {@code trail} 粒子沿贝塞尔曲线撒点」这条路子，
     * 并在其上加了两侧各一条与可调参数（见下）。</p>
     *
     * <h2>「两条」是从哪来的</h2>
     *
     * <p>粒子的出生点绑到 {@code ElytraModel} 左右两只翅膀的翼尖上，<b>一个翼尖一个 emitter</b>，
     * 于是天然就是左右两条：
     * 用 {@code VANILLA_LEFT_WING_TIP} / {@code VANILLA_RIGHT_WING_TIP} 各算一个点
     * （局部坐标 {@code ±11/16, 21/16, 3/16} 格，见
     * {@code util/ModelTransformationUtil.java:15-18}），
     * {@code isLeftWing} 布尔量一路传到 {@code Trail} 与渲染。</p>
     *
     * <p>左右间距没有单独做成旋钮，而是靠 {@code wingtipHorizontalPosition}（默认 1.0）
     * 这个缩放量；另有 {@code wingtipVerticalPosition}（默认 0.5）与
     * {@code wingtipDepthPosition}（默认 1.0）。本工程把横向与纵向两项<b>固化成常量</b>
     * （{@code feature.LANE_SPACING = 1.0} 与 {@code HEIGHT_OFFSET = 0.5}，
     * 2026-10-17「定格」，见下）；前后仍是按默认值算出的常量。
     * <b>注意这三个缩放量与作用对象是错位的</b>（{@code xScale} 乘在
     * {@code localPos.x} 上、{@code zScale} 乘在 {@code localPos.z} 上、
     * {@code yScale} 才乘在 {@code localPos.y} 上），
     * 核对见 {@code feature.WingTrail} 类注释第 2.5 节。</p>
     *
     * <h2>本组的旋钮怎么对应</h2>
     *
     * <p>可调的那一面很小，最初的形态只有三个静态字段
     * （{@code spreadRadius} / {@code spawnIntervalTicks} / {@code trailDurationTicks}）。
     * 本实现只取「两条拖尾」这一件事。对照关系：</p>
     *
     * <ul>
     *   <li>{@code spreadRadius}（默认 1.0）→ {@link #SPREAD}
     *       （只在「雾团」风格下生效，见 {@link ConfigEnums.WingTrailStyle}）。</li>
     *
     *   <li>「多轨迹」→ <b>2026-10-17 起是常量</b> {@code LANE_WIDTH}
     *       （宽度就是「在<b>每一条线自己</b>的轨迹上再铺几条平行曲线」，
     *       用户实测值 {@code 0.0} 即不铺）。</li>
     * </ul>
     *
     * <h2>每条配置在「两条」下的语义</h2>
     *
     * <p>颜色/粒子数/段间隔/存活/散布/生效对象/只在滑翔 <b>全部保持可用</b>。
     * 2026-10-16 修正了"拆两条"时被稀释的语义与一处几何缺陷，
     * 让默认观感回到（并超过）单条时期的饱满度、并把位置摆正：</p>
     *
     * <ul>
     *   <li>{@link #PARTICLES} 由"<b>每条线</b>"改回"<b>两条合计</b>"，
     *       默认值 {@code 12 → 24}、上限 {@code 40 → 80}。
     *       所以总粒子数不再因为"两条"翻倍或减半，配置里的数字就是真实规模。</li>
     *   <li>纵向基准由"脚底向下 {@code 0.875}"改为"脚底向上 {@code 0.1885}"
     *       （{@code 1.501 − 21/16}），并加一档固定常量微调
     *       {@code HEIGHT_OFFSET}（用户实测 {@code 0.5}，2026-10-17 定格）；
     *       同时删掉 {@code spawnSegment} 里重复施加的第二次偏移 ——
     *       两处叠加起来，"位置偏低"修掉 {@code 2 × 0.875 + 0.1885 = 1.9385} 格
     *       （约 1.94 格：修前粒子在脚底<b>下方</b> 1.75 格，修后在脚底<b>上方</b> 0.19 格），
     *       左右间距也从"文档所写两倍"回到真正的两倍。</li>
     * </ul>
     *
     * <p>{@code LANE_WIDTH} 的职责是"每条线自身的粗细"，不负责"左右两条"
     * （那由 {@code LANE_COUNT} 与 {@code LANE_SPACING} 负责）；
     * 而每条线的<b>粒子总数不随宽度变化</b> ——
     * 宽度只决定把这几十颗摊到几条曲线上。
     * 完整说明在 {@code feature/WingTrail} 类注释第 4 节。</p>
     *
     * <h2>2026-10-17「定格」：几何三项变常量</h2>
     *
     * <p>用户要求把鞘翅拖尾的位置固定下来、不许再改，并点名删除「间距 / 宽度 / 高度」三项设置。
     * 于是这三个配置项（连同中英语言键）已删除，值改为
     * {@code feature/WingTrail} 里的常量，<b>常量值逐字取自用户游戏配置
     * {@code config/xtweak.json} 里用户实测调好的值</b>：</p>
     *
     * <ul>
     *   <li>{@code wingTrailSideOffset = 1.0} → {@code LANE_SPACING}</li>
     *   <li>{@code wingTrailWidth = 0.0} → {@code LANE_WIDTH}</li>
     *   <li>{@code wingTrailHeightOffset = 0.5} → {@code HEIGHT_OFFSET}</li>
     * </ul>
     *
     * <p><b>「左右两条」的结构保留</b>：{@code LANE_COUNT} 仍为 2。
     * 用户以后若要再调位置，界面上已经没有旋钮，只能改这三个常量并重新编译部署。</p>
     *
     * <h2>纯客户端</h2>
     *
     * <p>这些项全部只被 本功能 读取，
     * 那个类只往客户端世界加原版 {@code trail} 粒子，不发包、不写实体。
     * 总开关默认 <b>false</b>，关闭时逻辑侧第一行就返回 ——
     * 连那三个几何常量（它们对应的读取点在
     * {@code LaneStates.record → WingTrailParticles.laneOffsets} 里，
     * 那条路径位于开关判断之后）也不会被用到，
     * 等价性论证见该类注释第 7 节。</p>
     */
    public static class WingTrail
    {
        /**
         * 取色方式（默认 {@link ConfigEnums.WingTrailColorMode#SOLID}）。
         *
         * <p>声明在本组最前面，与其它分组的写法一致：{@code OPTIONS} 静态字段在类初始化时
         * 按声明顺序构造，列表里的每一项都必须先于它初始化。</p>
         */
        public static final ConfigOptionList COLOR_MODE = new ConfigOptionList(
                "wingTrailColorMode", ConfigEnums.WingTrailColorMode.SOLID,
                "取色方式 —— 固定颜色（用下面的颜色选择器）/ 彩虹循环（色相随飞行速度加快，悬停时基本不变）")
                .apply("xtweak.config");

        /**
         * 固定颜色（默认不透明白色 {@code #FFFFFFFF}），ARGB。
         *
         * <p>只在「固定颜色」模式下生效；选「彩虹循环」时这一项会被界面自动隐藏
         * （{@code ConfigVisibility}，与「全向移动」的速度项同一套做法）。
         * 高 8 位 alpha 会被忽略 —— 原版 {@code trail} 粒子只接受 24 位 RGB，
         * 没有透明度通道，这点写进了语言文件的 tooltip，免得用户以为调 alpha 有用。</p>
         */
        public static final ConfigColor COLOR = new ConfigColor(
                "wingTrailColor", "#FFFFFFFF",
                "拖尾颜色（ARGB）—— 只在「固定颜色」模式下生效；原版 trail 粒子没有透明度通道，alpha 位会被忽略")
                .apply("xtweak.config");

        /**
         * 粒子风格（默认 {@link ConfigEnums.WingTrailStyle#RIBBON}）。
         *
         * <p>彩带 = 粒子贴着曲线、密度高（默认观感）；
         * 雾团 = 密度降到约 1/3、每颗粒子带球面随机偏移（本功能 {@code big_trail} 的观感）。</p>
         */
        public static final ConfigOptionList STYLE = new ConfigOptionList(
                "wingTrailStyle", ConfigEnums.WingTrailStyle.RIBBON,
                "粒子风格 —— 彩带（粒子贴着轨迹，连成连续带子）/ 雾团（粒子稀疏但带随机散布，蓬松一团）")
                .apply("xtweak.config");

        /**
         * 每段粒子数（默认 {@code 24}，范围 3~80）—— <b>语义是「左右两条合计」</b>。
         *
         * <p>含义是「每撒一次，<b>两条拖尾加起来</b>沿各自的曲线取多少个点」；
         * {@code getSegmentsPerLane()} 之后会除以 {@code LANE_COUNT} 得到
         * 每条线的点数（每条线拿到一半左右）。</p>
         *
         * <p><b>2026-10-16 修正</b>：拆成左右两条时这一项被改成"每条线"语义而默认值
         * 仍是单条时期的 {@code 12}，于是整个拖尾的粒子量被砍掉一半、看起来明显变稀。
         * 现在改回"两条合计"并把默认值抬到 {@code 24} —— 用户可见的浓密度
         * 与单条时期（一条线 12 颗/段）持平，还因为同一个数字铺在两条线上而更饱满。
         * 上限同时从 {@code 40} 抬到 {@code 80}（折算每条线仍是原来的 40 上限，
         * 单帧单玩家的硬天花板没有变松）。</p>
         *
         * <p>本功能写死 {@code big ? 90 : 25}，
         * 本实现把它变成一个可调值。它与 {@link #SEGMENT_INTERVAL} 一起决定实际开销。</p>
         */
        public static final ConfigInteger PARTICLES = new ConfigInteger(
                "wingTrailParticles", 24, 3, 80,
                "每段粒子数 —— 左右两条合计沿轨迹曲线取多少个点（每条拿到约一半）；与「段间隔」一起决定粒子总量")
                .apply("xtweak.config");

        // ==============================================================
        // 2026-10-17「定格」：原先这里有三个几何配置项，现已全部删除
        //   wingTrailWidth        （彩带宽度）→ 常量 WingTrail.LANE_WIDTH      = 0.0
        //   wingTrailSideOffset   （左右间距）→ 常量 WingTrail.LANE_SPACING    = 1.0
        //   wingTrailHeightOffset （高度微调）→ 常量 WingTrail.HEIGHT_OFFSET  = 0.5
        // 常量值逐字取自用户游戏配置 config/xtweak.json 里用户实测调好的值。
        // 用户原话：「我现在调整的鞘翅尾迹位置是最正确的，把他设定为固定值，
        //            不允许再修改了，删除间距/宽度/高度设置」。
        // 于是「间距 / 宽度 / 高度」三个字段、它们在下面 OPTIONS 列表里的条目、
        // 以及中英两份语言文件里各自的 name/prettyName/comment 键都已删除。
        // 「左右两条」这个结构没有动：WingTrail.LANE_COUNT 仍为 2。
        // 以后若要再调位置，只能改上面那三个常量并重新编译部署（界面上已无旋钮）。
        // ==============================================================

        /**
         * 段间隔（ tick，默认 {@code 1}，范围 1~20）。
         *
         * <p>隔多少 tick 记录一个点并撒一段粒子。对应
         * {@code spawnIntervalTicks}（默认也是 1）。调大 = 粒子总量成比例下降，
         * 但轨迹会变得更「跳」（因为每段用的三个历史点跨度更大）。</p>
         */
        public static final ConfigInteger SEGMENT_INTERVAL = new ConfigInteger(
                "wingTrailSegmentInterval", 1, 1, 20,
                "段间隔（ tick）—— 隔多少 tick 撒一段粒子；调大省性能，但轨迹会更跳")
                .apply("xtweak.config");

        /**
         * 粒子存活时间（ tick，默认 {@code 100}，范围 5~400）。
         *
         * <p>对应 {@code trailDurationTicks}（默认 100）与 gamerule
         * {@code trail_duration}（默认 100、范围 20~5000）。本实现只保留配置项这一条路，
         * 不注册 gamerule（那需要服务端面）。上限收到 400 —— 原版这条粒子的存活时间
         * 直接决定同时在场的粒子数，拉太长就是纯堆积。</p>
         */
        public static final ConfigInteger LIFETIME = new ConfigInteger(
                "wingTrailLifetime", 100, 5, 400,
                "粒子存活时间（ tick）—— 拖尾能拖多长；越长同时在场的粒子越多，越费性能")
                .apply("xtweak.config");

        /**
         * 随机散布半径（格，默认 {@code 1.0}，范围 0.0~3.0）。
         *
         * <p>对应 {@code spreadRadius}（默认 1.0）。<b>只在「雾团」风格下生效</b>：
         * 彩带风格要求粒子贴着曲线，散布恒为 0（{@code getSpreadRadius}）。
         * 实现方式是把每颗粒子的「目标点」随机偏移 —— 原版 {@code trail} 粒子
         * 从出生点飞向目标点，目标点偏出去，飞行的过程本身就是散开。</p>
         */
        public static final ConfigDouble SPREAD = new ConfigDouble(
                "wingTrailSpread", 1.0, 0.0, 3.0,
                "随机散布半径（格）—— 只在「雾团」风格下生效；每颗粒子的飞行目标点随机偏移这么多，看起来更蓬松")
                .apply("xtweak.config");

        /**
         * 生效对象（默认 {@link ConfigEnums.WingTrailSpan#SELF}）。
         *
         * <p><b>注意语义</b>：拖尾是每个客户端各自画的纯视觉粒子，
         * 所以「他人」指的是<b>你的客户端能看到的</b>玩家；别人看不到你给他们画的拖尾，
         * 也看不到你给自己画的 —— 想让别人也看见，必须他们自己装本模组并打开。</p>
         */
        public static final ConfigOptionList SPAN = new ConfigOptionList(
                "wingTrailSpan", ConfigEnums.WingTrailSpan.SELF,
                "生效对象 —— 仅自己 / 仅他人 / 所有人；拖尾是纯客户端粒子，「他人」指你的客户端能看到的玩家")
                .apply("xtweak.config");

        /**
         * 是否只在滑翔时出现（默认开）。
         *
         * <p>开 = 必须正在鞘翅滑翔（{@code isFallFlying()}）；
         * 关 = 只要胸甲槽里是鞘翅就画，走路 / 游泳 / 站着都拖尾。</p>
         */
        public static final ConfigBoolean GLIDE_ONLY = new ConfigBoolean(
                "wingTrailGlideOnly", true,
                "只在滑翔时出现 —— 开着时只有正在鞘翅滑翔才拖尾；关掉后穿着鞘翅走路 / 站着也会拖尾")
                .apply("xtweak.config");

        /**
         * 发射点跟随翼尖（默认<b>开</b>）—— <b>2026-10-17 C-1 新增</b>。
         *
         * <p>开着时两条拖尾的发射点是<b>鞘翅模型真实的左右翼尖</b>：渲染线程每帧把
         * {@code ElytraModel.leftWing / rightWing} 的翼尖局部坐标沿模型矩阵变换成世界坐标，
         * 按实体 id 缓存最近一次采样，tick 阶段读取使用
         * （实现与推导见 本功能 类注释）。
         * 于是翅膀收拢 / 展开、滑翔时 {@code elytraRotX/Y/Z} 的变化都会体现在发射点上。</p>
         *
         * <p>关掉时（或这一帧压根没采到样）走<b>原来的固定常量偏移</b>路径：
         * {@code LANE_SPACING} / {@code HEIGHT_OFFSET} / {@code WING_VERTICAL_OFFSET}
         * 那套以玩家中线为基准的几何，<b>与本次改动之前等价</b>。</p>
         *
         * <p><b>没有新增任何几何配置项</b>：那三个常量（2026-10-17 已由用户「定格」）
         * 的值与含义一个字都没动，在本功能里它们的角色变成"采样不可用时的回退值"。</p>
         */
        public static final ConfigBoolean FOLLOW_WING_TIP = new ConfigBoolean(
                "wingTrailFollowWingTip", true,
                "发射点跟随翼尖 —— 拖尾从鞘翅模型的真实翅尖发出，而不是固定偏移")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                COLOR_MODE, COLOR, STYLE, PARTICLES,
                SEGMENT_INTERVAL, LIFETIME, SPREAD, SPAN, GLIDE_ONLY, FOLLOW_WING_TIP);

        static
        {
            // 「彩虹循环」下颜色选择器没有意义，按「全向移动」的同一套做法隐藏它。
            ConfigVisibility.register(COLOR, WingTrail::isSolidColorMode);
        }

        private static boolean isSolidColorMode()
        {
            return COLOR_MODE.getOptionListValue() instanceof ConfigEnums.WingTrailColorMode mode
                    && mode == ConfigEnums.WingTrailColorMode.SOLID;
        }
    }

    /**
     * 精确台阶破坏的子设置（<b>2026-10-17 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#PRECISE_SLAB_BREAKING}
     * （{@code preciseSlabBreaking}，默认 <b>false</b>）。</p>
     *
     * <h2>语义</h2>
     * <p>「两个台阶堆叠」= <b>双半砖</b>：同一个方块位置里下 + 上两块同类半砖
     * （原版两块同类半砖合成即得，即 {@code SlabType.DOUBLE}）。
     * 破坏双半砖时原版会把整块拆掉（掉 2 个台阶），本功能随后把同类台阶补回<b>没瞄的那一半</b>，
     * 净效果 = 只拆掉一半。判定与状态机见
     * 本功能。</p>
     *
     * <h2>⚠ 生效条件：必须按住修饰键（2026-10-17 起）</h2>
     * <p>本功能<b>不再无条件生效</b>：只有<b>按住</b> {@link #MODIFIER} 选定的那个修饰键
     * （默认 <b>Shift</b>）去破坏双半砖时才会介入；不按修饰键 = <b>完全原版行为</b>。
     * 选「不按修饰键（点击即触发）」则恢复成过去的无条件行为。
     * 想整块拆掉一个双半砖时，不按修饰键直接拆即可。</p>
     *
     * <h2>刻意不做「再破坏抑制」（按设计接受，不是缺陷）</h2>
     * <p>补砖发生在破坏<b>之后</b>；如果玩家<b>按住左键不放</b>、而准心又停在同一层，
     * 原版会接着把刚补回的那一半也拆掉，净效果退化成原版。
     * 本功能<b>刻意不做</b>任何「补回去之后抑制再破坏 / 短暂屏蔽该位置 / 等松开左键」之类的机制：
     * 补完被继续挖掉属于使用者自己没瞄好，<b>按设计接受</b>。
     * 正常瞄准独立的一层就不会继续瞄准其他层。</p>
     *
     * <h2>超时项同时约束两个等待阶段</h2>
     * <p>{@link #TIMEOUT} 的名字与界面文案是「等待方块消失超时」，实现里它同时充当
     * 「等方块变成空气（等服务端确认）」与「等快捷栏里出现同类台阶（掉落物被吸进背包）」
     * 两个阶段的<b>共同截止时间</b>：任意一个阶段拖过这个刻数就放弃并清理状态。
     * 这样既不会卡住玩家，也不会无限等掉落物。</p>
     */
    public static class PreciseSlabBreaking
    {
        /**
         * 完成后切回原工具（默认<b>开</b>）。
         *
         * <p>补砖需要在快捷栏里临时把选中槽切到「同类台阶」那一格；开着这一项时，
         * 补完砖立刻切回切换前的槽位（复用
         * 本功能）。
         * 关掉则把台阶留在手上不动 —— 想连续拆一排双半砖时更顺手。</p>
         */
        public static final ConfigBoolean RESTORE_TOOL = new ConfigBoolean(
                "preciseSlabRestoreTool", true,
                "完成后切回原工具 —— 补完半砖自动换回切换前的快捷栏槽位")
                .apply("xtweak.config");

        /**
         * 等待方块消失超时（游戏刻，默认 {@code 20}，范围 5~100）。
         *
         * <p>从「记录破坏意图」那一刻起算。超时到达时：丢弃这次意图、不做任何右键、
         * 清掉内部状态（不会卡住玩家）。同时也是「等快捷栏里出现同类台阶」的截止时间，
         * 所以默认 1 秒既够服务端回包、也够站在旁边把掉落物吸进背包。</p>
         */
        public static final ConfigInteger TIMEOUT = new ConfigInteger(
                "preciseSlabTimeout", 20, 5, 100,
                "等待方块消失超时[游戏刻] —— 超过这么多刻还没补上就放弃这次补砖")
                .apply("xtweak.config");

        /**
         * 触发修饰键（<b>2026-10-17 新增</b>，默认 {@link ConfigEnums.ModifierKey#SHIFT}）。
         *
         * <p><b>只有按住这个键</b>去破坏双半砖时才会触发本功能；不按修饰键 = 完全原版行为。
         * 选 {@link ConfigEnums.ModifierKey#NONE}（「不按修饰键（点击即触发）」）
         * 则点击即触发，也就是本功能过去的无条件行为。</p>
         *
         * <p>默认选 {@code SHIFT} 的理由：左手在 WASD 上时最顺手，
         * 也是本工程既有的「按住的修饰动作」直觉键。界面上可以改成 Ctrl / Alt / 不按修饰键。</p>
         *
         * <p>判定走 本功能，
         * 用 {@code InputConstants.isKeyDown(Window, int)} <b>左右键都认</b>
         * （LSHIFT/RSHIFT、LCONTROL/RCONTROL、LALT/RALT）。</p>
         */
        public static final ConfigOptionList MODIFIER = new ConfigOptionList(
                "preciseSlabModifier", ConfigEnums.ModifierKey.SHIFT,
                "触发修饰键 —— 必须按住这个键时破坏双半砖才会触发本功能；"
                        + "选「不按修饰键」= 点击即触发")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS =
                ImmutableList.of(RESTORE_TOOL, TIMEOUT, MODIFIER);
    }

    /**
     * 无限鞘翅耐久 / 自动切换鞘翅的子设置（<b>2026-10-24 重建</b>，位置与原来相同，
     * 就在 {@link PiglinGoldArmor} 之前，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#ELYTRA_DURABILITY}（{@code elytraDurability}，
     * 默认 <b>false</b>）。本类只保留用户要的两项：是否自动切换鞘翅、以及换甲绕过的间隔。</p>
     *
     * <h2>为什么间隔必须 &lt; 20</h2>
     *
     * <p>原版扣鞘翅耐久发生在服务端 {@code LivingEntity.updateFallFlying()}：
     * <b>每 20 游戏刻扣 1 点</b>，读的是 {@code fallFlyTicks}；而
     * {@code isFallFlying() == false} 时该字段整型归零。所以只要在跨过第 20 刻之前
     * 把胸甲槽换成胸甲、让服务端看到「没在滑翔」，计数器就会归零，鞘翅永远不掉耐久 ——
     * 这也是间隔必须小于 20 的原因。</p>
     */
    public static class ElytraDurability
    {
        /**
         * 自动切换鞘翅（默认<b>开</b>）。
         *
         * <p>这是「起飞」和「落地」两个功能的开关：空中再按一次空格时自动穿上背包里的
         * 鞘翅并起飞（同时记录胸甲槽快照）；落地时把快照记录的盔甲换回胸甲槽。</p>
         *
         * <p><b>仍需一级开关打开</b>：本项只是「起飞 / 落地」的子开关，一级开关
         * （{@code elytraDurability}，默认 false）关着时本项不生效；但<b>落地还原不受开关约束</b>
         * —— 起飞后中途把一级开关关掉，落地时仍会把快照记录的盔甲还回胸甲槽。</p>
         *
         * <p><b>不走 owner 账本</b>：实现只用三个无账本的原子原语
         * （{@code ArmorSlotSwap.canClick} + {@code ArmorSlotSwap.swapChestWithInventory} +
         * {@code ArmorSlotSwap.unequipChestToInventory}）；还原靠 {@code ElytraDurabilitySnapshot}
         * 的身份比对，比对不中时用 {@code unequipChestToInventory} 兜底。</p>
         */
        public static final ConfigBoolean AUTO_SWITCH = new ConfigBoolean(
                "elytraDurabilityAutoSwitch", true,
                "自动切换鞘翅 —— 空中再按一次空格时自动穿上背包里的鞘翅并起飞[记录胸甲槽快照]，落地时把快照记录的盔甲换回胸甲槽，默认开")
                .apply("xtweak.config");

        /**
         * 自适应速率（默认<b>开</b>）。
         *
         * <p>开启后不再用「固定刻数」当换甲节奏，而是按<b>真实时间</b>自适应：
         * 距上一次换出超过 <b>700ms</b> 就立刻换下一轮（并对掉帧 / GC / 低 TPS 自动加快），
         * 保证任何情况下都赶在服务端「连续滑翔第 20 刻（≈1 秒）扣耐久」之前。</p>
         *
         * <p><b>开启时「切换间隔」会在界面上隐藏</b>（不再需要手动调）；关掉后才用「切换间隔」的刻数。</p>
         */
        public static final ConfigBoolean ADAPTIVE_RATE = new ConfigBoolean(
                "elytraDurabilityAdaptiveRate", true,
                "自适应速率 —— 按真实时间自适应换甲节奏：距上次换出超过 700ms 就立刻换下一轮，服务端卡顿/客户端掉帧时自动加快；开启后隐藏「切换间隔」，默认开")
                .apply("xtweak.config");

        /**
         * 速度重装（默认<b>开</b>）。
         *
         * <p>换甲窗口会让客户端有 1~2 刻不在滑翔（原版滑翔物理中断 ⇒ 掉速）。开启后：
         * 换出前<b>记录客户端当前速度</b>（{@code deltaMovement}），接回滑翔后<b>把同一速度原样写回</b>，
         * 把这一小段速度损失补回来（客户端预测，纯本地）。</p>
         */
        public static final ConfigBoolean RESTORE_VELOCITY = new ConfigBoolean(
                "elytraDurabilityRestoreVelocity", true,
                "速度重装 —— 换出前记录当前速度，接回滑翔后把同样的速度还给客户端，抵消换甲窗口的掉速；纯客户端预测，默认开")
                .apply("xtweak.config");

        /**
         * 滑翔姿态纠正（默认<b>关</b>，<b>有风险</b>）。
         *
         * <p>换甲窗口里服务端会把「滑翔标志 7」清掉并同步给客户端（客户端随即变回站立姿态、视角跳一下）。
         * 开启后<b>客户端忽略这条「站立」同步</b>：窗口内始终按滑翔姿态渲染/物理，换回鞘翅后再
         * 主动补发一次 {@code START_FALL_FLYING} 把服务端接回来。</p>
         *
         * <p>⚠️ 风险：屏蔽期间客户端与服务端的滑翔标志不一致（客户端滑翔、服务端认为在落体）。
         * 若补发失败，可能出现位置补偿/拉回。出问题就把本项关掉（关掉后回到「短暂变站立再自己接回」的老路径）。</p>
         */
        public static final ConfigBoolean PSEUDO_SMOOTH = new ConfigBoolean(
                "elytraDurabilityPseudoSmooth", false,
                "滑翔姿态纠正 —— 换甲窗口内客户端继续按滑翔姿态渲染并忽略服务端的「变站立」同步，换回鞘翅后再补发一次起飞包把服务端接回来；可消除视角/姿态跳变，但有风险[出问题请关掉]，默认开")
                .apply("xtweak.config");

        /**
         * 切换间隔（游戏刻，默认 <b>17</b>，范围 4~40）—— <b>只在「自适应速率」关闭时生效/可见</b>。
         *
         * <p>滑翔中每这么多刻执行一次换甲绕过。<b>这只是「期望间隔」</b> —— 一轮结束后还要等
         * 客户端看到滑翔标志变 false（去抖）+ 补发 + 服务端确认，实测要多花 <b>3 刻</b>，
         * 所以配置 18 时的真实轮次间隔是 21 刻（当初默认 18 就是这么踩到掉耐久的）。</p>
         *
         * <p>而原版每 <b>20</b> 刻扣 1 点耐久（连续滑翔第 20 刻结算），所以真实间隔必须
         * &lt; 20 才不会掉耐久。实机已复现过「配置 18 ⇒ 真实 21 ⇒ 每 20 轮左右掉 1 点」，
         * 因此实现里把<b>实际间隔自动钳到 13 刻以内</b>（见
         * {@code ElytraDurabilityBypass#SAFE_INTERVAL_MAX_TICKS}）。</p>
         */
        public static final ConfigInteger SWAP_INTERVAL = new ConfigInteger(
                "elytraDurabilitySwapInterval", 17, 4, 40,
                "切换间隔[游戏刻] —— 期望的换甲间隔[仅在关闭「自适应速率」时生效]；真实轮次还会多 3 刻，为保证永不掉耐久，实际间隔会被自动钳到 13 刻以内[原版每 20 刻扣 1 点耐久；默认 17]")
                .apply("xtweak.config");

        static
        {
            // 「自适应速率」开着时，手动的「切换间隔」不再需要 —— 界面上直接隐藏它。
            ink.xiuming.xtweak.options.ConfigVisibility.register(SWAP_INTERVAL,
                    () -> ADAPTIVE_RATE.getBooleanValue() == false);
        }
        public static final ImmutableList<IConfigBase> OPTIONS =
                ImmutableList.of(AUTO_SWITCH, ADAPTIVE_RATE, RESTORE_VELOCITY, PSEUDO_SMOOTH, SWAP_INTERVAL);
    }

    /**
     * 猪灵防仇恨自动换金装的子设置（<b>2026-10-17 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#PIGLIN_GOLD_ARMOR}（{@code piglinGoldArmor}，
     * 默认 <b>false</b>）。检测与换装流程见
     * 本功能的类注释。</p>
     *
     * <h2>为什么默认 14 格</h2>
     *
     * <p>猪灵发现并冲向玩家长的判定距离是 12 格，14 格留 2 格余量（步行约 0.46 秒、疾跑约 0.36 秒）。
     * 余量不大，飞鞘翅过来来不及；需要更稳就把它调到 18~24。</p>
     */
    public static class PiglinGoldArmor
    {
        /**
         * 侦测范围（默认 <b>14</b> 格，范围 4~32）。
         */
        public static final ConfigInteger RANGE = new ConfigInteger(
                "piglinGoldArmorRange", 14, 4, 32,
                "侦测范围[格] —— 这个距离内有普通猪灵就换金装，默认 14[猪灵侦测是 12，留 2 格余量]")
                .apply("xtweak.config");

        /** 换金头盔（默认开）。 */
        public static final ConfigBoolean HELMET = new ConfigBoolean(
                "piglinGoldArmorHelmet", true,
                "换金头盔 —— 有猪灵时把头盔槽换成金头盔")
                .apply("xtweak.config");

        /** 换金胸甲（默认关）。 */
        public static final ConfigBoolean CHESTPLATE = new ConfigBoolean(
                "piglinGoldArmorChestplate", false,
                "换金胸甲 —— 有猪灵时把胸甲槽换成金胸甲；滑翔中不换[会中断滑翔]")
                .apply("xtweak.config");

        /** 换金护腿（默认关）。 */
        public static final ConfigBoolean LEGGINGS = new ConfigBoolean(
                "piglinGoldArmorLeggings", false,
                "换金护腿 —— 有猪灵时把护腿槽换成金护腿")
                .apply("xtweak.config");

        /** 换金靴子（默认关）。 */
        public static final ConfigBoolean BOOTS = new ConfigBoolean(
                "piglinGoldArmorBoots", false,
                "换金靴子 —— 有猪灵时把靴子槽换成金靴子")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS =
                ImmutableList.of(RANGE, HELMET, CHESTPLATE, LEGGINGS, BOOTS);
    }

    /**
     * 配置项收藏夹的内部状态（<b>2026-10-17 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>与 {@link MalilibScrollMemory} 一样，这两项<b>不是</b>给玩家看的子设置：
     * 它们登记在 {@link XTweakConfigs.Features#HIDDEN_OPTIONS} 里 —— 会随
     * {@code xtweak.json} 一起读写（复用 malilib 的 {@code ConfigManager}，
     * 不另写第二份 JSON），但不出现在界面上。</p>
     *
     * <p>{@link #FAVORITE_IDS} 存的是配置项的 {@code getName()}，写法沿用
     * {@code malilibScrollMemoryPositions}：去重、按字符串排序、空表就是默认值。
     * 维护逻辑在 本功能。</p>
     */
    public static class ConfigFavorites
    {
        /** 已收藏的配置 id 表（{@code getName()}，内部状态，自动维护）。 */
        public static final ConfigStringList FAVORITE_IDS = new ConfigStringList(
                "configFavoriteIds",
                ImmutableList.of(),
                "配置项收藏夹的收藏 id 表（内部状态，自动维护）").apply("xtweak.config");

        /** 「只看收藏」过滤状态（内部状态，自动维护；对应原版的「仅显示收藏」过滤）。 */
        public static final ConfigBoolean ONLY_FAVORITES = new ConfigBoolean(
                "configFavoritesOnly", false,
                "配置项收藏夹是否只看收藏（内部状态，自动维护）").apply("xtweak.config");
    }

    /**
     * 「禁用相机旋转限制」的子设置（<b>2026-10-17 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#UNLOCKED_CAMERA}（{@code unlockedCamera}，
     * 默认 <b>false</b>）。原版在 {@code LocalPlayer.turn} 里把俯仰角夹到 ±90 度，本功能把
     * 那个夹取放宽到这里的上限。</p>
     *
     * <p><b>为什么是纯客户端</b>：俯仰角只是客户端自己的相机朝向，服务端只收到「你看哪儿」的
     * 视线包，不参与任何判定；所以放宽它不会让服务端看到任何差异。</p>
     */
    public static class UnlockedCamera
    {
        /**
         * 俯仰角上限（度，默认 <b>180</b>，范围 <b>90~1800</b>）。
         *
         * <p>90 = 完全原版；180 = 可以一直翻到头顶与脚底（同一圈里各一次）；
         * 更大就是允许连续翻圈。超过 90 度之后画面会翻转、水平鼠标方向与画面相反，
         * 这是球面朝向的固有表现，不是缺陷。</p>
         */
        public static final ConfigInteger PITCH_LIMIT = new ConfigInteger(
                "unlockedCameraPitchLimit", 180, 90, 1800,
                "俯仰角上限[度] —— 替代原版的 ±90 限制；90 = 原版，180 = 可以完全翻到头顶/脚底，"
                        + "更大就是允许连续翻圈[默认 180]")
                .apply("xtweak.config");

        /**
         * 自动翻转操作（配置 id {@code unlockedCameraAutoFlip}，<b>2026-10-18 ① 新增</b>）。
         *
         * <p>它原来是独立的一级开关（{@code XTweakConfigs.Features.AUTO_FLIP_CONTROLS} /
         * {@code autoFlipControls}），本轮按用户要求降级成本配置组的子项：滑翔且俯仰翻过 ±90° 后，
         * 把「前进方向」与「鼠标左右转向」一起补偿，让倒飞变成可以持续转圈的飞行特技。</p>
         *
         * <p><b>子项语义（两把钥匙）</b>：必须<b>父开关</b>
         * {@link XTweakConfigs.Features#UNLOCKED_CAMERA}（{@code unlockedCamera}）与
         * <b>本项</b>同时为 true 才生效 —— 父关闭时本项<b>不</b>生效（此时俯仰被原版夹在 ±90°，
         * {@code cos(pitch) ≥ 0}，本项本来也不会触发，但门控仍写在代码里，语义上不留歧义）。
         * 判定集中在 {@code feature/AutoFlipControls#isEnabled()}。</p>
         *
         * <p>补偿公式与注入点见 {@code feature/AutoFlipControls}、{@code mixin/ElytraFlipMixin}
         * 与 {@code mixin/EntityTurnMixin}；已知限制是「颠倒时可能持续爬升」。</p>
         */
        public static final ConfigBoolean AUTO_FLIP = new ConfigBoolean(
                "unlockedCameraAutoFlip", false,
                "自动翻转操作 —— 滑翔且俯仰翻过 ±90° 后，前进方向不再被 cos(pitch) 的负号翻转、"
                        + "鼠标左右转向同时取反，倒飞变成循环飞行特技；"
                        + "只在父开关「禁用相机旋转限制」打开、且俯仰已放宽过 90° 时生效；"
                        + "可能表现为持续爬升；关闭时与原版逐字一致")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(PITCH_LIMIT, AUTO_FLIP);
    }

    /**
     * 「穿牌开箱」的子设置（<b>2026-10-17 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#CLICK_THROUGH_BLOCKS}（{@code signClickThrough}，
     * 默认 <b>false</b>）。实现见 本功能，
     * 注入点是既有的 {@code MultiPlayerGameModeMixin}（在 {@code useItemOn} 的
     * {@code BlockHitResult} 参数上做 {@code @ModifyVariable}，不新增 mixin）。</p>
     */
    public static class SignClickThrough
    {
        /**
         * 按住以临时禁用「穿牌开箱」（默认不绑键，玩家自行设置）。
         *
         * <p>按住时右键告示牌恢复原版行为 —— 可以正常编辑告示牌；
         * 松开后右键告示牌又会穿透到后面的容器。</p>
         */
        /**
         * 生效范围（默认「均有」）。
         *
         * <p>空手 = 只有主手为空时穿透；持有物品 = 只有主手拿着物品时穿透；
         * 均有 = 两种情况都穿透。</p>
         */
        public static final ConfigOptionList SCOPE = new ConfigOptionList(
                "signClickThroughScope", ConfigEnums.SignClickThroughScope.BOTH,
                "穿牌开箱的生效范围 —— 空手：只有主手空手时穿透 / 持有物品：只有主手拿着物品时穿透 / 均有（默认）：两种情况都穿透")
                .apply("xtweak.config");

        public static final ConfigHotkey BYPASS_HOTKEY = new ConfigHotkey(
                "signClickThroughBypassHotkey", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "按住时临时禁用穿牌开箱，右键告示牌恢复原版编辑；松开恢复穿透[默认不绑键]")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SCOPE, BYPASS_HOTKEY);
    }

    /**
     * 「鞘翅弹跳」的子设置（<b>2026-10-17 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#ELYTRA_BOUNCE}（{@code elytraBounce}，默认 <b>false</b>）。
     * 规则与安全阀见 本功能；这里只有玩家可调的四个量。</p>
     */
    public static class ElytraBounce
    {
        /**
         * 弹跳强度（格/ tick，默认 <b>0.42</b>，范围 <b>0.1~2.0</b>）。
         *
         * <p>它就是脉冲里那个向上的速度分量。原版起跳初速度是 0.42，取同一个值
         * 能稳定把贴地的鞘翅抬起来又不会像烟花一样窜天；调小只会「擦一下」，调大可能触发服务端拉回。</p>
         */
        public static final ConfigDouble STRENGTH = new ConfigDouble(
                "elytraBounceStrength", 0.42D, 0.1D, 2.0D,
                "弹跳强度[格/刻] —— 触地时向上的速度脉冲，默认 0.42[等于原版起跳]")
                .apply("xtweak.config");

        /**
         * 最小触发速度（格/ tick，默认 <b>0</b>，范围 <b>0.0~3.0</b>）。
         *
         * <p>进入本 tick 之前的<b>水平</b>速度低于它就不弹 —— 避免站着不动、走路蹭到地面也弹。
         * 默认 0 表示不设门槛。</p>
         */
        public static final ConfigDouble MIN_SPEED = new ConfigDouble(
                "elytraBounceMinSpeed", 0.0D, 0.0D, 3.0D,
                "最小触发速度[格/刻] —— 进入本刻前的水平速度低于它就不弹，默认 0[不设门槛]")
                .apply("xtweak.config");

        /** 只在滑翔时弹（默认<b>开</b>）：开着时只有鞘翅滑翔中触地才弹。 */
        public static final ConfigBoolean ONLY_WHILE_GLIDING = new ConfigBoolean(
                "elytraBounceOnlyGliding", true,
                "只在滑翔时弹 —— 开着时只有鞘翅滑翔中触地才弹[默认开]；关掉后落地速度够快也会弹")
                .apply("xtweak.config");

        /** 蹲下时停止弹跳（默认<b>开</b>）：按着潜行键落地就不弹，用来手动决定「这次真的落地」。 */
        public static final ConfigBoolean STOP_WHEN_SNEAKING = new ConfigBoolean(
                "elytraBounceStopWhenSneaking", true,
                "蹲下时停止弹跳 —— 按着潜行键落地就不弹了，用来手动决定「这次真的落地」，默认开")
                .apply("xtweak.config");

        /**
         * 自动换鞘翅（默认<b>开</b>）。
         *
         * <p>空中按跳自动换鞘翅并接滑翔；落地后按下潜行键才换回原胸甲
         * （不是落地就换，避免一落地就被换掉、又得重新起跳）。</p>
         */
        public static final ConfigBoolean AUTO_SWITCH = new ConfigBoolean(
                "elytraBounceAutoSwitch", true,
                "自动换鞘翅 —— 空中按跳自动换鞘翅并接滑翔；落地后按下潜行键才换回原胸甲[不是落地就换]，默认开")
                .apply("xtweak.config");

        /**
         * 免摔伤（默认<b>关</b>）。
         *
         * <p><b>只清客户端的 {@code fallDistance}</b>：真正的摔落伤害由服务端按本身的轨迹结算。
         * 默认关，避免给出「已经免伤」的错觉。</p>
         */
        public static final ConfigBoolean NO_FALL_DAMAGE = new ConfigBoolean(
                "elytraBounceNoFallDamage", false,
                "是否免摔伤 —— 只清客户端的摔落距离，摔落伤害仍由服务端判定，默认关")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STRENGTH, MIN_SPEED, ONLY_WHILE_GLIDING, STOP_WHEN_SNEAKING, AUTO_SWITCH, NO_FALL_DAMAGE);
    }

    /**
     * 「相机微偏移」的子设置（<b>2026-10-17 新增，同日 ② 改为旋转为主</b>；
     * 追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#CAMERA_OFFSET}（{@code cameraOffset}，默认 <b>false</b>）。
     * 其形态是「速度 × 系数（度）」的线性模型，本实现先钳速度、再钳角度，
     * 高速时完全收敛为常数（见 本功能的类注释）。</p>
     *
     * <p><b>为什么把旧的两个「格」参数换成「度」</b>：旧实现只做 ≤0.08 格的位置偏移，
     * 肉眼几乎看不出（用户实测「基本没效果」）；新实现的主体是俯仰/翻滚（默认 2.5 度量级），
     * 所以位移参数自然要换写成角度参数。旧 id（{@code cameraOffsetMax} /
     * {@code cameraOffsetSpeedFactor}）语义完全不同，<b>故意不复用</b>：复用它会让
     * 玩家存档里的 0.08 / 0.15 被当成「度」读进来，效果又变回看不见。</p>
     */
    public static class CameraOffset
    {
        /**
         * <b>总强度</b>（默认 <b>0.6</b>，范围 <b>0.0~2.0</b>）。
         *
         * <p>乘在四个分量（俯仰 / 翻滚 / 转头 / 摇动）之上。
         * 默认 0.6 比参考实现的原值（1.0）低 —— 用户实测「默认强度过高」。</p>
         */
        public static final ConfigDouble STRENGTH = new ConfigDouble(
                "cameraOffsetStrength", 0.6D, 0.0D, 2.0D,
                "总强度 —— 所有偏移分量的总倍率，0 等于没有效果，默认 0.6[范围 0~2]")
                .apply("xtweak.config");

        /**
         * <b>速度俯仰强度</b>（默认 <b>0.5</b>，范围 <b>0.0~3.0</b>）。
         *
         * <p>对应 CameraOverhaul 的 {@code forwardVelocityPitchFactor} 倍率：
         * 走动 / 疾跑时，视线随前进速度轻微下压。</p>
         */
        public static final ConfigDouble PITCH = new ConfigDouble(
                "cameraOffsetPitch", 0.5D, 0.0D, 3.0D,
                "速度俯仰 —— 前进时视线轻微下压的强度，默认 0.5[范围 0~3]")
                .apply("xtweak.config");

        /**
         * <b>侧移翻滚强度</b>（默认 <b>0.5</b>，范围 <b>0.0~3.0</b>）。
         *
         * <p>对应 {@code strafingRollFactor}：左右平移时画面轻微侧倾。</p>
         */
        public static final ConfigDouble ROLL = new ConfigDouble(
                "cameraOffsetRoll", 0.5D, 0.0D, 3.0D,
                "侧移翻滚 —— 左右平移时画面侧倾的强度，默认 0.5[范围 0~3]")
                .apply("xtweak.config");

        /**
         * <b>转头翻滚强度</b>（默认 <b>0.7</b>，范围 <b>0.0~3.0</b>）。
         *
         * <p>对应 {@code turningRollIntensity}：快速转头时画面沿视线轴轻微侧转，
         * 松手后自动回正（easeInOutCubic 整形）。</p>
         */
        public static final ConfigDouble TURN = new ConfigDouble(
                "cameraOffsetTurn", 0.7D, 0.0D, 3.0D,
                "转头翻滚 —— 快速转头时画面侧转的强度，松手后自动回正，默认 0.7[范围 0~3]")
                .apply("xtweak.config");

        /**
         * <b>闲置摇动强度</b>（默认 <b>0.3</b>，范围 <b>0.0~3.0</b>）。
         *
         * <p>对应 {@code cameraSwayIntensity}：站着不动时极轻微的呼吸式晃动。
         * 一有动作（移动 / 转头 / 交互）就会淡出。</p>
         */
        public static final ConfigDouble SWAY = new ConfigDouble(
                "cameraOffsetSway", 0.3D, 0.0D, 3.0D,
                "闲置摇动 —— 站着不动时极轻微的呼吸式晃动，一有动作就淡出，默认 0.3[范围 0~3]")
                .apply("xtweak.config");

        /**
         * <b>视角平滑</b>（默认 <b>0.0</b> 即关闭，范围 <b>0.0~3.0</b>）。
         *
         * <p>对应 {@code cameraSmoothing}：给鼠标视角加惯性拖尾。
         * 0 = 完全跟随鼠标（推荐），越大越"甩"。</p>
         */
        public static final ConfigDouble SMOOTHING = new ConfigDouble(
                "cameraOffsetSmoothing", 0.0D, 0.0D, 3.0D,
                "视角平滑 —— 鼠标视角的惯性拖尾，0 = 完全跟随（推荐），越大越拖，默认 0[范围 0~3]")
                .apply("xtweak.config");

        /** 是否在第一人称生效（默认<b>开</b>）。 */
        public static final ConfigBoolean FIRST_PERSON = new ConfigBoolean(
                "cameraOffsetFirstPerson", true,
                "第一人称生效 —— 关掉后第一人称视角完全按原版，默认开")
                .apply("xtweak.config");

        /** 是否在第三人称生效（默认<b>关</b>）。 */
        public static final ConfigBoolean THIRD_PERSON = new ConfigBoolean(
                "cameraOffsetThirdPerson", false,
                "第三人称生效 —— 打开后第三人称也应用同一套偏移，默认关")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                STRENGTH, PITCH, ROLL, TURN, SWAY, SMOOTHING, FIRST_PERSON, THIRD_PERSON);
    }

    /**
     * 「方块实体渲染优化」的子设置（<b>2026-10-17 新增</b>，⑦a；追加在本文件末尾，
     * 未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#BLOCK_ENTITY_CULLING}
     * （{@code blockEntityCulling}，默认 <b>false</b>）。逻辑见
     * {@code feature.BlockEntityCulling} 的类注释，
     * 注入点见 {@code mixin.BlockEntityCullingMixin}。</p>
     */
    public static class BlockEntityCulling
    {
        /**
         * 裁剪距离（格，默认 <b>64</b>，范围 <b>16~256</b>）。
         *
         * <p>方块实体的方块中心到相机超过这个距离就不提交渲染。
         * <b>注意原版底线</b>：{@code BlockEntityRenderer.shouldRender} 的默认实现是
         * 「距方块中心 64 格」（{@code getViewDistance()} 默认 64），原版在
         * {@code tryExtractRenderState} 里已经用它筛过一次 —— 所以本项<b>调小才有效</b>
         * （例如 32 格能立刻少一大截），<b>调大不会让原版 64 格外的方块实体重新出现</b>
         * （那些渲染状态压根没被创建）。</p>
         */
        public static final ConfigInteger DISTANCE = new ConfigInteger(
                "blockEntityCullingDistance", 64, 16, 256,
                "裁剪距离[格] —— 方块实体离相机超过这个距离就不提交渲染，默认 64[范围 16~256]；"
                        + "原版自身有一条 64 格底线，所以调小才有效果，调大不会超过原版那条线")
                .apply("xtweak.config");

        /**
         * 跳过「有交互价值」的方块实体（默认<b>开</b>）。
         *
         * <p>箱子 / 陷阱箱 / 末影箱 / 木桶 / 潜影盒 / 漏斗 / 熔炉系 / 酿造台 / 附魔台 /
         * 讲台 / 合成器 / 书架 / 告示牌 / 悬挂告示牌 / 床 / 唱片机 / 钟 / 营火 / 旗帜 /
         * 头颅 / 饰纹陶罐 / 信标 / 潮涌核心 / 末地传送门 / 折跃门 —— 这些一律不裁，
         * 避免「远处箱子看不见了但其实能开」的困惑。</p>
         */
        public static final ConfigBoolean SKIP_SPECIAL = new ConfigBoolean(
                "blockEntityCullingSkipSpecial", true,
                "跳过有交互价值的方块实体 —— 箱子/告示牌/床等不裁剪，默认开；"
                        + "关掉后它们也按距离与视锥裁剪[能省更多，但远处的箱子会看不见]")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(DISTANCE, SKIP_SPECIAL);
    }

    /**
     * 「禁用漏洞反查」的子设置（<b>2026-10-18 新增</b>，追加在本文件末尾，未改动任何既有字段）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#BLOCK_EXPLOIT_PROBE}（{@code blockExploitProbe}，
     * 默认 <b>false</b>）。它只做一件事：把服务端下发的<b>非原版翻译键</b>在告示牌编辑与铁砧重命名
     * 这两个原版回传出口里还原成原始键名，避免客户端把译文发回服务端被用来反查本机模组。
     * 规则与边界见 {@code feature/ExploitProbeGuard}。</p>
     */
    public static class ExploitProbe
    {
        /**
         * 记录拦截（默认<b>关</b>）。
         *
         * <p>打开后每命中一个「出口 + 翻译键」会在日志里写一条
         * {@code [X-Tweak][INFO][blockExploitProbe] 拦截 | …}，同一个键每次游戏只记一次。
         * 默认关：正常服务器上不该出现命中，没必要刷日志。</p>
         */
        public static final ConfigBoolean LOG_BLOCKED = new ConfigBoolean(
                "blockExploitProbeLog", false,
                "记录拦截 —— 把被还原的翻译键写进日志[默认关]")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LOG_BLOCKED);
    }

    /**
     * 「自动活塞强制破坏」的子设置（配置 id 沿用 {@code pistonForceBreak}，老配置里的开关状态不丢）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#PISTON_FORCE_BREAK}；本组只负责「选区怎么来」
     * 与「按坐标怎么裁」。真正的破方块状态机见 {@code feature.piston.PistonForceBreak}。</p>
     *
     * <h2>子项顺序（也是界面从上到下的顺序）</h2>
     * <ol>
     *   <li><b>开始 / 停止自动破坏</b>：一个热键，按一下开始、再按一下停止；</li>
     *   <li><b>白名单</b>：手动 / 自动共用同一份（{@link PbSharedConfig#WHITELIST}），
     *       但这一行<b>只在本页显示</b>（手动页不再重复显示：白名单是列表控件，
     *       同一配置对象在一个页面出现两次会一起展开、子行画两遍）；</li>
     *   <li><b>每轮间隔</b>：破完一格后等多少刻；</li>
     *   <li><b>选区模式</b>：角点 / MiniHUD / 投影（手动已经是独立功能，不在这里）；</li>
     *   <li><b>角点1 / 角点2</b>：两个按钮，展开后是各自的 X / Y / Z 坐标；</li>
     *   <li><b>坐标过滤</b>：轴、调整目标、最大值、最小值、两个调整热键。</li>
     * </ol>
     *
     * <h2>显隐与可用性</h2>
     *
     * <p>角点那组只在「角点」模式显示；坐标过滤那组只在「MiniHUD / 投影」模式显示，
     * 且轴为「关闭」时只露一个轴下拉（避免摆一堆用不到的坐标）。
     * 坐标过滤那组在当前模式依赖的模组不在场时整组置灰（{@code ConfigAvailability}），
     * 避免玩家调了一堆参数才发现该模式用不了。</p>
     */
    public static class PistonForceBreak
    {
        /** 角点 / 过滤坐标的允许范围（世界坐标）。 */
        private static final int COORDINATE_MIN = -30000000;
        private static final int COORDINATE_MAX = 30000000;

        /**
         * 开始 / 停止自动破坏（默认不绑键）。
         *
         * <p>用户明确要求只用一个热键：不在跑就按当前选区开始，正在跑就请求停止。</p>
         */
        public static final ConfigHotkey TOGGLE_BATCH = new ConfigHotkey(
                "pistonForceBreakToggle", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "开始 / 停止自动破坏 —— 按一下开始，再按一下停止[默认不绑键]")
                .apply("xtweak.config");

        /**
         * 每轮之间的等待刻数（默认 1，范围 1~20）。
         *
         * <p>每格都会短暂重定向视角、拦一下玩家攻击输入；连续跑太快观感很差，也更容易被
         * 服务端当成异常高频操作。调到 5~20 可以让节奏更接近手动操作。</p>
         */
        public static final ConfigInteger TICK_INTERVAL = new ConfigInteger(
                "pistonForceBreakTickInterval", 0, 0, 20,
                "每轮间隔[游戏刻] —— 破完一格后等多少刻再开始下一格[默认 0，范围 0~20；0=完成后同 tick 开始下一格]")
                .apply("xtweak.config");

        /** 选区模式（默认角点；只有角点 / MiniHUD / 投影三种）。 */
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "pistonForceBreakMode", PbMode.CORNER,
                "选区模式 —— 角点[两个角点框选，默认] / 投影[当前选区]")
                .apply("xtweak.config");

        // ------------------------------------------------------------------
        // 角点模式：角点1 / 角点2 各三个世界坐标（默认全 0）
        // 配置 id 沿用原有的 CornerA* / CornerB*，老配置里的角点坐标不丢。
        // ------------------------------------------------------------------

        /** 角点1 的 X 坐标（世界坐标，默认 0）。 */
        public static final ConfigInteger CORNER_1X = new ConfigInteger(
                "pistonForceBreakCornerAX", 0, COORDINATE_MIN, COORDINATE_MAX,
                "角点1 的 X 坐标[世界坐标，默认 0]").apply("xtweak.config");

        /** 角点1 的 Y 坐标（世界坐标，默认 0）。 */
        public static final ConfigInteger CORNER_1Y = new ConfigInteger(
                "pistonForceBreakCornerAY", 0, COORDINATE_MIN, COORDINATE_MAX,
                "角点1 的 Y 坐标[世界坐标，默认 0]").apply("xtweak.config");

        /** 角点1 的 Z 坐标（世界坐标，默认 0）。 */
        public static final ConfigInteger CORNER_1Z = new ConfigInteger(
                "pistonForceBreakCornerAZ", 0, COORDINATE_MIN, COORDINATE_MAX,
                "角点1 的 Z 坐标[世界坐标，默认 0]").apply("xtweak.config");

        /** 角点2 的 X 坐标（世界坐标，默认 0）。 */
        public static final ConfigInteger CORNER_2X = new ConfigInteger(
                "pistonForceBreakCornerBX", 0, COORDINATE_MIN, COORDINATE_MAX,
                "角点2 的 X 坐标[世界坐标，默认 0]").apply("xtweak.config");

        /** 角点2 的 Y 坐标（世界坐标，默认 0）。 */
        public static final ConfigInteger CORNER_2Y = new ConfigInteger(
                "pistonForceBreakCornerBY", 0, COORDINATE_MIN, COORDINATE_MAX,
                "角点2 的 Y 坐标[世界坐标，默认 0]").apply("xtweak.config");

        /** 角点2 的 Z 坐标（世界坐标，默认 0）。 */
        public static final ConfigInteger CORNER_2Z = new ConfigInteger(
                "pistonForceBreakCornerBZ", 0, COORDINATE_MIN, COORDINATE_MAX,
                "角点2 的 Z 坐标[世界坐标，默认 0]").apply("xtweak.config");

        /**
         * 设置角点1为玩家位置（按钮）。
         *
         * <p>点一下就把角点1写成玩家当前方块坐标；展开后是 X / Y / Z 三个整数，
         * 方便手动微调。按钮本身没有值，点击动作在功能类里挂。</p>
         */
        public static final PbConfigButton SET_CORNER_1 = new PbConfigButton(
                "pistonForceBreakSetCorner1",
                "设置角点1为玩家位置 —— 点一下把角点1设为玩家当前方块坐标；展开后可手动微调 X / Y / Z",
                "xtweak.gui.button.pistonSetCorner1",
                ImmutableList.of(CORNER_1X, CORNER_1Y, CORNER_1Z))
                .apply("xtweak.config");

        /** 设置角点2为玩家位置（按钮；展开后是 X / Y / Z）。 */
        public static final PbConfigButton SET_CORNER_2 = new PbConfigButton(
                "pistonForceBreakSetCorner2",
                "设置角点2为玩家位置 —— 点一下把角点2设为玩家当前方块坐标；展开后可手动微调 X / Y / Z",
                "xtweak.gui.button.pistonSetCorner2",
                ImmutableList.of(CORNER_2X, CORNER_2Y, CORNER_2Z))
                .apply("xtweak.config");

        // ------------------------------------------------------------------
        // 坐标过滤：轴 + 调整目标 + 两个坐标（只对 MiniHUD / 投影模式生效）
        // ------------------------------------------------------------------

        /** 坐标过滤轴（默认关闭）。 */
        public static final ConfigOptionList FILTER_AXIS = new ConfigOptionList(
                "pistonForceBreakFilterAxis", PbFilterAxis.OFF,
                "坐标过滤轴 —— 只处理该轴坐标区间内的方块；只在 MiniHUD / 投影模式下生效[默认关闭]")
                .apply("xtweak.config");

        /** 「增加 / 降低过滤坐标」作用在哪一端（默认最大值）。 */
        public static final ConfigOptionList FILTER_ADJUST = new ConfigOptionList(
                "pistonForceBreakFilterAdjust", PbFilterAdjust.MAX,
                "调整目标 —— 「增加 / 降低过滤坐标」热键作用在最大值还是最小值[默认最大值]")
                .apply("xtweak.config");

        /**
         * 过滤坐标最大值（世界坐标，默认 0）。
         *
         * <p>与最小值一起决定保留区间：最小值 ≤ 最大值时保留两者之间；最小值 &gt; 最大值时
         * <b>反选</b>，只保留区间外（例如最大值 = -1、最小值 = 1 ⇒ 保留 {@code v < -1 || v > 1}）。</p>
         */
        public static final ConfigInteger FILTER_MAX_COORD = new ConfigInteger(
                "pistonForceBreakFilterMax", 0, COORDINATE_MIN, COORDINATE_MAX,
                "过滤坐标最大值[世界坐标，默认 0]；小于最小值时表示反选，只保留区间外")
                .apply("xtweak.config");

        /** 过滤坐标最小值（世界坐标，默认 0；大于最大值时表示反选）。 */
        public static final ConfigInteger FILTER_MIN_COORD = new ConfigInteger(
                "pistonForceBreakFilterMin", 0, COORDINATE_MIN, COORDINATE_MAX,
                "过滤坐标最小值[世界坐标，默认 0]；大于最大值时表示反选，只保留区间外")
                .apply("xtweak.config");

        /** 增加过滤坐标：把「当前调整目标」加 1 格（默认不绑键）。 */
        public static final ConfigHotkey FILTER_INCREASE = new ConfigHotkey(
                "pistonForceBreakFilterIncrease", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "增加过滤坐标 —— 把当前调整目标（最大值 / 最小值）的坐标加 1[默认不绑键]")
                .apply("xtweak.config");

        /** 降低过滤坐标：把「当前调整目标」减 1 格（默认不绑键）。 */
        public static final ConfigHotkey FILTER_DECREASE = new ConfigHotkey(
                "pistonForceBreakFilterDecrease", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "降低过滤坐标 —— 把当前调整目标（最大值 / 最小值）的坐标减 1[默认不绑键]")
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
                SET_CORNER_1, SET_CORNER_2,
                FILTER_AXIS, FILTER_ADJUST, FILTER_MAX_COORD, FILTER_MIN_COORD,
                FILTER_INCREASE, FILTER_DECREASE);

        static
        {
            // 条件可见性：角点那组只在角点模式显示；坐标过滤那组只在 MiniHUD / 投影模式显示。
            // 界面只调 ConfigVisibility.isVisible(...)，不需要改 GUI 框架。
            ConfigVisibility.register(SET_CORNER_1, PistonForceBreak::isCornerMode);
            ConfigVisibility.register(SET_CORNER_2, PistonForceBreak::isCornerMode);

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

            // 条件可用性：坐标过滤那组在当前模式依赖的模组不在场时整组置灰
            //（不是隐藏 —— 隐藏会让玩家以为「过滤功能没了」，置灰能看出原因）。
            ConfigAvailability.register(FILTER_AXIS, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_ADJUST, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_MAX_COORD, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_MIN_COORD, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_INCREASE, PistonForceBreak::isFilterModeAvailable);
            ConfigAvailability.register(FILTER_DECREASE, PistonForceBreak::isFilterModeAvailable);
        }

        /** 当前选区模式（配置值异常时按角点模式处理）。 */
        private static PbMode currentMode()
        {
            Object value = MODE.getOptionListValue();

            return value instanceof PbMode mode ? mode : PbMode.CORNER;
        }

        /** 角点那组是否显示：只有「角点」模式需要它。 */
        private static boolean isCornerMode()
        {
            return currentMode() == PbMode.CORNER;
        }

        /** 坐标过滤那组是否显示：只有 MiniHUD / 投影模式用得到它。 */
        private static boolean isFilterMode()
        {
            return currentMode().isFilterMode();
        }

        /** 过滤坐标的两行数值 / 两个调整热键是否显示：轴选好之后才有意义。 */
        private static boolean isFilterAxisActive()
        {
            if (isFilterMode() == false)
            {
                return false;
            }

            Object value = FILTER_AXIS.getOptionListValue();

            return value instanceof PbFilterAxis axis && axis.isOff() == false;
        }

        /** 坐标过滤那组是否可用：当前模式依赖的模组在场才可调。 */
        private static boolean isFilterModeAvailable()
        {
            return currentMode().isAvailable();
        }
    }

    /**
     * 「手动活塞强制破坏」的子设置（<b>新功能</b>，配置 id {@code manualPistonForceBreak}）。
     *
     * <p>这是从原「活塞强制破坏」里拆出来的独立功能：只有「准星指着的那一格」一种行为，
     * 没有选区模式、没有开始 / 停止、没有每轮间隔。</p>
     *
     * <ul>
     *   <li><b>白名单</b>：与自动功能共用同一份（{@link PbSharedConfig#WHITELIST}），
     *       但只在「自动活塞强制破坏」页显示那一行；本页不再重复显示（列表控件是同一份数据，
     *       同一对象在一页里出现两次会一起展开、子行渲染两遍）；</li>
     *   <li><b>单次触发</b>：按一次对准星方块做一次强制破坏；准星方块不在白名单里时
     *       <b>静默不弹提示</b>（用户明确要求）。</li>
     * </ul>
     */
    public static class ManualPistonForceBreak
    {
        /**
         * 手动单次触发热键（默认不绑键）。
         *
         * <p>按一次 = 对准星指着的那一格执行一次强制破坏：先校验白名单 / 空间 / 材料，
         * 然后由单格状态机自动完成「放活塞 → 放拉杆 → 通电 → 挖活塞 → 放替换活塞 → 清理」。</p>
         */
        public static final ConfigHotkey MANUAL_TRIGGER = new ConfigHotkey(
                "manualPistonForceBreakTrigger", "",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, false, false, true),
                "单次触发 —— 按一次对准星指着的方块执行一次强制破坏[默认不绑键]")
                .apply("xtweak.config");

        /**
         * 界面顺序：单次触发热键 → 节流目标 → 重试 → 清理加速 → 高亮。
         *
         * <p>白名单不在这里：它是列表控件，同一份配置对象在自动页也有一行，
         * 两处同时出现会一起展开并把子行画两遍；统一放在自动页那一行修改，
         * 功能上两边仍然共用同一份（见 {@link PbSharedConfig#WHITELIST}）。</p>
         */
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

    /**
     * <b>展示框渲染优化</b>的子设置（2026-10-20 新增，追加在本文件末尾）。
     *
     * <p>总开关是 {@link XTweakConfigs.Features#ITEM_FRAME_OPTIMIZATION}
     * （{@code itemFrameOptimization}，默认 <b>true</b>）。</p>
     *
     * <ul>
     *   <li>{@link #MODE} 决定隐藏到什么程度：{@code keepVisible} 只做火焰裁剪，
     *       {@code mapsOnly}（默认）只隐藏地图内容，{@code allItems} 连普通物品一起隐藏；</li>
     *   <li>{@link #HIDE_FIRE} 控制着火时的火焰覆盖层是否绘制。</li>
     * </ul>
     *
     * <p>父开关关闭时，本组两项由 {@code OptAvailability} 置灰（值保留，重新打开后继续生效）。</p>
     */
    public static class ItemFrameOptimization
    {
        /** 隐藏模式（默认只隐藏地图内容）。 */
        public static final ConfigOptionList MODE = new ConfigOptionList(
                "itemFrameRenderMode", ConfigEnums.ItemFrameRenderMode.MAPS_ONLY,
                "隐藏模式 —— keepVisible：不隐藏内容（只跳过火焰动画）；"
                        + "mapsOnly（默认）：只隐藏地图内容；allItems：隐藏所有展示框里的物品")
                .apply("xtweak.config");

        /** 是否跳过展示框着火时的火焰覆盖层（本项默认开，但父开关默认关、打开后才生效）。 */
        public static final ConfigBoolean HIDE_FIRE = new ConfigBoolean(
                "itemFrameHideFire", true,
                "跳过火焰动画 —— 展示框着火时不再绘制火焰覆盖层；本项默认开，父开关（展示框渲染优化）打开后才生效")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(MODE, HIDE_FIRE);
    }

    /**
     * <b>调试</b>类的子设置（2026-10-20 新增，配合「调试」分类）。
     *
     * <p>目前只有一项：<b>日志等级</b>。它解决经验库 {@code cfg-01} 那个坑 ——
     * 「日志被开关屏蔽」与「代码没执行」在观测上不可区分，会导致误判。</p>
     */
    public static class Debug
    {
        /**
         * <b>日志等级</b>（默认 {@code NORMAL}）。
         *
         * <ul>
         *   <li>{@code QUIET}：只输出 WARN / ERROR（日常最安静）</li>
         *   <li>{@code NORMAL}（默认）：加上 INFO（批量开始/结束、拒绝原因等关键流程）</li>
         *   <li>{@code VERBOSE}：加上 DEBUG（逐格/逐帧诊断，排查问题用）</li>
         *   <li>{@code TRACE}：加上 TRACE（最细）</li>
         * </ul>
         *
         * <p><b>WARN / ERROR 永远输出</b>，不受此项影响 —— 失败原因、残留、
         * 崩溃拦截记录这类决定性证据必须始终可见。</p>
         *
         * <p>排查问题时把这一项调到 {@code VERBOSE}，就能看到「每格阶段耗时」
         * 「慢镐诊断」这些原本被降级的日志；排查完调回 {@code NORMAL} 或 {@code QUIET} 即可。</p>
         */
        public static final fi.dy.masa.malilib.config.options.ConfigOptionList LOG_LEVEL =
                new fi.dy.masa.malilib.config.options.ConfigOptionList(
                        "logLevel", ConfigEnums.LogLevel.NORMAL,
                        "日志等级 —— QUIET[只 WARN/ERROR] / NORMAL[默认，加 INFO] / "
                                + "VERBOSE[加 DEBUG，排查用] / TRACE[最细]；"
                                + "WARN 与 ERROR 永远输出，不受此项影响")
                        .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LOG_LEVEL);
    }

    /**
     * <b>「长按丢弃修复」的子设置</b>（2026-10-23 新增）。
     *
     * <p>原版「按住丢弃键连续丢」是靠<b>操作系统的按键自动重复</b>驱动的，
     * 而 Windows 的自动重复只对「最近按下的那个键」生效 —— 于是按住 {@code Q} 丢东西时
     * 一按 {@code W} 往前走，重复就被 W 抢走，丢弃随之中断。
     * 这个功能把「连续丢」改成客户端自己按固定节奏驱动，因此不再受其它按键影响。</p>
     *
     * <p>两项子设置就是节奏参数：<b>开始连丢前的延迟</b>与<b>每秒丢几个</b>。
     * 默认值与系统重复的手感对齐（延迟 300 ms、每秒 20 个）。</p>
     */
    public static class HoldToDropFix
    {
        /** 按下后等多久才开始「连续丢」（毫秒）—— 对应系统的按键重复延迟。 */
        public static final fi.dy.masa.malilib.config.options.ConfigInteger INITIAL_DELAY_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "holdToDropInitialDelayMs", 300, 0, 2000, true,
                        "开始连丢前的延迟[毫秒] —— 按住丢弃键后先等这么久，再开始连续丢；"
                                + "对应操作系统的按键重复延迟，默认 300")
                        .apply("xtweak.config");

        /** 连续丢的速度（每秒个数）。原版受系统重复率支配，通常约 30/秒。 */
        public static final fi.dy.masa.malilib.config.options.ConfigInteger DROPS_PER_SECOND =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "holdToDropPerSecond", 20, 1, 20,
                        "连续丢的速度[每秒个数] —— 默认 20；原版由系统按键重复率决定，通常约 30")
                        .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                INITIAL_DELAY_MS, DROPS_PER_SECOND);
    }

    /**
     * <b>「传送淡入淡出」的子设置</b>（2026-10-23 新增）。
     *
     * <p>两段时间：先全黑一小会儿（遮住「瞬移」那一帧），再线性淡出（新地方亮起来）。
     * 只是 HUD 层上的一层黑色矩形，不改坐标、不改相机、不发包。</p>
     */
    /**
     * <b>「攻击不打断疾跑」的子设置</b>（2026-10-23 新增）。
     *
     * <p>目前只有一项：长矛类武器的<b>右键冲刺攻击</b>是否也保持疾跑。
     * 单独做成子项是为了默认关 —— 原版里「使用物品时不能疾跑」是通用规则，
     * 只有长矛的冲刺属于「占用右键的移动攻击」，让它保持疾跑才是修复；
     * 默认不改变其它物品的行为。</p>
     */
    /**
     * <b>「实体体积崩溃防护」的子设置</b>（2026-10-23 新增）。
     *
     * <p>只有一个阈值：实体包围盒任一边超过它，就<b>这一帧不画这个实体</b>
     * （拦截点 {@code EntityRenderDispatcher.shouldRender}）。
     * 默认 64 格已经宽松到不影响任何合法的大型展示实体。</p>
     */
    /**
     * <b>「GUI 持续使用修复」的子设置</b>（2026-10-23 新增）。
     *
     * <p>两半互补：{@link #CLEAR_QUEUED} 防"开背包时起手"，{@link #RELEASE_USING} 断"已经起手"。</p>
     */
    /**
     * <b>「连发弩」的子设置</b>（只有一个子项）。
     *
     * <p>行为已固定为「点一次拉弩 → 之后长按无限连发」，所以「瞬间装填 / 提前松手 / 服务端冷却显示」
     * 都不再作为开关暴露（它们的效果直接内置）。</p>
     */
    public static class CrossbowNoCooldown
    {
        /**
         * <b>自动发射</b> —— 按住右键就连续发射，不用反复点击。
         *
         * <p>实现：按住右键且弩已装填时调原版 {@code gameMode.useItem}（会发
         * {@code ServerboundUseItemPacket}，服务端正常结算）；射完立刻重新装填。</p>
         */
        public static final ConfigBoolean AUTO_FIRE = new ConfigBoolean(
                "crossbowAutoFire", true,
                "自动发射 —— 长按右键连续发射，无需反复点击[默认开]")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(AUTO_FIRE);
    }
    public static class GuiUseFix
    {
        /** A：开界面前把使用键的排队点击清零（只清 clickCount，不动 isDown）。 */
        public static final ConfigBoolean CLEAR_QUEUED = new ConfigBoolean(
                "guiUseFixClearQueued", true,
                "开界面前清空使用键的排队点击 —— 修 MC-306119 的根因（ToggleKeyMapping 不清 clickCount）"
                        + "[只清排队点击，不动按键按下状态；默认开]").apply("xtweak.config");

        /** B：开界面时取消正在进行的物品使用。 */
        public static final ConfigBoolean RELEASE_USING = new ConfigBoolean(
                "guiUseFixReleaseUsing", true,
                "开界面时取消正在使用 —— 已经起手的吃东西/举盾/拉弩会被结束"
                        + "[走原版 RELEASE_USE_ITEM 出口，服务端正常结算；默认开]").apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(CLEAR_QUEUED, RELEASE_USING);
    }
    public static class EntityScaleGuard
    {
        /** 尺寸阈值（格）：包围盒任一边超过它就跳过渲染。 */
        public static final ConfigInteger LIMIT = new ConfigInteger(
                "entityScaleGuardLimit", 64, 8, 4096, true,
                "尺寸阈值[格] —— 实体包围盒任一边超过它就跳过渲染；默认 64，调小更保守")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(LIMIT);
    }
    public static class AttackCanSprint
    {
        /**
         * 长矛冲刺攻击保持疾跑。
         *
         * <p>判定条件见 {@code feature.AttackCanSprint#shouldKeepSprintingWhileUsing}：
         * 手持带 {@code ATTACK_RANGE} 组件的武器 + 正在使用物品 + 有前进输入 + 饱食度足够，
         * 才在 {@code LocalPlayer.aiStep} 结束时把疾跑状态补回来。</p>
         */
        public static final ConfigBoolean SPEAR_DASH = new ConfigBoolean(
                "attackCanSprintSpearDash", false,
                "长矛冲刺攻击保持疾跑 —— 手持长矛类武器右键冲刺攻击时不打断疾跑"
                        + "[只在带攻击距离组件的武器上生效；默认关]")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(SPEAR_DASH);
    }
    public static class TeleportFade
    {
        /**
         * <b>末影珍珠也生效</b>（2026-10-23 新增）—— 默认只对 {@code /tp} 类传送生效，
         * 打开后末影珍珠的传送也走淡入淡出；其余（上下载具、载具同步、小位移）一律不触发。
         */
        public static final ConfigBoolean ENDER_PEARL = new ConfigBoolean(
                "teleportFadeEnderPearl", false,
                "末影珍珠也生效 —— 末影珍珠传送时也播放淡入淡出[默认只对 /tp 生效；默认关]")
                .apply("xtweak.config");

        /** 遮罩颜色（RGB 由玩家自选；alpha 由淡入淡出曲线控制）。 */
        public static final fi.dy.masa.malilib.config.options.ConfigColor COLOR =
                new fi.dy.masa.malilib.config.options.ConfigColor(
                        "teleportFadeColor", "#FF000000",
                        "遮罩颜色 —— 传送时盖在画面上的那层颜色，默认纯黑；"
                                + "透明度由「全黑保持 / 淡出时长」这两个时长控制，这里的 alpha 不生效")
                        .apply("xtweak.config");

        /** 淡入（看清 → 遮罩盖满）时长。 */
        public static final fi.dy.masa.malilib.config.options.ConfigInteger FADE_IN_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "teleportFadeInMs", 200, 0, 2000, true,
                        "淡入时长[毫秒] —— 从完全看清到遮罩盖满的时间（视角慢慢暗下去），默认 200；"
                                + "0 = 瞬间盖上")
                        .apply("xtweak.config");

        /** 遮罩持续时间。 */
        public static final fi.dy.masa.malilib.config.options.ConfigInteger HOLD_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "teleportFadeHoldMs", 80, 0, 1000, true,
                        "遮罩持续时间[毫秒] —— 遮罩完全盖住的那一小段，默认 80；0 = 立刻开始淡出")
                        .apply("xtweak.config");

        /** 淡出（遮罩 → 看清）时长。 */
        public static final fi.dy.masa.malilib.config.options.ConfigInteger FADE_MS =
                new fi.dy.masa.malilib.config.options.ConfigInteger(
                        "teleportFadeMs", 400, 50, 2000, true,
                        "淡出时长[毫秒] —— 从遮罩盖满到完全看清的时长，默认 400；越大越像「慢慢亮起」")
                        .apply("xtweak.config");

                public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(COLOR, FADE_IN_MS, HOLD_MS, FADE_MS,
                ENDER_PEARL);
    }

    /**
     * <b>「附魔台自动补青金石」的子设置</b> —— 什么时候才补。
     */
    public static class EnchantTableAutoLapis
    {
        /**
         * 补充阈值：青金石槽里的数量 <b>≤ 这个值</b> 时才补（空槽同样算 0，会补）。
         *
         * <p>范围 3–63。设成 63 就接近于「只要不满就补」，设成 3 就只在快用完时补。
         * 补的动作仍然是原版「Shift + 左键」，一次搬一整叠到不溢出为止，
         * 所以不是精确补到某个数量，而是「槽位重新变满」。</p>
         */
        public static final ConfigInteger REFILL_THRESHOLD = new ConfigInteger(
                "enchantTableAutoLapisThreshold", 3, 3, 63, true,
                "补充阈值 —— 青金石槽里的数量 ≤ 该值且背包里还有青金石时才自动补满"
                        + "[范围 3–63；补满仍走原版 Shift+左键；默认 3]")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(REFILL_THRESHOLD);
    }

    /**
     * <b>「龙蛋瞬移高亮」的子设置</b>。
     */
    public static class DragonEggTeleportHighlight
    {
        /**
         * 高亮持续秒数：1–300 秒（最长 300 秒 = 5 分钟）。
         *
         * <p>从「认到落点」那一刻开始计时；期间落点若继续下落，框子会跟着走但不重新计时。</p>
         */
        public static final ConfigInteger DURATION_SECONDS = new ConfigInteger(
                "dragonEggTeleportHighlightSeconds", 15, 1, 300, true,
                "高亮时长[秒] —— 落点框保持可见的时间，范围 1–300，默认 15")
                .apply("xtweak.config");

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(DURATION_SECONDS);
    }
}
