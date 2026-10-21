package ink.xiuming.xtweak.feature;

import java.util.EnumMap;
import java.util.Map;

import ink.xiuming.xtweak.config.PersonalConfig;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/**
 * 血量心贴图的选型表 —— 原版 {@code Gui$HeartType} 的公开替代品。
 *
 * <h2>为什么需要这个类（踩坑记录）</h2>
 *
 * <p>{@code Gui$HeartType} 看起来是 public 嵌套枚举，实际<b>不是</b>。
 * {@code javap -p} 的第一行原文是：</p>
 * <pre>
 *
 *   final class net.minecraft.client.gui.Gui$HeartType extends java.lang.Enum&lt;...&gt;
 * </pre>
 * <p>注意<b>没有 {@code public}</b> —— 它只是 {@code Gui} 的<b>私有嵌套类</b>，
 * 真正 {@code public} 的是它内部的常量字段（{@code public static final Gui$HeartType NORMAL}）。
 * 于是 {@code net.minecraft.client.gui.Gui} 包外的代码<b>写不出 {@code Gui.HeartType} 这个类型名</b>，
 * javac 会直接报：</p>
 * <pre>
 * Renderer.java:680: 错误: HeartType 在 Gui 中是 private 访问控制
 * </pre>
 *
 * <p>堆叠血量条 正是因为这件事才带了一个 accesswidener
 *
 * {@code accessible field net/minecraft/client/gui/Gui$HeartType ...}）。
 * 本工程 common 子项目没有 accesswidener，也不能改 {@code 元数据}
 * （超出本次可改动范围），所以换一条<b>纯客户端资源 id 的路</b>：
 * {@code GuiGraphics.blitSprite} 收的是 {@code Identifier}，
 * 而心形贴图的 id 在 {@code Gui$HeartType.<clinit>} 里是写死的字符串 ——
 * 直接按同样的规则拼出来即可，不需要那个私有类型。</p>
 *
 * <h2>拼名规则（逐字对照 {@code Gui$HeartType.getSprite(ZZZ)} 的字节码）</h2>
 *
 * <p>javap {@code -p -c 'net.minecraft.client.gui.Gui$HeartType'}
 * （{@code Gui_HeartType.txt:80-117}）的完整分支是：</p>
 * <pre>
 * getSprite(boolean hardcore, boolean half, boolean blinking):
 *   if (!hardcore) {
 *       if (half)  return blinking ? halfBlinking : half;
 *       else       return blinking ? fullBlinking : full;
 *   } else {
 *       if (half)  return blinking ? hardcoreHalfBlinking : hardcoreHalf;
 *       else       return blinking ? hardcoreFullBlinking : hardcoreFull;
 *   }
 * </pre>
 * <p>而 {@code <clinit>} 里 6 个枚举常量各自的四个 id 也在同一份 javap 里逐条列出
 * （{@code Gui_HeartType.txt:7-307}），例如 NORMAL 是
 * {@code hud/heart/full} / {@code hud/heart/full_blinking} /
 * {@code hud/heart/half} / {@code hud/heart/half_blinking} /
 * {@code hud/heart/hardcore_full} / {@code hud/heart/hardcore_full_blinking} /
 * {@code hud/heart/hardcore_half} / {@code hud/heart/hardcore_half_blinking}
 * （硬核系是在基础名字前面插入 {@code hardcore_}，不是另起一套命名）。</p>
 *
 * <p>{@code CONTAINER} 是个例外，它只有 4 个 id 且命名不同
 * （{@code hud/heart/container}、{@code container_blinking}、
 * {@code container_hardcore}、{@code container_hardcore_blinking}），
 * 而且 {@code Gui.renderHearts} 调它时 {@code half} 恒为 false
 * （javap {@code Gui.txt:138-152}：{@code renderHeart(CONTAINER, x, y, hardcore, blinking, false)}），
 * 所以本类单独处理它。</p>
 *
 * <h2>选型语义（与原版 {@code forPlayer} 一致）</h2>
 *
 * <p>{@code Gui$HeartType.forPlayer(Player)} 的优先级在 javap
 * {@code Gui_HeartType.txt:121-152} 里写得清清楚楚，<b>中毒先于凋零</b>：</p>
 * <pre>
 * if (player.hasEffect(MobEffects.POISON))      return POISIONED;
 * if (player.hasEffect(MobEffects.WITHER))      return WITHERED;
 * if (player.isFullyFrozen())                   return FROZEN;
 *                                               return NORMAL;
 * </pre>
 * <p>这一点与原版 javap 的字节码顺序严格一致
 * （{@code getstatic MobEffects.POISON} 在偏移 1，
 * {@code getstatic MobEffects.WITHER} 在偏移 18）。
 * 注意常见的 {@code 血量条渲染器-227} 把两者写反了 ——
 * 本实现<b>跟原版</b>，不跟那个笔误。</p>
 */
