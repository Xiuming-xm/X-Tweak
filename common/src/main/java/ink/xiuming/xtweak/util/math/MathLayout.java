package ink.xiuming.xtweak.util.math;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 把节点树排成可绘制的盒子树。
 *
 * <p>盒子只用「宽 / 基线上方 / 基线下方」三个量与一个 draw 表达，所以根号、分式、上下标、
 * 矩阵、自动放大括号都能放进同一套坐标系里组合；绘制时以基线为原点，方便和文本行对齐。</p>
 */
public final class MathLayout
{
    /** MC 默认字体的上/下缘（像素），与 Font 的行高 9 对齐。 */
    public static final int ASCENT = 7;
    public static final int DESCENT = 2;

    private static final float SCRIPT_SCALE = 0.72F;
    private static final int MATRIX_COLUMN_GAP = 6;
    private static final int MATRIX_ROW_GAP = 2;
    private static final float MAX_DELIMITER_SCALE = 2.6F;

    private MathLayout()
    {
    }

    public interface Box
    {
        int width();

        int ascent();

        int descent();

        void draw(GuiGraphics graphics, Font font, float x, float y, int color);
    }

    public static Box layout(Font font, MathFormula.Node node)
    {
        if (node instanceof MathFormula.Row row)
        {
            final List<Box> boxes = new ArrayList<>();

            for (MathFormula.Node item : row.items())
            {
                boxes.add(layout(font, item));
            }

            return row(boxes);
        }

        if (node instanceof MathFormula.Sym sym)
        {
            return glyph(font, sym.text());
        }

        if (node instanceof MathFormula.Text text)
        {
            return glyph(font, text.text());
        }

        if (node instanceof MathFormula.Script script)
        {
            return script(font, script);
        }

        if (node instanceof MathFormula.Frac frac)
        {
            return fraction(font, frac);
        }

        if (node instanceof MathFormula.Root root)
        {
            return root(font, root);
        }

        if (node instanceof MathFormula.Delim delim)
        {
            return delimit(font, delim);
        }

        if (node instanceof MathFormula.Matrix matrix)
        {
            return matrix(font, matrix);
        }

        if (node instanceof MathFormula.Accent accent)
        {
            return accent(font, accent);
        }

        return glyph(font, "?");
    }

    // ---------- 基本盒子 ----------

