package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class EntityOcclusionCulling
{
    /**
     * 固定容量的 id 缓存（id 取模定位，不做装箱）；id 冲突时按未命中处理，
     * 最坏退回"本帧不剔除"，只会更保守，不会错误隐藏实体。
     */
    private static final int CACHE_MASK = 1023;
    private static final Entry[] CACHE = new Entry[CACHE_MASK + 1];

    private static long lastFrameNanos;
    private static int frameChecks;

    private static long cachedRevision = Long.MIN_VALUE;
    private static boolean cachedEnabled;
    private static boolean cachedOcclusion;
    private static int cachedMinDistance;
    private static int cachedChecksPerFrame;
    private static int cachedConfirmFrames;

    private EntityOcclusionCulling()
    {
    }

    public static boolean enabled()
    {
        return XTweakConfigs.Features.ENTITY_RENDER_OPTIMIZATION.getBooleanValue();
    }

    /**
     * 遮挡剔除当前是否真的在工作（总开关 + 遮挡子项都开）。
     *
     * <p>物品实例化的「跳过可见性检查」会整段跳过 {@code EntityRenderer.shouldRender}，
     * 那正好是遮挡剔除唯一的判定入口；两项同时开时后者会完全失效，
     * 于是"省了 CPU 却少剔了一批实体"。所以那个开关在遮挡剔除生效时会自动让路。</p>
     */
    public static boolean isOcclusionActive()
    {
        return XTweakConfigs.Features.ENTITY_RENDER_OPTIMIZATION.getBooleanValue()
                && PersonalConfig.EntityRenderOptimization.OCCLUSION.getBooleanValue();
    }

    private static void refreshConfig()
    {
        final long revision = ConfigLiveUpdate.revision();

        if (revision == cachedRevision)
        {
            return;
        }

        cachedRevision = revision;
        cachedEnabled = XTweakConfigs.Features.ENTITY_RENDER_OPTIMIZATION.getBooleanValue();
        cachedOcclusion = PersonalConfig.EntityRenderOptimization.OCCLUSION.getBooleanValue();
        cachedMinDistance = PersonalConfig.EntityRenderOptimization.MIN_DISTANCE.getIntegerValue();
        cachedChecksPerFrame = PersonalConfig.EntityRenderOptimization.CHECKS_PER_FRAME.getIntegerValue();
        cachedConfirmFrames = PersonalConfig.EntityRenderOptimization.CONFIRM_FRAMES.getIntegerValue();
    }

    public static boolean isOccluded(Entity entity, double camX, double camY, double camZ)
    {
        refreshConfig();

        if (cachedEnabled == false || cachedOcclusion == false || entity == null)
        {
            return false;
        }

        final Minecraft minecraft = Minecraft.getInstance();
        final Level level = minecraft.level;

        if (level == null || entity == minecraft.player || entity.isCurrentlyGlowing())
        {
            return false;
        }

        final double targetX = entity.getX();
        final double targetY = entity.getY() + entity.getBbHeight() * 0.5D;
        final double targetZ = entity.getZ();
        final double dx = targetX - camX;
        final double dy = targetY - camY;
        final double dz = targetZ - camZ;
        final double distanceSq = dx * dx + dy * dy + dz * dz;

        if (distanceSq < (double) cachedMinDistance * cachedMinDistance)
        {
            return false;
        }

        final long now = System.nanoTime();

        if (now - lastFrameNanos > 5_000_000L)
        {
            lastFrameNanos = now;
            frameChecks = 0;
        }

        final Entry entry = entry(entity.getId());

        if (entry.checkedNanos != 0L && now - entry.checkedNanos < 30_000_000L)
        {
            return entry.occluded;
        }

        if (frameChecks >= cachedChecksPerFrame)
        {
            return entry.occluded;
        }

        frameChecks++;
        entry.checkedNanos = now;

        final boolean hit = level.clip(new ClipContext(
                new Vec3(camX, camY, camZ), new Vec3(targetX, targetY, targetZ),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity)).getType() == HitResult.Type.BLOCK;

        if (hit)
        {
            entry.hiddenFrames++;
        }
        else
        {
            entry.hiddenFrames = 0;
        }

        entry.occluded = entry.hiddenFrames >= cachedConfirmFrames;

        return entry.occluded;
    }

    private static Entry entry(int entityId)
    {
        final int index = entityId & CACHE_MASK;
        Entry entry = CACHE[index];

        if (entry == null)
        {
            entry = new Entry();
            entry.entityId = entityId;
            CACHE[index] = entry;
        }
        else if (entry.entityId != entityId)
        {
            entry.entityId = entityId;
            entry.hiddenFrames = 0;
            entry.occluded = false;
            entry.checkedNanos = 0L;
        }

        return entry;
    }

    public static void clear()
    {
        for (int i = 0; i < CACHE.length; ++i)
        {
            CACHE[i] = null;
        }

        lastFrameNanos = 0L;
        frameChecks = 0;
    }

    private static final class Entry
    {
        private int entityId = Integer.MIN_VALUE;
        private int hiddenFrames;
        private boolean occluded;
        private long checkedNanos;
    }
}
