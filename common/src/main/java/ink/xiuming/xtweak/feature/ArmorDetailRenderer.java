package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

/**
 * 「细节盔甲」—— 把护甲条<b>连同它自己的贴图</b>一起做成本工程的独立一级功能
 * （上一轮只做了「检测到同类模组在场就整条让位」，再上一轮做了本体但<b>没有配贴图</b>）。
 *
 * <h2>0. 一句话</h2>
 *
 * <p>本类用本工程自带的
 * {@code assets/xtweak/textures/gui/detailarmor/armor_bar.png} 画出这条护甲条：
 * 只画<b>当前那一行</b>（一行 20 点 = 10 个图标、每图标 2 点）、半图标（同一格里两件不同装备各占一点）、
 * <b>耐久告警的闪烁描边</b>、<b>附魔保护光效</b>、<b>荆棘受击泛红</b>、<b>经验修补闪光</b>、
 * <b>盔甲纹饰</b>。溢出到第二行以上的部分由
 * {@link StackedBarsRenderer#drawRowCount} 的 {@code Nx} 文字表达（不额外画小刻度，理由见第 5 节），
 * 而当前这一行里「还没有护甲值的那几格」在有额外护甲时画成<b>阴影护甲图标</b>
 * （不是黑的空图标），并且<b>在真身底下同一个 y 先铺一整行阴影护甲</b>
 * —— 那一层 10 格全是阴影护甲图标、随后被真身压在下面（用户确认的最终形态；
 * 修复经过见第 7 节、坐标算式见第 8 节）。</p>
 *
 * <h2>1. 这条护甲条的取片布局（字节码实测）</h2>
 *
 * <p>本节全部结论来自对本工程实际使用的官方映射 jar 做 {@code javap -p -c} 核对，
 * 关键点如下
 * （类名已换成本工程的官方映射名，对照见
 * {@link StackedBarsRenderer#细节护甲条()} 的注释）：</p>
 *
 *
 * <h2>2. 贴图：本工程自带（用户明确授权使用）</h2>
 *
 * <p>用户原话：「细节盔甲贴图有问题，重新检查代码实现并<b>完全沿用贴图</b>
 * [贴图是我重绘过的，可以使用]」。因此本工程使用这两张贴图
 * （授权记录在本工程维护者的说明里）：</p>
 * <pre>
 * 素材                                                           本仓库
 * armor_bar.png (128x128, 2540 B) →  assets/xtweak/textures/gui/detailarmor/armor_bar.png
 * armor_trim.png (18x18,  259 B) →  assets/xtweak/textures/gui/detailarmor/armor_trim.png
 *                                 + trim_&lt;材质&gt;.png × 11（构建期重着色，见下）
 * </pre>
 *
 * <p>取片偏移按这套布局（8 个材质块 + 默认格 / 空格 + 附魔与纹饰两套叠加取片）：</p>
 * <pre>
 * 材质                图标全格 u   图标半格 u   v
 * NETHERITE（下界合金）      9           0      9
 * DIAMOND（钻石）           27          18      9
 * TURTLE_HELMET（海龟壳）    45          36      9
 * IRON（铁，= 认不出的默认）  63          54      9
 * CHAINMAIL（锁链）         81          72      9
 * GOLDEN（金）              99          90      9
 * LEATHER（皮革，吃染色）    117         108      9   ← 颜色 = DyedItemColor.getOrDefault(stack, LEATHER_COLOR)
 * COPPER（铜）               9           0     74
 * 空图标                    45           -      0
 * 描边（全格 / 半格）         9          27      0
 * 荆棘（全格 / 半格）        36          27     18
 * 附魔光效（12 帧 × 3 行）  frame*9       -    27 + half*9   （half 0 = 全格、1 = 右半、2 = 左半）
 * </pre>
 *
 * <p>{@code v} 全部取<b>本身配色</b>的那一档（另一套「贴近原版」的取片是把 {@code v} 再加 45；
 * 本模组固定用本身配色那一档）。</p>
 *
 * <p><b>纹饰的 11 张重着色贴图是构建期产物</b>：运行期做法是把 {@code armor_trim.png} 的灰度按
 * 8 档 palette 重着色成 {@code <ns>:dynamic/trim_&lt;材质&gt;}。本模组没有动态贴图
 * 注册（也不想为此引入运行期 TextureManager 依赖），于是把同一个函数在
 * <b>生成资源时</b>跑一遍：{@code trim_amethyst/copper/diamond/emerald/gold/iron/lapis/
 * netherite/quartz/redstone/resin.png}，运行时按材质名直接选文件 —— 像素结果与那套口径一致。</p>
 *
 * <h2>3. 耐久：阈值分级与闪烁算式</h2>
 *
 * <p>每 tick 算一次</p>
 * <pre>
 * durabilityPercent = (1 - damage / maxDamage) * 100
 * </pre>
 * <p>并按 50% / 25% / 10% / 5% 四级判「刚跌破」，颜色为：
 * 50% = 黄 {@code (255,255,0)}、25% = 橙 {@code (255,165,0)}、
 * 10% = 深橙 {@code (255,100,0)}、5% = 红 {@code (255,0,0)}。</p>
 *
 * <p>本类的默认值取「不打扰」口径 ——
 * <b>50% 那一级默认不告警</b>，其余三级启用；
 * 表达方式收敛成一个<b>可配的百分数</b>（4 = 50% / 3 = 25% / 2 = 10% / 1 = 5%，
 * 见 {@link PersonalConfig.ArmorDetail#DURABILITY_WARN_LEVEL}），
 * 默认 <b>3（= 25% 起告警）</b>。</p>
 *
 * <p>闪烁（红描边）是一段三角波呼吸：{@code speed = 30}，</p>
 * <pre>
 * t = ticks % (speed * 4)
 * t ≥ speed * 2        → alpha = 0
 * t % (speed * 2) &lt; speed → alpha = lerp(t % speed / (speed - 1), 0.00, 0.65) * 255
 * 否则                  → alpha = lerp(t % speed / (speed - 1), 0.65, 0.00) * 255
 * Color(255, 25, 25, alpha)
 * </pre>
 * <p>本类 {@link #lowDurabilityAlpha()} 就是这条算式（{@code speed} 固定 30，
 * 本模组不提供特效速度配置）。</p>
 *
 * <p>「闪烁画在哪些图标上」也一样：只有
 * {@code damage / maxDamage >= 0.92}（<b>已经损耗 92% 以上</b>、也就是只剩不到 8% 耐久）
 * 的装备才参与 —— 注意这个 0.92 是<b>损坏比例</b>不是剩余比例，
 * 所以 50% / 25% / 10% 那几档只走「分级告警描边」，不闪。</p>
 *
 * <h2>4. 附魔 / 荆棘 / 修补 / 纹饰：颜色语义与实现对应</h2>
 *
 * <p>附魔辨色（注意是<b>按优先级取第一个非零</b>）：</p>
 * <pre>
 * 弹射物保护 &gt; 爆炸保护 &gt; 火焰保护 &gt; 其它保护
 * 弹射物 = 青 (153,255,255)、爆炸 = 紫 (112,51,173)、火焰 = 黄 (255,255,0)、
 * 其它   = 橙红 (210,56,0)
 * </pre>
 * <p>「普通保护」用的是 {@code (255,255,255)}，本类把它换成同族的橙红，
 * 因为白描边压在原版银灰护甲图标上几乎看不出来。
 * 这一条差异写进第 6 节的清单。</p>
 *
 * <p>光效强度：{@code effectType} 默认 {@code AURA}，alpha 恒 <b>80</b>；
 * 帧号算式 {@code t = guiTicks / 3 % 36}、只有 {@code t < 12} 时画
 * （{@code u = t % 12 * 9}）—— 也就是「亮 12 tick、暗 24 tick」的循环
 * （时钟用 {@link StackedBarsRenderer#ticks()}，与 {@code Gui.getGuiTicks()} 同频 20 Hz）。</p>
 *
 * <p>荆棘：掉血后按 {@code totalDuration = 12} 分三段
 * —— 前 1/2 红 {@code (255,0,0)}、接下来 1/4 浅红 {@code (255,60,60)}、
 * 最后 1/4 更浅 {@code (255,150,150)}，超过 12 tick 回到白。本类
 * {@link #thornsColor()} 逐条对应（超时返回 {@code 0} = 不画）。</p>
 *
 * <p>经验修补：12 tick 窗口内在图标上按三条不同周期的
 * 闪光位置撒白点，颜色 {@code alpha << 24 | 0xFFFFFF}（alpha 100/200/255 三档）。
 * 本类 {@link #drawMendingSparkle} 的位置与三档 alpha 逐数相同，只是把「1 像素点」
 * 放大成 2x2（原版 GUI 缩放下 1 像素太小）。</p>
 *
 * <p>纹饰（{@code ArmorTrimHandler.TrimMaterial}）：11 种材质的 8 色 palette
 * 在构建期烘进 {@code trim_&lt;材质&gt;.png}，运行时按
 * {@code ArmorTrim.material().value().description().getString()} 里的小写关键字选文件
 * （与那张按 {@code ResourceKey} 比对的表等价）。</p>
 *
 * <h2>5. 为什么不再画「左侧溢出小刻度」</h2>
 *
 * <p>把「超出 1 行的部分」表达成条左侧一排小刻度
 * （{@code 护甲条渲染器.java:437-441}）。本模组早先的实现里，
 * 同一个位置已经由 {@code Nx} <b>满行数文字</b>占用
 * （右对应到「栏左端 - 2」，见 {@link StackedBarsRenderer#drawRowCount}）——
 * 再叠一排刻度就会压在同一个像素列上。用户本轮明确要求「行数用普通文字数字」，
 * 所以这里<b>只保留文字</b>：{@code 2x} 与「一排小刻度」是同一件信息的两种写法，
 * 文字信息量还更明确（刻度读不出具体几行，得数）。</p>
 *
 * <h2>6. 诚实边界：实现了什么、没实现什么</h2>
 *
 * <p><b>实现了</b>（外观与信息齐，且<b>贴图就是它的</b>）：</p>
 * <ul>
 *   <li>只画当前一行（20 点 = 10 图标），半图标与「同一格里两件装备」的镜像情况；</li>
 *   <li>耐久：按装备粒度的<b>闪烁红描边</b> + 可配阈值的<b>分级告警描边</b>；</li>
 *   
 *   
 *   <li>经验修补闪光（12 tick 窗口、三处白点）；</li>
 *   <li>盔甲纹饰（11 种材质的 palette 重着色贴图）。</li>
 * </ul>
 *
 * <p><b>没实现，以及为什么不实现</b>：</p>
 * <ol>
 *   
 *   <li><b>左侧溢出小刻度</b> —— 见第 5 节，已有 {@code Nx} 文字；</li>
 *   <li><b>护甲值 X/Y 偏移</b>（{@code armorBarOffsetX/Y}）—— 本模组的护甲位置与血量堆叠
 *       是同一套算式算出来的，加偏移会让两者错位；</li>
 *   <li><b>左对应 / 反转槽位</b>（{@code toggleInverseSlot}）—— 本模组一律左起；</li>
 *   
 *   <li><b>统一色 / 附魔对应 / 特效速度 / 保护光效的 OUTLINE 模式</b>
 *       （{@code toggleUniformColor} / {@code toggleAlignEnchantments} /
 *       {@code effectSpeed} / {@code effectType = OUTLINE}）—— 纯风格旋钮，
 *       本类固定 AURA + NORMAL；</li>
 *   <li><b>空条（护甲 0 点也铺 10 个空图标）</b> —— 保持原版「0 点不画」；</li>
 *   
 *   
 * </ol>
 *
 * <p><b>一处口径差异</b>：本类显示的总护甲点数取 {@code Player.getArmorValue()}
 * （与原版图标数一致）；其形态是自己遍历 4 件装备的护甲属性累加。两者在正常装备下相等，
 * 只有「用 {@code /attribute} 直接改玩家护甲属性」这类非常规情况下会不同 ——
 * 本模组选择跟原版。</p>
 *
 * <h2>7. 本轮修复（用户实测的「溢出画到第二行 + 溢出层变黑底」）</h2>
 *
 * <p>现场事实（用户配置 + 代码路径，逐条可复核）：</p>
 * <ol>
 *   <li>配置：{@code stackedBars=true}、{@code stackedBarsArmor=true}、
 *       {@code armorDetailBars=true}、{@code preciseHearts=true}；</li>
 *   
 *   <li>那一行里「还没有护甲值的那几格」原来画的是 {@code armor_bar.png} 的
 *       <b>空图标</b>（{@code (45,0)}：{@code #000000} 描边 + {@code #3D3D3D} 填充，
 *       逐像素实测见报告）—— 一眼看过去就是「<b>黑色的护甲背景</b>」；
 *       「额外护甲」= 20 点以上那部分，正好画在这一行上 ⇒
 *       用户原话「溢出画到了第二行，且溢出层变成黑底」。</li>
 * </ol>
 *
 * <p>修复：<b>当护甲条本身是堆叠的（{@code armor > 20}，也就是「有额外护甲」）时，
 * 这些格子改画「阴影护甲图标」</b> —— 用同一张 {@code armor_bar.png} 的<b>全格护甲图标</b>
 * 乘上 {@link StackedBarsRenderer#OVERFLOW_TINT}（RGB×0x60、alpha×0xA0），
 * 于是它保留护甲的形状与高光、只是暗且半透明，读起来是「阴影里的护甲」。
 * 单行（{@code armor <= 20}）时仍按原版口径铺空图标 —— 那是原版玩家早已习惯的样子，
 * 且用户的要求原文就是「<b>有额外护甲时</b>……」。</p>
 *
 * <p>⚠️ 用户当轮原话「下面那行」有歧义（可能指「当前行里空着的那几格」）。
 * 最初取的是后一种口径（只画当前一行 + 空着的那几格用阴影而不是黑块）；
 * 后来又按「再补一整行」做过一版。本轮用户澄清了口径：
 * 「真身应该和阴影行重叠，真身在阴影行上面不是指坐标 y 高，是叠加在阴影上面」——
 * 于是最终形态是<b>同一个 y 上先铺一整行阴影、真身压在它之上</b>，
 * 不再额外占一行。做法与坐标算式见第 8 节。</p>
 *
 * <h2>8. 溢出显示的最终形态（本轮，用户确认）</h2>
 *
 * <p>规则：{@code armor > 20}（{@link StackedBarsRenderer#ARMOR_POINTS_PER_ROW}，即「有额外护甲」）时，
 * 先在<b>当前护甲行所在的同一个 y</b> 铺一整行压暗护甲（{@link #drawShadowRow}：
 * 10 格 × {@code armor_bar.png} 的全格护甲图标 × {@link StackedBarsRenderer#OVERFLOW_TINT}），
 * 随后真身图标也画在<b>同一个 y</b>、压在阴影之上 ——
 * 用户对「上面」的原话是「真身应该和阴影行重叠，真身在阴影行上面不是指坐标 y 高，是叠加在阴影上面」。
 * {@code armor <= 20} 时整段阴影不执行 —— 与改动前逐像素相同。</p>
 *
 * <p>坐标算式（{@code baseY = armorY()}，本工程既有常量，没有新增任何配置项）：</p>
 * <pre>
 * 调用方传进来的 baseY = armorY(healthY, rows)
 * healthY = guiHeight - 39                （原版血量基线，固定不动）
 * 血量堆占用的行（从下往上）：healthY - i * ROW_SPACING，i = 0 .. rows-1
 *
 * 本轮形态（仅当 armor &gt; 20）：
 *   阴影层 drawShadowRow 画在 y = baseY        （先画）
 *   真身   currentY      画在 y = baseY        （后画，盖在阴影之上）
 *   ⇒ 真身与阴影层**同坐标重叠**，不是上下两行
 * </pre>
 *
 * <p>也就是说：护甲块 <b>不额外占行</b> —— 真身与它的阴影层落在同一条护甲基线上，
 * 靠绘制顺序分出层次。整条护甲仍然停在「整个血量堆正上方 10 像素」，一个像素都没有往血量压。</p>
 *
 * <p>{@code Nx} 行数文字锚在 {@code baseY}（{@link StackedBarsRenderer#drawRowCount}
 * 的调用点一个字符都没改）—— 与「关掉细节盔甲时的原版图标多行堆叠」那条路一致：
 * 那条路的 {@code row 0} 也是画亮的那一行。</p>
 *
 * <p><b>纯客户端</b>：只读本地玩家的物品栏与经验，只改 HUD 绘制。</p>
 */
