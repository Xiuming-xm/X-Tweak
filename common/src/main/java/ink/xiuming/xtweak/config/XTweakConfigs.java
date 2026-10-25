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
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedRequired;
import ink.xiuming.xtweak.options.ConfigBooleanHotkeyedWithSettings;
import ink.xiuming.xtweak.options.ConfigBooleanWithSettings;
import ink.xiuming.xtweak.options.ConfigGroup;

/**
 * 全部配置定义。
 *
 * <p>i18n 约定：所有选项调用 {@code .apply("xtweak.config")} 后会生成三个语言键 ——
 * {@code .comment.} / {@code .prettyName.} / <b>{@code .name.}</b>（GUI 标题用的就是这个
 * {@code name} 键，因为 malilib 的 {@code ConfigBase.TRANSLATED_NAME_KEY == "name"}）。</p>
 */
public class XTweakConfigs
{
    public static final String PREFIX = "xtweak.config";

    public static class Generic
    {
        public static final ConfigHotkey OPEN_CONFIG_GUI = new ConfigHotkey(
                "openConfigGui", "X,T",
                KeybindSettings.create(KeybindSettings.Context.INGAME, KeyAction.PRESS, false, true, false, true),
                "打开 X-Tweak 配置界面"
        ).apply(PREFIX);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(OPEN_CONFIG_GUI);
    }

    /**
     * HUD 编辑界面的快捷键 —— 放在「通用」页，玩家可以自己改。
     *
     * <p>这些键只在 {@code HudEditScreen} 打开时生效：编辑界面直接比对按键，
     * 不依赖全局热键回调。ESC 固定是「保存并退出」，不在这里、也不可改。</p>
     *
     * <p>「按住关闭吸附」的默认键是 Alt：它是<b>按住</b>语义，不是按一下切换。</p>
     */
    public static class HudEditing
    {
        private static final KeybindSettings GUI_SETTINGS = KeybindSettings.create(
                KeybindSettings.Context.GUI, KeyAction.PRESS, false, false, false, false, true);

        /** 保存并退出（默认空：ESC 已经固定做这件事）。 */
        public static final ConfigHotkey SAVE_AND_EXIT = new ConfigHotkey(
                "hudEditSaveAndExit", "", GUI_SETTINGS,
                "保存并退出 —— 编辑界面里保存当前布局并回到游戏（ESC 固定执行同一动作）")
                .apply(PREFIX);

        /** 取消并退出（默认空）：放弃本次编辑，恢复打开界面时的布局。 */
        public static final ConfigHotkey CANCEL = new ConfigHotkey(
                "hudEditCancel", "", GUI_SETTINGS,
                "取消并退出 —— 放弃本次编辑，恢复打开编辑界面时的布局")
                .apply(PREFIX);

        /** 重置当前组件。 */
        public static final ConfigHotkey RESET = new ConfigHotkey(
                "hudEditReset", "R", GUI_SETTINGS,
                "重置当前组件 —— 回到默认位置与 1.00× 缩放")
                .apply(PREFIX);

        /** 撤销（会话内）。 */
        public static final ConfigHotkey UNDO = new ConfigHotkey(
                "hudEditUndo", "LEFT_CONTROL,Z", GUI_SETTINGS,
                "撤销 —— 回退上一步移动 / 缩放（只在本次编辑会话内有效）")
                .apply(PREFIX);

        /** 显示 / 隐藏网格。 */
        public static final ConfigHotkey TOGGLE_GRID = new ConfigHotkey(
                "hudEditToggleGrid", "G", GUI_SETTINGS,
                "网格开关 —— 显示 / 隐藏 8 像素对齐网格")
                .apply(PREFIX);

        /** 显示 / 隐藏对齐线。 */
        public static final ConfigHotkey TOGGLE_GUIDES = new ConfigHotkey(
                "hudEditToggleGuides", "L", GUI_SETTINGS,
                "对齐线开关 —— 显示 / 隐藏对齐参考线与吸附")
                .apply(PREFIX);

        /** 显示 / 隐藏原版 HUD 参考框。 */
        public static final ConfigHotkey TOGGLE_VANILLA = new ConfigHotkey(
                "hudEditToggleVanilla", "V", GUI_SETTINGS,
                "原版参考框开关 —— 显示 / 隐藏快捷栏、聊天栏等只读对齐目标")
                .apply(PREFIX);

        /** 按住临时关闭吸附。 */
        public static final ConfigHotkey SNAP_OFF = new ConfigHotkey(
                "hudEditSnapOff", "LEFT_ALT", GUI_SETTINGS,
                "临时关闭吸附 —— 按住此键拖动时不做任何对齐吸附，便于精细摆放")
                .apply(PREFIX);

        /** 「通用」页里的折叠分组：没有总开关，只有这些快捷键。 */
        public static final ConfigGroup GROUP = new ConfigGroup(
                "hudEditing",
                "HUD 编辑界面 —— 拖动 / 缩放手柄时的快捷键（ESC 固定保存并退出，不可改）",
                java.util.List.<IConfigBase>of(SAVE_AND_EXIT, CANCEL, RESET, UNDO,
                        TOGGLE_GRID, TOGGLE_GUIDES, TOGGLE_VANILLA, SNAP_OFF))
                .apply(PREFIX);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(GROUP);
    }

    /**
     * 功能列表 —— 正式的模组功能都在这里。
     */
    public static class Features
    {
        /**
         * 全向移动：允许朝任意方向冲刺。
         *
         * <p>子设置分两级（见 {@link PersonalConfig.MultiDirectionalMovement}）：不作弊（默认）时
         * 全方向速度统一为原版 1.0，界面上不显示任何速度数值项；打开子设置里的
         * 「作弊模式」后才会出现「类型」选择 —— <b>全向设置</b>（一个数值作用于所有方向）
         * 或 <b>独立方向设置</b>（每个方向单独调），两套数值各自保存、互不影响。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings MULTI_DIRECTIONAL_MOVEMENT = new ConfigBooleanHotkeyedWithSettings(
                "multiDirectional", false, "", PersonalConfig.MultiDirectionalMovement.OPTIONS,
                "全向移动 —— 允许朝侧向 / 后退 / 斜向冲刺").apply(PREFIX);

        /** 自由破坏：切换工具时不重置正在破坏的方块进度。 */
        public static final ConfigBooleanHotkeyed BREAK_FREE = new ConfigBooleanHotkeyed(
                "breakFree", false, "",
                "自由破坏 —— 切换工具时继续保持对方块的破坏").apply(PREFIX);

        /** 解除船上乘客的视角旋转限制。 */
        public static final ConfigBooleanHotkeyed BOAT_VIEW_360 = new ConfigBooleanHotkeyed(
                "boatFreeView", false, "",
                "解除船转向视角限制 —— 在船上自由观察").apply(PREFIX);

        /** 堆叠实体渲染：同类实体只渲染一个（参考 half 的实体聚合）。 */
        public static final ConfigBooleanHotkeyedWithSettings STACK_RENDER = new ConfigBooleanHotkeyedWithSettings(
                "entityStacking", false, "", PersonalConfig.EntityStackConfig.OPTIONS,
                "堆叠同类型实体渲染，减少卡顿").apply(PREFIX);

        /** 简易实体视线：F3+B 时把实体视线由箭头改为纯线条。 */
        public static final ConfigBooleanHotkeyed ENTITY_EYE_LINE = new ConfigBooleanHotkeyed(
                "entityEyeLine", false, "",
                "简易实体视线 —— F3+B 显示碰撞箱时，视线只画线不画箭头").apply(PREFIX);

        /** 夜视平滑淡出（参考 half）。 */
        public static final ConfigBooleanHotkeyedWithSettings NIGHT_VISION_FADE = new ConfigBooleanHotkeyedWithSettings(
                "nightVisionFade", false, "", PersonalConfig.NightVisionFade.OPTIONS,
                "夜视平滑淡出 —— 夜视结束前亮度平滑降低而不是瞬间变暗").apply(PREFIX);

        /** 截图复制到剪贴板（参考 half）。 */
        public static final ConfigBooleanHotkeyed SCREENSHOT_TO_CLIPBOARD = new ConfigBooleanHotkeyed(
                "screenshotToClipboard", false, "",
                "截图复制到剪贴板 —— 截图后自动把图片放进系统剪贴板").apply(PREFIX);

        /** 快速界面滚动（参考 half）。 */
        public static final ConfigBooleanHotkeyedWithSettings FAST_SCROLLING = new ConfigBooleanHotkeyedWithSettings(
                "fasterGuiScrolling", false, "", PersonalConfig.FasterGuiScrolling.OPTIONS,
                "快速界面滚动 —— 滚轮一次滚动多行").apply(PREFIX);

        /** 命令无需确认。 */
        public static final ConfigBooleanHotkeyed NO_COMMAND_CONFIRM = new ConfigBooleanHotkeyed(
                "noCommandConfirm", false, "",
                "命令无需确认 —— 执行 /kill 之类的命令时不再弹出确认").apply(PREFIX);

        /** 准星像素偏移修复。 */
        public static final ConfigBooleanHotkeyed CENTERED_CROSSHAIR = new ConfigBooleanHotkeyed(
                "centeredCrosshair", false, "",
                "准星像素偏移修复 —— 让准星真正居中，消除像素偏移").apply(PREFIX);

        /** 客户端收割 —— 右键成熟作物直接收割并补种（Client-Harvest）。 */
        public static final ConfigBooleanHotkeyedWithSettings CLIENT_HARVEST = new ConfigBooleanHotkeyedWithSettings(
                "clientHarvest", false, "", PersonalConfig.ClientHarvest.OPTIONS,
                "客户端收割 —— 右键成熟的作物即可直接收割并补种").apply(PREFIX);

        /**
         * 模组列表滚动位置记忆（参考 模组列表记忆，按需求只保留滚动位置记忆）。
         *
         * <p>用 {@link ConfigBooleanHotkeyedRequired}：本功能必须在 ModMenu 装了之后才有意义。
         * 这样没装 ModMenu 时配置项会变红、按钮压不回 true、{@code getBooleanValue()} 恒为 false，
         * 与 {@code xtweak-modmenu.mixins.json} 的 {@code required = false} 一起构成双重保险。</p>
         *
         * <p>注：{@code ConfigBooleanHotkeyedRequired.apply()} 继承来的返回类型是
         * {@code ConfigBooleanHotkeyedWithSettings}，直接链式调用会泛型不匹配，
         * 所以这里用匿名子类在构造末尾自己 {@code apply(PREFIX)}
         * （沿用同文件 {@code Instance.ConfigHotkeyedExampleGroup} 的写法）。</p>
         */
        public static final ConfigBooleanHotkeyedRequired MOD_LIST_MEMORY = new ConfigBooleanHotkeyedRequired(
                "modListScrollMemory", false, "", ImmutableList.of(),
                "模组列表滚动位置记忆 —— 重新打开模组列表时恢复上次的滚动位置",
                "modmenu")
        {
            {
                this.apply(PREFIX);
            }
        };

        /**
         * 步高增强 —— 直接改写 STEP_HEIGHT 属性（本工程既有做法 的 {@code movement/Step.java}）。
         *
         * <p>只改 {@code Minecraft.player} 的实体属性，不注入 {@code Entity.maxUpStep()}：
         * 服务端不重算玩家物理，因此不会出现“客户端上去了、服务端眼里你在墙里”的偏差。</p>
         *
         * <p>子设置里有一个「作弊模式」决定步高能不能调：关（默认）时步高被<b>强制锁定</b>在
         * <b>1.0 格</b>，而且「步高（格）」那一行会变灰、不可编辑（需求 #5）；
         * 打开后恢复可编辑，上限 <b>5.0 格</b>。默认值 1.0 正好能一步跨上一整格
         * （也就等于非作弊时的锁定值）。作弊档里切换只按上限钳制，不会把玩家设的值重置成默认
         * （见 {@code 本功能}）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings STEP_HEIGHT = new ConfigBooleanHotkeyedWithSettings(
                "stepHeight", false, "", PersonalConfig.StepHeight.OPTIONS,
                "步高增强 —— 直接改写 STEP_HEIGHT 属性，让你一步跨上更高的台阶（原版 0.6，默认 1.0）；"
                        + "不开启子设置里的「作弊模式」时步高锁定为 1.0、这一项不可调整，开启后可调（上限 5.0）").apply(PREFIX);

        /**
         * 额外攀爬 —— 贴着方块时像爬梯子一样上升。
         *
         * <p>默认只对子设置里的方块列表生效（原版全部栅栏 / 栅栏门 / 墙 / 铁链 + 末地烛）；
         * 打开子设置里的「全类型攀爬」后任何方块都能爬，其子项「跳跃后攀爬」可把自动上升
         * 改成需要主动按跳跃键。不改动原版可攀爬标签。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings EXTRA_CLIMBABLE = new ConfigBooleanHotkeyedWithSettings(
                "extraClimbable", false, "", PersonalConfig.ExtraClimbable.OPTIONS,
                "额外攀爬 —— 贴着方块时像藤蔓一样往上爬；不改动原版可攀爬标签").apply(PREFIX);

        /**
         * 攀爬加速 —— 在梯子 / 藤蔓 / 脚手架上主动上爬时更快
         * （曲线思路沿用 better-climbing，注入点换成更稳的 {@code handleOnClimbable} RETURN）。
         */
        public static final ConfigBooleanHotkeyedWithSettings CLIMB_ACCELERATION = new ConfigBooleanHotkeyedWithSettings(
                "climbAcceleration", false, "", PersonalConfig.ClimbAcceleration.OPTIONS,
                "攀爬加速 —— 在梯子 / 藤蔓 / 脚手架上一路加速上爬（3 秒爬满，不吃掉跳跃）").apply(PREFIX);

        /**
         * 经过可攀爬方块不减速 —— 取消 {@code handleOnClimbable} 里 ±0.15 的水平限速。
         *
         * <p>better-climbing 只拦到了 x 轴那一次 clamp，是半成品；本实现把 x/z 两次一起解除。</p>
         */
        public static final ConfigBooleanHotkeyed CLIMBABLE_NO_SLOWDOWN = new ConfigBooleanHotkeyed(
                "climbableNoSlowdown", false, "",
                "经过可攀爬方块不减速 —— 取消 ±0.15 的水平速度限制（x/z 两轴都取消，蹲下时保持原版）").apply(PREFIX);

        /**
         * 攻击不打断疾跑（实现要点见类注释）。
         *
         * <p>1.21.11 的注入点已从 {@code Player.attack} 挪到
         * {@code Player.causeExtraKnockback}（javap 实测），用 {@code @Redirect} 顶替
         * MixinExtras 的 {@code @WrapWithCondition}。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ATTACK_CAN_SPRINT = new ConfigBooleanHotkeyedWithSettings(
                "attackCanSprint", false, "", PersonalConfig.AttackCanSprint.OPTIONS,
                "攻击不打断疾跑 —— 挥刀后继续保持疾跑（本地不打断，并补发 START_SPRINTING 让服务端也知道你仍在疾跑）；"
                        + "子项可让长矛类武器的右键冲刺攻击同样保持疾跑（默认关）").apply(PREFIX);

        /**
         * 浅水游泳（实现要点见类注释）。
         *
         * <p><b>不做任何服务端同步</b>：MC 没有 C2S 姿态/游泳包，服务端的
         * {@code updateSwimming()} 仍按 {@code isUnderWater()} 判定，所以一格水里的伪游泳
         * 服务端永远不认。子设置里有一个「更激进」开关，只是放宽本地进入条件。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings SHALLOW_SWIMMING = new ConfigBooleanHotkeyedWithSettings(
                "shallowSwimming", false, "", PersonalConfig.ShallowSwimming.OPTIONS,
                "浅水游泳 —— 一格深的水里也能进入游泳姿态。伪游泳状态，需玩家处于真实2格水中才能自动进入真实游泳状态").apply(PREFIX);

        /**
         * 自由泳（实现要点见类注释）。
         *
         * <p>依赖「浅水游泳」置起来的本地游泳状态才能在水面生效。</p>
         */
        public static final ConfigBooleanHotkeyed FREESTYLE = new ConfigBooleanHotkeyed(
                "freestyle", false, "",
                "自由泳 —— 浮在水面游泳时不再被水的浮力上下颠（依赖「浅水游泳」的本地状态）").apply(PREFIX);

        /**
         * 按钮黏连修复（1.1.0 版）。
         *
         * <p>修原版 <b>MC-259387</b>（自 1.19.4 起）：GUI 按钮 / 滑块点击后会一直保持
         * 焦点状态不放，导致按钮画成「被选中」的样子，并且鼠标释放事件只投递给焦点控件
         * 而不是鼠标底下的控件。本开关在交互处理完成后把焦点清掉。</p>
         *
         * <p>实现见 {@code 本功能} ——
         * 原实现走 Fabric API 的 {@code ScreenMouseEvents}，这里改成纯 Mixin 注入
         * {@code ContainerEventHandler} 的两个 default 方法（{@code Screen} 并未覆写它们，
         * Mixin 不跨继承链，详见该 mixin 的类注释）。</p>
         */
        public static final ConfigBooleanHotkeyed BUTTON_FIX = new ConfigBooleanHotkeyed(
                "buttonFix", false, "",
                "按钮黏连修复 —— 按钮/滑块点击后自动清掉焦点，不再一直黏在选中状态（修 MC-259387）").apply(PREFIX);

        /**
         * 禁用资源包兼容性检查。
         *
         * <p>1.21.11 里「是否不兼容」只有一处源头：枚举
         * {@code net.minecraft.server.packs.repository.PackCompatibility#isCompatible()}。
         * 本开关打开后把它的返回值钉成 true，原版的红色「不兼容」高亮、
         * 「不兼容的包点不动」以及启用前的确认框都会消失。</p>
         *
         * <p>只影响客户端界面与 {@code Options} 里的记录，<b>不改变任何包的实际加载结果</b>，
         * 也不发送任何网络包（原版本来就不禁止启用不兼容的包，只是要先确认一次）。
         * 注入点与调用点全部用 1.21.11 官方映射 jar 的 {@code javap -p -c} 核对过，
         * 详见 {@code 本功能}。</p>
         */
        public static final ConfigBooleanHotkeyed NO_PACK_COMPAT_CHECK = new ConfigBooleanHotkeyed(
                "skipPackCompatCheck", false, "",
                "禁用资源包兼容性检查 —— 不再因为 pack_format 不匹配而标红 / 弹确认框，资源包可以直接启用").apply(PREFIX);

