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

public final class FavoritesOrdering
{
    private FavoritesOrdering()
    {
    }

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

            roots.putIfAbsent(child.getName(), root);

            if (child instanceof IConfigWithSettings nested)
            {
                registerDescendants(nested.getSubSettings(), root, roots);
            }
        }
    }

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
                if (current != null && root.equals(current.root))
                {
                    current.rows.add(row);
                    continue;
                }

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
