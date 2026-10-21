package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * 更精细的显示生命值 —— 把「最后一颗心」按实际剩余比例裁切显示。
 *
 * <h2>1. 结论来源与本工程的做法</h2>
 *
 * <p>本节结论来自对一份 1.21.11 客户端构建包的 {@code javap} 核对。元信息：</p>
 * <pre>
 * 元数据: id=&lt;第三方构建&gt;  version=1.1.1-1.21.11  environment=client
 *                  entrypoint client = &lt;客户端入口点&gt;
 *                  accessWidener = accesswidener
 *                  mixins = [mixins.json, fabric 侧 mixins.json]
 *                  depends = fabricloader &gt;=0.16.9, minecraft &gt;1.21.8 &lt;26.1, java &gt;=21, fabric-api
 *                  jars = [META-INF/jars/core-3.8.1.jar, META-INF/jars/toml-3.8.1.jar]
 * </pre>
 *
 * <p>其形态是 Architectury 双端工程，真正干活的只有 5 个类：</p>
 * <ul>
 *   <li>{@code mixing/GuiMixin}（{@code GuiMixin.java:18-126}）——
 *       用 MixinExtras 的 {@code @WrapOperation} 包住
 *       {@code Gui.renderHearts} 里 4 处 {@code Gui.renderHeart} 调用中的第 1/2/3 处
 *       （ordinal 1=吸收、2=闪烁、3=普通），在调用前把「这一次要显示的血量」写进
 *       {@code 图案管理器里的生命值字段}，并<b>强制 {@code half=false}</b>
 *       （{@code GuiMixin.java:55,83,111}：{@code original.call(..., false)}）。</li>
 *   <li>{@code mixing/GuiGraphicsMixin}（{@code GuiGraphicsMixin.java:14-28}）——
 *       {@code @ModifyArg} 挂在 {@code GuiGraphics.method_70847}（= {@code submitBlit}）上，
 *       把「正好在 {@code 图案管理器里的生命值字段 != -1} 时提交的那一个 blit 渲染状态」
 *       换成自定义的 {@code HeartMaskRenderState}，然后立刻把 health 重置回 -1。
 *       因为 {@code submitBlit} 全 GUI 只有这一处入口，所以<b>一次 pass 只会影响一颗心</b>。</li>
 *   
 *   <li>{@code mixing/GuiRendererMixin} —— 为了塞自定义 uniform 而注入 {@code GuiRenderer}
 *       的三个私有方法（{@code method_71289}/{@code method_70886}/{@code method_71287}），
 *       这部分纯粹是「自定义 shader」的配套代价。</li>
 * </ul>
 *
 * <h2>2. X-Tweak 的等价实现（为什么不是逐行翻译）</h2>
 *
 * <p>「任意像素图案」那条路要付出自定义 RenderPipeline + 着色器 + AccessWidener
 * + 4 处 MixinExtras 注元的代价；X-Tweak 的 common 子项目<b>没有 MixinExtras</b>，
 * 而这个功能真正想要的只是「最后一颗心按比例显示」，所以这里换了注入点与裁切手段：</p>
 *
 *
 * <h2>3. 裁切宽度怎么算（用贴图实测数据，不靠猜）</h2>
 *
 * <p>直接把原版心形贴图从 1.21.11 客户端 jar 里取出来逐列看 alpha
 * （产物存在 ，脚本结论如下）：</p>
 * <pre>
 * half.png           9x9  非透明列 = .####....   （内容占 x=1..4）
 * full.png           9x9  非透明列 = .#######.   （内容占 x=1..7）
 * hardcore_half.png  9x9  非透明列 = .####....
 * absorbing_half.png 9x9  非透明列 = .####....
 * container.png      9x9  非透明列 = #########   （空心底座是整张都有内容）
 * </pre>
 *
 * <p>由此得到两条硬事实，本类的换算全部建立在它们之上：</p>
 * <ol>
 *   <li>心形内容的水平范围是 <b>x = 1..7，共 7 个像素</b>（{@link #HEART_CONTENT_LEFT}
 *       / {@link #HEART_CONTENT_WIDTH}）；左右各留 1 个透明像素。</li>
 *   <li>原版 {@code half} 贴图 = 内容列 1..4（左半），并且它是<b>按 9×9 一对一</b>
 *       画进目标的（{@code blitSprite(..., x, y, 9, 9)} + Stretch 缩放），
 *       所以「把目标裁到第 w 列」与「把贴图内容裁到第 w 列」是同一件事 ——
 *       <b>不需要因为贴图是 half 就额外乘 2</b>（这点如果搞错，血量会显示成两倍多）。</li>
 * </ol>
 *
 * <p>于是可见比例 {@code f} 对应的裁切宽度就是
 * {@code w = 1 + round(7 * f)}，校验几个关键点与原版对应：</p>
 * <pre>
 * f = 0.50（7.0 点血，奇数值 → 原版画 half 贴图）→ w = 1 + round(3.5) = 5 → 不裁，
 *        看到的正是 half 贴图本身（内容列 1..4）           ← 与原版逐像素一致
 * f = 0.65（7.3 点血，原版画整颗）              → w = 1 + round(4.55) = 6 → 内容列 1..5
 * f = 0.25（6.5 点血）                          → w = 1 + round(1.75) = 3 → 内容列 1..2
 * f → 0（血快没了）                             → w = 1 → 只剩透明列 = 视觉上整颗不画（留空心底座）
 * </pre>
 * <p>因为 f=0.5 恰好落在「原版切 half / 整颗」的临界点上，且两种贴图都按同一把尺子裁，
 * 所以半颗心附近的过渡是连续的，不会出现跳变。</p>
 *
 * <h2>4. 为什么不在 {@code Gui.renderHeart} 上注入（踩坑记录）</h2>
 *
 * <p>{@code javap -p} 的输出是：</p>
 * <pre>
 * private void renderHeart(net.minecraft.client.gui.GuiGraphics,
 *                          net.minecraft.client.gui.Gui$HeartType, int, int, boolean, boolean, boolean);
 * </pre>
 * <p>{@code Gui$HeartType} 在 javap 里写作 {@code final class ... Gui$HeartType}
 * —— <b>包级私有</b>（没有 {@code public} 修饰符），
 * 所以 {@code ink.xiuming.xtweak.mixin} 包里根本无法在方法签名上写出这个类型，
 * 更拿不到 {@code HeartType.CONTAINER} 去跳过空心底座。
 * 而绕开这个限制的办法是用 {@code @WrapOperation}，
 * 由 MixinExtras 生成 {@code Operation} 收尾参数，签名不匹配也能拿到实参 —— 但本工程没有 MixinExtras。</p>
 *
 * <p>换到 {@code GuiGraphics.blitSprite} 上注入就完全没有这个限制：
 * 该重载的 5 个参数类型（{@code RenderPipeline}/{@code Identifier}/4×int）全是 public，
 * 而「这是不是空心底座」可以由贴图 id 直接判断 —— 心形贴图只有 6 组，
 * id 在 {@code Gui$HeartType} 的 {@code <clinit>} 里写死
 * （{@code javap -c net.minecraft.client.gui.Gui$HeartType}：
 * {@code hud/heart/container}、{@code hud/heart/full}、{@code hud/heart/half}、
 * {@code hud/heart/poisoned_*}、{@code hud/heart/withered_*}、
 * {@code hud/heart/absorbing_*}、{@code hud/heart/frozen_*} 以及它们的
 * {@code _blinking}/{@code hardcore_} 变体），资源包只能换贴图内容、改不了这个 id。</p>
 *
 * <h2>5. 纯客户端</h2>
 *
 * <p>只读客户端玩家自己的 {@code getHealth()/getAbsorptionAmount()}，
 * 只影响 HUD 的绘制调用，不发包、不写实体、不改服务端任何逻辑。</p>
 */
public final class PreciseHeartRenderer
{
    /** 一颗心贴图/目标的边长（{@code Gui.renderHeart} 里写死的 9）。 */
    public static final int HEART_SIZE = 9;

    /** 同一行内两颗心的水平间距（{@code Gui.renderHearts} 里写死的 {@code u * 8}）。 */
    public static final int HEART_SEPARATION = 8;

    /** 心形内容的起始列（实测：{@code full.png} 的第 0 列全透明）。 */
    public static final int HEART_CONTENT_LEFT = 1;

    /** 心形内容的列数（实测：{@code full.png} 的非透明列是 1..7）。 */
    public static final int HEART_CONTENT_WIDTH = 7;

    /** 每行最多 10 颗心（{@code Gui.renderHearts} 里的 {@code s % 10} / {@code s / 10}）。 */
    private static final int HEARTS_PER_ROW = 10;

    /**
     * y 方向允许的误差（像素）。
     *
     * <p>{@code Gui.renderHearts} 会在这两种情况下把心往上挪，导致实际 y 与公式差 1~2 像素：
     * {@code if (m + o <= 4) w += this.random.nextInt(2);}（少量血量时的随机抖动）
     * 与 {@code if (s < p && s == l) w -= 2;}（生命恢复效果的上下跳动）。
     * 行距最小是 3 像素（{@code Math.max(10 - (rows - 2), 3)}），所以容差取 2 不会串行。</p>
     */
    private static final int Y_TOLERANCE = 2;

    /**
     * 浮点噪声保护：血量对 2 取余小于这个值就当作「整颗」。
     *
     * <p>玩家血量是 float，{@code 8.0000001} 这种值会让「剩余比例」算出 5e-8，
     * 裁切宽度算出来只有 1 像素（纯透明列）—— 那会把一颗本该满的心整颗抹掉。
     * 0.05 点血只有 1/40 颗心，在 7 像素粒度下本来就看不见，
     * 直接当作 0（= 不裁切，画整颗）最稳。</p>
     */
    private static final float FRACTION_EPSILON = 0.05F;

    /** 只打一次启动日志，避免每帧刷屏。 */
    private static boolean logged = false;

    // ---- 一次 renderHearts 期间的运行期状态（渲染线程单线程访问） ----

    /** 当前是否处在 {@code Gui.renderHearts} 的绘制窗口内。 */
    private static boolean active = false;
    /** 血量那一颗「部分心」是否有效（剩余比例恰好为 0 时无效）。 */
    private static boolean healthTargetValid = false;
    private static int healthTargetX = -1;
    private static int healthTargetY = -1;
    private static float healthTargetFraction = 0.0F;
    /** 吸收（金黄）那一颗「部分心」是否有效。 */
    private static boolean absorptionTargetValid = false;
    private static int absorptionTargetX = -1;
    private static int absorptionTargetY = -1;
    private static float absorptionTargetFraction = 0.0F;

    private PreciseHeartRenderer()
    {
    }

    /** @return 配置开关是否打开（默认 false，纯客户端热键开关） */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.PARTIAL_HEARTS.getBooleanValue();
    }

    /** @return 当前是否在 {@code Gui.renderHearts} 内部（只有此时才允许裁切） */
    public static boolean isActive()
    {
        return active;
    }

    /**
     * 把「一颗心里还剩多少」换算成可见比例。
     *
     * <p>{@code health % 2} 是「最后一颗心里剩余的点数」（一颗心 2 点），
     * 除以 2 就是该心的可见比例：7.0 → 0.5、7.3 → 0.65、6.5 → 0.25、8.0 → 0。</p>
     *
     * @param health 血量（点）
     * @return 0.0 ~ 1.0；返回 0 表示这颗心要么是满的、要么不该单独处理
     */
    public static float fractionOf(float health)
    {
        if (health <= 0.0F)
        {
            return 0.0F;
        }

        float rest = health % 2.0F;

        if (rest < FRACTION_EPSILON || rest >= 2.0F - FRACTION_EPSILON)
        {
            return 0.0F;
        }

        return rest / 2.0F;
    }

    /** @return 心序号 {@code index} 在同一行里的 x 坐标（对应 {@code i + u * 8}） */
    public static int heartX(int leftX, int index)
    {
        return leftX + (index % HEARTS_PER_ROW) * HEART_SEPARATION;
    }

    /** @return 心序号 {@code index} 所在的 y 坐标（对应 {@code j - t * k}） */
    public static int heartY(int baseY, int rowSpacing, int index)
    {
        return baseY - (index / HEARTS_PER_ROW) * rowSpacing;
    }

    /**
     * {@code Gui.renderHearts} 开始时登记这一次要处理的「部分心」。
     *
     * <p>参数与官方映射 jar 里
     * {@code Gui.renderHearts(GuiGraphics, Player, int, int, int, int, float, int, int, int, boolean)}
     * 的实参逐字对应（javap 实测）：</p>
     * <pre>
     * 3: int i  = leftX        左起第一颗心的 x（renderPlayerHealth 里的 k）
     * 4: int j  = baseY        血量条基线 y（n）
     * 5: int k  = rowSpacing   多行时的行距（q = max(10 - (rows - 2), 3)）
     * 7: float f = maxHealth   max(MAX_HEALTH 属性, max(displayHealth, ceil(health)))
     * </pre>
     * <p>心序号簿记：血量心占 {@code p = ceil(maxHealth / 2)} 个槽位，
     * 吸收心从 {@code p} 开始往后排（{@code renderHearts} 里 {@code bl3 = s >= p}
     * 就是「这颗是吸收心」）。</p>
     */
    public static void beginPass(Player player, int leftX, int baseY, int rowSpacing, float maxHealth)
    {
        healthTargetValid = false;
        absorptionTargetValid = false;

        if (isEnabled() == false)
        {
            active = false;
            return;
        }

        active = true;

        if (logged == false)
        {
            logged = true;
            XtweakLog.debug("更精细的显示生命值", "首次生效",
                    "最后一颗心按实际比例裁切（纯客户端，只改 HUD 绘制；本会话只打这一条）");
        }

        int heartSlots = (int) Math.ceil(maxHealth / 2.0);

        float health = player.getHealth();
        float healthFraction = fractionOf(health);

        if (healthFraction > 0.0F)
        {
            int index = (int) (health / 2.0F);

            if (index >= 0 && index < heartSlots)
            {
                healthTargetValid = true;
                healthTargetX = heartX(leftX, index);
                healthTargetY = heartY(baseY, rowSpacing, index);
                healthTargetFraction = healthFraction;
            }
        }

        if (PersonalConfig.PreciseHeartBar.ABSORPTION.getBooleanValue())
        {
            float absorption = player.getAbsorptionAmount();
            float absorptionFraction = fractionOf(absorption);

            if (absorptionFraction > 0.0F)
            {
                int index = heartSlots + (int) (absorption / 2.0F);

                absorptionTargetValid = true;
                absorptionTargetX = heartX(leftX, index);
                absorptionTargetY = heartY(baseY, rowSpacing, index);
                absorptionTargetFraction = absorptionFraction;
            }
        }
    }

    /** {@code Gui.renderHearts} 结束时（含提前 return）清掉状态，避免影响后续 HUD。 */
    public static void endPass()
    {
        active = false;
        healthTargetValid = false;
        absorptionTargetValid = false;
    }

    /**
     * 判断「这一次 {@code GuiGraphics.blitSprite} 要不要裁切、裁到多宽」。
     *
     * @param sprite 这一次要画的贴图 id
     * @param x      目标 x（GUI 像素）
     * @param y      目标 y（GUI 像素）
     * @return {@code -1} = 不裁切（照原样整张画）；{@code 0} = 整颗心都不画；
     *         {@code 1..7} = 只画目标区域第 0 列起这么多像素（其中第 0 列是透明边）
     */
    public static int clipWidthFor(Identifier sprite, int x, int y)
    {
        if (active == false)
        {
            return -1;
        }

        if (healthTargetValid && matchesTarget(healthTargetX, healthTargetY, x, y))
        {
            return clipWidth(sprite, healthTargetFraction);
        }

        if (absorptionTargetValid && matchesTarget(absorptionTargetX, absorptionTargetY, x, y))
        {
            return clipWidth(sprite, absorptionTargetFraction);
        }

        return -1;
    }

    private static boolean matchesTarget(int targetX, int targetY, int x, int y)
    {
        return x == targetX && Math.abs(y - targetY) <= Y_TOLERANCE;
    }

    /**
     * 把「可见比例」换算成裁切宽度（目标像素，从 x 起算）。
     *
     * <p>换算公式的来历见类注释第 3 节：内容占第 1~7 列，所以
     * {@code w = 1 + round(7 * f)}；{@code f = 0.5} 时 {@code w = 5}，
     * 恰好等于原版 half 贴图的内容范围（不裁切），保证半颗心处与原版逐像素一致。</p>
     *
     * <ul>
     *   <li>{@code hud/heart/container*} 是空心底座 —— 一定要保持整颗完整，
     *       否则缺失的那部分会连「空心轮廓」一起消失。</li>
     *   <li>半颗心贴图<b>不需要</b>特殊处理：它和整颗贴图共用同一套目标坐标，
     *       裁到第 w 列的含义完全相同。</li>
     * </ul>
     */
    private static int clipWidth(Identifier sprite, float fraction)
    {
        String path = sprite.getPath();

        if (path.startsWith("hud/heart/") == false || path.contains("container"))
        {
            return -1;
        }

        if (fraction <= 0.0F)
        {
            return -1;
        }

        int pixels = HEART_CONTENT_LEFT + Math.round(HEART_CONTENT_WIDTH * fraction);

        // 内容已经完整露出 —— 等同于「不裁切」
        if (pixels >= HEART_CONTENT_LEFT + HEART_CONTENT_WIDTH)
        {
            return -1;
        }

        // 剩余量极少时的最小可见宽度（子设置）：0 = 允许只留透明列（= 视觉上不画）
        int minimum = PersonalConfig.PreciseHeartBar.MIN_PIXELS.getIntegerValue();

        if (minimum > 0 && HEART_CONTENT_LEFT + minimum > pixels)
        {
            pixels = HEART_CONTENT_LEFT + minimum;
        }

        if (pixels >= HEART_CONTENT_LEFT + HEART_CONTENT_WIDTH)
        {
            return -1;
        }

        return Math.max(0, pixels);
    }
}
