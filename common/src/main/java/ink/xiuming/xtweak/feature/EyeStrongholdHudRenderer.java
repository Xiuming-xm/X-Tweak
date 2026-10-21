package ink.xiuming.xtweak.feature;

import java.util.List;

import ink.xiuming.xtweak.config.PersonalConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 末影之眼定位要塞的 <b>HUD 面板</b>（需求 #18 的「可选渲染一个指示」）。
 *
 * <h2>为什么是 HUD 面板而不是世界里的 3D 线条</h2>
 * <p>1.21.11 的世界空间调试渲染已经迁到 <b>gizmo</b> 一套
 * （{@code DebugRenderer.emitGizmos(Frustum, double, double, double, float)}，
 * javap 实测）—— 那需要在渲染线程持有 gizmo 收集器、还要处理
 * {@code collectPerTickGizmos} 的时机，属于「要改渲染管线」的量级。
 * 本工程的历史包袱是<b>崩过 5 次</b>，所以这里刻意选一条零风险的等价路线：
 * 一个屏幕固定位置的文字面板，把三种模式的坐标、误差半径、以及
 * <b>相互校验的偏差</b>直接写在屏幕上 —— 信息量比一条 3D 射线更大
 * （射线只能看方向，面板能同时看三个解和它们之间的偏差）。</p>
 *
 * <p>面板位置与开关见 {@link PersonalConfig.EyeStrongholdFinder#HUD}
 * 与 {@link PersonalConfig.EyeStrongholdFinder#HUD_X} / {@code HUD_Y}。</p>
 *
 * <p>纯绘制，<b>不碰任何游戏状态</b>；总开关关闭或还没有任何解算结果时
 * {@link EyeStrongholdTracker#hudLines()} 返回空列表，本类一行都不画。</p>
 */
public final class EyeStrongholdHudRenderer
{
    /** 面板内边距（像素）。 */
    private static final int PADDING = 3;

    /** 行高（像素）—— 与原版字体行高一致，紧凑一行一条。 */
    private static final int LINE_HEIGHT = 10;

    private EyeStrongholdHudRenderer()
    {
    }

    /**
     * 画面板。由 {@code EyeStrongholdHudMixin} 在 {@code Gui.render} 的 TAIL 调用。
     *
     * @param graphics 原版 {@code GuiGraphics}（javap 实测 {@code Gui.render(GuiGraphics, DeltaTracker)}）
     */
    public static void render(GuiGraphics graphics)
    {
        if (graphics == null)
        {
            return;
        }

        if (PersonalConfig.EyeStrongholdFinder.HUD.getBooleanValue() == false)
        {
            return;
        }

        FeatureGuard.run(EyeStrongholdTracker.FEATURE_ID, "绘制要塞定位 HUD",
                () -> renderInternal(graphics));
    }

    private static void renderInternal(GuiGraphics graphics)
    {
        List<EyeStrongholdTracker.HudLine> lines = EyeStrongholdTracker.hudLines();

        if (lines.isEmpty())
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        int width = 0;

        for (EyeStrongholdTracker.HudLine line : lines)
        {
            width = Math.max(width, minecraft.font.width(line.text()));
        }

        int panelWidth = width + PADDING * 2;
        int panelHeight = lines.size() * LINE_HEIGHT + PADDING * 2;

        // HUD_X / HUD_Y 是相对屏幕左上角的像素坐标，越界时自动夹回屏幕内
        int x = (int) Math.max(0, Math.min(PersonalConfig.EyeStrongholdFinder.HUD_X.getIntegerValue(),
                Math.max(0, screenWidth - panelWidth)));
        int y = (int) Math.max(0, Math.min(PersonalConfig.EyeStrongholdFinder.HUD_Y.getIntegerValue(),
                Math.max(0, screenHeight - panelHeight)));

        // 半透明底板：0xA0000000 = 黑色 62.5% 不透明，保证任何背景下都能读
        graphics.fill(x, y, x + panelWidth, y + panelHeight, 0xA0000000);

        int textY = y + PADDING;

        for (EyeStrongholdTracker.HudLine line : lines)
        {
            graphics.drawString(minecraft.font, line.text(), x + PADDING, textY, line.color(), true);
            textY += LINE_HEIGHT;
        }
    }
}