        /**
         * 掉落物形式 —— 把掉落物的渲染表现从原版换成「物理掉落物」或「2D 掉落物」。
         *
         * <p>两条技术路线合成一个开关，由子设置
         * {@link PersonalConfig.ItemEntityStyle#MODE}（配置名 {@code dropStyleMode}）
         * 二选一：</p>
         * <ul>
         *   <li><b>物理掉落物</b> —— 自转角度与成堆排布都自己算。</li>
         *   <li><b>2D 掉落物</b> —— 让掉落物始终正对镜头，并省掉侧面那一层。</li>
         * </ul>
         *
         * <p><b>关闭总开关时全部回到原版</b>：所有 mixin 在入口处直接放行，
         * 不 push/pop {@code PoseStack}、不写实体角度、不替换四边形列表。</p>
         *
         * <p>实现见 {@link DropStyleManager}、
         * {@link ItemEntityPhysicsSubmitor} 与
         * {@code xtweak-common.mixins.json} 里注册的 7 个 {@code ItemEntity*} mixin
         * （5 个注入 + 2 个 {@code @Accessor}）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ITEM_ENTITY_STYLE = new ConfigBooleanHotkeyedWithSettings(
                "dropStyle", false, "", PersonalConfig.ItemEntityStyle.OPTIONS,
                "掉落物形式 —— 让掉落物像真实物体一样翻滚（物理），或始终正对镜头并省掉侧面（2D）").apply(PREFIX);

        /**
         * 美西螈桶显示修复。
         *
         * <h2>它修的是什么</h2>
         *
         * <p>原版 1.21.11 的 {@code assets/minecraft/items/axolotl_bucket.json} 只有一句
         * {@code {"type": "minecraft:model", "model": "minecraft:item/axolotl_bucket"}} ——
         * <b>不管桶里装的是哪只美西螈，图标都长一样</b>（实测解包 1.21.11 客户端 jar 确认）。
         * 本功能按桶里的「品种」和「是否幼年」换成对应图标。</p>
         *
         * <h2>派发结构依据</h2>
         *
         * <p>1.21.11 上跑通的派发结构（{@code condition} + {@code select}）可提炼出
         * 三条关键结论：</p>
         * <ol>
         *   <li>「幼年」是 {@code ConditionalItemModelProperty}（布尔），读
         *       {@code BUCKET_ENTITY_DATA} 的 NBT 键 {@code "Age"}，判定 {@code Age &lt; 0}；</li>
         *   <li>它把属性注册在 {@code ConditionalItemModelProperties.ID_MAPPER} 上
         *       （本模组改成 mixin 注入同一个 {@code bootstrap()} 的 TAIL）；</li>
         * </ol>
         * <p>本模组据此把原来的两层 {@code range_dispatch} 改成同一结构
         * （{@code condition} + {@code select}），细节见
         * {@link AxolotlIconVariantsModel} 的类注释第二节。</p>
         *
         * <h2>配置项</h2>
         *
         * <p>本模组保留自己的总开关 + 一个子设置，见
         * {@link PersonalConfig.AxolotlIconVariants#BABY}「幼年是否单独图标」；
         * 品种那一维固定为只放行原版 5 个品种，是恒定行为、没有开关。</p>
         *
         * <p>「把桶画小一圈」那种全局缩小包本模组没有实现，
         * 因为本模组的资产是「每个品种一套完整贴图」，再叠一个全局缩小包会与
         * 用户自己的材质包抢同一张图。</p>
         *
         * <h2>关闭总开关时</h2>
         *
         * <p>品种属性恒返回 {@code null}、幼年条件属性恒返回 {@code false}，
         * 派发分别落到 {@code select} 的 {@code fallback} 与 {@code condition} 的
         * {@code on_false}（其内层又是同一个 {@code fallback}），两者都指向
         * {@code minecraft:item/axolotl_bucket}，<b>渲染结果与不装本模组逐像素一致</b>
         * （原版 item 定义虽然被本模组的资源覆盖了，但输出等价，
         * 因为资源包覆盖本身是不可撤销的，属于数据驱动模型体系的固有代价）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings AXOLOTL_BUCKET_FIX = new ConfigBooleanHotkeyedWithSettings(
                "axolotlVariants", false, "", PersonalConfig.AxolotlIconVariants.OPTIONS,
                "美西螈桶显示修复 —— 美西螈桶按桶里那只的品种与是否幼年显示对应图标，"
                        + "不再全都是同一张蓝图").apply(PREFIX);

        /**
         * 强制关闭加载屏幕。
         *
         * <h2>目标版本</h2>
         *
         * <p>本工程固定按 <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写
         * （更新版本已经换到 {@code GuiGraphicsExtractor} / {@code extractRenderState} /
         * {@code com.mojang.renderpearl.api.*} 那一套新 API，在 1.21.11 上编译不过）。</p>
         *
         * <h2>它能让你少等什么</h2>
         *
         * <p>三类界面：</p>
         * <ol>
         *   <li><b>资源包加载界面</b>（{@code LoadingOverlay}）—— 原版强制 0.5s 淡入 + 1s 淡出，
         *       与资源实际加载耗时无关；跳过它等于「资源好了就立刻进游戏」。</li>
         *   <li><b>世界加载界面</b>（{@code LevelLoadingScreen}，「加载地形中」）——
         *       非首次进入世界时整个不画。</li>
         *   <li><b>服务器重配置界面</b>（{@code ServerReconfigScreen}）——
         *       换成一张进服前截图的桥接界面，连接照常在后台推进。</li>
         * </ol>
         *
         * <h2>配置项</h2>
         *
         * <p>本实现提供总开关 + 三个子设置，见
         * {@link PersonalConfig.ForceCloseLoadingScreen}。
         * 其中<b>世界切换</b>那一条默认关闭，因为它在网络慢时会
         * （纯视觉地）让你看到自己穿墙下坠。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>四个 mixin，全部注册在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里
         * （专用服务端不会加载，双重保证纯客户端）：</p>
         * <ul>
         *   <li>{@link ink.xiuming.xtweak.mixin.SkipLoadingOverlayMixin} ——
         *       {@code LoadingOverlay}（class）</li>
         *   <li>{@link ink.xiuming.xtweak.mixin.ForceCloseLevelLoadingScreenMixin} ——
         *       {@code LevelLoadingScreen}（class）</li>
         *   <li>{@link ink.xiuming.xtweak.mixin.ForceCloseMinecraftLoadingMixin} ——
         *       {@code Minecraft}（class）</li>
         *   <li>{@link ink.xiuming.xtweak.mixin.ForceCloseMouseHandlerLoadingMixin} ——
         *       {@code MouseHandler}（class）</li>
         * </ul>
         *
         * <p>四个目标的 class/interface 身份都用 1.21.11 官方映射 jar 的 {@code javap -p} 确认过，
         * <b>全部是 class</b>，因此 mixin 类可以（也必须）写成 class。
         * 逻辑放在 {@link SkipLoadingScreenManager}
         * 与两个桥接界面类里。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings FORCE_CLOSE_LOADING_SCREEN = new ConfigBooleanHotkeyedWithSettings(
                "skipLoadingScreen", false, "", PersonalConfig.ForceCloseLoadingScreen.OPTIONS,
                "强制关闭加载屏幕 —— 资源重载完立刻关掉加载界面（不再等原版强制的淡入淡出），"
                        + "并可选择隐藏世界切换与服务器重配置界面；纯客户端，不影响服务端行为").apply(PREFIX);

        /**
         * 更精细的显示生命值（1.1.1-1.21.11）。
         *
         * <h2>它修的是什么</h2>
         *
         * <p>原版血量条只有「整颗 / 半颗」两档：{@code Gui.renderHearts} 用
         * {@code boolean bl5 = x + 1 == m} 决定最后一颗心要不要画半颗
         * （javap 实测），
         * 所以 7.0 点血与 7.9 点血看起来完全一样。本功能把最后一颗心按
         * {@code (health % 2) / 2} 的比例<b>裁切</b>显示 —— 每颗心 7 档
         * （1 个贴图像素一档；心形贴图的内容只占第 1~7 列，实测见
         * {@link PreciseHeartRenderer} 类注释第 3 节），
         * 7.3 点血就是「3 颗整心 + 0.65 颗」。</p>
         *
         * <h2>实现怎么做的</h2>
         *
         * <p>另一条路子要付出
         * 「自建 {@code RenderPipeline} + 81 位掩码片元着色器 + AccessWidener
         * + MixinExtras 的 {@code @WrapOperation}/{@code @ModifyExpressionValue}」的代价，
         * 目的是支持玩家自定义的任意像素填充图案。X-Tweak 的 common 子项目没有 MixinExtras，
         * 而且这里只需要「按比例显示」这一件事，于是换成纯 Mixin 的等价手段：
         * 在 {@code GuiGraphics.blitSprite} 外面套一层
         * {@code enableScissor}/{@code disableScissor} 硬切边 ——
         * 1.21.9+ 的渲染状态自带 {@code scissorArea} 字段
         * （{@code BlitRenderState} 的第 13 个分量，且 {@code GuiGraphics.submitBlit}
         * 会把当前 scissor 栈顶写进去），所以裁切照样跟着批量渲染生效。
         * 硬切边与原版「半颗心 = 50% 处硬切」的表现一致。</p>
         *
         * <p><b>两个注入目标都是 class</b>（{@code Gui}、{@code GuiGraphics}，
         * 已用 1.21.11 官方映射 jar 的 {@code javap -p} 逐个确认），
         * 所以两个 mixin 都写成 class：
         * {@link ink.xiuming.xtweak.mixin.PreciseHeartGuiMixin}（登记坐标与比例）
         * 与 {@link ink.xiuming.xtweak.mixin.PreciseHeartGraphicsMixin}（落实裁切），
         * 逻辑在 {@link PreciseHeartRenderer}。</p>
         *
         * <p>子设置见 {@link PersonalConfig.PreciseHeartBar}：是否也处理吸收（金黄）心、
         * 以及剩余量极少时的最小可见宽度。关闭总开关时两个 mixin 在入口直接返回，
         * 绘制路径与不装本模组逐像素一致。纯客户端：只读客户端玩家自己的
         * {@code getHealth()/getAbsorptionAmount()}，不发包、不改服务端任何逻辑。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings PARTIAL_HEARTS = new ConfigBooleanHotkeyedWithSettings(
                "preciseHearts", false, "", PersonalConfig.PreciseHeartBar.OPTIONS,
                "更精细的显示生命值 —— 最后一颗心按实际剩余比例显示，不再只有整颗 / 半颗两档").apply(PREFIX);

        /**
         * 连接方块轮廓。
         *
         * <h2>实现形态</h2>
         *
         * <p>连通规则引擎用 1.21.11 官方映射重写（渲染注入点无论如何都得按这一套来写），
         * 规则与渲染两半都放在本工程里：</p>
         *
         * <ul>
         *   <li>连通规则引擎与轮廓合并算法都在 {@link MergedBlockOutlines}，</li>
         *   <li>渲染注入点见 {@link ink.xiuming.xtweak.mixin.OutlineMergeMixin}。</li>
         * </ul>
         *
         * <h2>实现机制</h2>
         *
         * <p>把相邻方块的 {@code VoxelShape} 用 {@code Shapes.joinUnoptimized(a, b, BooleanOp.OR)}
         * 求并集再 {@code optimize()}，用并集<b>替换</b>准星那一格的轮廓去画。因为
         * {@code ShapeRenderer.renderShape} 遍历的是 {@code VoxelShape.forAllEdges}，
         * 相邻两盒共享的内部棱边只属于一个实心体素，于是内部边线自然消失。</p>
         *
         * <p>「哪些方块算连通」<b>不按方块类型猜，而是完全数据驱动</b>：读资源包
         * {@code assets/<ns>/规则 JSON}（{@code Reload.OutlineRule}，
         * 每条规则含
         * {@code blocks} / {@code blockstates} / {@code directions} / {@code connecting_blocks} /
         * {@code connecting_blockstates} 五个字段，值里可以写方块名、{@code #标签}、
         * {@code !否定项} 以及 {@code /same} / {@code /!same} / {@code /state:属性+1} /
         * {@code /state:属性+opposite} 这套自研 DSL
         * （判定逐条实现在 {@link MergedBlockOutlines}）。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>{@link ink.xiuming.xtweak.mixin.OutlineMergeMixin} ——
         * {@code @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)}
         * 后自己调 {@code ShapeRenderer.renderShape(...)} 并 {@code ci.cancel()}。</p>
         *
         * <h2>本实现的差异</h2>
         *
         * <p>1.21.9+ 是 <b>RenderState 制</b>：注入目标仍是同一个
         * {@code LevelRenderer.renderHitOutline}（<b>目标是 class</b>，javap 实测），
         * 但签名从 1.21.4 的 10 个参数变成 8 个 ——
         * {@code (PoseStack, VertexConsumer, double, double, double, BlockOutlineRenderState, int, float)}，
         * {@code Entity} / {@code BlockPos} / {@code BlockState} 三个参数被收进了
         * {@code BlockOutlineRenderState}（记录分量 {@code comp_4932} 起）。
         * {@code ShapeRenderer.renderShape} 多了第 8 个 {@code float} 行宽参数，
         * 但它是 {@code public static}，<b>因此本实现不需要 accesswidener</b>。
         * 完整 javap 证据与「注入点在字节码里出现几次」写在
         * {@code 本功能} 的类注释里。</p>
         *
         * <p>因为可写范围内没有 {@code common/src/main/resources}（放不下资源包规则表），
         * 连通判定把那 46 个 {@code 规则 JSON} 原样搬成了代码里的规则表：
         * <b>只有规则表明确列出的方块与方向才连</b>（门的上下半、床的头尾、大箱子的左右、
         * 高花高草的上下半、活塞底座与活塞头……），梯子 / 草径 / 锁链 / 花 / 耕地 / 藤蔓 /
         * 铁栏杆一律不连；逻辑与全部细节见
         * {@link MergedBlockOutlines}。
         * 子设置见 {@link PersonalConfig.MergedBlockOutlines}：是否也合并不同方块、
         * 是否允许满格方块、是否只在准星选中时生效、黑名单、单次合并上限、
         * 以及对应合并轮廓的快速缓存。</p>
         *
         * <p>关闭总开关时 mixin 在入口直接放行，绘制路径与不装本模组逐像素一致。
         * 纯客户端：只读客户端世界状态算形状，不改方块属性 / 全局注册表，不发包。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings MERGED_BLOCK_OUTLINES = new ConfigBooleanHotkeyedWithSettings(
                "mergedBlockOutlines", false, "", PersonalConfig.MergedBlockOutlines.OPTIONS,
                "连接方块轮廓 —— 把内置规则表允许的相邻方块的选取轮廓合并成一个，不再画它们之间的内部边线"
                        + "（门 / 床 / 大箱子 / 高花高草等双方块最明显）；纯客户端，只改轮廓绘制").apply(PREFIX);

        /**
         * 按键绑定记忆。
         *
         * <h2>目标版本</h2>
         *
         * <p>本工程固定按 <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写，
         * 所以目标类名、方法名、描述符都能逐字对照。</p>
         *
         * <h2>它到底记什么（javap 结论，别照名字猜）</h2>
         *
         * <p>它记的<b>不是按键绑定</b>，也不写自己的任何文件：它把
         * {@code options.txt} 里「当前这版游戏 + 已装模组都不认识」的<b>所有</b>
         * {@code key:value} 行留在内存里，等原版保存 {@code options.txt} 时再补写回去。
         * 目的是「等模组更新期间先不装它，也不会把它的设置弄丢」。
         * 完整机制、持久化位置与恢复时机见
         * {@link OptionsKeepUnknown} 的类注释；
         * 注入点与逐条 javap 证据见
         * {@code mixin/KeepUnknownOptionsMixin}。</p>
         *
         * <h2>配置项</h2>
         *
         * <p>那 99 行 mixin <b>一个配置项都没有</b>（行为全硬编码）。
         * 本实现按本工程惯例补总开关 + 两个子设置，见 {@link PersonalConfig.OptionsKeepUnknown}：
         * 是否逐条打印保住的键（对应原版回写时的 INFO 日志）、
         * 以及真的补写时是否额外出声。</p>
         *
         * <p>纯客户端：只碰 {@code net.minecraft.client.Options}，
         * 不发包、不注册服务端内容；关闭时保存出的 {@code options.txt} 与不装本模组逐字节一致。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings REMEMBER_MY_TXT = new ConfigBooleanHotkeyedWithSettings(
                "optionsKeepUnknown", false, "", PersonalConfig.OptionsKeepUnknown.OPTIONS,
                "按键绑定记忆 —— 保存 options.txt 时，把所有当前模组不认识的设置行（如已卸载模组的按键绑定）原样保留，"
                        + "不再因为少装一个模组就被整份抹掉；纯客户端").apply(PREFIX);

        /**
         * 禁用使用物品减速（吃东西 / 拉弓 / 格挡时移动变慢）。
         *
         * <h2>目标版本</h2>
         *
         * <p>本工程固定按 <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>在 {@code ClientPlayerEntity#applyMovementSpeedFactors}
         * （= 官方映射 {@code LocalPlayer#modifyInput(Vec2)}）里对
         * {@code isUsingItem()} 做重定向是常见做法，
         * 并在 {@code shouldStopSprinting}（= {@code LocalPlayer#shouldStopRunSprinting()}）
         * 上做 {@code @ModifyReturnValue}。本实现<b>不能</b>用重定向类注入器
         * （装了同类功能 就会 {@code Redirect conflict} 启动崩溃），改成两个可叠加的
         * 回调类注入器（都是「整个返回值就是一个语义单元」的窄方法）：</p>
         * <ul>
         *   <li>{@code LocalPlayer#isSlowDueToUsingItem()} 的 RETURN → {@code false}
         *       （1.21.11 新增的疾跑闸门，它才是「先使用物品、再开始移动」照样减速的根因：
         *       {@code canStartSprinting()} 与 {@code aiStep} 都被它挡住）。</li>
         * </ul>
         *
         * <p>那处 {@code shouldStopRunSprinting} 的 {@code @ModifyReturnValue}
         * <b>本实现刻意不做</b>：1.21.11 的这个方法已经不再读 {@code isUsingItem()}
         * （它只判 {@code isSprintingPossible} / {@code hasForwardImpulse} / 碰撞），
         * 无条件钉成 false 会把「松开 W / 撞墙就该停跑」一起抹掉。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides}
         * 与 {@link ink.xiuming.xtweak.mixin.MoveRuleUsingItemMixin}
         * （中文 javadoc 里逐条写了 javap 证据）。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_USING_ITEM_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoUsingItemSlowdown", false, "",
                "禁用使用物品减速 —— 吃东西 / 拉弓 / 格挡时移动不再变慢，也不会被打断疾跑").apply(PREFIX);

        /**
         * 禁用潜行减速。
         *
         * <p>在 {@code ClientPlayerEntity#shouldSlowDown}
         * （= 官方映射 {@code LocalPlayer#isMovingSlowly()}）里把
         * {@code isInSneakingPose()}（= {@code Entity#isCrouching()}）那次调用钉成 false 是常见做法；
         * 本实现改成在 {@code isMovingSlowly()} 的 RETURN 上回调，语义相同
         * （爬行状态保持原版减速）。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides}。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_SNEAK_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoSneakSlowdown", false, "",
                "禁用潜行减速 —— 潜行时也按正常速度移动（爬行姿态仍按原版减速）").apply(PREFIX);

        /**
         * 禁用流体推动（水 / 岩浆流推着你走）。
         *
         * <p>在 {@code PlayerEntity#isPushedByFluids}
         * （= 官方映射 {@code Player#isPushedByFluid()}）上做 {@code @ModifyReturnValue} 是常见做法；
         * 本实现换成 HEAD 回调，并且由于目标 {@code Player} 也是 {@code ServerPlayer} 的父类，
         * 显式加了 {@code instanceof LocalPlayer} 守卫（集成服务端不受影响）。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides}。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_FLUID_PUSH = new ConfigBooleanHotkeyed(
                "moveRuleNoFluidPush", false, "",
                "禁用流体推动 —— 水 / 岩浆流不再把你推着走（水流电梯的推力也一起没了）").apply(PREFIX);

        /**
         * 禁用蛛网减速。
         *
         * <p>在 {@code CobwebBlock#onEntityCollision}
         * （= 官方映射 {@code WebBlock#entityInside}）里对
         * {@code Entity#slowMovement}（= {@code Entity#makeStuckInBlock}）做重定向是常见做法；
         * 本实现改成在 {@code entityInside} 的 HEAD 上回调取消 ——
         * javap 实测这个方法除了那一次 {@code makeStuckInBlock} 之外什么都不做，两者等价。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides} 与 {@link ink.xiuming.xtweak.mixin.MoveRuleCobwebMixin}。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_COBWEB_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoCobwebSlowdown", false, "",
                "禁用蛛网减速 —— 走进蜘蛛网里不再被粘住减速").apply(PREFIX);

        /**
         * 禁用冰块打滑（消除冰面滑度）。
         *
         * <p>在 {@code LivingEntity#travelMidAir}（= {@code travelInAir}）里对
         * {@code Block#getSlipperiness()}（= {@code Block#getFriction()}）做重定向是常见做法；
         * 本实现改成 {@code @ModifyVariable} 改写那个「本 tick 的地面摩擦系数」局部变量
         * （slot 3），因为同样的值还被用来算水平阻力
         * （{@code g = f * 0.91f} → {@code setDeltaMovement}），只改调用参数会留下「仍然很滑」。</p>
         *
         * <p>冰家族：{@code ICE} / {@code PACKED_ICE} / {@code BLUE_ICE} / {@code FROSTED_ICE}
         * （javap 实测 {@code BLUE_ICE} 的摩擦系数是 0.989f 而不是 0.98f，所以不能按数值判）。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides} 与 {@link ink.xiuming.xtweak.mixin.MoveRuleFrictionMixin}。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_ICE_SLIPPERINESS = new ConfigBooleanHotkeyed(
                "moveRuleNoIceSlipperiness", false, "",
                "禁用冰块打滑 —— 冰 / 浮冰 / 蓝冰 / 霜冰上不再滑（摩擦系数按普通地面 0.6 处理）").apply(PREFIX);

        /**
         * 禁用灵魂沙减速。
         *
         * <p>在 {@code Block} 类上对 {@code getVelocityMultiplier()} /
         * {@code getJumpVelocityMultiplier()}（= {@code Block#getSpeedFactor()} / {@code getJumpFactor()}）
         * 做 {@code @ModifyReturnValue} 是方块级全局改写；本实现改成
         * {@code Entity#getBlockSpeedFactor()} 的 RETURN 回调 + {@code instanceof LocalPlayer} 守卫，
         * 不动方块本身。</p>
         *
         * <p>javap 实测 1.21.11 的 {@code soul_sand} <b>只有</b> {@code speedFactor(0.4f)}，
         * 没有 {@code jumpFactor} —— 那条 {@code getJumpVelocityMultiplier} 覆写其实是空操作，
         * 所以本实现不实现它。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides}。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_SOUL_SAND_SLOWDOWN = new ConfigBooleanHotkeyed(
                "moveRuleNoSoulSandSlowdown", false, "",
                "禁用灵魂沙减速 —— 走在灵魂沙上不再变慢（只改本机玩家这一次计算，不动方块属性）").apply(PREFIX);

        /**
         * 禁用蜂蜜块减速（纯客户端可做）。
         *
         * <p>在 {@code Block} 上做「三个系数 getter 的全局覆写」
         * （{@code getSlipperiness} / {@code getVelocityMultiplier} / {@code getJumpVelocityMultiplier}）
         * 对蜂蜜块实际生效的只有后两条：javap 实测 1.21.11 的 {@code honey_block} 是
         * {@code speedFactor(0.4f) + jumpFactor(0.5f)}（{@code getSlipperiness} 那条是空操作：
         * 蜂蜜块没写 {@code friction}，本来就是默认 0.6f）。
         * 与灵魂沙一样，改成 {@code Entity#getBlockSpeedFactor()} /
         * {@code getBlockJumpFactor()} 的 RETURN 回调 + {@code instanceof LocalPlayer} 守卫。</p>
         *
         * <p><b>本实现<b>刻意不碰</b>蜂蜜块的「下滑 / 黏着」，也不改它的落地伤害</b>
         * （javap 实测 {@code HoneyBlock#fallOn} 是按 20% 结算，不是免伤）。</p>
         *
         * <p>子设置见 {@link PersonalConfig.MoveRuleHoney}：是否连「黏着 / 沿墙下滑」
         * 一起禁用（那是本实现额外补上的一项，默认关）。</p>
         *
         * <p>实现见 {@code 本功能}
         * 与 {@code 本功能}。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings MOVE_RULE_NO_HONEY_SLOWDOWN = new ConfigBooleanHotkeyedWithSettings(
                "moveRuleNoHoneySlowdown", false, "", PersonalConfig.MoveRuleHoney.OPTIONS,
                "禁用蜂蜜块减速 —— 走在蜂蜜块上不再变慢、起跳不再变矮（不改落地伤害）；"
                        + "子设置里可以连「黏着 / 沿墙下滑」一起禁用").apply(PREFIX);

        /**
         * 禁用粘液块减速（纯客户端可做）。
         *
         * <p>粘液块这一项实际生效的有三处：{@code getSlipperiness} 覆写（粘液块 0.8 → TNT 的 0.6）、
         * {@code stepOn} 里的水平减速（把 {@code isSteppingCarefully()} 钉成 true）、
         * 以及 {@code updateEntityMovementAfterFallOn} 里的弹跳（把 {@code isSuppressingBounce()}
         * 钉成 true）；另外 {@code fallOn} 上那一处拦截在原版里没有可观测差别。
         * javap 实测 1.21.11 的 {@code slime_block} 只写了 {@code friction(0.8f)}
         * （<b>没有</b> speedFactor / jumpFactor，所以那两条系数覆写对粘液块是空操作），
         * 因此本开关由两部分组成：</p>
         * <ol>
         *   <li>摩擦系数 0.8 → 普通地面 0.6（走 {@code travelInAir} 的 {@code @ModifyVariable}）；</li>
         *   <li>{@code SlimeBlock#stepOn} 里那段水平减速（走 HEAD 回调取消）。</li>
         * </ol>
         *
         * <p>子设置见 {@link PersonalConfig.MoveRuleSlime}：是否连弹跳一起禁用（默认关）。</p>
         *
         * <p>实现见 {@link MovementRuleOverrides}
         * 与 {@link ink.xiuming.xtweak.mixin.MoveRuleSlimeMixin}。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings MOVE_RULE_NO_SLIME_SLOWDOWN = new ConfigBooleanHotkeyedWithSettings(
                "moveRuleNoSlimeSlowdown", false, "", PersonalConfig.MoveRuleSlime.OPTIONS,
                "禁用粘液块减速 —— 粘液块不再又滑又拖慢你（不含弹跳，也不改本来就是 0 的落地伤害）；"
                        + "子设置里可以连弹跳一起禁用").apply(PREFIX);

        /**
         * 跳跃延迟移除。
         *
         * <p>在 {@code LivingEntity} 的 {@code tick} 与 {@code tickMovement}
         * （= 官方映射 {@code aiStep}）的 HEAD/TAIL 插 4 处 {@code @Inject} 把
         * {@code jumpingCooldown}（= 官方映射 {@code noJumpDelay}）清零是常见做法；
         * javap 实测这个字段的 <b>3 个读点全部在 {@code aiStep} 内部</b>，
         * 所以本实现只保留 {@code aiStep} HEAD 一处，等价且注入点更少。</p>
         *
         * <p>实现见 {@link ink.xiuming.xtweak.mixin.MoveRuleJumpDelayMixin}。</p>
         */
        public static final ConfigBooleanHotkeyed MOVE_RULE_NO_JUMP_DELAY = new ConfigBooleanHotkeyed(
                "moveRuleNoJumpDelay", false, "",
                "跳跃延迟移除 —— 落地后每 tick 都能立刻起跳，不再有原版 10 tick 的起跳冷却").apply(PREFIX);

