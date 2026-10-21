package ink.xiuming.xtweak.feature.fix;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * <b>「谁往这条管线提交了几何」的登记簿</b> —— 给「渲染崩溃拦截」做归因用。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>渲染崩溃的特点是：<b>写坏顶点的地方，和抛异常的地方隔了整整一帧</b>。
 * 2026-10-21 那次崩溃就是这样 —— 顶点是世界渲染阶段写进去的，异常却到 GUI 阶段
 * 刷新缓冲时才抛，栈里只有 {@code GuiRenderer.prepare}，完全看不出是谁写的。</p>
 *
 * <p>所以这里记一份「最近谁用过这条管线」的账，崩溃时就能回答
 * 「这条管线最近是谁在写」。</p>
 *
 * <h2>记的是什么</h2>
 *
 * <ul>
 *   <li><b>用 {@link IdentityHashMap}</b>：我们要的是「同一个 {@code RenderType} 对象」，
 *       不是「顶点格式相同」。原版 {@code RenderTypes.lines()} 与本模组自建的
 *       「无深度线框」格式一样但对象不同，必须分开记。</li>
 *   <li><b>带时间戳</b>：只有「最近 {@value #RECENT_MILLIS} 毫秒内提交过」的才算数。
 *       否则玩家开过一次范围填充、十分钟后崩一次，也会把范围填充列成嫌疑 ——
 *       那是噪音，不是线索。</li>
 *   <li><b>可选坐标</b>：提交方如果知道自己在画哪儿（方块坐标），可以一并登记，
 *       崩溃时就能直接告诉玩家「是在这个位置炸的」。</li>
 * </ul>
 *
 * <p><b>写入时机</b>：各渲染器在 {@code submitCustomGeometry} 之前调用
 * {@link #mark(String, RenderType)}。只在<b>真的要提交</b>时登记，所以
 * 「登记过」天然等价于「这个功能此刻是开着的、并且在画东西」。</p>
 */
public final class GeometrySources
{
    /** 多近算「刚刚」：10 秒。 */
    public static final long RECENT_MILLIS = 10_000L;

    /**
     * 管线 → (功能名 → 最后提交时刻)。
     *
     * <p>外层用 {@link IdentityHashMap}（按对象身份），内层用 {@link LinkedHashMap}
     * （保持登记顺序，报告里读起来稳定）。</p>
     */
    private static final Map<RenderType, Map<String, Long>> LAST_TIME = new IdentityHashMap<>();

    /** 管线 → (功能名 → 最后提交位置 x/y/z)；没有位置的条目不在这里。 */
    private static final Map<RenderType, Map<String, double[]>> LAST_POS = new IdentityHashMap<>();

    private GeometrySources()
    {
    }

    /**
     * 登记一次提交。
     *
     * @param feature 功能名（玩家看得懂的中文名，如「范围填充」）
     * @param type    提交到哪条管线
     */
    public static void mark(String feature, RenderType type)
    {
        if (feature == null || type == null)
        {
            return;
        }

        LAST_TIME.computeIfAbsent(type, key -> new LinkedHashMap<>())
                .put(feature, System.currentTimeMillis());
    }

    /**
     * 登记一次提交，<b>并带上位置</b>（提交方知道自己在画哪儿时用）。
     *
     * @param feature 功能名
     * @param type    提交到哪条管线
     * @param x       位置 X
     * @param y       位置 Y
     * @param z       位置 Z
     */
    public static void markAt(String feature, RenderType type, double x, double y, double z)
    {
        mark(feature, type);

        if (feature == null || type == null)
        {
            return;
        }

        LAST_POS.computeIfAbsent(type, key -> new LinkedHashMap<>())
                .put(feature, new double[] { x, y, z });
    }

    /**
     * 最近 {@value #RECENT_MILLIS} 毫秒内，往这条管线提交过几何的功能集合。
     *
     * @return 不可变集合；没有则为空集（不是 null）
     */
    public static Set<String> recentOf(RenderType type)
    {
        if (type == null)
        {
            return Set.of();
        }

        Map<String, Long> times = LAST_TIME.get(type);

        if (times == null || times.isEmpty())
        {
            return Set.of();
        }

        long now = System.currentTimeMillis();
        Set<String> out = new LinkedHashSet<>();

        for (Map.Entry<String, Long> entry : times.entrySet())
        {
            if (now - entry.getValue() <= RECENT_MILLIS)
            {
                out.add(entry.getKey());
            }
        }

        return Collections.unmodifiableSet(out);
    }

    /** 最后一次往这条管线提交几何的功能名（没有则 null）。 */
    public static String lastOf(RenderType type)
    {
        if (type == null)
        {
            return null;
        }

        Map<String, Long> times = LAST_TIME.get(type);

        if (times == null || times.isEmpty())
        {
            return null;
        }

        String best = null;
        long bestTime = Long.MIN_VALUE;

        for (Map.Entry<String, Long> entry : times.entrySet())
        {
            if (entry.getValue() >= bestTime)
            {
                bestTime = entry.getValue();
                best = entry.getKey();
            }
        }

        return best;
    }

    /** 最后一次提交的位置（没有登记过位置则 null）。 */
    public static double[] lastPositionOf(RenderType type)
    {
        if (type == null)
        {
            return null;
        }

        Map<String, double[]> positions = LAST_POS.get(type);

        if (positions == null || positions.isEmpty())
        {
            return null;
        }

        String last = lastOf(type);

        if (last != null)
        {
            double[] pos = positions.get(last);

            if (pos != null)
            {
                return pos;
            }
        }

        return positions.values().iterator().next();
    }

    /** 清空登记（退出世界时调用，避免上一局的记录误导下一局的归因）。 */
    public static void clear()
    {
        LAST_TIME.clear();
        LAST_POS.clear();
    }
}
