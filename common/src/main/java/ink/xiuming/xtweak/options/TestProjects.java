package ink.xiuming.xtweak.options;

import java.util.IdentityHashMap;
import java.util.Map;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * <b>测试项目名单</b> —— 哪些一级功能属于「测试项目」。
 *
 * <h2>什么是测试项目</h2>
 *
 * <p>指<b>尚未完成、或者已知有问题且不好修</b>的功能。它们和正式功能一样有开关、
 * 一样默认关闭，但<b>不该出现在日常界面里碍事</b>，所以：</p>
 * <ul>
 *   <li>「调试」分类里的 {@code showTestProjects} 关着（默认）时，这些功能的整行
 *       <b>从配置界面上消失</b>；</li>
 *   <li>打开后整行出现，并且<b>功能名显示为蓝色</b>，一眼能和正式功能区分开。</li>
 * </ul>
 *
 * <h2>为什么单独一个类，而不是在功能表里加字段</h2>
 *
 * <p>「有哪些测试项目」与「有哪些功能」是两件事：功能表的单一真相源是
 * {@code XTweakConfigs.Features.OPTIONS}，本类只回答「它是不是测试项目」。
 * 新增一个测试项目只需要把它的<b>配置 id</b> 加进 {@link #IDS}，界面侧不用改一行 ——
 * 这与 {@code FeatureCategories} 用字符串 id 而不是对象引用的理由完全一样
 * （见该类注释：避免静态初始化顺序互相触发）。</p>
 *
 * <p><b>本类的静态初始化只碰自己的常量</b>：{@link #IDS} 是 String 列表，
 * 不引用任何配置对象，因此加载本类不会触发 {@code XTweakConfigs} 的初始化。
 * 真正的配置对象由 {@link #ownerOf} 在<b>调用时</b>（建界面列表时）才去读。</p>
 *
 * <h2>子设置</h2>
 *
 * <p>子设置继承它所属一级功能的身份：测试项目的子设置也一起隐藏 / 一起标蓝，
 * 用的是与 {@code FeatureGuard} 标黄完全相同的「一级功能 → 子设置」归属规则。</p>
 */
public final class TestProjects
{
    /**
     * 测试项目功能名的颜色前缀 —— {@code §9}（蓝）。
     *
     * <p>与 {@code FeatureGuard} 的故障标黄 {@code §e} 是同一套机制：
     * malilib 把显示名直接交给原版字体渲染器，渲染器会解析格式码。
     * 两者同时成立时<b>故障标黄优先</b>（错误比分类更重要）。</p>
     */
    public static final String COLOR_PREFIX = "\u00a79";

    /**
     * 测试项目的配置 id 名单。
     *
     * <p><b>2026-10-25 按用户要求加入六项</b>：这些功能都带明显的实验性 / 高风险性质，
     * 或者会改写与服务器的网络语义，不适合作为日常功能随手打开，所以统一归入测试项目：
     * 默认隐藏，打开「显示测试项目」后才出现，并且功能名显示为蓝色。</p>
     *
     * <ul>
     *   <li>{@code forceCrit} —— 强制暴击；</li>
     *   <li>{@code disableConnectionTimeout} —— 禁用连接超时；</li>
     *   <li>{@code disablePacketKick} —— 禁用数据包踢出；</li>
     *   <li>{@code forceJoinServer} —— 强制进入服务器；</li>
     *   <li>{@code disableNetworkProtocolError} —— 禁用网络协议错误；</li>
     *   <li>{@code skipLoadingScreen} —— 强制关闭加载屏幕。</li>
     * </ul>
     *
     * <p>以后有「不完善 / 已知有问题」的功能要归进来时，
     * 只把它的配置 id 加到这个列表即可，界面侧不用改一行。</p>
     */
    public static final ImmutableList<String> IDS = ImmutableList.of(
            "forceCrit",
            "disableConnectionTimeout",
            "disablePacketKick",
            "forceJoinServer",
            "disableNetworkProtocolError",
            "skipLoadingScreen"
    );

    /** 配置对象 → 它所属的一级功能 id（懒建，见 {@link #buildOwners()}）。 */
    private static volatile Map<IConfigBase, String> owners;

    private TestProjects()
    {
    }

    /** 「显示测试项目」总开关当前是否打开。 */
    public static boolean isShown()
    {
        return XTweakConfigs.Features.SHOW_TEST_PROJECTS.getBooleanValue();
    }

    /** 该配置项（含其子设置）是否属于测试项目。 */
    public static boolean isTestProject(IConfigBase config)
    {
        String owner = ownerOf(config);
        return owner != null && IDS.contains(owner);
    }

    /**
     * 该配置项当前是否应该显示。
     *
     * <p>非测试项目恒为 true（本类不管它们）；测试项目跟随
     * {@code showTestProjects} 开关。</p>
     */
    public static boolean isVisible(IConfigBase config)
    {
        return isTestProject(config) == false || isShown();
    }

    /** 界面标题前缀：测试项目返回蓝色标记，其余返回空串。 */
    public static String labelPrefix(IConfigBase config)
    {
        return isTestProject(config) && isShown() ? COLOR_PREFIX : "";
    }

    /**
     * 「该功能当前是否处于生效状态」的<b>判断依据</b>（目前没有调用点）。
     *
     * <p>设计意图是：测试项目被隐藏时，功能代码读到的「是否开启」应恒为 false，
     * 热键回调也应失效，从而满足「关掉开关 = 回到原版」的底线。</p>
     *
     * <p><b>但本方法目前没有被任何地方调用。</b>实际语义是：{@code showTestProjects}
     * 只控制配置界面与按键绑定界面的<b>显示</b>；已经绑定的热键仍然生效，功能代码
     * 读到的开关值也不变（配置里存的值同样不会被改写）。</p>
     *
     * <p>若以后要让「隐藏 ⇒ 停止运行」成立，必须在每个功能的读取点显式调用本方法
     * （或在读取开关的公共入口统一处理），并同步停掉常驻资源；只改本类不会生效。</p>
     */
    public static boolean isActive(IConfigBase config)
    {
        return isTestProject(config) == false || isShown();
    }

    /**
     * 找出某个配置项属于哪个一级功能。
     *
     * <p>规则与 {@code FeatureGuard.featureIdOf} 一致：顶层配置项自己就是一个功能，
     * 挂在它下面的子设置递归继承同一个标识。</p>
     *
     * <p>兜底很关键：万一归属表还没建好（例如配置类还在初始化），
     * 这里退化成「用配置项自己的名字当功能 id」—— 对顶层开关来说这本来就是正确答案，
     * 所以种子破解那一行任何时候都能被正确识别。</p>
     */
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
                // 建表失败只影响「测试项目的蓝色与显隐」，不能让配置界面崩掉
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