        /**
         * 创造模式物品栏搜索词记忆。
         *
         * <h2>目标版本</h2>
         *
         * <p>本工程固定按 <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写
         * （源码直接写 {@code net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen}），
         * 目标类/方法可以逐字对照，不需要 yarn→官方 的翻译。</p>
         *
         * <h2>实现机制（一句话）</h2>
         *
         * <p>用一个内存 static String 记住
         * 搜索框内容，在 {@code init()} 末尾与 {@code selectTab} 里塞回去。
         * 关键是原版 {@code selectTab} 自己会 {@code setValue("")} 清空搜索框
         * （字节码 offset 701 / 743），所以这个功能不是「锦上添花」而是必须的补丁。</p>
         *
         * <h2>配置项</h2>
         *
         * <p>本实现补总开关 + 两个子设置，见 {@link PersonalConfig.InventorySearchMemory}：
         * 切页签是否恢复（默认 true）、以及「跨重启记住」（默认 false）。
         * 后者靠隐藏子设置 {@code inventorySearchMemoryStoredQuery} 落盘，
         * 走 {@link XTweakConfigHandler} 的递归子设置，<b>不另写第二份 JSON</b>。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>4 个 {@code @Inject}，全部只写 {@code @At("HEAD")} / {@code @At("TAIL")}，
         * <b>一个 {@code @At(target = "Lnet/minecraft/...")} 字符串都没有</b>
         * （本工程实测那会被 Loom 重映射成 {@code LLnet/minecraft/...} 导致启动崩）。
         * 目标类 {@code CreativeModeInventoryScreen} 已用 1.21.11 官方映射 jar 的
         * {@code javap -p -c} 核对过是 <b>class</b>（不是 interface），
         * 所以 mixin 写成 class。完整证据与出现次数见
         * {@code 本功能} 的类注释。</p>
         *
         * <p>纯客户端：只碰创造模式物品栏界面，不发包、不注册服务端内容；
         * 关闭时搜索框行为与原版逐字节一致（该清空就清空）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings PERSISTENT_INVENTORY_SEARCH = new ConfigBooleanHotkeyedWithSettings(
                "inventorySearchMemory", false, "", PersonalConfig.InventorySearchMemory.OPTIONS,
                "创造物品栏搜索词记忆 —— 关掉创造物品栏或切换页签再回来时，搜索框里的文字不丢"
                        + "（默认只在本次游戏内记住；子设置里可以连游戏重启也记住）").apply(PREFIX);

        /**
         * malilib 配置界面滚动位置记忆（参考工程内已有的「模组列表滚动位置记忆」，
         * 那一支做的是 ModMenu 的列表，本开关做的是 malilib 自己的配置界面框架）。
         *
         * <h2>它记什么</h2>
         *
         * <p>malilib 模组的配置界面 / X-Tweak 自己的配置界面都继承 malilib 的
         * {@code GuiConfigsBase}，列表滚动值存在 {@code WidgetListBase} 的
         * {@code GuiScrollBar} 里（javap 实测：{@code int getValue()} /
         * {@code void setValue(int)} / {@code int getMaxValue()}）。
         * 本开关打开后，离开界面时记下这个 int，重新打开（以及在同一界面里换页签）时写回去。</p>
         *
         * <h2>持久化</h2>
         *
         * <p>复用 malilib 的 {@code ConfigManager}：两个内部状态
         * （{@link PersonalConfig.MalilibScrollMemory#SCROLL_POSITIONS} 位置表 +
         * {@link PersonalConfig.MalilibScrollMemory#SCROLL_AMOUNT} 单槽镜像）
         * 挂在 {@link Features#HIDDEN_OPTIONS} 上，随 {@code xtweak.json} 一起读写，
         * <b>不另写第二份 JSON</b>，也不出现在本界面上。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>{@code @Mixin(..., remap = false)} 打在 malilib 的
         * {@code GuiConfigsBase}（interface 还是 class：javap 实测 <b>abstract class</b>）与
         * {@code WidgetListBase}（同样是 <b>abstract class</b>）上，全部只写
         * {@code @At("HEAD")}/{@code @At("RETURN")}，一个
         * {@code @At(target = "Lnet/minecraft/...")} 字符串都没有。
         * 完整 javap 证据、调用顺序与 {@code require = 0} 的取舍见
         * {@code 本功能}、
         * {@code 本功能} 与
         * {@code 本功能} 的类注释。</p>
         *
         * <p><b>与「快速界面滚动」互不干扰</b>：那个功能改的是
         * {@code offsetSelectionOrScrollbar(IZ)V} 的入参（{@code @ModifyArg}，一次滚几行），
         * 本功能读写的是 {@code GuiScrollBar} 里已经算好的最终值，
         * 注入器类型与读写对象都不同。</p>
         *
         * <p>纯客户端：只碰 malilib 的界面控件，不发包、不注册服务端内容。</p>
         */
        public static final ConfigBooleanHotkeyed MALILIB_SCROLL_MEMORY = new ConfigBooleanHotkeyed(
                "malilibScrollMemory", false, "",
                "malilib 配置界面滚动记忆 —— 重新打开 X-Tweak 及其它模组 的配置界面时，"
                        + "恢复上次的列表滚动位置（同一界面的不同页签各记各的）").apply(PREFIX);

