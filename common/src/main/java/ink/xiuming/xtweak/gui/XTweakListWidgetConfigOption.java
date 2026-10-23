package ink.xiuming.xtweak.gui;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IStringRepresentable;
import fi.dy.masa.malilib.config.gui.ConfigOptionChangeListenerTextField;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.LeftRight;
import fi.dy.masa.malilib.gui.MaLiLibIcons;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.interfaces.IConfigInfoProvider;
import fi.dy.masa.malilib.gui.widgets.WidgetHoverInfo;
import fi.dy.masa.malilib.gui.wrappers.TextFieldType;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListPickerScreen;
import ink.xiuming.xtweak.gui.list.ListRowConfig;
import ink.xiuming.xtweak.gui.list.ListTexts;
import ink.xiuming.xtweak.options.ConfigAvailability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/**
 * 列表配置的行控件 —— 负责画「列表标题行」和「条目行」。
 *
 * <h2>为什么是「行控件子类」而不是新界面</h2>
 * <p>需求是「点开列表配置后在原地展开」，所以展开出来的每一行必须还是配置列表里的一行。
 * 现有配置界面为每行创建的是 {@link XTweakWidgetConfigOption}；这里继承它，只重写
 * {@code addConfigOption} 按<b>配置对象的类型</b>分派：列表配置和它的子行走本类的画法，
 * 其它配置原样交回父类。这样既不改界面骨架，也不影响别的配置行。</p>
 *
 * <h2>布局：完全沿用普通配置行的三段式</h2>
 * <pre>
 * [标签列 labelWidth] 10px [折叠箭头 20] 2px [┄┄┄ 控件区 configWidth ┄┄┄] 2px [重置按钮]
 *
 * 标题行：  [ 缩进后的标签 ] [▼ 20]  [搜索/添加输入框]  [添加]  [重置]
 * 条目行：  [    空标签列   ]        [图标 16] [名字 …]       [↑ 20][↓ 20][− 20]
 * </pre>
 * <ul>
 *   <li>控件统一放在行顶下方 1px、高 20px —— 与 malilib 的普通配置行一致
 *       （普通行是 {@code y += 1} 后放 20 高控件，重置按钮在 {@code 控件区右 +2}）；</li>
 *   <li>标题行在箭头之后才放输入框，等价于本工程「可折叠行」为箭头预留 20+2 像素的做法；</li>
 *   <li>条目行没有折叠箭头，所以图标正好从控件区起点开始（16px 图标在 20px 槽位里居中，
 *       即左右各 2px），名字紧跟在槽位之后；三个操作按钮贴齐控件区右边界。 </li>
 * </ul>
 *
 * <h2>不再有独立的「搜索行 / 添加行」</h2>
 * <p>上一版把它们各做成一行，标签落在标签列最左边（没有跟随父行的缩进空格），
 * 和上下普通配置行的缩进对不齐——这正是「排版不舒服」的主要来源。
 * 现在搜索框与添加按钮都放进标题行，展开后只多出条目行。</p>
 *
 * <h2>禁用（条件不可用 / 功能故障）</h2>
 * <p>沿用现有界面的语义：只置灰、不禁用折叠箭头。<b>根本不创建</b>输入框、添加按钮、
 * 重置按钮和条目操作按钮，所以不会出现「看着灰了其实还能点」。标签颜色保持和普通行
 * 一样（普通行禁用时标签不变灰，只禁用控件）。</p>
 */
public class XTweakListWidgetConfigOption extends XTweakWidgetConfigOption
{
    /** 行内控件高（与 malilib 普通配置行一致：行高 22 里控件占 20）。 */
    private static final int CONTROL_HEIGHT = 20;
    /** 控件相对行顶端下移 1px（malilib 的 {@code y += 1} 惯例）。 */
    private static final int CONTROL_Y_OFFSET = 1;
    /** 同一行里控件之间的固定间隙（malilib 的 {@code + 2}）。 */
    private static final int GAP = 2;
    /** 图标槽宽度：16px 图标在 20px 槽里居中（左右各 2px）。 */
    private static final int ICON_SLOT = 20;
    /** 物品图标边长。 */
    private static final int ICON_SIZE = 16;
    /** 条目行右侧操作按钮：上移 / 下移 / 移除，各 20 宽、20 高。 */
    private static final int ENTRY_BUTTON_WIDTH = 20;

