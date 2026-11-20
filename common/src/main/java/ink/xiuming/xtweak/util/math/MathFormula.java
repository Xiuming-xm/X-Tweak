package ink.xiuming.xtweak.util.math;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 公式子集 → 节点树。
 *
 * <p>支持：上下标（含 \sum/\prod/\int 的上下限）、\frac、\sqrt、\text、
 * \left( ... \right) 自动放大括号、matrix/pmatrix/bmatrix/vmatrix 矩阵与方程组。</p>
 *
 * <p>不认识的命令原样当文本画出，保证"写错了也不会渲染成乱码"。</p>
 */
public final class MathFormula
{
    /** 矩阵换行（源码里的两个反斜杠）在词法阶段归一成一个不可见字符，避免到处比对转义。 */
    private static final String ROW_BREAK = "\u0001";

    public sealed interface Node permits Row, Sym, Script, Frac, Root, Text, Delim, Matrix, Accent
    {
    }

    public record Row(List<Node> items) implements Node
    {
    }

    /** 一个字符或一串字母；italic 决定是否按数学斜体画。 */
    public record Sym(String text, boolean italic) implements Node
    {
    }

    /** \text{...} 里的原样文本。 */
    public record Text(String text) implements Node
    {
    }

    public record Script(Node base, Node sub, Node sup, boolean limits) implements Node
    {
    }

    public record Frac(Node numerator, Node denominator) implements Node
    {
    }

    public record Root(Node body) implements Node
    {
    }

    /** \left( ... \right)：两侧括号按内容高度纵向拉伸。 */
    public record Delim(String open, Node body, String close) implements Node
    {
    }

    /** matrix / pmatrix / bmatrix / vmatrix：按行、单元格排；aligned 表示按 & 对齐（偶数列右对齐、奇数列左对齐）。 */
    /** \hat / \bar / \vec / \tilde / \dot：在正文上方压一个记号。 */
    public record Accent(Node body, String mark, float scale) implements Node
    {
    }

    public record Matrix(List<List<Node>> rows, String open, String close, boolean aligned) implements Node
    {
    }

    private MathFormula()
    {
    }

    public static Node parse(String source)
    {
        return new Parser(tokenize(source)).rowUntil(Set.of());
    }

    private static List<String> tokenize(String source)
    {
        final List<String> tokens = new ArrayList<>();
        int i = 0;

        while (i < source.length())
        {
            final char c = source.charAt(i);

            if (Character.isWhitespace(c))
            {
                i++;
                continue;
            }

            if (c == '\\')
            {
                // 两个反斜杠 = 换行（矩阵 / 方程组）
                if (i + 1 < source.length() && source.charAt(i + 1) == '\\')
                {
                    tokens.add(ROW_BREAK);
                    i += 2;
                    continue;
                }

                final int start = i;
                i++;

                while (i < source.length() && Character.isLetter(source.charAt(i)))
                {
                    i++;
                }

                if (i == start + 1 && i < source.length())
                {
                    i++;
                }

                tokens.add(source.substring(start, i));
                continue;
            }

            if (c == '{' || c == '}' || c == '^' || c == '_' || c == '&')
            {
                tokens.add(String.valueOf(c));
                i++;
                continue;
            }

            if (Character.isDigit(c))
            {
                final int start = i;

                while (i < source.length() && (Character.isDigit(source.charAt(i)) || source.charAt(i) == '.'))
                {
                    i++;
                }

                tokens.add(source.substring(start, i));
                continue;
            }

            if (Character.isLetter(c) && c < 0x2E80)
            {
                final int start = i;

                while (i < source.length() && Character.isLetter(source.charAt(i)) && source.charAt(i) < 0x2E80)
                {
                    i++;
                }

                tokens.add(source.substring(start, i));
                continue;
            }

            tokens.add(String.valueOf(c));
            i++;
        }

        return tokens;
    }

    private static final class Parser
    {
        private final List<String> tokens;
        private int index;

        private Parser(List<String> tokens)
        {
            this.tokens = tokens;
        }

        private boolean has()
        {
            return this.index < this.tokens.size();
        }

        private String peek()
        {
            return this.has() ? this.tokens.get(this.index) : "";
        }

        private String next()
        {
            return this.has() ? this.tokens.get(this.index++) : "";
        }

        private boolean take(String expected)
        {
            if (this.peek().equals(expected))
            {
                this.index++;
                return true;
            }

            return false;
        }

