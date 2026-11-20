package ink.xiuming.xtweak.gui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import ink.xiuming.xtweak.api.PluginHandle;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.feature.ConfigProfileManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 导出配置：基础配置必选，插件配置逐项勾选；导出后在档案列表里生成一个档案。 */
public final class ConfigExportScreen extends Screen
{
    private static final int ROW_HEIGHT = 22;
    private static final int LIST_WIDTH = 340;

    private final Screen parent;
    private final List<PluginHandle> plugins = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private int scroll;
    private String status;
    private EditBox nameField;
    private boolean includeCrossMod = true;

    public ConfigExportScreen(Screen parent)
    {
        super(Component.translatable("xtweak.screen.export.title"));
        this.parent = parent;
    }

    @Override
    protected void init()
    {
        final int left = Math.max(10, this.width / 2 - LIST_WIDTH / 2 - 120);
        final int top = 46;
        final int bottom = this.height - 32;

        if (this.plugins.isEmpty())
        {
            for (PluginHandle handle : XtweakPlugins.handles())
            {
                if (handle.hasError() == false && XtweakPlugins.pluginConfigPath(handle.id()) != null)
                {
                    this.plugins.add(handle);
                }
            }
        }

        this.nameField = new EditBox(this.font, left, top, 240, 20,
                Component.translatable("xtweak.screen.export.name"));
        this.nameField.setMaxLength(48);
        this.nameField.setValue("导出-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        this.addRenderableWidget(this.nameField);

        final int listRight = left + LIST_WIDTH + 120;
        final int buttonsStart = listRight - 294;

        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.export.confirm"),
                        button -> this.doExport())
                .bounds(buttonsStart, bottom, 84, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.export.all"),
                        button -> this.selectAll(true))
                .bounds(buttonsStart + 90, bottom, 64, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.export.none"),
                        button -> this.selectAll(false))
                .bounds(buttonsStart + 158, bottom, 64, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.export.cancel"),
                        button -> this.minecraft.setScreen(this.parent))
                .bounds(buttonsStart + 226, bottom, 68, 20).build());

        final int crossY = top + 44;
        this.addRenderableWidget(Button.builder(
                        Component.translatable("xtweak.screen.export.crossMod",
                                Component.translatable(this.includeCrossMod
                                        ? "xtweak.screen.export.on" : "xtweak.screen.export.off")),
                        button ->
                        {
                            this.includeCrossMod = !this.includeCrossMod;
                            this.rebuildWidgets();
                        })
                .bounds(left, crossY, LIST_WIDTH + 120, 18).build());

        final int listTop = top + 66;
        final int maxRows = Math.max(1, (bottom - 8 - listTop) / ROW_HEIGHT);
        this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, this.plugins.size() - maxRows)));

        for (int i = 0; i < maxRows; i++)
        {
            final int index = this.scroll + i;

            if (index >= this.plugins.size())
            {
                break;
            }

            final PluginHandle handle = this.plugins.get(index);
            final String label = (this.selected.contains(handle.id()) ? "✓ " : "   ")
                    + handle.displayName() + " (" + handle.id() + ")";

            this.addRenderableWidget(Button.builder(Component.literal(label),
                            button -> this.toggle(handle.id()))
                    .bounds(left, listTop + i * ROW_HEIGHT, LIST_WIDTH + 120, 18).build());
        }
    }

    private void toggle(String id)
    {
        if (this.selected.remove(id) == false)
        {
            this.selected.add(id);
        }

        this.rebuildWidgets();
    }

    private void selectAll(boolean select)
    {
        this.selected.clear();

        if (select)
        {
            for (PluginHandle handle : this.plugins)
            {
                this.selected.add(handle.id());
            }
        }

        this.rebuildWidgets();
    }

    private void doExport()
    {
        final String name = this.nameField == null ? "" : this.nameField.getValue();

        if (ConfigProfileManager.exportWithSelection(name, this.selected, this.includeCrossMod))
        {
            final String created = ConfigProfileManager.sanitize(name);
            this.minecraft.setScreen(new ConfigProfilesScreen(
                    Component.translatable("xtweak.screen.export.done", created).getString()));
        }
        else
        {
            this.status = Component.translatable("xtweak.screen.export.failed").getString();
            this.rebuildWidgets();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY)
    {
        final int listTop = 90;
        final int bottom = this.height - 32;
        final int maxRows = Math.max(1, (bottom - 8 - listTop) / ROW_HEIGHT);
        final int maxScroll = Math.max(0, this.plugins.size() - maxRows);

        if (maxScroll > 0)
        {
            this.scroll = Math.max(0, Math.min(maxScroll, this.scroll - (int) Math.signum(scrollY)));
            this.rebuildWidgets();
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        super.render(graphics, mouseX, mouseY, partialTick);

        final int left = Math.max(10, this.width / 2 - LIST_WIDTH / 2 - 120);
        final int top = 46;
        final int bottom = this.height - 32;
        final int listTop = top + 66;

        graphics.drawCenteredString(this.font, this.title, this.width / 2, 16, 0xFFFFFFFF);
        graphics.drawString(this.font,
                Component.translatable("xtweak.screen.export.name").getString(), left, top - 12, 0xFFAAAAAA, false);
        // 放在「导出名称」输入框下面、「关联其他…」按钮上面，避免和按钮重叠。
        graphics.drawString(this.font,
                Component.translatable("xtweak.screen.export.base").getString(), left, top + 32, 0xFFE8E8A8, false);

        if (this.plugins.isEmpty())
        {
            graphics.drawString(this.font,
                    Component.translatable("xtweak.screen.export.noPlugins").getString(),
                    left, listTop - 2, 0xFF909090, false);
        }

        if (this.status != null)
        {
            graphics.drawCenteredString(this.font, this.status, this.width / 2, bottom - 12, 0xFF9ACFE8);
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
