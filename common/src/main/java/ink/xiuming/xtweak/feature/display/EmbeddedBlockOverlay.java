package ink.xiuming.xtweak.feature.display;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>禁用埋入方块覆盖层</b>（显示类）。
 *
 * <h2>原版是什么行为</h2>
 *
 * <p>当你整个人被埋在方块里（视点落在方块内部）时，原版会在整个屏幕上铺一层
 * 当前方块的贴图，把视野糊住。实现位置是
 * {@code net.minecraft.client.renderer.ScreenEffectRenderer}（intermediary {@code class_4603}）：</p>
 *
 * <pre>
 * method_23067 = renderScreenEffect(boolean, float, SubmitNodeCollector)
 *   48: invokestatic  method_24225(Player) → BlockState     ← getViewBlockingState：我埋在什么方块里
 *   62..70: getBlockRenderer().getBlockModelShaper().getParticleIcon(state) → 贴图
 *   79: invokestatic  method_23068(Sprite, PoseStack, MultiBufferSource)  ← renderTex：铺满屏幕
 *   89..121: 水（method_23069 = renderWater）
 *  131..159: 火（method_23070 = renderFire）
 * </pre>
 *
 * <p><b>关键事实</b>（javap 实测）：{@code renderTex}（{@code method_23068}）在整个类里
 * <b>只有偏移 79 这一处调用</b>，而且它是 {@code private static} —— 别的类调不到。
 * 也就是说：<b>取消这一个方法 = 只去掉「埋入方块的覆盖层」</b>，水、火、物品激活动画
 * 全都不受影响。</p>
 *
 * <h2>为什么关掉覆盖层就能看见外面</h2>
 *
 * <p>方块的内侧面本来就不渲染（背面剔除），挡住视线的<b>只有这层全屏贴图</b>。
 * 去掉它之后，你就直接看到方块外面的世界 —— 也就是玩家说的「透视方块」。</p>
 *
 * <p><b>副作用</b>：细雪（powder snow）如果也走 {@code getViewBlockingState} 这条分支，
 * 它的覆盖层会一起消失。这是本功能的字面含义（「被埋在方块里」），已在此声明。</p>
 *
 * <p><b>默认关</b>；关闭时注入点第一行就返回，原版逐字不变。</p>
 */
public final class EmbeddedBlockOverlay
{
    private EmbeddedBlockOverlay()
    {
    }

    /** 开关是否打开（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.EMBEDDED_BLOCK_OVERLAY.getBooleanValue();
    }
}
