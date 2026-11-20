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

public class XTweakListWidgetConfigOption extends XTweakWidgetConfigOption
{
    private static final int CONTROL_HEIGHT = 20;
    private static final int CONTROL_Y_OFFSET = 1;
    private static final int GAP = 2;
    private static final int ICON_SLOT = 20;
    private static final int ICON_SIZE = 16;
    private static final int ENTRY_BUTTON_WIDTH = 20;

    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_BUTTON_TEXT = 0xFFE0E0E0;
    private static final int COLOR_SECONDARY = 0xFFA0A0A0;
    private static final int COLOR_INVALID = 0xFFFF5555;

    private int listLabelWidth;
    private int listConfigWidth;
    private boolean listDisabled;

    public XTweakListWidgetConfigOption(int x, int y, int width, int height, int labelWidth, int configWidth,
            GuiConfigsBase.ConfigOptionWrapper wrapper, int listIndex, GuiConfigsBase parent,
            XTweakWidgetListConfigOptions listWidget)
    {
        super(x, y, width, height, labelWidth, configWidth, wrapper, listIndex, parent, listWidget);
    }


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
            return;
        }

        ButtonGeneric addButton = new ButtonGeneric(0, rowY, -1, CONTROL_HEIGHT,
                ListTexts.tr(ListTexts.ADD, "添加"));
        int addX = controlX + configWidth - addButton.getWidth();
        addButton.setX(addX);
        addButton.setHoverStrings(ListTexts.tr(ListTexts.ADD_HINT, "打开物品表，点选方块加入列表"));

        ListConfigBase.FilterModeToggle filterMode = list.filterModeToggle();
        ButtonGeneric modeButton = null;
        int modeX = addX;

        if (filterMode != null)
        {
            modeButton = new ButtonGeneric(0, rowY, -1, CONTROL_HEIGHT, filterMode.label());
            modeX = addX - GAP - modeButton.getWidth();
            modeButton.setX(modeX);
            modeButton.setHoverStrings(filterMode.hoverStrings());
        }

        int fieldX = controlX + BUTTON_SIZE + GAP + 2;
        int fieldWidth = modeX - GAP - 2 - fieldX;
        GuiTextFieldGeneric field = list.searchField(fieldWidth);
        ListConfigBase.moveField(field, fieldX, rowY + 1);

        if (field.getValue().equals(list.getSearchText()) == false)
        {
            field.setValue(list.getSearchText());
        }

        this.addTextField(field, new ListFieldListener(list, field, this::refreshList), TextFieldType.STRING);
        this.addButton(addButton, (button, mouseButton) -> this.openPicker(list));

        if (modeButton != null)
        {
            this.addButton(modeButton, (button, mouseButton) ->
            {
                filterMode.toggle();
                this.refreshList();
            });
        }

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

        this.addWidget(new WidgetHoverInfo(controlX, rowY, Math.max(20, textRight - controlX), CONTROL_HEIGHT,
                "§7" + entry.id()));
    }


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
            this.drawStringWithShadow(ctx, textX, this.y + 7, nameColor,
                    StringUtils.clampTextToRenderLength(id, maxWidth, LeftRight.LEFT, "..."));
            return;
        }

        this.drawStringWithShadow(ctx, textX, this.y + 7, nameColor,
                StringUtils.clampTextToRenderLength(name, maxWidth, LeftRight.LEFT, "..."));

        int nameWidth = this.getStringWidth(name);
        int idWidth = maxWidth - nameWidth - 6;

        if (idWidth > 24)
        {
            this.drawString(ctx, textX + nameWidth + 6, this.y + 7, COLOR_SECONDARY,
                    StringUtils.clampTextToRenderLength(id, idWidth, LeftRight.LEFT, "..."));
        }
    }


    @Override
    public boolean hasPendingModifications()
    {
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
            this.commitAdd(list);
        }
    }

    private void commitAdd(ListConfigBase list)
    {
        if (list.commitSearchFieldAsAdd())
        {
            this.refreshList();
        }
    }

    private void openPicker(ListConfigBase list)
    {
        Screen parent = Minecraft.getInstance().screen;

        Minecraft.getInstance().setScreen(new ListPickerScreen(parent, list));
    }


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
