package ink.xiuming.xtweak.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.options.CrossModEdit;

/** 其他 Malilib 配置页面的改名 / Tooltip 编辑框，布局与 X-Tweak 原生一致。 */
public final class CrossModRenameScreen extends Screen
{
    private final Screen parent;
    private final String page;
    private final IConfigBase config;
    private EditBox nameField;
    private MultiLineEditBox tooltipField;
    private boolean resetPending;

    public CrossModRenameScreen(Screen parent, String page, IConfigBase config)
    {
        super(Component.translatable("xtweak.crossmod.title"));
        this.parent = parent;
        this.page = page;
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
        String name = CrossModEdit.displayName(this.page, this.config);
        this.nameField.setValue(name == null ? CrossModEdit.originalName(this.config) : name);
        this.nameField.setResponder(value -> this.resetPending = false);
        this.addRenderableWidget(this.nameField);

        String tooltip = this.originalTooltip();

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

    /** 取界面实际显示的 Tooltip：优先本页的 HoverInfoProvider（LPCTools 用这个），再退回原文。 */
    private String originalTooltip()
    {
        String custom = CrossModEdit.tooltip(this.page, this.config);

        if (custom != null)
        {
            return custom.replace("\\n", "\n");
        }

        String translated = CrossModEdit.translatedComment(this.config);

        if (translated != null)
        {
            return translated.replace("\\n", "\n");
        }

        if (this.parent instanceof fi.dy.masa.malilib.gui.interfaces.IConfigGui gui)
        {
            fi.dy.masa.malilib.gui.interfaces.IConfigInfoProvider provider = gui.getHoverInfoProvider();

            if (provider != null)
            {
                try
                {
                    String info = provider.getHoverInfo(this.config);

                    // 有的模组把 Tooltip 提供器实现成"返回名字"，这种情况不要用。
                    if (info != null && info.isBlank() == false
                            && info.equals(CrossModEdit.originalName(this.config)) == false)
                    {
                        return info.replace("\\n", "\n");
                    }
                }
                catch (Throwable ignored)
                {
                }
            }
        }

        String raw = CrossModEdit.rawComment(this.config);

        if (raw != null && raw.isBlank() == false)
        {
            return raw.replace("\\n", "\n");
        }

        String fallback = CrossModEdit.originalTooltip(this.config);
        return fallback == null ? "" : fallback.replace("\\n", "\n");
    }

    private void save()
    {
        if (this.resetPending)
        {
            CrossModEdit.resetText(this.page, this.config);
        }
        else
        {
            String name = this.nameField == null ? "" : this.nameField.getValue();
            String tooltip = this.tooltipField == null ? "" : this.tooltipField.getValue();
            CrossModEdit.setText(this.page, this.config, name, tooltip);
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
            this.nameField.setValue(CrossModEdit.originalName(this.config));
        }

        if (this.tooltipField != null)
        {
            this.tooltipField.setValue(this.originalTooltip());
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