public final class ArmorDetailRenderer
{
    /** 一行最多 10 个护甲图标（原版 {@code Gui.renderArmor} 的 {@code i < 10}）。 */
    private static final int ICONS_PER_ROW = 10;

    /** 一个图标的边长（与原版 {@code renderArmor} 一致的 9）。 */
    private static final int ICON_SIZE = 9;

    /** 同一行内两个图标的水平间距（原版 {@code u * 8}）。 */
    private static final int ICON_SEPARATION = 8;

    // ------------------------------------------------------------------
    // 素材：本工程自带的 armor_bar.png / trim_*.png
    // ------------------------------------------------------------------

    /**
     * 护甲条主贴图 —— 本工程自带的那张 {@code armor_bar.png}（来源与授权见类注释第 2 节）。
     *
     * <p>用 {@code GuiGraphics.blit(RenderPipeline, Identifier, ...)} 画（不是
     * {@code blitSprite}）：这张图<b>不在 GUI 图集里</b>，走的是「直接引用贴图文件」那条路。</p>
     */
    private static final Identifier ARMOR_BAR_TEXTURE =
            Identifier.fromNamespaceAndPath("xtweak", "textures/gui/detailarmor/armor_bar.png");

    /** {@code armor_bar.png} 的边长（128，与类注释第 1 节的取片表同一坐标系）。 */
    private static final int ARMOR_BAR_SIZE = 128;

