package ink.xiuming.xtweak.feature;

import java.util.List;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.hud.HudElement;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.hud.HudSize;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class EyeStrongholdHudElement implements HudElement
{
    public static final String ID = "eyeStronghold";

    public static final EyeStrongholdHudElement INSTANCE = new EyeStrongholdHudElement();

    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 10;

    private EyeStrongholdHudElement()
    {
    }

    @Override
    public String getId()
    {
        return ID;
    }

    @Override
    public String getNameKey()
    {
        return "xtweak.config.name.eyeStrongholdHud";
    }

    @Override
    public HudLayout getLayout()
    {
        return PersonalConfig.EyeStrongholdFinder.HUD_LAYOUT.getLayout();
    }

    @Override
    public void setLayout(HudLayout layout)
    {
        PersonalConfig.EyeStrongholdFinder.HUD_LAYOUT.setLayout(layout);
    }

    @Override
    public HudLayout createDefaultLayout()
    {
        return HudLayout.defaultTopLeft();
    }

    @Override
    public HudSize measure(Minecraft minecraft)
    {
        List<EyeStrongholdTracker.HudLine> lines = linesForMeasure();

        int width = 0;

        for (EyeStrongholdTracker.HudLine line : lines)
        {
            width = Math.max(width, minecraft.font.width(line.text()));
        }

        return new HudSize(width + PADDING * 2.0, lines.size() * LINE_HEIGHT + PADDING * 2.0);
    }

    @Override
    public void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing)
    {
        List<EyeStrongholdTracker.HudLine> lines = EyeStrongholdTracker.hudLines();

        if (lines.isEmpty())
        {
            if (editing == false)
            {
                return;
            }

            lines = placeholderLines();
        }

        graphics.fill(0, 0, width, height, 0xA0000000);

        int textY = PADDING;

        for (EyeStrongholdTracker.HudLine line : lines)
        {
            graphics.drawString(minecraft.font, line.text(), PADDING, textY, line.color(), true);
            textY += LINE_HEIGHT;
        }
    }

    @Override
    public boolean isVisible()
    {
        return PersonalConfig.EyeStrongholdFinder.HUD.getBooleanValue();
    }

    private static List<EyeStrongholdTracker.HudLine> linesForMeasure()
    {
        List<EyeStrongholdTracker.HudLine> lines = EyeStrongholdTracker.hudLines();
        return lines.isEmpty() ? placeholderLines() : lines;
    }

    private static List<EyeStrongholdTracker.HudLine> placeholderLines()
    {
        return List.of(
                new EyeStrongholdTracker.HudLine(
                        Component.translatable("xtweak.hud.eyeStronghold.placeholder").getString(),
                        0xFFFFFFFF),
                new EyeStrongholdTracker.HudLine(
                        Component.translatable("xtweak.hud.eyeStronghold.placeholderHint").getString(),
                        0xFFB0B0B0));
    }
}
