package ink.xiuming.xtweak.gui;

import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import ink.xiuming.xtweak.feature.ConfigProfileManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ConfigProfilesScreen extends Screen
{
    private static final int ROW_HEIGHT = 24;
    private static final int LIST_WIDTH = 400;

    private List<String> profiles = List.of();
    private int scroll;
    private String status;
    private final String initialStatus;

    public ConfigProfilesScreen()
    {
        this(null);
    }

    public ConfigProfilesScreen(String initialStatus)
    {
        super(Component.translatable("xtweak.screen.profiles.title"));
        this.initialStatus = initialStatus;
    }

    @Override
    protected void init()
    {
        this.profiles = ConfigProfileManager.listProfiles();
        final int left = Math.max(10, this.width / 2 - LIST_WIDTH / 2);
        final int bottom = this.height - 32;
        if (this.initialStatus != null)
        {
            this.status = this.initialStatus;
        }
        else if (this.status == null)
        {
            this.status = Component.translatable("xtweak.screen.profiles.dropHint").getString();
        }

        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.profiles.saveCurrent"),
                button -> this.minecraft.setScreen(new ConfigExportScreen(this)))
                .bounds(left, bottom, 128, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.profiles.openFolder"),
                button -> ConfigProfileManager.openProfilesDirectory())
                .bounds(left + 134, bottom, 128, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.profiles.done"),
                button -> this.minecraft.setScreen(new XTweakConfigGui()))
                .bounds(left + 268, bottom, 132, 20).build());

        final int top = 40;
        final int maxRows = Math.max(1, (bottom - 8 - top) / ROW_HEIGHT);
        this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, this.profiles.size() - maxRows)));

        for (int i = 0; i < maxRows; i++)
        {
            final int index = this.scroll + i;

            if (index >= this.profiles.size())
            {
                break;
            }

            final String name = this.profiles.get(index);
            final int rowY = top + i * ROW_HEIGHT;

            this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.profiles.apply"),
                    button -> applyProfile(name))
                    .bounds(left + LIST_WIDTH - 112, rowY, 50, 18).build());
            this.addRenderableWidget(Button.builder(Component.translatable("xtweak.screen.profiles.delete"),
                    button -> deleteProfile(name))
                    .bounds(left + LIST_WIDTH - 56, rowY, 50, 18).build());
        }
    }

    @Override
    public void onFilesDrop(List<Path> paths)
    {
        int imported = 0;

        for (final Path path : paths)
        {
            try
            {
                final String fileName = path.getFileName().toString();

                if (fileName.endsWith(".json") == false)
                {
                    continue;
                }

                Files.createDirectories(ConfigProfileManager.importsDirectory());
                final Path staged = ConfigProfileManager.importsDirectory().resolve(fileName);
                Files.copy(path, staged, StandardCopyOption.REPLACE_EXISTING);

                if (ConfigProfileManager.importProfile(fileName) != null)
                {
                    imported++;
                }
            }
            catch (Exception ignored)
            {
            }
        }

        if (imported > 0)
        {
            this.status = Component.translatable("xtweak.screen.profiles.imported", imported).getString();
        }
        else
        {
            this.status = Component.translatable("xtweak.screen.profiles.failed").getString();
        }

        this.rebuildWidgets();
    }

    private void saveProfile(String name)
    {
        this.status = ConfigProfileManager.saveCurrent(name)
                ? Component.translatable("xtweak.screen.profiles.saved", name).getString()
                : Component.translatable("xtweak.screen.profiles.failed").getString();
        this.rebuildWidgets();
    }

    private void applyProfile(String name)
    {
        this.status = ConfigProfileManager.apply(name)
                ? Component.translatable("xtweak.screen.profiles.applied", name).getString()
                : Component.translatable("xtweak.screen.profiles.failed").getString();
        this.rebuildWidgets();
    }

    private void deleteProfile(String name)
    {
        this.status = ConfigProfileManager.delete(name)
                ? Component.translatable("xtweak.screen.profiles.deleted", name).getString()
                : Component.translatable("xtweak.screen.profiles.failed").getString();
        this.rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY)
    {
        final int top = 40;
        final int bottom = this.height - 32;
        final int maxRows = Math.max(1, (bottom - 8 - top) / ROW_HEIGHT);
        final int maxScroll = Math.max(0, this.profiles.size() - maxRows);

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
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 16, 0xFFFFFFFF);

        final int left = Math.max(10, this.width / 2 - LIST_WIDTH / 2);
        final int top = 40;
        final int bottom = this.height - 32;
        final int maxRows = Math.max(1, (bottom - 8 - top) / ROW_HEIGHT);

        if (this.profiles.isEmpty())
        {
            graphics.drawCenteredString(this.font, Component.translatable("xtweak.screen.profiles.empty"),
                    this.width / 2, this.height / 2, 0xFFB0B0B0);
        }
        else
        {
            for (int i = 0; i < maxRows; i++)
            {
                final int index = this.scroll + i;

                if (index >= this.profiles.size())
                {
                    break;
                }

                graphics.drawString(this.font, this.profiles.get(index), left + 4, top + i * ROW_HEIGHT + 5,
                        0xFFFFFFFF, true);
            }
        }

        graphics.drawString(this.font, ConfigProfileManager.profilesDirectory().toString(),
                left, bottom + 24, 0xFF808080, false);

        if (this.status != null)
        {
            graphics.drawCenteredString(this.font, this.status, this.width / 2, bottom - 12, 0xFF9ACFE8);
        }
    }

    @Override
    public void onClose()
    {
        this.minecraft.setScreen(new XTweakConfigGui());
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
