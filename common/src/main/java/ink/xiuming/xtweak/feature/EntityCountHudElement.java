package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.hud.HudElement;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.hud.HudSize;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class EntityCountHudElement implements HudElement
{
    public static final String ID = "entityCount";

    public static final EntityCountHudElement INSTANCE = new EntityCountHudElement();

    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 11;

    /** HUD 行表缓存：快照对象（5 tick 一换）或显示配置变化时才重建，measure/render 共用。 */
    private static List<Line> cachedLines;
    private static EntityCountTracker.Snapshot cachedSnapshot;
    private static int cachedMaxRows = Integer.MIN_VALUE;
    private static int cachedItemColor = Integer.MIN_VALUE;
    private static int cachedTextColor = Integer.MIN_VALUE;
    private static int cachedWidth = -1;

    private EntityCountHudElement()
    {
    }

    @Override
    public String getId()
    {
        return ID;
    }

    @Override
    public String getNameKey()
    {
        return "xtweak.config.name.entityCountHud";
    }

    @Override
    public HudLayout getLayout()
    {
        return PersonalConfig.EntityCount.HUD_LAYOUT.getLayout();
    }

    @Override
    public void setLayout(HudLayout layout)
    {
        PersonalConfig.EntityCount.HUD_LAYOUT.setLayout(layout);
    }

    @Override
    public HudLayout createDefaultLayout()
    {
        return PersonalConfig.EntityCount.HUD_LAYOUT.getDefaultLayout();
    }

    @Override
    public HudSize measure(Minecraft minecraft)
    {
        List<Line> lines = lines(minecraft, EntityCountTracker.snapshot(minecraft));
        int width = cachedWidth;

        if (width < 0)
        {
            width = 0;

            for (Line line : lines)
            {
                width = Math.max(width, minecraft.font.width(line.text()));
            }

            cachedWidth = width;
        }

        return new HudSize(width + PADDING * 2.0, lines.size() * LINE_HEIGHT + PADDING * 2.0);
    }

    @Override
    public void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing)
    {
        EntityCountTracker.Snapshot snapshot = EntityCountTracker.snapshot(minecraft);

        if (snapshot.entries().isEmpty() && editing == false)
        {
            return;
        }

        List<Line> lines = lines(minecraft, snapshot);
        int background = PersonalConfig.EntityCount.BACKGROUND_COLOR.getIntegerValue();

        if ((background >>> 24) != 0)
        {
            graphics.fill(0, 0, width, height, background);
        }

        int textY = PADDING;

        for (Line line : lines)
        {
            graphics.drawString(minecraft.font, line.text(), PADDING, textY, line.color(), true);
            textY += LINE_HEIGHT;
        }
    }

    @Override
    public boolean isVisible()
    {
        return XTweakConfigs.Features.ENTITY_COUNT_DISPLAY.getBooleanValue();
    }

    private static List<Line> lines(Minecraft minecraft, EntityCountTracker.Snapshot snapshot)
    {
        final int maxRows = PersonalConfig.EntityCount.MAX_ROWS.getIntegerValue();
        final int itemColor = PersonalConfig.EntityCount.ITEM_COLOR.getIntegerValue();
        final int textColor = PersonalConfig.EntityCount.TEXT_COLOR.getIntegerValue();

        if (cachedLines != null && snapshot == cachedSnapshot && maxRows == cachedMaxRows
                && itemColor == cachedItemColor && textColor == cachedTextColor)
        {
            return cachedLines;
        }

        final List<Line> fresh = snapshot.entries().isEmpty()
                ? placeholderLines(textColor)
                : linesFor(snapshot.entries(), maxRows, itemColor, textColor);

        cachedSnapshot = snapshot;
        cachedMaxRows = maxRows;
        cachedItemColor = itemColor;
        cachedTextColor = textColor;
        cachedLines = fresh;
        cachedWidth = -1;

        return fresh;
    }

    private static List<Line> linesFor(List<EntityCountTracker.Entry> entries, int maxRows, int itemColor, int textColor)
    {
        int shownEntries = entries.size();
        int hiddenEntries = 0;

        if (maxRows > 0 && entries.size() > maxRows)
        {
            shownEntries = Math.max(0, maxRows - 1);
            hiddenEntries = entries.size() - shownEntries;
        }

        List<Line> lines = new ArrayList<>(shownEntries + (hiddenEntries > 0 ? 1 : 0));

        for (int i = 0; i < shownEntries; ++i)
        {
            EntityCountTracker.Entry entry = entries.get(i);
            int color = entry.item() ? itemColor : textColor;

            lines.add(new Line(entry.label() + ": " + entry.count(), color));
        }

        if (hiddenEntries > 0)
        {
            lines.add(new Line(Component.translatable("xtweak.hud.entityCount.more", hiddenEntries).getString(),
                    (textColor & 0x00FFFFFF) | 0xB0000000));
        }

        return lines;
    }

    private static List<Line> placeholderLines(int textColor)
    {
        return List.of(
                new Line(Component.translatable("xtweak.hud.entityCount.placeholder").getString(), textColor),
                new Line(Component.translatable("xtweak.hud.entityCount.placeholderHint").getString(),
                        (textColor & 0x00FFFFFF) | 0xB0000000));
    }

    private record Line(String text, int color)
    {
    }
}
