package ink.xiuming.xtweak.util.math;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 带公式的 Tooltip 绘制。
 *
 * <p>所有行共用一条基线：文本段的上/下缘固定为 7/2（与 MC 字体一致），公式盒用自己的
 * ascent/descent；行高 = max(上缘) + max(下缘)。这样文本和公式不会因为各自的"居中"而错位，
 * 行与行之间也不会重叠。</p>
 */
public final class MathTooltip
{
    private static final int BACKGROUND = 0xF0100010;
    private static final int BORDER = 0x505000FF;
    private static final int BORDER_DARK = 0x5028007F;
    private static final int TEXT_COLOR = 0xFFFFFFFF;

    /** 与 MathLayout 一致：MC 字体基线以上 7px、以下 2px。 */
    private static final int TEXT_ASCENT = 7;
    private static final int TEXT_DESCENT = 2;

    private static final int LINE_GAP = 2;
    private static final int MAX_WIDTH = 360;
    private static final int SIDE_PADDING = 5;

    private MathTooltip()
    {
    }

    public static boolean containsMath(String text)
    {
        // 只要有成对的 $（或 $$）就交给公式渲染：解析失败时那条公式会原样显示，不会丢内容
        return text != null && text.indexOf('$') >= 0 && text.indexOf('$', text.indexOf('$') + 1) > text.indexOf('$');
    }

    public static boolean containsMath(List<String> lines)
    {
        for (String line : lines)
        {
            if (containsMath(line))
            {
                return true;
            }
        }

        return false;
    }

    public static void draw(GuiGraphics graphics, Font font, int mouseX, int mouseY, List<String> rawLines)
    {
        final int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        final int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        final int maxWidth = Math.max(80, Math.min(MAX_WIDTH, screenWidth - 60));

        final List<Line> lines = new ArrayList<>();

        for (String raw : mergeMathLines(rawLines))
        {
            List<Segment> segments = parseSegments(font, raw == null ? "" : raw, true);

            // 公式比可用宽度还宽时整体等比缩小，而不是画到 tooltip 外面去
            for (int i = 0; i < segments.size(); i++)
            {
                final Segment segment = segments.get(i);

                if (segment.box != null && segment.box.width() > maxWidth && segment.box.width() > 0)
                {
                    segments.set(i, Segment.math(
                            MathLayout.scaled(segment.box, maxWidth / (float) segment.box.width())));
                }
            }

            lines.addAll(wrap(font, segments, maxWidth));
        }

        int width = 0;
        int height = 0;

        for (Line line : lines)
        {
            width = Math.max(width, line.width);
            height += line.height;
        }

        height += LINE_GAP * Math.max(0, lines.size() - 1);

        int x = mouseX + 12;
        int y = mouseY - 12;

        if (x + width + SIDE_PADDING * 2 > screenWidth - 4)
        {
            x = Math.max(4, mouseX - width - 12);
        }

        if (y + height + 8 > screenHeight - 4)
        {
            y = Math.max(4, screenHeight - height - 8);
        }

        graphics.fill(x - 4, y - 4, x + width + 4, y + height + 4, BACKGROUND);
        graphics.fill(x - 4, y - 4, x + width + 4, y - 3, BORDER);
        graphics.fill(x - 4, y + height + 3, x + width + 4, y + height + 4, BORDER_DARK);
        graphics.fill(x - 4, y - 4, x - 3, y + height + 4, BORDER);
        graphics.fill(x + width + 3, y - 4, x + width + 4, y + height + 4, BORDER_DARK);

        int cursorY = y;

        for (Line line : lines)
        {
            // 文本和公式都从同一条基线画：文本上缘 = 基线 - 7，公式盒 = 基线
            final int baseline = cursorY + line.ascent;
            int cursorX = x;

            for (Segment segment : line.segments)
            {
                if (segment.box != null)
                {
                    segment.box.draw(graphics, font, cursorX, baseline, TEXT_COLOR);
                    cursorX += segment.box.width();
                }
                else
                {
                    graphics.drawString(font, segment.text, cursorX, baseline - TEXT_ASCENT, TEXT_COLOR, false);
                    cursorX += font.width(segment.text);
                }
            }

            cursorY += line.height + LINE_GAP;
        }
    }

    /**
     * 把被换行拆开的公式重新拼回来。
     *
     * <p>配置 tooltip 是按行交给渲染的，而 $$...$$ 块（尤其是 aligned 方程组）本身跨行；
     * 不合并的话每一行都是"半个公式"，解析必然失败。</p>
     */
    private static List<String> mergeMathLines(List<String> rawLines)
    {
        final List<String> merged = new ArrayList<>();
        final StringBuilder pending = new StringBuilder();
        boolean open = false;

        for (String raw : rawLines)
        {
            final String line = raw == null ? "" : raw;

            if (open)
            {
                pending.append('\n').append(line);
            }
            else
            {
                pending.setLength(0);
                pending.append(line);
            }

            open = insideMath(pending.toString());

            if (open == false)
            {
                merged.add(pending.toString());
                pending.setLength(0);
            }
        }

        if (pending.length() > 0)
        {
            merged.add(pending.toString());
        }

        return merged;
    }