    /** 纹饰贴图（构建期重着色产物）的边长：{@code armor_trim.png} 是 18x18 = 两格。 */
    private static final int TRIM_TEXTURE_SIZE = 18;

    // ---- armor_bar.png 的取片偏移（坐标与类注释第 2 节的表一一对应） ----

    /** 各材质图标所在的行（{@code v}）；列见 {@link #MATERIAL_CELLS}。 */
    private static final int V_ICON = 9;

    /** 空图标（{@code CustomArmorBar.EMPTY} 的 {@code toggleEmptyBar = true} 那一支）。 */
    private static final int U_EMPTY = 45;
    private static final int V_EMPTY = 0;

    /** 描边片（{@code onInitializeClient()} 里的 {@code outline / outlineHalf}）。 */
    private static final int U_OUTLINE = 9;
    private static final int U_OUTLINE_HALF = 27;
    private static final int V_OUTLINE = 0;

    /** 荆棘片（{@code 护甲条渲染器} 的 {@code :781/:785} 两处 {@code drawTexture}）。 */
    private static final int U_THORNS_FULL = 36;
    private static final int U_THORNS_HALF = 27;
    private static final int V_THORNS = 18;

    /** 附魔光效：12 帧 × 3 行（{@code v = 27 + half * 9}，half 0 = 全格、1 = 右半、2 = 左半）。 */
    private static final int V_AURA_FULL = 27;
    private static final int V_AURA_RIGHT = 36;
    private static final int V_AURA_LEFT = 45;
    private static final int AURA_FRAMES = 12;

    /** 附魔光效的帧步长（{@code 原版 Gui.getGuiTicks() / 3 % 36}）。 */
    private static final int AURA_TICK_DIVISOR = 3;

    /** 附魔光效的周期（36 tick，其中前 12 帧有画面）。 */
    private static final int AURA_PERIOD = 36;

    /**
     * 一件装备在 {@code armor_bar.png} 里的取片位置。
     *
     * @param fullU 整图标的 u（半图标是 {@code halfU}）
     * @param halfU 左半图标的 u（镜像绘制即为右半）
     * @param v     两者共用的 v
     * @param dyed  {@code true} = 皮革类，要按 {@code DyedItemColor} 染色
     */
    private record MaterialCell(int fullU, int halfU, int v, boolean dyed)
    {
    }

    /**
     * 认不出的装备用的默认格 —— 就是铁那一格
     * （{@code new TextureOffset(63, 9)} / {@code (54, 9)}）。
     */
    private static final MaterialCell MATERIAL_DEFAULT = new MaterialCell(63, 54, V_ICON, false);

    /** 装备 → 取片位置（8 组注册，与类注释第 1 节的取片表一一对应）。 */
    private static final Map<Item, MaterialCell> MATERIAL_CELLS = new HashMap<>();

    static
    {
        MaterialCell netherite = new MaterialCell(9, 0, V_ICON, false);
        MaterialCell diamond = new MaterialCell(27, 18, V_ICON, false);
        MaterialCell turtle = new MaterialCell(45, 36, V_ICON, false);
        MaterialCell iron = new MaterialCell(63, 54, V_ICON, false);
        MaterialCell chainmail = new MaterialCell(81, 72, V_ICON, false);
        MaterialCell golden = new MaterialCell(99, 90, V_ICON, false);
        MaterialCell leather = new MaterialCell(117, 108, V_ICON, true);
        MaterialCell copper = new MaterialCell(9, 0, 74, false);

        register(netherite, Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE,
                Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS);
        register(diamond, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE,
                Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
        register(turtle, Items.TURTLE_HELMET);
        register(iron, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
        register(chainmail, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE,
                Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS);
        register(golden, Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE,
                Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS);
        register(leather, Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE,
                Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS);
        register(copper, Items.COPPER_HELMET, Items.COPPER_CHESTPLATE,
                Items.COPPER_LEGGINGS, Items.COPPER_BOOTS);
    }

    private static void register(MaterialCell cell, Item... items)
    {
        for (Item item : items)
        {
            MATERIAL_CELLS.put(item, cell);
        }
    }

    /**
     * 11 种盔甲纹饰材质 → 本仓库里那张构建期重着色好的贴图
     * （文件名与 {@code ArmorTrim.material().value().description().getString()} 里的小写关键字逐个对应）。
     */
    private static final Map<String, Identifier> TRIM_TEXTURES = new HashMap<>();

    static
    {
        for (String name : new String[] {
                "amethyst", "copper", "diamond", "emerald", "gold", "iron",
                "lapis", "netherite", "quartz", "redstone", "resin"
        })
        {
            TRIM_TEXTURES.put(name,
                    Identifier.fromNamespaceAndPath("xtweak", "textures/gui/detailarmor/trim_" + name + ".png"));
        }
    }

    /**
     * 耐久「纳入闪烁」的门限 —— 筛装备用的算式是
     * {@code (float) itemStack.getDamageValue() * 100.0F / ((float) itemStack.getMaxDamage() * 100.0F) >= 0.92F}。
     *
     * <p>⚠️ 这是<b>损坏比例</b>，不是剩余比例：{@code >= 0.92} 的意思是
     * 「<b>已经损耗了 92% 以上</b>」（也就是只剩不到 8% 耐久）才纳入闪烁范围。
     * 换句话说<b>闪烁红描边是很靠后的告警</b>，50% / 25% / 10% 那几档只走
     * 「分级告警描边」（见 {@link #notifyAlpha}），不闪。
     * 本类沿用这个数。</p>
     */
    private static final float DURABILITY_FLASH_DAMAGE_RATIO = 0.92F;

    /** 保护光效的 AURA 透明度（本类固定 80，不做成配置）。 */
    private static final int AURA_ALPHA = 80;

    /** 闪烁呼吸的速度（正常特效速度档，30）。 */
    private static final int ANIM_SPEED = 30;

    /** 荆棘泛红的总时长（正常特效速度档，12）。 */
    private static final int THORNS_DURATION = 12;

    /** 修补闪光的窗口（{@code mendingSpeed * 4 = 12}）。 */
    private static final int MENDING_WINDOW = 12;

    /** 护甲四槽，顺序与原版 {@code Gui.renderArmor} 的遍历一致（FEET → HEAD，最后画的压在上面）。 */
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };

    // ---- 事件状态（荆棘 / 修补：本类用「每 tick 比一次」，不额外注册 tick 回调） ----

    /**
     * 上一 tick 的玩家 UUID —— 换世界 / 换玩家时把 {@link #lastHealth} 复位，
     * 否则「从 20 点血的世界进到 10 点血的世界」会被当成掉血，白闪一次荆棘红
     * （本模组顺手把这一条修掉）。
     */
    private static java.util.UUID lastPlayerId;

    /** 上一 tick 的血量，{@code -1} = 还没初始化。 */
    private static float lastHealth = -1.0F;

    /** 上一 tick 的总经验值（经验修补闪光的触发源，见类注释第 4 节）。 */
    private static int lastExperience;

    /** 最近一次「掉血且身上带荆棘」的 tick。 */
    private static long lastThorns;

    /** 最近一次「总经验值上涨」的 tick（修补闪光的触发源）。 */
    private static long lastMending;

    /** 上一 tick 用过的耐久告警等级（0 = 无）；只在等级<b>下降</b>（= 装备又坏了一档）时刷新。 */
    private static int lastWarnLevel;

    /** 上一次告警刷新的 tick。 */
    private static long lastWarnTick;

    private ArmorDetailRenderer()
    {
    }

    /** @return 是否启用「细节盔甲」这一项（{@link XTweakConfigs.Features#ARMOR_DETAIL}，默认 false） */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ARMOR_DETAIL.getBooleanValue();
    }

