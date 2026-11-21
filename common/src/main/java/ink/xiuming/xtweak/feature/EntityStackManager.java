package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

public final class EntityStackManager
{
    private static final long REBUILD_INTERVAL_MS = 300L;

    private static final Set<UUID> SUPPRESSED = new HashSet<>();
    private static final Map<UUID, Integer> STACK_COUNTS = new HashMap<>();
    private static final Map<UUID, Component> LABELS = new HashMap<>();
    // 分组表与内层 List 跨帧复用：每 300ms 重建时不再整批分配/丢弃。
    private static final Map<StackKey, List<Entity>> GROUPS = new HashMap<>();
    private static final List<List<Entity>> GROUP_POOL = new ArrayList<>();
    private static long lastRebuildTime;

    private EntityStackManager()
    {
    }

    private record StackKey(EntityStackKey key, int cellX, int cellY, int cellZ)
    {
    }

    public static boolean isSuppressed(Entity entity)
    {
        rebuildIfNeeded();
        return SUPPRESSED.contains(entity.getUUID());
    }

    public static Component getLabel(Entity entity)
    {
        rebuildIfNeeded();
        return LABELS.get(entity.getUUID());
    }

    private static void rebuildIfNeeded()
    {
        if (XTweakConfigs.Features.STACK_RENDER.getBooleanValue() == false)
        {
            if (SUPPRESSED.isEmpty() == false)
            {
                SUPPRESSED.clear();
                STACK_COUNTS.clear();
                LABELS.clear();
                recycleGroups();
            }

            lastRebuildTime = 0L;
            return;
        }

        long now = System.currentTimeMillis();

        if (now - lastRebuildTime >= REBUILD_INTERVAL_MS)
        {
            lastRebuildTime = now;
            rebuild();
        }
    }

    private static void rebuild()
    {
        SUPPRESSED.clear();
        STACK_COUNTS.clear();
        LABELS.clear();
        recycleGroups();

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;

        if (level == null || player == null)
        {
            return;
        }

        double radius = Math.max(0.5D, PersonalConfig.EntityStackConfig.RADIUS.getDoubleValue());
        int threshold = Math.max(2, PersonalConfig.EntityStackConfig.THRESHOLD.getIntegerValue());
        boolean separateSizes = PersonalConfig.EntityStackConfig.SEPARATE_SIZES.getBooleanValue();
        boolean itemsOnly = PersonalConfig.EntityStackConfig.ITEMS_ONLY.getBooleanValue();
        boolean ignoreType = PersonalConfig.EntityStackConfig.STACK_DIFFERENT_TYPES.getBooleanValue();

        Map<StackKey, List<Entity>> groups = GROUPS;

        for (Entity entity : level.entitiesForRendering())
        {
            EntityStackKey key = EntityStackKey.forEntity(entity, player, separateSizes, itemsOnly, ignoreType);

            if (key == null)
            {
                continue;
            }

            int cellX = (int) Math.floor(entity.getX() / radius);
            int cellY = (int) Math.floor(entity.getY() / radius);
            int cellZ = (int) Math.floor(entity.getZ() / radius);
            groups.computeIfAbsent(new StackKey(key, cellX, cellY, cellZ), ignored -> newGroup()).add(entity);
        }

        Vec3 camera = minecraft.getCameraEntity() != null ? minecraft.getCameraEntity().position() : Vec3.ZERO;

        for (List<Entity> members : groups.values())
        {
            if (members.size() < threshold)
            {
                continue;
            }

            Entity representative = members.get(0);
            double best = Double.MAX_VALUE;

            for (Entity member : members)
            {
                double distance = member.position().distanceToSqr(camera);

                if (distance < best)
                {
                    best = distance;
                    representative = member;
                }
            }

            Component label = buildLabel(representative, members);
            LABELS.put(representative.getUUID(), label);
            STACK_COUNTS.put(representative.getUUID(), members.size());

            for (Entity member : members)
            {
                if (member != representative)
                {
                    SUPPRESSED.add(member.getUUID());
                }
            }
        }
    }

    /** 把上一轮的内层 List 清空后收回池子，避免每次重建都新建 ArrayList。 */
    private static void recycleGroups()
    {
        if (GROUPS.isEmpty())
        {
            return;
        }

        for (List<Entity> list : GROUPS.values())
        {
            list.clear();
            GROUP_POOL.add(list);
        }

        GROUPS.clear();
    }

    private static List<Entity> newGroup()
    {
        return GROUP_POOL.isEmpty() ? new ArrayList<>() : GROUP_POOL.remove(GROUP_POOL.size() - 1);
    }

    private static Component buildLabel(Entity representative, List<Entity> members)
    {
        int count = 0;

        for (Entity member : members)
        {
            if (member instanceof ItemEntity item)
            {
                count += item.getItem().getCount();
            }
            else
            {
                ++count;
            }
        }

        return Component.empty()
                .append(representative.getType().getDescription())
                .append(Component.literal(" * " + count));
    }

}