    /** 扫描 $$ 与 $，判断文本末尾是否还停在公式里。 */
    private static boolean insideMath(String text)
    {
        boolean block = false;
        boolean inline = false;

        for (int i = 0; i < text.length(); i++)
        {
            if (text.charAt(i) != '$')
            {
                continue;
            }

            if (i + 1 < text.length() && text.charAt(i + 1) == '$')
            {
                block = !block;
                i++;
            }
            else if (block == false)
            {
                inline = !inline;
            }
        }

        return block || inline;
    }

    /** 把一行拆成"文本段 / 公式段"，支持 $...$ 与 $$...$$。 */
    private static List<Segment> parseSegments(Font font, String raw, boolean layout)
    {
        final List<Segment> segments = new ArrayList<>();
        final StringBuilder text = new StringBuilder();
        int cursor = 0;

        while (cursor < raw.length())
        {
            final int open = raw.indexOf('$', cursor);

            if (open < 0)
            {
                text.append(raw.substring(cursor));
                break;
            }

            final boolean block = raw.startsWith("$$", open);
            final int openLength = block ? 2 : 1;
            final int close = raw.indexOf(block ? "$$" : "$", open + openLength);

            if (close < 0)
            {
                text.append(raw.substring(cursor));
                break;
            }

            text.append(raw, cursor, open);

            if (text.length() > 0)
            {
                segments.add(Segment.text(text.toString()));
                text.setLength(0);
            }

            final String expression = raw.substring(open + openLength, close).trim();

            if (expression.isEmpty() == false)
            {
                try
                {
                    segments.add(Segment.math(layout
                            ? MathLayout.layout(font, MathFormula.parse(expression))
                            : null));
                }
                catch (Throwable ignored)
                {
                    segments.add(Segment.text(raw.substring(open, close + openLength)));
                }
            }

            cursor = close + openLength;
        }

        if (text.length() > 0)
        {
            segments.add(Segment.text(text.toString()));
        }

        return segments;
    }

    /** 逐词换行；公式段整体不拆。 */
    private static List<Line> wrap(Font font, List<Segment> segments, int maxWidth)
    {
        final List<Line> lines = new ArrayList<>();
        List<Segment> current = new ArrayList<>();
        int currentWidth = 0;

        for (Segment segment : segments)
        {
            if (segment.box != null)
            {
                if (currentWidth > 0 && currentWidth + segment.box.width() > maxWidth)
                {
                    lines.add(Line.of(current, font));
                    current = new ArrayList<>();
                    currentWidth = 0;
                }

                current.add(segment);
                currentWidth += segment.box.width();
                continue;
            }

            // 文本按空格拆词，保证换行后仍然可读
            final String[] words = segment.text.split(" ", -1);

            for (int i = 0; i < words.length; i++)
            {
                final String word = i == 0 ? words[i] : " " + words[i];
                final int wordWidth = font.width(word);

                if (currentWidth > 0 && currentWidth + wordWidth > maxWidth)
                {
                    lines.add(Line.of(current, font));
                    current = new ArrayList<>();
                    currentWidth = 0;
                }

                current.add(Segment.text(word));
                currentWidth += wordWidth;
            }
        }

        if (current.isEmpty() == false || lines.isEmpty())
        {
            lines.add(Line.of(current, font));
        }

        return lines;
    }

    private static final class Line
    {
        private final List<Segment> segments;
        private final int width;
        private final int ascent;
        private final int descent;
        private final int height;

        private Line(List<Segment> segments, int width, int ascent, int descent)
        {
            this.segments = segments;
            this.width = width;
            this.ascent = ascent;
            this.descent = descent;
            this.height = ascent + descent;
        }

        private static Line of(List<Segment> segments, Font font)
        {
            int width = 0;
            int ascent = TEXT_ASCENT;
            int descent = TEXT_DESCENT;

            for (Segment segment : segments)
            {
                if (segment.box != null)
                {
                    width += segment.box.width();
                    ascent = Math.max(ascent, segment.box.ascent());
                    descent = Math.max(descent, segment.box.descent());
                }
                else
                {
                    width += font.width(segment.text);
                }
            }

            return new Line(segments, width, ascent, descent);
        }
    }

    private static final class Segment
    {
        private final String text;
        private final MathLayout.Box box;

        private Segment(String text, MathLayout.Box box)
        {
            this.text = text;
            this.box = box;
        }

        private static Segment text(String text)
        {
            return new Segment(text, null);
        }

        private static Segment math(MathLayout.Box box)
        {
            return new Segment(null, box);
        }
    }
}
