package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.gui.button.ConfigButtonBoolean;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.LeftRight;
import fi.dy.masa.malilib.gui.MaLiLibIcons;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.options.ConfigActionButton;
import ink.xiuming.xtweak.options.ConfigCurve;
import ink.xiuming.xtweak.gui.curve.CurveInlineWidget;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ConfigUiLayout;
import ink.xiuming.xtweak.options.ConfigGroup;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

public class XTweakWidgetConfigOption extends WidgetConfigOption
{
    public static final int LABEL_GAP = 10;
    public static final int BUTTON_SIZE = 20;
    public static final int BUTTON_SPACING = 2;
    public static final int RESERVE = BUTTON_SIZE + BUTTON_SPACING;
    private static final int ROW_HEIGHT = 20;

    private boolean controlsDisabled;

    private final XTweakWidgetListConfigOptions listWidget;


    public XTweakWidgetConfigOption(int x, int y, int width, int height, int labelWidth, int configWidth,
            GuiConfigsBase.ConfigOptionWrapper wrapper, int listIndex, GuiConfigsBase parent,
            XTweakWidgetListConfigOptions listWidget)
    {
        super(x, y, width, height, labelWidth, configWidth, wrapper, listIndex, parent, listWidget);
        this.listWidget = listWidget;
    }

    



    public boolean isMouseOverInteractive(int mouseX, int mouseY)
    {
        for (WidgetBase widget : this.subWidgets)
        {
            if (widget.isMouseOver(mouseX, mouseY)
                    && !(widget instanceof fi.dy.masa.malilib.gui.widgets.WidgetLabel))
            {
                return true;
            }
        }

        return false;
    }

    @Override
    protected void addConfigOption(int x, int y, int labelWidth, int configWidth, IConfigBase config)
    {
        ink.xiuming.xtweak.requirements.FeatureRequirements.refresh(config);

        String safetyName = config.getConfigGuiDisplayName();

        
        
        if (safetyName == null || safetyName.isBlank() || safetyName.equals(config.getName()))
        {
            config.setTranslatedName(ink.xiuming.xtweak.options.ConfigNames.resolve(config));
        }

        if (config.getName().startsWith("particle") || config.getName().equals("shulkerExtract"))
        {
            ink.xiuming.xtweak.feature.XtweakLog.info("缩进调试", config.getName(),
                    "widget display=[{}]", config.getConfigGuiDisplayName());
        }

        boolean failed = FeatureGuard.isConfigFailed(config);

        if (failed)
        {
            FeatureGuard.applyCommentNotice(config);
            forceDisabledValue(config);
        }

        boolean unavailable = ConfigAvailability.isDisabled(config);

        if (unavailable)
        {
            ConfigAvailability.enforceLock(config);
        }

        this.controlsDisabled = failed || unavailable;

        IConfigBase companion = ink.xiuming.xtweak.options.ConfigCompanion.valueOf(config);

        if (companion != null)
        {
            this.addModeAndValueRow(x, y, labelWidth, configWidth, config, companion);

            if (this.controlsDisabled)
            {
                this.disableRowControls();
            }

            return;
        }

        if (config instanceof ConfigGroup group)
        {
            this.addGroupRow(x, y, labelWidth, group);

            return;
        }

        if (config instanceof ConfigCurve curve)
        {
            this.addCurveRow(x, y, labelWidth, configWidth, curve);

            return;
        }

        if (config instanceof ConfigActionButton button)
        {
            this.addActionRow(x, y, labelWidth, configWidth, button);

            return;
        }

        boolean collapsible = isCollapsible(config);
        boolean keybindRow = config instanceof ConfigBooleanHotkeyed;
        boolean reserve = collapsible || keybindRow;
        int space = reserve ? RESERVE : 0;

        super.addConfigOption(x, y, labelWidth + space, Math.max(40, configWidth - space), config);

        
        if (isRainbowRow(config))
        {
            this.replaceLabelWithRainbow(x, y, labelWidth + space, config.getConfigGuiDisplayName());
        }

        if (collapsible)
        {
            this.addExpansionButton(x, y, labelWidth, (IConfigWithSettings) config);
        }
        else if (keybindRow)
        {
            this.extendLeftmostBooleanButton();
        }


        if (this.controlsDisabled)
        {
            this.disableRowControls();
        }
    }

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        IConfigBase config = this.wrapper.getConfig();

