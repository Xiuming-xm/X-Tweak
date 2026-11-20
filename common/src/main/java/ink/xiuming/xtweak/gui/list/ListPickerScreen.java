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

public class ListPickerScreen extends GuiBase
{
    private static final int ROW_HEIGHT = 20;
    private static final int ICON_SIZE = 16;
    private static final int LIST_TOP = 58;
    private static final int LIST_BOTTOM_MARGIN = 28;
    private static final int LIST_MAX_WIDTH = 420;
    private static final int LIST_MIN_WIDTH = 200;
    private static final int SCROLLBAR_WIDTH = 4;
    private static final int SCROLLBAR_MIN_THUMB = 16;
    private static final int SCROLLBAR_HIT_PAD = 3;

    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_DIM = 0xFFA0A0A0;
    private static final int COLOR_OK = 0xFF7CD06A;
    private static final int COLOR_ERROR = 0xFFFF5555;
    private static final int ROW_HOVER = 0x40FFFFFF;
    private static final int SCROLLBAR_TRACK = 0x40000000;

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

    private boolean draggingScrollbar;
    private int scrollbarGrabOffset;

    public ListPickerScreen(Screen parent, ListConfigBase config)
    {
        this.config = config;
        this.setParent(parent);
        this.setTitle(ListTexts.pickerTitle(config.getKind()));

        this.buildEntries();
        this.filtered.addAll(this.all);
    }


    private void buildEntries()
    {
        if (this.config.getKind().isCatalog())
        {
            for (String key : this.config.getKind().allIds())
            {
                this.addEntry(key, this.config.getKind().displayName(key),
                        this.config.getKind().icon(key), this.config.getKind().iconTexture(key));
            }
        }
        else if (this.config.getKind() == ListEntryKind.ITEM)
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
            for (Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet())
            {
                String key = id.toString();
                this.addEntry(key, this.config.getKind().displayName(key),
                        this.config.getKind().icon(key), null);
            }
        }
        else if (this.config.getKind() == ListEntryKind.PARTICLE)
        {
            for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet())
            {
                String key = id.toString();
                this.addEntry(key, this.config.getKind().displayName(key),
                        this.config.getKind().icon(key), this.config.getKind().iconTexture(key));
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

                Item item = block.asItem();
                ItemStack icon = item == Items.AIR
                        ? Items.BARRIER.getDefaultInstance()
                        : item.getDefaultInstance();

                this.addEntry(key.toString(), block.getName().getString(), icon);
            }
        }

        this.all.sort((a, b) -> a.id.compareTo(b.id));
    }

    private void addEntry(String id, String name, ItemStack icon)
    {
        this.addEntry(id, name, icon, null);
    }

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


    private int scrollbarBarX()
    {
        return this.listX + this.listWidth - SCROLLBAR_WIDTH;
    }

    private int scrollbarThumbHeight()
    {
        int total = Math.max(1, this.filtered.size());
        int rows = Math.min(this.visibleRows, total);

        return Math.max(SCROLLBAR_MIN_THUMB,
                (int) ((long) this.listHeight * rows / total));
    }

    private int scrollbarThumbY()
    {
        int maxScroll = this.maxScroll();

        if (maxScroll <= 0)
        {
            return LIST_TOP;
        }

        int thumbHeight = this.scrollbarThumbHeight();
        int travel = Math.max(0, this.listHeight - thumbHeight);

        return LIST_TOP + (int) ((long) travel * this.scroll / maxScroll);
    }

    private boolean isOverScrollbar(int mouseX, int mouseY)
    {
        if (this.maxScroll() <= 0)
        {
            return false;
        }

        int barX = this.scrollbarBarX();

        return mouseX >= barX - SCROLLBAR_HIT_PAD && mouseX < barX + SCROLLBAR_WIDTH + SCROLLBAR_HIT_PAD
                && mouseY >= LIST_TOP && mouseY < LIST_TOP + this.listHeight;
    }

    private void beginScrollbarDrag(int mouseX, int mouseY)
    {
        int thumbTop = this.scrollbarThumbY();
        int thumbHeight = this.scrollbarThumbHeight();

        if (mouseY >= thumbTop && mouseY < thumbTop + thumbHeight)
        {
            this.scrollbarGrabOffset = mouseY - thumbTop;
        }
        else
        {
            this.scrollbarGrabOffset = thumbHeight / 2;
            this.dragScrollbarTo(mouseY);
        }

        this.draggingScrollbar = true;
    }

    private void dragScrollbarTo(int mouseY)
    {
        int maxScroll = this.maxScroll();

        if (maxScroll <= 0)
        {
            this.scroll = 0;

            return;
        }

        int thumbHeight = this.scrollbarThumbHeight();
        int travel = this.listHeight - thumbHeight;

        if (travel <= 0)
        {
            this.scroll = 0;

            return;
        }

        int thumbTop = Math.max(0, Math.min(travel, mouseY - LIST_TOP - this.scrollbarGrabOffset));

        this.scroll = Math.max(0, Math.min(maxScroll,
                (int) Math.round((double) maxScroll * thumbTop / travel)));
    }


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
            ListConfigBase.moveField(this.searchField, this.listX, fieldY);
        }

        this.addTextField(this.searchField, new SearchListener(this));
        this.searchField.setFocused(true);

        this.applyFilter(this.searchField.getValue());
    }

    @Override
    public boolean isPauseScreen()
    {
        Screen parent = this.getParent();

        return parent != null ? parent.isPauseScreen() : super.isPauseScreen();
    }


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

        if (this.maxScroll() > 0)
        {
            int barX = this.scrollbarBarX();
            int thumbY = this.scrollbarThumbY();
            int thumbHeight = this.scrollbarThumbHeight();

            ctx.fill(barX, LIST_TOP, barX + SCROLLBAR_WIDTH, LIST_TOP + this.listHeight, SCROLLBAR_TRACK);
            ctx.fill(barX, thumbY, barX + SCROLLBAR_WIDTH, thumbY + thumbHeight, 0xFFFFFFFF);
        }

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

        if (this.config.getKind() == ListEntryKind.BLOCK_OR_TAG)
        {
            this.drawString(ctx, ListTexts.pickerTagHint(), this.listX, LIST_TOP - 12, COLOR_DIM);
        }
    }


    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        int mouseX = (int) click.x();
        int mouseY = (int) click.y();

        if (this.isOverScrollbar(mouseX, mouseY))
        {
            if (click.input() == 0)
            {
                this.beginScrollbarDrag(mouseX, mouseY);
            }

            return true;
        }

        int index = this.rowIndexAt(mouseX, mouseY);

        if (index >= 0 && click.input() == 0)
        {
            this.pick(this.filtered.get(index));

            return true;
        }

        return super.onMouseClicked(click, doubleClick);
    }

    @Override
    public boolean onMouseDragged(MouseButtonEvent click, double offsetX, double offsetY)
    {
        if (this.draggingScrollbar)
        {
            this.dragScrollbarTo((int) click.y());

            return true;
        }

        return super.onMouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean onMouseReleased(MouseButtonEvent click)
    {
        if (this.draggingScrollbar)
        {
            this.draggingScrollbar = false;

            return true;
        }

        return super.onMouseReleased(click);
    }

    @Override
    public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        if (mouseX >= this.listX && mouseX < this.listX + this.listWidth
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
            this.closeGui(true);
        }
        else
        {
            this.status = this.config.getFeedback();
            this.statusError = this.config.isFeedbackError();
        }
    }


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