    /** @return 是否画耐久告警（{@link PersonalConfig.ArmorDetail#DURABILITY_WARN}，默认 true） */
    public static boolean durabilityWarn()
    {
        return PersonalConfig.ArmorDetail.DURABILITY_WARN.getBooleanValue();
    }

    /** @return 是否画附魔（保护光效）/ 盔甲纹饰指示（{@link PersonalConfig.ArmorDetail#ENCHANT_INDICATOR}，默认 true） */
    public static boolean enchantIndicator()
    {
        return PersonalConfig.ArmorDetail.ENCHANT_INDICATOR.getBooleanValue();
    }

    /** @return 是否画经验修补闪光（{@link PersonalConfig.ArmorDetail#MENDING_INDICATOR}，默认 true） */
    public static boolean mendingIndicator()
    {
        return PersonalConfig.ArmorDetail.MENDING_INDICATOR.getBooleanValue();
    }

    /** @return 是否画荆棘受击泛红（{@link PersonalConfig.ArmorDetail#THORNS_INDICATOR}，默认 true） */
    public static boolean thornsIndicator()
    {
        return PersonalConfig.ArmorDetail.THORNS_INDICATOR.getBooleanValue();
    }

    /**
     * @return 当前生效的耐久告警等级：{@code 0} = 不告警、{@code 1} = 5%、
     *         {@code 2} = 10%、{@code 3} = 25%、{@code 4} = 50%
     *
     * <p>本模组把分级收敛成一个整数（见类注释第 3 节）。</p>
     */
    public static int warnLevel()
    {
        return Math.max(0, Math.min(4, PersonalConfig.ArmorDetail.DURABILITY_WARN_LEVEL.getIntegerValue()));
    }

    /**
     * 每 tick 一次的状态更新（由 {@code StackedBarsGuiMixin} 挂在原版 {@code Gui.tick()} 的
     * TAIL 上调用，与血量计时同一处）。
     *
     * <p>本类把两段每 tick 状态维护合成一次遍历：</p>
     * <ul>
     *   <li>血量下降且身上有荆棘 → 记 {@link #lastThorns}；</li>
     *   <li>算最坏的那件装备的耐久百分比，与告警阈值比对 → 刷新 {@link #lastWarnLevel}。</li>
     * </ul>
     *
     * <p>顺带维护「总经验值上涨」这个修补闪光的触发源（其形态是拾取经验的 Mixin，
     * 本模组不去碰 {@code Player.giveExperiencePoints}，改比 {@code totalExperience}，
     * 见类注释第 4 节）。</p>
     *
     * @param player 当前客户端玩家；{@code null} 时只把状态复位
     * @param ticks  当前 tick 计数（{@link StackedBarsRenderer#ticks()}）
     */
    public static void tick(Player player, long ticks)
    {
        if (player == null)
        {
            // player == null 时只复位状态，等下次进世界重新开始
            lastHealth = -1.0F;
            lastExperience = 0;
            lastWarnLevel = 0;
            lastPlayerId = null;
            return;
        }

        // 换玩家 / 换世界：先复位血量基线，否则「血量上限不同的两个世界来回切」会被当成掉血
        if (lastPlayerId == null || lastPlayerId.equals(player.getUUID()) == false)
        {
            lastPlayerId = player.getUUID();
            lastHealth = -1.0F;
            lastExperience = player.totalExperience;
            lastWarnLevel = 0;
        }

        float health = player.getHealth();

        // ---- 荆棘：掉血 + 身上带荆棘，就记下这一 tick ----
        if (lastHealth > health && lastHealth != -1.0F && hasThorns(player))
        {
            lastThorns = ticks;
        }

        lastHealth = health;

        // ---- 修补：本模组用自己的「总经验上涨」触发源（理由见类注释第 4 节） ----
        if (player.totalExperience > lastExperience)
        {
            lastMending = ticks;
        }

        lastExperience = player.totalExperience;

        // ---- 耐久告警：只在「等级又掉了一档」时刷新，同一档 100 tick 内不重复 ----
        int level = worstDurabilityLevel(player);

        // 玩家修了装备 / 换了更好的装备：重新武装，下次再跌破还要告警
        // （等级回升 = 复位，等下一次跌破重新刷窗口）
        if (level > lastWarnLevel)
        {
            lastWarnLevel = level;
            return;
        }

        if (level > 0 && level < lastWarnLevel && ticks - lastWarnTick >= 100L)
        {
            // 又跌破一档：刷新告警窗口（本类只做画面，见类注释第 6 节）
            lastWarnTick = ticks;
        }

        lastWarnLevel = level;
    }