        /**
         * 右键格挡 —— 纯客户端的「格挡姿态」表现。
         *
         * <h2>⚠️ 它只是一层画面表现，不会真正减免任何伤害</h2>
         *
         * <p>本功能做的事<b>全部发生在渲染阶段</b>，两处：</p>
         * 
         *
         * <p>它<b>没有</b>：发任何网络包、写 {@code isUsingItem()} / {@code getUseItem()}、
         * 改 {@code getCurrentSwingDuration()}、碰任何伤害 / 护甲 / 属性 /
         * {@code DamageSource}。服务端的减伤判定（原版盾牌那套
         * {@code isDamageSourceBlocked}）依旧只认真正举起来的盾，所以
         * <b>开着它受到的伤害与不装本模组时逐点一致</b>。
         * 完整论证写在 {@code 本功能} 的类注释里。</p>
         *
         * <h2>目标版本</h2>
         *
         * <p>本工程固定按 <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写
         * （源码直接写 {@code net.minecraft.client.renderer.ItemInHandRenderer}），
         * 目标类 / 字段 / 方法名可以逐字对照，不需要任何 yarn → 官方映射的翻译。</p>
         *
         * <h2>实现机制与配置项</h2>
         *
         * <p>本实现把它拆成两个开关：{@code shieldStance}（总开关，默认 false）与
         * {@code shieldStanceAutoHold}（「自动格挡」，默认 false，
         * 配一个 {@code shieldStanceRange}，默认 3.0）。
         * 实现在 {@link ink.xiuming.xtweak.mixin.ShieldStanceItemInHandMixin}：
         * 在 {@code ItemInHandRenderer.renderArmWithItem} 的 <b>HEAD</b> 注入
         * {@code ci.cancel()}，然后用 {@code PoseStack} 自己摆出 1.7 的姿势
         * （{@code :257-262} 那段 {@code translate(-0.2, 0.126, 0.2)} +
         * {@code XP -102.25°} + {@code YP side*15°} + {@code ZP side*80°}）再
         * {@code renderItem} 重画；副手是盾时直接不画（{@code :108-112}）。
         * 四种姿势由 {@code animationMode}（默认 {@code MODE_1_7}）选，
         * 另有 {@code offsetX/Y/Z} / {@code animSpeed} 四个数值旋钮。
         * <b>本实现按用户要求只保留 {@code MODE_1_7} 这一种姿势</b>
         * （举剑 + 抬手摆动）：其余三种姿势连同
         * 姿势切换配置项与枚举一起删除，
         * 界面上不再有「切换姿势」的入口，也不再是「四种都只是画面表现」而是「只有这一种」。</p>
         *
         * <h2>本实现的差异</h2>
 *
 *
         * <h2>注入点</h2>
         *
         * <p>两个 mixin 都注册在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里
         * （专用服务端不会加载它们，这是第一重保证；功能入口还会再读一次总开关，
         * 默认 false 时渲染路径与不装本模组逐字节一致）。</p>
         *
         * <ul>
         *   <li>{@code ItemInHandRenderer}（javap 实测 <b>class</b>）——
         *       {@code renderArmWithItem} 的 {@code @At("HEAD")}
         *       （{@code @At(target=...)} 的靶子出现次数问题见
         *       {@code 本功能} 的类注释）
         *       与 {@code tick} 的 {@code @At("TAIL")}；</li>
         *   <li>{@code AvatarRenderer}（javap 实测 <b>class</b>，泛型
         *       {@code AvatarRenderer<AvatarlikeEntity extends Avatar & ClientAvatarEntity>}，
         *       字节码里参数已擦除成 {@code Avatar}）—— {@code extractRenderState} 的
         *       {@code @At("TAIL")}，因为原版自己会在方法体内写 {@code leftArmPose} /
         *       {@code rightArmPose}，HEAD 注入会被覆盖。</li>
         * </ul>
         *
         * <p>两个目标 class/interface 身份、方法名、完整描述符与「注入点在字节码出现几次」
         * 都用 1.21.11 官方映射 jar 的 {@code javap -p -c} 逐个核对过，证据留档在
         * 本实现
         * <b>一个 {@code @At(target = "Lnet/minecraft/...")} 都没有写</b>
         * （本工程实测那会被 Loom 重映射成 {@code LLnet/minecraft/...} 导致启动崩），
         * 只用 {@code @At("HEAD")} / {@code @At("TAIL")}。</p>
         *
         * <p>子设置见 {@link PersonalConfig.ShieldStance}：三个平移偏移、过渡速度、
         * 自动摆姿势 + 判定半径、是否藏起副手盾牌（<b>没有</b>姿势切换项，只有 1.7 一种姿势）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings PVP_BLOCKING = new ConfigBooleanHotkeyedWithSettings(
                "shieldStance", false, "", PersonalConfig.ShieldStance.OPTIONS,
                "右键格挡（仅客户端表现，用于手感/视觉，不会真正减免伤害）—— "
                        + "拿着剑时把第一/第三人称的手摆成 1.7 的举剑格挡姿势；纯画面表现，"
                        + "不发包、不改使用状态、受到的伤害与不装本模组完全一致").apply(PREFIX);

        /**
         * 堆叠显示血量 / 护甲。
         *
         * <h2>它做什么</h2>
         *
         * <p>把血量从「一行 10 颗心」改成<b>按 20 点一行向上堆叠</b>
         * （行距写死 10 像素），
         * 护甲条同样按 10 点一行堆叠，并在状态栏旁画一个数字表示真实总量
         * （形如 {@code 24x}）。</p>
         *
         * <h2>贴图来源</h2>
         *
         * <p><b>本实现不使用任何第三方贴图</b>：心形与护甲全部走原版 sprite
         * （{@code hud/heart/*}、{@code hud/armor/*}），行数数字也<b>统一用原版字体</b>画
         * （{@code GuiGraphics.drawString} 的 shadow 参数）。
         * 早先那条「自绘点阵字体」路径
         * （{@code assets/xtweak/textures/gui/microfont.png} +
         * 本项目补画的乘号 {@code assets/xtweak/textures/gui/pixel_x.png}、
         * 子设置 {@code stackedBarsPixelNumbers}）已经<b>整条删除</b>。</p>
         *
         * <h2>护甲条功能</h2>
         *
         * <p>本工程把护甲条的进阶视觉做在 {@link ArmorDetailRenderer} 里
         * （子设置 {@code armorDetailBars} 默认开）：只画当前一行 + 半图标、
         * 耐久闪烁描边与分级告警、附魔保护光效、荆棘泛红、修补闪光、盔甲纹饰，
         * 全部用<b>原版护甲 sprite + 程序化描边 / 像素点</b>实现，
         * <b>不使用任何第三方贴图</b>。
         * 另一个同类模组在场时本功能仍然让位（见
         * {@link StackedBarsRenderer}），
         * 并手动把原版那一次 {@code renderArmor} 调起来让它的回调能触发。</p>
         *
         * <h2>注入点与 class/interface 核对</h2>
         *
         * <p>两个注入目标都在 {@code Gui} 上（<b>javap 实测是 class，不是 interface</b>，
         * 所以 mixin 写成 {@code abstract class}），只写 {@code @At("HEAD")}，
         * <b>没有 {@code @At(target = "Lnet/minecraft/...")} 字符串</b>：</p>
         * <ul>
         *   <li>{@link ink.xiuming.xtweak.mixin.StackedBarsGuiMixin} ——
         *       {@code renderPlayerHealth(GuiGraphics)V}（该方法名全 {@code Gui} 只有 1 处调用点）
         *       与 {@code renderArmor(GuiGraphics,Player,IIII)V}
         *       （{@code static}，所以回调也必须是 {@code static}）。</li>
         * </ul>
         *
         * <h2>与「更精细的显示生命值」的兼容（<b>本轮改成「共存 + 整合」</b>）</h2>
         *
         * <p>两者都改同一根血量条。⚠️ 早先的设计是「那个功能打开时本功能的血量部分
         * 自动让位」，用户实测的后果是「堆叠血量完全无效、连左侧 Nx 都没有」。
         * 用户已决定改成<b>共存</b>：堆叠血量<b>始终</b>画多行 + 左侧 {@code Nx}，
         * 并且最后一颗心也按实际血量比例精细绘制 —— 由
         * {@code renderHealthBar} 自己调用
         * {@link PreciseHeartRenderer} /
         * {@code endPass} 把「精细裁切」整合进堆叠渲染
         * （{@code shouldYield()} 里已经<b>没有</b>「那个功能在场」这一项）。
         * 它单独开、堆叠总开关关时那条路完全不变，
         * 见 {@link StackedBarsRenderer} 与
         * {@link ArmorDetailRenderer}。
         * 详细说明见 {@link StackedBarsRenderer} 类注释第 6 节。</p>
         *
         * <p>纯客户端：只读客户端玩家自己的 {@code getHealth()/getAbsorptionAmount()/getArmorValue()}，
         * 只改 HUD 绘制。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings STACKED_STATUS_BARS = new ConfigBooleanHotkeyedWithSettings(
                "stackedBars", false, "", PersonalConfig.StackedStatusBars.OPTIONS,
                "堆叠显示血量/护甲 —— 血量与护甲都按「一行放不下才换行」向上堆叠"
                        + "（一行 = 10 个图标：血量 20 点、护甲 20 点），"
                        + "并在对应栏的左侧用普通文字标出「满行数」（形如 3x：38 颗心 = 3 行满 + 8 颗）；"
                        + "行数用原版字体绘制，本功能不引入任何额外贴图；"
                        + "护甲条本身「只画当前一行 + 叠额外指示」那一套由独立的「细节盔甲」开关控制。"
                        + "纯客户端，只读客户端玩家自己的血量 / 吸收 / 护甲值，只改 HUD 绘制").apply(PREFIX);

        /**
         * 细节盔甲（<b>2026-10-18 从「堆叠显示血量 / 护甲」拆出的独立一级功能</b>）。
         *
         * <p>把护甲条的进阶视觉做进本模组：护甲条只画<b>当前那一行</b>（20 点 = 10 个图标）
         * 加半图标，并在图标上叠加耐久告警描边、附魔保护光效 / 盔甲纹饰、
         * 经验修补闪光、荆棘受击泛红。图标一律走原版
         * {@code hud/armor_full|half|empty}，其余信息用程序化描边 / 像素点表达，
         * 不引入任何额外贴图。</p>
         *
         * <p><b>与「堆叠显示血量 / 护甲」互相独立</b>：两者各自有总开关、各自有子项。
         * 本项关闭时护甲条回退成原版图标多行堆叠 + 压暗溢出层，
         * 但堆叠血量 / 行数文字仍照常工作。</p>
         *
         * <p>子设置见 {@link PersonalConfig.ArmorDetail.OPTIONS}：耐久告警、告警档位、
         * 附魔 / 纹饰指示、经验修补闪光、荆棘泛红。默认全部关闭（总开关默认 false）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ARMOR_DETAIL = new ConfigBooleanHotkeyedWithSettings(
                "armorDetailBars", false, "", PersonalConfig.ArmorDetail.OPTIONS,
                "细节盔甲 —— 护甲条只画当前一行（20 点），并叠上耐久闪烁描边、附魔保护光效、"
                        + "荆棘泛红、经验修补闪光、盔甲纹饰（用原版护甲图标 + 程序化描边实现，"
                        + "不引入任何额外贴图）；关掉则护甲条回退成原版图标多行堆叠").apply(PREFIX);

        /**
         * 骑乘时也强制显示数值条（{@code 1.21.11} 分支，
         * 7731874}）。
         *
         * <h2>它到底改了什么（读源码 + javap 的结论）</h2>
         *
         * <p>本功能改的是
         * {@code Gui.nextContextualInfoState()} —— 决定准星下方那条小条画什么：</p>
         * <pre>
         * 原版：  if (jumpableVehicle != null) return JUMPABLE_VEHICLE;   // 只要骑着可跳载具就让跳跃条占位
         * 本功能：if (jumpableVehicle != null &amp;&amp; willPrioritizeJumpInfo()) return JUMPABLE_VEHICLE;
         *         // 只有真的要跳才让跳跃条抢位，其余时候经验条 / 寻路点条照常显示
         * </pre>
         *
         * <p>⚠️ 需要说清楚的是：<b>1.21.11 原版在骑乘时并不隐藏血量条与饥饿条</b>
         * （饥饿条真正的门是 {@code renderPlayerHealth} 里
         * {@code if (getVehicleMaxHearts(vehicle) != 0) 跳过饥饿条}，javap {@code Gui.txt:386-412}，
         * 只有「载具自己也显示血量」时才让位），被跳跃条顶掉的是准星下方的<b>经验条</b>。
         * 那个 {@code foodLevel} 开关在 1.21.11 上已经是空操作，
         * 所以本实现只提供还在生效的那一项。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>目标 {@code Gui} 是 <b>class</b>（javap 实测），mixin 写成
         * {@code abstract class}：{@code 本功能}
         * 用 {@code @ModifyVariable(method = "nextContextualInfoState", at = @At("STORE"), ordinal = 1)}。
         * 该 {@code ordinal} 的来历在类注释里数过：这个方法只有两处 boolean 的
         * {@code ISTORE}（偏移 16 的 {@code hasWaypoints} = ordinal 0、
         * 偏移 35 的 {@code jumpableVehicle != null} = ordinal 1），不存在多候选。
         * 用的也是 {@code ordinal = 1}。本文件没有任何
         * {@code @At(target = "Lnet/minecraft/...")} 字符串。</p>
         *
         * <p>与另外两个血条类功能的兼容：注入点彼此不相交
         * （本功能动 {@code nextContextualInfoState}，
         * {@link StackedBarsRenderer} 动
         * {@code renderHearts}/{@code renderArmor}），可以任意组合同时打开。</p>
         *
         * <p>纯客户端：只改本机 HUD 的选条逻辑，不发包、不改服务端任何逻辑。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings LEAVE_MY_BARS_ALONE = new ConfigBooleanHotkeyedWithSettings(
                "ridingBarsKeeper", false, "",
                PersonalConfig.RidingBarsConfig.OPTIONS,
                "骑乘时也强制显示数值条 —— 骑在可跳载具（马 / 猪 / 炽足兽等）上且没在蓄力跳时，"
                        + "经验条不再被跳跃条整段时间顶掉；蓄力跳时仍然是跳跃条。实现 Leave My Bars Alone；纯客户端").apply(PREFIX);

        /**
         * 阻止破坏未成熟的作物（需求 #20 —— 本体即 1.21.11）。
         *
         * <h2>它做什么</h2>
         *
         * <p>玩家左键去破坏<b>未成熟的作物</b>时，<b>客户端直接取消这次破坏</b>：
         * 在 {@code MultiPlayerGameMode.startDestroyBlock} 与
         * {@code MultiPlayerGameMode.continueDestroyBlock} 的 HEAD 取消掉，
         * 于是<b>一个 {@code ServerboundPlayerActionPacket} 都不会发出去</b>。
         * 成熟作物与所有非作物方块完全不受影响。</p>
         *
         * <h2>「未成熟」怎么判（1.21.11 javap 逐个确认，全部是 class）</h2>
         *
         * <p>判定规则：</p>
         * <ul>
         *   <li>{@code CropBlock} 用 {@code getAge/getMaxAge} 比较；</li>
         *   <li>{@code NetherWartBlock} / {@code StemBlock} / {@code CocoaBlock} /
         *       {@code PitcherCropBlock} / {@code SweetBerryBushBlock} ——
         *       这几个 javap 实测<b>没有</b> {@code getAge/getMaxAge}，
         *       改读静态 {@code AGE} 属性与 {@code MAX_AGE} 常量再比较；</li>
         *   <li>{@code AttachedStemBlock}（茎结果后的形态）<b>不纳入</b> ——
         *       它没有 {@code AGE} 属性，破坏它就是普通破坏。</li>
         * </ul>
         *
         * <p>不做「任何带 {@code AGE} 的方块都拦」这种通用判定，否则海龟蛋 / 海鞘
         * 这类非作物会被一起卷进来。完整清单与逐条 javap 证据见
         * {@link CropBreakGuard} 类注释第 2 节。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>{@code 本功能} 是<b>唯一</b>的 mixin
         * （目标 {@code MultiPlayerGameMode} javap 实测是 class），
         * 只写 {@code @At("HEAD")}、<b>没有任何 {@code @At(target = "Lnet/minecraft/...")} 字符串</b>，
         * 两处 HEAD 的候选数各为 1（不需要 ordinal）。判定与提示逻辑在
         * {@code 本功能}（{@code feature/} 包，不是 mixin）。</p>
         *
         * <h2>子设置</h2>
         *
         * <p>见 {@link PersonalConfig.CropBreakGuard}：是否潜行绕过（默认开）、
         * 是否给提示（默认关）。</p>
         *
         * <h2>纯客户端 / 服务端影响</h2>
         *
         * <p>只拦客户端发包：被拦下时服务端根本收不到这次破坏请求，
         * 所以不存在「服务端拒绝 / 回弹 / 幽灵方块」；客户端本地也不改方块
         * （生存模式等服务端确认，创造模式同样走 {@code startPrediction} 发包请求）。
         * 潜行绕过、创造模式、空手等边界情况见
         * {@code 本功能} 类注释第 5 节。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings BLOCK_IMMATURE_CROP_BREAKING = new ConfigBooleanHotkeyedWithSettings(
                "cropBreakGuardBreaking", false, "", PersonalConfig.CropBreakGuard.OPTIONS,
                "阻止破坏未成熟的作物 —— 还没长熟的作物（小麦 / 胡萝卜 / 马铃薯 / 甜菜 / 下界疣 / 可可豆 / "
                        + "南瓜与西瓜茎 / 瓶子草 / 甜浆果丛）左键拆不动，成熟后与非作物方块完全不受影响；"
                        + "纯客户端（直接取消这次破坏，不发破方块包）").apply(PREFIX);

        /**
         * 末影之眼定位要塞（需求 #18）—— <b>三种模式 + 相互校验</b>，纯客户端。
         *
         * <h2>它做什么</h2>
         * <p>扔出末影之眼后，眼睛会朝<b>离投掷者最近的要塞</b>飞。本功能把每条飞行轨迹
         * 拟合成一条射线（总体最小二乘 / PCA），然后按配置的模式解算要塞坐标：</p>
         * <ul>
         *   <li><b>单眼</b> —— 一条射线。⚠️ <b>如实说明：一条射线只有 1 个方程、
         *       要塞坐标有 2 个未知量，所以单眼在数学上解不出唯一坐标。</b>
         *       本功能的做法是把射线与「要塞环带先验」（每个 Java 世界固定 128 个要塞、
         *       分布在以世界原点为圆心的 8 个环带上，与种子无关）求交，
         *       给出一段<b>区间</b> + 区间内最可能的点 + 误差棒。
         *       也就是说单眼的正确产品形态是「<b>方向 + 距离区间</b>」，
         *       不是「一个精确坐标」。</li>
         *   <li><b>双眼</b> —— 两条射线做<b>最小二乘交会</b>（最小化点到各直线的
         *       距离平方和，解 2×2 正规方程）。这是第一个能给出真正坐标的模式。
         *       两线近乎平行（夹角 &lt; 2°）时方程病态，本功能会拒绝出解并提示换个位置再扔，
         *       而不是给一个假坐标。</li>
         *   <li><b>三眼</b> —— 三条射线同一套最小二乘，多出来的那条用于<b>残差自检</b>
         *       （最差射线到解的距离、解附近的 95% 置信椭圆）。</li>
         * </ul>
         *
         * <h2>相互校验（需求原话）</h2>
         * <p>打开子设置里的「相互校验」（默认开）后，三个模式会<b>同时</b>对同一批射线
         * 各自出解（单眼只用环带先验、双眼三眼只用几何交会，互相独立），
         * 然后把三个解两两求距离，在聊天栏与 HUD 里给出<b>最大偏差</b>：
         * 偏差小说明三者互相印证；偏差大则能区分出「环带先验挑错了环」
         * （单眼孤零零）还是「某条射线方向估歪了」（双眼三眼之间也不一致）。</p>
         *
         * <h2>纯客户端 / 拿不到的东西</h2>
         * <p>只读客户端世界里的眼睛实体坐标与同步过来的速度，<b>不发任何网络包</b>、
         * 不写任何世界状态。原版 {@code EyeOfEnder.target} 字段是服务端算的、
         * 不参与同步，客户端拿不到 —— 但不需要它：眼睛在客户端每 tick 只做
         * {@code pos += deltaMovement}，速度本身就是精确的朝向。</p>
         * <p>同理<b>拿不到世界种子</b>，所以本功能<b>不</b>尝试「用种子预计算全部 128 个要塞」
         * （那个思路只在单人 / 有种子时成立，且需要知道环内角度与半径的生成规则；
         * 详见实现报告里「额外要塞定位」那一节）。</p>
         *
         * <h2>注入点</h2>
         * <p>只 2 个且都是新类，都在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里：
         * {@code 本功能}（{@code Minecraft.tick()} 的 TAIL，
         * 无参 void、方法内只有 1 个 RETURN，候选唯一）与 {@code 本功能}
         * （{@code Gui.render(GuiGraphics, DeltaTracker)} 的 TAIL，方法内 2 个 RETURN，
         * 但 TAIL 只认「方法末尾」那一个，候选仍然唯一）。
         * 两者都<b>没有</b>任何 {@code @At(target = "Lnet/minecraft/...")} 字符串。</p>
         *
         * <p>数学全部在 {@code 本功能}，
         * 采集与播报在 {@code 本功能}，
         * 环带数据在 {@code 本功能}。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings EYE_STRONGHOLD_FINDER = new ConfigBooleanHotkeyedWithSettings(
                "eyeStrongholdFinder", false, "", PersonalConfig.EyeStrongholdFinder.OPTIONS,
                "末影之眼定位要塞 —— 把末影之眼的飞行轨迹拟合成射线，单眼（方向 + 环带区间）"
                        + " / 双眼 / 三眼（最小二乘交会）三种模式解算要塞坐标并相互校验；"
                        + "纯客户端（只读实体坐标与速度，不发包）").apply(PREFIX);

        /**
         * 实体数量显示 —— 第二个接入 HUD 布局系统的功能。
         *
         * <p>统计口径是 {@code ClientLevel.entitiesForRendering()}，也就是<b>客户端已加载、
         * 会参与渲染的实体</b>；不遍历区块存储、不发包，纯客户端。按实体类型分组后
         * 从多到少排序；掉落物一律按堆叠数量展开（64 个钻石算 64），玩家自己不计入。</p>
         *
         * <p>显示模式分「全部实体 / 过滤实体」；过滤实体时再按黑 / 白名单与一份实体类型
         * 过滤列表筛选。子设置里的「行数上限」可以限制 HUD 最多显示几行，
         * 超出部分用「还有 N 种」汇总（0 = 不限）。</p>
         *
         * <p>位置 / 缩放不是固定常量，而是 {@link PersonalConfig.EntityCount#HUD_LAYOUT}：
         * 点开子设置里的 [编辑] 就能全屏拖动、缩放，和要塞定位 HUD 共用同一套编辑器。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ENTITY_COUNT_DISPLAY = new ConfigBooleanHotkeyedWithSettings(
                "entityCountDisplay", false, "", PersonalConfig.EntityCount.OPTIONS,
                "实体数量显示 —— 在 HUD 上按类型统计已加载区块里的实体数量，掉落物按堆叠数量展开；"
                        + "显示模式可选全部实体 / 过滤实体（黑 / 白名单 + 实体过滤列表）；"
                        + "位置与缩放点子设置里的 [编辑]。纯客户端")
                .apply(PREFIX);

        /**
         * 高亮影响你睡觉的怪物（需求 #21）。
         *
         * <h2>对应哪个 MC 版本</h2>
         *
         * <p>本机 clone工作区在分支 {@code 1.19}，
         * 但那只是主线分支名：它的 HEAD 是 {@code 4098715 "Updated to 1.21.9"}，
         * {@code gradle.properties} 写的是 {@code minecraft_version=1.21.9}、最新 tag
         * {@code v1.0.3+1.21.9} —— 也就是<b>1.21.9</b>，没有 1.21.10/1.21.11 分支，
         * 它是能拿到的最接近 1.21.11 的一份。</p>
         *
         * <h2>原版「不能睡」判定的 javap 证据</h2>
         *
         * <p>判定不在客户端：{@code ServerPlayer.startSleepInBed(BlockPos)} 字节码
         * {@code :177-295} 是
         * {@code if (!isCreative()) { double 8.0d; double 5.0d;
         * Vec3.atBottomCenterOf(bedPos); level.getEntitiesOfClass(Monster.class, AABB(±8/±5),
         * m -> m.isPreventingPlayerRest(level, player)); if (!isEmpty()) return Either.left(NOT_SAFE); }}。
         * 客户端拿不到 {@code ServerLevel}（也拿不到僵尸猪灵那条基于服务端持久愤怒的覆写），
         * 所以本功能是<b>按原版参数推断</b>的等价实现：盒心用玩家所在方块的底部中心，
         * 半径默认与原版等价（水平 ±8、垂直 ±5），实体取 {@code Monster}。
         * 完整字节码与取舍见 {@code 本功能} 类注释第 2 节。</p>
         *
         * <h2>高亮手段（1.21.9+ RenderState 制）</h2>
         *
         * <p>描边 / 发光写的是抽帧产物 {@code EntityRenderState} 的字段
         * （{@code outlineColor} 走原版 {@code OutlineBufferSource} 通道；GLOW 再把
         * {@code lightCoords} 改成 {@code LightTexture.FULL_BRIGHT}）；
         * 方框走 {@code LevelRenderer.submitEntities} 出口的
         * {@code SubmitNodeCollector.submitCustomGeometry}。</p>
         *
         * <h2>触发方式：瞬时点火 + 定时熄灭（需求 #1 改版）</h2>
         *
         * <p>只在「右键床但<b>没能睡成</b>」的那一刻点火：服务端
         * {@code BedBlock.useWithoutItem} 里 {@code Player.startSleepInBed} 返回
         * {@code NOT_SAFE} 之后会 {@code Player.displayClientMessage} 一条
         * {@code block.minecraft.bed.not_safe}（javap {@code Player$BedSleepingProblem.<clinit>}
         * 的 {@code ldc}），客户端在 {@code ChatListener.handleSystemMessage} 入口认这条消息
         * （{@code SleepThreatChatMixin}），当场<b>只扫一次</b>，
         * 然后高亮「高亮时长」（默认 60 tick = 3 秒）那么久，期间不重扫、到期自动熄灭。
         * 上一版是每 tick 重算的持续扫描，与用户要的「睡不着才亮一会」不符，已改掉。
         * 触发点为什么不是 {@code ClientboundPlayerSleepPacket} / {@code LocalPlayer.startSleepInBed}
         * 的返回值，见 {@code SleepThreatChatMixin} 与
         * {@code 本功能} 类注释第 2.2 节。</p>
         *
         * <h2>纯客户端</h2>
         *
         * <p>只读客户端已加载的实体（<b>点火那一次</b> {@code getEntitiesOfClass}，
         * 之后每 tick 只做 O(1) 的到期 / 换世界记账，没有任何实体查询），
         * 不改实体、不发包、不动服务端状态；换世界 / 关功能立即清空名单。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings SLEEP_MONSTER_HIGHLIGHT = new ConfigBooleanHotkeyedWithSettings(
                "sleepMonsterHighlight", false, "", PersonalConfig.SleepMonsterHighlight.OPTIONS,
                "高亮影响你睡觉的怪物 —— 右键床睡不着的那一刻，把原版会妨碍你睡觉的敌对生物标出来一会儿"
                        + "（默认水平 ±8 / 垂直 ±5，与原版睡眠判定参数一致；"
                        + "高亮时长默认 60 tick = 3 秒；"
                        + "三种高亮方式：描边轮廓 / 发光 / 方框）；纯客户端，只在点火时读一次实体，不发包").apply(PREFIX);

        /**
         * 盔甲透明度（需求 #22）—— 纯客户端地让盔甲整体半透明，并<b>区分自己与他人的盔甲</b>。
         *
         * <h2>实现形态</h2>
         *
         * <p>1.21.11 上「透明度」这条路要靠
         * {@code submitModel}（{@code method_73490}，ordinal 0/1/2）上的三次回调做
         * 「画 / 不画」，并在 {@code Model.render(...)} 上换成半透明 RenderLayer 并改顶点色 alpha，
         * 且 {@code if (percentage <= 0.1) return;}（死区干脆不画）。</p>
         *
         * <p>本功能<b>照这条思路重写</b>，并额外做到旧版没有的
         * 「自己 / 他人各一套」—— 旧版只有「每个部位一个值」，
         * 「自己的甲透明、别人的甲不透明」在旧版是做不到的。
         * 需求 #4 又把这一套扩成<b>逐部位 × 自己 / 他人</b>的矩阵
         * （头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅 × 自己 / 他人 = 10 个逐部位值，
         * 外加 2 个总档，共 12 项），所以现在它<b>同时</b>具备旧版的「逐部位」
         * 与我们自己加的「分自己 / 他人」两条轴。</p>
         *
         * <h2>技术路线（1.21.11 官方映射）</h2>
         *
         * <p>盔甲只走一条链：{@code HumanoidArmorLayer.renderArmorPiece}
         * → {@code EquipmentLayerRenderer.renderLayers(...)}
         * → {@code OrderedSubmitNodeCollector.submitModel(..., RenderType, ..., int color, ...)}。
         * 本功能在这条链上做两件事：把 {@code RenderTypes.armorCutoutNoCull(texture)}
         * 换成原版自带的 {@code RenderTypes.armorTranslucent(texture)}
         * （只有 {@code RenderPipelines.ARMOR_TRANSLUCENT} 带
         * {@code BlendFunction.TRANSLUCENT}，原版盔甲那条管线没有混合，
         * 顶点色 alpha 写进去也不会生效），
         * 以及把 {@code submitModel} 的 {@code color} 高 8 位换成我们的 alpha
         * （RGB 不动 → 皮革染色层的颜色不变）。
         * 「自己」由 {@code AvatarRenderState.id == Minecraft.getInstance().player.getId()}
         * 判定（javap {@code AvatarRenderer.extractRenderState} 偏移 227-232 那条唯一的
         * {@code putfield AvatarRenderState.id:I}）。</p>
         *
         * <p>注入点表、目标类是不是 interface、{@code @At} 候选数与为什么写 ordinal，
         * 全部写在 {@code 本功能}
         * 的类注释里；那里还记了「注入点与我们同位、ordinal 0/1/2 得到交叉验证」。</p>
         *
         * <h2>「隐藏」怎么接的</h2>
         *
         * <p>1.21.11 的隐藏是「逐部位 × base/glint/trim」共 21 个布尔，
         * 属于另一套护甲渲染自定义功能，需要 {@code gui/**} 的矩阵界面，未沿用。
         * 本功能内部把「隐藏」接在同一个滑块上：<b>0 = 隐藏</b>；
         * 且因为 {@code ALPHA_CUTOUT 0.1} 让 0~9% 落在同一死区，
         * 本模组对 alpha &lt; 0.1 的整段<b>直接不提交绘制、也不换 RenderType</b>
         * （等价于 {@code if (percentage <= 0.1) return;}），
         * 于是「0~9% = 隐藏」是显式实现的行为，不依赖管线丢片元。</p>
         *
         * <h2>代价（诚实交代，已按 javap 更正）</h2>
         *
         * <p>{@code javap -c -p RenderPipelines} 实测：
         * {@code pipeline/armor_cutout_no_cull} 与 {@code pipeline/armor_translucent}
         * 的定义只差一次 {@code withBlend(TRANSLUCENT)}，
         * 两者<b>都</b>带 {@code ALPHA_CUTOUT 0.1f}、{@code NO_OVERLAY}、
         * {@code PER_FACE_LIGHTING}、{@code withCull(false)}。由此：</p>
         *
         * <ul>
         *   <li>{@code ALPHA_CUTOUT 0.1}：alpha &lt; 0.1 的片元被丢弃
         *       → 滑块 <b>0~9% 视觉上等于完全隐藏</b>，10%~100% 才是线性的。
         *       该定义本来就在原版盔甲管线上，只是平时 alpha 恒为 1 看不出来。</li>
         *   <li><b>（更正）</b>原文写「该管线还写着 {@code NO_OVERLAY}：半透明状态下盔甲不再被
         *       受伤红闪染色」—— 这是<b>错的</b>，{@code NO_OVERLAY} 原版 cutout 管线同样有，
         *       换 RenderType 并不改变 overlay 行为，已删除该条。</li>
         *   
         *   <li>性能：关闭时每个装备层只多一次布尔读 + 一次 {@code instanceof}；
         *       开启时多一次 {@code Util.memoize} 过的 RenderType 查表，没有额外 draw call；
         *       隐藏时反而更省（一个顶点都不提交）。</li>
         *   <li>钠（Sodium）不接管实体 / 装备层渲染，不受影响；光影（Iris）会替换
         *       {@code RenderType} 对应的管线程序，本功能只换 RenderType 与顶点色、
         *       不碰提交结构，属于 Iris 能正常接管的形态，但<b>仍需在实机 + 光影下实测</b>。
         *       另：{@code @Redirect} 与别的模组若 {@code @Redirect} 同一指令会冲突
         *       （MixinExtras 的 {@code @WrapOperation} 可叠加，本工程 common 没有 MixinExtras）。</li>
         * </ul>
         *
         * <p><b>关闭开关、或「当前这一套的值」都是 100 时逐像素等于原版</b>：
         * 所有注入点都原样调回原版方法
         * （RenderType 实例与顶点色都不变）。<b>纯客户端</b>：只读配置与本机玩家 id，
         * 只改本地这一帧的提交参数，不发包、不写实体。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ARMOR_TRANSPARENCY = new ConfigBooleanHotkeyedWithSettings(
                "armorSeeThrough", false, "", PersonalConfig.ArmorSeeThrough.OPTIONS,
                "盔甲透明度 —— 把自己 / 他人的盔甲调成半透明"
                        + "（头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅，各 0~100%，默认都是 100 = 原版，0 = 隐藏）；"
                        + "子设置里的「类型」决定用哪一套数值："
                        + "「全套」= 只有自己的 / 他人的两个总档（整套盔甲共用一个值），"
                        + "「单独」= 只用逐部位那 10 项（自己 / 他人 × 五个部位，每个部位单独调）；"
                        + "两套数值各自保存、互不影响，切换类型不会改动任何一项的值；"
                        + "照旧版 show-me-your-skin 的思路自己做（已核对：1.21.11 那个 jar 里只剩「显示 / 不显示」，"
                        + "没有透明度），并额外区分自己与他人；"
                        + "注意 0~9% 落在原版半透明管线的 ALPHA_CUTOUT 死区里，本模组对这一段直接不绘制，"
                        + "视觉上等于隐藏；纯客户端").apply(PREFIX);

        /**
         * 落地无伤（{@code Nofall}，需求 #19 第 1 项）。
         *
         * <h2>目标版本与名字换算</h2>
         *
         * <p>本工程用 <b>Mojang 官方映射</b>，所以所有标识符都按官方名写：</p>
         * <pre>
         * LocalPlayer            （yarn 时代叫 ClientPlayerEntity）
         * isFallFlying()         （yarn 时代叫 isGliding()）
         * getAbilities().mayfly  （yarn 时代叫 allowFlying）
         * </pre>
         *
         * <p>本功能<b>一个 mixin 都没有</b>（{@code 元数据} 里 {@code "mixins": []}），
         * 它的功能全部靠 Fabric API 的 {@code ClientTickEvents.END_CLIENT_TICK} 实现 ——
         * 本工程不依赖 Fabric API，因此这里改用 mixin 挂到原版自身的时机钩子上
         * （{@code LocalPlayer.tick()} 的 TAIL 等），注入点与逐条 javap 证据见
         * {@code 本功能}
         * 与 {@code 本功能}。</p>
         *
         * <h2>它做的是什么 / 本实现的差别</h2>
         *
         * <p>常见做法是每 tick 发一个
         * {@code PlayerMoveC2SPacket.OnGroundOnly(true, horizontalCollision)}
         * （官方映射 {@code ServerboundMovePlayerPacket.StatusOnly}），
         * 靠「服务端收到 onGround=true 就清掉 fallDistance」来免伤。
         * 本实现<b>不发额外包</b>，只把<b>本来就要发的那个移动包</b>里的
         * {@code onGround} 顶成 true —— 包数不变、语义更克制。</p>
         *
         * <p><b>哪一刻顶（v2 勘误）</b>：服务端 {@code handleMovePlayer} 是
         * 「偏移 1182-1186 先 {@code doCheckFallDamage} 扣血、偏移 1195-1204 才
         * {@code resetFallDistance} 清零」，所以在<b>真正触地那一刻</b>才报已经太晚；
         * 现在改在<b>落地前那一刻</b>（还在下降且本地已有下落距离）顶成 true。</p>
         *
         * <p><b>怎么顶（v3，修手感）</b>：不再调 {@code setOnGround} 写实体状态
         * （那会让本地物理按「着地」算，表现为落地前一顿、空中能跳），
         * 改成用 {@code @Redirect} 只替换 {@code LocalPlayer.sendPosition()} 里
         * 那 5 次 {@code onGround()} 读取的返回值，由
         * {@code 本功能}
         * 这个仅覆盖发包窗口的线程标志限流；本地物理读到的始终是真实值。</p>
         *
         * <h2>诚实说明</h2>
         *
         * <p>1.21.11 的客户端<b>完全不结算摔落伤害</b>（javap：{@code Entity.hurt} 在
         * {@code level} 不是 {@code ServerLevel} 时直接返回，而 {@code ClientLevel}
         * 不是 {@code ServerLevel}），所以「客户端侧拦截伤害结算」这条路不存在；
         * 真要让服务端不扣血，只有「让服务端自己清 fallDistance」这一条，
         * 而那<b>必然</b>要向服务端提前一刻声明落地 —— 属于会被 OnGround 反作弊盯上的行为。
         * 因此总开关默认关闭，且子设置里可以把那一级单独关掉（默认就是关的，
         * 只留纯本地清理）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings NO_FALL_DAMAGE = new ConfigBooleanHotkeyedWithSettings(
                "noFallDamage", false, "", PersonalConfig.LocalFlight.NoFall.OPTIONS,
                "落地无伤 —— 落地前那一刻告诉服务端「我已落地」，让它清掉自己的下落距离，从而不结算摔落伤害；"
                        + "客户端本来就不结算摔伤，所以这是纯客户端唯一能影响服务端伤害的手段，"
                        + "但属于提前一刻声明落地（反作弊可能回拉），默认关闭；"
                        + "只改包里的布尔值、不写实体状态，所以本地的移动 / 摩擦 / 空中跳跃不受影响").apply(PREFIX);

        /**
         * 客户端飞行（{@code Flight}，需求 #19 第 2 项）。
         *
         * <h2>它到底是「只是视觉」还是「真的能飞」</h2>
         *
         * <p>是<b>真的能飞</b>，但<b>只在客户端成立</b>。原版飞行的物理读的是
         * {@code Player.travel} 里的 {@code this.abilities.flying} 那一个字段
         * （javap {@code Player.txt} 偏移 121-128 {@code getAbilities() → getfield Abilities.flying:Z}），
         * 而 {@code LocalPlayer.getAbilities()} 返回的就是<b>客户端自己那个 {@code Abilities} 对象</b>
         * —— 它不是每 tick 从网络重建的副本，服务端的能力包只是<b>偶尔</b>把里面几个字段覆写一遍
         * （javap {@code ClientPacketListener.handlePlayerAbilities}：一次性 {@code putfield} 六个字段）。
         * 所以本地把 {@code mayfly} 置 true 之后，客户端会<b>立刻按原版飞行物理移动</b>，
         * 而不是「换个贴图假装在飞」。</p>
         *
         * <h2>服务端视角（诚实评估，结论先说）</h2>
         *
         * <p><b>结论：客户端改本地 mayfly 不会让服务端授予飞行。</b>
         * 服务端只认它自己 {@code Abilities} 里的值 —— javap 实测
         * {@code ServerGamePacketListenerImpl.handlePlayerAbilities}：
         * {@code flying = 包里的 flying && 服务端自己的 abilities.mayfly}，
         * 而服务端那个 {@code mayfly} 由服务端权限决定，客户端能力包改不了它。</p>
         *
         * <p>移动校验同样读服务端自己的 {@code mayfly}（{@code handleMovePlayer} 里
         * {@code getAbilities().mayfly} 是「是否按飞行处理」的判据之一），所以客户端悬停/升降
         * 产生的位移一旦与服务端模拟不一致，就会被原版的「移动不符」纠正拉回
         * （{@code ClientboundPlayerPositionPacket}），带反作弊的服务器还可能判定异常。</p>
         *
         * <p><b>因此有效场景只有</b>：单人 / 局域网（允许作弊）/ 本来就允许飞行的服务器。
         * 普通生存服上不要期待它生效 —— 这是原理限制，不是实现缺陷；默认关闭也正因如此。</p>
         * <h2>本实现修掉的 bug（用户明确要求）</h2>
         *
         * <p>「跨维度 / 重进游戏后飞行就失效」的根因是<b>把用户意图编码成了
         * 对 {@code LocalPlayer} 实例的弱引用 + {@code ==} 身份比较</b>，
         * 而换维度 / 重生 / 重连时客户端会整体替换 {@code LocalPlayer} 与 {@code ClientLevel}，
         * 服务端同时重发能力包把新实例的 {@code mayfly} 写回 false，
         * 那种做法却没有时机钩子把意图重新施加到新实例上。
         * 完整推导 + 本实现的四条对策（意图与实例解耦、显式识别实例更换、
         * 显式时机钩子、克制地尊重服务端收回）写在
         * {@link LocalFlightState} 的类注释里。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings CLIENT_FLIGHT = new ConfigBooleanHotkeyedWithSettings(
                "localFlight", false, "", PersonalConfig.LocalFlight.Flight.OPTIONS,
                "客户端飞行 —— 本地开启原版飞行物理（悬停 / 升降），换维度、重生、重进世界都会自动重建状态；"
                        + "纯客户端：服务端不会因此授予飞行，严格校验的服务器会把你拉回，"
                        + "子设置里可以选择是否跟随服务端收回飞行权限").apply(PREFIX);

        /**
         * <b>农夫</b>（需求 #16）—— 自动补种 / 收割 / 骨粉催熟。
         *
         * <h2>为什么是五个平级功能，而不是一个「自动农作」总开关</h2>
         *
         * <p>用户原话：「<b>自动农作不是一个功能，他的子功能才应该是正常的功能[且都要有独立的配置]</b>」。
         * 所以在 2026-10-16 的重构里，旧的单个 {@code AUTO_HARVEST}（{@code "farmAuto"}）被删除，
         * 换成这里的<b>五个各自的 {@code ConfigBooleanHotkeyedWithSettings}</b>：
         * 农夫（本项）/ 除草（{@link #AUTO_HARVEST_WEED}）/ 自动喂食（{@link #AUTO_HARVEST_FEED}）/
         * 自动剪毛（{@link #AUTO_HARVEST_SHEAR}）/ 自动钓鱼（{@link #AUTO_HARVEST_FISHING}）。
         * 五个都能在配置界面<b>第一层</b>直接开关、
         * 各带独立热键、各带自己的子设置
         * （{@link PersonalConfig.FarmCropRunner} 等五个类）。</p>
         *
         * <p><b>老配置能平滑迁移</b>：四个顶层开关的配置名
         * （{@code farmAutoFarmer} / {@code farmAutoWeed} / {@code farmAutoFeed} /
         * {@code farmAutoFishing}）就是旧版那四个<b>子开关</b>的名字，
         * 所以旧 JSON 里已经打开的子功能在新版里仍然是「开」的。
         * 2026-10-17 新增的 {@code farmAutoShear}（自动剪毛）是<b>全新的键</b>，
         * 旧版没有对应项，因此升级后它一律是默认的 false —— 老用户不会被动获得新行为。</p>
         *
         * <h2>实现基准</h2>
         *
         * <p>本功能是<b>纯客户端</b>的（{@code 元数据} 只有 {@code client} + {@code modmenu}
         * 入口点、{@code "mixins": []}，jar 里没有任何 mixin 配置与服务端包），
         * 所以「纯客户端能不能做到这一套」这件事本身就是答案。</p>
         *
         * <p>档位划分按 <b>8 档单选</b>（{@code weed / plant / bonemeal / harvest / hoe /
         * farmer / feed / fishing}，靠热键轮换），其中 {@code farmer} 只是
         * {@code PlantMode + 收割模式} 的复合、<b>不含</b>催熟。本工程按用户要求拆成五个独立功能
         * （2026-10-17 又把原来的「喂食含剪毛」拆成喂食 / 剪毛两个），
         * 并把 {@code bonemeal} 档收进农夫 —— 用户明确要求「必须含催熟」。
         * 逐条对照见 {@link FarmAutomationController} 的类注释
         * （收割 7 类 / 催熟 7 类 / 除草 30 类 / 喂食 25 类判定表全部保持不变）。</p>
         *
         * <p><b>范围</b>：五个功能<b>各自</b>有一个声明区间 <b>0~30</b> 的「范围」子设置，
         * 实际生效值就是本身（用户要求：<b>不再分作弊档</b> —— 改造前那套
         * 「不作弊 ≤ 6 / 作弊 ≤ 30」的四人各自的 {@code farmAuto*CheatMode} 已整体删除）。
         * malilib 的 {@code ConfigInteger} 上下限是 {@code private final}（javap 实测，无 setter），
         * 运行期改不了区间，所以手改 JSON 的越界值由控制器在初始化时收敛回 {@code 0~30}。</p>
         *
         * <p><b>子设置在总开关关闭时也可见、可调</b>（用户要求：不打开功能也能先调好参数）——
         * 这五个功能<b>不再</b>向 {@code ConfigVisibility} 登记「功能关闭就隐藏子设置」的条件；
         * 其它功能的可见性（掉落物形式、盔甲透明度的类型切换等）不受影响。</p>
         *
         * <p><b>纯客户端</b>：只调原版自己的客户端 API
         * （{@code MultiPlayerGameMode.startDestroyBlock / useItemOn / interact / useItem}、
         * {@code Inventory.setSelectedSlot}），<b>不发任何自定义包</b>，
         * 服务端不装本模组也能用。动作前一律用<b>服务端用的同一个交互距离谓词</b>
         * （{@code Player.isWithinBlockInteractionRange(pos, 1.0)} /
         * {@code isWithinEntityInteractionRange(e, 3.0)}）过滤，避免发出必然被服务端丢弃的包
         * —— 这一层是<b>没有</b>的加固。</p>
         *
         * <p><b>与「客户端收割」共存</b>：农夫组里的子设置「与客户端收割互斥」默认开 ——
         * 一旦 {@link #CLIENT_HARVEST} 开着，农夫就跳过与之重叠的「收割成熟作物 / 补种」，
         * 除草 / 催熟 / 喂食 / 剪毛 / 钓鱼照常，两边不会重复动作、也不会互相抢快捷栏槽位。
         * 这一项是本工程独有的（没有「客户端收割」这个概念）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_FARMER = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoFarmer", false, "", PersonalConfig.FarmCropRunner.OPTIONS,
                "自动农夫 —— 自动补种 + 收割范围内成熟的作物 + 用骨粉把未成熟的作物催熟；"
                        + "自己的范围（0~30 格，不再有作弊档分级）、自己的操作间隔与每刻数量、"
                        + "自己的「自动切换快捷栏 / 从背包换出物品」。判定表按整合包里的 "
                        + "自动农商 1.21.11 逐条校正。注意它<b>不是</b>「自动农作」总开关："
                        + "除草 / 喂食 / 剪毛 / 钓鱼是另外四个平级的配置项，各自独立开关"
                        + "（子设置在总开关关闭时也能调）")
                .apply(PREFIX);

        /**
         * <b>除草</b>（需求 #16）—— 自动清掉范围内的杂草 / 枯叶 / 花丛。
         *
         * <p>方块清单（{@code WEED_BLOCKS} 那 30 项）与 1.21.11
         * 等价，「要不要连花一起除」是它的子开关。范围与速度旋钮都是本组自己的
         * （见 {@link PersonalConfig.FarmWeedRunner}）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_WEED = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoWeed", false, "", PersonalConfig.FarmWeedRunner.OPTIONS,
                "自动除草 —— 自动清掉范围内的杂草 / 枯叶 / 花丛等（清单与 自动农商 的 "
                        + "WEED_BLOCKS 30 项一致）；花要不要一起除有独立子开关。"
                        + "与农夫 / 喂食 / 剪毛 / 钓鱼是五个平级的配置项，各自独立开关、"
                        + "各自有范围（0~30）与速度旋钮")
                .apply(PREFIX);

        /**
         * <b>自动喂食</b>（需求 #16，界面显示名「自动繁殖 / Auto Breeding」）
         * —— 喂附近的动物。
         *
         * <p>喂食表（{@code BREEDABLE_WHITELIST}，25 类动物）沿用 {@code 喂食模式}；
         * 交互冷却、只喂能繁殖的子开关、范围与速度旋钮都在本组里
         * （见 {@link PersonalConfig.FarmFeedRunner}）。</p>
         *
         * <p><b>它只管喂食</b>： {@code 喂食模式} 里那条「手上拿剪刀就去剪羊毛」的分支，
         * 2026-10-17 已拆成下面独立的一级功能 {@link #AUTO_HARVEST_SHEAR}，
         * 两件事从此互不触发（同时打开时由控制器决定谁先拿快捷栏，见
         * {@code 本功能}）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_FEED = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoFeed", false, "", PersonalConfig.FarmFeedRunner.OPTIONS,
                "自动繁殖 —— 手上拿着喂食表里的食物时自动喂范围内的动物"
                        + "（喂食表照搬 FeedMode 的 BREEDABLE_WHITELIST，25 类）。"
                        + "与农夫 / 除草 / 剪毛 / 钓鱼是五个平级的配置项，各自独立开关、"
                        + "各自有范围（0~30）与速度旋钮")
                .apply(PREFIX);

        /**
         * <b>自动剪毛</b>（需求 #16）—— 给附近可剪毛的羊剪羊毛。
         *
         * <p>2026-10-17 从 {@link #AUTO_HARVEST_FEED} 里拆出来的<b>新一级功能</b>
         * （配置名 {@code farmAutoShear}，全新的键，默认 false）：
         * 手上（或由本组自动切出）是剪刀时，给范围内 {@code isShearable} 的羊剪毛。
         * 子设置是范围 / 操作间隔 / 每刻数量 / 自动切出剪刀 / 从背包取剪刀
         * （见 {@link PersonalConfig.FarmShearRunner}，里面写明了为什么刻意没有
         * 「只喂能繁殖」与「冷却」这两项 —— 前者是喂食专属，后者被 {@code isShearable} 天然取代）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_SHEAR = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoShear", false, "", PersonalConfig.FarmShearRunner.OPTIONS,
                "自动剪毛 —— 主手 / 副手是剪刀时给范围内可剪毛的羊剪毛；两只手都没有剪刀时"
                        + "按本组的「自动切出剪刀 / 从背包取剪刀」把剪刀切出来（切完沿用与喂食"
                        + "同一套换手与切回逻辑）。与农夫 / 除草 / 喂食 / 钓鱼是五个平级的配置项，"
                        + "各自独立开关、各自有范围（0~30）与速度旋钮")
                .apply(PREFIX);

        /**
         * <b>自动钓鱼</b>（需求 #16）—— 自动收竿 / 抛竿。
         *
         * <p>配置项从原来的 2 项补齐到 <b>26 项</b>，来源是用户点名的
         * 用户提供的配置清单：它的
         * {@code Config.java} / 中文语言文件里那套字段（多杆自动切换、断裂保护、持续模式、
         * 开放水域检测、钓鱼流体、重抛延迟与随机幅度、收竿延迟与次数、自动转动视角、
         * 手臂摆动、钓到东西的提示…）落地；咬钩判定仍保留
         * {@code FishingMode} 那套 30 刻稳定期 + 0.01 / 0.06 阈值，并把这<b>三个常量做成了可调项</b>
         * （= 用户要的「咬钩判定灵敏度」）。逐项对照表与「拿到参考之后仍然没做的部分」
         * 见 {@link PersonalConfig.FarmFishingRunner} 的类注释。</p>
         *
         * <p>用户明确要求钓鱼也暴露与农夫一致的两个速度旋钮（每刻数量 / 间隔 tick），
         * 它们在本组里是独立的一份。范围也是本组自己的一份
         * （{@code farmAutoRangeFishing}，0~30，不再有作弊档分级）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings AUTO_HARVEST_FISHING = new ConfigBooleanHotkeyedWithSettings(
                "farmAutoFishing", false, "", PersonalConfig.FarmFishingRunner.OPTIONS,
                "自动钓鱼 —— 自动收竿并重新抛竿，快捷栏里要有鱼竿。配置按  "
                        + "（/-AutoFish）补齐：多杆自动切换 / 断裂保护（保竿）/ 持续模式 / "
                        + "开放水域检测（可要求「只在开阔水域」）/ 钓鱼流体 / 重抛延迟与随机幅度 / "
                        + "收竿延迟与次数 / 咬钩判定灵敏度（稳定期 + 水平 + 下沉阈值）/ 自动转动视角 / "
                        + "手臂摆动 / 提示方式 / 只在雨天或雷雨 / 只在特定维度；"
                        + "另有与农夫一致的操作间隔与每刻数量、以及 0~30 的检测半径。"
                        + "与农夫 / 除草 / 喂食 / 剪毛是五个平级的配置项，各自独立开关")
                .apply(PREFIX);

        /**
         * <b>附魔台自动补青金石</b> —— 打开附魔台界面时，只要背包里还有青金石，
         * 就让青金石槽一直不缺料。
         *
         * <h2>实现方式：模拟「Shift + 左键」，不碰容器内容</h2>
         *
         * <p>附魔台的青金石槽是<b>服务端容器</b>。客户端直接改 {@code ItemStack} 只会改本地
         * 那一份，服务端并不知道，下一次同步就覆盖回去；严重时还会因为「客户端容器内容与
         * 服务端不一致」被判异常。所以这里走和玩家手动操作<b>完全同一条路</b>：
         * {@code MultiPlayerGameMode#handleInventoryMouseClick(..., ClickType.QUICK_MOVE, ...)}，
         * 等价于「在背包里的青金石上按一下 Shift + 左键」。放进槽位 1、合并到不溢出
         * 都由原版 {@code EnchantmentMenu#quickMoveStack} 自己算，不需要我们猜数量。</p>
         *
         * <h2>让路条件</h2>
         *
         * <ul>
         *   <li>玩家手上正拿着东西（拖拽 / 分堆）时不动手，免得和人的点击抢；</li>
         *   <li>青金石槽里放着别的物品时不动它；</li>
         *   <li>两次自动点击之间至少隔 4 tick —— 服务端的容器同步回来之前本地看到的还是
         *       旧内容，不等一下会连着发好几个同一槽位的点击。</li>
         * </ul>
         *
         * <p>纯客户端交互：只发「Shift + 左键」这一种原版点击包，不改世界、
         * 不改容器内容，也不新增任何协议。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ENCHANT_TABLE_AUTO_LAPIS = new ConfigBooleanHotkeyedWithSettings(
                "enchantTableAutoLapis", false, "", PersonalConfig.EnchantTableAutoLapis.OPTIONS,
                "附魔台自动补青金石 —— 打开附魔台时，只要背包里还有青金石，"
                        + "就自动把青金石槽补满；用掉之后会自动再补，槽位不会空着。"
                        + "实现上和手动「Shift + 左键」完全一致（由原版决定放进哪个槽位），"
                        + "不直接修改容器内容；玩家手上拿着东西时让路。"
                        + "子项可设置补充阈值（≤ 指定数量时才补）。纯客户端")
                .apply(PREFIX);

        /**
         * 鞘翅拖尾 —— 滑翔时在身后留下<b>左右各一条</b>彩色粒子带。
         *
         * <h2>实现形态</h2>
         *
         * <p>实现路线是<b>用原版 {@code trail} 粒子沿贝塞尔曲线撒点</b>，
         * 并且做成<b>左右各一条</b>的彩色粒子带。
         * 目标版本 1.21.11 与本工程一致，无需 API 改写；差异只在映射。
         * 把粒子出生点绑到 {@code ElytraModel} 的左右翼尖，一个翼尖一个 emitter，
         * 所以天然是两条（局部坐标 {@code ±11/16, 21/16, 3/16} 格）。
         * 本工程不用模型矩阵（那需要新增渲染期 mixin），改为按身体 yaw 直接左右偏移，
         * 间距在 2026-10-17 已「定格」为常量 {@code LANE_SPACING}
         * （值 = 用户实测的 {@code 1.0}，配置项与语言键均已删除）。
         * 完整分析与近似差异见 {@link WingTrailParticles} 类注释第 2、3 节。</p>
         *
         * <h2>拖尾是怎么画出来的</h2>
         *
         * <p><b>用的是原版 {@code trail} 粒子，不是自建渲染通道。</b>
         * 在 {@code Player.tick()} 的 {@code TAIL} 里调
         * {@code Level.addParticle(new TrailParticleOption(target, color, duration), ...)}
         * —— 也就是原版的 {@code TrailParticleOption(Vec3 target, int color, int duration)}：
         * 粒子从出生点飞向 {@code target}，飞满 {@code duration} 刻消失；
         * 沿一条二次贝塞尔曲线密集撒这些粒子就连成了彩带（现在左右各撒一条）。
         * 所以<b>不需要</b> {@code ParticleEngine}/{@code ParticleProvider} 注册
         * （原版已注册），<b>不需要</b> {@code SubmitNodeCollector.submitCustomGeometry}
         * 自绘几何，1.21.9+ 的 RenderState 制在这条路线上完全不涉及。</p>
         *
         * <p>javap 实测（1.21.11 官方映射，本工程用的
         * {@code loom.mappings.1_21_11.layered+hash.40545-v2}）：
         * {@code TrailParticleOption} 的规范构造器是 {@code (Vec3, int, int)}
         * （intermediary {@code mf}, {@code <init> (Lftm;II)V}）；
         * {@code ParticleTypes.TRAIL} 的类型是 {@code ParticleType<TrailParticleOption>}；
         * {@code Level.addParticle(ParticleOptions, double×6)} 是 {@code public void}
         * （intermediary {@code method_8406}，即 Yarn 的 {@code addParticleClient}）；
         * {@code Level} 上同名 {@code addParticle} 只有 2 个重载，描述符唯一。</p>
         *
         * <h2>只要拖尾：丢掉了什么</h2>
         *
         * <p>把拖尾与附魔 / 配方 / 战利品标签 / 两个 gamerule 绑在一起。本次<b>只要视觉效果</b>，
         * 所以不注册任何附魔 / 配方 / 数据包 JSON / gamerule；
         * 「打了哪个附魔就出哪个颜色」被换成本组的
         * {@code wingTrailColorMode} + {@code wingTrailColor} 两个配置项，
         * 密度与形态被换成本组的「每段粒子数 + 段间隔 + 散布 + 风格」
         * （「间距 / 宽度 / 高度」三项已于 2026-10-17 定格为常量、配置项删除）。
         * 逐项对照表在 {@link PersonalConfig.WingTrail} 的类注释里。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>{@code 本功能} 注入
         * {@code Player#tick()V}（intermediary {@code method_5773}）的 {@code TAIL}，
         * 回调是 {@code CallbackInfo}（目标返回 {@code void}，签名匹配）。
         * 选 {@code Player} 而非 {@code LocalPlayer} 是因为
         * {@code LocalPlayer.tick() → AbstractClientPlayer.tick() → Player.tick()}
         * 三级都是无参 {@code invokespecial}（javap 实测），一处注入即可覆盖
         * 本机与视野内所有玩家。</p>
         *
         * <h2>纯客户端与关闭时的等价性</h2>
         *
         * <p>只读客户端已同步的位置 / 速度 / 朝向 / 胸甲槽，只往客户端世界加纯视觉粒子，
         * 不发包、不写实体、不碰服务端。总开关默认 <b>false</b>，
         * 关闭时 {@code onPlayerTick} 第一行即 {@code return}，
         * 客户端的 {@code addParticle} 调用序列与原版逐字节相同 ——
         * 三个几何常量（间距/宽度/高度，2026-10-17 定格）也只在开关打开后才会被用到。
         * 完整论证见 {@code 本功能} 类注释第 7 节。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ELYTRA_TRAIL = new ConfigBooleanHotkeyedWithSettings(
                "wingTrail", false, "", PersonalConfig.WingTrail.OPTIONS,
                "鞘翅拖尾 —— 滑翔（或穿着鞘翅）时在身后留下左右各一条可配置颜色的粒子带"
                        + "（左右两条各自独立成带，粒子路线、密度与颜色都由本组配置项决定；"
                        + "颜色、粒子数、风格等都在本组配置项里；"
                        + "左右间距 / 宽度 / 高度已固定，不可调）；"
                        + "纯客户端，不发包不写实体，关闭时与原版完全一致").apply(PREFIX);

        /**
         * 精确台阶破坏（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，未改动既有字段）。
         *
         * <p>破坏「双半砖」（同一个方块里下 + 上两块同类半砖，即 {@code SlabType.DOUBLE}）时，
         * 原版会把整块拆掉并掉 2 个台阶。本功能在破坏<b>成功后</b>把同类台阶补回
         * <b>没被瞄到的那一半</b>，净效果 = 只剩一半：</p>
         * <ul>
         *   <li>瞄下半部破坏 ⇒ 补回上半砖 ⇒ 只剩上半砖。</li>
         *   <li>瞄上半部破坏 ⇒ 补回下半砖 ⇒ 只剩下半砖。</li>
         * </ul>
         *
         * <p>流程：{@code MultiPlayerGameMode.startDestroyBlock} 的 {@code HEAD} 只<b>记录意图</b>
         * （不取消原版破坏），随后每 tick 等该位置真的不再是那个双半砖，
         * 再用 {@code MultiPlayerGameMode.useItemOn} 主动放一块半砖。</p>
         *
         * <p><b>纯客户端</b>：只用原版客户端 API
         * （{@code MultiPlayerGameMode.startDestroyBlock} / {@code useItemOn} /
         * {@code Inventory.setSelectedSlot}），<b>不发任何自定义包</b>；
         * 放置本身走原版 {@code ServerboundUseItemOnPacket}，服务端看到的就是一次普通右键。</p>
         *
         * <p><b>不刷物品</b>：双半砖的掉落本来就是 2 个同类台阶
         * （原版战利品表里那条 {@code block_state_property: type=double → set_count 2}），
         * 破坏前世界 2 → 破坏后世界 0 + 背包 2 → 补 1 后世界 1 + 背包 1，总数守恒。</p>
         *
         * <p><b>生效条件（2026-10-17 起）</b>：必须<b>按住</b>
         * {@link PersonalConfig.PreciseSlabBreaking#MODIFIER} 选定的修饰键（默认 <b>Shift</b>）
         * 去破坏双半砖才会介入；<b>不按修饰键 = 完全原版行为</b>。
         * 想整块拆掉双半砖时不按修饰键直接拆即可。</p>
         *
         * <p>补砖后按住左键继续挖会把补回的那一半也接着拆掉 —— 这是<b>刻意不做抑制</b>
         * （不补回去后抑制再破坏 / 不短暂屏蔽该位置 / 不等松开左键）的结果，
         * <b>不是缺陷</b>。详见 {@link PersonalConfig.PreciseSlabBreaking}
         * 与 {@link ink.xiuming.xtweak.feature.CameraOffset} 的类注释。</p>
         *
         * <p>子设置三项，见 {@link PersonalConfig.PreciseSlabBreaking}。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings PRECISE_SLAB_BREAKING = new ConfigBooleanHotkeyedWithSettings(
                "preciseSlabBreaking", false, "", PersonalConfig.PreciseSlabBreaking.OPTIONS,
                "精确台阶破坏 —— 破坏双半砖（下+上两块同类半砖）时只拆掉你瞄的那一半，"
                        + "另一半自动补回；破坏前世界 2 个台阶、补完后世界 1 + 背包 1，总数不变；"
                        + "纯客户端，放置走原版右键，不发自定义包").apply(PREFIX);

        /**
         * 无限鞘翅耐久（<b>2026-10-24 重建</b>，位置与原来相同，未改动既有字段）。
         *
         * <p>原版扣鞘翅耐久只发生在服务端的 {@code LivingEntity.updateFallFlying()}：
         * 连续滑翔每 <b>20 刻扣 1 点</b>，读的是 {@code fallFlyTicks}，而
         * {@code isFallFlying() == false} 时该字段<b>整型归零</b>。所以本功能做的是：
         * 在跨过第 20 刻之前把胸甲槽换成胸甲（服务端看到未滑翔 ⇒ 计数器归零），
         * 再换回鞘翅并把滑翔重新接上。</p>
         *
         * <p>子设置只有两项 —— 自动切换鞘翅、切换间隔，见
         * {@link PersonalConfig.ElytraDurability}。</p>
         *
         * <p><b>纯客户端</b>：只用原版 {@code MultiPlayerGameMode.handleInventoryMouseClick}
         * 换甲、只发原版已有的 {@code ServerboundPlayerCommandPacket}，不含任何自定义包。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ELYTRA_DURABILITY = new ConfigBooleanHotkeyedWithSettings(
                "elytraDurability", false, "", PersonalConfig.ElytraDurability.OPTIONS,
                "无限鞘翅耐久 —— 滑翔中周期性用 2 游戏刻把鞘翅换成胸甲再换回鞘翅并重新进入滑翔，"
                        + "让服务端的滑翔计时归零、鞘翅永不掉耐久；默认每 18 刻一次").apply(PREFIX);

        /**
         * 猪灵防仇恨自动换金装（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾）。
         *
         * <p>范围内有普通猪灵（{@code Piglin}；{@code PiglinBrute} 不吃金装、僵尸猪灵也不算）时，
         * 从背包换上勾选的那几件金装（默认只换金头盔）；出范围自动换回原装备。
         * 「金装」判定用原版标签 {@code ItemTags.PIGLIN_SAFE_ARMOR}（就是
         * {@code PiglinAi.isWearingSafeArmor} 用的那个），换装走与 ③ 同一套容器点击。</p>
         *
         * <p><b>安全阀</b>：滑翔中不换胸甲槽（会中断滑翔）、不与无限鞘翅耐久抢胸甲槽、
         * 找不到对应金装就跳过并记一条日志、点击失败冷却 20 刻。
         * 已知风险见 {@code 本功能} 的类注释第 4 节。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings PIGLIN_GOLD_ARMOR = new ConfigBooleanHotkeyedWithSettings(
                "piglinGoldArmor", false, "", PersonalConfig.PiglinGoldArmor.OPTIONS,
                "猪灵防仇恨自动换金装 —— 范围[默认 14 格]内有猪灵时自动从背包换金装，"
                        + "默认只换金头盔[头盔/胸甲/护腿/靴子可勾选]；出范围换回原装备；"
                        + "滑翔中不动胸甲槽，找不到金装就跳过；纯客户端，只用原版容器点击").apply(PREFIX);

        /**
         * 配置项收藏夹（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>打开后每个配置行右侧多一个 ★ 按钮，点亮的配置项会稳定置顶显示；
         * 配置界面的按钮行还会多一个「只看收藏」过滤开关。
         * 收藏的配置 id 与过滤状态都存在内部状态里，见
         * {@link PersonalConfig.ConfigFavorites} 与
         * {@link ink.xiuming.xtweak.options.ConfigFavorites}。</p>
         *
         * <p>关闭时：★ 不创建、列表不置顶、也不过滤 —— 行为与本功能加入之前相同。</p>
         */
        public static final ConfigBoolean CONFIG_FAVORITES = new ConfigBoolean(
                "configFavorites", false,
                "配置项收藏夹 —— 每个配置行右侧加一个 ★ 按钮，点亮的配置项稳定置顶；"
                        + "配置界面按钮行可切换只看收藏；关闭后界面与本功能加入前完全一致").apply(PREFIX);

