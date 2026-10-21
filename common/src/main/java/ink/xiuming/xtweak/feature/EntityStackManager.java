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

/**
 * 堆叠实体渲染 —— 同类实体只保留一个代表参与渲染，其余完全不渲染、不画碰撞箱。
 *
 * <p>参考 half 的实体聚合（{@code feature/EntityRenderAggregation.java} +
 * {@code mixin/实体渲染聚合.java}）：</p>
 * <pre>
 * // 它用的可见性边界与常见的 disableEntityRendering 相同
 * &#64;Inject(method = "shouldRender", at = &#64;At("HEAD"), cancellable = true)
 * private void half_skipAggregatedEntity(Entity entity, Frustum frustum, double x, double y, double z,
 *         CallbackInfoReturnable&lt;Boolean&gt; cir) {
 *     if (EntityRenderAggregation.getInstance().shouldHide(entity)) cir.setReturnValue(false);
 * }
 *
 * // 代表实体的头顶标签：名字 + " * " 数量
 * private void updateLabel() {
 *     int count = this.item ? this.itemCount : this.entityCount;
 *     this.label = Component.empty().append(this.displayName).append(Component.literal(" * " + count));
 * }
 * </pre>
 *
 * <p>可调项也对应它的配置：聚合半径、堆叠阈值、大小生物分离、仅堆叠掉落物。</p>
 *
 * <p><b>为什么不做“从客户端删除实体”</b>：客户端把实体从 {@code ClientLevel} 移除后，
 * 没有服务端的重新生成包就<b>再也加不回来</b>。一堆生物一旦散开，被删掉的那些会永久消失，
 * 直到区块卸载重载。所以这里和 half 一样，采用“渲染 + 碰撞箱都不给它画”的方式，
 * 视觉效果与“不存在”一致，但实体本身安全地留在客户端里。</p>
 */
public final class EntityStackManager
{
    private static final long REBUILD_INTERVAL_MS = 300L;

    private static final Set<UUID> SUPPRESSED = new HashSet<>();
    private static final Map<UUID, Integer> STACK_COUNTS = new HashMap<>();
    private static final Map<UUID, Component> LABELS = new HashMap<>();
    private static long lastRebuildTime;

    private EntityStackManager()
    {
    }

    /**
     * 分组用的单元格键。
     *
     * <p>{@code key} 的类型是 {@link EntityStackKey}（不再是 {@code Object}）——
     * 判定规则整个搬到了 {@link EntityStackKey#forEntity}，那里第一位就是
     * {@code ITEM} / {@code MOB} 大类，所以「掉落物与生物互相堆叠」在类型层面就不可能发生。
     * 本记录只负责把「同一个键」再按空间单元格切开。</p>
     */
    private record StackKey(EntityStackKey key, int cellX, int cellY, int cellZ)
    {
    }

    /** @return 该实体是否应当被“堆叠掉”（不渲染、不画碰撞箱） */
    public static boolean isSuppressed(Entity entity)
    {
        rebuildIfNeeded();
        return SUPPRESSED.contains(entity.getUUID());
    }

    /** @return 该实体作为代表时显示在头顶的标签（含数量），不是代表则为 null */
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

        Map<StackKey, List<Entity>> groups = new HashMap<>();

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
            groups.computeIfAbsent(new StackKey(key, cellX, cellY, cellZ), ignored -> new ArrayList<>()).add(entity);
        }

        Vec3 camera = minecraft.getCameraEntity() != null ? minecraft.getCameraEntity().position() : Vec3.ZERO;

        for (List<Entity> members : groups.values())
        {
            if (members.size() < threshold)
            {
                continue;
            }

            // 代表取离摄像机最近的一个（与 half 一致）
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

    // ------------------------------------------------------------------
    // 「什么样的两个实体算同一堆」这条规则整个搬到了
    // {@link EntityStackKey#forEntity}（为了把「掉落物 / 生物」两类结构性地隔开，
    // 见那个类的注释第 2 节）。这里不再保留第二份判定逻辑 —— 两份规则迟早会跑偏。
    // ------------------------------------------------------------------
}