    /** 普通文本（标签、条目名）—— 与 malilib 配置行标签同色。 */
    private static final int COLOR_TEXT = 0xFFFFFFFF;
    /** 按钮内文字基色（malilib {@code ButtonGeneric} 未悬停时的颜色）。 */
    private static final int COLOR_BUTTON_TEXT = 0xFFE0E0E0;
    /** 次要文字（注册名后缀、禁用态）—— 与 malilib 禁用按钮文字同色。 */
    private static final int COLOR_SECONDARY = 0xFFA0A0A0;
    /** 无效 / 已失效的 id（红）。 */
    private static final int COLOR_INVALID = 0xFFFF5555;

    /**
     * 下面几个字段由 {@code addConfigOption} 在<b>父类构造器里</b>填写，
     * 所以<b>刻意不写字段初始值</b>：写了反而会在父类构造器返回后把已填好的值覆盖回 0。
     */
    private int listLabelWidth;
    private int listConfigWidth;
    private boolean listDisabled;

    public XTweakListWidgetConfigOption(int x, int y, int width, int height, int labelWidth, int configWidth,
            GuiConfigsBase.ConfigOptionWrapper wrapper, int listIndex, GuiConfigsBase parent,
            XTweakWidgetListConfigOptions listWidget)
    {
        super(x, y, width, height, labelWidth, configWidth, wrapper, listIndex, parent, listWidget);
    }

    // ==================================================================
    // 行构建
    // ==================================================================

    @Override
    protected void addConfigOption(int x, int y, int labelWidth, int configWidth, IConfigBase config)
    {
        if (config instanceof ListConfigBase list)
        {
            this.addListHeader(x, y, labelWidth, configWidth, list);

            return;
        }

        if (config instanceof ListRowConfig row)
        {
            this.addListRow(x, y, labelWidth, configWidth, row);

            return;
        }

        super.addConfigOption(x, y, labelWidth, configWidth, config);
    }