        /**
         * 禁用相机旋转限制（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>原版 {@code LocalPlayer.turn} 把俯仰角夹到 ±90 度；本开关把那个夹取放宽到子设置里的
         * 上限（默认 180 度），于是可以一直看到头顶与脚底。实现见
         * {@code 本功能}，注入点见
         * {@code mixin/LocalPlayerTurnMixin}（{@code @ModifyVariable} 改夹取边界，不重写方法）。</p>
         *
         * <p>子设置一项：{@code unlockedCameraPitchLimit}（默认 <b>180</b>，90~1800 度）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings UNLOCKED_CAMERA = new ConfigBooleanHotkeyedWithSettings(
                "unlockedCamera", false, "", PersonalConfig.UnlockedCamera.OPTIONS,
                "禁用相机旋转限制 —— 把原版俯仰角的 ±90 度夹取放宽到子设置里的上限[默认 180 度]，"
                        + "可以一直看到头顶与脚底；关闭时与原版一致；"
                        + "超过 90 度后画面会翻转、水平鼠标方向与画面相反，属于正常表现")
                .apply(PREFIX);

        /**
         * 穿牌开箱（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>javap 实测 1.21.11 的右键链路：{@code Minecraft.startUseItem()}
         * 遍历 {@code InteractionHand.values()}，对每一只手把 <b>同一个 {@code this.hitResult}</b>
         * 直接传给 {@code MultiPlayerGameMode.useItemOn(LocalPlayer, InteractionHand, BlockHitResult)}
         * —— 后者是整个右键交互唯一的入口（{@code useItemOn} 内再
         * {@code startPrediction(...)} → {@code performUseItemOn}）。所以本功能只在那一个
         * {@code BlockHitResult} 参数上做 {@code @ModifyVariable}（<b>不新增 mixin</b>，
         * 复用已有的 {@code MultiPlayerGameModeMixin}），把「告示牌」换成沿视线继续射线后
         * 真正可交互的方块（{@code BlockState.getMenuProvider != null} 或按钮 / 门 / 床之类的
         * 常见交互方块）。后面不是可交互方块时原样返回，一切都还是原版。</p>
         *
         * <p>子设置两项：{@code signClickThroughScope}（生效范围：空手 / 持有物品 / 均有，默认均有）
         * 与 {@code signClickThroughBypassHotkey}（默认不绑键，<b>按住</b>时临时禁用本功能、右键告示牌恢复原版编辑）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings CLICK_THROUGH_BLOCKS = new ConfigBooleanHotkeyedWithSettings(
                "signClickThrough", false, "", PersonalConfig.SignClickThrough.OPTIONS,
                "穿牌开箱 —— 右键点到告示牌 / 悬挂告示牌时跳过它继续向后看，把后面真正可交互的方块"
                        + "[箱子等]当作右键目标；按住「临时禁用穿牌开箱」热键可恢复原版编辑；"
                        + "后面没有可交互方块时保持原版")
                .apply(PREFIX);

        /**
         * 鞘翅弹跳（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>本实现是<b>客户端速度脉冲版</b>：在 {@code LivingEntity.travelFallFlying}
         * 的 HEAD 记下进入速度、RETURN 判断「已落地 + 速度够快」，给出向上 + 向前的脉冲，
         * 续滑翔走 {@link ElytraGlideStart}（{@code tryToStartFallFlying()} + 发包，
         * 不用跨类 {@code @Shadow}）。纯客户端预测，服务端可能把位置拉回。</p>
         *
         * <p>子设置四项：强度（默认 <b>0.55</b> 格/刻）、最小触发速度（默认 <b>0.35</b>）、
         * 只在滑翔时弹（默认<b>开</b>）、免摔伤（默认<b>关</b>，只清客户端下落距离）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ELYTRA_BOUNCE = new ConfigBooleanHotkeyedWithSettings(
                "elytraBounce", false, "", PersonalConfig.ElytraBounce.OPTIONS,
                "鞘翅弹跳 —— 滑翔中擦到地面时给一个向上+向前的速度脉冲，像打水漂一样继续贴地滑翔；"
                        + "纯客户端预测[服务端可能拉回]；附近有岩浆或虚空时不弹")
                .apply(PREFIX);

        /**
         * 相机微偏移（<b>2026-10-17 新增，同日 ② 改为旋转为主</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p><b>旧实现为什么没效果</b>：只做 ≤0.08 格的<b>位置</b>偏移 —— 0.08 格在 60° 视角下
         * 不到 2 像素，而且位置偏移完全不影响视线方向，所以肉眼看不出来。</p>
         *
         * <p><b>常见的主体是旋转</b>：前后速度 → 俯仰
         * （{@code forwardVelocityPitchFactor} 默认 7.0 度/(格/刻)）、垂直速度 → 俯仰（2.5，带死区）、
         * 侧移 → 翻滚（10.0）、转向 → 翻滚（≈±1.56 度），全部经 {@code damp} 缓动，
         * 再加一路 SimplexNoise 摇晃。疾跑时俯仰约 2.1 度，是旧位置偏移的几十倍。</p>
         *
         * <p>本实现取「速度 → 角度」这一条主链：速度先钳到上限，乘速度系数得到俯仰/翻滚，
         * 一阶低通缓动 + 随速度淡入的摇晃，最后把角度钳到「最大旋转偏移」（默认 2.5 度）——
         * 于是<b>高速时角度完全收敛为常数</b>，鞘翅 1.5~2.0 格/刻也不会把画面拽坏。</p>
         *
         * <p>子设置六项：强度（1.0）、最大旋转偏移（<b>2.5 度</b>，0~15）、
         * 速度系数（<b>7 度</b> per 格/刻，0~30）、速度上限（0.35 格/刻）、
         * 第一人称生效、第三人称生效。实现见 {@code 本功能}，
         * 注入点见 {@code mixin.CameraOffsetMixin}（{@code Camera.setup} 的 RETURN）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings CAMERA_OFFSET = new ConfigBooleanHotkeyedWithSettings(
                "cameraOffset", false, "", PersonalConfig.CameraOffset.OPTIONS,
                "按移动速度给相机加视角旋转偏移[俯仰/翻滚，默认 2~3 度]与极小的位置偏移，带缓动平滑；"
                        + "速度快到上限后角度完全收敛不再变大[高速收敛]；"
                        + "可分别开关第一人称/第三人称，关闭时与原版一致")
                .apply(PREFIX);

        /**
         * 方块实体渲染优化（<b>2026-10-17 新增</b>，⑦a；追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>做法是「远处方块实体不提交渲染」：
         * 在 {@code LevelRenderer} 收集方块实体渲染状态时按「距相机距离 + 视锥」筛掉，
         * 不做任何方块实体逻辑上的改动。有交互价值的方块实体（箱子 / 告示牌 / 床 …）
         * 默认跳过，避免「看不见但其实能开」的困惑。实现见
         * {@link BlockEntityCulling}，
         * 注入点见 {@link ink.xiuming.xtweak.mixin.BlockEntityCullingMixin}。</p>
         *
         * <p>子设置两项：裁剪距离（默认 <b>64</b> 格，16~256）、跳过有交互价值的方块实体（默认<b>开</b>）。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings BLOCK_ENTITY_CULLING = new ConfigBooleanHotkeyedWithSettings(
                "blockEntityCulling", false, "", PersonalConfig.BlockEntityCulling.OPTIONS,
                "方块实体渲染优化 —— 方块实体离相机太远或不在视野里时不再提交渲染"
                        + "[纯客户端裁剪，不影响任何游戏逻辑与服务端]；默认跳过箱子/告示牌/床等有交互价值的方块实体；"
                        + "关闭时与原版一致")
                .apply(PREFIX);

        /**
         * 纹理优化（<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>缓存资源重载时的 mipmap 生成结果：同一张图（同尺寸 + 同内容）只逐像素算一次，
         * 之后直接复用，减少资源包切换 / F3+T 时的卡顿。实现见
         * {@code 本功能}，
         * 注入点见 {@code mixin/MipmapGeneratorMixin}。</p>
         *
         * <p><b>需要前置</b>：用 {@link ConfigBooleanHotkeyedRequired} 声明 {@code sodium} 与
         * {@code fabric-api}；缺一个就变红、压不回 true，{@code getBooleanValue()} 恒为 false，
         * 与原版等价（这条路径与 {@code MOD_LIST_MEMORY} 同一写法）。</p>
         */
        public static final ConfigBooleanHotkeyedRequired TEXTURE_OPTIMIZATION = new ConfigBooleanHotkeyedRequired(
                "textureOptimization",
                false,
                "",
                ImmutableList.of(),
                "纹理优化 —— 缓存资源重载时的 mipmap 生成结果，同一张图不重复逐像素计算；"
                        + "需要 Sodium 与 Fabric API 都在才会启用；关闭或缺少前置时与原版一致",
                "sodium",
                "fabric-api")
        {
            {
                this.apply(PREFIX);
            }
        };

