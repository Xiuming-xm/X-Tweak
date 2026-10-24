package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * 原版 HUD 的<b>只读参考框</b>。
 *
 * <p>这些矩形只是「吸附目标」：不渲染成真正的原版控件、不写配置、不参与
 * {@link HudElementRegistry}。因此整个文件是可以随时删掉的 ——
 * 删掉本类，再删 {@link AlignmentTargets} 静态块里的那一行
 * {@code register(new VanillaHudTargets())} 即可，可编辑元素完全不受影响。</p>
 *
 * <p>坐标是 <b>GUI 像素</b>（已经过 GUI Scale 换算），和 {@code GuiGraphics.guiWidth()} /
 * {@code guiHeight()} 同一套。数值按 1.21.11 原版布局估算，留了几像素余量，
 * 目的是「让面板贴上去看起来顺眼」，不是逐像素复刻原版。</p>
 */
public final class VanillaHudTargets implements AlignmentTargets.Provider
{
    @Override
    public List<AlignmentTargets.Target> targets(int screenWidth, int screenHeight)
    {
        List<AlignmentTargets.Target> list = new ArrayList<>();

        // 快捷栏：182×22，底部居中
        double hotbarX = (screenWidth - 182) / 2.0;
        double hotbarY = screenHeight - 22;
        list.add(new AlignmentTargets.Target(new HudRect(hotbarX, hotbarY, 182, 22), true, "hotbar"));

        // 经验条：182×5，紧贴快捷栏上方
        list.add(new AlignmentTargets.Target(new HudRect(hotbarX, hotbarY - 7, 182, 5), true, "experience"));

        // 聊天栏：左下角，约 320×36
        double chatWidth = Math.min(320, Math.max(120, screenWidth - 8));
        list.add(new AlignmentTargets.Target(
                new HudRect(2, screenHeight - 44, chatWidth, 36), true, "chat"));

        // Boss 条：顶部居中，182×5
        list.add(new AlignmentTargets.Target(
                new HudRect((screenWidth - 182) / 2.0, 12, 182, 5), true, "bossbar"));

        // 准星：15×15 居中
        list.add(new AlignmentTargets.Target(
                new HudRect(screenWidth / 2.0 - 7.5, screenHeight / 2.0 - 7.5, 15, 15), true, "crosshair"));

        // 状态效果：右上角第一列（24×24）
        list.add(new AlignmentTargets.Target(
                new HudRect(screenWidth - 26, 2, 24, 24), true, "effects"));

        return list;
    }
}
