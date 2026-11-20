package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

public final class RenderDetailBudget
{
    private static long cachedRevision = Long.MIN_VALUE;
    private static boolean cachedEnabled;
    private static int cachedNameTagDistance;
    private static int cachedShadowDistance;
    private static int cachedParticleLimit;

    private RenderDetailBudget()
    {
    }

    /** 配置变化（revision 变更）时才重新读取，避免每个实体每帧重复取配置。 */
    private static void refreshConfig()
    {
        final long revision = ConfigLiveUpdate.revision();

        if (revision == cachedRevision)
        {
            return;
        }

        cachedRevision = revision;
        cachedEnabled = XTweakConfigs.Features.ENTITY_RENDER_OPTIMIZATION.getBooleanValue();
        cachedNameTagDistance = PersonalConfig.EntityRenderOptimization.NAMETAG_DISTANCE.getIntegerValue();
        cachedShadowDistance = PersonalConfig.EntityRenderOptimization.SHADOW_DISTANCE.getIntegerValue();
        cachedParticleLimit = PersonalConfig.EntityRenderOptimization.PARTICLE_LIMIT.getIntegerValue();
    }

    public static void trim(Entity entity, EntityRenderState state)
    {
        refreshConfig();

        if (cachedEnabled == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Entity camera = minecraft.getCameraEntity();

        if (camera == null || entity == camera)
        {
            return;
        }

        final double distanceSq = entity.distanceToSqr(camera);
        final int nameTagDistance = cachedNameTagDistance;

        if (nameTagDistance > 0 && state.nameTag != null && distanceSq > (double) nameTagDistance * nameTagDistance)
        {
            state.nameTag = null;
            state.nameTagAttachment = null;
        }

        final int shadowDistance = cachedShadowDistance;

        if (shadowDistance > 0 && distanceSq > (double) shadowDistance * shadowDistance)
        {
            state.shadowRadius = 0.0F;
            state.shadowPieces.clear();
        }
    }

    /**
     * 粒子软上限：粒子总数超过配置值后，只放弃远处（>8 格）的新粒子，近处特效不受影响。
     */
    public static boolean shouldSkipParticle(int liveParticleCount, double x, double y, double z)
    {
        refreshConfig();

        if (cachedEnabled == false)
        {
            return false;
        }

        final int limit = cachedParticleLimit;

        if (limit <= 0)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Entity camera = minecraft.getCameraEntity();

        if (camera == null)
        {
            return false;
        }

        final double dx = x - camera.getX();
        final double dy = y - camera.getY();
        final double dz = z - camera.getZ();

        if (dx * dx + dy * dy + dz * dz <= 64.0D)
        {
            return false;
        }

        return liveParticleCount >= limit;
    }

}
