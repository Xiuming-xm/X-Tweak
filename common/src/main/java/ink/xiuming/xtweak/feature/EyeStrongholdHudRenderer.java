package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 末影之眼定位要塞的 <b>HUD 绘制入口</b>（需求 #18 的「可选渲染一个指示」）。
 *
 * <p>真正的面板内容 / 尺寸在 {@link EyeStrongholdHudElement}，位置和缩放在
 * {@link PersonalConfig.EyeStrongholdFinder#HUD_LAYOUT}，本类只做两件事：
 * 检查总开关、把绘制转交给 {@link HudRenderer}。</p>
 *
 * <p>编辑界面打开时（{@link HudEditScreen#isEditing(String)}）本类主动让位，
 * 由编辑界面统一画预览，避免同一帧出现两层面板。</p>
 */
public final class EyeStrongholdHudRenderer
{
    private EyeStrongholdHudRenderer()
    {
    }

    /**
     * 画面板。由 {@code EyeStrongholdHudMixin} 在 {@code Gui.render} 的 TAIL 调用。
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

        if (HudEditScreen.isEditing(EyeStrongholdHudElement.ID))
        {
            return;
        }

        FeatureGuard.run(EyeStrongholdTracker.FEATURE_ID, "绘制要塞定位 HUD",
                () -> HudRenderer.render(graphics, EyeStrongholdHudElement.INSTANCE));
    }
}
