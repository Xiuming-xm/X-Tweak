package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.List;

public final class VanillaHudTargets implements AlignmentTargets.Provider
{
    @Override
    public List<AlignmentTargets.Target> targets(int screenWidth, int screenHeight)
    {
        List<AlignmentTargets.Target> list = new ArrayList<>();

        double hotbarX = (screenWidth - 182) / 2.0;
        double hotbarY = screenHeight - 22;
        list.add(new AlignmentTargets.Target(new HudRect(hotbarX, hotbarY, 182, 22), true, "hotbar"));

        list.add(new AlignmentTargets.Target(new HudRect(hotbarX, hotbarY - 7, 182, 5), true, "experience"));

        double chatWidth = Math.min(320, Math.max(120, screenWidth - 8));
        list.add(new AlignmentTargets.Target(
                new HudRect(2, screenHeight - 44, chatWidth, 36), true, "chat"));

        list.add(new AlignmentTargets.Target(
                new HudRect((screenWidth - 182) / 2.0, 12, 182, 5), true, "bossbar"));

        list.add(new AlignmentTargets.Target(
                new HudRect(screenWidth / 2.0 - 7.5, screenHeight / 2.0 - 7.5, 15, 15), true, "crosshair"));

        list.add(new AlignmentTargets.Target(
                new HudRect(screenWidth - 26, 2, 24, 24), true, "effects"));

        return list;
    }
}
