package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.PreciseHeartRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

/**
 * 更精细的显示生命值（一）：在 {@code Gui.renderHearts} 的首尾登记「这次要处理哪一颗部分心」。
 *
 * <p>真正的裁切动作在 {@link PreciseHeartGraphicsMixin} 里做（挂在 {@code GuiGraphics.blitSprite} 上），
 * 本 mixin 只负责把「血量条这一次的位置与剩余比例」算出来 ——
 * 因为 x/y 坐标公式依赖 {@code renderHearts} 的入参（左起 x、基线 y、行距、最大血量），
 * 这些只有在本方法里才拿得到。</p>
 *
 * <h2>字节码依据（官方映射 jar，javap -p -c）</h2>
 *
 * <pre>
 *
 *   private void renderHearts(net.minecraft.client.gui.GuiGraphics, net.minecraft.world.entity.player.Player,
 *                             int, int, int, int, float, int, int, int, boolean);
 * </pre>
 *
 * <p>用 javap 核对原版 {@code Gui} 后的关键片段
 * ：</p>
 * <pre>
 * 837: private void renderHearts(GuiGraphics guiGraphics, Player player, int i, int j, int k, int l,
 *                              float f, int m, int n, int o, boolean bl) {
 * 839:    boolean bl2 = player.level().getLevelData().isHardcore();
 * 840:    int p = Mth.ceil((double)f / 2.0);          // ← 血量心槽位数（吸收心的起点）
 * 841:    int q = Mth.ceil((double)o / 2.0);
 * 842:    int r = p * 2;
 * 844:    for (int s = p + q - 1; s &gt;= 0; s--) {       // ← 从最后一颗往前遍历
 * 845:       int t = s / 10;
 * 846:       int u = s % 10;
 * 847:       int v = i + u * 8;                       // ← x 公式
 * 848:       int w = j - t * k;                       // ← y 公式
 * 849:       if (m + o &lt;= 4) { w += this.random.nextInt(2); }        // ← ±0~1 抖动
 * 853:       if (s &lt; p &amp;&amp; s == l) { w -= 2; }                        // ← 生命恢复跳动 -2
 * 857:       this.renderHeart(guiGraphics, HeartType.CONTAINER, v, w, bl2, bl, false);
 * 858:       int x = s * 2;
 * 859:       boolean bl3 = s &gt;= p;                    // ← 这颗是吸收心
 * 860:       if (bl3) { ... this.renderHeart(..., ABSORBING/WITHERED, v, w, bl2, false, bl4); }
 * 868:       if (bl &amp;&amp; x &lt; n) { ... this.renderHeart(guiGraphics, heartType, v, w, bl2, true, bl5); }
 * 873:       if (x &lt; m) { boolean bl5 = x + 1 == m; this.renderHeart(guiGraphics, heartType, v, w, bl2, false, bl5); }
 * 877:    }
 * 878: }
 * 880: private void renderHeart(GuiGraphics guiGraphics, HeartType heartType, int i, int j,
 *                           boolean bl, boolean bl2, boolean bl3) {
 * 881:    guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, heartType.getSprite(bl, bl3, bl2), i, j, 9, 9);
 * 882: }
 * </pre>
 *
 * <p>注意 {@code 844} 行的循环是 <b>{@code s} 从大到小</b>、且 {@code 873} 行的正常心只在
 * {@code 2s &lt; m}（{@code m = ceil(health)}）时才画 ——
 * 所以「第一颗被画的正常心」就是最后一颗部分心。
 * 本实现<b>不</b>依赖这个顺序技巧（那样把序号绑死在一次遍历顺序上），
 * 而是直接把序号算出来：</p>
 * <pre>
 * 部分心序号 = floor(health / 2)          （剩余比例 = (health % 2) / 2 &gt; 0 时）
 * 吸收部分心序号 = ceil(maxHealth / 2) + floor(absorption / 2)
 * </pre>
 * <p>推导：设 {@code health = 2k + r (0 &lt; r &lt; 2)}，则最后一颗被画的心满足
 * {@code 2s &lt; ceil(health)}，两种情形（{@code r ≤ 1} 与 {@code r &gt; 1}）都解得 {@code s = k}，
 * 即 {@code floor(health/2)}；吸收心在 {@code renderHearts} 里的纵坐标是
 * {@code y = 2s - 2p}，其覆盖的吸收点数是 {@code [y, y+2)}，所以要显示
 * {@code 2k + r} 点吸收值就是第 {@code p + k} 颗（吸收心不参与
 * {@code 867} 行的 {@code x &lt; m} 判断以外的任何血量逻辑）。</p>
 *
 * <h2>目标类类型核对（血泪教训）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-...jar&gt; net.minecraft.client.gui.Gui
 *   → public class net.minecraft.client.gui.Gui { ... }
 * </pre>
 * <p>{@code Gui} 是 <b>class（不是 interface）</b>，所以本 mixin 写成
 * {@code public abstract class} 是正确的；如果目标是接口，这里必须写成 interface，
 * 否则启动时会 {@code InvalidMixinException: @Mixin target type mismatch}。</p>
 */
@Mixin(Gui.class)
public abstract class PreciseHeartGuiMixin
{
    /**
     * {@code renderHearts} 入口：登记本次血量条的「部分心」坐标与比例。
     *
     * <p>{@code renderHearts} 是 <b>private</b> 方法（javap: {@code private void renderHearts(...)}），
     * Mixin 对 private 方法注入没有额外限制。参数顺序与官方映射一致，
     * 因此这里老老实实把 11 个参数全列出来（Mixin 只允许省掉<b>末尾</b>的参数，
     * 全列最稳，也顺带让签名成为一份「实参含义」的文档）。</p>
     *
     * <p>配置关闭时 {@link PreciseHeartRenderer#beginPass} 内部会立刻把 active 置回 false，
     * 后续所有裁切判断全部短路，等于原版。</p>
     */
    @Inject(method = "renderHearts(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V", at = @At("HEAD"))
    private void xtweak$preciseHeartsBegin(GuiGraphics guiGraphics, Player player, int leftX, int baseY,
            int rowSpacing, int regenerationIndex, float maxHealth, int ceilHealth, int displayHealth,
            int absorptionCeil, boolean blinking, CallbackInfo ci)
    {
        PreciseHeartRenderer.beginPass(player, leftX, baseY, rowSpacing, maxHealth);
    }

    /**
     * {@code renderHearts} 出口：清掉状态。
     *
     * <p>用 {@code @At("RETURN")} 而不是把状态留到下一帧，是为了保证「裁切窗口」严格等于
     * 这次血量条绘制 —— 血量条画完之后紧接着还有坐骑血量 / 饥饿 / 氧气泡，
     * 万一坐标撞上也不会被误裁。</p>
     */
    @Inject(method = "renderHearts(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V", at = @At("RETURN"))
    private void xtweak$preciseHeartsEnd(GuiGraphics guiGraphics, Player player, int leftX, int baseY,
            int rowSpacing, int regenerationIndex, float maxHealth, int ceilHealth, int displayHealth,
            int absorptionCeil, boolean blinking, CallbackInfo ci)
    {
        PreciseHeartRenderer.endPass();
    }
}
