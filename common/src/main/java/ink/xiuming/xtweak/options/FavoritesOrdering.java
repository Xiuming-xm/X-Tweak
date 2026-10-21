package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import fi.dy.masa.malilib.config.IConfigBase;

/**
 * 配置项收藏夹的<b>列表排序算法</b>（纯函数，不碰界面也不碰配置存储）。
 *
 * <p>解决两个用户实测问题：</p>
 * <ol>
 *   <li><b>收藏父项时子设置不跟随</b>（「子配置在上面、父配置在下面」的错位）；</li>
 *   <li><b>子配置项被单独收藏</b> —— 子项永远不能单独置顶、也永远不显示 ★。</li>
 * </ol>
 *
 * <h2>「父项 + 子设置」整体块置顶</h2>
 * <ol>
 *   <li>{@link #collectChildRoots} 先按<b>完整配置表</b>（过滤/搜索之前的那一份）
 *       做一次树遍历：凡是 {@link IConfigWithSettings} 的子设置（递归，含嵌套分组），
 *       记下「子项名 → 它所属的顶层父项名」。用完整配置表而不是当前可见行，
 *       是为了在<b>搜索结果里只剩一个子项</b>时也能认出它是子项（父项被搜索过滤掉了）；</li>
 *   <li>{@link #arrange} 按当前可见行切块：连续的同根行属于同一块，块内保持原相对顺序。
 *       父项不在当前列表里的「孤儿子项」自成一块，<b>永不置顶</b>；</li>
 *   <li>输出：<b>收藏块在前（按原相对顺序）、非收藏块在后（按原相对顺序）</b> ——
 *       没有收藏时输出与输入等价（等价于恒等变换）。</li>
 * </ol>
 *
 * <p>「只看收藏」只是最后一步多一个开关：丢掉所有非收藏块。子项永远不可能是块根，
 * 所以子项既不会出现在收藏区、也不会在过滤后单独剩下。</p>
 *
 * <h2>可测试性</h2>
 * <p>两个方法都对行类型完全泛型（{@code T} + {@code Function<T, IConfigBase>} / {@code Function<T, String>}），
 * 不依赖 malilib 的界面对象，因此可以用普通 Java 程序直接驱动验证
 * （见 {@code _dsh_fav2/verify/FavoritesOrderingCheck.java}）。</p>
 */
public final class FavoritesOrdering
{
    private FavoritesOrdering()
    {
    }

    /**
     * 按<b>完整配置表</b>收集「子项名 → 顶层父项名」。
     *
     * <p>{@code allRows} 必须是过滤/搜索<b>之前</b>的那一份配置表
     * （malilib 的 {@code WidgetListOptions#getAllEntries()} 返回值），
     * 它包含所有展开分组的父项与子项；若拿过滤后的行去算，
     * 搜索结果里只剩子项时就会把它误当成顶层项。</p>
     *
     * @param allRows  完整配置表（每行一个配置项）
     * @param configOf 取行对应的配置对象
     * @return 子项名 → 顶层父项名（嵌套分组的子孙都归到最外层那个块根）
     */
    public static <T> Map<String, String> collectChildRoots(Iterable<T> allRows, Function<T, IConfigBase> configOf)
    {
        List<IConfigBase> groups = new ArrayList<>();
        Set<String> childNames = new HashSet<>();

        for (T row : allRows)
        {
            IConfigBase config = configOf.apply(row);

            if (config instanceof IConfigWithSettings group)
            {
                groups.add(config);
                collectDescendantNames(group.getSubSettings(), childNames);
            }
        }

        Map<String, String> roots = new HashMap<>();

        for (IConfigBase config : groups)
        {
            // 只看顶层分组：嵌套分组自己也是别人的子设置，它的子孙已经由外层登记
            if (childNames.contains(config.getName()))
            {
                continue;
            }

            registerDescendants(((IConfigWithSettings) config).getSubSettings(), config.getName(), roots);
        }

        return roots;
    }

    private static void collectDescendantNames(List<IConfigBase> children, Set<String> out)
    {
        if (children == null)
        {
            return;
        }

        for (IConfigBase child : children)
        {
            if (child == null)
            {
                continue;
            }

            out.add(child.getName());

            if (child instanceof IConfigWithSettings nested)
            {
                collectDescendantNames(nested.getSubSettings(), out);
            }
        }
    }

    private static void registerDescendants(List<IConfigBase> children, String root, Map<String, String> roots)
    {
        if (children == null)
        {
            return;
        }

        for (IConfigBase child : children)
        {
            if (child == null)
            {
                continue;
            }

            // putIfAbsent：嵌套分组的外层先登记，内层不覆盖 —— 整棵子树都归外层那个块
            roots.putIfAbsent(child.getName(), root);

            if (child instanceof IConfigWithSettings nested)
            {
                registerDescendants(nested.getSubSettings(), root, roots);
            }
        }
    }

    /**
     * 按「收藏的父项整块置顶」规则重排。
     *
     * @param rows          当前可见行（原始行序，不会被修改）
     * @param nameOf        取行的配置名（分组标题行可能为 null）
     * @param childRoots    {@link #collectChildRoots} 的结果
     * @param isFavorite    按配置名判断是否收藏
     * @param onlyFavorites true = 只保留收藏块（「只看收藏」）
     * @return 重排后的新列表；没有任何收藏且不过滤时与原列表等价
     */
    public static <T> List<T> arrange(List<T> rows,
            Function<T, String> nameOf,
            Map<String, String> childRoots,
            Predicate<String> isFavorite,
            boolean onlyFavorites)
    {
        List<T> ordered = new ArrayList<>(rows.size());

        if (rows.isEmpty())
        {
            return ordered;
        }

        List<Block<T>> blocks = new ArrayList<>();
        Block<T> current = null;

        for (T row : rows)
        {
            String name = nameOf.apply(row);
            String root = name == null ? null : childRoots.get(name);

            if (root != null)
            {
                // 子设置：父项就在上一行/上一块里 ⇒ 并入同一块
                if (current != null && root.equals(current.root))
                {
                    current.rows.add(row);
                    continue;
                }

                // 孤儿子项（父项被搜索/可见性过滤掉了）：自成一块，永不置顶
                blocks.add(new Block<>(null, false, row));
                current = blocks.get(blocks.size() - 1);
                continue;
            }

            boolean pinned = name != null && isFavorite.test(name);
            blocks.add(new Block<>(name, pinned, row));
            current = blocks.get(blocks.size() - 1);
        }

        for (Block<T> block : blocks)
        {
            if (block.pinned)
            {
                ordered.addAll(block.rows);
            }
        }

        if (onlyFavorites == false)
        {
            for (Block<T> block : blocks)
            {
                if (block.pinned == false)
                {
                    ordered.addAll(block.rows);
                }
            }
        }

        return ordered;
    }

    /** 一个「父项 + 它的子设置」块。 */
    private static final class Block<T>
    {
        private final String root;
        private final boolean pinned;
        private final List<T> rows = new ArrayList<>(4);

        private Block(String root, boolean pinned, T firstRow)
        {
            this.root = root;
            this.pinned = pinned;
            this.rows.add(firstRow);
        }
    }
}
