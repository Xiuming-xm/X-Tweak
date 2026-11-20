package ink.xiuming.xtweak.api;

import java.util.function.BooleanSupplier;

/**
 * 插件配置项的条件声明（链式），用于在配置界面悬停时显示"条件："区块。
 *
 * <p>由 {@link PluginContext#declareConditions(fi.dy.masa.malilib.config.IConfigBase)} 创建，
 * 每次调用返回同一个对象，可直接链式写：</p>
 *
 * <pre>{@code
 * context.declareConditions(MY_OPTION)
 *         .requireMods("malilib")
 *         .requireGameVersion("1.21.11", "1.21.11");
 * }</pre>
 *
 * <p>不满足的条件会让配置项名称变红，并按 X-Tweak 的可用性规则禁用该项。</p>
 */
public interface PluginConditions
{
    /** 全部必装模组；缺失任意一个就不满足。 */
    PluginConditions requireMods(String... modIds);

    /** 任意一个模组即可 / 任一即视为满足（对应一个"需求模组"或组）。 */
    PluginConditions requireAnyOf(String... modIds);

    /** 指定模组的最低版本（包含边界）。 */
    PluginConditions requireModVersion(String modId, String minVersion);

    /** 与这些模组冲突：安装了其中任意一个就标记为不满足。 */
    PluginConditions conflictWithMods(String... modIds);

    /** 需求游戏版本（Minecraft），display 是显示文本（为空时显示 minVersion）。 */
    PluginConditions requireGameVersion(String minVersion, String display);

    /** 自定义检查项：label 是行首标签，display 是满足时展示的期望值，satisfied 返回是否满足。 */
    PluginConditions addCheck(String label, String display, BooleanSupplier satisfied);
}
