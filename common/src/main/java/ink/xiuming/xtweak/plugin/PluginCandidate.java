package ink.xiuming.xtweak.plugin;

import java.nio.file.Path;

import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.api.PluginSource;
import ink.xiuming.xtweak.api.XtweakPlugin;

/**
 * 扫描阶段得到的一条插件候选：描述符 + 类加载来源。
 *
 * <p>描述符非法（JSON 坏了 / 缺必填字段）时 {@link #error()} 非空，仍会进入插件管理器，
 * 以便在界面里显示失败原因，而不是静默消失。</p>
 */
record PluginCandidate(
        PluginDescriptor descriptor,
        PluginSource source,
        Path jarPath,
        String error,
        EntrypointContainer<XtweakPlugin> entrypoint)
{
    /** 描述符合法、可以尝试加载。 */
    boolean valid()
    {
        return this.error == null;
    }
}