        /**
         * 强制暴击（欺骗版，<b>2026-10-17 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p><b>只有一个开关，没有子设置</b>（用户明确要求）。原理与包序见
         * {@code 本功能}，注入点见
         * {@code 本功能}。</p>
         *
         * <p>javap 实证：暴击由服务端 {@code Player.attack} 用服务端字段判定
         * （{@code fallDistance > 0 && !onGround && !onClimbable && !isInWater
         * && !isPassenger && !isSprinting}）；而 {@code fallDistance} 与 {@code onGround}
         * 分别来自 {@code ServerGamePacketListenerImpl.handleMovePlayer} 里的
         * {@code doCheckFallDamage(...)} 与 {@code setOnGroundWithMovement(packet.isOnGround(), ...)}。
         * 所以攻击前发一个「y 低 0.1、onGround=false」的
         * {@code ServerboundMovePlayerPacket.Pos}，攻击后发真实坐标即可。</p>
         */
        public static final ConfigBooleanHotkeyed FORCE_CRIT = new ConfigBooleanHotkeyed(
                "forceCrit", false, "",
                "强制暴击（欺骗版） —— 攻击前伪造 0.1 格下落与 onGround=false、并临时停疾跑，让服务端判成暴击；只在攻击冷却 ≥ 90% 且目标有效时才发；关闭时与原版一致").apply(PREFIX);

        /**
         * 禁用漏洞反查（<b>2026-10-18 新增</b>，追加在 {@code Features} 末尾，
         * 未改动既有字段，也不重排 {@link #OPTIONS}）。
         *
         * <p>服务端可以把「翻译键」组件塞进告示牌 / 铁砧物品名里：客户端一翻译，关界面时就会把
         * 译文回传，服务端拿它跟各模组的文本词典比对，就能反查你装了哪些模组。本开关把两个原版
         * 回传出口（告示牌编辑预填的 4 行、铁砧重命名的输入框预填值）里的<b>非原版翻译键</b>
         * 还原成原始键名再回传；原版文本、玩家自己输入的文字、单人游戏都不受影响。</p>
         *
         * <p><b>不承诺隐身</b>：它只堵「借文本组件反查」这一条路，不隐藏模组列表
         * （插件通道 / 行为判定仍可发现模组）。实现见
         * {@link ink.xiuming.xtweak.feature.ExploitProbeGuard}，
         * 注入点见 {@code mixin/SignEditScreenMixin} 与 {@code mixin/AnvilScreenMixin}。</p>
         *
         * <p>子设置一项：{@code blockExploitProbeLog}（默认 <b>false</b>）—— 把被还原的翻译键写进日志。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings BLOCK_EXPLOIT_PROBE = new ConfigBooleanHotkeyedWithSettings(
                "blockExploitProbe", false, "", PersonalConfig.ExploitProbe.OPTIONS,
                "禁用漏洞反查 —— 阻止服务端借文本组件反查本机模组[不隐藏模组列表]；"
                        + "只把告示牌编辑与铁砧重命名里服务端下发的非原版翻译键还原成键名再回传；"
                        + "单人游戏不受影响，关闭时与原版一致")
                .apply(PREFIX);

        /**
         * 手动活塞强制破坏（<b>2026-10-19 新增</b>，从原「活塞强制破坏」里拆出来的独立功能）。
         *
         * <p>只有「准星指着的那一格」一种行为：按热键做一次强制破坏。
         * 没有选区模式、没有开始 / 停止、没有每轮间隔；子设置在
         * {@link PersonalConfig.ManualPistonForceBreak}。</p>
         *
         * <p><b>与自动功能的关系</b>：两者共用同一份破坏白名单
         * （{@code PbSharedConfig.WHITELIST}，两个页面都能改、改一个另一个同步），
         * 也共用同一套单格状态机；功能开关互相独立。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings MANUAL_PISTON_FORCE_BREAK = new ConfigBooleanHotkeyedWithSettings(
                "manualPistonForceBreak", false, "", PersonalConfig.ManualPistonForceBreak.OPTIONS,
                "手动活塞强制破坏 —— 按热键对准星指着的白名单方块做一次强制破坏；"
                        + "没有选区 / 模式 / 批量，适合临时拆单个方块；与自动功能共用同一份白名单")
                .apply(PREFIX);



        /**
         * <b>「容器填充」</b>（自动 / 轻自动化，2026-10-21 新增）—— 复制一个白名单容器的内容为快照，
         * 再粘贴到另一个同类容器；材料从玩家背包获取，物品必须与快照逐项一致（含组件/NBT）。
         *
         * <p>复制/粘贴都通过「静默开箱」完成：真实右键打开容器菜单但不渲染 GUI，因此不会打断玩家界面，
         * 也满足「操作过程中禁止打开 UI」的要求。子设置在 {@link ContainerFillConfig}。</p>
         *
         * <p>粘贴前会先做完整的容量 / 材料模拟（目标容器已有物品必须能装回背包、快照所需材料必须够），
         * 模拟不通过就不动任何东西；粘贴过程中目标方块会高亮并在动作栏显示进度，
         * 玩家一旦打开界面就中止并把目标方块橙色高亮，直到下一次粘贴。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings CONTAINER_FILL = new ConfigBooleanHotkeyedWithSettings(
                "containerFill", false, "", ContainerFillConfig.OPTIONS,
                "容器填充 —— 复制准星指向的白名单容器内容为快照，再粘贴到另一个同类容器；"
                        + "先模拟容量/材料、逐格修复、支持 AB 两份快照与 LPC 式方块白名单；"
                        + "粘贴中禁止打开界面，失败方块会橙色高亮到下一次粘贴")
                .apply(PREFIX);

        /**
         * <b>「范围填充」</b>（轻自动化）—— 两点框选后按普通/马赛克批量放置方块。
         * 子设置见 {@link AreaFillConfig}。
         */
        public static final ConfigBooleanHotkeyedWithSettings AREA_FILL = new ConfigBooleanHotkeyedWithSettings(
                "areaFill", false, "", AreaFillConfig.OPTIONS,
                "范围填充 —— 两点框选后普通/马赛克批量填充；可选只填空气或破坏原有方块；"
                        + "材料从背包取、用完停止，够不到的格子暂停并橙色提示")
                .apply(PREFIX);

        /**
         * <b>「显示挖掘耗时」</b>（调试）—— 挖完一个方块后在动作栏报出本次耗时。
         *
         * <p>原版没有任何挖速反馈，而这个模组有几项功能直接影响挖速
         * （{@link #THRESHOLD_MINING 阈值挖掘}）。
         * 开启本项后，挖完会看到类似：</p>
         *
         * <pre>
         * 挖掘耗时 5 tick（0.25s） ｜ 活塞 ｜ 站在地上
         * 挖掘耗时 23 tick（1.15s） ｜ 石头 ｜ 离地 1.20 格（原版空中惩罚 ×5）
         * </pre>
         *
         * <p>于是开关「禁用空中破坏降速」前后各挖一次同一方块，就能直接看到差别。
         * 本项<b>不改变任何游戏行为</b>，只输出一行文字，所以归「调试」分类。</p>
         */
        public static final ConfigBooleanHotkeyed SHOW_MINING_TIME = new ConfigBooleanHotkeyed(
                "showMiningTime", false, "",
                "显示挖掘耗时 —— 挖完一个方块后在动作栏报出本次耗时（tick + 秒），"
                        + "用来直观对比「禁用空中破坏降速」「阈值挖掘」等功能的实际效果[默认关]")
                .apply(PREFIX);

        /**
         * <b>「高亮测试」</b>（调试）—— 右键方块把它框起来，用来肉眼验证渲染管线。
         *
         * <p>打开后<b>右键任意方块</b>就把它加入高亮列表；<b>再右键同一格</b>则取消。
         * 高亮只存在于客户端内存里（不写世界、不发包），换维度按维度分开存，
         * 所以它既不会污染存档，也不会把别的维度的坐标画错地方。</p>
         *
         * <p>子设置（{@link PersonalConfig.BlockHighlightTest}）四项：</p>
         * <ul>
         *   <li><b>颜色</b> —— malilib 自带取色器，玩家自己调；</li>
         *   <li><b>穿透渲染</b> —— 是否忽略深度测试（穿墙可见），默认开；</li>
         *   <li><b>渲染边框</b> —— 方块 12 条棱，默认开；</li>
         *   <li><b>渲染面</b> —— 方块 6 个面，默认关（开着一堆方块会糊住视线）。</li>
         * </ul>
         *
         * <p>它归「调试」分类：这个功能本身不改变游戏行为，唯一用途是
         * <b>把「管线 / 顶点格式 / 深度测试」这三件事的假设摆到画面上给人看</b> ——
         * 排查「开光影后高亮不见了」这类问题时，先看这里的框能不能画出来。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings BLOCK_HIGHLIGHT_TEST =
                new ConfigBooleanHotkeyedWithSettings(
                        "blockHighlightTest", false, "", PersonalConfig.BlockHighlightTest.OPTIONS,
                        "高亮测试 —— 右键方块把它加入高亮；再右键同一格取消")
                        .apply(PREFIX);

        /**
         * <b>「显示示例页签」</b>（调试）—— 配置界面里各种控件类型的演示页。
         *
         * <p>普通玩家用不到，默认关闭；打开后配置界面最后会多出「示例」页签。
         * 切换后配置界面会立即重建页签（不需要重启）。</p>
         */
        public static final ConfigBoolean SHOW_EXAMPLE_TAB = new ConfigBoolean(
                "showExampleTab", false,
                "显示示例页签 —— 在配置界面最后显示各种控件类型的演示页[默认关]；"
                        + "只是界面展示，不改变任何游戏行为")
                .apply(PREFIX);

        /**
         * <b>「使用 YACL 风格界面」</b>（通用）—— 配置界面外观。
         *
         * <p>移植自 Lucidity 的 {@code yacl_like_config}：开启后配置界面换成
         * YACL 风格的页签（原版 {@code widget/tab*} 贴图、单行、可横向滚动）
         * 与全景模糊背景，并隐藏 malilib 的整屏暗色底。</p>
         *
         * <p><b>只改外观</b>：配置值、功能行为、热键都不变。开关本身也是一行配置，
         * 切换后由 {@code ConfigLiveUpdate} 派发、界面自动重建 —— 所以页签按钮会
         * <b>立刻</b>换成新样式，不需要关掉重开（Lucidity 原版在这里有个 bug：
         * 只包了 {@code addButton}，已经建好的按钮不会更新）。</p>
         *
         * <p>横向滚动：鼠标在页签行上滚轮即可左右滚动；页签过多时右侧也会出现
         * 滚动指示箭头（沿用原版的折行判断，不改动功能分类）。<b>默认关</b>。</p>
         */
        public static final ConfigBoolean YACL_STYLE = new ConfigBoolean(
                "yaclStyleConfig", false,
                "使用 YACL 风格界面 —— 配置界面改用 YACL 风格的页签与背景"
                        + "[只改外观，不改任何功能；页签可横向滚动；切换后立即生效；默认关]")
                .apply(PREFIX);

        /**
         * <b>「显示测试项目」</b>（调试）—— 把尚未完成、已知有问题的功能显示出来。
         *
         * <h2>什么是测试项目</h2>
         *
         * <p>指<b>没做完、或者已知有问题且不好修</b>的功能。它们仍然是独立的开关、
         * 仍然默认关闭，只是不该出现在日常界面里，所以默认<b>整行隐藏</b>；
         * 需要它们时打开本项，这些功能会重新出现，并且<b>功能名显示为蓝色</b>，
         * 与正式功能一眼区分。</p>
         *
         * <p>名单只有一份，在 {@link ink.xiuming.xtweak.options.TestProjects#IDS}；
         * 增减成员只改那一处，界面侧不用动。</p>
         *
         * <p><b>隐藏只影响显示</b>：已经绑定的热键仍然生效，功能代码读到的开关值也不变。
         * 真正危险的功能不能只靠这一项兜底，仍应默认关闭并在入口自行判断。</p>
         *
         * <p>切换后配置界面立即重建列表（显隐变化会进列表结构指纹），不需要重启。</p>
         */
        public static final ConfigBoolean SHOW_TEST_PROJECTS = new ConfigBoolean(
                "showTestProjects", false,
                "显示测试项目 —— 把尚未完成、已知有问题的功能一并显示在配置界面里[默认关]；"
                        + "打开后这些功能的名字显示为蓝色，关掉则整行隐藏；"
                        + "只是界面展示，不改变任何游戏行为")
                .apply(PREFIX);

        /**
         * <b>「阈值挖掘」</b>（特殊）—— 全局限用：进度到阈值就提前收尾，不等挖满。
         *
         * <p>原版客户端要 {@code destroyProgress >= 1.0} 才发 STOP，但服务端接受 STOP 的门槛
         * 是<b>硬编码 0.7</b>（{@code ServerPlayerGameMode} 字节码实测）。本功能把客户端进度
         * 提前推到 1.0，让原版立刻走「完成」分支 ⇒ 进度条到阈值就破，不必挖满。</p>
         *
         * <p><b>兼容性</b>：本模组自己发起的挖掘（活塞强制破坏 / 精确台阶 / 收割 / 清理）
         * 一律让开（靠 {@code SelfActionGuard} 的凭证判断）；并且只有「服务端估算也过了 0.7」
         * 时才写满，避免 STOP 被拒造成假成功。子设置在
         * {@link ink.xiuming.xtweak.feature.ThresholdMining}。</p>
         */
        public static final ConfigBooleanWithSettings THRESHOLD_MINING = new ConfigBooleanWithSettings(
                "thresholdMining", false,
                ImmutableList.of(ink.xiuming.xtweak.feature.ThresholdMining.THRESHOLD_PERCENT),
                "阈值挖掘 —— 挖任何方块时，客户端进度到阈值就提前发 STOP，不等挖满；"
                        + "默认 70%%（服务端门槛下限），对原版挖掘与其它模组都生效，"
                        + "与活塞强制破坏 / 精确台阶等本模组功能自动让开、不抢时序")
                .apply(PREFIX);


        /**
         * <b>「常见崩溃拦截」</b>（修复）—— 渲染失败时跳过该对象，游戏继续，并在聊天栏告诉你
         * 是哪个方块 / 实体出的问题。
         *
         * <p>只拦<b>渲染层</b>（实体渲染、方块实体渲染）：渲染是幂等、可重试、无副作用的，
         * 这帧不画下一帧再试，世界状态一点没变。绝不拦世界逻辑 / 网络包 / 内存溢出 ——
         * 那些吞掉会比崩溃更难排查。</p>
         *
         * <p>提示策略：<b>同一个对象只提示一次</b>（不刷屏），玩家离开超过
         * {@code crashGuardRepriseDistance} 格再回来会重新提示。日志里写完整可诊断信息
         * （异常类型 + 消息 + 关键栈帧 + 定位坐标），方便直接贴给 AI 分析。</p>
         */
        public static final ConfigBooleanWithSettings CRASH_GUARD = new ConfigBooleanWithSettings(
                "crashGuard", false,
                ImmutableList.of(ink.xiuming.xtweak.feature.fix.CrashGuard.REPRISE_DISTANCE),
                "常见崩溃拦截 —— 拦截渲染失败 / 模型贴图取值失败 / 数值为 null 这类可安全跳过的异常，"
                        + "跳过这一次绘制并在聊天栏告诉你是哪个方块或实体出的问题"
                        + "[默认关；只拦渲染层，绝不吞世界逻辑或内存溢出]")
                .apply(PREFIX);


        /**
         * <b>「日志等级」</b>（调试）—— 控制本模组输出多详细的日志。
         *
         * <h2>为什么做成一级功能而不是隐藏开关</h2>
         *
         * <p>经验库 {@code cfg-01} 记录过一个真实误判：按关键字统计日志得到 0 条，
         * 于是判定「代码没执行」，实际是那条日志被调试开关屏蔽了 —— 白跑一轮。</p>
         *
         * <p>所以这里把等级做成<b>界面上可见、可切换</b>的档位：
         * 排查问题时调到 {@code VERBOSE} 就能看到逐格诊断，排查完调回 {@code NORMAL}。</p>
         *
         * <p><b>铁律</b>：{@code WARN} / {@code ERROR} 永远输出，不受此项影响 ——
         * 失败原因、残留、崩溃拦截记录这类决定性证据必须始终可见。</p>
         *
         * <p><b>为什么用 ConfigBooleanWithSettings（而不是纯子项）</b>：
         * 本工程的「功能列表」是按 {@code Category} 分组渲染的，只有登记为一级开关才会
         * 出现在界面上；同时本项<b>不改变任何游戏行为</b>，只影响日志，所以放在「调试」分类。</p>
         */
        public static final ConfigBooleanWithSettings LOG_LEVEL = new ConfigBooleanWithSettings(
                "logLevel", true, PersonalConfig.Debug.OPTIONS,
                "日志等级 —— 控制本模组输出多详细的日志：QUIET[只 WARN/ERROR] / NORMAL[默认，加 INFO] / "
                        + "VERBOSE[加 DEBUG，排查问题用] / TRACE[最细]；"
                        + "WARN 与 ERROR 永远输出，不受此项影响；本项只影响日志，不改变游戏行为")
                .apply(PREFIX);

