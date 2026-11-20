package ink.xiuming.xtweak.api;

import java.nio.file.Path;
import java.util.function.Consumer;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.hud.HudElement;
import net.minecraft.client.Minecraft;

/**
 * 插件与 X-Tweak 之间的唯一接口。
 *
 * <p>插件在 {@link XtweakPlugin#onLoad(PluginContext)} 里通过它注册配置项、HUD 元素与 tick 回调。
 * 所有注册都会被插件管理器记账：插件被禁用时回调自动停止；插件加载失败时整份注册回滚。</p>
 *
 * <p>约定：</p>
 * <ul>
 *     <li>onLoad 阶段不要访问世界 / 实体 / 渲染资源，只做注册；</li>
 *     <li>注册的配置项会计入 {@code config/xtweak.json}，和内置功能一样保存、导出配置档案；</li>
 *     <li>回调里抛出的异常会被捕获并只报一次，并把插件标记为 FAILED，不会拖垮客户端。</li>
 * </ul>
 */
public interface PluginContext
{
    /** 元数据。 */
    PluginDescriptor descriptor();

    /** 插件 id（等于 descriptor().id()）。 */
    String id();

    /** 当前是否启用（被禁用时回调不会被调用）。 */
    boolean isEnabled();

    /**
     * 注册一个功能开关/配置项到 X-Tweak 配置界面。
     *
     * <p>配置项会追加到"功能"页签，并自动写进 {@code xtweak.json}；
     * 请保持配置名（name）稳定，否则旧配置值会丢失。</p>
     *
     * @param category 归属页签；ALL 页签会自动包含所有分类
     * @param option   配置项（malilib IConfigBase，建议用 X-Tweak 的 Config*WithSettings 系列）
     * @return 同一个 option，方便插件写成静态字段赋值
     */
    <T extends IConfigBase> T registerFeatureOption(FeatureCategories.Category category, T option);

    /**
     * 为已注册（或即将注册）的插件配置项声明条件格式 Tooltip。
     *
     * <p>声明后，配置界面悬停时会追加"条件："区块，按顺序显示需求游戏版本 / 需求模组 /
     * 不兼容模组 / 自定义检查项；不满足时配置项名称变红并禁止开启。</p>
     *
     * @param option 需要附加条件的配置项
     * @return 条件对象（每个配置项一个），可链式调用
     */
    PluginConditions declareConditions(IConfigBase option);

    /** 注册 HUD 元素（只对实现 HudElement 的插件有意义）。 */
    void registerHudElement(HudElement element);

    /** 注册客户端 tick 回调（END_CLIENT_TICK 时机，主线程）。 */
    void registerClientTick(Consumer<Minecraft> task);

    /** 注册客户端 tick 末尾回调（Runnable，主线程）。 */
    void registerClientTickEnd(Runnable task);

    /**
     * 注册 X-Tweak 配置界面的背景渲染回调（渲染线程，每帧一次）。
     *
     * <p>回调在配置界面的背景画完之后、控件画之前执行，适合做粒子/随影之类的背景效果；
     * 插件被禁用后回调自动停止，卸载时自动摘除。</p>
     *
     * @param renderer 背景渲染回调
     */
    void registerConfigBackground(ConfigBackgroundRenderer renderer);

    void info(String message, Object... args);

    void warn(String message, Object... args);

    void error(String message, Object... args);

    void error(String message, Throwable throwable, Object... args);

    /** 游戏目录（.minecraft 根目录）。 */
    Path gameDirectory();

    /** X-Tweak 配置目录（config/ 目录）。 */
    Path configDirectory();
}
