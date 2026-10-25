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
 * <p>掉落物一律按堆叠数量展开：一个 64 个钻石的 {@code ItemEntity} 按物品类型计 <b>64</b>，
 * 并显示物品名（黄色），而不是按「物品」这个实体本身只算 1。玩家自己始终不计入。</p>
 *
 * <h2>为什么按游戏刻缓存</h2>
 * <p>{@code measure()} 和 {@code render()} 每帧各调一次，直接遍历实体列表会白算两遍；
 * 而且两帧之间实体列表变化会让「量出来的尺寸」和「画出来的行数」对不上。
 * 这里用 {@code (level, gameTime, 配置版本)} 做缓存键：同一游戏刻内两次调用拿到<b>同一份</b>
 * 快照，尺寸和内容一定一致。配置版本来自 {@link ConfigLiveUpdate#revision()}，
 * 所以改过滤列表 / 模式后即使游戏暂停也会立刻重算。</p>
 *
 * <h2>过滤顺序</h2>
 * <ol>
 *   <li>跳过本地玩家；</li>
 *   <li>显示模式为「过滤实体」时，按<b>实体类型</b>过一遍过滤列表
 *       （掉落物在这一步是 {@code minecraft:item}，不是物品本身）；</li>
 *   <li>按类型聚合（掉落物按物品 id 分行）、按数量从多到少排序。</li>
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
        boolean filterAll = mode() == ConfigEnums.EntityCountMode.FILTERED;
        boolean whitelist = filterMode() == ConfigEnums.EntityCountFilterMode.WHITELIST;
        List<String> filterList = PersonalConfig.EntityCount.FILTER_LIST.getStrings();

        Map<Key, MutableEntry> counts = new LinkedHashMap<>();

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity == null || entity.isRemoved())
            {
                continue;
            }

            // 玩家自己始终不计入：常驻 HUD 上永远挂着「玩家: 1」会让人误以为附近还有别人
            if (entity == minecraft.player)
            {
                continue;
            }

            EntityType<?> type = entity.getType();
            Identifier typeKey = BuiltInRegistries.ENTITY_TYPE.getKey(type);

            if (typeKey == null)
            {
                continue;
            }

            // 过滤按实体类型匹配：掉落物在这一步是 minecraft:item，和它装的是什么物品无关
            if (filterAll && passesFilter(typeKey.toString(), whitelist, filterList) == false)
            {
                continue;
            }

            String id;
            String label;
            int amount = 1;
            boolean item = false;

            if (entity instanceof ItemEntity itemEntity)
            {
                ItemStack stack = itemEntity.getItem();

                if (stack.isEmpty())
                {
                    continue;
                }

                Item itemType = stack.getItem();
                Identifier itemKey = BuiltInRegistries.ITEM.getKey(itemType);

                if (itemKey == null)
                {
                    continue;
                }

                id = itemKey.toString();
                label = nameOrId(itemType.getName(), itemType.getDescriptionId(), id);
                amount = Math.max(1, stack.getCount());
                item = true;
            }
            else
            {
                id = typeKey.toString();
                label = nameOrId(type.getDescription(), type.getDescriptionId(), id);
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

        List<Entry> entries = new ArrayList<>(counts.size());

        for (MutableEntry entry : counts.values())
        {
            entries.add(new Entry(entry.id, entry.label, entry.count, entry.item));
        }

        entries.sort(Comparator.comparingInt(Entry::count).reversed()
                .thenComparing(Entry::label, String.CASE_INSENSITIVE_ORDER));

        return new Snapshot(List.copyOf(entries));
    }

    /**
     * 取译名；当前语言里没有这条翻译时退回注册名。
     *
     * <p>{@code Component#getString()} 对「查不到的 TranslatableContents」会<b>原样返回键</b>
     * （例如 HUD 上直接冒出 {@code entity.minecraft.zombie: 3}）。这不是崩溃，但很难看，
     * 而且玩家根本认不出那是谁。所以这里显式判一下：拿到的字符串等于翻译键本身
     * （或其前缀）时改用注册名 —— 至少能认出是哪个实体 / 物品。</p>
     */
    private static String nameOrId(net.minecraft.network.chat.Component name, String key, String id)
    {
        String text = name == null ? "" : name.getString();

        if (text == null || text.isEmpty() || text.equals(key))
        {
            return id;
        }

        return text;
    }

    /**
     * 过滤列表匹配。
     *
     * <p>列表为空时两种模式都<b>不过滤</b>：刚切到「过滤实体」还没加任何条目时，
     * 界面不该突然变成一片空白。黑名单是「列表里的不统计」，白名单是「只统计列表里的」。</p>
     */
    private static boolean passesFilter(String typeId, boolean whitelist, List<String> filterList)
    {
        if (filterList.isEmpty())
        {
            return true;
        }

        return filterList.contains(typeId) == whitelist;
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
