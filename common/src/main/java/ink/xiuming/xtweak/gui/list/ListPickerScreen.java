package ink.xiuming.xtweak.gui.list;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.LeftRight;
import fi.dy.masa.malilib.gui.interfaces.ITextFieldListener;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * 「物品表」选择器 —— 列表配置的添加入口：搜索 + 滚动 + 点选即添加。
 *
 * <h2>为什么单独一个界面</h2>
 * <p>方块 / 物品有上千个，光靠手输注册名既难记又容易打错。这里给出一张可搜索的表：
 * 每条显示<b>物品图标 + 游戏内名字 + 注册名</b>，顶部搜索框同时匹配<b>中文名</b>与
 * <b>注册名</b>（都按子串、不区分大小写），滚动翻页，点一条就加入列表并返回。</p>
 *
 * <h2>为什么不用 malilib 的列表控件</h2>
 * <p>这个界面只需要「一列固定高度的行 + 滚轮 + 搜索」，用 malilib 的
 * {@code WidgetListConfigOptions} 反而要绕开「配置项行」的假设。这里直接继承
 * {@code GuiBase}：{@link #drawContents} 自己画可见行，鼠标点击按坐标算行号，
 * 滚轮调整偏移量；搜索框仍然走 GuiBase 的文本框机制（键盘焦点、光标都由它管）。</p>
 *
 * <h2>行内容与状态</h2>
 * <ul>
 *   <li>图标 16×16 在行首（行高 20，上下各留 2px）；</li>
 *   <li>名字用普通文字色；注册名用灰色跟在名字后面（空间不够就截断）；</li>
 *   <li>已经在列表里的条目整体变灰，右侧显示「已有」——点了不会重复添加；</li>
 *   <li>悬停行有半透明白色高亮；右侧有细滚动条（列表比可视区长时）。</li>
 * </ul>
 *
 * <h2>标签条目（{@code #minecraft:doors}）怎么加</h2>
 * <p>方块表里只有方块，没有标签。黑名单这类允许标签的列表，在选择器顶部会提示
 * 「标签条目请在列表输入框里输入」，标签仍走标题行输入框的回车路径。</p>
 */
public class ListPickerScreen extends GuiBase
{
    private static final int ROW_HEIGHT = 20;
    private static final int ICON_SIZE = 16;
    /** 列表区域顶端（搜索框下面留一行提示的位置）。 */
    private static final int LIST_TOP = 58;
    private static final int LIST_BOTTOM_MARGIN = 28;
    private static final int LIST_MAX_WIDTH = 420;
    private static final int LIST_MIN_WIDTH = 200;
    private static final int SCROLLBAR_WIDTH = 4;

    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_DIM = 0xFFA0A0A0;
    private static final int COLOR_OK = 0xFF7CD06A;
    private static final int COLOR_ERROR = 0xFFFF5555;
    private static final int ROW_HOVER = 0x40FFFFFF;
    private static final int SCROLLBAR_TRACK = 0x40000000;

    /** 表里的一行：id、游戏内名字、图标、预先拼好的小写搜索串。 */
    private record Entry(String id, String name, ItemStack icon, Identifier texture, String search)
    {
    }

    private final ListConfigBase config;
    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> filtered = new ArrayList<>();

    private GuiTextFieldGeneric searchField;
    private int scroll;
    private int listX;
    private int listWidth;
    private int listHeight;
    private int visibleRows;
    private String status = "";
    private boolean statusError;

    public ListPickerScreen(Screen parent, ListConfigBase config)
    {
        this.config = config;
        this.setParent(parent);
        this.setTitle(ListTexts.pickerTitle(config.getKind()));

        this.buildEntries();
        this.filtered.addAll(this.all);
    }

    // ==================================================================
    // 数据
    // ==================================================================

    private void buildEntries()
    {
        if (this.config.getKind() == ListEntryKind.ITEM)
        {
            for (Item item : BuiltInRegistries.ITEM)
            {
                Identifier key = BuiltInRegistries.ITEM.getKey(item);

                if (key != null)
                {
                    this.addEntry(key.toString(), item.getName().getString(), item.getDefaultInstance());
                }
            }
        }
        else if (this.config.getKind() == ListEntryKind.ENTITY)
        {
            // 实体：图标用刷怪蛋，没有刷怪蛋的退回屏障
            for (Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet())
            {
                String key = id.toString();
                this.addEntry(key, this.config.getKind().displayName(key),
                        this.config.getKind().icon(key), null);
            }
        }
        else if (this.config.getKind() == ListEntryKind.PARTICLE)
        {
            // 粒子：贴图在 textures/particle/<名字>.png
            for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet())
            {
                String key = id.toString();
                this.addEntry(key, this.config.getKind().displayName(key),
                        this.config.getKind().icon(key), this.config.getKind().iconTexture(key));
            }
        }
        else if (this.config.getKind() == ListEntryKind.STRUCTURE)
        {
            // 结构：没有贴图 ⇒ 空图标，列表里显示 id + 译名
            for (ink.xiuming.xtweak.feature.seedcrack.StructureSets.Type type
                    : ink.xiuming.xtweak.feature.seedcrack.StructureSets.all())
            {
                String key = Identifier.withDefaultNamespace(type.id).toString();
                this.addEntry(key, this.config.getKind().displayName(key),
                        this.config.getKind().icon(key), null);
            }
        }
        else
        {
            for (Block block : BuiltInRegistries.BLOCK)
            {
                Identifier key = BuiltInRegistries.BLOCK.getKey(block);

                if (key == null)
                {
                    continue;
                }

                // 没有物品形态的方块（水、火…）用屏障当占位图标，保证每行都有图标
                Item item = block.asItem();
                ItemStack icon = item == Items.AIR
                        ? Items.BARRIER.getDefaultInstance()
                        : item.getDefaultInstance();

                this.addEntry(key.toString(), block.getName().getString(), icon);
            }
        }

        // 按注册名排序：跨版本、跨语言都稳定，搜索是主要定位手段
        this.all.sort((a, b) -> a.id.compareTo(b.id));
    }

    private void addEntry(String id, String name, ItemStack icon)
    {
        this.addEntry(id, name, icon, null);
    }

    /**
     * 加一行。
     *
     * @param texture 原始贴图（粒子用；{@code null} = 用物品图标）
     */
    private void addEntry(String id, String name, ItemStack icon, Identifier texture)
    {
        String search = (id + " " + name).toLowerCase(Locale.ROOT);
        this.all.add(new Entry(id, name, icon, texture, search));
    }

    private void applyFilter(String text)
    {
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        this.filtered.clear();

        if (needle.isEmpty())
        {
            this.filtered.addAll(this.all);
        }
        else
        {
            for (Entry entry : this.all)
            {
                if (entry.search.contains(needle))
                {
                    this.filtered.add(entry);
                }
            }
        }

        this.scroll = 0;
        this.status = "";
        this.statusError = false;
    }

    private int maxScroll()
    {
        return Math.max(0, this.filtered.size() - this.visibleRows);
    }

    // ==================================================================
    // 生命周期 / 布局
    // ==================================================================

    @Override
    public void initGui()
    {
        super.initGui();

        this.listWidth = Math.max(LIST_MIN_WIDTH,
                Math.min(LIST_MAX_WIDTH, this.getScreenWidth() - 80));
        this.listX = (this.getScreenWidth() - this.listWidth) / 2;
        this.listHeight = Math.max(ROW_HEIGHT, this.getScreenHeight() - LIST_TOP - LIST_BOTTOM_MARGIN);
        this.visibleRows = Math.max(1, this.listHeight / ROW_HEIGHT);

        int fieldY = 30;

        if (this.searchField == null)
        {
            this.searchField = new GuiTextFieldGeneric(this.listX, fieldY, this.listWidth, 16, this.font);
            this.searchField.setMaxLength(64);
            this.searchField.setHint(Component.literal(ListTexts.pickerSearchHint()));
        }
        else
        {
            this.searchField.setX(this.listX);
            this.searchField.setY(fieldY);
        }

        // GuiBase.initGui() 会清空文本框注册列表，所以每次初始化都要重新登记同一个输入框
        this.addTextField(this.searchField, new SearchListener(this));
        // 打开即可直接打字搜索（不用先点一下输入框）
        this.searchField.setFocused(true);

        this.applyFilter(this.searchField.getValue());
    }

    @Override
    public boolean isPauseScreen()
    {
        Screen parent = this.getParent();

        return parent != null ? parent.isPauseScreen() : super.isPauseScreen();
    }

    // ==================================================================
    // 绘制
    // ==================================================================

    @Override
    protected void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
    {
        int contentWidth = this.contentWidth();
        int contentRight = this.listX + contentWidth;
        boolean inListX = mouseX >= this.listX && mouseX < contentRight;

        for (int row = 0; row < this.visibleRows; ++row)
        {
            int index = this.scroll + row;

            if (index >= this.filtered.size())
            {
                break;
            }

            Entry entry = this.filtered.get(index);
            int rowY = LIST_TOP + row * ROW_HEIGHT;
            boolean hovered = inListX && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;

            if (hovered)
            {
                ctx.fill(this.listX, rowY, contentRight, rowY + ROW_HEIGHT, ROW_HOVER);
            }

            if (entry.texture != null)
            {
                // 粒子：画原始贴图（textures/particle/<名字>.png）
                ctx.getGuiGraphics().blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                        entry.texture, this.listX + 2, rowY + 2, 0.0F, 0.0F,
                        ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE, 0xFFFFFFFF);
            }
            else if (entry.icon != null && entry.icon.isEmpty() == false)
            {
                ctx.renderItem(entry.icon, this.listX + 2, rowY + 2);
            }

            boolean already = this.config.getStrings().contains(entry.id);
            int textX = this.listX + 22;
            int textColor = already ? COLOR_DIM : COLOR_TEXT;

            // 名字先按「可用宽度 - 已有标记 - 注册名最小空间」截断，避免长名字压到右侧标记
            String alreadyText = already ? ListTexts.pickerAlready() : "";
            int alreadyWidth = already ? this.getStringWidth(alreadyText) + 6 : 0;
            int nameMax = Math.max(20, contentRight - 4 - textX - alreadyWidth - 24);
            String nameText = StringUtils.clampTextToRenderLength(entry.name, nameMax, LeftRight.LEFT, "...");
            this.drawString(ctx, nameText, textX, rowY + 6, textColor);

            int nameWidth = this.getStringWidth(nameText);
            int idX = textX + nameWidth + 6;
            int idWidth = contentRight - 4 - idX;

            if (already)
            {
                this.drawString(ctx, alreadyText, contentRight - 4 - this.getStringWidth(alreadyText),
                        rowY + 6, COLOR_OK);
                idWidth -= alreadyWidth;
            }

            if (idWidth > 20)
            {
                this.drawString(ctx, StringUtils.clampTextToRenderLength(entry.id, idWidth,
                        LeftRight.LEFT, "..."), idX, rowY + 6, COLOR_DIM);
            }
        }

        if (this.filtered.isEmpty())
        {
            String text = ListTexts.pickerNoMatch();
            this.drawString(ctx, text,
                    this.listX + (contentWidth - this.getStringWidth(text)) / 2,
                    LIST_TOP + 8, COLOR_DIM);
        }

        // 右侧细滚动条：列表比可视区长时才画
        int maxScroll = this.maxScroll();

        if (maxScroll > 0)
        {
            int barX = this.listX + this.listWidth - SCROLLBAR_WIDTH;
            int thumbHeight = Math.max(16,
                    (int) ((long) this.listHeight * this.visibleRows / this.filtered.size()));
            int thumbY = LIST_TOP + (int) ((long) (this.listHeight - thumbHeight) * this.scroll / maxScroll);

            ctx.fill(barX, LIST_TOP, barX + SCROLLBAR_WIDTH, LIST_TOP + this.listHeight, SCROLLBAR_TRACK);
            ctx.fill(barX, thumbY, barX + SCROLLBAR_WIDTH, thumbY + thumbHeight, 0xFFFFFFFF);
        }

        // 底部：左侧是条数 / 状态，右侧是操作提示
        String info;
        int infoColor;

        if (this.status.isEmpty() == false)
        {
            info = this.status;
            infoColor = this.statusError ? COLOR_ERROR : COLOR_OK;
        }
        else if (this.filtered.size() == this.all.size())
        {
            info = ListTexts.total(this.all.size());
            infoColor = COLOR_DIM;
        }
        else
        {
            info = ListTexts.filtered(this.filtered.size(), this.all.size());
            infoColor = COLOR_DIM;
        }

        int bottomY = this.getScreenHeight() - 18;
        String hint = ListTexts.pickerHint();
        this.drawString(ctx, info, this.listX, bottomY, infoColor);
        this.drawString(ctx, hint,
                this.listX + this.listWidth - this.getStringWidth(hint), bottomY, COLOR_DIM);

        // 标签提示：只对允许标签的列表显示（标签只能从列表输入框里写）
        if (this.config.getKind() == ListEntryKind.BLOCK_OR_TAG)
        {
            this.drawString(ctx, ListTexts.pickerTagHint(), this.listX, LIST_TOP - 12, COLOR_DIM);
        }
    }

    // ==================================================================
    // 输入
    // ==================================================================

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        int index = this.rowIndexAt((int) click.x(), (int) click.y());

        if (index >= 0 && click.input() == 0)
        {
            this.pick(this.filtered.get(index));

            return true;
        }

        return super.onMouseClicked(click, doubleClick);
    }

    @Override
    public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        if (mouseX >= this.listX && mouseX < this.listX + this.contentWidth()
                && mouseY >= LIST_TOP && mouseY < LIST_TOP + this.listHeight)
        {
            int delta = verticalAmount < 0 ? 1 : -1;
            this.scroll = Math.max(0, Math.min(this.scroll + delta, this.maxScroll()));

            return true;
        }

        return super.onMouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private int contentWidth()
    {
        return this.listWidth - SCROLLBAR_WIDTH - 4;
    }

    private int rowIndexAt(int mouseX, int mouseY)
    {
        if (mouseX < this.listX || mouseX >= this.listX + this.contentWidth())
        {
            return -1;
        }

        if (mouseY < LIST_TOP || mouseY >= LIST_TOP + this.listHeight)
        {
            return -1;
        }

        int row = (mouseY - LIST_TOP) / ROW_HEIGHT;

        if (row < 0 || row >= this.visibleRows)
        {
            return -1;
        }

        int index = this.scroll + row;

        return index < this.filtered.size() ? index : -1;
    }

    private void pick(Entry entry)
    {
        if (this.config.addFromPicker(entry.id))
        {
            // 与方块表选择器的惯例一致：选完立刻回到列表
            this.closeGui(true);
        }
        else
        {
            // 重复 / 非法：留在原地并显示原因，方便继续挑别的
            this.status = this.config.getFeedback();
            this.statusError = this.config.isFeedbackError();
        }
    }

    // ==================================================================
    // 搜索
    // ==================================================================

    private static final class SearchListener implements ITextFieldListener<GuiTextFieldGeneric>
    {
        private final ListPickerScreen screen;

        SearchListener(ListPickerScreen screen)
        {
            this.screen = screen;
        }

        @Override
        public boolean onTextChange(GuiTextFieldGeneric field)
        {
            this.screen.applyFilter(field.getValue());

            return false;
        }
    }
}
