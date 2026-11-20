package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import ink.xiuming.xtweak.hud.HudAnchor;
import ink.xiuming.xtweak.hud.HudElement;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.hud.HudSize;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class PerformanceHudElement implements HudElement
{
    public static final String ID = "performanceHud";

    public static final PerformanceHudElement INSTANCE = new PerformanceHudElement();

    private static final int PADDING = 3;
    private static final int LINE_HEIGHT = 10;
    private static final int BACKGROUND = 0x90000000;
    private static final int TEXT_COLOR = 0xFFE6E6E6;
    private static final int TITLE_COLOR = 0xFF9ACFE8;

    /** 行内容缓存：measure()/render() 每帧各调一次 lines()，但内容只有 FPS/统计/配置会变。 */
    private static final long CACHE_NANOS = 100_000_000L;
    private static long cachedAtNanos;
    private static long cachedRevision = Long.MIN_VALUE;
    private static List<String> cachedLines = List.of();
    private static int cachedWidth = -1;

    private PerformanceHudElement()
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
        return "xtweak.config.name.performanceHud";
    }

    @Override
    public HudLayout getLayout()
    {
        return PersonalConfig.PerformanceHud.HUD_LAYOUT.getLayout();
    }

    @Override
    public void setLayout(HudLayout layout)
    {
        PersonalConfig.PerformanceHud.HUD_LAYOUT.setLayout(layout);
    }

    @Override
    public HudLayout createDefaultLayout()
    {
        return new HudLayout(HudAnchor.TOP_LEFT, 0.01D, 0.01D, 1.0D);
    }

    private static List<String> lines()
    {
        long revision = ConfigLiveUpdate.revision();
        long now = System.nanoTime();

        if (revision == cachedRevision && now - cachedAtNanos < CACHE_NANOS)
        {
            return cachedLines;
        }

        List<String> fresh = buildLines();
        cachedLines = fresh;
        cachedRevision = revision;
        cachedAtNanos = now;
        cachedWidth = -1;

        return fresh;
    }

    private static List<String> buildLines()
    {
        final List<String> lines = new ArrayList<>();

        if (PersonalConfig.PerformanceHud.SHOW_FPS.getBooleanValue())
        {
            lines.add(Component.translatable("xtweak.hud.performance.fps",
                    PerformanceStats.fps(),
                    String.format("%.1f", PerformanceStats.averageFrameMillis()),
                    String.format("%.1f", PerformanceStats.p95FrameMillis())).getString());
        }

        if (PersonalConfig.PerformanceHud.SHOW_ENTITIES.getBooleanValue())
        {
            lines.add(Component.translatable("xtweak.hud.performance.entities",
                    PerformanceStats.entityCount(), PerformanceStats.itemCount()).getString());
        }

        if (PersonalConfig.PerformanceHud.SHOW_PARTICLES.getBooleanValue())
        {
            lines.add(Component.translatable("xtweak.hud.performance.particles",
                    PerformanceStats.particleCount()).getString());
        }

        if (PersonalConfig.PerformanceHud.SHOW_PACKETS.getBooleanValue())
        {
            lines.add(Component.translatable("xtweak.hud.performance.packets",
                    String.format("%.0f", PerformanceStats.packetsInPerSecond()),
                    String.format("%.0f", PerformanceStats.packetsOutPerSecond())).getString());
        }

        if (PersonalConfig.PerformanceHud.SHOW_ITEM_INSTANCING.getBooleanValue())
        {
            lines.add(Component.translatable("xtweak.hud.performance.itemInstancing",
                    PerformanceStats.iteminstancingInstances(), PerformanceStats.iteminstancingDraws()).getString());
        }

        return lines;
    }

    @Override
    public HudSize measure(Minecraft minecraft)
    {
        final List<String> lines = lines();

        if (lines.isEmpty())
        {
            return HudSize.EMPTY;
        }

        int width = cachedWidth;

        if (width < 0)
        {
            width = 0;

            for (final String line : lines)
            {
                width = Math.max(width, minecraft.font.width(line));
            }

            cachedWidth = width;
        }

        return new HudSize(PADDING * 2 + width,
                PADDING * 2 + LINE_HEIGHT + lines.size() * LINE_HEIGHT);
    }

    @Override
    public void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing)
    {
        final List<String> lines = lines();
        final String title = Component.translatable("xtweak.hud.performance.title").getString();

        if (lines.isEmpty() && editing == false)
        {
            return;
        }

        graphics.fill(0, 0, width, height, BACKGROUND);
        graphics.drawString(minecraft.font, title, PADDING, PADDING, TITLE_COLOR, true);

        int y = PADDING + LINE_HEIGHT;

        for (final String line : lines)
        {
            graphics.drawString(minecraft.font, line, PADDING, y, TEXT_COLOR, true);
            y += LINE_HEIGHT;
        }
    }

    @Override
    public boolean isVisible()
    {
        return XTweakConfigs.Features.PERFORMANCE_HUD.getBooleanValue();
    }
}
