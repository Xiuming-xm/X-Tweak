package ink.xiuming.xtweak.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 一个可以被布局系统摆放 / 缩放的 HUD 元素。
 *
 * <h2>坐标系约定</h2>
 * <p>{@link #render} 收到的是<b>元素本地坐标</b>：原点固定为 {@code (0, 0)}，
 * 宽高就是 {@link #measure} 返回的未缩放尺寸。外层 {@link HudRenderer} 已经
 * 把 pose 平移到元素左上角并按 {@code scale} 缩放过，所以元素自己<b>不需要</b>
 * 关心位置、锚点、缩放，按 (0,0) 画就行。</p>
 *
 * <p>这样同一份绘制代码被「游戏内 HUD」和「编辑界面预览」共用，不会出现
 * 编辑时看到的位置和实际 HUD 不一致的问题。</p>
 */
public interface HudElement
{
    /** 稳定 id（存配置 / 注册表用，不随语言变）。 */
    String getId();

    /** 显示名的语言键，例如 {@code xtweak.config.name.eyeStrongholdHud}。 */
    String getNameKey();

    /** 当前生效的布局。 */
    HudLayout getLayout();

    /** 写回布局。 */
    void setLayout(HudLayout layout);

    /** 重置时用的默认布局。 */
    HudLayout createDefaultLayout();

    /**
     * 测量未缩放的内容尺寸。
     *
     * <p>没有数据时也要返回一个「占位尺寸」，否则编辑界面里元素会缩成 0×0，
     * 既看不见也点不中。</p>
     */
    HudSize measure(Minecraft minecraft);

    /**
     * 在本地坐标（左上角 0,0）画内容。
     *
     * @param width   未缩放宽度，等于 {@link #measure} 的宽度
     * @param height  未缩放高度
     * @param editing 是否处于编辑界面（没有数据时画占位提示）
     */
    void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing);

    /** 功能总开关是否打开。关掉时游戏内不画，但编辑界面仍然可以预览。 */
    default boolean isVisible()
    {
        return true;
    }

    /** 编辑界面里是否允许拖动。 */
    default boolean isEditable()
    {
        return true;
    }
}