    private static Box glyph(Font font, String text)
    {
        if (text.isEmpty())
        {
            return new Simple(0, 0, 0);
        }

        // ∇ 不在 Minecraft 自带字库里（会画成方块），这里直接画一个空心倒三角
        if (text.equals("\u2207"))
        {
            return nabla();
        }

        final int width = font.width(text);

        return new Simple(width, ASCENT, DESCENT)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                graphics.drawString(font, text, Math.round(x), Math.round(y) - ASCENT, color, false);
            }
        };
    }

    /** 手绘 ∇（U+2207）：字库里没有这个字形，画出来才稳定。 */
    private static Box nabla()
    {
        final int width = 7;
        final int height = 6;

        return new Simple(width, height, 0)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                final int left = Math.round(x);
                final int base = Math.round(y);

                // 顶边
                graphics.fill(left, base - height, left + width, base - height + 1, color);

                // 两条斜边
                for (int row = 1; row < height; row++)
                {
                    final int inset = Math.round((width - 1) * 0.5F * row / (float) (height - 1));
                    final int yy = base - height + row;
                    graphics.fill(left + inset, yy, left + inset + 1, yy + 1, color);
                    graphics.fill(left + width - 1 - inset, yy, left + width - inset, yy + 1, color);
                }
            }
        };
    }

    /** \hat 之类：正文照常，记号压在正文上方居中。 */
    private static Box accent(Font font, MathFormula.Accent node)
    {
        final Box body = layout(font, node.body());
        final Box mark = glyph(font, node.mark());
        final float scale = node.scale();
        final int markWidth = Math.max(1, Math.round(mark.width() * scale));
        final int markAscent = Math.max(1, Math.round(mark.ascent() * scale));
        final int gap = 1;
        final int width = Math.max(body.width(), markWidth);
        final int ascent = body.ascent() + gap + markAscent;
        final int descent = body.descent();

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                body.draw(graphics, font, x + (width - body.width()) / 2.0F, y, color);

                graphics.pose().pushMatrix();
                graphics.pose().translate(x + (width - markWidth) / 2.0F, y - body.ascent() - gap);
                graphics.pose().scale(scale, scale);
                mark.draw(graphics, font, 0, 0, color);
                graphics.pose().popMatrix();
            }
        };
    }

    private static Box row(List<Box> boxes)
    {
        if (boxes.isEmpty())
        {
            return new Simple(0, 0, 0);
        }

        if (boxes.size() == 1)
        {
            return boxes.get(0);
        }

        int width = 0;
        int ascent = ASCENT;
        int descent = DESCENT;

        for (Box box : boxes)
        {
            width += box.width();
            ascent = Math.max(ascent, box.ascent());
            descent = Math.max(descent, box.descent());
        }

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                float cursor = x;

                for (Box box : boxes)
                {
                    box.draw(graphics, font, cursor, y, color);
                    cursor += box.width();
                }
            }
        };
    }

    private static Box script(Font font, MathFormula.Script node)
    {
        if (node.limits())
        {
            return limits(font, node);
        }

        final Box base = layout(font, node.base());
        final Box supBox = node.sup() == null ? null : layout(font, node.sup());
        final Box subBox = node.sub() == null ? null : layout(font, node.sub());

        final int supWidth = supBox == null ? 0 : Math.round(supBox.width() * SCRIPT_SCALE);
        final int subWidth = subBox == null ? 0 : Math.round(subBox.width() * SCRIPT_SCALE);

        final int width = base.width() + Math.max(supWidth, subWidth);
        final int supShift = supBox == null ? 0 : Math.max(2, Math.round(base.ascent() * 0.45F));
        final int subShift = subBox == null ? 0 : Math.max(1, Math.round(base.descent() + 1));

        int ascent = base.ascent();
        int descent = base.descent();

        if (supBox != null)
        {
            ascent = Math.max(ascent, supShift + Math.round(supBox.ascent() * SCRIPT_SCALE));
        }

        if (subBox != null)
        {
            descent = Math.max(descent, subShift + Math.round(subBox.descent() * SCRIPT_SCALE));
        }

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                base.draw(graphics, font, x, y, color);

                if (supBox != null)
                {
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(x + base.width(), y - supShift);
                    graphics.pose().scale(SCRIPT_SCALE, SCRIPT_SCALE);
                    supBox.draw(graphics, font, 0, 0, color);
                    graphics.pose().popMatrix();
                }

                if (subBox != null)
                {
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(x + base.width(), y + subShift);
                    graphics.pose().scale(SCRIPT_SCALE, SCRIPT_SCALE);
                    subBox.draw(graphics, font, 0, 0, color);
                    graphics.pose().popMatrix();
                }
            }
        };
    }

    /** \sum_{i=1}^{n}：上下限放在符号正上/正下，而不是挤在右侧。 */
    private static Box limits(Font font, MathFormula.Script node)
    {
        final Box base = layout(font, node.base());
        final Box supBox = node.sup() == null ? null : layout(font, node.sup());
        final Box subBox = node.sub() == null ? null : layout(font, node.sub());

        final int supWidth = supBox == null ? 0 : Math.round(supBox.width() * SCRIPT_SCALE);
        final int subWidth = subBox == null ? 0 : Math.round(subBox.width() * SCRIPT_SCALE);
        final int width = Math.max(base.width(), Math.max(supWidth, subWidth));

        final int supHeight = supBox == null ? 0 : Math.round(supBox.ascent() * SCRIPT_SCALE);
        final int subHeight = subBox == null ? 0 : Math.round(subBox.ascent() * SCRIPT_SCALE);

        final int ascent = base.ascent() + (supBox == null ? 0 : supHeight + 2);
        final int descent = base.descent() + (subBox == null ? 0 : subHeight + 2);

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                base.draw(graphics, font, x + (width - base.width()) / 2.0F, y, color);

                if (supBox != null)
                {
                    graphics.pose().pushMatrix();
                    // 基线 = 上限盒子的底边刚好贴在符号顶上，不能再用它自己的高度抬高一次
                    graphics.pose().translate(x + (width - supWidth) / 2.0F,
                            y - base.ascent() - 2 - Math.round(supBox.descent() * SCRIPT_SCALE));
                    graphics.pose().scale(SCRIPT_SCALE, SCRIPT_SCALE);
                    supBox.draw(graphics, font, 0, 0, color);
                    graphics.pose().popMatrix();
                }

                if (subBox != null)
                {
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(x + (width - subWidth) / 2.0F, y + base.descent() + 2 + subHeight);
                    graphics.pose().scale(SCRIPT_SCALE, SCRIPT_SCALE);
                    subBox.draw(graphics, font, 0, 0, color);
                    graphics.pose().popMatrix();
                }
            }
        };
    }

    private static Box fraction(Font font, MathFormula.Frac node)
    {
        final Box top = layout(font, node.numerator());
        final Box bottom = layout(font, node.denominator());

        final int gap = 2;
        final int width = Math.max(top.width(), bottom.width()) + 6;
        final int topBaseline = -(gap + 2);
        final int bottomBaseline = ASCENT - 1;

        final int ascent = Math.max(-topBaseline + top.ascent(), ASCENT);
        final int descent = Math.max(bottomBaseline + bottom.descent(), DESCENT);

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                final int topX = Math.round(x + (width - top.width()) / 2.0F);
                final int bottomX = Math.round(x + (width - bottom.width()) / 2.0F);

                top.draw(graphics, font, topX, y + topBaseline, color);
                bottom.draw(graphics, font, bottomX, y + bottomBaseline, color);

                final int barY = Math.round(y) - 1;
                graphics.fill(Math.round(x), barY, Math.round(x) + width, barY + 1, color);
            }
        };
    }

    private static Box root(Font font, MathFormula.Root node)
    {
        final Box body = layout(font, node.body());
        final int surdWidth = Math.max(6, font.width("\u221A"));
        final int width = surdWidth + body.width() + 2;
        final int top = -Math.max(body.ascent() + 2, ASCENT);

        return new Simple(width, Math.max(-top, ASCENT), Math.max(body.descent(), DESCENT))
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                final int topY = Math.round(y) + top;

                graphics.drawString(font, "\u221A", Math.round(x), Math.round(y) - ASCENT, color, false);
                graphics.fill(Math.round(x) + surdWidth - 1, topY, Math.round(x) + width, topY + 1, color);

                body.draw(graphics, font, x + surdWidth + 1, y, color);
            }
        };
    }

    /** \left( ... \right)：括号按内容高度纵向拉伸，水平宽度不变。 */
    private static Box delimit(Font font, MathFormula.Delim node)
    {
        final Box body = layout(font, node.body());
        final Box left = stretched(font, node.open(), body.ascent() + body.descent());
        final Box right = stretched(font, node.close(), body.ascent() + body.descent());

        final int baseline = Math.round((body.ascent() - body.descent()) / 2.0F
                - (left.ascent() - left.descent()) / 2.0F);
        final int width = left.width() + body.width() + right.width();
        final int ascent = Math.max(body.ascent(), left.ascent() - baseline);
        final int descent = Math.max(body.descent(), left.descent() + baseline);

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                left.draw(graphics, font, x, y + baseline, color);
                body.draw(graphics, font, x + left.width(), y, color);
                right.draw(graphics, font, x + left.width() + body.width(), y + baseline, color);
            }
        };
    }

    /** 把单个括号字形纵向拉伸到目标高度。 */
    private static Box stretched(Font font, String glyph, int targetHeight)
    {
        if (glyph == null || glyph.isEmpty())
        {
            return new Simple(0, 0, 0);
        }

        final int width = font.width(glyph);
        final float scale = Math.min(MAX_DELIMITER_SCALE,
                Math.max(1.0F, targetHeight / (float) (ASCENT + DESCENT)));

        final int ascent = Math.round(ASCENT * scale);
        final int descent = Math.round(DESCENT * scale);

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                graphics.pose().pushMatrix();
                graphics.pose().translate(x, y);
                graphics.pose().scale(1.0F, scale);
                graphics.drawString(font, glyph, 0, -ASCENT, color, false);
                graphics.pose().popMatrix();
            }
        };
    }

    private static Box matrix(Font font, MathFormula.Matrix node)
    {
        final List<List<Box>> grid = new ArrayList<>();
        int columns = 1;

        for (List<MathFormula.Node> rowNodes : node.rows())
        {
            final List<Box> boxes = new ArrayList<>();

            for (MathFormula.Node cell : rowNodes)
            {
                boxes.add(layout(font, cell));
            }

            columns = Math.max(columns, boxes.size());
            grid.add(boxes);
        }

        final int[] columnWidths = new int[columns];
        final int[] rowAscents = new int[Math.max(1, grid.size())];
        final int[] rowDescents = new int[Math.max(1, grid.size())];

        for (int r = 0; r < grid.size(); r++)
        {
            final List<Box> boxes = grid.get(r);

            for (int c = 0; c < boxes.size(); c++)
            {
                columnWidths[c] = Math.max(columnWidths[c], boxes.get(c).width());
                rowAscents[r] = Math.max(rowAscents[r], boxes.get(c).ascent());
                rowDescents[r] = Math.max(rowDescents[r], boxes.get(c).descent());
            }
        }

        int contentWidth = 0;

        for (int c = 0; c < columns; c++)
        {
            contentWidth += columnWidths[c] + (c > 0 ? MATRIX_COLUMN_GAP : 0);
        }

        int contentHeight = 0;

        for (int r = 0; r < grid.size(); r++)
        {
            rowAscents[r] = Math.max(rowAscents[r], ASCENT);
            rowDescents[r] = Math.max(rowDescents[r], DESCENT);
            contentHeight += rowAscents[r] + rowDescents[r] + (r > 0 ? MATRIX_ROW_GAP : 0);
        }

        final Box left = stretched(font, node.open(), contentHeight);
        final Box right = stretched(font, node.close(), contentHeight);
        final int gridWidth = contentWidth;

        final int width = left.width() + contentWidth + right.width();
        // 整个块的基线取第一行的基线：方程组挂在文本行上时不会整体下沉
        final int ascent = Math.max(rowAscents.length > 0 ? rowAscents[0] : ASCENT, ASCENT);
        final int descent = Math.max(contentHeight - ascent, DESCENT);

        // 括号相对整块垂直居中：块的竖向中心相对基线是 (descent - ascent) / 2
        final int baselineShift = Math.round(((descent - ascent) - (left.descent() - left.ascent())) / 2.0F);

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                left.draw(graphics, font, x, y + baselineShift, color);
                right.draw(graphics, font, x + left.width() + gridWidth, y + baselineShift, color);

                int cursorY = Math.round(y) - ascent;

                for (int r = 0; r < grid.size(); r++)
                {
                    if (r > 0)
                    {
                        cursorY += MATRIX_ROW_GAP;
                    }

                    final int rowBaseline = cursorY + rowAscents[r];
                    int cursorX = Math.round(x) + left.width();

                    for (int c = 0; c < grid.get(r).size(); c++)
                    {
                        final Box box = grid.get(r).get(c);
                        // aligned：偶数列右对齐到 & 处、奇数列左对齐 —— 等号才会对齐
                        final boolean rightAligned = node.aligned() && c % 2 == 0;
                        final boolean leftAligned = node.aligned() && c % 2 == 1;
                        final float cellX = rightAligned ? cursorX + columnWidths[c] - box.width()
                                : leftAligned ? cursorX
                                : cursorX + (columnWidths[c] - box.width()) / 2.0F;

                        box.draw(graphics, font, cellX, rowBaseline, color);
                        cursorX += columnWidths[c] + MATRIX_COLUMN_GAP;
                    }

                    cursorY += rowAscents[r] + rowDescents[r];
                }
            }
        };
    }

    /** 整体等比缩小（宽度超限时用）。 */
    public static Box scaled(Box inner, float factor)
    {
        if (factor >= 1.0F || factor <= 0.0F)
        {
            return inner;
        }

        final int width = Math.max(1, Math.round(inner.width() * factor));
        final int ascent = Math.max(1, Math.round(inner.ascent() * factor));
        final int descent = Math.max(0, Math.round(inner.descent() * factor));

        return new Simple(width, ascent, descent)
        {
            @Override
            public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
            {
                graphics.pose().pushMatrix();
                graphics.pose().translate(x, y);
                graphics.pose().scale(factor, factor);
                inner.draw(graphics, font, 0, 0, color);
                graphics.pose().popMatrix();
            }
        };
    }

    private static class Simple implements Box
    {
        private final int width;
        private final int ascent;
        private final int descent;

        private Simple(int width, int ascent, int descent)
        {
            this.width = width;
            this.ascent = ascent;
            this.descent = descent;
        }

        @Override
        public int width()
        {
            return this.width;
        }

        @Override
        public int ascent()
        {
            return this.ascent;
        }

        @Override
        public int descent()
        {
            return this.descent;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, float x, float y, int color)
        {
        }
    }
}
