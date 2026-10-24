package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.gui.hud.HudEditScreen;
import ink.xiuming.xtweak.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 「实体数量显示」的 <b>HUD 绘制入口</b>。
 *
 * <p>面板内容与尺寸在 {@link EntityCountHudElement}，位置和缩放在
 * {@code PersonalConfig.EntityCount.HUD_LAYOUT}，本类只做三件事：
 * 检查功能总开关、在编辑界面打开时让位、把绘制转交给 {@link HudRenderer}。</p>
 *
 * <p>总开关直接看配置项本身（{@code XTweakConfigs.Features.ENTITY_COUNT_DISPLAY}），
 * 所以热键切换后下一帧就生效，不需要额外的状态同步。</p>
 */
public final class EntityCountHudRenderer
{
    private EntityCountHudRenderer()
    {
    }

    /**
     * 画面板。由 {@code EntityCountHudMixin} 在 {@code Gui.render} 的 TAIL 调用。
     */
    public static void render(GuiGraphics graphics)
    {
        if (graphics == null)
        {
            return;
        }

        if (EntityCountHudElement.INSTANCE.isVisible() == false)
        {
            return;
        }

        if (HudEditScreen.isEditing(EntityCountHudElement.ID))
        {
            return;
        }

        FeatureGuard.run(EntityCountTracker.FEATURE_ID, "绘制实体数量 HUD",
                () -> HudRenderer.render(graphics, EntityCountHudElement.INSTANCE));
    }
}
