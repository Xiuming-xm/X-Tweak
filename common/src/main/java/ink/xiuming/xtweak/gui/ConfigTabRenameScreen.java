package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.options.ConfigUiLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 在游戏内修改顶部「分类」的显示名与 Tooltip（编辑模式下右键分类页打开）。 */
public final class ConfigTabRenameScreen extends Screen
{
    private final Screen parent;
    private final ConfigGuiTab tab;
    private EditBox nameField;
    private MultiLineEditBox tooltipField;
    private boolean resetPending;

    public ConfigTabRenameScreen(Screen parent, ConfigGuiTab tab)
    {
        super(Component.translatable("xtweak.config.rename.title"));
        this.parent = parent;
        this.tab = tab;
    }

    @Override
    protected void init()
    {
        final int left = this.width / 2 - 160;
        final int top = this.height / 2 - 100;

        this.nameField = new EditBox(this.font, left, top + 24, 320, 20,
                Component.translatable("xtweak.config.rename.nameHint"));
        this.nameField.setMaxLength(120);
        final String custom = ConfigUiLayout.customTabName(this.tab.name());
        this.nameField.setValue(custom == null ? this.tab.getDefaultDisplayName() : custom);
        this.nameField.setResponder(value -> this.resetPending = false);
        this.addRenderableWidget(this.nameField);

        final String customTooltip = ConfigUiLayout.customTabTooltip(this.tab.name());
        final String tooltip = customTooltip == null ? "" : customTooltip.replace("\\n", "\n");

        this.tooltipField = MultiLineEditBox.builder()
                .setX(left)
                .setY(top + 66)
                .setPlaceholder(Component.translatable("xtweak.config.rename.tooltipHint"))
                .setShowBackground(true)
                .setShowDecorations(true)
                .build(this.font, 320, 94, Component.translatable("xtweak.config.rename.tooltip"));
        this.tooltipField.setCharacterLimit(2048);
        this.tooltipField.setValue(tooltip);
        this.tooltipField.setValueListener(value -> this.resetPending = false);
        this.addRenderableWidget(this.tooltipField);

        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.config.rename.save"),
                        button -> this.save())
                .bounds(left, top + 172, 72, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.config.rename.clear"),
                        button -> this.clear())
                .bounds(left + 78, top + 172, 72, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.config.rename.reset"),
                        button -> this.reset())
                .bounds(left + 156, top + 172, 84, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.config.rename.cancel"),
                        button -> this.minecraft.setScreen(this.parent))
                .bounds(left + 246, top + 172, 74, 20).build());
    }

    private void save()
    {
        if (this.resetPending)
        {
            ConfigUiLayout.setCustomTabText(this.tab.name(), "", "");
        }
        else
        {
            final String name = this.nameField == null ? "" : this.nameField.getValue();
            final String tooltip = this.tooltipField == null ? "" : this.tooltipField.getValue();
            ConfigUiLayout.setCustomTabText(this.tab.name(), name, tooltip);
        }

        this.minecraft.setScreen(this.parent);
    }

    private void clear()
    {
        this.resetPending = false;

        if (this.nameField != null)
        {
            this.nameField.setValue("");
        }

        if (this.tooltipField != null)
        {
            this.tooltipField.setValue("");
        }
    }

    private void reset()
    {
        if (this.nameField != null)
        {
            this.nameField.setValue(this.tab.getDefaultDisplayName());
        }

        if (this.tooltipField != null)
        {
            this.tooltipField.setValue("");
        }

        this.resetPending = true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        super.render(graphics, mouseX, mouseY, partialTick);

        final int left = this.width / 2 - 160;
        final int top = this.height / 2 - 100;

        graphics.drawCenteredString(this.font, this.title, this.width / 2, top - 12, 0xFFFFFFFF);
        graphics.drawString(this.font,
                Component.translatable("xtweak.config.rename.name").getString(),
                left, top + 10, 0xFFAAAAAA, false);
        graphics.drawString(this.font,
                Component.translatable("xtweak.config.rename.tooltip").getString(),
                left, top + 52, 0xFFAAAAAA, false);
        graphics.drawString(this.font,
                Component.translatable("xtweak.config.rename.hint").getString(),
                left, top + 198, 0xFF888888, false);
    }

    @Override
    public void onClose()
    {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