public final class HeartSprites
{
    /** 原版 {@code Gui$HeartType} 的 6 个枚举常量名（含那个拼错的 {@code POISIONED}）。 */
    public enum Kind
    {
        CONTAINER,
        NORMAL,
        /** 原版名字就是 {@code POISIONED}（拼错了），这里沿用以免对不上。 */
        POISIONED,
        WITHERED,
        ABSORBING,
        FROZEN
    }

    /** 每个 {@code Kind} 对应的 8 个（CONTAINER 用 4 个）贴图 id 缓存。 */
    private static final Map<Kind, Identifier[]> SPRITES = new EnumMap<>(Kind.class);

    static
    {
        SPRITES.put(Kind.CONTAINER, new Identifier[] {
                id("hud/heart/container"),
                id("hud/heart/container_blinking"),
                id("hud/heart/container_hardcore"),
                id("hud/heart/container_hardcore_blinking")
        });
        SPRITES.put(Kind.NORMAL, normal("full", "half"));
        SPRITES.put(Kind.POISIONED, normal("poisoned_full", "poisoned_half"));
        SPRITES.put(Kind.WITHERED, normal("withered_full", "withered_half"));
        SPRITES.put(Kind.ABSORBING, normal("absorbing_full", "absorbing_half"));
        SPRITES.put(Kind.FROZEN, normal("frozen_full", "frozen_half"));
    }

    private HeartSprites()
    {
    }

    /**
     * 按原版 {@code Gui$HeartType.getSprite(hardcore, half, blinking)} 的规则取贴图 id。
     *
     * @param kind     心形种类（见 {@link Kind}）
     * @param hardcore 是否硬核世界
     * @param half     是否半颗心
     * @param blinking 是否处于受伤闪烁窗口
     * @return 可以直接交给 {@code GuiGraphics.blitSprite} 的贴图 id
     */
    public static Identifier get(Kind kind, boolean hardcore, boolean half, boolean blinking)
    {
        Identifier[] sprites = SPRITES.get(kind);

        if (kind == Kind.CONTAINER)
        {
            // CONTAINER 只有 hardcore × blinking 四种组合（half 恒为 false）
            return sprites[(hardcore ? 2 : 0) + (blinking ? 1 : 0)];
        }

        // 其余五种：hardcore(2) × half(2) × blinking(2)
        return sprites[(hardcore ? 4 : 0) + (half ? 2 : 0) + (blinking ? 1 : 0)];
    }

    /**
     * 重现原版 {@code Gui$HeartType.forPlayer(Player)} 的优先级
     * （javap {@code Gui_HeartType.txt:121-152}：<b>中毒 &gt; 凋零 &gt; 冰冻 &gt; 普通</b>）。
     *
     * @param player 相机玩家
     * @param absorbing 是否要吸收（金黄）心那一套 —— 吸收心只有
     *                  {@code ABSORBING} / {@code WITHERED} 两种，
     *                  对应原版 {@code Gui.renderHearts} 里
     *                  {@code bl3 ? (heartType == WITHERED ? WITHERED : ABSORBING) : heartType}
     *                  （javap {@code Gui.txt:210-237}）
     */
    public static Kind forPlayer(Player player, boolean absorbing)
    {
        boolean withered = player.hasEffect(MobEffects.WITHER);

        if (absorbing)
        {
            return withered ? Kind.WITHERED : Kind.ABSORBING;
        }

        if (player.hasEffect(MobEffects.POISON))
        {
            return Kind.POISIONED;
        }

        if (withered)
        {
            return Kind.WITHERED;
        }

        if (player.isFullyFrozen())
        {
            return Kind.FROZEN;
        }

        return Kind.NORMAL;
    }

    /**
     * 造出「普通 / 中毒 / 凋零 / 吸收 / 冰冻」这一族的 8 个 id。
     *
     * <p>命名规律由 {@code Gui$HeartType.<clinit>} 的字符串常量池给出：
     * 基础名字是 {@code <前缀>_full} / {@code <前缀>_half}，闪烁版在后面加 {@code _blinking}，
     * 硬核版在<b>整个基础名字前面</b>加 {@code hardcore_} ——
     * 例如 {@code hud/heart/poisoned_hardcore_full_blinking}。</p>
     */
    private static Identifier[] normal(String fullName, String halfName)
    {
        Identifier full = id("hud/heart/" + fullName);
        Identifier fullBlinking = id("hud/heart/" + fullName + "_blinking");
        Identifier half = id("hud/heart/" + halfName);
        Identifier halfBlinking = id("hud/heart/" + halfName + "_blinking");
        Identifier hardcoreFull = id("hud/heart/hardcore_" + fullName);
        Identifier hardcoreFullBlinking = id("hud/heart/hardcore_" + fullName + "_blinking");
        Identifier hardcoreHalf = id("hud/heart/hardcore_" + halfName);
        Identifier hardcoreHalfBlinking = id("hud/heart/hardcore_" + halfName + "_blinking");

        return new Identifier[] {
                full, fullBlinking, half, halfBlinking,
                hardcoreFull, hardcoreFullBlinking, hardcoreHalf, hardcoreHalfBlinking
        };
    }

    private static Identifier id(String path)
    {
        return Identifier.withDefaultNamespace(path);
    }
}
