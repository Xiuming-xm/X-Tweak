package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * 编辑界面的「对齐目标」收集器。
 *
 * <p>目标分两类：</p>
 * <ol>
 *   <li><b>可编辑的 HUD 元素</b> —— 直接从 {@link HudElementRegistry} 取，自动包含；</li>
 *   <li><b>只读参考框</b> —— 由 {@link Provider} 提供，例如原版快捷栏、聊天栏。
 *       这类提供者是<b>可插拔</b>的：删掉 {@link VanillaHudTargets} 和下面那行注册，
 *       可编辑元素一行都不用改。</li>
 * </ol>
 */
public final class AlignmentTargets
{
    /** 一个只读参考矩形。 */
    public record Target(HudRect rect, boolean vanilla, String label)
    {
    }

    /** 参考框提供者。 */
    public interface Provider
    {
        List<Target> targets(int screenWidth, int screenHeight);
    }

    private static final List<Provider> PROVIDERS = new ArrayList<>();

    static
    {
        // 原版 HUD 参考框 —— 不参与渲染、不存配置，删掉这一行即可整体移除。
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

    /**
     * 收集当前所有对齐目标（不含正在拖动的元素自己）。
     */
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
                // 参考框只是辅助，出问题不能影响编辑本身
            }
        }

        return targets;
    }
}
