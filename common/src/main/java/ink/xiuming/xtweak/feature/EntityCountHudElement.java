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

/**
 * 「实体数量显示」的 HUD 元素。
 *
 * <p>和数据采集完全解耦：{@link EntityCountTracker} 只回答「这一游戏刻有哪些类型、各多少个」，
 * 本类只负责<b>量尺寸</b>和<b>在本地坐标 (0, 0) 画</b>。位置 / 锚点 / 缩放由
 * {@link HudLayout} 与 {@code HudRenderer} 负责，所以同一份绘制代码在游戏内 HUD 和
 * 编辑界面预览里像素级一致。</p>
 *
 * <p>没有实体时返回的不是 0×0，而是一个<b>占位尺寸</b>（两行提示）—— 否则编辑界面里
 * 元素会缩成一个点，既看不见也点不中。游戏内则由 {@link #render} 提前返回，不会真的画占位。</p>
 */
public final class EntityCountHudElement implements HudElement
{
    public static final String ID = "entityCount";

    public static final EntityCountHudElement INSTANCE = new EntityCountHudElement();

    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 11;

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
        List<Line> lines = linesForMeasure(minecraft);
        int width = 0;

        for (Line line : lines)
        {
            width = Math.max(width, minecraft.font.width(line.text()));
        }

        return new HudSize(width + PADDING * 2.0, lines.size() * LINE_HEIGHT + PADDING * 2.0);
    }

    @Override
    public void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing)
    {
        List<EntityCountTracker.Entry> entries = EntityCountTracker.snapshot(minecraft).entries();
        List<Line> lines;

        if (entries.isEmpty())
        {
            if (editing == false)
            {
                return;
            }

            lines = placeholderLines();
        }
        else
        {
            lines = linesFor(entries);
        }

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

    private static List<Line> linesForMeasure(Minecraft minecraft)
    {
        List<EntityCountTracker.Entry> entries = EntityCountTracker.snapshot(minecraft).entries();

        return entries.isEmpty() ? placeholderLines() : linesFor(entries);
    }

    /**
     * 把快照条目转成「文字 + 颜色」。
     *
     * <p>测量与绘制共用这一份转换，避免「量的时候一种写法、画的时候另一种写法」
     * 导致宽度对不上（例如漏掉冒号后的空格）。颜色在这里取，所以改文字色不会
     * 让实体统计缓存失效。</p>
     */
    private static List<Line> linesFor(List<EntityCountTracker.Entry> entries)
    {
        int maxRows = PersonalConfig.EntityCount.MAX_ROWS.getIntegerValue();
        int shownEntries = entries.size();
        int hiddenEntries = 0;

        if (maxRows > 0 && entries.size() > maxRows)
        {
            // 溢出时把最后一行让给「还有 N 种」，所以具体条目只显示 maxRows - 1 行。
            shownEntries = Math.max(0, maxRows - 1);
            hiddenEntries = entries.size() - shownEntries;
        }

        List<Line> lines = new ArrayList<>(shownEntries + (hiddenEntries > 0 ? 1 : 0));

        for (int i = 0; i < shownEntries; ++i)
        {
            EntityCountTracker.Entry entry = entries.get(i);
            int color = entry.item()
                    ? PersonalConfig.EntityCount.ITEM_COLOR.getIntegerValue()
                    : PersonalConfig.EntityCount.TEXT_COLOR.getIntegerValue();

            lines.add(new Line(entry.label() + ": " + entry.count(), color));
        }

        if (hiddenEntries > 0)
        {
            int text = PersonalConfig.EntityCount.TEXT_COLOR.getIntegerValue();

            lines.add(new Line(Component.translatable("xtweak.hud.entityCount.more", hiddenEntries).getString(),
                    (text & 0x00FFFFFF) | 0xB0000000));
        }

        return lines;
    }

    private static List<Line> placeholderLines()
    {
        int text = PersonalConfig.EntityCount.TEXT_COLOR.getIntegerValue();

        return List.of(
                new Line(Component.translatable("xtweak.hud.entityCount.placeholder").getString(), text),
                new Line(Component.translatable("xtweak.hud.entityCount.placeholderHint").getString(),
                        (text & 0x00FFFFFF) | 0xB0000000));
    }

    /** 一行文字 + 颜色；颜色在快照之外单独取，改颜色不需要重算实体统计。 */
    private record Line(String text, int color)
    {
    }
}
