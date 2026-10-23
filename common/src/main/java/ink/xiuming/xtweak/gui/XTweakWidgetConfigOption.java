package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.button.ConfigButtonBoolean;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.LeftRight;
import fi.dy.masa.malilib.gui.MaLiLibIcons;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.options.ConfigActionButton;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ConfigGroup;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * 配置行控件 —— 在 "开关 + 热键" 左侧加一个折叠/展开按钮。
 *
 * <p><b>参数全部对按同类逻辑 1.21.11 分支（分支 refs/heads/1.21.11，提交 efca74f，
 * malilib 0.27.16）</b>，而不是它的 master（那是 MC 26.3 / malilib 0.30.1）：</p>
 *
 * <pre>
 * // IExpandableThirdList.java
 * static ButtonOption thirdListIconPreset(...){
 *     return new ButtonOption(-1, (button, mouseButton)->..., null,
 *         ILPCUniqueConfigBase.iconButtonAllocator(icon, LeftRight.CENTER));   // 注意是 2 参重载
 * }
 * // widthWeight = -1 -> ButtonWeightType.HEIGHT, 权重 |−1| = 1
 * // addButtons(): case HEIGHT -> shift += (int)(h * weight)，h = 20  => 按钮宽 20
 *
 * // ILPCUniqueConfigBase.java
 * static IButtonAllocator iconButtonAllocator(MaLiLibIcons icon, LeftRight iconAlignment){
 *     return (x, y, w, h, ...) -> consumer.addButton(
 *         new ButtonGeneric(x, y, w, h, key, icon).setIconAlignment(iconAlignment), listener);
 * }
 * // 即 new ButtonGeneric(x, y, 20, 20, "", icon)：不关背景（默认按钮贴图），图标居中
 *
 * // ILPCUniqueConfigBase.java  addButtons()
 * option.allocator.create(lastX, y, currentX - lastX - 2, 20, ...);   // 宽度 = 20
 * float weightSum...; shift += 2;                                    // 按钮后留 2px
 *
 * // generic/GenericConfigs.java
 * labelButtonDistance = addIntegerConfig("labelButtonDistance", 10, 0, 100);
 * </pre>
 *
 * <p>即最终布局：{@code [标签] 10px [20x20 按钮] 2px [开关+热键+重置]}，
 * 且重置按钮仍固定在 {@code x + configWidth + 2}，所以<b>整页各行的右边缘完全对应</b>。</p>
 *
 * <p>malilib 把控件固定在 {@code x + labelWidth + 10}，因此这里把 {@code labelWidth}
 * 加宽 {@link #RESERVE}、{@code configWidth} 收窄同样的值 —— 不直接改 malilib 里的常量，
 * 而是在本工程的布局控件里调整这两个宽度。</p>
 */
public class XTweakWidgetConfigOption extends WidgetConfigOption
{
    /** 标签与控件之间的基础间距（malilib 的 {@code x += labelWidth + 10}；这里的 labelButtonDistance 默认 10） */
    public static final int LABEL_GAP = 10;
    /** 折叠按钮：整行高 20、宽 20 */
    public static final int BUTTON_SIZE = 20;
    /** 按钮与配置控件之间的间隔（本工程布局里 shift += 2） */
    public static final int BUTTON_SPACING = 2;
    /** 需要额外预留的总宽度 */
    public static final int RESERVE = BUTTON_SIZE + BUTTON_SPACING;
    /** 行高（malilib 固定 20） */
    private static final int ROW_HEIGHT = 20;

    /**
     * 这一行的控件是否已被禁用（故障功能 或 {@link ConfigAvailability} 判定为「当前不可用」）。
     *
     * <p>刻意<b>不</b>写初始值：{@code addConfigOption()} 是在父类构造器里被调用的，
     * 那时本类的字段初始化还没跑；写了 {@code = false} 反而会在父类构造器返回后
     * 把这个标记覆盖掉。</p>
     */
    private boolean controlsDisabled;

    public XTweakWidgetConfigOption(int x, int y, int width, int height, int labelWidth, int configWidth,
            GuiConfigsBase.ConfigOptionWrapper wrapper, int listIndex, GuiConfigsBase parent,
            XTweakWidgetListConfigOptions listWidget)
    {
        super(x, y, width, height, labelWidth, configWidth, wrapper, listIndex, parent, listWidget);
    }

    @Override
    protected void addConfigOption(int x, int y, int labelWidth, int configWidth, IConfigBase config)
    {
        ink.xiuming.xtweak.requirements.FeatureRequirements.refresh(config);

        // 故障功能（FeatureGuard 判定为「首次执行就抛异常」并被跳过）：
        // 先把说明追加进 tooltip（malilib 的 addConfigOption 内部会读 config.getComment()，
        // 所以必须赶在 super 之前改），再在下面把这一行的控件全部禁用。
        boolean failed = FeatureGuard.isConfigFailed(config);

        if (failed)
        {
            FeatureGuard.applyCommentNotice(config);
            forceDisabledValue(config);
        }

        // 条件不可用（需求 #5：例如不做弊时的「步高」）：
        // 与故障行一样禁用控件，但<b>不</b>标黄、也<b>不</b>写 tooltip —— 那只是「当前这档用不到」，
        // 不是功能坏了。若该项登记了锁定动作，先在这里把值收敛回锁定值，
        // 这样这一行显示出来的就是真正生效的值。
        boolean unavailable = ConfigAvailability.isDisabled(config);

        if (unavailable)
        {
            ConfigAvailability.enforceLock(config);
        }

        this.controlsDisabled = failed || unavailable;

        // 「纯分组」只画标签 + 折叠箭头，不提供开关。
        if (config instanceof ConfigGroup group)
        {
            this.addGroupRow(x, y, labelWidth, group);

            return;
        }

        // 「按钮 + 可折叠子设置」是自定义配置类型，malilib 没有对应的按值分派
        //（0.27.20 根本没有 ConfigButton），所以这里单独画一行：标签 + 按钮 + 折叠箭头。
        if (config instanceof ConfigActionButton button)
        {
            this.addActionRow(x, y, labelWidth, configWidth, button);

            return;
        }

        // 有折叠按钮的行需要缩短配置控件（给箭头让位）；没有折叠按钮的「开关+热键」行
        // 也预留同样宽度，保证热键/重置按钮与折叠行在同一位置；再把最左边的开关按钮
        // 向左延长 RESERVE，让它左边缘对齐折叠箭头的左边缘，右边缘不变。
        boolean collapsible = isCollapsible(config);
        boolean keybindRow = config instanceof ConfigBooleanHotkeyed;
        boolean reserve = collapsible || keybindRow;
        int space = reserve ? RESERVE : 0;

        // 先让父类完成布局：控件整体右移 space，同时收窄 space，右侧（重置按钮）位置不变
        super.addConfigOption(x, y, labelWidth + space, Math.max(40, configWidth - space), config);

        if (collapsible)
        {
            this.addExpansionButton(x, y, labelWidth, (IConfigWithSettings) config);
        }
        else if (keybindRow)
        {
            this.extendLeftmostBooleanButton();
        }

        // ★ 收藏按钮不在这里加：它由 ConfigFavoritesOptionMixin 在 malilib 的
        // WidgetConfigOption#addConfigOption HEAD 统一创建，因此对「所有 malilib 配置页面」
        // 都生效（含其它模组），而且只有顶层配置行才会拿到 ★。

        if (this.controlsDisabled)
        {
            this.disableRowControls();
        }
    }

    /**
     * 禁用行时的输入拦截（需求 #5 的「不可编辑」）。
     *
     * <p>malilib 只有 {@code ButtonBase} 有 {@code setEnabled}，滑块（{@code WidgetSlider}）
     * 与文本框（{@code GuiTextFieldGeneric}）都没有「禁用」这个概念，
     * 所以光靠 {@link #disableRowControls()} 只能挡住按钮 ——
     * 数值项仍然可以被点开、拖动或输入。这里在行这一层把输入吞掉：
     * 只放行左侧的折叠箭头（{@link XTweakIconButton}）与右侧的 ★ 收藏按钮，
     * 其余（滑块 / 文本框 / 重置 / 开关 / 切换按钮）一律不响应。</p>
     */
    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        if (this.controlsDisabled)
        {
            // 收藏是「界面元数据」而不是功能控件：行被置灰时仍然允许点亮 / 取消 ★
            return this.clickFavoritesButton(click, doubleClick) || this.clickExpansionArrow(click, doubleClick);
        }

        return super.onMouseClicked(click, doubleClick);
    }

    /** 只把点击转给 ★ 收藏按钮；没点中它时返回 false。 */
    private boolean clickFavoritesButton(MouseButtonEvent click, boolean doubleClick)
    {
        for (WidgetBase widget : this.subWidgets)
        {
            if (widget instanceof XTweakFavoritesButton
                    && widget.isMouseOver((int) click.x(), (int) click.y())
                    && widget.onMouseClicked(click, doubleClick))
            {
                return true;
            }
        }

        return false;
    }

    /** 只把点击转给折叠箭头；没有箭头、或没点中它时返回 false。 */
    private boolean clickExpansionArrow(MouseButtonEvent click, boolean doubleClick)
    {
        for (WidgetBase widget : this.subWidgets)
        {
            if (widget instanceof XTweakIconButton
                    && widget.isMouseOver((int) click.x(), (int) click.y())
                    && widget.onMouseClicked(click, doubleClick))
            {
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean onKeyTypedImpl(KeyEvent input)
    {
        if (this.controlsDisabled)
        {
            return false;
        }

        return super.onKeyTypedImpl(input);
    }

    @Override
    protected boolean onCharTypedImpl(CharacterEvent input)
    {
        if (this.controlsDisabled)
        {
            return false;
        }

        return super.onCharTypedImpl(input);
    }

    /**
     * 故障功能「禁止使用」的第一层：把开关本身压回 false。
     *
     * <p>界面按钮还会被 {@link #disableRowControls()} 禁用，但配置文件里可能残留一个
     * {@code true}（功能是在开启状态下才出错的），所以这里一并纠正，
     * 免得用户看到「开着却不动」还以为是 bug。</p>
     */
    private static void forceDisabledValue(IConfigBase config)
    {
        try
        {
            if (config instanceof IConfigBoolean bool && bool.getBooleanValue())
            {
                bool.setBooleanValue(false);
            }
        }
        catch (Throwable ignored)
        {
            // 压值失败也不影响界面标黄
        }
    }

    /**
     * 禁用行时的第一层：禁用这一行的所有按钮
     * （开关 / 热键 / 重置 / 设置…），只保留左侧的折叠箭头与右侧的 ★ 收藏按钮，
     * 这样用户还能展开看到子设置的黄色状态与 tooltip 里的原因（或「当前档位用不到这一项」）。
     *
     * <p>第二层是 {@link #onMouseClicked} / {@link #onKeyTypedImpl} / {@link #onCharTypedImpl}
     * 里的输入拦截 —— {@code ButtonBase} 之外的控件（滑块 / 文本框）没有
     * {@code setEnabled}，只靠这里挡不住。</p>
     */
    private void disableRowControls()
    {
        try
        {
            for (WidgetBase widget : this.subWidgets)
            {
                if (widget instanceof XTweakIconButton)
                {
                    continue;
                }

                if (widget instanceof ButtonBase button)
                {
                    button.setEnabled(false);
                }
            }
        }
        catch (Throwable ignored)
        {
            // 禁用失败只是「还能点」，不影响游戏
        }
    }

    /**
     * 画一行「纯分组」：标签 + 折叠箭头，没有开关。
     */
    private void addGroupRow(int x, int y, int labelWidth, ConfigGroup group)
    {
        this.addLabel(x, y + 7, labelWidth + RESERVE, 8, -1, group.getConfigGuiDisplayName());

        String comment = group.getComment();

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, y + 5, labelWidth, 12, comment);
        }

        this.addExpansionButton(x, y, labelWidth, group);
    }

    /**
     * 画一行「按钮 + 可折叠子设置」。
     *
     * <p>布局刻意与 malilib 原生行保持一致：</p>
     * <ul>
     *   <li>标签：{@code x, y+7}、宽 {@code labelWidth + 折叠按钮预留}、高 8；</li>
     *   <li>说明：{@code x, y+5}，交给 {@code addConfigComment} 变成悬停提示；</li>
     *   <li>动作按钮：从 {@code x + labelWidth + 预留} 开始，高 20，右侧与其它行的重置按钮对齐；</li>
     *   <li>折叠箭头：复用 {@link #addExpansionButton}（与普通分组行同一套外观与行为）。</li>
     * </ul>
     *
     * <p>这样即使这一行是自定义类型，它的左标签、右按钮也仍在同一条基线上，不会和上下行错位。</p>
     */
    private void addActionRow(int x, int y, int labelWidth, int configWidth, ConfigActionButton button)
    {
        boolean reserve = isCollapsible(button);
        int space = reserve ? RESERVE : 0;

        this.addLabel(x, y + 7, labelWidth + space, 8, -1, button.getConfigGuiDisplayName());

        String comment = button.getComment();

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, y + 5, labelWidth, 12, comment);
        }

        int buttonX = x + labelWidth + space + LABEL_GAP;
        int buttonWidth = Math.max(40, configWidth - space - LABEL_GAP);
        ButtonGeneric actionButton = new ButtonGeneric(buttonX, y + 1, buttonWidth, Math.min(ROW_HEIGHT, 20),
                StringUtils.translate(button.getButtonLabelKey()));

        this.addButton(actionButton, (btn, mouseButton) ->
        {
            button.runAction();

            // 按钮动作通常是在改别的配置项的值（例如「设为玩家位置」写 X/Y/Z），
            // 当前这一行是构建时的快照，不重建列表就看不到新值。
            // 用与共享白名单「值变化」同一套重建路径；展开状态存在配置对象上，重建不会丢。
            if (this.parent != null)
            {
                this.parent.refreshEntries();
            }
        });

        if (reserve)
        {
            this.addExpansionButton(x, y, labelWidth, button);
        }

        if (this.controlsDisabled)
        {
            this.disableRowControls();
        }
    }

    /**
     * 把「开关+热键」行最左边的开关按钮向左延长 {@link #RESERVE}（20px 按钮 + 2px 间距）：
     * 左边缘对齐折叠箭头的左边缘，右边缘保持不变；热键/重置按钮仍在与折叠行相同的位置。
     */
    private void extendLeftmostBooleanButton()
    {
        for (WidgetBase widget : this.subWidgets)
        {
            if (widget instanceof ConfigButtonBoolean button)
            {
                button.setX(button.getX() - RESERVE);
                button.setWidth(button.getWidth() + RESERVE);

                return;
            }
        }
    }

    private static boolean isCollapsible(IConfigBase config)
    {
        return config instanceof IConfigWithSettings group && group.getSubSettings().isEmpty() == false;
    }

    private void addExpansionButton(int x, int y, int labelWidth, IConfigWithSettings group)
    {
        boolean expanded = group.isExpanded();
        MaLiLibIcons icon = expanded ? MaLiLibIcons.ARROW_UP : MaLiLibIcons.ARROW_DOWN;
        String hover = StringUtils.translate(expanded ? "xtweak.gui.button.collapse" : "xtweak.gui.button.expand");

        int buttonX = x + labelWidth + LABEL_GAP;
        // malilib 在 addConfigOption 内部先做了 y += 1，配置控件占 [y+1, y+21]；
        // 常见实现注入在 TAIL，拿到的 y 同样是 +1 后的值，所以按钮顶端对应到 y + 1。
        int buttonY = y + 1;

        // 6 参构造函数：保留 malilib 默认按钮背景；
        // 用 XTweakIconButton 覆盖掉“悬停时那圈白框”（widget/button_highlighted）
        ButtonGeneric button = new XTweakIconButton(buttonX, buttonY, BUTTON_SIZE, Math.min(ROW_HEIGHT, BUTTON_SIZE), icon, hover);
        button.setIconAlignment(LeftRight.CENTER);

        this.addButton(button, (btn, mouseButton) ->
        {
            group.toggleExpanded();

            // 收起/展开会改变列表内容，需要重建列表控件
            if (this.parent != null)
            {
                this.parent.refreshEntries();
            }
        });
    }
}