    /**
     * 画整条护甲 —— 本功能对外的唯一入口。
     *
     * <p>只画<b>当前那一行</b>（{@code (armor - 1) / 20} 那一行），其余行由 {@code Nx} 文字表达；
     * 当前行里「还没有护甲值的那几格」在<b>有额外护甲</b>时画成阴影护甲图标（见类注释第 7 节），
     * 并且<b>在真身底下（同一个 y）先铺一层</b>压暗护甲、真身随后压在它上面
     * （见类注释第 8 节与 {@link #drawShadowRow}）。</p>
     *
     * @param guiGraphics 绘制目标
     * @param player      相机玩家
     * @param leftX       条的左端 x（{@link StackedBarsRenderer#healthLeftX}）
     * @param baseY       护甲基线 y（{@link StackedBarsRenderer#armorY}）。
     *                    没有额外护甲时它是「当前行」的 y；
     *                    有额外护甲时真身与它底下的阴影层<b>同在 {@code baseY}</b>，
     *                    真身后画、压在阴影之上（见类注释第 8 节）
     * @param armor       总护甲点数（{@code Player.getArmorValue()}）
     */
    public static void drawArmorBar(GuiGraphics guiGraphics, Player player, int leftX, int baseY, int armor)
    {
        if (armor <= 0)
        {
            // 原版 {@code Gui} 里 armorValue <= 0 直接 return（javap 实测）；
            // 本模组保持原版行为：0 点不铺空图标（见类注释第 6 节）
            return;
        }

        List<Point> points = armorPoints(player);

        // ---- 当前「真身」是哪 20 点（一行 10 格 × 每格 2 点）----
        // 护甲条恒占一行：真身 = 装得下「当前护甲最后一点」的那一组 20 点，
        // 它下面那些组用暗淡图标垫在同一列（见类注释第 7 节）。
        // 例：25 点 ⇒ currentRow = 1 ⇒ rowStart = 20，真身画第 21~25 点那 3 格，
        //     第 0~19 点那 10 格作为暗淡垫层。
        int currentRow = (armor - 1) / StackedBarsRenderer.ARMOR_POINTS_PER_ROW;
        int rowStart = currentRow * StackedBarsRenderer.ARMOR_POINTS_PER_ROW;

        // 「有额外护甲」= 护甲条本身是堆叠的（> 20 点）
        boolean stacked = armor > StackedBarsRenderer.ARMOR_POINTS_PER_ROW;

        // 当前行的 y：
        //   护甲条<b>恒占一行</b>（超出 20 点的部分以暗淡图标叠在同一列，与血量条同一套观感），
        //   所以真身与垫层永远画在 baseY 这一个 y 上：先铺垫层、再把真身叠上去
        //   （真身覆盖垫层，用户要的「叠加在阴影上面」）。没有额外护甲时只有真身，逐像素不变。
        int currentY = baseY;

        // 耐久闪烁：最坏那件装备的等级 → 呼吸 alpha；alpha == 0 时不画
        // ⚠️ 关掉「耐久告警」时这里必须是 0：闪烁红描边本身就属于「耐久告警」这一项，
        //    不能因为「不告警」就退化成「用最低那一档的颜色一直画」
        int worstTier = durabilityWarn() ? worstDurabilityLevel(player) : 0;
        int flashAlpha = worstTier > 0 ? lowDurabilityAlpha(StackedBarsRenderer.ticks()) : 0;
        int flashColor = withAlpha(0xFFFF1919, flashAlpha);

        // 告警色：黄 → 橙 → 深橙 → 红（与 {@link #warnRgb} 的表一致）
        int warnRgb = warnRgb(worstTier);
        int warnColor = warnRgb == 0
                ? 0
                : withAlpha(warnRgb, notifyAlpha(StackedBarsRenderer.ticks(), worstTier));

        // 荆棘片的颜色（与具体装备无关，先在循环外算好）
        int thornsOverlayColor = thornsIndicator() ? thornsColor(StackedBarsRenderer.ticks()) : 0;

        // ---- 0) 溢出垫层：有额外护甲（> 20 点）时，先在<b>同一个 y</b> 铺一整行压暗护甲，
        //        随后真身图标画在它上面、覆盖掉重叠部分 —— 这就是「真身叠加在阴影上面」。
        //        护甲 <= 20 点时整段不执行，行为与改动前逐像素相同。
        if (stacked)
        {
            drawShadowRow(guiGraphics, leftX, currentY, points);
        }

        for (int col = 0; col < ICONS_PER_ROW; col++)
        {
            int firstIndex = rowStart + col * 2;
            int secondIndex = firstIndex + 1;
            int x = leftX + col * ICON_SEPARATION;

            Point first = firstIndex < points.size() ? points.get(firstIndex) : null;
            Point second = secondIndex < points.size() ? points.get(secondIndex) : null;
            boolean hasFirst = firstIndex < armor;
            boolean hasSecond = secondIndex < armor;
            boolean fullIcon = hasFirst && hasSecond && first != null && second != null && first.sameItem(second);
            boolean twoHalves = hasFirst && hasSecond && fullIcon == false;
            boolean leftHalfOnly = hasFirst && hasSecond == false;

            // ---- 1) 图标本体（贴图与取片偏移全部来自本工程自带的 armor_bar.png） ----
            if (fullIcon)
            {
                drawIcon(guiGraphics, first, x, currentY, false, false);
            }
            else if (twoHalves)
            {
                // 两件不同装备共享一格：先画右半（镜像）再画左半
                drawIcon(guiGraphics, second, x, currentY, true, true);
                drawIcon(guiGraphics, first, x, currentY, true, false);
            }
            else if (leftHalfOnly)
            {
                // 只剩第一个点：先铺底色，再画左半
                drawBaseCell(guiGraphics, x, currentY, stacked, points, firstIndex);
                drawIcon(guiGraphics, first, x, currentY, true, false);
            }
            else
            {
                // 整格都在当前护甲值之外：只有底色（有额外护甲时 = 阴影护甲图标，见类注释第 7 节）
                drawBaseCell(guiGraphics, x, currentY, stacked, points, firstIndex);
                continue;
            }

            // ---- 2) 指示层（顺序即优先级：贴图类指示先画，描边最后画，保证描边永远可见） ----

            if (enchantIndicator())
            {
                if (fullIcon || leftHalfOnly)
                {
                    // 整格 / 单左半：纹饰优先，其次保护光效
                    String trim = trimMaterial(first);

                    if (trim != null)
                    {
                        drawTrim(guiGraphics, x, currentY, trim, leftHalfOnly, false);
                    }
                    else
                    {
                        drawAura(guiGraphics, x, currentY, fullIcon ? 0 : 2, protectBorderColor(first));
                    }
                }
                else
                {
                    // 两半各画自己的纹饰
                    String trimFirst = trimMaterial(first);
                    String trimSecond = trimMaterial(second);

                    if (trimFirst != null || trimSecond != null)
                    {
                        if (trimSecond != null)
                        {
                            drawTrim(guiGraphics, x, currentY, trimSecond, true, true);
                        }

                        if (trimFirst != null)
                        {
                            drawTrim(guiGraphics, x, currentY, trimFirst, true, false);
                        }
                    }
                    else
                    {
                        drawAura(guiGraphics, x, currentY, 1, protectBorderColor(second));
                        drawAura(guiGraphics, x, currentY, 2, protectBorderColor(first));
                    }
                }
            }

            if (thornsOverlayColor != 0)
            {
                // 荆棘片：全格 / 左半 / 右半
                drawThorns(guiGraphics, x, currentY, fullIcon ? 0 : 2, false, thornsOverlayColor);

                if (twoHalves)
                {
                    drawThorns(guiGraphics, x, currentY, 1, true, thornsOverlayColor);
                }
            }

            if (mendingIndicator() && (hasMending(first) || hasMending(second)))
            {
                drawMendingSparkle(guiGraphics, x, currentY, StackedBarsRenderer.ticks());
            }

            // ---- 耐久：闪烁红描边先画，告警描边压在最上面 ----
            if (flashAlpha != 0)
            {
                drawDurabilityOutline(guiGraphics, x, currentY, fullIcon, twoHalves, first, second, flashColor);
            }

            if (warnColor != 0)
            {
                drawDurabilityOutline(guiGraphics, x, currentY, fullIcon, twoHalves, first, second, warnColor);
            }
        }

        // ---- 3) 溢出垫层已在第 0 步（真身之前）画完，这里不再重复绘制 ----
    }

    /**
     * 真身底下的那一层阴影护甲 —— 与真身<b>同一个 y</b>，先画、随后被真身盖住。
     *
     * <p>护甲 &gt; 20 点（一行放不下、有「额外护甲」）时，{@link #drawArmorBar} 在护甲基线
     * {@code y} 上铺这一行：<b>10 格全部</b>画 {@link StackedBarsRenderer#OVERFLOW_TINT}
     * 压暗过的整格护甲图标 —— 不是空图标、也不是黑块。材质逐格按
     * {@link #drawBaseCell} 的同一规则挑（取该格往前最近的一个真实护甲点）。
     * 真身图标随后画在同一个 {@code y}，于是「真身叠加在阴影上面」。</p>
     *
     * @param points 这一帧的护甲点列表（用来挑阴影的材质）
     * @param y      护甲基线 y（= {@code currentY} = {@code StackedBarsRenderer.armorY}）
     */
    private static void drawShadowRow(GuiGraphics guiGraphics, int leftX, int y, List<Point> points)
    {
        for (int col = 0; col < ICONS_PER_ROW; col++)
        {
            drawBaseCell(guiGraphics, leftX + col * ICON_SEPARATION, y, true, points, col * 2);
        }
    }

    /**
     * 一格「没有护甲值」的底色。
     *
     * <ul>
     *   <li><b>有额外护甲</b>（{@code stacked}，即护甲 &gt; 20 点）：画
     *       <b>阴影护甲图标</b> —— 它那张全格护甲图标 × {@link StackedBarsRenderer#OVERFLOW_TINT}。
     *       这是本轮修复（用户原话：「有额外护甲时，下面那行应该是有阴影的护甲图标，
     *       而不是直接变成黑色的护甲背景」，见类注释第 7 节）。</li>
     *   
     * </ul>
     *
     * @param points  这一帧的护甲点列表（用来给阴影挑一个「附近真实装备」的材质）
     * @param index   这一格在 {@code points} 里的起始下标
     */
    private static void drawBaseCell(GuiGraphics guiGraphics, int x, int y, boolean stacked,
            List<Point> points, int index)
    {
        if (stacked == false)
        {
            drawCell(guiGraphics, x, y, U_EMPTY, V_EMPTY, false, 0xFFFFFFFF);
            return;
        }

        Point reference = null;

        // 从这一格往前找最近的一个真实点（找不到就用最后一个），避免阴影用错材质
        for (int i = Math.min(index, points.size() - 1); i >= 0 && reference == null; i--)
        {
            reference = points.get(i);
        }

        if (reference == null && points.isEmpty() == false)
        {
            reference = points.get(points.size() - 1);
        }

        MaterialCell cell = materialFor(reference);
        drawCell(guiGraphics, x, y, cell.fullU(), cell.v(), false,
                StackedBarsRenderer.OVERFLOW_TINT);
    }

