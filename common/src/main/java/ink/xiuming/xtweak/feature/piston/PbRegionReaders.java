package ink.xiuming.xtweak.feature.piston;

/**
 * 可选模组读取器的<b>反射加载器</b>。
 *
 * <h2>为什么用反射，而不是直接 {@code new}</h2>
 *
 * <p>{@code PbMiniHudRegionReader} / {@code PbLitematicaRegionReader} 都
 * {@code import} 了 MiniHUD / Litematica 的类。它们虽然在本工程的 jar 里，
 * 但只有在玩家真的装了对应模组时才允许被<b>类加载</b>。如果 {@link PbRegions} 里写
 * {@code new PbMiniHudRegionReader()}，那 {@code PbRegions} 这个类一连带就会解析到读取器类，
 * 未安装模组的玩家一启动就会 {@code NoClassDefFoundError}。</p>
 *
 * <p>所以这里只保存<b>类名字符串</b>：{@link PbRegions} 调 {@link #load(String)}，
 * 内部用 {@link Class#forName(String, boolean, ClassLoader)} 在确认模组在场之后才加载实现类，
 * 再把它当 {@link PbRegionSource} 接口用。反射失败（类不在 / 构造函数炸 / 没有实现接口）
 * 一律返回 {@code null}，由调用方按「集成不可用」处理 —— 绝不把异常抛给游戏主循环。</p>
 */
public final class PbRegionReaders
{
    /** 没装模组时这些类不会被加载；字符串本身不构成任何加载期依赖。 */
    /** 同上。 */
    public static final String LITEMATICA_READER_CLASS =
            "ink.xiuming.xtweak.feature.piston.PbLitematicaRegionReader";

    private PbRegionReaders()
    {
    }

    /**
     * 反射加载并实例化一个读取器。
     *
     * @param className 实现 {@link PbRegionSource} 的类名
     * @return 读取器；{@code null} = 加载失败（模组不在 / 版本不匹配 / 类损坏）
     */
    public static PbRegionSource load(String className)
    {
        if (className == null)
        {
            return null;
        }

        try
        {
            Class<?> clazz = Class.forName(className, true, PbRegionReaders.class.getClassLoader());
            Object instance = clazz.getDeclaredConstructor().newInstance();

            return instance instanceof PbRegionSource source ? source : null;
        }
        catch (Throwable ignored)
        {
            // 类不存在 / 依赖缺失 / 构造函数抛异常 / 不是实现类：都只代表「用不了」。
            // 注意这里刻意不记日志：调用方（PbRegions）会按模式给出面向玩家的提示，
            // 这里再记一条只会重复。
            return null;
        }
    }
}
