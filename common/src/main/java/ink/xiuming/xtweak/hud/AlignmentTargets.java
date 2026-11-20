package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.List;

public final class AlignmentTargets
{
    public record Target(HudRect rect, boolean vanilla, String label)
    {
    }

    public interface Provider
    {
        List<Target> targets(int screenWidth, int screenHeight);
    }

    private static final List<Provider> PROVIDERS = new ArrayList<>();

    static
    {
        register(new VanillaHudTargets());
    }

    private AlignmentTargets()
    {
    }

    public static void register(Provider provider)
    {
        if (provider != null)
        {
            PROVIDERS.add(provider);
        }
    }

    public static List<Target> collect(HudElement exclude, int screenWidth, int screenHeight)
    {
        List<Target> targets = new ArrayList<>();

        for (HudElement element : HudElementRegistry.editable())
        {
            if (element == exclude)
            {
                continue;
            }

            HudSize size = element.measure(net.minecraft.client.Minecraft.getInstance());

            if (size.isEmpty())
            {
                continue;
            }

            HudRect rect = element.getLayout().resolve(size, screenWidth, screenHeight);
            targets.add(new Target(rect, false, element.getId()));
        }

        for (Provider provider : PROVIDERS)
        {
            try
            {
                targets.addAll(provider.targets(screenWidth, screenHeight));
            }
            catch (Throwable ignored)
            {
            }
        }

        return targets;
    }
}