        /**
         * <b>优化 / QoL 分组</b>（2026-10-20 新增，追加在本类末尾，未改动既有字段）。
         *
         * <p>这一组是本轮从两个客户端优化模组里筛选出来的功能，全部<b>独立开关、默认全部关闭</b>：
         * 刚进游戏时与原版逐字一致，由玩家按需打开（不改配置就不会有任何行为变化）。
         * 展示框渲染优化、禁用连接超时、禁用数据包踢出、强制进入服务器、
         * 禁用网络协议错误、MiniHUD 掉帧优化、多线程投影加载、Iris 调试管线兼容。
         * 前四个是纯客户端行为；MiniHUD / Litematica 两项是软依赖，没装时
         * 配置项标红且不可开启（见 {@link ConfigBooleanHotkeyedRequired} 与
         * {@link ink.xiuming.xtweak.feature.opt.OptAvailability}）。</p>
         */

        /**
         * 展示框渲染优化（性能，默认关）。
         *
         * <p>地图墙的主要开销是每个展示框每帧重建地图渲染状态；打开后默认只隐藏地图内容，
         * 普通物品、展示框本体照常显示。子设置里可以改成「隐藏所有物品」或「只看火焰裁剪」。
         * 关闭时四个注入点全部原样调用原方法，渲染行为与原版逐字一致。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings ITEM_FRAME_OPTIMIZATION = new ConfigBooleanHotkeyedWithSettings(
                "itemFrameOptimization", false, "", PersonalConfig.ItemFrameOptimization.OPTIONS,
                "展示框渲染优化 —— 跳过地图/物品的每帧模型解析与提交，地图墙不再每帧重建；"
                        + "默认关闭；打开后默认只隐藏地图内容，展示框本体照常显示；"
                        + "纯客户端渲染裁剪，不影响游戏逻辑与服务端")
                .apply(PREFIX);

        /**
         * 禁用连接超时（默认关）。
         *
         * <p>只拦截读超时异常，不吞其它网络错误；打开后加载超大投影/服务端卡顿时不再因超时退回标题界面。
         * 关闭时 {@code exceptionCaught} 的取消分支不执行，{@code TimeoutException} 照常抛给原版断开逻辑。</p>
         */
        public static final ConfigBooleanHotkeyed DISABLE_CONNECTION_TIMEOUT = new ConfigBooleanHotkeyed(
                "disableConnectionTimeout", false, "",
                "禁用连接超时 —— 服务端一时没响应时不再因读超时断开连接（只拦截超时异常，其它网络错误照旧处理）；默认关闭")
                .apply(PREFIX);

        /**
         * 禁用数据包踢出（默认关）。
         *
         * <p>打开后解码失败的数据包被丢弃而不是升级成断线；服务端装了客户端没有的模组时更不容易被踢。
         * 关闭时解码异常原样重抛，不改变原版的断线判定。</p>
         */
        public static final ConfigBooleanHotkeyed DISABLE_PACKET_KICK = new ConfigBooleanHotkeyed(
                "disablePacketKick", false, "",
                "禁用数据包踢出 —— 无法解码的数据包只丢弃、不让整条连接断开；纯客户端容错，不向服务端发送任何数据；默认关闭")
                .apply(PREFIX);

        /**
         * 强制进入服务器（默认关）。
         *
         * <p>跳过 Fabric 注册表同步：服务端有客户端没有的注册项时也能进服。代价是缺失内容
         * 在客户端拿不到正确 id，属于玩家自己承担的取舍，所以默认关闭。</p>
         */
        public static final ConfigBooleanHotkeyed FORCE_JOIN_SERVER = new ConfigBooleanHotkeyed(
                "forceJoinServer", false, "",
                "强制进入服务器 —— 跳过 Fabric 注册表同步，服务端有客户端没有的模组内容时也允许进服；"
                        + "代价是缺失内容可能显示为未知方块/物品；纯客户端行为，不发伪造包；默认关闭")
                .apply(PREFIX);

        /**
         * 禁用网络协议错误（默认关）。
         *
         * <p>打开后「包能解码、但客户端处理失败」时只记日志不断线；与「禁用数据包踢出」互补。
         * 关闭时两个出口都不取消，原版断开流程不变。</p>
         */
        public static final ConfigBooleanHotkeyed DISABLE_NETWORK_PROTOCOL_ERROR = new ConfigBooleanHotkeyed(
                "disableNetworkProtocolError", false, "",
                "禁用网络协议错误 —— 单个数据包处理失败时只记录日志、不触发断开；与「禁用数据包踢出」互补；默认关闭")
                .apply(PREFIX);

        /**
         * MiniHUD 掉帧优化（软依赖，默认关）。
         *
         * <p>打开后把 MiniHUD 的 HUD 行重建从渲染线程挪到后台线程；没有 MiniHUD 时
         * 本项标红且不可开启（{@code ConfigBooleanHotkeyedRequired} + 可用性置灰）。
         * 关闭时 {@code updateLines} 的 List 写入不被重定向、调用仍在渲染线程同步执行。</p>
         */
        public static final ConfigBooleanHotkeyedRequired OPT_MINI_HUD = new ConfigBooleanHotkeyedRequired(
                "optMiniHud", false, "", ImmutableList.of(),
                "MiniHUD 掉帧优化 —— 把 MiniHUD 的信息行重建挪到后台线程，减少渲染线程开销；"
                        + "只优化 MiniHUD 自身的 HUD，不影响 X-Tweak 的其它功能；需要安装 MiniHUD；默认关闭",
                "minihud")
        {
            {
                this.apply(PREFIX);
            }
        };

        /**
         * 多线程投影加载（软依赖，默认关）。
         *
         * <p>把 Litematica 的 {@code DataManager.load()} 挪到后台线程；默认关闭，
         * 因为 Litematica 的数据结构并非为跨线程设计，遇到竞态时关掉即可。</p>
         */
        public static final ConfigBooleanHotkeyedRequired ASYNC_LITEMATICA_LOAD = new ConfigBooleanHotkeyedRequired(
                "asyncLitematicaLoad", false, "", ImmutableList.of(),
                "多线程投影加载 —— 把 Litematica 的投影放置数据加载放到后台线程，进世界/切维度时减少卡顿；"
                        + "默认关闭（Litematica 数据结构未为跨线程设计，遇到异常请关掉）；需要安装 Litematica",
                "litematica")
        {
            {
                this.apply(PREFIX);
            }
        };

        /**
         * 光影兼容（默认关）。
         *
         * <p>打开后把原版 {@code DEBUG_*} 与 {@code LINES} / {@code LINES_TRANSLUCENT} 渲染管线
         * 注册到 Iris 的 {@code BASIC} program 上，修复光影包下
         * {@code Missing program minecraft:pipeline/debug_filled_box} 导致高亮/选区框不显示的问题。</p>
         *
         * <p>纯本模组实现：只用 Iris 官方 API {@code IrisApi.assignPipeline}，不依赖任何第三方库；
         * 没装 Iris 时一次都不执行，关闭时也没有任何轮询。代价是几何仍由光影的 program 绘制，
         * 颜色会受雾/曝光影响（见 {@link ink.xiuming.xtweak.feature.opt.IrisDebugPipelineCompat} 的类注释）。</p>
         */
        public static final ConfigBooleanHotkeyed IRIS_DEBUG_PIPELINE_FIX = new ConfigBooleanHotkeyed(
                "irisDebugPipelineFix", false, "",
                "光影兼容（高亮/选区） —— 装了 Iris 且开着光影时，把原版调试与线框渲染管线映射到光影包的 program，"
                        + "修复方框/选区框不显示的问题；纯本模组实现，不依赖其它模组；"
                        + "映射后颜色仍受光影影响，不是完整光影兼容；默认关闭")
                .apply(PREFIX);

        /**
         * <b>「创造无方块碰撞」</b>（特殊）—— 创造模式下让方块不再阻挡玩家移动。
         *
         * <h2>为什么纯客户端有意义</h2>
         *
         * <p>创造模式下服务端<b>不模拟玩家的位置</b>（只按客户端上报的坐标采纳），
         * 于是「碰撞」这件事在客户端侧就足以决定你走到哪里：本地玩家不再被方块挡住，
         * 客户端把新坐标照常上报，服务端跟着采纳。</p>
         *
         * <p><b>前提是服务端确实不校验创造玩家的位置</b>。若服务端仍然模拟/拉回，
         * 表现就是走到墙里被弹回来 —— 那不是本功能出错，而是服务端不接受，
         * 客户端改不了。这一点已如实写进 comment。</p>
         *
         * <h2>注入点</h2>
         *
         * <p>打在 {@code Entity.collectColliders(...)} 里那一次
         * {@code Level.getBlockCollisions(...)} 调用上（javap 实测：它是移动碰撞的
         * 唯一漏斗，{@code move → collide → collectColliders} 与
         * {@code collideBoundingBox → collectColliders} 都汇到这里）。
         * 不去改 {@code CollisionGetter.getBlockCollisions} 的 HEAD，是因为那会影响
         * 「放方块 / 潜行防掉边 / 落点判定」等一堆与移动无关的判定。</p>
         *
         * <p><b>默认关</b>；关闭时注入点直接放行，与原版逐字一致。</p>
         */
        public static final ConfigBooleanHotkeyed CREATIVE_NO_BLOCK_COLLISION = new ConfigBooleanHotkeyed(
                "creativeNoBlockCollision", false, "",
                "创造无方块碰撞 —— 创造模式下让方块不再阻挡玩家移动"
                        + "[仅客户端生效；需要服务端不校验创造玩家的位置，否则会被拉回；默认关闭]")
                .apply(PREFIX);

        /**
         * <b>「双击无法放回修复」</b>（修复）—— 修原版 <b>MC-306262</b>。
         *
         * <h2>原版为什么会这样</h2>
         *
         * <p>GUI 里的「双击同类物品收集」靠 {@code AbstractContainerScreen} 的
         * {@code doubleclick} 布尔：{@code MouseHandler} 判定「与上一次点击同一个界面、
         * 同一个按键、间隔 &lt; 250 ms」就把它置真，松开鼠标时改发
         * {@code ClickType.PICKUP_ALL}（往光标里聚拢同类物品）。</p>
         *
         * <p>{@code AbstractContainerMenu.doClick} 的 {@code PICKUP_ALL} 分支里
         * <b>只有「往光标加」一条写路径</b>，而且光标那堆一满就直接跳出、什么都不做
         * （javap 实测偏移 1739 {@code if_icmpge} ⇒ 1869 return）。
         * 问题是 {@code lastClickSlot} 每次点击都会更新，于是<b>只要还在 250 ms 窗口内
         * 快速连点同一格，每一次都被判成双击</b>，每一次都是「光标已满的 PICKUP_ALL」——
         * 玩家看到的就是「刚刚收集完，短时间内怎么点都放不回去」。</p>
         *
         * <h2>修法</h2>
         *
         * <p>只改 {@code doubleclick} 这一个布尔：记住「刚刚真的发出过 PICKUP_ALL 的槽」，
         * 在那之后的 250 ms 窗口内，松开鼠标前把它压回 false，让这一次走正常的
         * {@code PICKUP}（也就是能放回）。停手 250 ms 后恢复原版双击收集。</p>
         *
         * <p><b>默认关</b>；关闭时注入点第一行就返回，与原版逐字一致。</p>
         */
        public static final ConfigBooleanHotkeyed DOUBLE_CLICK_RESTORE_FIX = new ConfigBooleanHotkeyed(
                "doubleClickRestoreFix", false, "",
                "双击无法放回修复 —— 修 MC-306262：双击收集同类物品后短时间内无法放回")
                .apply(PREFIX);

        /**
         * <b>「按键绑定连点修复」</b>（修复）—— 攻击/交互键绑到键盘后长按变成高频点击。
         *
         * <h2>原版为什么会这样</h2>
         *
         * <p>攻击 / 交互键默认是<b>鼠标</b>绑定，鼠标按键只有「按下 / 松开」两个事件，
         * 一次长按只会让 {@code clickCount} 加 1。一旦把这两个键改绑到<b>键盘</b>，
         * 操作系统会持续送 GLFW 的 <b>REPEAT（action=2）</b>事件，而
         * {@code KeyboardHandler.keyPress} 只判 {@code action != 0}（javap 实测偏移 971
         * {@code ifne}），于是 PRESS 与 REPEAT <b>都</b>会执行
         * {@code KeyMapping.click(...)} ⇒ {@code clickCount} 每次重复 +1。</p>
         *
         * <p>{@code Minecraft.handleKeybinds()} 是 {@code while (keyAttack.consumeClick())}
         * 把积压的计数<b>一次抽干</b>，所以一个 tick 里能打出好几发
         * {@code startAttack()} / {@code startUseItem()} —— 观感就是「长按高频点击」。</p>
         *
         * <h2>修法</h2>
         *
         * <p>在 {@code keyPress} 入口只拦一种事件：<b>键盘重复事件（action == 2）</b>
         * 且<b>不在任何界面里</b>且该事件确实匹配攻击 / 交互绑定。
         * 单击（action == 1）永不拦，长按仍然走原版
         * {@code keyAttack.isDown()} / {@code keyUse.isDown()} 那两条「按 tick」的通路 ——
         * 与鼠标绑定的行为完全一致。</p>
         *
         * <p><b>默认关</b>；关闭时注入点第一行就返回，与原版逐字一致。</p>
         */
        public static final ConfigBooleanHotkeyed KEYBIND_REPEAT_FIX = new ConfigBooleanHotkeyed(
                "keybindRepeatFix", false, "",
                "按键绑定连点修复 —— 攻击/交互键绑到键盘后，长按不再高频点击")
                .apply(PREFIX);

        /**
         * <b>「按键覆盖修复」</b>（修复）—— 长按丢弃时按别的键（例如前进）不会再中断丢弃。
         *
         * <p>本功能专治这一类问题：<b>原版长按连发靠操作系统的按键自动重复驱动</b>，
         * 而窗口系统只会重复<b>最近按下的那个键</b> —— 所以「按住丢弃键 + 按前进」
         * 会让重复事件被前进键抢走，丢弃随之中断。同一根因还会影响别的长按行为。</p>
         *
         * <h2>修法与边界</h2>
         *
         * <p>把「连续丢」改成客户端自己按固定节奏驱动（不再依赖系统重复）：
         * HEAD 先吃掉 {@code keyDrop} 的点击让原版循环空转，再用与原版<b>完全相同</b>的
         * {@code player.drop(hasControlDown())} + {@code swing(MAIN_HAND)} 自己丢。
         * 因此 {@code Ctrl+Q} 丢整堆、旁观者跳过、丢成功才挥手这些语义都保留。</p>
         *
         * <p>节奏由子设置（{@link PersonalConfig.HoldToDropFix}）控制，默认 300 ms 后
         * 每秒 20 个；<b>默认关</b>，关闭时原版逐字不变。</p>
         */
        public static final ConfigBooleanWithSettings HOLD_TO_DROP_FIX = new ConfigBooleanWithSettings(
                "holdToDropFix", false,
                PersonalConfig.HoldToDropFix.OPTIONS,
                "长按丢弃修复 —— 按住丢弃键连续丢时，按下其它键（例如前进）不会再中断丢弃"
                        + "[原版靠系统按键重复驱动，窗口系统只会重复最近按下的键；"
                        + "本功能改成按固定节奏驱动；默认关]")
                .apply(PREFIX);

        /**
         * 自动活塞强制破坏（配置 id 沿用 {@code pistonForceBreak}，老配置里的开关状态不丢）。
         *
         * <p>用「放活塞 → 拉杆 → 挖活塞」的流程，把服务端拒绝正常破坏的白名单方块强行拆掉。
         * 选区支持 <b>角点 / MiniHUD 形状 / 投影当前选区</b> 三种模式；MiniHUD / 投影是软依赖，
         * 未安装时对应模式不可用，其余模式不受影响。区域之上还可以叠「坐标过滤」，
         * 按某个坐标轴裁掉一部分方块。</p>
         *
         * <p>手动单格已经拆成独立功能 {@link #MANUAL_PISTON_FORCE_BREAK}，不再出现在本功能的模式里。
         * 子设置在 {@link PersonalConfig.PistonForceBreak}，状态机见
         * {@link ink.xiuming.xtweak.feature.piston.PistonForceBreak} 的类注释。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings PISTON_FORCE_BREAK = new ConfigBooleanHotkeyedWithSettings(
                "pistonForceBreak", false, "", PersonalConfig.PistonForceBreak.OPTIONS,
                "自动活塞强制破坏 —— 框选/选择区域后自动逐格强制破坏白名单方块；"
                        + "选区支持角点 / MiniHUD 形状 / 投影当前选区三种模式；"
                        + "未安装 MiniHUD 或投影时对应模式不可用，其余模式不受影响；"
                        + "可再用坐标过滤按某个坐标轴裁切；纯客户端，依赖服务端未修复的活塞机制")
                .apply(PREFIX);

        /**
         * <b>2026-10-18 ①：「自动翻转操作」不再是独立一级开关。</b>
         *
         * <p>它已经降级成「禁用相机旋转限制」（{@link #UNLOCKED_CAMERA}）的子项
         * {@link PersonalConfig.UnlockedCamera#AUTO_FLIP}（配置 id
         * {@code unlockedCameraAutoFlip}，默认 false）——
         * 语义上它本来就<b>依赖</b>父开关把俯仰放宽过 ±90° 才可能触发，做成独立开关只会让人
         * 「打开它却什么都不发生」。本类里原来的 {@code AUTO_FLIP_CONTROLS} 字段与它在
         * {@link #OPTIONS} 表尾的那一行已一并移除（一级开关 65 → <b>64</b>），
         * 字段名不再存在，避免还有人读到一个永远 false 的旧开关。</p>
         *
         * <p>代码里的读取点已全部改成
         * {@code PersonalConfig.UnlockedCamera.AUTO_FLIP} + 父开关
         * {@link #UNLOCKED_CAMERA} 同时成立才算打开，见
         * {@code feature/AutoFlipControls#isEnabled()}。</p>
         */

        /**
         * 全部一级功能 —— <b>手写平铺清单，顺序即「功能表顺序」</b>。
         *
         * <p><b>为什么不从分类表拼出来</b>：曾经试过
         * {@code OPTIONS = FeatureCategories.all()}，结果启动崩溃 ——
         * 那是<b>静态初始化循环</b>：</p>
         *
         * <pre>
         * Features.&lt;clinit&gt; ──► Categories.&lt;clinit&gt; ──► 读 Features.CLIENT_HARVEST
         *      ▲                                                        │
         *      └────────────── 触发 Features 初始化 ◄────────────────────┘
         * </pre>
         *
         * <p>后进入的那一方看到的是全默认值（{@code AUTO == null}），
         * {@code ImmutableList.addAll(null)} 直接 NPE。
         * 现在依赖方向是单向的：{@code FeatureCategories} 只存字符串 id，
         * 它的静态初始化不碰本类，分类的成员由 {@code FeatureCategories.optionsOf()}
         * 在<b>调用时</b>过滤得到（那时本表一定已经建好）。</p>
         *
         * <p>本表的顺序 = 界面上各页签内的行顺序（malilib 的配置列表默认不排序）；
         * 「每项属于哪个页签」写在 {@link FeatureCategories}。
         * 加新功能时：字段 → 加进本表 → 去 {@code FeatureCategories} 登记 id，
         * 漏登记会在启动时由 {@code FeatureCategories.validate()} 报 ERROR。</p>
         */
        /**
         * <b>「高亮方式」</b>（通用）—— 统一设置三类高亮框的外观。
         *
         * <p>本模组有四类世界内高亮（范围填充 / 容器填充 / 活塞破坏 / 睡眠怪物），
         * 原本各自写死颜色常量：框选范围是白框、够得着的目标是蓝框、
         * 失败或够不着的目标是橙框。想改一次颜色得动四个文件。</p>
         *
         * <p>本项把「框选范围 / 正在工作 / 错误」三种语义各收一组设置
         * （{@link PersonalConfig.HighlightStyle}）：颜色、边框粗细、
         * 是否穿透渲染、是否渲染面。</p>
         *
         * <p><b>默认开</b>：因为默认值与现在完全一样（白框 / 蓝框 / 橙框，各 2px，
         * 不穿透、不画面），开着不影响观感；关掉则所有高亮回到各自原来的行为。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings HIGHLIGHT_STYLE = new ConfigBooleanHotkeyedWithSettings(
                "highlightStyle", true, "", PersonalConfig.HighlightStyle.OPTIONS,
                "高亮方式 —— 统一设置三类高亮框[框选范围/正在工作/错误]的颜色、边框粗细、"
                        + "是否穿透渲染、是否渲染面[默认开；关掉后各高亮回到自己原来的外观]")
                .apply(PREFIX);

        /**
         * <b>「禁用埋入方块覆盖层」</b>（显示）—— 被埋在方块里时不再糊一层方块贴图。
         *
         * <p>原版：视点落在方块内部时，{@code ScreenEffectRenderer}（{@code class_4603}）
         * 会用当前方块的贴图铺满屏幕（{@code renderTex} / {@code method_23068}）。
         * 本功能取消那一次调用；水、火、物品激活动画是另外的方法，<b>不受影响</b>。</p>
         *
         * <p>方块内侧面本来就不渲染，所以去掉这层贴图后就能直接看到方块外面。
         * 副作用：细雪若也走「埋入方块」这条分支，它的覆盖层会一起消失。</p>
         *
         * <p><b>默认关</b>；关闭时注入点第一行返回，原版逐字不变。</p>
         */
        public static final ConfigBooleanHotkeyed EMBEDDED_BLOCK_OVERLAY = new ConfigBooleanHotkeyed(
                "embeddedBlockOverlay", false, "",
                "禁用埋入方块覆盖层 —— 被埋在方块里时不再用方块贴图盖住屏幕，可以直接看到外面")
                .apply(PREFIX);

        /**
         * <b>「生存全投影功能」</b>（操作，软依赖 Litematica）—— 生存模式下也能切换全部 9 种工具模式。
         *
         * <p>Litematica 的 {@code ToolMode} 里有 6 个模式带 {@code creativeOnly} 标记，
         * 于是生存模式只能在 3 个之间循环。判定只有一处（javap 实测）：
         * {@code ToolMode#cycle(Player, boolean)} 里读取 {@code creativeOnly} 的那条
         * {@code getfield}，且判定量是 {@code player.getAbilities().instabuild}，
         * <b>不是 OP 权限、也没有配置项</b>。</p>
         *
         * <p>本功能只把这一次读取在开关打开时改成 {@code false} ⇒ 9 个模式都能切；
         * <b>不伪造权限</b>：需要 OP 的操作执行时仍由 Litematica 自己检查创造模式，
         * 服务端命令也仍按权限拒绝（与原版一样输入失败）。</p>
         *
         * <p><b>软依赖</b>：没装 Litematica 时本项标红且压不回 true，
         * 对应 mixin 由 {@code OptMixinPlugin} 拦在门外。<b>默认关</b>。</p>
         */
        public static final ConfigBooleanHotkeyedRequired SURVIVAL_TOOL_MODES = new ConfigBooleanHotkeyedRequired(
                "survivalToolModes", false, "", ImmutableList.of(),
                "生存全投影功能 —— 生存模式下也能切换投影模组的全部 9 种工具模式"
                        + "[只放开客户端的选择限制，不伪造权限；需要安装 Litematica；默认关]",
                "litematica")
        {
            {
                // 与 ASYNC_LITEMATICA_LOAD 同一写法：apply 返回的是基类型，
                // 想让字段类型保持 ConfigBooleanHotkeyedRequired 就得在构造末尾自己 apply。
                this.apply(PREFIX);
            }
        };

