package ink.xiuming.xtweak.plugin;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;

import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.api.PluginSource;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * Fabric 模组通道（通道 A）：通过入口点 {@code xtweak:plugin} 收集普通 Fabric 模组插件。
 *
 * <p>元数据取 {@code container.getProvider().getMetadata()}（id / name / version），
 * 主类由 Fabric Loader 负责加载（插件自带 mixin / 资源也能正常工作）。
 * 入口点实例只有在插件真正启用时才 {@code getEntrypoint()}，避免禁用插件被提前实例化。</p>
 */
final class FabricPluginLoader
{
    private static final String TAG = "插件";

    private FabricPluginLoader()
    {
    }

    static List<PluginCandidate> scan()
    {
        List<PluginCandidate> candidates = new ArrayList<>();

        try
        {
            List<EntrypointContainer<XtweakPlugin>> containers = FabricLoader.getInstance()
                    .getEntrypointContainers(XtweakPlugins.ENTRYPOINT_KEY, XtweakPlugin.class);

            for (EntrypointContainer<XtweakPlugin> container : containers)
            {
                try
                {
                    candidates.add(create(container));
                }
                catch (Throwable throwable)
                {
                    XtweakLog.error(TAG, "扫描 Fabric 插件", "读取插件入口点元数据失败，已跳过该插件：{}",
                            String.valueOf(throwable));
                }
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(TAG, "扫描 Fabric 插件", "收集 {} 入口点失败（已跳过 Fabric 插件通道）：{}",
                    XtweakPlugins.ENTRYPOINT_KEY, String.valueOf(throwable));
        }

        return candidates;
    }

    private static PluginCandidate create(EntrypointContainer<XtweakPlugin> container)
    {
        ModMetadata metadata = container.getProvider().getMetadata();
        PluginDescriptor descriptor = new PluginDescriptor(
                metadata.getId(),
                metadata.getName(),
                metadata.getVersion().getFriendlyString(),
                metadata.getDescription(),
                authors(metadata),
                XtweakPlugins.API_VERSION,
                "",
                "",
                List.of());

        return new PluginCandidate(descriptor, PluginSource.FABRIC_MOD, null, null, container);
    }

    private static List<String> authors(ModMetadata metadata)
    {
        List<String> names = new ArrayList<>();

        try
        {
            for (Person person : metadata.getAuthors())
            {
                if (person != null && person.getName() != null && person.getName().isBlank() == false)
                {
                    names.add(person.getName());
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return names;
    }
}
