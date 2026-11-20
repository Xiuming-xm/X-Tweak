package ink.xiuming.xtweak.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * 轻量富文本：给配置/分类的 Tooltip 增加格式支持（零依赖，纯文本 → 样式）。
 *
 * <ul>
 *   <li>换行：真实换行，或字面量 {@code \n}</li>
 *   <li>粗体 {@code **文本**}、斜体 {@code *文本*}、下划线 {@code __文本__}、删除线 {@code ~~文本~~}</li>
 *   <li>颜色 {@code <color=#RRGGBB>文本</color>} 或 {@code <color=red>文本</color>}</li>
 *   <li>公式 {@code $...$} / {@code $$...$$}：常用 LaTeX 子集 → Unicode 数学符号，
 *       例如 {@code $x^2 + \frac{a}{b}$} → {@code x² + a/b}（不是完整 LaTeX 排版引擎）</li>
 * </ul>
 * 未闭合的样式作用于本行剩余文本。
 */
public final class RichText
{
    private static final String DIGITS = "0123456789+-=()abcdefghijklmnoprstuvwxyz";
    private static final String SUPERSCRIPT = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ";
    private static final String SUBSCRIPT = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐᵦ꜀ᵈₑ𝒻₉ₕᵢⱼₖₗₘₙₒₚᵣₛₜᵤᵥwₓᵧ𝓏";

    private RichText()
    {
    }

    /** 给只接受 String 的旧接口用（malilib 的 IConfigInfoProvider）：输出 § 格式码。 */
    public static String toLegacy(String text)
    {
        if (text == null || text.isEmpty())
        {
            return text;
        }

        final StringBuilder out = new StringBuilder(text.length() + 16);
        boolean needsReset = false;

        for (Segment segment : parse(text))
        {
            if (segment.newline())
            {
                out.append('\n');
                needsReset = false;
                continue;
            }

            if (hasStyle(segment.style()))
            {
                out.append(legacyPrefix(segment.style()));
                needsReset = true;
            }
            else if (needsReset)
            {
                out.append("§r");
                needsReset = false;
            }

            out.append(segment.text());
        }

        return out.toString();
    }

    /** 给 Component 接口用（GuiGraphics#setTooltipForNextFrame）。 */
    public static Component toComponent(String text)
    {
        if (text == null || text.isEmpty())
        {
            return Component.empty();
        }

        final MutableComponent out = Component.empty();

        for (Segment segment : parse(text))
        {
            if (segment.newline())
            {
                out.append(Component.literal("\n"));
            }
            else
            {
                out.append(Component.literal(segment.text()).withStyle(segment.style()));
            }
        }

        return out;
    }

    private record Segment(String text, Style style, boolean newline)
    {
    }

    private static List<Segment> parse(String text)
    {
        final List<Segment> segments = new ArrayList<>();
        final StringBuilder buffer = new StringBuilder();

        boolean bold = false;
        boolean italic = false;
        boolean underline = false;
        boolean strike = false;
        TextColor color = null;

        for (int i = 0; i < text.length(); i++)
        {
            final char c = text.charAt(i);

            if (c == '\\' && i + 1 < text.length())
            {
                final char next = text.charAt(i + 1);

                if (next == 'n')
                {
                    flush(segments, buffer, bold, italic, underline, strike, color);
                    segments.add(new Segment("", Style.EMPTY, true));
                    i++;
                    continue;
                }

                if (next == '\\')
                {
                    buffer.append('\\');
                    i++;
                    continue;
                }
            }

            if (c == '\n')
            {
                flush(segments, buffer, bold, italic, underline, strike, color);
                segments.add(new Segment("", Style.EMPTY, true));
                continue;
            }

            if (c == '$')
            {
                final int end = mathEnd(text, i);

                if (end > i)
                {
                    // 公式保留 $...$ 原文：由 MathTooltip 在绘制时排版（Unicode 近似已废弃）
                    buffer.append(text, i, end + 1);
                    i = end;
                    continue;
                }
            }

            if (text.startsWith("**", i))
            {
                flush(segments, buffer, bold, italic, underline, strike, color);
                bold = !bold;
                i++;
                continue;
            }

            if (text.startsWith("__", i))
            {
                flush(segments, buffer, bold, italic, underline, strike, color);
                underline = !underline;
                i++;
                continue;
            }

            if (text.startsWith("~~", i))
            {
                flush(segments, buffer, bold, italic, underline, strike, color);
                strike = !strike;
                i++;
                continue;
            }

            if (c == '*')
            {
                flush(segments, buffer, bold, italic, underline, strike, color);
                italic = !italic;
                continue;
            }

            if (c == '<')
            {
                final int close = text.indexOf('>', i);

                if (close > i)
                {
                    final String tag = text.substring(i + 1, close).trim().toLowerCase(Locale.ROOT);

                    if (tag.equals("b") || tag.equals("i") || tag.equals("u") || tag.equals("s") || tag.equals("/color"))
                    {
                        flush(segments, buffer, bold, italic, underline, strike, color);
                        bold |= tag.equals("b");
                        italic |= tag.equals("i");
                        underline |= tag.equals("u");
                        strike |= tag.equals("s");

                        if (tag.equals("/color"))
                        {
                            color = null;
                        }

                        i = close;
                        continue;
                    }

                    if (tag.startsWith("color="))
                    {
                        flush(segments, buffer, bold, italic, underline, strike, color);
                        color = colorOf(tag.substring("color=".length()).trim(), color);
                        i = close;
                        continue;
                    }
                }
            }

            buffer.append(c);
        }

        flush(segments, buffer, bold, italic, underline, strike, color);

        return segments;
    }

    private static void flush(List<Segment> segments, StringBuilder buffer, boolean bold, boolean italic,
            boolean underline, boolean strike, TextColor color)
    {
        if (buffer.length() == 0)
        {
            return;
        }

        Style style = Style.EMPTY;

        if (bold)
        {
            style = style.withBold(true);
        }

        if (italic)
        {
            style = style.withItalic(true);
        }

        if (underline)
        {
            style = style.withUnderlined(true);
        }

        if (strike)
        {
            style = style.withStrikethrough(true);
        }

        if (color != null)
        {
            style = style.withColor(color);
        }

        segments.add(new Segment(buffer.toString(), style, false));
        buffer.setLength(0);
    }

    private static int mathEnd(String text, int start)
    {
        final boolean block = text.startsWith("$$", start);
        final int open = block ? 2 : 1;
        final int end = text.indexOf(block ? "$$" : "$", start + open);

        return end > start + open ? end : -1;
    }

    private static TextColor colorOf(String value, TextColor fallback)
    {
        if (value == null || value.isEmpty())
        {
            return fallback;
        }

        try
        {
            if (value.startsWith("#"))
            {
                return TextColor.fromRgb(Integer.parseInt(value.substring(1), 16) & 0xFFFFFF);
            }

            return TextColor.fromRgb(namedColor(value) & 0xFFFFFF);
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    /** 没有样式的纯文本不加 §r，避免普通 Tooltip 出现多余格式码。 */
    private static boolean hasStyle(Style style)
    {
        return Boolean.TRUE.equals(style.isBold())
                || Boolean.TRUE.equals(style.isItalic())
                || Boolean.TRUE.equals(style.isUnderlined())
                || Boolean.TRUE.equals(style.isStrikethrough())
                || style.getColor() != null;
    }

    private static String legacyPrefix(Style style)
    {
        final StringBuilder prefix = new StringBuilder("§r");

        if (Boolean.TRUE.equals(style.isBold()))
        {
            prefix.append("§l");
        }

        if (Boolean.TRUE.equals(style.isItalic()))
        {
            prefix.append("§o");
        }

        if (Boolean.TRUE.equals(style.isUnderlined()))
        {
            prefix.append("§n");
        }

        if (Boolean.TRUE.equals(style.isStrikethrough()))
        {
            prefix.append("§m");
        }

        final TextColor color = style.getColor();

        if (color != null)
        {
            final int rgb = color.getValue() & 0xFFFFFF;
            prefix.append("§x");

            for (int shift = 20; shift >= 0; shift -= 4)
            {
                prefix.append("§").append(Integer.toHexString((rgb >> shift) & 0xF));
            }
        }

        return prefix.toString();
    }

    private static int namedColor(String name)
    {
        return switch (name)
        {
            case "black" -> 0x000000;
            case "dark_blue" -> 0x0000AA;
            case "dark_green" -> 0x00AA00;
            case "dark_aqua" -> 0x00AAAA;
            case "dark_red" -> 0xAA0000;
            case "dark_purple" -> 0xAA00AA;
            case "gold" -> 0xFFAA00;
            case "gray" -> 0xAAAAAA;
            case "dark_gray" -> 0x555555;
            case "blue" -> 0x5555FF;
            case "green" -> 0x55FF55;
            case "aqua" -> 0x55FFFF;
            case "red" -> 0xFF5555;
            case "light_purple" -> 0xFF55FF;
            case "yellow" -> 0xFFFF55;
            default -> 0xFFFFFF;
        };
    }

    // ---------- LaTeX 子集 → Unicode ----------

    private static String mathToUnicode(String expr)
    {
        String out = expr;

        out = replaceCommand(out, "\\frac", 2);
        out = out.replace("\\sqrt", "√")
                .replace("\\pi", "π").replace("\\alpha", "α").replace("\\beta", "β")
                .replace("\\gamma", "γ").replace("\\delta", "δ").replace("\\theta", "θ")
                .replace("\\lambda", "λ").replace("\\mu", "μ").replace("\\sigma", "σ")
                .replace("\\phi", "φ").replace("\\omega", "ω").replace("\\Delta", "Δ")
                .replace("\\Omega", "Ω").replace("\\Sigma", "Σ").replace("\\infty", "∞")
                .replace("\\times", "×").replace("\\cdot", "·").replace("\\pm", "±")
                .replace("\\le", "≤").replace("\\leq", "≤").replace("\\ge", "≥").replace("\\geq", "≥")
                .replace("\\ne", "≠").replace("\\neq", "≠").replace("\\approx", "≈")
                .replace("\\sum", "∑").replace("\\int", "∫").replace("\\to", "→")
                .replace("\\rightarrow", "→").replace("\\leftarrow", "←").replace("\\Rightarrow", "⇒")
                .replace("\\in", "∈").replace("\\notin", "∉").replace("\\angle", "∠");

        out = script(out, '^', SUPERSCRIPT);
        out = script(out, '_', SUBSCRIPT);
        out = out.replace("{", "").replace("}", "").replace("\\,", " ").replace("\\ ", " ");

        return out;
    }

    private static String replaceCommand(String text, String command, int argCount)
    {
        String out = text;
        int index = out.indexOf(command);

        while (index >= 0)
        {
            int cursor = index + command.length();
            final StringBuilder args = new StringBuilder();

            for (int arg = 0; arg < argCount && cursor < out.length(); arg++)
            {
                while (cursor < out.length() && out.charAt(cursor) == ' ')
                {
                    cursor++;
                }

                if (cursor >= out.length() || out.charAt(cursor) != '{')
                {
                    break;
                }

                final int close = out.indexOf('}', cursor + 1);

                if (close < 0)
                {
                    break;
                }

                if (arg > 0)
                {
                    args.append('/');
                }

                args.append(out, cursor + 1, close);
                cursor = close + 1;
            }

            out = out.substring(0, index) + args + out.substring(Math.min(cursor, out.length()));
            index = out.indexOf(command);
        }

        return out;
    }

    private static String script(String text, char marker, String table)
    {
        String out = text;

        for (int i = 0; i < DIGITS.length() && i < table.length(); i++)
        {
            out = out.replace(marker + String.valueOf(DIGITS.charAt(i)), String.valueOf(table.charAt(i)));
        }

        return out;
    }
}
