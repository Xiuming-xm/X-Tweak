package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/**
 * 前置模组检测。
 *
 * <p>X-Tweak 里有几个功能是「实现别人的模组」而不是「依赖别人的模组」—— 例如
 * 模组列表记忆需要 ModMenu 的类才能生效。这类功能<b>绝不能写成强依赖</b>
 * （没装就崩），正确做法是：检测不到前置时把配置项<b>标红并禁止开启</b>。</p>
 *
 * <p>检测走 Fabric Loader 的 {@code isModLoaded()}；整套调用用 try/catch 兜底，
 * 万一以后跑在非 Fabric 环境也不会因为找不到类而崩。</p>
 */
public final class ModRequirements
{
    private ModRequirements()
    {
    }

    public static boolean isLoaded(String modId)
    {
        try
        {
            return FabricLoader.getInstance().isModLoaded(modId);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static boolean areAllLoaded(String... modIds)
    {
        if (modIds == null)
        {
            return true;
        }

        for (String modId : modIds)
        {
            if (isLoaded(modId) == false)
            {
                return false;
            }
        }

        return true;
    }

    /** 取模组显示名（取不到就退回 mod id），用于提示文案 */
    public static String getDisplayName(String modId)
    {
        try
        {
            return FabricLoader.getInstance().getModContainer(modId)
                    .map(ModContainer::getMetadata)
                    .map(metadata -> metadata.getName())
                    .orElse(modId);
        }
        catch (Throwable ignored)
        {
            return modId;
        }
    }

    /** @return 缺失模组的显示名列表（都装了则返回空列表） */
    public static List<String> getMissingMods(String... modIds)
    {
        List<String> missing = new ArrayList<>();

        if (modIds != null)
        {
            for (String modId : modIds)
            {
                if (isLoaded(modId) == false)
                {
                    missing.add(getDisplayName(modId));
                }
            }
        }

        return missing;
    }

    public static String joinMissing(String... modIds)
    {
        return String.join("、", getMissingMods(modIds));
    }
}
