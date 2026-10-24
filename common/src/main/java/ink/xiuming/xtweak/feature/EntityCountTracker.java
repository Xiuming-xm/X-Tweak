package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 「实体数量显示」的<b>数据快照</b>。
 *
 * <h2>统计口径</h2>
 * <p>只读 {@code ClientLevel.entitiesForRendering()} —— 也就是客户端<b>已经加载、会参与渲染</b>
 * 的实体。它不等于「整张地图的实体」：没加载的区块里有什么，客户端本来也不知道。
 * 这与 EntityCount 那类模组的口径一致，也意味着本功能<b>纯客户端、不发包</b>。</p>
 *
 * <h2>掉落物按堆叠展开</h2>
 * <p>默认打开「展开物品堆叠」：一个 64 个钻石的 {@code ItemEntity} 按物品类型计 <b>64</b>，
 * 显示物品名（黄色）；关掉后按「物品」这个实体类型本身计，一堆只算 1。
 * 两种口径都有人要，所以留成配置而不是写死。</p>
 *
 * <h2>为什么按游戏刻缓存</h2>
 * <p>{@code measure()} 和 {@code render()} 每帧各调一次，直接遍历实体列表会白算两遍；
 * 而且两帧之间实体列表变化会让「量出来的尺寸」和「画出来的行数」对不上。
 * 这里用 {@code (level, gameTime, 配置版本)} 做缓存键：同一游戏刻内两次调用拿到<b>同一份</b>
 * 快照，尺寸和内容一定一致。配置版本来自 {@link ConfigLiveUpdate#revision()}，
 * 所以改名单 / 模式后即使游戏暂停也会立刻重算。</p>
 *
 * <h2>过滤顺序</h2>
 * <ol>
 *   <li>「包含自己」关掉时跳过本地玩家；</li>
 *   <li>「仅生物」时只留 {@code LivingEntity}；</li>
 *   <li>按黑 / 白名单过滤（实体与物品各一套名单）；</li>
 *   <li>按类型聚合、按数量从多到少排序；</li>
 *   <li>再用「数量阈值」和「最大类型数」裁剪显示行。</li>
 * </ol>
 */
public final class EntityCountTracker
{
    /** 功能标识 —— 与功能总开关同名，{@code FeatureGuard} 的故障记录也用它。 */
    public static final String FEATURE_ID = "entityCountDisplay";

    private static Snapshot cache = Snapshot.EMPTY;
    private static ClientLevel cacheLevel;
    private static long cacheGameTime = Long.MIN_VALUE;
    private static long cacheRevision = Long.MIN_VALUE;

    private EntityCountTracker()
    {
    }

    /** 一行 HUD 内容。{@code item} 决定用普通文字色还是物品色。 */
    public record Entry(String id, String label, int count, boolean item)
    {
    }

    /** 某一游戏刻的只读快照。 */
    public record Snapshot(List<Entry> entries)
    {
        public static final Snapshot EMPTY = new Snapshot(List.of());
    }

    /**
     * 取当前游戏刻的快照（同一刻内复用）。
     *
     * <p>没有进入世界时返回空快照；HUD 元素会自己退回占位文字，编辑界面仍然能正常测量。</p>
     */
    public static Snapshot snapshot(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.level == null || minecraft.player == null)
        {
            cache = Snapshot.EMPTY;
            cacheLevel = null;
            cacheGameTime = Long.MIN_VALUE;
            cacheRevision = Long.MIN_VALUE;

            return cache;
        }

        ClientLevel level = minecraft.level;
        long gameTime = level.getGameTime();
        long revision = ConfigLiveUpdate.revision();

        if (level == cacheLevel && gameTime == cacheGameTime && revision == cacheRevision)
        {
            return cache;
        }

        Snapshot computed = compute(minecraft, level);

        cache = computed;
        cacheLevel = level;
        cacheGameTime = gameTime;
        cacheRevision = revision;

        return computed;
    }

    private static Snapshot compute(Minecraft minecraft, ClientLevel level)
    {
        boolean livingOnly = mode() == ConfigEnums.EntityCountMode.LIVING;
        boolean whitelist = filterMode() == ConfigEnums.EntityCountFilterMode.WHITELIST;
        boolean includeSelf = PersonalConfig.EntityCount.INCLUDE_SELF.getBooleanValue();
        boolean expandItems = PersonalConfig.EntityCount.EXPAND_ITEMS.getBooleanValue();

        List<String> whiteEntities = PersonalConfig.EntityCount.WHITELIST_ENTITIES.getStrings();
        List<String> whiteItems = PersonalConfig.EntityCount.WHITELIST_ITEMS.getStrings();
        List<String> blackEntities = PersonalConfig.EntityCount.BLACKLIST_ENTITIES.getStrings();
        List<String> blackItems = PersonalConfig.EntityCount.BLACKLIST_ITEMS.getStrings();

        Map<Key, MutableEntry> counts = new LinkedHashMap<>();

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity == null || entity.isRemoved())
            {
                continue;
            }

            if (includeSelf == false && entity == minecraft.player)
            {
                continue;
            }

            if (livingOnly && (entity instanceof LivingEntity) == false)
            {
                continue;
            }

            String id;
            String label;
            int amount = 1;
            boolean item = false;

            if (expandItems && entity instanceof ItemEntity itemEntity)
            {
                ItemStack stack = itemEntity.getItem();

                if (stack.isEmpty())
                {
                    continue;
                }

                Item itemType = stack.getItem();
                Identifier key = BuiltInRegistries.ITEM.getKey(itemType);

                if (key == null)
                {
                    continue;
                }

                id = key.toString();
                label = itemType.getName().getString();
                amount = Math.max(1, stack.getCount());
                item = true;
            }
            else
            {
                EntityType<?> type = entity.getType();
                Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);

                if (key == null)
                {
                    continue;
                }

                id = key.toString();
                label = type.getDescription().getString();
            }

            if (passesFilter(id, item, whitelist,
                    whiteEntities, whiteItems, blackEntities, blackItems) == false)
            {
                continue;
            }

            Key key = new Key(id, item);
            MutableEntry entry = counts.get(key);

            if (entry == null)
            {
                counts.put(key, new MutableEntry(id, label, amount, item));
            }
            else
            {
                entry.count += amount;
            }
        }

        int threshold = PersonalConfig.EntityCount.THRESHOLD.getIntegerValue();
        int maxTypes = PersonalConfig.EntityCount.MAX_TYPES.getIntegerValue();
        List<Entry> entries = new ArrayList<>();

        for (MutableEntry entry : counts.values())
        {
            if (threshold >= 0 && entry.count < threshold)
            {
                continue;
            }

            entries.add(new Entry(entry.id, entry.label, entry.count, entry.item));
        }

        entries.sort(Comparator.comparingInt(Entry::count).reversed()
                .thenComparing(Entry::label, String.CASE_INSENSITIVE_ORDER));

        if (maxTypes > 0 && entries.size() > maxTypes)
        {
            entries = new ArrayList<>(entries.subList(0, maxTypes));
        }

        return new Snapshot(List.copyOf(entries));
    }

    /**
     * 名单过滤。
     *
     * <p>白名单的「空名单」特意解释成<b>不过滤</b>：如果照字面「空集合 = 谁都不在白名单里」，
     * 用户刚切到白名单模式就会看到一片空白，很难理解自己还要先添加条目。
     * 两套白名单都为空时全部放行；只要有一边填了，就按「对应种类只认对应名单」过滤。</p>
     */
    private static boolean passesFilter(String id, boolean item, boolean whitelist,
            List<String> whiteEntities, List<String> whiteItems,
            List<String> blackEntities, List<String> blackItems)
    {
        if (whitelist)
        {
            if (whiteEntities.isEmpty() && whiteItems.isEmpty())
            {
                return true;
            }

            return (item ? whiteItems : whiteEntities).contains(id);
        }

        return (item ? blackItems : blackEntities).contains(id) == false;
    }

    private static ConfigEnums.EntityCountMode mode()
    {
        Object value = PersonalConfig.EntityCount.MODE.getOptionListValue();

        return value instanceof ConfigEnums.EntityCountMode mode
                ? mode : ConfigEnums.EntityCountMode.ALL;
    }

    private static ConfigEnums.EntityCountFilterMode filterMode()
    {
        Object value = PersonalConfig.EntityCount.FILTER_MODE.getOptionListValue();

        return value instanceof ConfigEnums.EntityCountFilterMode mode
                ? mode : ConfigEnums.EntityCountFilterMode.BLACKLIST;
    }

    /** 聚合键：注册名 + 是否物品。同一个注册名可能同时是实体和物品，不能混在一起。 */
    private record Key(String id, boolean item)
    {
    }

    private static final class MutableEntry
    {
        private final String id;
        private final String label;
        private final boolean item;
        private int count;

        private MutableEntry(String id, String label, int count, boolean item)
        {
            this.id = id;
            this.label = label;
            this.count = count;
            this.item = item;
        }
    }
}
