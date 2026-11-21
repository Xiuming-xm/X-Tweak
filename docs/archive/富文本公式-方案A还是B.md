# 富文本公式：方案 A（迷你排版器）还是 B（纯文本语法）

> 决策建议，未落代码。当前实现见 `util/RichText.java`：`$...$` 走「字符串替换 + Unicode 近似」。

## 现状为什么是死路

`mathToUnicode()` 是纯字符串替换：`replaceCommand(\frac)` 把 `\frac{a}{b}` 摊成 `a/b`，上下标靠
`x^2 → x²` 的字符表。它没有文法、没有嵌套、没有排版，所以：

- `\frac{\frac{a}{b}}{c}`、`x^{2n}`、`\sqrt{x+1}` 这类一定会出错；
- 错误是静默的（输出一串谁也看不懂的字符），用户只会觉得"LaTeX 坏了"；
- 每修一个 case 都要加一条 `.replace()`，而替换顺序会互相踩 —— 这就是"打补丁收益很低"的根因。

## A 与 B 的实际代价

| | A. 迷你排版器 | B. 纯文本语法 |
|---|---|---|
| 解析 | 递归下降，支持嵌套 `{}` | 不需要 |
| 布局 | 上下标 0.7 缩放 + 基线偏移；分式：分子/分母各一行 + 横线；根号：`√` + 上横线（用 fill 画） | 不需要 |
| 渲染 | **必须自绘**：MC 的 tooltip 是 `Component`，而 `Style` 没有"字号/基线"，无法表达上下标与分式 → 需要自己的 tooltip 渲染器（背景、换行、贴边收拢） | 继续走 `Component`/`§`，零改动 |
| 缓存 | 布局树按行缓存即可；纹理缓存**不必要**（一屏 tooltip 通常 < 200 个字形） | 无 |
| 规模 | 600~900 行 + 一个 tooltip 渲染器 | 删代码，收益为负的维护量 |
| 风险 | 换行/贴边/多语言字宽是对齐全靠 `Font.width`，需实机调 | 低 |

关键结论：**A 的难点不在公式，在 tooltip 渲染路径**。只要接受"配置 tooltip 由我们自己画"，
公式排版反而是三百行以内的确定性代码；不接受自绘 tooltip，A 根本无处落脚（`Component` 表达不了分式）。

## 建议：选 A，但按下面的边界做

1. **只用一条渲染路径**：`MathLayout`（解析→布局树）产出"字形 + 变换"的绘制指令，
   由自绘 tooltip 逐条画；不支持的命令**降级回现有 Unicode 文本**，永不渲染乱码。
2. **公式集只收三样**：上下标（可嵌套一层）、`\frac`、`\sqrt`，加现有符号表。
   矩阵、`\sum` 上下限、多行对齐明确不做。
3. **不做纹理缓存**：布局结果按公式字符串缓存，绘制每帧直接画（一屏 tooltip 的字形数微不足道）。
4. **先量再写**：统计现有 lang/文档里有 `$...$` 的 tooltip 数量。若 < 5 条，说明需求本身就是伪需求——
   那就选 B（保留符号替换 + 严格富文本），把省下的时间还给功能本身。
5. 富文本（粗斜体/颜色/列表）维持现状的 `Component` 路径，只有含公式的行改走自绘；两套并存但互不侵入。

一句话：**A 是对的，但要连 tooltip 一起接管，且限定三样语法**；B 只在"公式其实没人用"时才是理性选择。

---

## 参考实现：AE2ProtoRequests（MurthiNext）

`github.com/MurthiNext/AE2ProtoRequests` 用约 800 行走了 A 路线，结构可以直接照搬：

| 文件 | 作用 | 关键做法 |
|---|---|---|
| `api/math/LatexFormula.java`（374 行） | 递归下降解析（加减乘除/分式/根号/函数/上下标），带 32 层嵌套上限 | 产物是 AST record；同一个 AST 还能 `evaluate(x)` 用于画函数图 |
| `client/tooltip/FormulaLayout.java`（401 行） | 布局树 | `Box{width, ascent, descent, draw}`，组合出 `Composite / Text / Scaled / Rule`；`em` 取 `—` 字宽 |
| `client/tooltip/FormulaClientTooltip.java`（36 行） | 接进原版 tooltip | `implements ClientTooltipComponent`，只实现 `getHeight/getWidth/renderImage`，按 `ascent` 平移后 `layout.draw` |
| `client/tooltip/TooltipRenderer.java` | tooltip 元素改造 | 把文本行换成 `Either.right(TooltipComponent)`，**没有重写整个 tooltip** |

几个值得抄的细节：

- **分数线**：按设备像素行铺 `fill`，用 alpha 还原亚像素覆盖率，并对齐到设备像素 —— 否则横线会随缩放抖动。
- **上下标**：`Scaled(0.72)`，上标基线 `-base.ascent*0.65`、下标 `base.descent + small.ascent*0.2`。
- **根号**：按内容高度选一档"分级字形"再缩放，顶栏从字形右上角 `RADICAL_TIP` 开始铺 —— 比硬拉伸好看得多。
- **分级括号**：他们用资源包字体（`latex_roman / latex_math / latex_size1..4`）提供大号定界符，选档规则照 TeX 的 `\delimiterfactor / \delimitershortfall`。我们第一版可以先用 `Scaled` 缩放普通字形，省掉字体资源。

对 X-Tweak 的意义：**A 的成本比我上一版估计低**——真正难的不是排版，而是"能不能挂进 tooltip"。
他们证明两条捷径可行：(1) 公式作为 `ClientTooltipComponent` 嵌进原版 tooltip 管线，不必自绘背景/换行；
(2) 解析器与布局树分离，布局树只依赖 `Font` 的度量，可以单测。

待确认的一点：malilib 的配置 tooltip 是否走原版 `GuiGraphics.setTooltipForNextFrame` 管线；
若走原版，挂载点与参考实现完全一致；若 malilib 自己画，就要在它绘 tooltip 的地方插一层。