    /**
     * 标题行：[缩进标签][▼][搜索/添加输入框][+][重置]。
     *
     * <p>输入框同时承担两件事：输入就是实时过滤；按回车或点 + 就把输入内容当成 id 添加。
     * 这样不需要额外的「搜索行 / 添加行」，展开后只有条目行，排版与普通配置行连续。</p>
     */
    private void addListHeader(int x, int y, int labelWidth, int configWidth, ListConfigBase list)
    {
        this.listLabelWidth = labelWidth;
        this.listConfigWidth = configWidth;
        this.listDisabled = this.prepareRow(list);

        int rowY = y + CONTROL_Y_OFFSET;
        int controlX = x + labelWidth + LABEL_GAP;

        this.addLabel(x, rowY + 7, labelWidth, 8, COLOR_TEXT, list.getConfigGuiDisplayName());

        String comment = this.hoverComment(list);

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, rowY + 5, labelWidth, 12, comment);
        }

        boolean expanded = list.isExpanded();
        XTweakIconButton arrow = new XTweakIconButton(controlX, rowY, BUTTON_SIZE, CONTROL_HEIGHT,
                expanded ? MaLiLibIcons.ARROW_UP : MaLiLibIcons.ARROW_DOWN,
                ListTexts.tr(expanded ? ListTexts.COLLAPSE : ListTexts.EXPAND,
                        expanded ? "收起子设置" : "展开子设置"));
        arrow.setIconAlignment(LeftRight.CENTER);

        this.addButton(arrow, (button, mouseButton) ->
        {
            list.setExpanded(list.isExpanded() == false);
            this.refreshList();
        });

        if (this.listDisabled)
        {
            // 禁用时只保留折叠箭头：能看内容，不能改
            return;
        }

        // 添加按钮：和普通配置行的控件一样占控件区右端；先量出文字按钮宽度，
        // 再把它左边的剩余宽度全给输入框（输入框内部左右各留 2px，与 malilib 的文本框一致）。
        ButtonGeneric addButton = new ButtonGeneric(0, rowY, -1, CONTROL_HEIGHT,
                ListTexts.tr(ListTexts.ADD, "添加"));
        int addX = controlX + configWidth - addButton.getWidth();
        addButton.setX(addX);
        addButton.setHoverStrings(ListTexts.tr(ListTexts.ADD_HINT, "打开物品表，点选方块加入列表"));

        int fieldX = controlX + BUTTON_SIZE + GAP + 2;
        int fieldWidth = addX - GAP - 2 - fieldX;
        GuiTextFieldGeneric field = list.searchField(fieldWidth);
        field.setX(fieldX);
        field.setY(rowY + 1);

        if (field.getValue().equals(list.getSearchText()) == false)
        {
            field.setValue(list.getSearchText());
        }

        this.addTextField(field, new ListFieldListener(list, field, this::refreshList), TextFieldType.STRING);
        // 「添加」打开物品表选择器（点选方块加入）；输入框回车仍保留为「手输 id 快捷添加」
        this.addButton(addButton, (button, mouseButton) -> this.openPicker(list));

        // 重置按钮：与普通配置行的重置按钮同一位置（控件区右侧再 +2）
        ButtonGeneric reset = new ButtonGeneric(controlX + configWidth + GAP, rowY, -1, CONTROL_HEIGHT,
                StringUtils.translate("malilib.gui.button.reset.caps"));
        reset.setEnabled(list.isModified());
        this.addButton(reset, (button, mouseButton) ->
        {
            list.resetToDefault();
            this.refreshList();
        });
    }

    private void addListRow(int x, int y, int labelWidth, int configWidth, ListRowConfig row)
    {
        this.listLabelWidth = labelWidth;
        this.listConfigWidth = configWidth;

        ListConfigBase owner = row.owner();

        // 列表本身被禁用（例如「全类型攀爬」打开后方块列表不再参与判定）时，
        // 它展开出来的子行也必须是灰的，否则会出现「父行灰、子行能改」的矛盾状态。
        this.listDisabled = this.prepareRow(owner) || this.prepareRow(row);

        int rowY = y + CONTROL_Y_OFFSET;

        if (row instanceof ListRowConfig.Entry entry)
        {
            this.addEntryRow(x, rowY, labelWidth, configWidth, owner, entry);
        }
    }

    private void addEntryRow(int x, int rowY, int labelWidth, int configWidth, ListConfigBase owner,
            ListRowConfig.Entry entry)
    {
        int controlX = x + labelWidth + LABEL_GAP;
        int textX = controlX + ICON_SLOT + GAP;
        int textRight = controlX + configWidth - 4;

        if (this.listDisabled == false)
        {
            int minusX = controlX + configWidth - ENTRY_BUTTON_WIDTH;
            int downX = minusX - GAP - ENTRY_BUTTON_WIDTH;
            int upX = downX - GAP - ENTRY_BUTTON_WIDTH;
            textRight = upX - 4;

            int index = owner.indexOf(entry.id());
            int size = owner.getStrings().size();

            XTweakIconButton upButton = new XTweakIconButton(upX, rowY, ENTRY_BUTTON_WIDTH, CONTROL_HEIGHT,
                    MaLiLibIcons.ARROW_UP, ListTexts.tr(ListTexts.MOVE_UP, "上移"));
            upButton.setEnabled(index > 0);
            this.addButton(upButton, (button, mouseButton) ->
            {
                owner.moveEntry(entry.id(), -1);
                this.refreshList();
            });

            XTweakIconButton downButton = new XTweakIconButton(downX, rowY, ENTRY_BUTTON_WIDTH, CONTROL_HEIGHT,
                    MaLiLibIcons.ARROW_DOWN, ListTexts.tr(ListTexts.MOVE_DOWN, "下移"));
            downButton.setEnabled(index >= 0 && index < size - 1);
            this.addButton(downButton, (button, mouseButton) ->
            {
                owner.moveEntry(entry.id(), 1);
                this.refreshList();
            });

            XTweakIconButton removeButton = new XTweakIconButton(minusX, rowY, ENTRY_BUTTON_WIDTH, CONTROL_HEIGHT,
                    MaLiLibIcons.MINUS, ListTexts.tr(ListTexts.REMOVE, "移除"));
            this.addButton(removeButton, (button, mouseButton) ->
            {
                owner.removeEntry(entry.id());
                this.refreshList();
            });
        }

        // 悬停显示完整 id：名字被截断时也能看清是什么
        this.addWidget(new WidgetHoverInfo(controlX, rowY, Math.max(20, textRight - controlX), CONTROL_HEIGHT,
                "§7" + entry.id()));
    }

    // ==================================================================
    // 绘制
    // ==================================================================

    @Override
    public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        super.render(ctx, mouseX, mouseY, selected);

        IConfigBase config = this.wrapper.getConfig();

        if (config instanceof ListConfigBase list)
        {
            this.drawFeedback(ctx, list, mouseX, mouseY);
        }
        else if (config instanceof ListRowConfig.Entry entry)
        {
            this.drawEntry(ctx, entry);
        }
    }

    /** 标题行上方的瞬时反馈（已添加 / 无效 id …）：画在鼠标旁，到期自动消失。 */
    private void drawFeedback(GuiContext ctx, ListConfigBase list, int mouseX, int mouseY)
    {
        if (list.isFeedbackVisible() == false)
        {
            return;
        }

        String prefix = list.isFeedbackError() ? "§c" : "§a";
        RenderUtils.drawHoverText(ctx, mouseX, mouseY, List.of(prefix + list.getFeedback()));
    }

    private void drawEntry(GuiContext ctx, ListRowConfig.Entry entry)
    {
        ListConfigBase owner = entry.owner();
        String id = entry.id();
        String name = owner.displayNameOf(id);
        boolean known = owner.isKnown(id);

        int controlX = this.x + this.listLabelWidth + LABEL_GAP;
        int textX = controlX + ICON_SLOT + GAP;
        int textRight = this.entryTextRight(controlX);
        int maxWidth = Math.max(20, textRight - textX);

        ItemStack icon = owner.iconOf(id);
        ctx.renderItem(icon, controlX + (ICON_SLOT - ICON_SIZE) / 2, this.y + 3);

        int nameColor = this.listDisabled ? COLOR_SECONDARY : (known ? COLOR_BUTTON_TEXT : COLOR_INVALID);

        if (name.equals(id))
        {
            // 标签 / 解析不到的 id：只显示 id 本身（标签用普通文字色区分，无效 id 仍是红字）
            this.drawStringWithShadow(ctx, textX, this.y + 7, nameColor,
                    StringUtils.clampTextToRenderLength(id, maxWidth, LeftRight.LEFT, "..."));
            return;
        }

        this.drawStringWithShadow(ctx, textX, this.y + 7, nameColor,
                StringUtils.clampTextToRenderLength(name, maxWidth, LeftRight.LEFT, "..."));

        // 名字后面还有空间就补上注册名（灰字）：不同方块可能同名（例如各种“台阶”）
        int nameWidth = this.getStringWidth(name);
        int idWidth = maxWidth - nameWidth - 6;

        if (idWidth > 24)
        {
            this.drawString(ctx, textX + nameWidth + 6, this.y + 7, COLOR_SECONDARY,
                    StringUtils.clampTextToRenderLength(id, idWidth, LeftRight.LEFT, "..."));
        }
    }

    // ==================================================================
    // 输入框 → 配置
    // ==================================================================

    @Override
    public boolean hasPendingModifications()
    {
        // 列表的输入是「边输入边生效」：文本一变就写回配置并重建列表；
        // 返回 false 还能避免重建列表时 applyPendingModifications() 递归触发本方法。
        return this.wrapper.getConfig() instanceof ListConfigBase == false
                && this.wrapper.getConfig() instanceof ListRowConfig == false
                && super.hasPendingModifications();
    }

    @Override
    public void applyNewValueToConfig()
    {
        IConfigBase config = this.wrapper.getConfig();

        if (config instanceof ListConfigBase list)
        {
            // 回车：把输入框内容当成待添加的 id（逐字符路径已由监听器处理过滤）
            this.commitAdd(list);
        }
    }

    private void commitAdd(ListConfigBase list)
    {
        if (list.commitSearchFieldAsAdd())
        {
            // 成功后列表内容与过滤词都变了，重建一次让条目行同步
            this.refreshList();
        }
    }

    /**
     * 打开「物品表选择器」：可搜索、可滚动、点选方块即加入。
     *
     * <p>之所以做成独立界面：方块有上千个，光靠手输注册名既难记又易错；选择器里可以
     * 按中文名或注册名搜索、看图标点选。加入后选择器关闭并回到配置列表
     * （配置列表会重新构建，新条目立即可见）。</p>
     */
    private void openPicker(ListConfigBase list)
    {
        Screen parent = Minecraft.getInstance().screen;

        Minecraft.getInstance().setScreen(new ListPickerScreen(parent, list));
    }

    // ==================================================================
    // 小工具
    // ==================================================================

    /** 条目文字可用区域的右边界（有操作按钮时给按钮让位；禁用时只留边距）。 */
    private int entryTextRight(int controlX)
    {
        int right = controlX + this.listConfigWidth;

        if (this.listDisabled)
        {
            return right - 4;
        }

        return right - (3 * ENTRY_BUTTON_WIDTH + 2 * GAP) - 4;
    }

    private void refreshList()
    {
        if (this.parent != null)
        {
            this.parent.refreshEntries();
        }
    }

    /**
     * 判定这一行是否应该禁用（功能故障 / 条件不可用），并做父类 {@code addConfigOption}
     * 会做的那两件副作用：给故障项补 tooltip、给不可用项收敛锁定值。
     */
    private boolean prepareRow(IConfigBase config)
    {
        ink.xiuming.xtweak.requirements.FeatureRequirements.refresh(config);

        boolean failed = FeatureGuard.isConfigFailed(config);

        if (failed)
        {
            FeatureGuard.applyCommentNotice(config);
        }

        boolean unavailable = ConfigAvailability.isDisabled(config);

        if (unavailable)
        {
            ConfigAvailability.enforceLock(config);
        }

        return failed || unavailable;
    }

    private String hoverComment(IConfigBase config)
    {
        IConfigInfoProvider provider = this.host.getHoverInfoProvider();

        return provider != null ? provider.getHoverInfo(config) : config.getComment();
    }

    // ==================================================================
    // 输入框监听
    // ==================================================================

    /** 输入框内容变化：实时过滤（每敲一个字重建行列表；输入框对象挂在配置上，焦点/光标不丢）。 */
    private static final class ListFieldListener extends ConfigOptionChangeListenerTextField
    {
        private final ListConfigBase owner;
        private final Runnable refresh;

        ListFieldListener(ListConfigBase owner, GuiTextFieldGeneric field, Runnable refresh)
        {
            super(new StubStringConfig(), field, new ButtonGeneric(0, 0, 1, 1, ""));

            this.owner = owner;
            this.refresh = refresh;
        }

        @Override
        public boolean onTextChange(GuiTextFieldGeneric field)
        {
            this.owner.setSearchText(field.getValue());

            if (this.refresh != null)
            {
                this.refresh.run();
            }

            return false;
        }
    }

    /** 监听器父类要求一个 {@code IStringRepresentable}；列表输入框不用它，给个空实现。 */
    private static final class StubStringConfig implements IStringRepresentable
    {
        @Override
        public String getStringValue()
        {
            return "";
        }

        @Override
        public String getDefaultStringValue()
        {
            return "";
        }

        @Override
        public void setValueFromString(String value)
        {
        }

        @Override
        public boolean isModified(String newValue)
        {
            return true;
        }
    }
}
