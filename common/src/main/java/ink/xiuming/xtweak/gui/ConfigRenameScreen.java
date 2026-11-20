package ink.xiuming.xtweak.gui;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.options.ConfigUiLayout;
import ink.xiuming.xtweak.requirements.FeatureRequirements;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 在游戏内修改单个配置项的显示名与 Tooltip。 */
public final class ConfigRenameScreen extends Screen
{
    private final Screen parent;
    private final IConfigBase config;
    private EditBox nameField;
    private MultiLineEditBox tooltipField;
    private boolean resetPending;

    public ConfigRenameScreen(Screen parent, IConfigBase config)
    {
        super(Component.translatable("xtweak.config.rename.title"));
        this.parent = parent;
        this.config = config;
    }

    @Override
    protected void init()
    {
        int left = this.width / 2 - 160;
        int top = this.height / 2 - 100;

        this.nameField = new EditBox(this.font, left, top + 24, 320, 20,
                Component.translatable("xtweak.config.rename.nameHint"));
        this.nameField.setMaxLength(120);
        String name = ConfigUiLayout.customName(this.config);
        this.nameField.setValue(name == null ? ConfigUiLayout.originalName(this.config) : name);
        this.nameField.setResponder(value -> this.resetPending = false);
        this.addRenderableWidget(this.nameField);

        String tooltip = ConfigUiLayout.customTooltip(this.config);

        if (tooltip == null)
        {
            tooltip = FeatureRequirements.originalHoverInfo(this.config);
        }

        if (tooltip == null)
        {
            tooltip = "";
        }

        this.tooltipField = MultiLineEditBox.builder()
                .setX(left)
                .setY(top + 66)
                .setPlaceholder(Component.translatable("xtweak.config.rename.tooltipHint"))
                .setShowBackground(true)
                .setShowDecorations(true)
                .build(this.font, 320, 94, Component.translatable("xtweak.config.rename.tooltip"));
        this.tooltipField.setCharacterLimit(2048);
        this.tooltipField.setValue(tooltip.replace("\\n", "\n"));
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
            ConfigUiLayout.resetCustomText(this.config);
        }
        else
        {
            String name = this.nameField == null ? "" : this.nameField.getValue();
            String tooltip = this.tooltipField == null ? "" : this.tooltipField.getValue();
            ConfigUiLayout.setCustomText(this.config, name, tooltip);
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
            this.nameField.setValue(ConfigUiLayout.originalName(this.config));
        }

        if (this.tooltipField != null)
        {
            String tooltip = FeatureRequirements.originalHoverInfo(this.config);
            this.tooltipField.setValue(tooltip == null ? "" : tooltip.replace("\\n", "\n"));
        }

        this.resetPending = true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        super.render(graphics, mouseX, mouseY, partialTick);

        int left = this.width / 2 - 160;
        int top = this.height / 2 - 100;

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
