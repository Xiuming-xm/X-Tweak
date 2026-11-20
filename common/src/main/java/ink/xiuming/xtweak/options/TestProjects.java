package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class TestProjects
{
    public static final String COLOR_PREFIX = "\u00a79";

    public static final ImmutableList<String> IDS = ImmutableList.of(
            "forceCrit",
            "disableConnectionTimeout",
            "disablePacketKick",
            "forceJoinServer",
            "disableNetworkProtocolError",
            "skipLoadingScreen",
            "fastQuit",
            "lanServux",
            "stackDeobfuscator",
            // 移动
            "creativeNoBlockCollision",
            "shallowSwimming",
            // 轻自动化
            "elytraDurability",
            "containerFill",
            // 显示
            "bookshelfPreview",
            // 性能（内置实验功能）
            "itemInstancing",
            "asyncParticles"
    );

    private static volatile Map<IConfigBase, String> owners;

    private TestProjects()
    {
    }

    public static boolean isShown()
    {
        return XTweakConfigs.Features.SHOW_TEST_PROJECTS.getBooleanValue();
    }

    public static boolean isTestProject(IConfigBase config)
    {
        String owner = ownerOf(config);
        return owner != null && IDS.contains(owner);
    }

    public static boolean isVisible(IConfigBase config)
    {
        return isTestProject(config) == false || isShown();
    }

    public static String labelPrefix(IConfigBase config)
    {
        return isTestProject(config) && isShown() ? COLOR_PREFIX : "";
    }

    public static boolean isActive(IConfigBase config)
    {
        return isTestProject(config) == false || isShown();
    }

    private static String ownerOf(IConfigBase config)
    {
        if (config == null)
        {
            return null;
        }

        Map<IConfigBase, String> map = owners;

        if (map == null)
        {
            map = buildOwners();
        }

        String owner = map.get(config);
        return owner != null ? owner : config.getName();
    }

    private static Map<IConfigBase, String> buildOwners()
    {
        Map<IConfigBase, String> map = owners;

        if (map != null)
        {
            return map;
        }

        synchronized (TestProjects.class)
        {
            if (owners != null)
            {
                return owners;
            }

            Map<IConfigBase, String> built = new IdentityHashMap<>();

            try
            {
                for (IConfigBase config : XTweakConfigs.Features.OPTIONS)
                {
                    if (config == null)
                    {
                        continue;
                    }

                    String id = config.getName();
                    built.put(config, id);
                    collectSubOwners(built, config, id);
                }
            }
            catch (Throwable throwable)
            {
                XtweakLog.error("测试项目", "建立功能归属表",
                        "读取功能列表失败，测试项目的显隐与蓝色标记可能不完整", throwable);
            }

            owners = built;
            return built;
        }
    }

    private static void collectSubOwners(Map<IConfigBase, String> out, IConfigBase config, String owner)
    {
        if (config instanceof IConfigWithSettings group)
        {
            for (IConfigBase sub : group.getSubSettings())
            {
                if (sub == null)
                {
                    continue;
                }

                out.put(sub, owner);
                collectSubOwners(out, sub, owner);
            }
        }
    }
}