        private Row rowUntil(Set<String> stops)
        {
            final List<Node> items = new ArrayList<>();

            while (this.has() && stops.contains(this.peek()) == false)
            {
                final String token = this.peek();

                if (token.equals("^") || token.equals("_"))
                {
                    this.next();
                    final Node script = this.argument();

                    if (items.isEmpty())
                    {
                        items.add(new Sym("", false));
                    }

                    final Node last = items.remove(items.size() - 1);
                    final Node base = last instanceof Script previous ? previous.base() : last;
                    Node sub = last instanceof Script previous ? previous.sub() : null;
                    Node sup = last instanceof Script previous ? previous.sup() : null;

                    if (token.equals("^"))
                    {
                        sup = script;
                    }
                    else
                    {
                        sub = script;
                    }

                    items.add(new Script(base, sub, sup, isLimitOperator(base)));
                    continue;
                }

                items.add(this.atom());
            }

            return new Row(items);
        }

        private Node argument()
        {
            if (this.peek().equals("{"))
            {
                this.next();
                final Node body = this.rowUntil(Set.of("}"));
                this.take("}");
                return body;
            }

            return this.atom();
        }

        /** 读 {name} 形式的名字（\begin{matrix} / \end{matrix}）。 */
        private String bracedName()
        {
            if (this.take("{") == false)
            {
                return "";
            }

            final StringBuilder name = new StringBuilder();

            while (this.has() && this.peek().equals("}") == false)
            {
                name.append(this.rawToken(this.next()));
            }

            this.take("}");
            return name.toString();
        }

        private Node atom()
        {
            final String token = this.next();

            if (token.isEmpty())
            {
                return new Text("");
            }

            switch (token)
            {
                case "{":
                {
                    final Node body = this.rowUntil(Set.of("}"));
                    this.take("}");
                    return body;
                }
                case "\\frac":
                case "\\dfrac":
                case "\\tfrac":
                    return new Frac(this.argument(), this.argument());
                case "\\sqrt":
                    return new Root(this.argument());
                case "\\text":
                case "\\mathrm":
                case "\\operatorname":
                case "\\mathbf":
                case "\\mathit":
                case "\\mathcal":
                case "\\mathsf":
                case "\\boldsymbol":
                {
                    if (this.take("{"))
                    {
                        final StringBuilder text = new StringBuilder();

                        while (this.has() && this.peek().equals("}") == false)
                        {
                            text.append(this.rawToken(this.next()));
                        }

                        this.take("}");
                        return new Text(text.toString());
                    }

                    return new Text(this.rawToken(token));
                }
                case "\\left":
                {
                    // \left. / \right. 表示"这一侧不画括号"
                    String open = this.rawToken(this.next());
                    final Node body = this.rowUntil(Set.of("\\right"));
                    String close = "";

                    if (this.take("\\right"))
                    {
                        close = this.rawToken(this.next());
                    }

                    open = open.equals(".") ? "" : open;
                    close = close.equals(".") ? "" : close;
                    return new Delim(open, body, close);
                }
                case "\\hat":
                case "\\widehat":
                case "\\check":
                    return new Accent(this.argument(), "^", 0.72F);
                case "\\bar":
                case "\\overline":
                    return new Accent(this.argument(), "\u00AF", 1.0F);
                case "\\vec":
                    return new Accent(this.argument(), "\u2192", 0.72F);
                case "\\tilde":
                case "\\widetilde":
                    return new Accent(this.argument(), "~", 0.72F);
                case "\\dot":
                    return new Accent(this.argument(), "\u00B7", 0.72F);
                case "\\begin":
                    return this.environment();
                default:
                    break;
            }

            if (token.equals(ROW_BREAK))
            {
                return new Text(" ");
            }

            final String glyph = glyph(token);

            if (glyph == null)
            {
                return new Text(this.rawToken(token));
            }

            return new Sym(glyph, isItalic(token, glyph));
        }

        /** \begin{env} 单元格 & 分隔、\ 换行 \end{env}。 */
        private Node environment()
        {
            final String env = this.bracedName().toLowerCase(Locale.ROOT);
            final List<List<Node>> rows = new ArrayList<>();
            List<Node> cells = new ArrayList<>();

            while (this.has() && this.peek().equals("\\end") == false)
            {
                cells.add(this.rowUntil(Set.of("&", ROW_BREAK, "\\end")));

                if (this.take("&"))
                {
                    continue;
                }

                if (this.take(ROW_BREAK))
                {
                    // 行距参数 \\[6pt] 直接跳过，不影响排版（行高由内容决定）
                    if (this.peek().equals("["))
                    {
                        while (this.has() && this.take("]") == false)
                        {
                            this.next();
                        }
                    }

                    rows.add(cells);
                    cells = new ArrayList<>();
                    continue;
                }

                break;
            }

            if (cells.isEmpty() == false && cells.stream().anyMatch(this::nonEmpty))
            {
                rows.add(cells);
            }

            if (this.take("\\end"))
            {
                this.bracedName();
            }

            final String open = env.startsWith("p") ? "(" : env.startsWith("b") ? "[" : env.startsWith("v") ? "|" : "";
            final String close = env.startsWith("p") ? ")" : env.startsWith("b") ? "]" : env.startsWith("v") ? "|" : "";
            final boolean aligned = env.equals("aligned") || env.equals("align") || env.equals("split")
                    || env.equals("gathered") || env.equals("cases") || env.equals("array");

            return new Matrix(rows, open, close, aligned);
        }