        /**
         * <b>「传送淡入淡出」</b>（显示）—— 被传送时画面一黑再慢慢亮起。
         *
         * <p>有些传送动画模组做「切镜头 + 位移补间 + 电影黑边」，要接管相机与渲染时序，
         * 和光影 / 相机模组打架概率高。本功能只做最轻的一层：
         * 收到 {@code ClientboundPlayerPositionPacket}（= 真传送）时在屏幕上盖一层黑色，
         * alpha 由 255 线性降到 0。纯绘制，<b>不改坐标、不改相机、不发包</b>。</p>
         *
         * <p>在 {@code Gui.render} 的 TAIL 画，所以能盖住血条/物品栏/聊天框；
         * 注入写法与本工程 {@code EyeStrongholdHudMixin} 一致。
         * 时序子设置在 {@link PersonalConfig.TeleportFade}。<b>默认关</b>。</p>
         */
        public static final ConfigBooleanWithSettings TELEPORT_FADE = new ConfigBooleanWithSettings(
                "teleportFade", false,
                PersonalConfig.TeleportFade.OPTIONS,
                "传送淡入淡出 —— 被传送时画面先一黑再慢慢亮起，像眨了下眼就到新地方"
                        + "[纯客户端绘制，不改坐标/相机、不发包；默认关]")
                .apply(PREFIX);

        /**
         * <b>「OpenGL 错误日志去重」</b>（修复）—— 修 MC-148346：同一条 OpenGL 调试日志只留首条。
         *
         * <p>做法照抄 {@code MINGYUNTIANS/OpenGL-Error-log-prevent}（已读其源码）：不挂 mixin、
         * 不碰游戏类，只用 log4j2 公共 API 往 root {@code LoggerConfig} 挂一个 {@code AbstractFilter}，
         * 同一条以 {@code OpenGL debug message} 开头的消息只放行第一次，其余 {@code Result.DENY}，
         * 每 10 秒汇总一行「抑制了多少条」—— <b>信息不丢，只是不再重复</b>。</p>
         *
         * <p>纯日志层：不改渲染、不改状态、不影响游戏行为；关掉开关时过滤器第一行就返回 NEUTRAL。</p>
         */
        public static final ConfigBoolean GL_ERROR_LOG_FILTER = new ConfigBoolean(
                "glErrorLogFilter", false,
                "OpenGL 错误日志去重 —— 同一条 OpenGL 调试日志只打印首条，被抑制的重复项每 10 秒汇总一次"
                        + "[纯日志层，不改渲染/不发包；默认关]")
                .apply(PREFIX);

        /**
         * <b>切石机空点击音效修复</b>（修复）—— 修 MC-149032。
         *
         * <p>切石机的配方网格是固定的 4×3 格，最后一页经常填不满。原版
         * {@code StonecutterMenu#clickMenuButton} 对<b>越界</b>的配方序号也返回 {@code true}，
         * 于是 {@code StonecutterScreen#mouseClicked} 对空白格同样播放「选择配方」音效，
         * 并且还会多发一个按钮包。这里在菜单层把越界序号判成失败：有效配方完全不变，
         * 空白格既不出声也不发包。<b>默认关</b>。</p>
         */
        public static final ConfigBoolean STONECUTTER_CLICK_SOUND_FIX = new ConfigBoolean(
                "stonecutterClickSoundFix", false,
                "切石机空点击音效修复 —— 修 MC-149032：点击切石机配方列表的空白格时"
                        + "不再播放选择音效，也不会误发按钮包[只拦越界序号；纯客户端；默认关]")
                .apply(PREFIX);

        /**
         * <b>书页上限翻页音效修复</b>（修复）—— 修 MC-166792 / MC-270906。
         *
         * <p>书与笔最多 100 页。到第 100 页后原版 {@code BookEditScreen#pageForward()}
         * 只是什么都不做（{@code appendPageToBook} 直接返回），但右下角的「下一页」箭头
         * 仍然显示，点一下照样播放翻页音效。这里在 {@code updateButtonVisibility} 末尾
         * 补上「已经是最后一页且无法再加页」时隐藏右箭头 —— 看不见也点不到，音效自然消失；
         * 未满 100 页时右箭头照旧保留（点它仍是原版的「新建一页」）。<b>默认关</b>。</p>
         */
        public static final ConfigBoolean BOOK_PAGE_LIMIT_SOUND_FIX = new ConfigBoolean(
                "bookPageLimitSoundFix", false,
                "书页上限翻页音效修复 —— 修 MC-166792：书与笔写到第 100 页时"
                        + "不再显示「下一页」箭头，也不会再响翻页音效[未满 100 页时照旧可以加页；默认关]")
                .apply(PREFIX);

        /**
         * <b>TNT 点燃音效修复</b>（修复）—— 修 MC-207916。
         *
         * <p>1.21.11 的 TNT 点燃逻辑在 {@code TntBlock#useItemOn} 里：手上是打火石或火焰弹时
         * 直接 {@code prime}，只播放「TNT 被点燃」的音效，<b>不播放物品自己的使用音效</b>
         * （打火石 = {@code FLINTANDSTEEL_USE}，火焰弹 = {@code FIRECHARGE_USE}），
         * 于是点燃 TNT 时听不到「咔哒」那一下。这里在客户端预测执行完 {@code useItemOn} 后
         * 补播一次，音量与随机音高照抄原版物品实现。只在客户端本地播放，
         * 不会和服务端声音叠成两份。<b>默认关</b>。</p>
         */
        public static final ConfigBoolean TNT_IGNITE_SOUND_FIX = new ConfigBoolean(
                "tntIgniteSoundFix", false,
                "TNT 点燃音效修复 —— 修 MC-207916：用打火石或火焰弹点燃 TNT 时"
                        + "补上对应的使用音效[只在客户端本地播放；默认关]")
                .apply(PREFIX);

        /**
         * <b>「举盾交互不冲突」</b>（修复）—— 举盾（格挡）时左键不再被原版吞掉。
         *
         * <p>1.21.11 的 {@code Minecraft.handleKeybinds} 在 {@code player.isUsingItem()} 分支里
         * 用 {@code while (keyAttack.consumeClick()) {}} 把攻击点击直接排空，
         * {@code continueAttack} 开头又有 {@code if (player.isUsingItem()) return;}，
         * 于是举盾期间左键既不能攻击、也不能让长矛冲刺。</p>
         *
         * <p>这里在 {@code handleKeybinds} 的 HEAD 接管这些点击：主手是长矛
         * （带 {@code PIERCING_WEAPON} 组件）就发一次冲刺；其余情况对准星命中的实体走
         * 原版 {@code MultiPlayerGameMode.attack}，守卫条件（物品可用性、最小攻击蓄力、
         * {@code ATTACK_RANGE} 范围、旁观者）与 {@code startAttack} 一致。</p>
         *
         * <p>服务端本来就不检查 {@code isUsingItem}，所以联机可用；只补回被客户端输入层
         * 丢掉的那一次点击，不新增协议、不改格挡本身。不做「一边举盾一边吃 / 拉弓」
         * —— 使用状态在 {@code LivingEntity} 里只有一个槽位，属于改规则而不是解冲突。
         * <b>默认关</b>。</p>
         */
        public static final ConfigBoolean SHIELD_INTERACTION_FIX = new ConfigBoolean(
                "shieldInteractionFix", false,
                "举盾交互不冲突 —— 举盾格挡时左键仍可攻击，主手长矛时左键仍可冲刺"
                        + "[不改格挡本身；只处理实体攻击、不接管挖方块；不做一边举盾一边吃/拉弓；"
                        + "纯客户端输入层；默认关]")
                .apply(PREFIX);

        /**
         * <b>「龙蛋瞬移高亮」</b>（显示）—— 右键龙蛋后框出落点并报坐标。
         *
         * <p>1.21.11 的 {@code DragonEggBlock#teleport} 在客户端只撒粒子，
         * 真正改方块的 {@code setBlock / removeBlock} 只在服务端执行，客户端靠方块更新包
         * 才知道蛋去了哪。所以这里：右键时记下起点与时间戳，
         * {@code ClientPacketListener#handleBlockUpdate} 里发现「新位置变成龙蛋」且距离合理时，
         * 认定为本次落点。</p>
         *
         * <p>落点用关深度的紫色线框高亮（默认 15 秒，子项可调到 300 秒；跟着下落走），
         * 同时在动作栏报「龙蛋已瞬移到 X, Y, Z（距你 N 格）」。
         * 纯客户端观察，不改瞬移本身。<b>默认关</b>。</p>
         */
        public static final ConfigBooleanWithSettings DRAGON_EGG_TELEPORT_HIGHLIGHT = new ConfigBooleanWithSettings(
                "dragonEggTeleportHighlight", false, PersonalConfig.DragonEggTeleportHighlight.OPTIONS,
                "龙蛋瞬移高亮 —— 右键龙蛋后，把瞬移落点用紫色框标出来，并在动作栏提示坐标"
                        + "[落点下落时会跟着走；子项可设置高亮时长（最长 300 秒）；纯客户端；默认关]")
                .apply(PREFIX);

        /**
         * <b>「存储加载加速」</b>（调试）—— 把 GUI 相关精灵的 mip 结果落盘，下次启动省掉重复计算。
         *
         * <p>已有的 {@code textureOptimization} 只在<b>内存</b>里按内容 key 缓存
         * {@code MipmapGenerator.generateMipLevels} 的结果，关掉游戏就没了；本项把同一份结果
         * 写到 {@code <游戏目录>/xtweak/texturecache/v1/}，下次启动直接读回来。</p>
         *
         * <p><b>只缓存按钮等 GUI 贴图</b>（路径带 {@code gui/}）：真正影响「进游戏时像不像
         * 加载完了」的就是主界面那一片，落盘成本也最小。key 是内容寻址的（像素哈希 + 参数），
         * 源贴图一变 key 就变，不存在缓存脏。</p>
         *
         * <p>降级：单条缓存出错只影响那一条（退回原版现算）；连续出错 8 次整局停用磁盘层。
         * 想清理直接删 {@code xtweak/texturecache} 目录。</p>
         */
        public static final ConfigBoolean STORAGE_LOAD_ACCEL = new ConfigBoolean(
                "storageLoadAccel", false,
                "存储加载加速 —— 把 GUI 相关精灵的 mip 结果缓存到磁盘，下次启动省掉重复计算"
                        + "[不建议开启；开启后建议把「常见崩溃拦截」也打开；只缓存按钮等 GUI 贴图]")
                .apply(PREFIX);

        /**
         * <b>「长矛交互修复」</b>（修复）—— 修原版 MC-304551：手持长矛贴脸时无法与近处实体交互。
         *
         * <p>展示框这类实体贴墙、hitbox 又薄：站得很近时原版会按「谁更近」判给墙，
         * 于是左键敲不掉、右键放不上去，后退一点又正常。带增加交互距离的长杆类武器时更明显。</p>
         *
         * <p>实现：{@code Minecraft.pick} 算完之后再做一次<b>只找实体</b>的射线检测
         * （hitbox 放宽 0.3 格），只在「原版没命中实体」且「实体不比方块远超过 0.75 格」时抢占。
         * 纯客户端判定；开关关闭时逐字节回原版。<b>默认关</b>。</p>
         */
        public static final ConfigBoolean SPEAR_INTERACTION_FIX = new ConfigBoolean(
                "spearInteractionFix", false,
                "长矛交互修复 —— 修 MC-304551：手持长矛贴脸时无法与近处实体（展示框、村民等）交互"
                        + "[左键/右键一起修；对着墙挖方块不受影响；纯客户端判定；默认关]")
                .apply(PREFIX);

        /**
         * <b>「实体体积崩溃防护」</b>（安全）—— 挡住 MC-305468。
         *
         * <p>服务端可以把实体的 {@code Size} / {@code minecraft:scale} 设成天文数字，客户端渲染时
         * 把它乘进顶点/包围盒/阴影/粒子 ⇒ GL 挂起甚至崩溃；工单明写可被用来<b>远程崩掉其他玩家</b>。</p>
         *
         * <p>本项<b>只拦渲染</b>（{@code EntityRenderDispatcher.shouldRender} 这一帧跳过该实体），
         * 不动碰撞盒 —— 钳碰撞会出现「看起来小但撞不到」的错位。子项是尺寸阈值（默认 64 格）。
         * 永远不拦本地玩家自己。<b>默认关</b>。</p>
         */
        public static final ConfigBooleanWithSettings ENTITY_SCALE_GUARD = new ConfigBooleanWithSettings(
                "entityScaleGuard", false,
                PersonalConfig.EntityScaleGuard.OPTIONS,
                "实体体积崩溃防护 —— 服务端把实体 Size/scale 设成天文数字时可远程把客户端渲染崩掉（MC-305468）；"
                        + "开启后尺寸超阈值的实体跳过渲染[只拦渲染不动碰撞；默认关]")
                .apply(PREFIX);

        /**
         * <b>「GUI 持续使用修复」</b>（修复）—— 修 MC-306119 / MC-306147。
         *
         * <p>打开背包 / ESC 暂停后物品使用状态残留（继续吃、继续举盾、继续拉弩）。
         * 根因：使用键是 {@code ToggleKeyMapping}，它覆写的 {@code release()} <b>不清
         * {@code clickCount}</b>，而 {@code Minecraft.handleKeybinds()} 会先开背包、再处理
         * 使用键的排队点击 ⇒ 已开界面却照样起手，且此后没人取消。</p>
         *
         * <p>两个子项：开界面前清排队点击（防起手）、开界面时 {@code releaseUsingItem()}
         * （断已起手）。白名单只含容器界面与暂停菜单。<b>默认关</b>。</p>
         */
        public static final ConfigBooleanWithSettings GUI_USE_FIX = new ConfigBooleanWithSettings(
                "guiUseFix", false,
                PersonalConfig.GuiUseFix.OPTIONS,
                "GUI持续使用修复 —— 打开背包/暂停后不再残留物品使用状态（继续吃/举盾/拉弩）"
                        + "[修 MC-306119 / MC-306147；子项可分别关掉两半；默认关]")
                .apply(PREFIX);

        /**
         * <b>「无冷却弩」</b>（特殊）—— 绕过/修复原版 MC-299193（切槽可跳过 use_cooldown）
         * 与 MC-306408（提前松手可绕过快速装填结算）。
         *
         * <p>冷却已是数据组件：装填结算走 {@code finishUsingItem → UseCooldown.apply →
         * ItemCooldowns.addCooldown}，而<b>切槽</b>走 {@code releaseUsingItem} 这个出口、
         * 根本不到 {@code addCooldown}。本项在 {@code addCooldown(ItemStack,int)} 入口
         * <b>只对弩、只在客户端</b>取消这次记账。</p>
         *
         * <p>子项：提前松手视为充满（MC-306408）、显示服务端冷却（验证是否被服务端接受）。
         * <b>默认关</b>；服务端独立记账，纯原版服可能只改善本地手感。</p>
         */
        public static final ConfigBooleanWithSettings CROSSBOW_NO_COOLDOWN = new ConfigBooleanWithSettings(
                "crossbowNoCooldown", false,
                PersonalConfig.CrossbowNoCooldown.OPTIONS,
                "连发弩 —— 长按右键连续发射，松开后自动补好一发[只对弩生效、纯客户端；默认关]")
                .apply(PREFIX);

        /**
         * <b>从背包中取出物品</b>（<b>总开关</b>，默认开）。
         *
         * <p>需要用的物品（种子 / 骨粉 / 食物 / 剪刀 / 建材 / 活塞材料等）不在快捷栏时，
         * 自动从主背包换进快捷栏或副手，做完保证换回。它是<b>所有功能</b>的
         * 「从背包取物」总开关：自动农夫 / 自动喂食 / 自动剪毛 / 自动钓鱼 /
         * 活塞强制破坏 / 范围填充 / 精确台阶破坏等一律读它。</p>
         *
         * <p>默认<b>开</b>：重构前鱼竿那一路的同类子设置默认就是开的，其它几路默认关；
         * 收敛成一个总开关后统一取「开」，需要更保守时在这里一次性关掉即可
         * （关掉后各功能退回「只用快捷栏 / 两只手已经拿着的」）。</p>
         *
         * <p>纯客户端：只调原版 {@code MultiPlayerGameMode.handleInventoryMouseClick}
         * 的 {@code ClickType.SWAP}（背包界面点击走的就是这条路），<b>不发任何自定义包</b>。
         * 这是唯一会真正改动背包内容、而且可能被服务端拒绝并回滚的一路动作，
         * 所以各功能都有「换出当刻校验本地预测 → 失败立刻收尾」的记账。</p>
         */
        public static final ConfigBooleanHotkeyedWithSettings SEARCH_BACKPACK = new ConfigBooleanHotkeyedWithSettings(
                "searchBackpack", true, "", ImmutableList.of(),
                "从背包中取出物品 —— 需要用的物品（种子/骨粉/食物/剪刀/建材/活塞材料等）"
                        + "不在快捷栏时，自动从主背包换进快捷栏或副手，做完保证换回；"
                        + "这是所有功能的总开关[默认开]")
                .apply(PREFIX);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                HIGHLIGHT_STYLE,
                MULTI_DIRECTIONAL_MOVEMENT,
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
                STEP_HEIGHT,
                EXTRA_CLIMBABLE,
                CLIMB_ACCELERATION,
                CLIMBABLE_NO_SLOWDOWN,
                ATTACK_CAN_SPRINT,
                SHALLOW_SWIMMING,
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
                MOVE_RULE_NO_JUMP_DELAY,
                PERSISTENT_INVENTORY_SEARCH,
                MALILIB_SCROLL_MEMORY,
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
                CONFIG_FAVORITES,
                UNLOCKED_CAMERA,
                CLICK_THROUGH_BLOCKS,
                ELYTRA_BOUNCE,
                CAMERA_OFFSET,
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
                YACL_STYLE,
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
                EMBEDDED_BLOCK_OVERLAY,
                SURVIVAL_TOOL_MODES,
                TELEPORT_FADE,
                GL_ERROR_LOG_FILTER,
                STORAGE_LOAD_ACCEL,
                SPEAR_INTERACTION_FIX,
                ENTITY_SCALE_GUARD,
                GUI_USE_FIX,
                STONECUTTER_CLICK_SOUND_FIX,
                BOOK_PAGE_LIMIT_SOUND_FIX,
                TNT_IGNITE_SOUND_FIX,
                SHIELD_INTERACTION_FIX,
                DRAGON_EGG_TELEPORT_HIGHLIGHT,
                CROSSBOW_NO_COOLDOWN,
                SEARCH_BACKPACK
        );

        static
        {
            // 热键 / 角点按钮的回调统一在这里挂：此时全部功能与子配置项都已构造完成，
            // 不会出现「回调先挂、配置项还没建」的初始化顺序问题。
            ink.xiuming.xtweak.feature.piston.PistonForceBreak.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.piston.PistonForceBreak.registerCornerLifecycleTick();
            ink.xiuming.xtweak.feature.containerfill.ContainerFill.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.containerfill.ContainerFill.registerTickHandler();
            ink.xiuming.xtweak.feature.areafill.AreaFill.installHotkeyCallbacks();
            ink.xiuming.xtweak.feature.areafill.AreaFill.registerTickHandler();
            // tick 回调必须在初始化期注册：malilib TickHandler 迭代期间再注册会 CME。
            ink.xiuming.xtweak.feature.piston.PbBreaker.registerTickHandler();
            ink.xiuming.xtweak.feature.piston.PbQueue.registerTickHandler();
            // 调试：高亮测试的「一键清空」热键（不注册 tick，状态全在右键时更新）。
            ink.xiuming.xtweak.feature.debug.BlockHighlightTest.installHotkeyCallbacks();
            // 优化/QoL 分组的条件可用性（子设置随父开关、软依赖模组缺失时置灰）。
            ink.xiuming.xtweak.feature.opt.OptAvailability.install();
        }

        /**
         * 内部状态：<b>会持久化，但不出现在界面上</b>。
         *
         * <p>这些不是给玩家调的配置，而是功能自己维护的运行期数据（目前有模组列表的滚动位置、
         * malilib 配置界面的滚动位置表与单槽值、
         * 以及「创造物品栏搜索词记忆」跨重启用的那一份搜索词）。
         * 之所以仍然用 malilib 的配置项承载，是为了复用 {@link XTweakConfigHandler}
         * 的读写与 JSON 持久化，不必再写第二份配置文件。</p>
         */
        public static final ImmutableList<IConfigBase> HIDDEN_OPTIONS = ImmutableList.of(
                PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT,
                PersonalConfig.MalilibScrollMemory.SCROLL_POSITIONS,
                PersonalConfig.MalilibScrollMemory.SCROLL_AMOUNT,
                PersonalConfig.InventorySearchMemory.STORED_QUERY,
                PersonalConfig.ConfigFavorites.FAVORITE_IDS,
                PersonalConfig.ConfigFavorites.ONLY_FAVORITES
        );
    }

    /**
     * 示例分类 —— 全种类配置展示 + 可折叠分组演示。
     *
     * <p>折叠分组的子设置必须在本类的分组字段<b>之前</b>声明（Java 静态字段按声明顺序初始化）。</p>
     */
    public static class Instance
    {
        // ---- 可折叠分组演示 ----
                        /** 演示子项：打开后不再检查版本（1.22）要求。 */
        public static final ConfigBoolean EXAMPLE_REQ_ALL_VERSIONS = new ConfigBoolean(
                "exampleRequirementAllVersions", false,
                "打开后不再检查版本要求[演示用；默认关]").apply(PREFIX);

        /** 演示子项：打开后假装 X-Test 模组已安装。 */
        public static final ConfigBoolean EXAMPLE_REQ_FAKE_MOD = new ConfigBoolean(
                "exampleRequirementFakeMod", false,
                "打开后假装 X-Test1 已安装[演示用；默认关]").apply(PREFIX);
        public static final ConfigHotkeyedExampleGroup EXAMPLE_GROUP = new ConfigHotkeyedExampleGroup();

        // ---- 1~11：各种配置类型 ----
        public static final ConfigBoolean BOOL_SWITCH = new ConfigBoolean(
                "instanceBoolSwitch", false, "布尔开关 —— 勾选启用 / 取消禁用").apply(PREFIX);
        public static final ConfigHotkey HOTKEY_BIND = new ConfigHotkey(
                "instanceHotkeyBind", "", KeybindSettings.DEFAULT, "纯热键绑定 —— 可绑定任意按键").apply(PREFIX);
        public static final ConfigBooleanHotkeyed BOOL_HOTKEYED = new ConfigBooleanHotkeyed(
                "instanceBoolHotkeyed", false, "", "开关 + 热键组合 —— 启用后方可设置热键").apply(PREFIX);
        public static final ConfigInteger INT_SLIDER = new ConfigInteger(
                "instanceIntSlider", 50, 0, 100, true, "整数滑动条 —— 0~100，步长 1").apply(PREFIX);
        public static final ConfigDouble DOUBLE_VALUE = new ConfigDouble(
                "instanceDoubleValue", 1.5, 0.0, 10.0, "双精度浮点数 —— 0.0~10.0").apply(PREFIX);
        public static final ConfigFloat FLOAT_VALUE = new ConfigFloat(
                "instanceFloatValue", 0.75f, 0.0f, 1.0f, "单精度浮点数 —— 0.0~1.0").apply(PREFIX);
        public static final ConfigString STRING_INPUT = new ConfigString(
                "instanceStringInput", "Hello, X-Tweak!", "文本输入框 —— 自由输入字符串").apply(PREFIX);
        public static final ConfigStringList STRING_LIST = new ConfigStringList(
                "instanceStringList",
                ImmutableList.of("minecraft:stone", "minecraft:dirt", "minecraft:grass_block"),
                "字符串列表 —— 可增删条目").apply(PREFIX);
        public static final ConfigOptionList OPTION_LIST = new ConfigOptionList(
                "instanceOptionList", ConfigEnums.ExampleOption.OPTION_A,
                "枚举下拉选项 —— 从预定义列表中选择").apply(PREFIX);
        public static final ConfigColor COLOR_PICKER = new ConfigColor(
                "instanceColorPicker", "#FF00AAFF", "颜色选择器 —— ARGB 格式").apply(PREFIX);
        public static final ConfigLockedList LOCKED_LIST = new ConfigLockedList(
                "instanceLockedList", ItemLockedListType.INSTANCE,
                "物品锁定列表 —— 可在 GUI 中添加物品条目").apply(PREFIX);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                EXAMPLE_GROUP,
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
                LOCKED_LIST
        );

        /** 演示用：带折叠箭头的“开关 + 热键 + 子设置”分组 */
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