    /**
     * 画一个护甲图标（整格 / 左半 / 右半），素材与取片偏移都来自它那张 {@code armor_bar.png}。
     *
     * @param half   {@code true} = 半图标（取 {@code halfU}，镜像后即为右半）
     * @param mirror {@code true} = 水平镜像
     */
    private static void drawIcon(GuiGraphics guiGraphics, Point point, int x, int y, boolean half, boolean mirror)
    {
        MaterialCell cell = materialFor(point);
        int color = iconColor(cell, point);

        drawCell(guiGraphics, x, y, half ? cell.halfU() : cell.fullU(), cell.v(), mirror, color);
    }

    /**
     * 一张 9x9 的贴图片段 —— 从 {@code armor_bar.png} 的 {@code (u, v)} 取一片 9x9 画到
     * {@code (x, y)}。
     *
     * <p>用的是 13 参的 {@code GuiGraphics.blit(RenderPipeline, Identifier, int x, int y,
     * float u, float v, int w, int h, int regionWidth, int regionHeight, int texW, int texH,
     * int color)}（javap 实测存在，且 {@code innerBlit} 会把 u/v 除以贴图尺寸）：
     * 镜像时传 {@code u + regionWidth} 与 {@code -regionWidth}。</p>
     */
    private static void drawCell(GuiGraphics guiGraphics, int x, int y, int u, int v, boolean mirror, int color)
    {
        if (mirror)
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, ARMOR_BAR_TEXTURE,
                    x, y, u + ICON_SIZE, v, ICON_SIZE, ICON_SIZE, -ICON_SIZE, ICON_SIZE,
                    ARMOR_BAR_SIZE, ARMOR_BAR_SIZE, color);
        }
        else
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, ARMOR_BAR_TEXTURE,
                    x, y, u, v, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE,
                    ARMOR_BAR_SIZE, ARMOR_BAR_SIZE, color);
        }
    }

    /**
     * 耐久描边（闪烁红 + 分级告警）—— 用它那张描边片 {@code (9,0)} / {@code (27,0)}，
     * 颜色走乘法 tint（白色描边 × 颜色 = 颜色本身）。
     *
     * @param fullIcon  {@code true} = 整格描边（{@code (9,0)}）
     * @param twoHalves {@code true} = 一格两件装备，左右各描一次（{@code (27,0)} + 镜像）
     */
    private static void drawDurabilityOutline(GuiGraphics guiGraphics, int x, int y, boolean fullIcon,
            boolean twoHalves, Point first, Point second, int color)
    {
        if (fullIcon)
        {
            if (isDurabilityCritical(first))
            {
                drawCell(guiGraphics, x, y, U_OUTLINE, V_OUTLINE, false, color);
            }

            return;
        }

        if (twoHalves)
        {
            if (isDurabilityCritical(second))
            {
                drawCell(guiGraphics, x, y, U_OUTLINE_HALF, V_OUTLINE, true, color);
            }

            if (isDurabilityCritical(first))
            {
                drawCell(guiGraphics, x, y, U_OUTLINE_HALF, V_OUTLINE, false, color);
            }

            return;
        }

        // 只剩第一个点（左半图标）
        if (isDurabilityCritical(first))
        {
            drawCell(guiGraphics, x, y, U_OUTLINE_HALF, V_OUTLINE, false, color);
        }
    }

    /**
     * 附魔保护光效 —— 它那张 {@code armor_bar.png} 的 12 帧光效片。
     *
     * <p>帧号算式：{@code t = guiTicks / 3 % 36}，只有 {@code t < 12} 时画，
     * {@code u = (t % 12) * 9}、{@code v = 27 + half * 9}，
     * {@code half}：{@code 0} = 整格（两半同装备）、{@code 1} = 右半、{@code 2} = 左半。</p>
     *
     * @param half  {@code 0 / 1 / 2}（见上）
     * @param color 保护系颜色（{@code 0} = 没有保护附魔，不画）
     */
    private static void drawAura(GuiGraphics guiGraphics, int x, int y, int half, int color)
    {
        if (color == 0 || half < 0)
        {
            return;
        }

        long t = StackedBarsRenderer.ticks() / AURA_TICK_DIVISOR % AURA_PERIOD;

        if (t >= AURA_FRAMES)
        {
            return;
        }

        int v = half == 0 ? V_AURA_FULL : (half == 1 ? V_AURA_RIGHT : V_AURA_LEFT);
        drawCell(guiGraphics, x, y, (int) (t % AURA_FRAMES) * ICON_SIZE, v, false,
                withAlpha(color, AURA_ALPHA));
    }

    /**
     * 荆棘片 —— 它那张 {@code armor_bar.png} 的 {@code (36,18)} / {@code (27,18)}。
     *
     * @param half {@code 0} = 整格（{@code (36,18)}）、其它 = 半格（{@code (27,18)}，{@code mirror} 决定左右）
     */
    private static void drawThorns(GuiGraphics guiGraphics, int x, int y, int half, boolean mirror, int color)
    {
        if (half == 0)
        {
            drawCell(guiGraphics, x, y, U_THORNS_FULL, V_THORNS, false, color);
        }
        else
        {
            drawCell(guiGraphics, x, y, U_THORNS_HALF, V_THORNS, mirror, color);
        }
    }

    /**
     * 盔甲纹饰 —— 本仓库里那张<b>构建期重着色</b>好的 {@code trim_材质.png}
     * （18x18 两格：{@code (0,0)} 整格、{@code (9,0)} 左半；两格取片与本类其它叠加层同一套口径）。
     *
     * @param material 材质关键字（{@link #trimMaterial}）
     * @param half     {@code true} = 只盖左/右半格
     * @param mirror   {@code true} = 右半（镜像）
     */
    private static void drawTrim(GuiGraphics guiGraphics, int x, int y, String material, boolean half, boolean mirror)
    {
        Identifier texture = TRIM_TEXTURES.get(material);

        if (texture == null)
        {
            return;
        }

        int u = half ? ICON_SIZE : 0;

        if (mirror)
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture,
                    x, y, u + ICON_SIZE, 0.0F, ICON_SIZE, ICON_SIZE, -ICON_SIZE, ICON_SIZE,
                    TRIM_TEXTURE_SIZE, TRIM_TEXTURE_SIZE, 0xFFFFFFFF);
        }
        else
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture,
                    x, y, u, 0.0F, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE,
                    TRIM_TEXTURE_SIZE, TRIM_TEXTURE_SIZE, 0xFFFFFFFF);
        }
    }

    // ------------------------------------------------------------------
    // 护甲点数（哪个点属于哪件装备）
    // ------------------------------------------------------------------

    /**
     * 把当前护甲展开成「点数列表」：每件装备按它的护甲属性值占若干个点。
     *
     * <p>遍历 {@link #ARMOR_SLOTS}，每件带护甲属性的装备贡献 {@code getArmorValue} 那么多个点
     * —— 于是「第 {@code i} 个点属于哪件装备」可以查表得到，
     * 这正是耐久描边（按装备定位）与纹饰/附魔指示需要的粒度。</p>
     *
     * <p>每件装备的点数取 {@code ItemAttributeModifiers.compute(Attributes.ARMOR, 0, slot)}
     * 的整数部分（与本工程其它读护甲值的地方读同一个组件）；
     * <b>总和</b>则以 {@code Player.getArmorValue()} 为准（见类注释最后一节的口径差异说明）。</p>
     *
     * <p>⚠️ 两者在极端情况下可能不一致：本表是按<b>物品自己的</b>护甲组件累加的，
     * 而 {@code getArmorValue()} 还把「{@code /attribute} 直接加到玩家身上的护甲」
     * 与小数形式的修正算进去。真出现这种不一致时，索引越界的那些点会解析成
     * {@code null}，那一格的指示层不画、图标本身照画 —— 不会抛异常，也不会错位。</p>
     */
    private static List<Point> armorPoints(Player player)
    {
        List<Point> points = new ArrayList<>();

        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack stack = player.getItemBySlot(slot);

            if (stack.isEmpty())
            {
                continue;
            }

            ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                    ItemAttributeModifiers.EMPTY);
            int defense = (int) modifiers.compute(
                    net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0.0, slot);

            for (int i = 0; i < defense; i++)
            {
                points.add(new Point(stack));
            }
        }

        return points;
    }

    /** @return 这件装备在 {@code armor_bar.png} 里的取片位置（认不出用 {@link #MATERIAL_DEFAULT}） */
    private static MaterialCell materialFor(Point point)
    {
        if (point == null)
        {
            return MATERIAL_DEFAULT;
        }

        MaterialCell cell = MATERIAL_CELLS.get(point.stack().getItem());
        return cell == null ? MATERIAL_DEFAULT : cell;
    }

    /**
     * 图标的 tint。
     *
     * <p>皮革那一档（{@code (117,9) / (108,9)}）是<b>灰度</b>图，靠 tint 上色 ——
     * 取 {@code DyedItemColor.getOrDefault(stack, LEATHER_COLOR)}
     * （{@code -6265536 = 0xFFA06540} = 皮革默认色）。</p>
     */
    private static int iconColor(MaterialCell cell, Point point)
    {
        if (cell.dyed() == false || point == null)
        {
            return 0xFFFFFFFF;
        }

        return 0xFF000000 | (DyedItemColor.getOrDefault(point.stack(), DyedItemColor.LEATHER_COLOR) & 0xFFFFFF);
    }

    /**
     * 一个「护甲点」—— 其形态是 {@code Pair<ItemStack, CustomArmorBar>}，
     * 本模组只需要记住它来自哪件装备（{@code CustomArmorBar} 那部分由
     * {@link #materialFor} / {@link #trimMaterial} / {@link #protectBorderColor} 现算）。
     *
     * @param stack 这件点所属的装备（原版引用）
     */
    private record Point(ItemStack stack)
    {
        /** @return 两个点是否来自同一件装备（用 {@code ==} 比引用，本类同理） */
        boolean sameItem(Point other)
        {
            return other != null && this.stack == other.stack;
        }
    }

    // ------------------------------------------------------------------
    // 耐久
    // ------------------------------------------------------------------

    /**
     * 每 tick 算一次「最坏的那件装备还剩百分之几」，换算成告警等级。
     *
     * <p>只看四个护甲槽、跳过空物品与不可损坏物品，
     * 百分比算式 {@code (1 - damage / maxDamage) * 100}。</p>
     *
     * @return {@code 0} = 没到阈值；{@code 1..4} 对应 5% / 10% / 25% / 50%
     */
    private static int worstDurabilityLevel(Player player)
    {
        int level = 0;
        int configured = warnLevel();

        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack stack = player.getItemBySlot(slot);

            if (stack.isEmpty() || stack.getMaxDamage() <= 0)
            {
                continue;
            }

            float percent = durabilityPercent(stack);
            int tier = tierFor(percent, configured);
            level = Math.max(level, tier);
        }

        return level;
    }

    /**
     * 换算「还剩百分之几」→ 告警等级。
     *
     * <p>四处比对收敛成一个「最高告警等级」：等级 &gt; 0 表示已经跌破该等级对应的阈值。</p>
     */
    private static int tierFor(float percent, int configured)
    {
        if (configured >= 4 && percent <= 50.0F)
        {
            return 4;
        }

        if (configured >= 3 && percent <= 25.0F)
        {
            return 3;
        }

        if (configured >= 2 && percent <= 10.0F)
        {
            return 2;
        }

        if (configured >= 1 && percent <= 5.0F)
        {
            return 1;
        }

        return 0;
    }

    /** @return {@code (1 - damage / maxDamage) * 100} */
    private static float durabilityPercent(ItemStack stack)
    {
        int maxDamage = stack.getMaxDamage();
        return maxDamage <= 0 ? 100.0F : (1.0F - (float) stack.getDamageValue() / (float) maxDamage) * 100.0F;
    }

    /**
     * @return 这个点所属的装备是否够条件吃「闪烁描边」
     *         （门限：可损坏、且<b>损坏比例 ≥ 92%</b>，
     *         即只剩不到 8% 耐久才闪；见 {@link #DURABILITY_FLASH_DAMAGE_RATIO}）
     */
    private static boolean isDurabilityCritical(Point point)
    {
        if (point == null)
        {
            return false;
        }

        ItemStack stack = point.stack();
        int maxDamage = stack.getMaxDamage();

        if (maxDamage <= 0)
        {
            return false;
        }

        return (float) stack.getDamageValue() / (float) maxDamage >= DURABILITY_FLASH_DAMAGE_RATIO;
    }

    /**
     * 闪烁红描边的 alpha（正常特效速度档，{@code speed = 30}）。
     *
     * <p>{@code ticks % (speed * 4)} 决定处于哪一段：前半段（≥ {@code speed * 2}）不画；
     * 之后是一次「0 → 0.65 → 0」的三角波，峰值 alpha ≈ {@code 0.65 * 255 = 166}。</p>
     */
    private static int lowDurabilityAlpha(long ticks)
    {
        long cycle = ticks % (ANIM_SPEED * 4L);

        if (cycle >= ANIM_SPEED * 2L)
        {
            return 0;
        }

        return breathe(ticks, ANIM_SPEED, 0.65F);
    }

    /**
     * 告警描边的 alpha —— 各等级的持续时间为 50%→20、25%→30、10%→40、5%→50 tick，
     * 峰值 0.85，5% 那一档速度再减半（闪得更急）。
     *
     * <p>本类的实现是：告警刚刷新（{@link #lastWarnTick}）后的那段窗口里做呼吸，
     * 窗口结束就不画（超时即视为「本轮告警结束」）。</p>
     *
     * @param tier 当前等级（1..4；0 表示没有）
     */
    private static int notifyAlpha(long ticks, int tier)
    {
        // 只有「正在告警的那一档」与本帧算出来的最坏档位一致时才呼吸
        // （告警等级只在刚刷新的窗口内有意义）。
        if (tier <= 0 || lastWarnLevel != tier)
        {
            return 0;
        }

        int duration = switch (tier)
        {
            case 4 -> 20;
            case 3 -> 30;
            case 2 -> 40;
            default -> 50;
        };

        long since = ticks - lastWarnTick;

        if (since < 0L || since > duration)
        {
            return 0;
        }

        int speed = ANIM_SPEED / 2;

        if (tier == 1)
        {
            speed /= 2;
        }

        return breathe(ticks, Math.max(1, speed), 0.85F);
    }

    /**
     * 那段「0 → peak → 0」的三角波呼吸（本类把三处同形算式抽成一个方法）。
     *
     * <pre>
     * t = ticks % speed
     * 前半周期（ticks % (speed * 2) &lt; speed）：alpha = lerp(t / (speed - 1), 0, peak)
     * 后半周期：                                  alpha = lerp(t / (speed - 1), peak, 0)
     * </pre>
     *
     * @return {@code round(alpha01 * 255)}
     */
    private static int breathe(long ticks, int speed, float peak)
    {
        int divisor = Math.max(1, speed - 1);
        float t = (float) (ticks % speed) / (float) divisor;
        float ratio = ticks % (speed * 2L) < speed ? t * peak : peak * (1.0F - t);

        return Math.round(Math.max(0.0F, Math.min(1.0F, ratio)) * 255.0F);
    }

    /** @return 告警等级对应的 RGB（0 返回 0 = 不画） */
    private static int warnRgb(int tier)
    {
        return switch (tier)
        {
            case 4 -> 0xFFFF00;   // HALF     黄
            case 3 -> 0xFFA500;   // QUARTER  橙
            case 2 -> 0xFF6400;   // LOW      深橙
            case 1 -> 0xFF0000;   // CRITICAL 红
            default -> 0;
        };
    }

    // ------------------------------------------------------------------
    // 附魔 / 荆棘 / 修补 / 纹饰
    // ------------------------------------------------------------------

    /**
     * 保护系附魔的描边色。
     *
     * <p>优先级：<b>弹射物 &gt; 爆炸 &gt; 火焰 &gt; 其它保护</b>
     * （按顺序取第一个非零的附魔）。「其它保护」
     * （普通 {@code PROTECTION}）本类给的是橙红
     * {@code (210,56,0)}，理由见类注释第 4 节。</p>
     *
     * @param point 一个护甲点（可能是 {@code null}，此时不画）
     * @return 不带 alpha 的 RGB；没有保护附魔时返回 {@code 0}
     */
    private static int protectBorderColor(Point point)
    {
        ItemStack stack = point == null ? null : point.stack();

        if (stack == null || stack.isEmpty())
        {
            return 0;
        }

        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);

        if (enchantments.isEmpty())
        {
            return 0;
        }

        if (levelOf(enchantments, Enchantments.PROJECTILE_PROTECTION) > 0)
        {
            return 0x99FFFF;
        }

        if (levelOf(enchantments, Enchantments.BLAST_PROTECTION) > 0)
        {
            return 0x7033AD;
        }

        if (levelOf(enchantments, Enchantments.FIRE_PROTECTION) > 0)
        {
            return 0xFFFF00;
        }

        if (levelOf(enchantments, Enchantments.PROTECTION) > 0)
        {
            return 0xD23800;
        }

        return 0;
    }

    /** @return 该附魔在这件装备上的等级（{@code ItemEnchantments.getLevel} 的薄封装） */
    private static int levelOf(ItemEnchantments enchantments, net.minecraft.resources.ResourceKey<Enchantment> key)
    {
        for (var entry : enchantments.entrySet())
        {
            if (entry.getKey().is(key))
            {
                return enchantments.getLevel(entry.getKey());
            }
        }

        return 0;
    }

    /**
     * 荆棘泛红的描边色。
     *
     * <p>三段：受击后前 {@code 12 / 2 = 6} tick 红 {@code (255,0,0)}、
     * 接下来 {@code 12 / 4 = 3} tick 浅红 {@code (255,60,60)}、
     * 再 3 tick 更浅 {@code (255,150,150)}，超过 12 tick 不画。</p>
     *
     * @return 带 alpha 的颜色；不在窗口内时返回 {@code 0}
     */
    private static int thornsColor(long ticks)
    {
        if (lastThorns == 0L)
        {
            return 0;
        }

        long since = ticks - lastThorns;

        if (since < 0L || since > THORNS_DURATION)
        {
            return 0;
        }

        int phase1 = THORNS_DURATION / 2;
        int phase2 = phase1 + THORNS_DURATION / 4;

        if (since < phase1)
        {
            return 0xFFFF0000;
        }

        return since < phase2 ? 0xFFFF3C3C : 0xFFFF9696;
    }

    /** @return 这件装备是否有「经验修补」 */
    private static boolean hasMending(Point point)
    {
        ItemStack stack = point == null ? null : point.stack();

        if (stack == null || stack.isEmpty())
        {
            return false;
        }

        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        return levelOf(enchantments, Enchantments.MENDING) > 0;
    }

    /** @return 身上任意一件护甲有「荆棘」 */
    private static boolean hasThorns(Player player)
    {
        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack stack = player.getItemBySlot(slot);

            if (stack.isEmpty())
            {
                continue;
            }

            ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);

            if (levelOf(enchantments, Enchantments.THORNS) > 0)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * 经验修补闪光。
     *
     * <p>三个位置各按自己的周期算「闪到第几帧」，三条周期算式：
     * （{@code fastAnimationSpeed = 30 / 2.5 = 12}）：</p>
     * <pre>
     * star1 = (t           / 12.0)        % 12  → (x+1, y+1)
     * star2 = ((t + 4)     / (12.0 * 0.8)) % 12 → (x+6, y+3)
     * star3 = ((t + 8)     / (12.0 * 0.6)) % 12 → (x+2, y+6)
     * 每个 star 只有 cycle &lt; 6 才画，frame = cycle % 3 → alpha 100 / 200 / 255
     * </pre>
     *
     * <p>闪光点画的是 5 个像素组成的小十字（用 {@code fill}）；
     * 本类把每个像素画成 2x2 的方点（同样是 {@code GuiGraphics.fill}），
     * 位置与三档 alpha 一个数都不改。</p>
     */
    private static void drawMendingSparkle(GuiGraphics guiGraphics, int x, int y, long ticks)
    {
        long since = ticks - lastMending;

        if (lastMending == 0L || since < 0L || since >= MENDING_WINDOW)
        {
            return;
        }

        double speed = (double) ANIM_SPEED / 2.5;

        int star1 = (int) ((double) ticks / speed % 12.0);

        if (star1 < 6)
        {
            drawSparkle(guiGraphics, x + 1, y + 1, star1 % 3);
        }

        int star2 = (int) ((double) (ticks + 4L) / (speed * 0.8) % 12.0);

        if (star2 < 6)
        {
            drawSparkle(guiGraphics, x + 6, y + 3, star2 % 3);
        }

        int star3 = (int) ((double) (ticks + 8L) / (speed * 0.6) % 12.0);

        if (star3 < 6)
        {
            drawSparkle(guiGraphics, x + 2, y + 6, star3 % 3);
        }
    }

    /** 一个闪光点：5 像素十字，本类每像素放大成 2x2。 */
    private static void drawSparkle(GuiGraphics guiGraphics, int x, int y, int frame)
    {
        int alpha = frame == 0 ? 100 : (frame == 1 ? 200 : 255);
        int color = alpha << 24 | 0xFFFFFF;
        int size = 2;

        // 五个 fill：中、上、下、左、右（GuiGraphics.fill 的矩形是左闭右开，故 +size）
        guiGraphics.fill(x, y, x + size, y + size, color);
        guiGraphics.fill(x, y - 1, x + size, y, color);
        guiGraphics.fill(x, y + size, x + size, y + size + 1, color);
        guiGraphics.fill(x - 1, y, x, y + size, color);
        guiGraphics.fill(x + size, y, x + size + 1, y + size, color);
    }

    /**
     * 盔甲纹饰的材质关键字（决定用哪张构建期重着色好的 {@code trim_<材质>.png}）。
     *
     * <p>其形态是按 {@code ResourceKey} 与枚举常量比对（{@code fromArmorTrimAssets}），
     * 本类改成比对 {@code ArmorTrim.material().value().description().getString()}
     * 里的小写关键字 —— 那张表是数据驱动的（{@code trim_material.minecraft.<name>}），
     * 按名字匹配不需要把 11 个 {@code ResourceKey} 常量抄一遍，
     * 而且以后加新材质也只是变成「认不出 → 不画」而不是编译不过。</p>
     *
     * @return 材质关键字（{@link #TRIM_TEXTURES} 的键之一）；没有纹饰或材质认不出时返回 {@code null}
     */
    private static String trimMaterial(Point point)
    {
        ItemStack stack = point == null ? null : point.stack();

        if (stack == null || stack.isEmpty())
        {
            return null;
        }

        ArmorTrim trim = stack.get(DataComponents.TRIM);

        if (trim == null)
        {
            return null;
        }

        String name = trim.material().value().description().getString().toLowerCase();

        for (String candidate : new String[] {
                "amethyst", "copper", "diamond", "emerald", "gold", "iron",
                "lapis", "netherite", "quartz", "redstone", "resin"
        })
        {
            if (name.contains(candidate) && TRIM_TEXTURES.containsKey(candidate))
            {
                return candidate;
            }
        }

        return null;
    }

    // ------------------------------------------------------------------
    // 绘制原语
    // ------------------------------------------------------------------

    /** @return 把不带 alpha 的 {@code rgb} 与 {@code alpha} 合成 ARGB */
    private static int withAlpha(int rgb, int alpha)
    {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }
}