        private boolean nonEmpty(Node node)
        {
            return node instanceof Row row ? row.items().isEmpty() == false : true;
        }

        private String rawToken(String token)
        {
            if (token.equals(ROW_BREAK))
            {
                return " ";
            }

            return token.startsWith("\\") ? token.substring(1) : token;
        }

        private static boolean isLimitOperator(Node node)
        {
            if (node instanceof Sym sym)
            {
                return sym.text().equals("\u2211") || sym.text().equals("\u220F")
                        || sym.text().equals("\u222B") || sym.text().equals("\u222E");
            }

            return false;
        }

        private static boolean isItalic(String token, String glyph)
        {
            if (token.startsWith("\\"))
            {
                return false;
            }

            return Character.isLetter(glyph.codePointAt(0)) && glyph.codePointAt(0) < 0x2E80;
        }
    }

    /** 命令 / 字符 → 实际画的 Unicode 字形；返回 null 表示当作普通文本。 */
    private static String glyph(String token)
    {
        if (token.startsWith("\\"))
        {
            return COMMANDS.get(token.toLowerCase(Locale.ROOT));
        }

        switch (token)
        {
            case "-":
                return "\u2212";
            case "*":
                return "\u22C5";
            default:
                return token;
        }
    }

    private static final java.util.Map<String, String> COMMANDS = buildCommands();

    private static java.util.Map<String, String> buildCommands()
    {
        final java.util.Map<String, String> map = new java.util.HashMap<>();

        map.put("\\alpha", "\u03B1");
        map.put("\\beta", "\u03B2");
        map.put("\\gamma", "\u03B3");
        map.put("\\delta", "\u03B4");
        map.put("\\epsilon", "\u03B5");
        map.put("\\theta", "\u03B8");
        map.put("\\lambda", "\u03BB");
        map.put("\\mu", "\u03BC");
        map.put("\\pi", "\u03C0");
        map.put("\\rho", "\u03C1");
        map.put("\\sigma", "\u03C3");
        map.put("\\tau", "\u03C4");
        map.put("\\phi", "\u03C6");
        map.put("\\omega", "\u03C9");
        map.put("\\Delta", "\u0394");
        map.put("\\Sigma", "\u03A3");
        map.put("\\Omega", "\u03A9");
        map.put("\\infty", "\u221E");
        map.put("\\times", "\u00D7");
        map.put("\\cdot", "\u22C5");
        map.put("\\div", "\u00F7");
        map.put("\\pm", "\u00B1");
        map.put("\\le", "\u2264");
        map.put("\\leq", "\u2264");
        map.put("\\ge", "\u2265");
        map.put("\\geq", "\u2265");
        map.put("\\ne", "\u2260");
        map.put("\\neq", "\u2260");
        map.put("\\approx", "\u2248");
        map.put("\\equiv", "\u2261");
        map.put("\\sum", "\u2211");
        map.put("\\prod", "\u220F");
        map.put("\\int", "\u222B");
        map.put("\\oint", "\u222E");
        map.put("\\to", "\u2192");
        map.put("\\rightarrow", "\u2192");
        map.put("\\leftarrow", "\u2190");
        map.put("\\Rightarrow", "\u21D2");
        map.put("\\in", "\u2208");
        map.put("\\notin", "\u2209");
        map.put("\\angle", "\u2220");
        map.put("\\degree", "\u00B0");
        map.put("\\ldots", "\u2026");
        map.put("\\cdots", "\u22EF");
        map.put("\\circ", "\u00B0");
        map.put("\\dots", "\u2026");
        map.put("\\nabla", "\u2207");
        map.put("\\partial", "\u2202");
        map.put("\\varepsilon", "\u03B5");
        map.put("\\varphi", "\u03C6");
        map.put("\\vartheta", "\u03D1");
        map.put("\\parallel", "\u2225");
        map.put("\\perp", "\u22A5");
        map.put("\\langle", "\u27E8");
        map.put("\\rangle", "\u27E9");
        map.put("\\lVert", "\u2016");
        map.put("\\rVert", "\u2016");
        map.put("\\vert", "|");
        map.put("\\mid", "|");
        map.put("\\ast", "*");
        map.put("\\star", "\u22C6");
        map.put("\\quad", "  ");
        map.put("\\qquad", "    ");
        map.put("\\,", " ");
        map.put("\\;", " ");
        map.put("\\:", " ");
        map.put("\\!", "");
        map.put("\\ ", " ");
        // 配置里常把换行写成字面量 \n：公式里当空格，别让它变成字母 n
        map.put("\\n", " ");
        map.put("\\r", " ");
        map.put("\\t", " ");
        return map;
    }
}