        if (ConfigUiLayout.isEditMode())
        {
            if (config != null)
            {
                if (click.button() == 1 && this.isLabelHit(click))
                {
                    if (this.listWidget != null && this.listWidget.getGuiParent() instanceof XTweakConfigGui gui)
                    {
                        gui.openContextMenu(config, (int) click.x(), (int) click.y());
                    }
                }
                else if (click.button() == 0)
                {
                    ConfigUiLayout.beginDrag(config);
                }
            }

            return true;
        }

        if (this.controlsDisabled)
        {
            return this.clickFavoritesButton(click, doubleClick) || this.clickExpansionArrow(click, doubleClick);
        }

        
        
        if (click.button() == 0 && this.clickExpansionArrow(click, doubleClick))
        {
            return true;
        }

        
        if (this.wrapper.getConfig() instanceof ConfigActionButton actionButton
                && "crashTest".equals(actionButton.getName())
                && click.button() == 0)
        {
            actionButton.runAction();
            return true;
        }

        return super.onMouseClicked(click, doubleClick);
    }

    
    public boolean isBlankRightOfControls(double mouseX, double mouseY)
    {
        if (mouseX < this.getX() || mouseX >= this.getX() + this.getWidth()
                || mouseY < this.getY() || mouseY >= this.getY() + this.getHeight())
        {
            return false;
        }

        int right = this.getX();

        for (WidgetBase widget : this.subWidgets)
        {
            right = Math.max(right, widget.getX() + widget.getWidth());
        }

        return mouseX > right + 2;
    }

    private boolean isLabelHit(MouseButtonEvent click)
    {
        return click.x() >= this.getX()
                && click.x() < this.getX() + Math.max(80, this.getWidth() * 0.62)
                && click.y() >= this.getY()
                && click.y() < this.getY() + this.getHeight();
    }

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
        }
    }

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
        }
    }

    private void addModeAndValueRow(int x, int y, int labelWidth, int configWidth,
            IConfigBase mode, IConfigBase value)
    {
        this.addLabel(x, y + 7, labelWidth, 8, -1, mode.getConfigGuiDisplayName());

        String comment = ink.xiuming.xtweak.requirements.FeatureRequirements.hoverInfo(this.host, mode);

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, y + 5, labelWidth, 12, comment);
        }

        int controlsX = x + labelWidth + LABEL_GAP;
        int gap = 6;
        boolean valueDisabled = ink.xiuming.xtweak.options.ConfigAvailability.isDisabled(value);
        
        
        boolean plainValue = value == ink.xiuming.xtweak.config.XTweakConfigs.Features.SHULKER_PRE_SUPPLY_THRESHOLD;
        int toggleWidth = valueDisabled || plainValue ? 0 : 22;
        int modeWidth = this.modeWidthOf(mode, configWidth);
        int valueWidth = Math.max(50, configWidth - modeWidth - gap - toggleWidth);
        int valueX = controlsX + modeWidth + gap;
        int toggleX = valueX + valueWidth + 2;
        int resetX = controlsX + configWidth + 2;

        fi.dy.masa.malilib.gui.button.ConfigButtonOptionList optionButton = null;

        if (mode instanceof fi.dy.masa.malilib.config.IConfigOptionList optionList)
        {
            optionButton = new fi.dy.masa.malilib.gui.button.ConfigButtonOptionList(
                    controlsX, y, modeWidth, ROW_HEIGHT, optionList);
        }

        ButtonGeneric reset = this.addModeValueReset(resetX, y, mode, value);

        if (valueDisabled)
        {
            ink.xiuming.xtweak.options.ConfigAvailability.enforceLock(value);

            if (optionButton != null)
            {
                this.addButton(optionButton,
                        (btn, mouseButton) -> reset.setEnabled(isModified(mode) || isModified(value)));
            }

            String shown = value instanceof fi.dy.masa.malilib.config.IStringRepresentable representable
                    ? representable.getStringValue()
                    : value.getName();

            if (value == ink.xiuming.xtweak.config.XTweakConfigs.Features.SHULKER_PRE_SUPPLY_THRESHOLD
                    && mode == ink.xiuming.xtweak.config.XTweakConfigs.Features.SHULKER_PRE_SUPPLY_MODE)
            {
                shown = String.valueOf(ink.xiuming.xtweak.feature.PreSupplyDynamics.currentThreshold());
            }

            ButtonGeneric gray = new ButtonGeneric(valueX, y, valueWidth, ROW_HEIGHT, shown);
            gray.setEnabled(false);
            this.addButton(gray, (btn, mouseButton) ->
            {
            });

            return;
        }

        fi.dy.masa.malilib.config.IConfigSlider slider =
                value instanceof fi.dy.masa.malilib.config.IConfigSlider candidate ? candidate : null;
        boolean useSlider = slider != null;

        if (plainValue && value instanceof fi.dy.masa.malilib.config.IConfigValue configValue)
        {
            if (optionButton != null)
            {
                this.addButton(optionButton,
                        (btn, mouseButton) -> reset.setEnabled(isModified(mode) || isModified(value)));
            }

            GuiTextFieldGeneric field = this.createTextField(valueX, y + 1, valueWidth, ROW_HEIGHT - 3);
            field.setMaxLength(this.maxTextfieldTextLength);
            field.setValue(configValue.getStringValue());

            this.addTextField(field,
                    new fi.dy.masa.malilib.config.gui.ConfigOptionChangeListenerTextField(
                            configValue, field, reset));
        }
        else if (useSlider)
        {
            if (optionButton != null)
            {
                this.addButton(optionButton,
                        (btn, mouseButton) -> reset.setEnabled(isModified(mode) || isModified(value)));
            }

            fi.dy.masa.malilib.gui.interfaces.ISliderCallback callback = sliderCallbackOf(value, reset);

            if (callback != null)
            {
                this.addWidget(new fi.dy.masa.malilib.gui.widgets.WidgetSlider(
                        valueX, y, valueWidth, ROW_HEIGHT, callback));
            }
        }
        else if (value instanceof fi.dy.masa.malilib.config.IConfigValue configValue)
        {
            if (optionButton != null)
            {
                this.addButton(optionButton,
                        (btn, mouseButton) -> reset.setEnabled(isModified(mode) || isModified(value)));
            }

            GuiTextFieldGeneric field = this.createTextField(valueX, y + 1,
                    Math.max(20, valueWidth - 4), ROW_HEIGHT - 3);
            field.setMaxLength(this.maxTextfieldTextLength);
            field.setValue(configValue.getStringValue());

            this.addTextField(field,
                    new fi.dy.masa.malilib.config.gui.ConfigOptionChangeListenerTextField(
                            configValue, field, reset));
        }

        if (slider != null && plainValue == false)
        {
            fi.dy.masa.malilib.gui.interfaces.IGuiIcon icon = useSlider
                    ? fi.dy.masa.malilib.gui.MaLiLibIcons.BTN_TXTFIELD
                    : fi.dy.masa.malilib.gui.MaLiLibIcons.BTN_SLIDER;
            ButtonGeneric toggle = new ButtonGeneric(toggleX, y + 2, icon);

            this.addButton(toggle, (btn, mouseButton) ->
            {
                slider.toggleUseSlider();

                if (this.parent != null)
                {
                    this.parent.refreshEntries();
                }
            });
        }
    }

    private ButtonGeneric addModeValueReset(int resetX, int y, IConfigBase mode, IConfigBase value)
    {
        ModeValueResetButton reset = new ModeValueResetButton(resetX, y, mode, value);
        reset.setEnabled(false);

        this.addButton(reset, (btn, mouseButton) ->
        {
            resetToDefault(mode);
            resetToDefault(value);
            reset.setEnabled(false);

            if (this.parent != null)
            {
                this.parent.refreshEntries();
            }
        });

        return reset;
    }

    private static final class ModeValueResetButton extends ButtonGeneric
    {
        private final IConfigBase mode;
        private final IConfigBase value;

        ModeValueResetButton(int x, int y, IConfigBase mode, IConfigBase value)
        {
            super(x, y, -1, ROW_HEIGHT, StringUtils.translate("malilib.gui.button.reset.caps"));

            this.mode = mode;
            this.value = value;
        }

        @Override
        public void setEnabled(boolean enabled)
        {
            super.setEnabled(enabled || isModified(this.mode) || isModified(this.value));
        }
    }

    private static boolean isModified(IConfigBase config)
    {
        return config instanceof fi.dy.masa.malilib.config.IConfigResettable resettable
                && resettable.isModified();
    }

    private static void resetToDefault(IConfigBase config)
    {
        if (config instanceof fi.dy.masa.malilib.config.IConfigResettable resettable)
        {
            resettable.resetToDefault();
        }
    }

    private int modeWidthOf(IConfigBase mode, int configWidth)
    {
        int text = 0;

        if (mode instanceof fi.dy.masa.malilib.config.IConfigOptionList optionList)
        {
            try
            {
                text = this.getStringWidth(optionList.getOptionListValue().getDisplayName());
            }
            catch (Throwable ignored)
            {
            }
        }

        int wanted = Math.max(56, text + 24);

        return Math.min(wanted, Math.max(56, configWidth / 2));
    }

    private static fi.dy.masa.malilib.gui.interfaces.ISliderCallback sliderCallbackOf(IConfigBase value,
            ButtonBase reset)
    {
        return switch (value)
        {
            case fi.dy.masa.malilib.config.IConfigDouble config ->
                    new fi.dy.masa.malilib.config.gui.SliderCallbackDouble(config, reset);
            case fi.dy.masa.malilib.config.IConfigFloat config ->
                    new fi.dy.masa.malilib.config.gui.SliderCallbackFloat(config, reset);
            case fi.dy.masa.malilib.config.IConfigInteger config ->
                    new fi.dy.masa.malilib.config.gui.SliderCallbackInteger(config, reset);
            default -> null;
        };
    }

    private void addCurveRow(int x, int y, int labelWidth, int configWidth, ConfigCurve curve)
    {
        this.addLabel(x, y + 7, labelWidth + RESERVE, 8, -1, curve.getConfigGuiDisplayName());

        String comment = ink.xiuming.xtweak.requirements.FeatureRequirements.hoverInfo(this.host, curve);

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, y + 5, labelWidth, 12, comment);
        }

        this.addExpansionButton(x, y, labelWidth, curve);

        if (curve.isExpanded())
        {
            int graphX = x + 16;
            int graphY = y + 22;
            int graphWidth = Math.min(260, Math.max(40, this.width - 16));
            int graphHeight = Math.max(30, this.height - 22);

            this.addWidget(new CurveInlineWidget(graphX, graphY, graphWidth, graphHeight, curve));
        }
    }

    private void addGroupRow(int x, int y, int labelWidth, ConfigGroup group)
    {

        this.addLabel(x, y + 7, labelWidth + RESERVE, 8, -1, group.getConfigGuiDisplayName());

        String comment = ink.xiuming.xtweak.requirements.FeatureRequirements.hoverInfo(this.host, group);

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, y + 5, labelWidth, 12, comment);
        }

        this.addExpansionButton(x, y, labelWidth, group);
    }

    
    private static final class RainbowLabel extends fi.dy.masa.malilib.gui.widgets.WidgetLabel
    {
        RainbowLabel(int x, int y, int width, int height, String text)
        {
            super(x, y, width, height, -1, text);
        }

        @Override
        protected void drawText(fi.dy.masa.malilib.render.GuiContext context)
        {
            final float baseHue = (System.currentTimeMillis() % 4000L) / 4000.0F;
            final net.minecraft.client.gui.Font font = context.fontRenderer();
            int index = 0;

            for (int i = 0; i < this.labels.size(); i++)
            {
                final String line = this.labels.get(i);
                int cursorX = this.getX();

                if (this.centered)
                {
                    cursorX = this.getX() + (this.getWidth() - font.width(line)) / 2;
                }

                final int lineY = this.getY() + i * 9;

                for (int j = 0; j < line.length(); )
                {
                    final int codePoint = line.codePointAt(j);
                    final String glyph = new String(Character.toChars(codePoint));
                    
                    final float hue = (baseHue + index * 0.035F) % 1.0F;
                    final int color = 0xFF000000
                            | net.minecraft.util.Mth.hsvToRgb(hue, 0.85F, 1.0F);

                    context.drawString(font, glyph, cursorX, lineY, color, false);
                    cursorX += font.width(glyph);
                    ++index;
                    j += Character.charCount(codePoint);
                }
            }
        }
    }

    
    private static boolean isRainbowRow(IConfigBase config)
    {
        if (config == null)
        {
            return false;
        }

        String name = config.getName();

        return name.startsWith("crashTest")
                || name.startsWith("mixinSelfCheck")
                || name.startsWith("blockHighlight");
    }

    
    private void replaceLabelWithRainbow(int x, int y, int width, String text)
    {
        int labelX = x;
        int labelY = y + 7;
        int labelWidth = width;

        for (int i = this.subWidgets.size() - 1; i >= 0; --i)
        {
            WidgetBase widget = this.subWidgets.get(i);

            if (widget.getClass() == fi.dy.masa.malilib.gui.widgets.WidgetLabel.class
                    && widget.getX() == x
                    && widget.getY() >= y && widget.getY() <= y + 12)
            {
                labelX = widget.getX();
                labelY = widget.getY();
                labelWidth = widget.getWidth();
                this.subWidgets.remove(i);
                break;
            }
        }

        this.addWidget(new RainbowLabel(labelX, labelY, labelWidth, 8, text));
    }

    private void addActionRow(int x, int y, int labelWidth, int configWidth, ConfigActionButton button)
    {
        boolean reserve = isCollapsible(button);
        int space = reserve ? RESERVE : 0;

        if (isRainbowRow(button))
        {
            this.addWidget(new RainbowLabel(x, y + 7, labelWidth + space, 8, button.getConfigGuiDisplayName()));
        }
        else
        {
            this.addLabel(x, y + 7, labelWidth + space, 8, -1, button.getConfigGuiDisplayName());
        }

        String comment = ink.xiuming.xtweak.requirements.FeatureRequirements.hoverInfo(this.host, button);

        if (comment != null && comment.isEmpty() == false)
        {
            this.addConfigComment(x, y + 5, labelWidth, 12, comment);
        }

        int resetWidth = this.getStringWidth(StringUtils.translate("malilib.gui.button.reset.caps"));
        int buttonX = x + labelWidth + space + LABEL_GAP;
        int resetButtonWidth = resetWidth + 10;
        int buttonWidth = Math.max(40, configWidth + 2 + resetButtonWidth - space);
        ButtonGeneric actionButton = new ButtonGeneric(buttonX, y + 1, buttonWidth, Math.min(ROW_HEIGHT, 20),
                StringUtils.translate(button.getButtonLabelKey()));

        this.addButton(actionButton, (btn, mouseButton) ->
        {
            button.runAction();

            if (this.parent != null)
            {
                this.parent.refreshEntries();
            }
        });

        if (reserve)
        {
            this.addExpansionButton(x, y, labelWidth, button);
        }

        
        if (ink.xiuming.xtweak.options.ConfigFavorites.isEnabled()
                && Minecraft.getInstance().screen instanceof GuiConfigsBase gui
                && gui instanceof ink.xiuming.xtweak.gui.IFavoritesScreen favoritesScreen
                && favoritesScreen.xtweak$isChildConfig(button.getName()) == false)
        {
            int favoriteX = x + labelWidth + configWidth + 25 + resetWidth;
            this.addWidget(new XTweakFavoritesButton(favoriteX, y + 3, gui.getModId(), button));
        }

        if (this.controlsDisabled)
        {
            this.disableRowControls();
        }
    }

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
        return config instanceof ConfigCurve
                || (config instanceof IConfigWithSettings group && group.getSubSettings().isEmpty() == false);
    }

    private void addExpansionButton(int x, int y, int labelWidth, IConfigWithSettings group)
    {
        boolean expanded = group.isExpanded();
        MaLiLibIcons icon = expanded ? MaLiLibIcons.ARROW_UP : MaLiLibIcons.ARROW_DOWN;
        String hover = StringUtils.translate(expanded ? "xtweak.gui.button.collapse" : "xtweak.gui.button.expand");

        int buttonX = x + labelWidth + LABEL_GAP;
        int buttonY = y + 1;

        ButtonGeneric button = new XTweakIconButton(buttonX, buttonY, BUTTON_SIZE, Math.min(ROW_HEIGHT, BUTTON_SIZE), icon, hover);
        button.setIconAlignment(LeftRight.CENTER);

        this.addButton(button, (btn, mouseButton) ->
        {
            
            
            if (group.isExpanded() && this.listWidget != null && this.listWidget.beginCollapse(group))
            {
                return;
            }

            group.toggleExpanded();

            
            SmoothMotion.markStructureChange(SmoothMotion.CHANGE_EXPAND);

            if (this.parent != null)
            {
                this.parent.refreshEntries();
            }
        });
    }

    @Override
    public void render(GuiContext context, int mouseX, int mouseY, boolean selected)
    {
        if (ConfigUiLayout.isDragging() && ConfigUiLayout.dragging() == this.wrapper.getConfig())
        {
            return;
        }

        final IConfigBase config = this.wrapper == null ? null : this.wrapper.getConfig();
        final String name = config == null ? null : config.getName();

        int clipHeight = -1;
        double offsetX = 0.0D;
        double offsetY = 0.0D;

        
        try
        {
            if (name != null && SmoothMotion.enabled())
            {
                
                clipHeight = SmoothMotion.rowClip(name);

                if (clipHeight != 0)
                {
                    offsetX = SmoothMotion.rowOffsetX(name);
                    offsetY = SmoothMotion.rowOffsetY(name, this.getY());
                }
            }
        }
        catch (Throwable ignored)
        {
            clipHeight = -1;
            offsetX = 0.0D;
            offsetY = 0.0D;
        }

        if (clipHeight == 0)
        {
            return;
        }

        if (clipHeight > 0)
        {
            
            context.enableScissor(this.getX(), this.getY(),
                    this.getX() + this.getWidth(), this.getY() + clipHeight);
        }

        
        
        try
        {
            if (offsetX == 0.0D && offsetY == 0.0D)
            {
                super.render(context, mouseX, mouseY, selected);
            }
            else
            {
                
                final org.joml.Matrix3x2fStack pose = context.pose();
                pose.pushMatrix();
                pose.translate((float) offsetX, (float) offsetY);
                super.render(context, mouseX, mouseY, selected);
                pose.popMatrix();
            }
        }
        finally
        {
            if (clipHeight > 0)
            {
                context.disableScissor();
            }
        }
    }
}
