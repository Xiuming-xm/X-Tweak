package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.StackedBarsGuiAccessor;
import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * 堆叠显示血量 / 护甲。
 *
 * <h2>1. 选定实现</h2>
 *
 * <p>{@code git ls-remote --heads } 列出 18 个 head，
 * 其中<b>有 {@code 1.21.11}</b>（370f907}），其 {@code gradle.properties} 原文是</p>
 * <pre>
 * project.libs=1.21.11-SNAPSHOT
 * mod.id=堆叠条
 * mod.license=
 * mod.version=21.11.0
 * environments.client=required
 * environments.server=unsupported
 * </pre>
 * <p>与本工程（1.21.11 + Java 21 + Mojang 官方映射）逐字对上，所以直接以该分支为蓝本。</p>
 *
 * <h2>2. 贴图的取舍（本实现<b>没有</b>复制任何外部贴图）</h2>
 *
 * <p>这条护甲/血量条的另一套本工程的做法把代码与素材分开授权，素材部分保留所有权利、
 * 不允许再分发。因此本工程<b>一张外部贴图都没有复制</b>：
 * 护甲与心形全部走<b>原版 sprite</b>
 * （{@code hud/heart/*}、{@code hud/armor/*}）。行数数字在本轮（用户要求）之后
 * <b>统一用原版字体</b>画（{@code Minecraft.getInstance().font} +
 * {@code GuiGraphics.drawString} 的 shadow 参数）——
 * 早先那条「自带的 microfont 点阵贴图」路径（{@code microfont.png} /
 * {@code pixel_x.png} / {@code PixelDigitFont}）已经<b>整条删除</b>，
 * 见 {@link #drawRowCount} 的注释。</p>
 *
 * <p><b>唯一例外是「细节盔甲」的护甲条贴图</b>：那两张图用户已明确授权使用
 * （它自己重绘过），授权与取舍见 {@link ArmorDetailRenderer} 类注释第 2 节。</p>
 *
 * <h2>3. 实现机制（本工程自己的结论）</h2>
 *
 * <p>这条血量/护甲条<b>不是</b>在数值上叠个数字，而是<b>整个接管血量条 / 护甲条的绘制</b>：</p>
 * <ul>
 *   <li>自己的 {@code renderHearts}，把血量按 20 点（10 颗心）一行<b>向上堆叠</b>，
 *       行间距写死 10 像素（{@code currentPosY = posY - (currentHeart / 10) * 10}）。</li>
 *   <li>{@code normalHearts = Math.min(10, ceil(maxHealth / 2))}，即一行封顶 10 颗心。</li>
 *   <li>同样的堆叠逻辑用在护甲值上。</li>
 *   <li>在状态栏旁边画「行数」（形如 {@code 3x}），本轮起统一用原版字体画。</li>
 *   <li>血量条 = 血量 + 行数；护甲条 = 护甲 + 行数。</li>
 *   <li>{@code client/handler/GuiLayerHandler.java:23-61} —— 全部通过 PuzzlesLib 的
 *       {@code GuiLayersContext} <b>替换</b>原版的 {@code PLAYER_HEALTH} /
 *       {@code ARMOR_LEVEL} 图层，并用 {@code ScreenHelper.getLeftStatusBarHeight(...)}
 *       复用原版的纵向堆叠布局（护甲在血量上方、吸收心每多一行再抬高一行）。</li>
 *
 * </ul>
 *
 * <p>本工程 common 子项目<b>没有 MixinExtras、也没有 accesswidener</b>，
 * 而 PuzzlesLib 的 {@code GuiLayersContext} 依赖整套 PuzzlesLib —— 不引入。
 * 于是本实现换了等价的手段（下一节），<b>保留「堆叠 + 数字」这个可观察结果</b>，
 * 放弃常见的「自定义配色图标集」（那一部分正是 ARR 贴图所在）。</p>
 *
 * <h2>4. 本实现怎么做到「和该功能看着一样」</h2>
 *
 *
 * <p><b>为什么必须在 HEAD 取消整个 {@code renderPlayerHealth}，而不是只拦 {@code renderHearts}</b>：
 * 原版把纵向布局全算在这个方法内部（javap {@code Gui.txt:2253} 起）——
 * {@code k = guiHeight - 39}（血量基线，{@code istore 10}）、
 * {@code rows = ceil((maxHealth + absorption) / 20)}（{@code istore 13}）、
 * {@code 行距 = max(10 - (rows - 2), 3)}（{@code istore 14}）、
 * {@code n = k - 10}（护甲基线，{@code istore 15}）、
 * 饥饿条用 {@code k} 且画完 {@code iinc 15, -10}、氧气泡用被减过的 {@code 15}。
 * 只拦 {@code renderHearts} 的话，护甲 / 饥饿 / 氧气仍按「血量只有 1 行」的位置画，
 * 会直接压在向上堆叠出来的血量行上。整体接管 + 自己按原版同一套算式排「基线固定、
 * 向上堆叠」（{@link #healthBaseY} / {@link #totalRows} / {@link #armorY}），
 * 才能既堆叠又不互相压 —— 这正是该功能
 * 借用 {@code ScreenHelper.getLeftStatusBarHeight(...)} 想达到的效果。</p>
 *
 * <p><b>勘误（本轮实测1.21.11 源码）</b>：1.21.11 那一版
 * <b>并不真的把多行画出来</b> —— {@code 血量条渲染器} 的
 * {@code normalHearts = Math.min(10, ceil(maxHealth / 2))} 把循环钉死在 10 颗心，
 * {@code 护甲条渲染器.java:40} 也只有一个 10 图标的循环；
 * 它靠 满行数渲染器 的 {@code Nx} 数字（与 PuzzlesLib 的
 * {@code getLeftStatusBarHeight} 布局）来表达「还有几行」。
 * 本实现按用户要求做成<b>真的多行堆叠</b>（一行 10 个槽、放不下才换行、往上堆），
 * 这是原版 {@code Gui.renderHearts} 自己处理「超过 10 颗心」时的做法，
 * 同时保留那套 {@code Nx} 满行数语义（见 {@link #drawRowCount}）。</p>
 *
 * <h2>5. javap 证据（1.21.11 官方映射 jar，{@code javap -p -c}）</h2>
 *
 * <p>目标 jar：</p>
 * <pre>
 *
 *   1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\
 *   minecraft-merged-3e23b60c67-1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2.jar
 * </pre>
 *
 * <p>目标类身份（血泪教训第 1 条 —— interface 必须写成 interface，优先 class）：</p>
 * <pre>
 * javap -p -cp &lt;jar&gt; net.minecraft.client.gui.Gui
 *   → public class net.minecraft.client.gui.Gui { ... }                  ← class，不是 interface
 * javap -p -cp &lt;jar&gt; net.minecraft.client.gui.GuiGraphics
 *   → public class net.minecraft.client.gui.GuiGraphics { ... }          ← class，不是 interface
 * javap -p -cp &lt;jar&gt; 'net.minecraft.client.gui.Gui$HeartType'
 *   → final class ... Gui$HeartType extends java.lang.Enum&lt;...&gt;
 *     ← 注意<b>没有 {@code public}</b>：心形枚举是 Gui 的「私有嵌套类」，
 *       包外写不出 {@code Gui.HeartType} 这个类型名（本实现的应对见
 *       {@link HeartSprites} 的类注释）
 * </pre>
 *
 * <p>注入目标的方法签名与<b>出现次数</b>（写 {@code @At} 前必须数过）：</p>
 * <pre>
 *
 *   private void renderPlayerHealth(net.minecraft.client.gui.GuiGraphics);
 *     调用点出现次数 = 1   （Gui.txt:1460，在 renderHotbarAndDecorations 里）
 *
 *   private static void renderArmor(net.minecraft.client.gui.GuiGraphics, Player, int, int, int, int);
 *     调用点出现次数 = 1   （Gui.txt:335，唯一调用点）
 *
 *   private void renderHearts(GuiGraphics, Player, int, int, int, int, float, int, int, int, boolean);
 *
 *   private void renderHeart(GuiGraphics, Gui$HeartType, int, int, boolean, boolean, boolean);
 *
 *   private void renderFood(GuiGraphics, Player, int, int);
 *
 *   private void renderAirBubbles(GuiGraphics, Player, int, int, int);
 *
 *   private Gui$ContextualInfo nextContextualInfoState();
 * </pre>
 * <p>全部只写 {@code @At("HEAD")}，<b>一个 {@code @At(target = "Lnet/minecraft/...")} 字符串都没有</b>
 * （本工程实测那会被 Loom 重映射成 {@code LLnet/minecraft/...} 导致启动崩 —— 硬约束第 4 条）。</p>
 *
 * <p>{@code renderPlayerHealth} 的字节码关键片段（偏移量为 javap 原样，Gui.txt:2253 起）：</p>
 * <pre>
 * 189: guiWidth() / iconst_2 / idiv / bipush 91 / isub        → istore 8   // 8  = 左起 x
 * 211: guiHeight() / bipush 39 / isub                          → istore 10  // 10 = 血量基线 k
 * 220: getAttributeValue(Attributes.MAX_HEALTH) / Math.max(displayHealth, ceilHealth) / Math.max
 *                                                              → fstore 11  // 11 = maxHealth
 * 240: player.getAbsorptionAmount() / Mth.ceil                  → istore 12  // 12 = 吸收点数
 * 249: (11 + 12) / 2.0f / 10.0f / Mth.ceil                      → istore 13  // 13 = rows
 * 266: bipush 10 / iload 13 / iconst_2 / isub / isub / iconst_3 / Math.max
 *                                                              → istore 14  // 14 = 行距
 * 279: iload 10 / bipush 10 / isub                              → istore 15  // 15 = 护甲基线 n
 * 335: invokestatic Gui.renderArmor(GuiGraphics, Player, 10, 13, 14, 8)
 * 369: invokevirtual Gui.renderHearts(GuiGraphics, Player, 8, 10, 14, 16, f, ...)
 * 386: iload 18 / ifne 415        // 18 = getVehicleMaxHearts(vehicle)
 * 402: invokevirtual Gui.renderFood(GuiGraphics, Player, 10, 9)
 * 412: iinc 15, -10               // 画完饥饿条，护甲基线再抬一行
 * 426: invokevirtual Gui.renderAirBubbles(GuiGraphics, Player, 18, 15, 9)
 * </pre>
 * <p>本类的 {@link #healthBaseY} / {@link #healthLeftX} / {@link #vanillaHealthY}
 * 就是重现上面 {@code istore 8 / 10 / 13} 三段算式。</p>
 *
 * <p>贴图 id 的字符串常量池证据（确认没有把 sprite 路径记错）：</p>
 * <pre>
 * javap -p -c 'net.minecraft.client.gui.Gui$HeartType'
 *   hud/heart/container / container_blinking / container_hardcore / container_hardcore_blinking
 *   hud/heart/full / full_blinking / half / half_blinking
 *   hud/heart/hardcore_full / hardcore_full_blinking / hardcore_half / hardcore_half_blinking
 *   hud/heart/poisoned_* / withered_* / absorbing_* / frozen_*（各 4 个变体）
 * javap -p -c net.minecraft.client.gui.Gui   （&lt;clinit&gt;）
 *   hud/armor_full / hud/armor_half / hud/armor_empty
 *   hud/food_full / hud/food_half / hud/food_empty（+ _hunger 变体）
 *   hud/air / hud/air_bursting / hud/air_empty
 * </pre>
 * <p>{@code Gui$HeartType.getSprite(ZZZ)Lnet/minecraft/resources/Identifier;} 本身是
 * <b>public</b> 方法、枚举常量也是 {@code public static final} —— 但那个<b>类</b>是私有嵌套类，
 * 所以包外只能通过 {@link HeartSprites} 按同一规则拼贴图 id，<b>不需要 accesswidener</b>，
 * 这正是该功能开 accesswidener 那 8 个字段的公开替代路径（见
 * {@link HeartSprites} 的类注释里那句 javac 报错的原文）。</p>
 *
 * <h2>6. 与「更精细的显示生命值」(该功能) 的兼容（<b>本轮改成「共存 + 整合」</b>）</h2>
 *
 * <p>两者都改同一根血量条。⚠️ 早先的设计是「该功能打开时本功能的血量部分自动让位」，
 * 用户实测的后果是「<b>堆叠血量完全无效、连左侧 Nx 都没有</b>」（{@code renderPlayerHealth}
 * 的 HEAD 注元直接 return，本类一行都不执行）。用户已决定改成<b>共存</b>：</p>
 * <ol>
 *
 *   <li><b>最后一颗心也精细</b>：{@link #renderHealthBar} 在画心之前调用
 *       {@link PreciseHeartRenderer#beginPass}（参数 {@code (player, leftX, healthY,
 *       ROW_SPACING, maxHealth)}）、画完调用 {@link PreciseHeartRenderer#endPass}，
 *       而 {@code PreciseHeartGraphicsMixin} 是按
 *       {@code (贴图 id, x, y)} 匹配后压 scissor 的 —— 两边的坐标算式本来就等价
 *       （一行 {@link #PER_ROW} 槽、槽距 {@link #ICON_SEPARATION}、行距 {@link #ROW_SPACING}），
 *       所以它裁的正是我们画的那颗心。<b>精细能力被整合进堆叠渲染</b>，
 *       不再需要谁给谁让位。</li>
 *
 *
 * </ol>
 *
 * <p><b>副作用（如实说明）</b>：该功能打开时，原版那条血量条不再被绘制，
 * 但「最后一颗心按比例」这件事被本功能接管 —— 也就是说常见的
 * {@code preciseHeartsAbsorption} / {@code preciseHeartsMinPixels} 两个子设置仍然生效
 * （它们是在 {@code beginPass} / {@code clipWidth} 里读的），
 * 唯一不再发生的是「原版布局下的血量条」本身。</p>
 *
 * <h2>7. 纯客户端</h2>
 *
 * <p>只读客户端玩家自己的 {@code getHealth()/getAbsorptionAmount()/getArmorValue()}，
 * 只改 HUD 的绘制调用，不发包、不写实体、不改服务端任何逻辑
 * （该功能 {@code gradle.properties} 里 {@code environments.server=unsupported}）。</p>
 *
 * <h2>8. 与常见的关系（本轮：兼容 <b>+ 把功能做进来</b>）</h2>
 *
 * <p>用户包里装了 {@code [1.21.11] 该功能对应的jar}
 * （mod id {@code 该功能}，当前在既有环境里是 {@code .disabled}），两者都改护甲条。
 * 完整字节码分析写在 {@link #细节护甲条()} 的注释里，这里只给结论：</p>
 * <ol>
 *
 *
 *   <li><b>血量与血量行数照旧归我们</b>（它不碰 {@code hud/heart/*}）。</li>
 *
 * </ol>
 */
public final class StackedBarsRenderer
{
    /** 一行最多 10 颗心 / 10 个护甲图标（原版 {@code renderHearts} 与 {@code renderArmor} 的 {@code % 10}）。 */
    private static final int PER_ROW = 10;

    /** 一颗心 / 一个护甲图标的目标边长（{@code Gui.renderHeart} 里写死的 9）。 */
    private static final int ICON_SIZE = 9;

    /** 同一行内两个图标的水平间距（原版 {@code u * 8}）。 */
    private static final int ICON_SEPARATION = 8;

    /**
     * 堆叠行之间的纵向间距（像素）—— 该功能 {@code 血量条渲染器} 写死 10。
     *
     * <p>{@code public} 是因为 {@link ArmorDetailRenderer}（「细节盔甲」）要按<b>同一个</b>
     * 行距，在「当前护甲行」<b>下面</b>补一整行阴影护甲（本轮用户确认的最终形态，
     * 见 {@link ArmorDetailRenderer} 类注释第 8 节）。两边的行距必须是同一个数，
     * 否则那一行与血量堆的相对位置会错开。</p>
     */
    public static final int ROW_SPACING = 10;

    /** 护甲条相对血量基线的偏移（原版 {@code n = k - 10}，javap {@code Gui.txt:279-284}）。 */
    private static final int ARMOR_OFFSET = 10;

    /** 血量条左起 x 相对 GUI 中线的偏移（原版 {@code guiWidth/2 - 91}，javap {@code Gui.txt:189-198}）。 */
    private static final int LEFT_X_OFFSET = 91;

    /** 血量基线 y 相对 GUI 底部的偏移（原版 {@code guiHeight - 39}，javap {@code Gui.txt:211-218}）。 */
    private static final int HEALTH_Y_FROM_BOTTOM = 39;

    /**
     * 一行血量满是多少点 = 10 颗心 × 2 点 = <b>20 点</b>。
     *
     * <p>这是「行数」换算的分母，与同类模组 {@code 满行数渲染器.drawBarRowCount(..., 20)}
     * 里那个默认的 {@code maxRowCount} 等价；也正是原版一行心的容量
     * （javap {@code Gui.txt:2559} 起 {@code renderHearts} 的 {@code % 10} 是列、
     * 每颗心 2 点血量）。</p>
     */
    private static final int HEALTH_POINTS_PER_ROW = 20;

    /**
     * 一行护甲满是多少点 = 10 个图标 × 2 点 = <b>20 点</b>，<b>不是 10</b>。
     *
     * <p>⚠️ 上一版这里用的分母是 {@link #PER_ROW}（10），于是 11~20 点护甲会被算成 2 行：
     * 「满行数」多报一倍，还会多画一整行空图标 —— 与用户报的「显示很奇怪」对得上。
     * 两个该功能都是按 <b>20 点一行</b>算的：</p>
     * <ul>
     *   <li> {@code 护甲条渲染器.java:40} 的循环变量是
     *       「第几个图标」，判定一律写成 {@code currentArmorPoint * 2 + 1}（下标 × 2 = 点），
     *       而 {@code 数值条叠加层.renderArmorLevelBar} 传给
     *       {@code drawBarRowCount} 的 {@code maxRowCount} 就是默认的 20。</li>
     *
     * </ul>
     *
     * <p>{@code public} 是因为 {@link ArmorDetailRenderer}（本轮把细节盔甲的功能做进来）
     * 也要按「一行 20 点」定位当前那一行 —— 这个数必须是<b>同一个</b>，
     * 否则两边的行数会算出不同的结果。</p>
     */
    public static final int ARMOR_POINTS_PER_ROW = 20;

    /**
     * 溢出层（= 不是「当前数值所在行」的那些行）的图标用的 <b>阴影色</b>。
     *
     * <p>作用范围：<b>只有「当前数值所在的那一行」不压暗</b>，其余行都用它 —— 一眼看出
     * 哪一行是真身、哪几行是垫在下面 / 上面的溢出层。</p>
     *
     * <p>⚠️ <b>本轮修复（用户实测）：上一版这里是 {@code 0xA0000000}，画出来是纯黑剪影。</b>
     * {@code GuiGraphics.blitSprite(..., color)} / {@code blit(..., color)} 的最后一个参数是
     * <b>乘法 tint</b>（顶点色 × 贴图色，含 alpha），RGB 乘 0 的结果就是「黑色剪影」——
     * 用户看到的现象正是「溢出层变成黑底 / 黑色的护甲背景」。
     * 现在改成「保留贴图形状、整体压暗 + 半透明」的阴影：
     * RGB 乘 {@code 0x60}（37.6%）、alpha 乘 {@code 0xA0}（62.7%），
     * 于是续行读起来是「阴影里的护甲 / 心形」，而不是一块黑。</p>
     *
     * <p><b>作用范围</b>：只给<b>非第一行</b>的图标 —— 第一行（血量基线 {@code row 0}）
     * 恒为真身、画亮；它上面那几行是叠上去的续行，用本阴影色。
     * 这样「第二行」读起来永远是接在第一行之上的续行，而不是反过来盖住第一行。</p>
     *
     * <p>{@link ArmorDetailRenderer} 也用这个常量：既画当前护甲行里缺值得那几格，
     * 也铺「真身底下那一层」阴影护甲（两者同坐标，真身随后压在上面）。</p>
     */
    public static final int OVERFLOW_TINT = 0xA0606060;

    /** 行数文字的颜色（不透明白，与原版数字在 HUD 上的常用色一致）。 */
    private static final int NUMBER_COLOR = 0xFFFFFFFF;

    /**
     * 行数文字右边缘离「栏左端」留几个像素 —— 该功能
     * 满行数渲染器 那条 {@code posX -= 7}（配合
     * {@code 数值条叠加层} 传进来的 {@code posX - 2}）展开之后的净结果就是 2：
     * 数字 sprite 3 宽 + 字距 4 + 'x' sprite 3 宽 = 最右端停在 {@code 左端 - 2}。
     *
     * <p>本轮改成原版字体后这个锚点<b>一个像素都没有动</b>：变的只是「文字有多宽」
     * 由 {@code Font.width} 给出，右边缘仍然停在 {@code 左端 - NUMBER_GAP}。</p>
     */
    private static final int NUMBER_GAP = 2;

    /**
     * 行数文字在<b>本行图标里的纵向居中</b>所用的字高（原版字体 8 像素高的数字）。
     *
     * <p>算式是 {@code textY = rowY + (ICON_SIZE - FONT_LINE_HEIGHT) / 2}：9 像素的图标
     * 装 8 像素高的字，上下各留半像素，整数除法的结果是 {@code +0}，
     * 也就是「字的顶边与本行图标顶边齐平、底边高 1 像素」——
     * 与同类模组字体分支的 {@code posY + 1} 落在同一条视觉中线上。</p>
     */
    private static final int FONT_LINE_HEIGHT = 8;

    /** 原版三种护甲图标的 id —— 由 javap 常量池字符串原样重建（{@code Gui.<clinit>}）。 */
    private static final Identifier ARMOR_FULL_SPRITE = Identifier.withDefaultNamespace("hud/armor_full");
    private static final Identifier ARMOR_HALF_SPRITE = Identifier.withDefaultNamespace("hud/armor_half");
    private static final Identifier ARMOR_EMPTY_SPRITE = Identifier.withDefaultNamespace("hud/armor_empty");

    /**
     * 运行时跨模组兼容检测用的 mod id —— 两个都要认。
     *
     * <p>这是<b>功能必需</b>的检测表：用来判断一个同样绘制护甲条的模组是否在场，
     * 在场就让位（见 {@link #细节护甲条()}）。这两个 id 分别是该模组
     * 重制版与原版的 {@code 元数据} 里的 {@code "id"}，两者的主类与注入点完全相同，
     * 所以两个都当成「对方在场」。</p>
     */
    private static final String[] EXTERNAL_ARMOR_BAR_MOD_IDS = { "detailabreconst", "detailab" };

    /** {@link #细节护甲条()} 的缓存 —— 模组加载状态在运行期不会变，只查一次。 */
    private static Boolean detailedArmorBarCache;

    /** 一次性启动日志，避免每帧刷屏。 */
    private static boolean logged = false;

    private StackedBarsRenderer()
    {
    }

    /** @return 总开关（{@code stackedBars}，默认 false）是否打开 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.STACKED_STATUS_BARS.getBooleanValue();
    }

    /** @return 是否接管血量条（堆叠 + 数字） */
    public static boolean stackHealth()
    {
        return PersonalConfig.StackedStatusBars.STACK_HEALTH.getBooleanValue();
    }

    /** @return 是否接管护甲条（堆叠 + 数字） */
    public static boolean stackArmor()
    {
        return PersonalConfig.StackedStatusBars.STACK_ARMOR.getBooleanValue();
    }

    /** @return 是否显示数字 */
    public static boolean showNumbers()
    {
        return PersonalConfig.StackedStatusBars.SHOW_NUMBERS.getBooleanValue();
    }

    /**
     * 当前的 GUI tick 计数 —— 由 {@link StackedBarsGuiMixin} 在 {@code Gui.tick()}
     * 的 TAIL 上每次 {@code ++}（与它重现原版 {@code Gui.tickCount} 的那一份同频）。
     *
     * <p>用途：{@link ArmorDetailRenderer} 那一侧的呼吸 / 闪光动画（耐久闪烁、
     * 告警描边、荆棘泛红、修补闪光）。用的是
     * {@code System.currentTimeMillis() / 50}（{@code getTicks()}），
     * 本模组改用 GUI tick：同样是 20 Hz，但不引入墙钟依赖，也不会在单帧内跳变。</p>
     *
     * <p>放在这里（而不是 {@link ArmorDetailRenderer} 自己）的原因：推进它的钩子
     * 已经在本功能这一侧的 mixin 上，两份动画共用一个计数更省事，
     * 而且「功能关掉时不再推进」这件事天然成立。</p>
     */
    private static long ticks;

    /** {@link #ticks} 的读口（两个渲染器都从这里拿动画时间，保证同帧一致）。 */
    public static long ticks()
    {
        return ticks;
    }

    /** {@link #ticks} 的写口 —— 只给 {@link StackedBarsGuiMixin} 的 {@code Gui.tick()} 钩子用。 */
    public static void advanceTick()
    {
 ticks++;
    }

    /**
     * 是否检测到「另一个也绘制护甲条的模组」在场（见
     * {@link #EXTERNAL_ARMOR_BAR_MOD_IDS}）—— 检测到就<b>把护甲整条让给它</b>。
     *
     * <p><b>注意这与「我们自己把这套外观做进来」不矛盾、两者是一起生效的</b>：
     * 这套外观与信息已经由 {@link ArmorDetailRenderer} 实现（用户环境里那个模组是
     * {@code .disabled}，所以日常走的就是那一条路）；而一旦用户把它本体启用，
     * 本方法返回 true，我们就让位 —— 它自带每件装备的贴图配色，
     * 那部分本模组刻意不复制（见 {@link ArmorDetailRenderer} 类注释第 2 节），
     * 所以让它画信息更全。让位时我们只让<b>护甲</b>：血量、血量行数照旧归我们。</p>
     *
     * <h2>为什么要让位（字节码实证）</h2>
     *
     * <p>对方的护甲条与我们的护甲条是<b>同一件事的两种画法</b>，而且它更细 ——
     * 它自带每件装备的贴图配色与纹饰，本模组刻意不复制那一部分
     * （见 {@link ArmorDetailRenderer} 类注释第 2 节）。</p>
     *
     * <h2>让位为什么必须「调用原版方法」而不是「什么都不做」</h2>
     *
     * <p>本功能的血量注入是在 {@code renderPlayerHealth} 的 HEAD 上 {@code ci.cancel()}，
     * 而 {@code Gui.renderArmor} 在 javap 里<b>只有 1 个调用点</b>（{@code Gui.txt:335}，
     * 就在 {@code renderPlayerHealth} 内部）。也就是说：一旦我们取消了整个
     * {@code renderPlayerHealth}，{@code renderArmor} 根本不会被调用 ⇒
     * 那个挂在 {@code RETURN} 上的回调<b>永远不会触发</b>，
     * 对方的护甲条会整条消失（用户看到的就是「装上它反而没有护甲条」）。
     * 所以让位的实现是：由我们<b>手动把原版那一次 {@code renderArmor} 调起来</b>
     * （{@code StackedBarsGuiAccessor.xtweak$invokeRenderArmor}，它是接口上的
     * {@code @Invoker("renderArmor")} 静态访问器 —— 因为目标是 {@code private static}，
     * 所以访问器也必须是 {@code static}，调用点写成
     * {@code StackedBarsGuiAccessor.xtweak$invokeRenderArmor(...)}），
     * 并把<b>我们算出来的</b>行数 / 行距 / 左端 x 传进去
     * —— 于是对方的护甲条落在我们的堆叠布局里，两边的位置天然一致。</p>
     *
     * <h2>数值上的一致</h2>
     *
     * <p>它的 {@code stackCount = (totalArmorPoint - 1) / 20}，也就是<b>一行 20 点</b>
     * （与 {@link #ARMOR_POINTS_PER_ROW} 相同）；它的
     * {@code toggleCompatibleHeartMod}（默认 false）只影响「护甲是不是压在血量基线上方 10 像素」：
     * 打开时它按 {@code num_rows = 1} 把护甲放到 {@code 血量基线 - 10}，
     * 而我们的血量是「基线固定 + 向上堆叠」，第二行心就在那个位置 ⇒
     * <b>两者同时用时请把常见的「兼容心形模组」关掉</b>（它的默认值就是关，
     * 保持默认即可）。这一条写进了子设置 {@code stackedBarsArmor} 的 tooltip。</p>
     *
     * @return 检测到该功能（任一 id）时 true
     */
    public static boolean detailedArmorBar()
    {
        if (detailedArmorBarCache == null)
        {
            boolean found = false;

            for (String modId : EXTERNAL_ARMOR_BAR_MOD_IDS)
            {
                if (ModRequirements.isLoaded(modId))
                {
                    found = true;
                    break;
                }
            }

            detailedArmorBarCache = found;
            XtweakLog.debug("堆叠显示血量/护甲", "细节护甲条 检测",
                    "{}（命中 = 它本体在场，护甲整条让给它画；未命中 = 由本模组自己的「细节盔甲」实现画。检测结果 {}）",
                    String.join(" / ", EXTERNAL_ARMOR_BAR_MOD_IDS), found ? "命中" : "未命中");
        }

        return detailedArmorBarCache;
    }

    /**
     * 本功能此刻是否应当<b>整个让位</b>（不接管血量条）—— 只由「总开关」与
     * 「堆叠血量」两个开关决定。
     *
     * <p>⚠️ <b>本轮修复（用户实测）：这里以前还有第三个条件
     * {@code PreciseHeartRenderer.isEnabled()}，即「更精细的显示生命值」打开时本功能的
     * 血量部分整体让位。</b> 后果是用户看到「堆叠血量完全无效、连左侧 Nx 都没有」——
     * 因为 {@code renderPlayerHealth} 的 HEAD 注元直接 return，{@link #renderHealthBar}
     * 一行都不执行。</p>
     *
     * <p>用户已决定<b>两者共存</b>：堆叠血量<b>始终</b>画多行 + 左侧 {@code Nx}，
     * 并且最后一颗心也按实际血量比例精细绘制 —— 做法是让本功能接管血量绘制时，
     * 自己调用 {@link PreciseHeartRenderer#beginPass} / {@link PreciseHeartRenderer#endPass}
     * 登记这一帧的「部分心」窗口（坐标算式两边等价：一行 10 槽、槽距 8、
     * 行距 {@link #ROW_SPACING}），于是
     * {@code PreciseHeartGraphicsMixin} 照样在 {@code GuiGraphics.blitSprite}
     * 上按比例裁切我们画的那颗心。也就是说：<b>精细能力被「整合进」堆叠渲染，
     * 而不是两边互相让位</b>（见 {@link #renderHealthBar}）。</p>
     *
     * <p>「该功能单独开、堆叠总开关关」这条路一个字节都没有改：
     * 本功能让位 ⇒ 原版 {@code Gui.renderHearts} 照跑 ⇒
     * {@code GuiMixin} 的 HEAD/RETURN 注元照常登记，
     * 裁切照常生效。</p>
     */
    public static boolean shouldYield()
    {
        return isEnabled() == false || stackHealth() == false;
    }

    /**
     * 原版 {@code Gui.renderArmor} 那一次注入是否应当让行（{@code ci.cancel()}）。
     *
     * <p>原版调用顺序是「先 {@code renderArmor}（javap {@code Gui.txt:335}）
     * 再 {@code renderHearts}（{@code :369}）」。护甲是本功能的<b>独立一项</b>：
     * 无论 {@code renderPlayerHealth} 是被整体接管（{@link #renderHealthBar} 画护甲）
     * 还是只有血量让位给该功能 / 被单独关掉（{@link #renderArmorOnly} 画护甲），
     * 只要 {@link #stackArmor()} 打开并且总开关打开，护甲就由我们自己画，
     * 原版那一次必须让掉，否则会画出<b>两条</b>护甲。</p>
     *
     * <p>⚠️ 上一版这里还额外要求 {@link #stackHealth()} 且不让位，
     * 结果是「只开护甲堆叠」或「同时开了该功能」时：
     * {@link #renderHealthBar} 不执行、原版那一次也不让行 ⇒
     * <b>护甲堆叠整个失效</b>（用户报的「看不到堆叠护甲」）。
     * 现在两条路径都有人画护甲，所以判据收敛成「总开关 + 护甲堆叠」。</p>
     *
     * <p>⚠️ 检测到<b>外部</b>同类模组时这里必须返回 <b>false</b>：它的护甲条挂在
     * {@code renderArmor} 的 {@code RETURN} 上，我们在 HEAD 上取消就等于把它的回调一起掐掉。
     * 让位时我们<b>不画护甲、也不取消原版那一次</b>，由它自己画。</p>
     *
     * <p><b>本模组自己的「细节盔甲」（{@code armorDetailBars}）是另一回事</b>：
     * 它由 {@link ArmorDetailRenderer} 画，所以我们必须在 HEAD 上取消原版那一次，
     * 否则会画出两条护甲。它<b>不受</b>「堆叠护甲」开关影响（那是独立一级功能）。</p>
     */
    public static boolean shouldSkipVanillaArmor()
    {
        if (isEnabled() == false || detailedArmorBar())
        {
            // 总开关没开，或者外部同类模组在场（让它自己画）
            return false;
        }

        // 自己的细节盔甲、或者「堆叠护甲」，两者任一开着都由我们自己画 ⇒ 原版必须让行
        return ArmorDetailRenderer.isEnabled() || stackArmor();
    }

    // ------------------------------------------------------------------
    // 布局：复刻 Gui.renderPlayerHealth 的字节码算式
    // ------------------------------------------------------------------

    /**
     * 原版血量基线 y（{@code k = guiHeight - 39}，javap {@code Gui.txt:211-218 istore 10}）。
     */
    public static int vanillaHealthY(int guiHeight)
    {
        return guiHeight - HEALTH_Y_FROM_BOTTOM;
    }

    /**
     * 血量条左起 x（原版 {@code guiWidth/2 - 91}，javap {@code Gui.txt:189-198 istore 8}）。
     */
    public static int healthLeftX(int guiWidth)
    {
        return guiWidth / 2 - LEFT_X_OFFSET;
    }

    /**
     * 血量条的<b>基线</b> y —— 最后一行（row 0）的 y，也是原版的 {@code k = guiHeight - 39}
     * （javap {@code Gui.txt:211-218 istore 10}）。
     *
     * <p>⚠️ 这个值<b>不随堆叠行数变化</b>。原版 {@code renderHearts} 就是这么做的：
     * 它的循环变量 {@code s} 从 {@code p + q - 1} <b>往下</b>数到 0，而
     * {@code y = j - (s / 10) * k}（javap {@code Gui.txt:2575-2612}：
     * {@code iload 4 / iload 18 / iload 5 / imul / isub}），
     * 所以 row 0 恒在 {@code j = guiHeight - 39}、更高的行往<b>上</b>堆。</p>
     *
     * <p>⚠️ 上一版这里叫 {@code frozenHealthY}，把整条基线往上挪了
     * {@code (rows - 1) * 10} 像素 —— 于是「38 颗心」的血量条：底行被抬到
     * {@code guiHeight - 49}、第二行到 {@code -59}，而护甲基线是
     * {@code 基线 - 10 = guiHeight - 59}，<b>正好压在第二行心上</b>；
     * 同时原版基线那一行反而空着。这正是「心没法堆叠显示 / 显示很奇怪」的一半原因
     * （另一半是旧 {@code isWithinHealthWindow} 那套取模判据，已随
     * {@link #drawHeartRows} 的重写删掉）。现在基线固定、只往上堆，与原版逐字一致。</p>
     */
    public static int healthBaseY(int guiHeight)
    {
        return vanillaHealthY(guiHeight);
    }

    /**
     * 本功能要画的<b>总行数</b>（血量行 + 吸收行）—— 原版
     * {@code rows = ceil((maxHealth + absorption) / 20)}（javap {@code Gui.txt:249-264 istore 13}）
     * 的同一条算式，只是改用「槽位数」表达。
     *
     * <p>原版把「一颗心 / 半个图标」叫一个槽位：血量占 {@code p = ceil(maxHealth / 2)} 个槽、
     * 吸收占 {@code q = ceil(absorption / 2)} 个槽（javap {@code Gui.txt:2569-2580}），
     * 每行 10 个槽，所以 {@code rows = ceil((p + q) / 10)} —— 与
     * {@code ceil((maxHealth + absorption) / 20)} 是同一个数（只要吸收是偶数点数，
     * 两者等价；奇数点数时本式多算半颗，和原版 {@code renderHearts} 里
     * {@code q = ceil(absorption / 2)} 的算法一致）。</p>
     *
     * <p>护甲基线要按这个行数往上挪，见 {@link #armorY}。</p>
     *
     * @param healthSlots {@code Mth.ceil(maxHealth / 2.0)}（原版 {@code p}，<b>不</b>封顶 10）
     * @param absorbSlots {@code Mth.ceil(absorption / 2.0)}（原版 {@code q}）
     */
    public static int totalRows(int healthSlots, int absorbSlots)
    {
        return Math.max(1, Mth.ceil((healthSlots + absorbSlots) / (float) PER_ROW));
    }

    /**
     * 把「真实满行数」换算成<b>可绘制行数</b>。
     *
     * <p><b>2026-10-18：不再有「最大显示行数」这个旋钮。</b>血量条现在恒占一行
     * （超出 10 颗的部分以暗淡心叠在同一列，见 {@link #drawHeartRows}），
     * 所以这里直接原样返回 —— 保留这个方法是为了不动所有调用点的签名。</p>
     *
     * <p>历史：早先它按子设置 {@code stackedBarsMaxRows} 封顶「最多画几行」，
     * 那个旋钮在「恒占一行」之后已经没有意义，配置项本身也已标记废弃。</p>
     *
     * @param trueRows 真实满行数（{@link #totalRows}）
     * @return 实际可绘制的行数（恒等于入参）
     */
    public static int displayRows(int trueRows)
    {
        return trueRows;
    }

    /**
     * 护甲基线 y —— 原版 {@code renderArmor} 的第一条算式
     * {@code y = i - (j - 1) * k - 10}（javap {@code Gui.txt:2489-2498}：
     * {@code iload_2 / iload_3 / iconst_1 / isub / iload 4 / imul / isub / bipush 10 / isub}）。
     *
     * <p>原版把血量条的行数 {@code j} 和行距 {@code k} 传进来，护甲就摆在整个血量堆的
     * <b>正上方 10 像素</b>。本实现沿用同一条算式，只是 {@code k} 固定为
     * {@link #ROW_SPACING}（10）—— 该功能 {@code 血量条渲染器} 也是写死 10。</p>
     *
     * @param healthBaseY 血量基线（{@link #healthBaseY}）
     * @param rows        总行数（{@link #totalRows}）
     */
    public static int armorY(int healthBaseY, int rows)
    {
        return healthBaseY - Math.max(0, rows - 1) * ROW_SPACING - ARMOR_OFFSET;
    }

    /**
     * 饥饿条基线 y —— <b>原版位置（{@code guiHeight - 39}），不随堆叠行数上移</b>。
     *
     * <p><b>这是「其它 HUD 元素被顶上去」的真正原因。</b>上一版传的是
     * {@code foodY(frozenHealthY)}，把饥饿条（还有氧气泡）跟着「冻结后的血量基线」
     * 一起往上推。但那两条根本不在同一列：原版 {@code renderFood} 的字节码是
     * {@code x = 右边基线 - 循环下标 * 8}（javap 偏移 112-119：{@code iload 4 / iload 7 /
     * bipush 8 / imul / isub}），即从 {@code guiWidth/2 + 91} 往<b>左</b>画，
     * 整条饥饿条占<b>右半屏</b>；血量 / 护甲用 {@code leftX = guiWidth/2 - 91}
     * 占<b>左半屏</b>（{@code renderArmor} 是 {@code leftX + 循环下标 * 8}，向右）。
     * 两者横向完全不重叠，所以往上堆血量<b>不需要</b>动饥饿条。</p>
     *
     * <p>把它们推上去的后果就是「开一项功能、整条状态栏跟着挪」—— 与用户报的
     * 「聊天栏 / 其它 HUD 随血量行数往上挪」是同一个现象。现在这一条与 {@link #airY}
     * 都固定回原版坐标，本功能只影响<b>左半屏的血量 / 护甲</b>这两个真正被堆叠影响到的元素。</p>
     */
    public static int foodY(int guiHeight)
    {
        return vanillaHealthY(guiHeight);
    }

    /**
     * 氧气泡基线 y —— <b>固定贴在饥饿条上面一行</b>。
     *
     * <p>用户口径（2026-10-23）：「氧气行应在饥饿行上面」。</p>
     *
     * <p>⚠️ 本轮修复：上一版是
     * {@code vanillaHealthY - ROW_SPACING - vehicleHearts / PER_ROW * ROW_SPACING}，
     * 也就是「载具血量行数越多，氧气再往上顶几行」。用户实测的后果是
     * <b>氧气行与饥饿行叠在一起</b>（载具行数把氧气推到了别处，两行错位重叠）。
     * 现在氧气<b>永远</b>只在饥饿上一行，载具血量行改由 {@link #vehicleBarY} 单独安排。</p>
     *
     * @param vehicleHearts 保留参数以兼容既有调用（本实现不再让它影响氧气位置）
     */
    public static int airY(int guiHeight, int vehicleHearts)
    {
        return vanillaHealthY(guiHeight) - ROW_SPACING;
    }

    /**
     * 载具血量条（骑乘时画在右半屏）的基线 y。
     *
     * <p>用户口径（2026-10-23）：</p>
     * <ul>
     *   <li><b>有水（氧气未满）</b>：载具血量画在<b>第三行</b> —— 饥饿 → 氧气 → 载具；</li>
     *   <li><b>没水（氧气满、不显示气泡）</b>：载具血量画在<b>第二行</b> —— 饥饿 → 载具。</li>
     * </ul>
     *
     * <p>这样「骑乘时也强制显示数值条」的载具血条与氧气条<b>永不重叠</b>
     * （原实现两者都用 {@code vanillaHealthY - ROW_SPACING} 附近的位置，于是叠在一起）。</p>
     *
     * @param hasAir 是否正在消耗氧气 —— 用
     *               {@code player.getAirSupply() < player.getMaxAirSupply()} 判定
     */
    public static int vehicleBarY(int guiHeight, boolean hasAir)
    {
        return hasAir
                ? vanillaHealthY(guiHeight) - ROW_SPACING * 2
                : vanillaHealthY(guiHeight) - ROW_SPACING;
    }

    // ------------------------------------------------------------------
    // 绘制入口
    // ------------------------------------------------------------------

    /**
     * 接管原版 {@code renderPlayerHealth} 的全部绘制。
     *
     * <p>调用方（{@code StackedBarsGuiMixin}）已经确认
     * {@link #shouldYield()} == false 且相机实体是玩家，
     * 并且会把 {@code PreciseHeartRenderer} 的窗口状态清干净。</p>
     *
     * <p>绘制顺序与原版 {@code renderPlayerHealth} 的字节码顺序一致：
     * 护甲（Gui.txt:335）→ 血量（:369）→ 饥饿（:402）→ 氧气（:426）。</p>
     *
     * @param gui            {@code Minecraft.getInstance().gui}，用于调用被
     *                       {@link StackedBarsGuiAccessor} 打开的 private <b>实例</b>方法
     *                       （{@code renderFood} / {@code renderAirBubbles}）。
     *                       「让位给该功能时用的 {@code renderArmor}」走的是那个接口上的
     *                       <b>静态</b> {@code @Invoker}，按接口名直接调（见方法内注释），不走这个参数
     * @param guiGraphics    绘制目标
     * @param player         相机玩家
     * @param maxHealth      {@code max(MAX_HEALTH 属性, max(displayHealth, ceil(health)))}（原版 javap {@code :220-238}）
     * @param absorption     {@code Mth.ceil(player.getAbsorptionAmount())}
     * @param displayHealth  原版的「平滑血量」（掉血后 1 秒内显示旧值）
     * @param heartOffsetByRegen 生命恢复效果的上下跳动偏移；无效果时为 -1（原版 javap {@code :286-312}）
     * @param blink          是否处于受伤闪烁窗口
     * @param vehicleHearts  {@code getVehicleMaxHearts(载具)}；非 0 时原版不画饥饿条
     * @param random         「血量 + 吸收 &lt;= 4 时上下抖 0~1 像素」用的随机源
     *                       （原版 javap {@code Gui.txt:97-119}；同一个 tick 内种子相同，
     *                       所以同一帧内那一行心的抖动是稳定的）
     */
    public static void renderHealthBar(StackedBarsGuiAccessor gui, GuiGraphics guiGraphics, Player player,
            float maxHealth, int absorption, int displayHealth, int heartOffsetByRegen,
            boolean blink, int vehicleHearts, RandomSource random)
    {
        if (logged == false)
        {
            logged = true;
            XtweakLog.debug("堆叠显示血量/护甲", "首次生效",
                    "血量按 20 点一行向上堆叠、行数用原版字体绘制，最后一颗心交给「更精细的显示生命值」按比例裁切（两者共存）；"
                            + "护甲由{}绘制（数字贴图为 All Rights Reserved，未复制；本会话只打这一条）",
                    armorRendererName());
        }

        int guiWidth = guiGraphics.guiWidth();
        int guiHeight = guiGraphics.guiHeight();
        int leftX = healthLeftX(guiWidth);
        int rightX = guiWidth / 2 + LEFT_X_OFFSET;

        // 基线固定（原版 k = guiHeight - 39），行数只往<b>上</b>长 —— 见 healthBaseY 的注释
        int healthY = healthBaseY(guiHeight);
        int healthSlots = Mth.ceil(maxHealth / 2.0);
        int absorbSlots = Mth.ceil(absorption / 2.0);
        // 血量条现在<b>恒占一行</b>（超出 10 颗的部分以暗淡心叠在同一列，见 drawHeartRows），
        // 所以喂给 armorY 的行数固定为 1 ⇒ 护甲永远落在血量条正上方 10 像素，
        // 不会因为血多而把护甲一路顶到屏幕上方。
        int rows = 1;
        int armorY = armorY(healthY, rows);

        // ---- 1) 护甲条
        //
        // 三条互斥的落点（顺序即优先级）：
        //   ① 外部同类模组在场（{@link #detailedArmorBar()}）⇒ 手动把原版 renderArmor 调起来交给它；
        //   ② 本模组自己的「细节盔甲」开着（{@code armorDetailBars}）⇒ 由 ArmorDetailRenderer 画
        //      （它内部已经处理「> 20 点时垫一层暗淡」的叠放）；
        //   ③ 其余情况：
        //        · 「堆叠护甲」开着 ⇒ 我们画（含堆叠 + 行数数字）
        //        · 「堆叠护甲」关着 ⇒ <b>必须把原版那次 renderArmor 调起来</b>，
        //          否则护甲会整条消失 —— 因为 renderPlayerHealth 已被本功能整体接管，
        //          原版那次 renderArmor 调用根本不会执行（这是 2026-10-18 用户报的 bug）。
        if (detailedArmorBar())
        {
            // 检测到对方在场：护甲整条让给它。它把自己的护甲条挂在原版 renderArmor 的
            // RETURN 上，而原版唯一的调用点就在被我们取消掉的 renderPlayerHealth 里 ——
            // 所以这里必须手动把原版那一次调起来。
            StackedBarsGuiAccessor.xtweak$invokeRenderArmor(guiGraphics, player, healthY, rows, ROW_SPACING, leftX);
        }
        else if (ArmorDetailRenderer.isEnabled())
        {
            // 本模组自己的「细节盔甲」优先于「堆叠护甲」的显示开关：
            // 它是独立一级功能，打开就应该画（用户 2026-10-18 报告「开细节护甲时没有适配」）。
            ArmorDetailRenderer.drawArmorBar(guiGraphics, player, leftX, armorY, player.getArmorValue());
        }
        else if (stackArmor())
        {
            drawArmorBar(guiGraphics, player, leftX, armorY);
        }
        else
        {
            // 「堆叠护甲」关着、也没有任何接管者 ⇒ 交给原版画（保持原版单行外观）
            StackedBarsGuiAccessor.xtweak$invokeRenderArmor(guiGraphics, player, healthY, 1, ROW_SPACING, leftX);
        }

        // ---- 2) 血量 + 吸收：逐槽位复刻原版 renderHearts（一行 10 个槽，一行放不下才换行）
        //
        // 「更精细的显示生命值」（本工程的做法）的整合（本轮修复）：
        // 两边算「最后一颗部分心」的坐标用的是同一套算式（一行 10 槽、槽距 8、行距 ROW_SPACING），
        // 所以这里<b>替它登记一次</b> beginPass —— GuiGraphicsMixin 挂在
        // GuiGraphics.blitSprite 上，按 (贴图 id, x, y) 匹配后压 scissor，于是我们画出来的
        // 最后一颗心同样会被按实际血量比例裁切。本工程的做法关掉时 beginPass 内部
        // 立刻把 active 置回 false，等于什么都没做（与原版逐像素一致）。
        //
        // 为什么不是「让本工程的做法自己的 mixin 去登记」：renderHearts 根本不会被调用
        // —— renderPlayerHealth 已被上面的 ci.cancel() 整体接管。
        PreciseHeartRenderer.beginPass(player, leftX, healthY, ROW_SPACING, maxHealth);

        try
        {
            drawHeartRows(guiGraphics, player, leftX, healthY, healthSlots, absorbSlots,
                    displayHealth, heartOffsetByRegen, blink, absorption, random);
        }
        finally
        {
            // 无论中途出什么状况，都必须把裁切窗口关掉（否则后面的 HUD 元素可能被误裁）
            PreciseHeartRenderer.endPass();
        }

        // ---- 3) 行数数字（显示「满行数」，画在对应栏的左侧）
        if (showNumbers())
        {
            // 血量：原版 {@code 数值条叠加层} 读的是 ceil(health)（当前血量），
            // 本实现沿用（见 drawRowCount 的注释：满行数 = floor(值 / 20)）
            drawRowCount(guiGraphics, leftX, healthY, Mth.ceil(player.getHealth()), HEALTH_POINTS_PER_ROW);

            if (stackArmor() && detailedArmorBar() == false)
            {
                // 护甲：只有在护甲仍然由我们画的时候才画数字 —— 让位给本工程的做法时
                // 它自己会在同一个位置画「溢出几行」的小刻度（screenWidth - 7 - ...），
                // 我们再画一个 Nx 就会和那排刻度叠在一起。
                //
                // 注意锚点用的是 armorY（当前那一行），不是整个护甲堆的基线 ——
                // 「细节盔甲」只画当前一行，行数文字就该贴在这一行旁边。
                drawRowCount(guiGraphics, leftX, armorY, player.getArmorValue(), ARMOR_POINTS_PER_ROW);
            }
        }

        // ---- 4) 饥饿条 + 5) 氧气泡：位置完全由我们控制（见 foodY / airY / vehicleBarY）----
        if (vehicleHearts == 0)
        {
            gui.xtweak$invokeRenderFood(guiGraphics, player, foodY(guiHeight), rightX);
        }

        // ⚠️ 氧气泡的 y 由原版方法<b>自己再减一次</b>，必须补偿。
        //
        // javap 实测 renderAirBubbles(GuiGraphics, Player, vehicleHearts, baseY, rightX)：
        //
        //   40: aload_0 / 41: iload_3(vehicleHearts) / 42: iload 4(baseY)
        //   44: invokevirtual method_65019(II)I     ← baseY 被改写
        //   47: istore 4
        //
        // 而 method_65019 的字节码是：
        //   int rows = method_1733(vehicleHearts) - 1;   // ceil(vehicleHearts / 10) - 1
        //   baseY -= rows * 10;
        //
        // 也就是说：我们传进去的 baseY 会先被扣掉「载具血条占的行数 × 10」。
        // 所以要让气泡最终落在 airY(...) 那一行，<b>必须把这个量加回去</b>。
        //
        // 上一版的两个错：
        //   ① 传 vehicleHearts = 0 —— 参数含义变了，且让方法内部认为"没有载具"；
        //   ② 传 airY(...) 当 baseY —— 被内部再减一次 ⇒ 气泡跑到最下面一行，压住饥饿值。
        //      （用户实测：「氧气行变成最下一行了，和饥饿值重叠」）
        int airCompensation = vehicleAirRows(vehicleHearts) * ROW_SPACING;

        gui.xtweak$invokeRenderAirBubbles(guiGraphics, player, vehicleHearts,
                airY(guiHeight, vehicleHearts) + airCompensation, rightX);
    }

    /**
     * 载具血条占了几行 —— 与原版 {@code Gui} 的 {@code method_1733(v) - 1} 一致
     * （javap：{@code ceil(vehicleHearts / 10.0f) - 1}）。
     */
    public static int vehicleAirRows(int vehicleHearts)
    {
        return Math.max(0, Mth.ceil(vehicleHearts / 10.0F) - 1);
    }

    /**
     * <b>只</b>画堆叠后的护甲条 —— 让位（总开关关，或「堆叠血量」被单独关掉）时走这条路。
     *
     * <p>为什么需要它：护甲与血量是本功能的两个<b>独立</b>子项，但上一版把护甲绑在
     * 「{@code renderPlayerHealth} 被整体接管」这一条路径上（
     * {@link #shouldSkipVanillaArmor()} 以前要求 {@code stackHealth() && !yield}），
     * 于是「只开护甲堆叠」时护甲堆叠整个失效 —— 正是用户报的「看不到堆叠护甲」。</p>
     *
     * <p>⚠️ <b>本轮改动</b>：这条路以前也承接「该功能打开时血量让位」，
     * 并把心形行数写死成 1（护甲基线 = 血量基线 − 10）。现在该功能不再让位
     * （见 {@link #shouldYield()}），而且行数改用 {@link #vanillaHealthRows(Player)} 按
     * 原版算式重算 —— 有吸收心（第二行心）时护甲基线跟着抬一行，不再压在吸收心上。</p>
     *
     * <p>这条路<b>不移动任何东西</b>：血量仍然由原版在 {@code k = guiHeight - 39}
     * 画（常见的裁切照常生效），护甲按原版基线 {@code k - 10} 往<b>左半屏</b>
     * 向上堆叠，饥饿条 / 氧气泡 / 聊天栏一个像素都不动。</p>
     *
     * <p><b>检测到该功能时这条路什么都不做</b>（见 {@link #细节护甲条()}）：
     * 我们不再取消原版 {@code renderArmor}（{@link #shouldSkipVanillaArmor()} 会返回 false），
     * 原版那次调用照跑，它顺手把图标读成 0 并画自己那条 ⇒ 这里是空操作，
     * 但调用点保留着（判断放在方法里，调用方无需知道细节）。</p>
     *
     * @param guiGraphics 绘制目标
     * @param player      相机玩家；{@code null} 时直接返回（等价原版的空判断）
     */
    public static void renderArmorOnly(GuiGraphics guiGraphics, Player player)
    {
        if (player == null || isEnabled() == false || stackArmor() == false || detailedArmorBar())
        {
            return;
        }

        // 血量让位时它由原版 / 本工程的做法画，行数按<b>原版的算式</b>重算一遍
        // （ceil((maxHealth + absorption) / 20)）—— 即 rows = 1 时与上一版等价，
        // 而有吸收心（第二行心）时护甲基线会跟着抬一行，不再压在吸收心上。
        int baseY = armorY(healthBaseY(guiGraphics.guiHeight()), vanillaHealthRows(player));
        int leftX = healthLeftX(guiGraphics.guiWidth());

        drawArmorBar(guiGraphics, player, leftX, baseY);

        if (showNumbers())
        {
            drawRowCount(guiGraphics, leftX, baseY, player.getArmorValue(), ARMOR_POINTS_PER_ROW);
        }
    }

    /**
     * 原版 {@code renderPlayerHealth} 会算出来的「血量条行数」
     * （javap {@code Gui.txt:249-264 istore 13}：{@code ceil((maxHealth + absorption) / 20)}）。
     *
     * <p>只给「血量让位」的那条护甲路径用（{@link #renderArmorOnly}）：那条路上血量由原版 /
     * 该功能画，护甲要落在<b>整个血量堆（含吸收心）正上方 10 像素</b>，
     * 所以行数必须按同一批数值重算。原版算的是
     * {@code maxHealth = max(MAX_HEALTH 属性, max(displayHealth, ceil(health)))}；
     * 这里拿不到 {@code displayHealth}（那是 {@code Gui} 的私有状态），
     * 用 {@code max(MAX_HEALTH 属性, ceil(health))} 近似 —— 两者只在「掉血后 1 秒的平滑血量
     * 尚未回落」这种短窗口里有半行的差别，而血量让位这条路本来就不接管血量绘制。</p>
     *
     * @param player 相机玩家
     * @return 原版口径的血量条行数（至少 1）
     */
    public static int vanillaHealthRows(Player player)
    {
        float maxHealth = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH),
                (float) Mth.ceil(player.getHealth()));
        int absorption = Mth.ceil(player.getAbsorptionAmount());

        return totalRows(Mth.ceil(maxHealth / 2.0), Mth.ceil(absorption / 2.0));
    }

    /**
     * 护甲条由谁画 —— 只给「首次生效」那条日志用，方便用户回报问题时一眼看出走的哪条路径。
     *
     * @return 日志文案
     */
    private static String armorRendererName()
    {
        if (detailedArmorBar())
        {
            return "细节护甲条（检测到它，整条让位）";
        }

        return ArmorDetailRenderer.isEnabled() ? "本模组的「细节盔甲」实现" : "原版图标堆叠";
    }

    // ------------------------------------------------------------------
    // 血量条
    // ------------------------------------------------------------------

    /**
     * 画血量 + 吸收心：<b>逐槽位</b>重现原版 {@code Gui.renderHearts}
     * （javap {@code Gui.txt:2559-2730}），一行 {@link #PER_ROW} 个槽、放不下才换行、
     * 槽位号越大越靠上。
     *
     * <h2>为什么是「槽位」而不是「行 + 列」</h2>
     *
     * <p>原版只有一个循环变量 {@code s}（javap 局部变量 {@code 17}），从
     * {@code p + q - 1} <b>递减</b>到 0，其中
     * {@code p = ceil(maxHealth / 2)}、{@code q = ceil(absorption / 2)}（{@code :2569-2590}）；
     * 位置由 {@code s} 直接算：
     * {@code x = i + (s % 10) * 8}、{@code y = j - (s / 10) * k}（{@code :2593-2612}）。
     * 上一版把它拆成「行循环 × 行内 10 颗」，再用「对本行 20 点取模」去判断该不该画
     * （{@code isWithinHealthWindow}）—— <b>那套取模是错的</b>，原版根本没有取模。</p>
     *
     * <h2>⚠️ 上一版「心没法堆叠显示」的真正原因（必读）</h2>
     *
     * <p>旧判据是 {@code threshold = ceilHealth % 20; return threshold == 0 ? value < 20
     * : value % 20 < threshold;}，两处坏掉：</p>
     * <ol>
     *   <li><b>血量正好是 20 的整数倍时（= 满 10 颗心的整数倍，最常见的就是 20 颗心 = 40 点），
     *       {@code threshold == 0} ⇒ 所有行都只判 {@code value < 20} ⇒
     *       第 2 行起一颗心都不画。</b>换句话说「10 / 20 / 30…颗心」时堆叠完全不生效，
     *       用户看到的就是「心根本没堆起来」。</li>
     *   <li>其它情况下每一行都套同一个取模模式，于是每行画出的颗数一样多
     *       （38 颗心 = 76 点 → {@code 76 % 20 = 16} → 每行只画到第 16 点 = 8 颗，
     *       三行共 24 颗），既漏画又走样；血量小于一行时还会在第二行冒出
     *       <b>假心</b>（{@code value = 22} 时 {@code 22 % 20 = 2 < 5} 被判成「有血」）。</li>
     * </ol>
     *
     * <p>现在两条门限都换成原版的<b>朴素比较</b>（javap {@code Gui.txt:2684-2727}）：</p>
     * <pre>
     * if (blink &amp;&amp; 2s &lt; n)  renderHeart(heartType, x, y, hardcore, true,  (2s + 1 == n));
     * if (2s &lt; m)           renderHeart(heartType, x, y, hardcore, false, (2s + 1 == m));
     * </pre>
     * <p>其中 {@code m = ceil(health)}、{@code n = displayHealth}（平滑血量），
     * {@code 2s} 是本槽位的「已有点数」。半颗心就是 {@code 2s + 1 == m}
     * —— 例如 5 点血：{@code m = 5}，{@code 2s = 0, 2, 4} 三颗心，第三颗
     * {@code 4 + 1 == 5} ⇒ 半颗 ✔（2.5 颗心）。</p>
     *
     * <h2>吸收心（金黄）</h2>
     *
     * <p>{@code s >= p} 的槽位是吸收心：本身的点数
     * {@code currentAbsorption = 2s - 2p}，只要它 {@code < absorption} 就画；
     * 凋零时贴图换成 {@code WITHERED}（javap {@code :2645-2683}：
     * {@code heartType == WITHERED ? WITHERED : ABSORBING}）。
     * 因为两者本来就在同一个循环里按 {@code s} 排，吸收心自然接在血量心的<b>下一行</b>，
     * 不会与血量行重叠 —— 不需要像上一版那样单独算「预留行」。</p>
     *
     * <h2>压暗规则</h2>
     *
     * <p>{@link #OVERFLOW_TINT} 只给<b>非第一行</b>的图标。第一行 —
     * 也就是血量基线 {@code row 0}（{@link #healthBaseY}），画亮、是这一堆心的主体；
     * 它上面那几行（{@code row ≥ 1}）是叠上去的续行、画成阴影，
     * 正好替代那套 ORANGE 溢出贴图（见 {@link #OVERFLOW_TINT}）。</p>
     *
     * <p>生命恢复跳动（javap {@code :2625-2631}：{@code if (s < p &amp;&amp; s == l) y -= 2;}）
     * 与「血量 + 吸收 &lt;= 4 时整条抖 0~1 像素」（{@code :2613-2624}）都沿用。</p>
     *
     * <h2>最大显示行数（本轮新增）</h2>
     *
     * <p>可绘制的槽位上限是
     * {@code displayRows(totalRows(healthSlots, absorbSlots)) * PER_ROW}：
     * 子设置 {@code stackedBarsMaxRows}（{@link PersonalConfig.该功能#MAX_ROWS}）
     * 为 {@code 0}（默认）= <b>不限制</b>，该上限 ≥ {@code totalSlots}，
     * {@code min()} 取 {@code totalSlots} ⇒ <b>与改动前逐槽位相同</b>；
     * 为 {@code N > 0} 时只画最低的 N 行 —— 槽位越大越靠上，
     * 所以被砍掉的正是<b>最高那几行</b>（吸收心在最高槽位，因此<b>先被隐藏</b>）。
     * 这只影响「画不画」，左侧行数数字仍按真实满行数显示。</p>
     *
     * @param healthSlots 原版 {@code p = Mth.ceil(maxHealth / 2.0)}（<b>不</b>封顶 10）
     * @param absorbSlots 原版 {@code q = Mth.ceil(absorption / 2.0)}
     */
    private static void drawHeartRows(GuiGraphics guiGraphics, Player player, int leftX, int healthBaseY,
            int healthSlots, int absorbSlots, int displayHealth, int heartOffsetByRegen, boolean blink,
            int absorption, RandomSource random)
    {
        int ceilHealth = Mth.ceil(player.getHealth());
        boolean hardcore = player.level().getLevelData().isHardcore();
        HeartSprites.Kind heartType = HeartSprites.forPlayer(player, false);
        HeartSprites.Kind absorptionType = HeartSprites.forPlayer(player, true);
        int totalSlots = healthSlots + absorbSlots;

        // 可绘制槽位上限（见本方法的「最大显示行数」注释）：
        // MAX_ROWS = 0 时这个上限 >= totalSlots，下面的 min() 取 totalSlots，与改动前等价；
        // MAX_ROWS = N > 0 时超出的最高那几行（含最高的吸收心）不再绘制。
        int maxSlots = displayRows(totalRows(healthSlots, absorbSlots)) * PER_ROW;

        // ---- 单行堆叠：所有行折回到同一 y，只画「真身行 + 它正下方那一层」----
        // 规则（用户 2026-10-19 定稿，以 50 颗心 / 100 血量为例）：
        //   · 真身行 = 装得下当前血量最后一点的那一行（按<b>心数</b>算，不是按血量点算）
        //     ⇒ 这一行的 10 颗全部画亮
        //   · <b>只</b>再画「真身行 - 1」这一层作为暗淡垫底，不叠加更深的层
        //     （否则暗淡色 alpha 会一层层叠上去，越深层越黑 —— 用户实测报告过）
        //   · 两层落在同一像素位置 ⇒ 亮心盖住暗心
        //
        // 举例（一行 10 颗，上限 50 颗）：
        //   · 50 颗 ⇒ 真身行 4：整行 10 颗亮（第 4 行本来就满）
        //   · 45 颗 ⇒ 真身行 4：5 颗亮 + 5 颗暗（第 3 行垫底）
        //   · 40 颗 ⇒ 真身行 3：整行 10 颗亮，<b>没有暗层</b>（第 3 行自己就是满的）
        //   · 11 颗 ⇒ 真身行 1：1 颗亮 + 9 颗暗
        //   · 10 颗 ⇒ 真身行 0：整行 10 颗亮，没有暗层
        int visibleSlots = Math.min(totalSlots, maxSlots);

        // ⚠️ ceilHealth 是「血量点」（100 血 = 50 颗心），而槽位是按「颗」算的 ——
        //    必须先把血量点换算成心数再比，否则 80 血会被当成 80 个槽位（超出 50），
        //    真身行算到第 4 行，顶层明明没心却还画一整行暗淡（用户报的「4x + 整行暗淡心」）。
        int litHearts = Mth.ceil(ceilHealth / 2.0);
        int currentRow = litHearts <= 0 ? 0 : (litHearts - 1) / PER_ROW;

        // 只垫一层：真身行下面那一行（真身行是第 0 行时没有垫层）。
        //
        // ⚠️ 例外：真身行<b>正好被整行填满</b>时不垫（血量是 20 的倍数 ⇒ 10 颗整心）。
        //    用户 2026-10-19 以 50 颗心 / 100 血为例明确指出：
        //      · 80 血（40 颗心 = 4 行整满）⇒ 应该「显示为正常的 10 颗心」，<b>不要</b>整行暗淡；
        //      · 79 血（39.5 颗心，第 10 格是半颗）⇒ 才需要垫一层暗淡。
        //    判据就是「有没有半颗心」：有半颗 ⇒ 这一行没满 ⇒ 垫；整行满 ⇒ 不垫。
        boolean rowExactlyFull = ceilHealth > 0
                && ceilHealth % HEALTH_POINTS_PER_ROW == 0
                && litHearts % PER_ROW == 0;
        int shadowRow = rowExactlyFull ? -1 : currentRow - 1;

        for (int col = 0; col < PER_ROW; col++)
        {
            int slotOfCurrent = col + currentRow * PER_ROW;
            int slotOfShadow = col + shadowRow * PER_ROW;

            // 这一列在「真身行」「垫底层」上是否各有内容
            boolean hasCurrent = slotOfCurrent < visibleSlots;
            boolean hasShadow = shadowRow >= 0 && slotOfShadow < visibleSlots;

            if (hasCurrent == false && hasShadow == false)
            {
                continue;
            }

            int x = leftX + col * ICON_SEPARATION;

            // 原版基线：所有层都固定在这个 y 上；抖屏与生命恢复跳动只算一次，
            // 保证叠加层永远严丝合缝地对齐同一像素位置。
            int y = healthBaseY;

            // 原版 javap :2613-2624：血量 + 吸收 <= 4 时整条上下抖 0~1 像素
            if (ceilHealth + absorption <= 4)
            {
                y += random.nextInt(2);
            }

            // 原版 javap :2625-2631：只有「血量心」（而非吸收心）吃生命恢复跳动
            if (col < healthSlots && col == heartOffsetByRegen)
            {
                y -= 2;
            }

            // 底座只画一次（原版每个槽位都画，但叠在同一像素上画多次等价于画一次）
            drawHeart(guiGraphics, HeartSprites.Kind.CONTAINER, x, y, hardcore, false, false, 0xFFFFFFFF);

            // ---- 1) 垫底层（暗淡）：只画一层，绝不叠加多层 ----
            if (hasShadow)
            {
                drawHeartSlot(guiGraphics, player, x, y, slotOfShadow, healthSlots, absorbSlots,
                        ceilHealth, displayHealth, blink, absorption,
                        heartType, absorptionType, hardcore, OVERFLOW_TINT, true);
            }

            // ---- 2) 真身层（亮）：画在上面，盖住垫底 ----
            if (hasCurrent)
            {
                drawHeartSlot(guiGraphics, player, x, y, slotOfCurrent, healthSlots, absorbSlots,
                        ceilHealth, displayHealth, blink, absorption,
                        heartType, absorptionType, hardcore, 0xFFFFFFFF, false);
            }
        }
    }

    /**
     * 画「某个槽位」在单行堆叠里的那一颗心。
     *
     * <p>把「这个槽位有没有心 / 该画哪种心 / 画半颗还是整颗」的逻辑抽出来，
     * 让真身层与垫底层走<b>同一套</b>判定 —— 两层唯一的差别只有 tint。</p>
     *
     * @param shadow {@code true} = 垫底层：没有对应实心的位置画一颗暗淡空心，
     *               让「下面还压着一层」可见；{@code false} = 真身层，没有心就不画
     */
    private static void drawHeartSlot(GuiGraphics guiGraphics, Player player, int x, int y, int slot,
            int healthSlots, int absorbSlots, int ceilHealth, int displayHealth, boolean blink, int absorption,
            HeartSprites.Kind heartType, HeartSprites.Kind absorptionType, boolean hardcore,
            int tint, boolean shadow)
    {
        int value = slot * 2;
        boolean drewSomething = false;

        if (slot >= healthSlots)
        {
            // 吸收心：自己的点数 = 2s - 2p（javap :2645-2655）
            int absorptionValue = value - healthSlots * 2;

            if (absorptionValue < absorption)
            {
                drawHeart(guiGraphics, absorptionType, x, y, hardcore, false,
                        absorptionValue + 1 == absorption, tint);
                drewSomething = true;
            }
        }
        else
        {
            // 闪烁窗口里的「旧血量」（平滑血量 n）—— javap :2684-2706
            if (blink && value < displayHealth)
            {
                drawHeart(guiGraphics, heartType, x, y, hardcore, true, value + 1 == displayHealth, tint);
                drewSomething = true;
            }

            // 当前血量 m —— javap :2707-2727
            if (value < ceilHealth)
            {
                drawHeart(guiGraphics, heartType, x, y, hardcore, false, value + 1 == ceilHealth, tint);
                drewSomething = true;
            }
        }

        if (drewSomething == false && shadow)
        {
            // 垫底层、但这一格没有对应实心 ⇒ 画一颗暗淡空心，让「叠着一层」可见
            drawHeart(guiGraphics, HeartSprites.Kind.CONTAINER, x, y, hardcore, false, false, tint);
        }
    }

    /**
     * 画一颗心 —— 参数顺序与 {@code Gui.renderHeart}（javap {@code Gui.txt:2732-2747}）一致：
     * {@code (GuiGraphics, HeartType, x, y, hardcore, blinking, half)}，
     * 而 {@code HeartType.getSprite(hardcore, half, blinking)} 的形参顺序是
     * {@code (hardcore, half, blinking)}（javap {@code Gui_HeartType.txt:80-117}，
     * 与 {@code Gui.renderHeart} 里 {@code iload 5 / iload 7 / iload 6} 的实参顺序逐字对应）。
     *
     * <p>{@code Gui$HeartType} 是 {@code Gui} 的<b>私有</b>嵌套类（javap 首行没有
     * {@code public}），本包写不出那个类型名，所以贴图 id 由
     * {@link HeartSprites#get} 按同一条规则拼出来 —— 详见该类注释的踩坑记录。</p>
     */
    private static void drawHeart(GuiGraphics guiGraphics, HeartSprites.Kind heartType, int x, int y,
            boolean hardcore, boolean blinking, boolean half, int tint)
    {
        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED,
                HeartSprites.get(heartType, hardcore, half, blinking), x, y, ICON_SIZE, ICON_SIZE, tint);
    }

    // ------------------------------------------------------------------
    // 护甲条
    // ------------------------------------------------------------------

    /**
     * 画护甲条 —— 两条路二选一（由子设置 {@code armorDetailBars} 决定）。
     *
     * <h2>1. 默认：本模组自己的「细节盔甲」</h2>
     *
     * <p>{@link ArmorDetailRenderer#isEnabled()} 打开时（默认 <b>true</b>）走它：
     * 只画<b>当前那一行</b>（20 点 = 10 图标），另加半图标、
     * 耐久闪烁描边 / 分级告警、附魔保护光效、荆棘泛红、修补闪光、盔甲纹饰
     * —— 也就是那套外观与信息，
     * 用原版护甲 sprite + 程序化描边实现（见那个类的类注释）。</p>
     *
     * <h2>2. 关掉那一项：原版图标真的堆叠多行</h2>
     *
     * <p>这是本模组早先的形态，保留着当回退路径（用户想「就是从原版图标往上堆」时可以切回来）。
     * 三种图标的判定与原版逐字对应（javap {@code Gui.txt:2509-2554}）：
     * {@code 2i + 1 < armor} → 整图标；{@code 2i + 1 == armor} → 半图标；
     * {@code 2i + 1 > armor} → 空图标。注意判定里 {@code i} 是<b>全局</b>图标下标
     * （{@code (row * 10 + col)}），不是行内下标 —— 原版只有一行所以两者相同，
     * 本实现接过来时必须自己乘上行号。</p>
     *
     * <p>⚠️ 更早的一版行数用 {@code ceil(armor / 10)}（{@link #PER_ROW} 当分母），
     * 于是 11~20 点护甲会被算成 2 行：多画一整行空图标、行数数字也多报一倍。
     * 分母必须是 {@link #ARMOR_POINTS_PER_ROW} = 20 点（10 图标 × 2 点）。</p>
     *
     * <p>压暗规则与 {@link #drawHeartRows} 一致：只有「当前护甲值所在的那一行」画亮。</p>
     */
    private static void drawArmorBar(GuiGraphics guiGraphics, Player player, int leftX, int baseY)
    {
        int armor = player.getArmorValue();

        if (armor <= 0)
        {
            // 原版 javap Gui.txt:2486-2488：armorValue <= 0 直接 return（一个图标都不画）
            // 「细节盔甲」那一侧同样保持这条（本工程的做法 toggleEmptyBar 会铺空图标，本模组不铺）
            return;
        }

        if (ArmorDetailRenderer.isEnabled())
        {
            ArmorDetailRenderer.drawArmorBar(guiGraphics, player, leftX, baseY, armor);
            return;
        }

        // ---- 回退：原版图标，同样只占一行；只画「真身行 + 它正下方那一层」----
        // 规则与血量条完全一致（见 drawHeartRows 顶部注释）：只垫一层，绝不叠加多层
        // （多层暗淡会越叠越黑 —— 用户实测报告过）。
        // 例：25 点护甲 ⇒ 真身行 = 1（第 21~25 点），垫第 0 行
        //     ⇒ 观感 = 3 个亮图标 + 7 个暗淡图标。
        int iconsPerRow = ARMOR_POINTS_PER_ROW / 2;
        int rows = Mth.ceil(armor / (float) ARMOR_POINTS_PER_ROW);
        int currentRow = rows <= 0 ? 0 : (rows - 1);
        int shadowRow = currentRow - 1;

        for (int col = 0; col < iconsPerRow; col++)
        {
            int x = leftX + col * ICON_SEPARATION;

            int currentThreshold = (currentRow * iconsPerRow + col) * 2 + 1;
            int shadowThreshold = shadowRow < 0 ? -1 : (shadowRow * iconsPerRow + col) * 2 + 1;

            // 1) 垫底层（暗淡）—— 只画一层
            if (shadowRow >= 0)
            {
                drawArmorCell(guiGraphics, x, baseY, shadowThreshold, armor, OVERFLOW_TINT, true);
            }

            // 2) 真身层（亮）—— 画在上面，盖住垫底
            drawArmorCell(guiGraphics, x, baseY, currentThreshold, armor, 0xFFFFFFFF, false);
        }
    }

    /**
     * 画护甲的一个格子（单行堆叠用）。
     *
     * <p>{@code threshold = row * 每行图标数 + col) * 2 + 1}，即原版
     * {@code Gui.renderArmor} 里那个「这一格覆盖到第几点」的判据（javap {@code Gui.txt:2509-2554}）：
     * {@code threshold < armor} ⇒ 整图标；{@code == armor} ⇒ 半图标；否则空框。</p>
     *
     * @param shadow {@code true} = 垫底层：这一格没护甲值时补一个暗淡空框，
     *               让「下面还压着一层」可见；{@code false} = 真身层，没值就不画
     */
    private static void drawArmorCell(GuiGraphics guiGraphics, int x, int y, int threshold, int armor,
            int tint, boolean shadow)
    {
        if (threshold < 0)
        {
            return;
        }

        if (threshold < armor)
        {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_FULL_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
        else if (threshold == armor)
        {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_HALF_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
        else if (threshold - 1 < armor)
        {
            // 原版 javap Gui.txt:2540-2554 的空图标分支
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_EMPTY_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
        else if (shadow)
        {
            // 垫底层、这一格已无护甲值 ⇒ 暗淡空框，让「叠着一层」可见
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_EMPTY_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
    }

    // ------------------------------------------------------------------
    // 数字（本轮起统一用原版字体；microfont 那套点阵已整条删除）
    // ------------------------------------------------------------------

    /**
     * 在<b>对应栏的左侧</b>画「这一条有几个<b>满行</b>」，形如 {@code 3x}。
     *
     * <h2>1. 数字的含义：满行数，不是总量</h2>
     *
     * <p>完全对应同类实现 {@code 满行数渲染器.drawBarRowCount} 的
     * {@code countFullRowsOnly} 分支（满行数渲染器）：</p>
     * <pre>
     * float rowCount = barValue / (float) maxRowCount;
     * if (!alwaysRenderRowCount &amp;&amp; rowCount &lt;= 1.0F) return;   // 一行都不到 / 正好一行 ⇒ 不画
     * numberValue = countFullRowsOnly ? Mth.floor(rowCount)   // ← 本实现固定走这一支
     *                                 : Mth.ceil(rowCount);
     * </pre>
     * <p>所以 <b>38 颗心 = 76 点 → {@code 76 / 20 = 3.8 → "3x"}</b>（3 个满行 + 8 颗），
     * 与用户给的例子等价；15 颗心 = 30 点 → {@code 1.5 → "1x"}；
     * 正好 10 颗心（20 点）→ {@code rowCount == 1.0} ⇒ 不画（原版血量，没有可数的东西）。</p>
     *
     * <p>⚠️ 上一版画的是<b>真实总量</b>（{@code "76x"}），而且门限用的是「画了几行 ≤ 1 就不画」
     * —— 两处都与同类模组 {@code allowCount} 的原意不同，用户按例子要求的就是现在这个形态。</p>
     *
     * <p>分母由调用方给：血量 {@link #HEALTH_POINTS_PER_ROW}（20 点）、
     * 护甲 {@link #ARMOR_POINTS_PER_ROW}（20 点 = 10 图标 × 2 点）。</p>
     *
     * <h2>2. 位置：对应栏的左侧、与该行垂直居中对应</h2>
     *
     * <p>把行数画在条的<b>左外侧</b>：满行数渲染器 的
     * {@code posX -= config.rowCount.rowCountX ? 7 : 3}（{@code left = true}），
     * 而 {@code posX} 是 {@code 数值条叠加层.java:19,35} 传进来的
     * {@code posX - 2}（{@code posX} 就是条的左端）。逐个 sprite 展开算一遍：
     * 数字 sprite 3 宽、'x' sprite 3 宽、字距 4 像素，最终<b>整串文字的右边缘正好停在
     * 「条左端 - 2」</b>（1 位数 7 宽：{@code [左端-9, 左端-2)}）。</p>
     *
     * <p>本实现沿用这条锚点（{@link #NUMBER_GAP} = 2），于是：
     * 「对应栏的左侧」= 文字右对应到 {@code leftX - 2}，纵向与该行图标居中
     * （该功能字体路径是 {@code posY + 1}；本实现按
     * {@code rowY + (ICON_SIZE - FONT_LINE_HEIGHT) / 2} 算，落在同一条视觉中线上）。</p>
     *
     * <p>⚠️ 上一版把数字画在条的<b>上方一行</b>（{@code baseY - 2} 为底边），
     * 那一行正好是堆叠出来的第二行心 —— 数字直接压在心上，这就是用户说的
     * 「显示位置不对」。</p>
     *
     * <h2>3. 字形：本轮起统一用<b>原版字体</b>（用户要求「把像素删掉」）</h2>
     *
     * <p>本方法现在只有一条绘制路径：
     * {@code GuiGraphics.drawString(Font, Component, int, int, int, boolean)}
     * 的 shadow 参数（1.21.11 javap {@code GuiGraphics} 实测存在；
     * 等于该功能 满行数渲染器 的 {@code forceFontRenderer} 分支）。</p>
     *
     * <p><b>删掉了什么</b>：早先默认走的是作者本人画的 microfont 点阵
     * （{@code features/PixelDigitFont.java} + {@code assets/xtweak/textures/gui/microfont.png}
     * 的 {@code 0-9} + 本项目补画的乘号 {@code pixel_x.png}，子设置
     * {@code stackedBarsPixelNumbers} 切换）。用户明确要求
     * 「堆叠血量之类的我觉得直接数字还不错，把像素删掉吧」，
     * 于是<b>那整个类、那两张贴图、那个子设置、以及两条语言文件里提到像素字体的文案</b>
     * 全部删除，本方法只剩原版字体这一条。</p>
     *
     * <h2>4. 为什么位置一个像素都没变</h2>
     *
     * <p>锚点算式是把「文字的<b>右边缘</b>」钉在 {@code leftX - NUMBER_GAP} 上：</p>
     * <pre>
     * textWidth = Font.width(text)          // 换成原版字体后，宽度改由它量
     * textX     = leftX - 2 - textWidth     // 右边缘 = textX + textWidth = leftX - 2  ✔ 不变
     * textY     = rowY + (9 - 8) / 2        // 整数除法 → rowY + 0，= 顶边与本行图标顶边齐平
     * </pre>
     * <p>也就是说「对应语义」与字形<b>无关</b>：不管文字多宽、多高，右边缘与纵向居中
     * 都由上面两条算式保证。像素字体的 {@code PixelDigitFont.textWidth} 已经被删，
     * 现在唯一的宽度来源就是 {@code Font.width} —— 这同时消除了「两条路径宽度算法不同、
     * 切换时数字跳位置」这个隐患。</p>
     *
     * @param barValue     这一条的真实数值（当前血量点数 / 当前护甲点数）——
     *                     与同类模组 {@code 数值条叠加层,35} 传
     *                     {@code Mth.ceil(player.getHealth())} / {@code player.getArmorValue()} 一致
     * @param pointsPerRow 一行满是多少点（血量 / 护甲都是 {@link #ARMOR_POINTS_PER_ROW} 那一族）
     */
    private static void drawRowCount(GuiGraphics guiGraphics, int leftX, int rowY, int barValue, int pointsPerRow)
    {
        if (barValue <= 0 || pointsPerRow <= 0)
        {
            return;
        }

        float rowCount = barValue / (float) pointsPerRow;

        // 本工程的做法满行数渲染器：one row or less → nothing to count
        if (rowCount <= 1.0F)
        {
            return;
        }

        String text = Mth.floor(rowCount) + "x";
        Font font = Minecraft.getInstance().font;
        int textWidth = font.width(text);

        // 右对应到「条左端 - NUMBER_GAP」，纵向与本行图标居中（见本方法注释第 2 节）
        int textX = leftX - NUMBER_GAP - textWidth;
        int textY = rowY + (ICON_SIZE - FONT_LINE_HEIGHT) / 2;

        // shadow = true：原版字体的投影，作用与早先那张点阵贴图里烘焙的描边层一致
        //（在天空 / 地面背景上都能把白字衬出来），所以视觉上「压暗 / 衬底」的规则没有变
        guiGraphics.drawString(font, Component.literal(text), textX, textY, NUMBER_COLOR, true);
    }
}
