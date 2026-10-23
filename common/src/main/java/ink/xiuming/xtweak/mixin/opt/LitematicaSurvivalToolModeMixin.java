package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import fi.dy.masa.litematica.tool.ToolMode;
import fi.dy.masa.litematica.util.EntityUtils;
import ink.xiuming.xtweak.feature.litematica.SurvivalToolModes;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.world.entity.player.Player;

/**
 * <b>生存全投影功能</b>（软依赖，只装 Litematica 时才应用）。
 *
 * <h2>靶子（javap -p -c，Litematica 0.26.16）</h2>
 *
 * <pre>
 * public fi.dy.masa.litematica.tool.ToolMode cycle(net.minecraft.class_1657, boolean)
 *   5: invokestatic  EntityUtils.isCreativeMode(Player)  → isCreative
 *  81: getfield      creativeOnly:Z                      ← 本模式的「仅创造可用」标记
 *  84: ifne 90                                            ← 非创造 且 creativeOnly ⇒ 跳过
 * </pre>
 *
 * <h2>两道保险（2026-10-23 加强）</h2>
 *
 * <p>第一版只改了 {@code creativeOnly} 的读取，实机反馈「无效」。为排除「某一处没生效」，
 * 现在<b>同时</b>把 {@code cycle} 里「当前是不是创造模式」的那次判定也改成 true：</p>
 *
 * <ol>
 *   <li>{@code EntityUtils.isCreativeMode(player)} 的返回值 → 开关打开时 {@code true}；</li>
 *   <li>{@code creativeOnly} 字段的读取 → 开关打开时 {@code false}。</li>
 * </ol>
 *
 * <p>两处都是 {@code @ModifyExpressionValue}（MixinExtras，本工程 {@code LitematicaAsyncLoadMixin}
 * 已在用）：<b>拿得到原值</b>，所以「关掉开关 = 逐字回原版」是天然成立的；
 * 任意一处没匹配上，另一处仍然能让 6 个 creatveOnly 模式在生存里通过。</p>
 *
 * <h2>为什么 {@code target} 能写死</h2>
 *
 * <p>都是 Litematica 自己的类/字段名，不含 Minecraft 映射名 ⇒ {@code remap = false} 下这段字符串
 * 在开发环境与生产环境完全一致。派生类名 {@code Player} 由我们自己的 remap 过程处理。</p>
 *
 * <h2>诊断</h2>
 *
 * <p>开关打开后，<b>第一次真的把一个 creativeOnly 模式放行</b>时打一条 INFO
 * （只打一次，不刷屏）：日志里出现它就说明注入确实生效了。如果开关开着却没有这条日志，
 * 说明 {@code cycle} 根本没被调用（可能是别的切换入口），或者本 mixin 没被应用。</p>
 */
@Mixin(value = ToolMode.class, remap = false)
public abstract class LitematicaSurvivalToolModeMixin
{
    /** 诊断日志只打一次。 */
    @Unique
    private static boolean xtweak$loggedActive;

    /**
     * 把「当前玩家是不是创造模式」改成 true（开关打开时）。
     *
     * <p>这一处的描述符必须与目标调用逐字对齐：{@code (Lnet/minecraft/class_1657;)Z}。</p>
     */
    @ModifyExpressionValue(
            method = "cycle",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/litematica/util/EntityUtils;isCreativeMode(Lnet/minecraft/class_1657;)Z",
                    remap = false),
            require = 0)
    private static boolean xtweak$pretendCreative(boolean original)
    {
        if (SurvivalToolModes.isEnabled() == false)
        {
            return original;
        }

        xtweak$noteActive();

        return true;
    }

    /**
     * 把「这个模式是否仅创造可用」的读取结果改掉。
     *
     * @param original Litematica 自己算出来的 {@code creativeOnly}
     * @return 开关打开时 {@code false}（生存也允许切到），否则原值
     */
    @ModifyExpressionValue(
            method = "cycle",
            at = @At(
                    value = "FIELD",
                    target = "Lfi/dy/masa/litematica/tool/ToolMode;creativeOnly:Z",
                    remap = false),
            require = 0)
    private static boolean xtweak$allowAllToolModes(boolean original)
    {
        if (SurvivalToolModes.isEnabled() == false || original == false)
        {
            return original;
        }

        xtweak$noteActive();

        return false;
    }

    /** 第一次真的放行 creativeOnly 模式时打一条，用来确认「注入确实在工作」。 */
    @Unique
    private static void xtweak$noteActive()
    {
        if (xtweak$loggedActive)
        {
            return;
        }

        xtweak$loggedActive = true;
        XtweakLog.info("生存全投影", "生效",
                "开关已打开：生存模式下 tool mode 的创造限制已放开（{}）",
                EntityUtils.class.getSimpleName());
    }
}
