package ink.xiuming.xtweak.feature.piston;

import net.fabricmc.loader.api.FabricLoader;

/**
 * MiniHUD / Litematica 的<b>软依赖探测</b>。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>「活塞强制破坏」的选区支持四种来源，其中两种来自别的模组：MiniHUD 的形状列表、
 * Litematica 的当前选中放置（schematic placement）。本工程对这两个模组只做<b>软依赖</b>：
 * 装了才能用对应模式，没装时那两个模式只是不可用，功能的其余部分（角点模式等）照常工作，
 * <b>不报错、不崩</b>。</p>
 *
 * <h2>两道探测（为什么不是一道）</h2>
 *
 * <ol>
 *   <li><b>Fabric Loader 的模组表</b>（{@code FabricLoader.getInstance().isModLoaded(id)}）——
 *       这是「玩家装没装」的唯一权威来源。它只看元数据、<b>不加载对方的类</b>，
 *       所以即使对方 jar 损坏 / 缺前置，也不会把异常带到本模组里来。</li>
 *   <li><b>探测类是否存在</b>（{@code Class.forName(名字, false, 加载器)}）——
 *       第二道保险：模组元数据在、但真正要用的那个类不在了（版本不符 / jar 被替换），
 *       也能在动手之前判成「不可用」，而不是等到反射实例化时才炸。</li>
 * </ol>
 *
 * <p>第二道探测的 {@code initialize = false} 很关键：只加载、不初始化。对方的静态初始化
 * 可能有自己的副作用（注册管理器、读配置等），探测只需要知道「类在不在」，不该替它跑一遍
 * 初始化。异常面兜到 {@link Throwable}：类不存在是 {@code ClassNotFoundException}，
 * 但如果对方的 jar 在、它依赖的某个类却缺了，会抛 {@code NoClassDefFoundError} /
 * {@code LinkageError} —— 这些都只能代表「用不了」，绝不能让它冒到主循环。</p>
 *
 * <p>结果<b>缓存</b>：一次游戏内装没装不会改变，缓存后每次配置界面刷新 / 每次区域求值
 * 都不用再做探测。</p>
 *
 * <h2>运行期绝不直接引用对方的类</h2>
 *
 * <p>本类只出现<b>类名字符串</b>。真正读取 MiniHUD / Litematica 数据的
 * {@code PbMiniHudRegionReader} / {@code PbLitematicaRegionReader} 是两个独立类，
 * 只有本类两道探测都通过之后才会被 {@link PbRegionReaders#load(String)} 反射加载；
 * 没装模组时它们<b>一个都不会被类加载器加载</b>，所以不会出现
 * {@code NoClassDefFoundError}，也不影响任何其它功能。</p>
 */
public final class PbCompat
{
    /** Litematica 的 mod id。 */
    public static final String LITEMATICA_MOD_ID = "litematica";

    /** Litematica 的数据管理器类名（只用于第二道探测）。 */
    private static final String LITEMATICA_PROBE_CLASS = "fi.dy.masa.litematica.data.DataManager";

    /** 探测结果缓存：null = 还没探测过。 */
    private static Boolean litematicaPresent;

    private PbCompat()
    {
    }

    /** 当前客户端是否安装了 Litematica（结果缓存，只探测一次）。 */
    public static boolean hasLitematica()
    {
        if (litematicaPresent == null)
        {
            litematicaPresent = isModLoaded(LITEMATICA_MOD_ID) && canLoad(LITEMATICA_PROBE_CLASS);
        }

        return litematicaPresent;
    }

    /**
     * 模组元数据里有没有这个 id。
     *
     * <p>用 Fabric Loader 的模组表而不是「试着加载类」来判断 —— 前者不触发任何类加载，
     * 是「装没装」的权威来源。异常面仍然兜住：本方法在游戏 tick / 渲染路径上会被间接调用，
     * 不能给主循环留任何抛异常的余地。</p>
     */
    private static boolean isModLoaded(String modId)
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

    /**
     * 这个类能不能被本模组的类加载器看到（第二道探测）。
     *
     * <p>{@code initialize = false}：只加载不初始化，理由见类注释。
     * 全部异常面吞掉并返回 false —— 探测失败只代表「不可用」。</p>
     */
    private static boolean canLoad(String className)
    {
        try
        {
            Class.forName(className, false, PbCompat.class.getClassLoader());

            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}
