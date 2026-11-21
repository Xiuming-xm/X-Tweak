package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

public final class EntityCountTracker
{
    public static final String FEATURE_ID = "entityCountDisplay";

    private static Snapshot cache = Snapshot.EMPTY;
    private static ClientLevel cacheLevel;
    private static long cacheGameTime = Long.MIN_VALUE;
    private static long cacheRevision = Long.MIN_VALUE;

    private EntityCountTracker()
    {
    }

    public record Entry(String id, String label, int count, boolean item)
    {
    }

    public record Snapshot(List<Entry> entries)
    {
        public static final Snapshot EMPTY = new Snapshot(List.of());
    }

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

        // gameTime 每 tick 都变；HUD 显示时没必要每 tick 全量扫描实体，最多 5 tick 刷新一次。
        if (level == cacheLevel && revision == cacheRevision
                && gameTime >= cacheGameTime && gameTime - cacheGameTime < 5L)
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
        Set<String> filterSet = filterList.isEmpty() ? Set.of() : new HashSet<>(filterList);

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity == null || entity.isRemoved())
            {
                continue;
            }

            // 自己永远不算。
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

            if (filterAll && passesFilter(typeKey.toString(), whitelist, filterSet) == false)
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

    private static String nameOrId(net.minecraft.network.chat.Component name, String key, String id)
    {
        String text = name == null ? "" : name.getString();

        if (text == null || text.isEmpty() || text.equals(key))
        {
            return id;
        }

        return text;
    }

    private static boolean passesFilter(String typeId, boolean whitelist, Set<String> filterSet)
    {
        if (filterSet.isEmpty())
        {
            return true;
        }

        return filterSet.contains(typeId) == whitelist;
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