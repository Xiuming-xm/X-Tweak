package ink.xiuming.xtweak.feature;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class InjectionSelfCheck
{
    private record Probe(String featureId, String featureName, String targetClass, List<String> handlers)
    {
        Probe(String featureId, String featureName, String targetClass, String handler)
        {
            this(featureId, featureName, targetClass, List.of(handler));
        }

        Probe(String featureId, String featureName, String targetClass,
                String first, String second, String third, String fourth)
        {
            this(featureId, featureName, targetClass, List.of(first, second, third, fourth));
        }
    }

    private static final List<Probe> PROBES = List.of(
            new Probe("handTransparency", "手持物品透明",
                    "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState",
                    "xtweak$noteContext", "xtweak$alphaTints",
                    "xtweak$remapQuads", "xtweak$swapRenderType"),
            new Probe("attackCanSprint", "攻击不打断疾跑",
                    "net.minecraft.world.entity.player.Player",
                    "xtweak$keepSprintingOnAttack"),
            new Probe("fastQuit", "快速退出",
                    "net.minecraft.client.Minecraft",
                    "xtweak$fastQuit"),
            new Probe("crosshairPixelFix", "准星像素偏移修复",
                    "net.minecraft.client.gui.Gui",
                    "xtweak$centerCrosshair"),
            new Probe("boatFreeView", "船自由视角",
                    "net.minecraft.world.entity.vehicle.boat.AbstractBoat",
                    "xtweak$freeBoatView"),
            new Probe("blockEntityCulling", "方块实体剔除",
                    "net.minecraft.client.renderer.LevelRenderer",
                    "xtweak$cullBlockEntity"),
            new Probe("keybindRepeatFix", "按键重复修复",
                    "net.minecraft.client.KeyboardHandler",
                    "xtweak$skipRepeatKeybindClick"),
            new Probe("armorSeeThrough", "盔甲透视",
                    "net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer",
                    "xtweak$submitArmor"),
            new Probe("forceSprint", "疾跑无饥饿限制",
                    "net.minecraft.world.entity.player.Player",
                    "xtweak$bypassHungerLimit")
    );

    private static boolean done;

    private InjectionSelfCheck()
    {
    }

    public static void runOnce()
    {
        if (done)
        {
            return;
        }

        done = true;

        try
        {
            List<String> missing = new ArrayList<>();
            List<String> checked = new ArrayList<>();

            for (Probe probe : PROBES)
            {
                List<String> absent = missingHandlers(probe);

                if (absent == null)
                {
                    continue;
                }

                if (absent.isEmpty())
                {
                    checked.add(probe.featureName());
                    continue;
                }

                missing.add(probe.featureName() + "(" + String.join("/", absent) + ")");
                FeatureGuard.markFailed(probe.featureId(), "mixin 注入",
                        new IllegalStateException("注入点 " + String.join("、", absent)
                                + " 未生效（很可能被其它模组的 @Redirect 抢先接管，见日志里的 @Redirect conflict）"));
            }

            if (missing.isEmpty())
            {
                XtweakLog.debug("注入自检", "汇总",
                        "全部 {} 个关键注入点均已生效：{}", checked.size(), String.join("、", checked));
            }
            else
            {
                XtweakLog.warn("注入自检", "汇总",
                        "有 {} 个功能的关键注入点未生效，已在配置界面标黄并禁用：{}"
                                + "（原因通常是另一个模组抢先 @Redirect 了同一处调用；"
                                + "搜索 logs/latest.log 里的「@Redirect conflict」可确认是谁）",
                        missing.size(), String.join("、", missing));
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("注入自检", "汇总",
                    "自检过程出错，跳过（不影响游戏）：{}", XtweakLog.sanitize(String.valueOf(throwable)));
        }
    }

    private static List<String> missingHandlers(Probe probe)
    {
        Class<?> target;

        try
        {
            target = Class.forName(probe.targetClass(), false, InjectionSelfCheck.class.getClassLoader());
        }
        catch (Throwable notLoaded)
        {
            return null;
        }

        Set<String> present = new HashSet<>();

        try
        {
            for (Method method : target.getDeclaredMethods())
            {
                present.add(method.getName());
            }
        }
        catch (Throwable throwable)
        {
            return null;
        }

        List<String> absent = new ArrayList<>();

        for (String handler : probe.handlers())
        {
            String suffix = "$" + handler;

            if (present.stream().noneMatch(name -> name.endsWith(suffix)))
            {
                absent.add(handler);
            }
        }

        return absent;
    }
}
