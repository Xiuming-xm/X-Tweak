package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>展示框渲染优化</b>（性能）。
 *
 * <h2>为什么要做</h2>
 *
 * <p>原版每个展示框每帧都要在 {@code ItemFrameRenderer.extractRenderState} 里做两件重活：
 * 物品模型解析（{@code ItemModelResolver.updateForNonLiving}）和地图内容抽取
 * （{@code MapRenderer.extractRenderState}）。地图墙是典型的「几百个展示框 × 每帧重建地图纹理」，
 * 在 CPU 侧非常贵；而它们的画面内容绝大多数时候根本不变。</p>
 *
 * <h2>本实现做了什么</h2>
 *
 * <ul>
 *   <li><b>地图内容</b>（{@code itemFrameRenderMode = mapsOnly / allItems}）：
 *       跳过地图抽取与提交。展示框本体照常画，只是里面看不到地图 —— 这是省 CPU 的大头。</li>
 *   <li><b>所有物品</b>（{@code allItems}）：连物品模型解析也跳过，展示框变成空框。</li>
 *   <li><b>火焰动画</b>（{@code itemFrameHideFire}）：展示框着火时的火焰覆盖层不画，
 *       与 MiniHUD 的「关闭字幕」同类，属于纯表现层裁剪。</li>
 * </ul>
 *
 * <p>三种行为由子设置里的「模式」控制：{@code keepVisible} 只看火焰裁剪，
 * {@code mapsOnly}（默认）只隐藏地图，{@code allItems} 隐藏所有物品。
 * 总开关关闭时所有判断都返回 false，渲染路径与原版逐字一致。</p>
 */
public final class ItemFrameOptimization
{
    private ItemFrameOptimization()
    {
    }

    /** 总开关（{@code itemFrameOptimization}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ITEM_FRAME_OPTIMIZATION.getBooleanValue();
    }

    /** 是否跳过地图内容的抽取与提交（{@code mapsOnly} / {@code allItems}）。 */
    public static boolean hidesMapItems()
    {
        return isEnabled() && mode() != ConfigEnums.ItemFrameRenderMode.KEEP_VISIBLE;
    }

    /** 是否跳过普通物品的模型解析（仅 {@code allItems}）。 */
    public static boolean hidesAllItems()
    {
        return isEnabled() && mode() == ConfigEnums.ItemFrameRenderMode.ALL_ITEMS;
    }

    /** 是否跳过展示框的火焰覆盖层。 */
    public static boolean hidesFireAnimation()
    {
        return isEnabled() && PersonalConfig.ItemFrameOptimization.HIDE_FIRE.getBooleanValue();
    }

    /**
     * 这个地图渲染状态是不是「纹理 id 为空」（= 抽取被跳过了，没有可绘制内容）。
     *
     * <h2>为什么会需要这个判据（2026-10-20 崩溃修复）</h2>
     *
     * <p>我们跳过 {@code MapRenderer.extractRenderState} 时，
     * {@code MapRenderState.texture}（地图纹理 id，{@code Identifier} 且可空）<b>保持 null</b>。
     * {@code MapRenderer.draw} 第一件事就拿它去 {@code RenderLayers.text(...)}，
     * 而 {@code gpu_booster} 会对 null 做 {@code hashOf} ⇒ {@code NullPointerException} ⇒ 崩游戏。</p>
     *
     * <p>崩溃栈里真正的调用方是 <b>moreculling</b>：
     * {@code ItemFrameEntityRenderer.handler$...$moreculling$optimizedRender → MapRenderer.draw}，
     * 它绕过了我们在 {@code submit} 上的守卫 —— 所以必须在 {@code MapRenderer} 本体上加守卫
     * （见 {@code MapRendererGuardMixin}）。</p>
     *
     * <p><b>刻意不判断 {@link #isEnabled()}</b>：纹理为空就说明状态不可绘制，
     * 这与功能开关无关。功能关掉时抽取一定会填好纹理，这条判据自然永远为 false。</p>
     */
    public static boolean stateTextureMissing(net.minecraft.client.renderer.state.MapRenderState state)
    {
        if (state == null)
        {
            return true;
        }

        try
        {
            return state.texture == null;
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 字段读不到（映射变更）：保守起见放行，让原版自己处理。
            return false;
        }
    }

    private static ConfigEnums.ItemFrameRenderMode mode()
    {
        Object value = PersonalConfig.ItemFrameOptimization.MODE.getOptionListValue();

        return value instanceof ConfigEnums.ItemFrameRenderMode mode
                ? mode
                : ConfigEnums.ItemFrameRenderMode.KEEP_VISIBLE;
    }
}
