package ink.xiuming.xtweak.feature;

import java.util.Set;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BlockEntityCulling
{
    public static final String FEATURE_ID = "blockEntityCulling";

    private static final double BOX_MARGIN = 1.0D;

    private static final Set<BlockEntityType<?>> INTERACTIVE_TYPES = Set.of(
            BlockEntityType.CHEST,
            BlockEntityType.TRAPPED_CHEST,
            BlockEntityType.ENDER_CHEST,
            BlockEntityType.BARREL,
            BlockEntityType.SHULKER_BOX,
            BlockEntityType.HOPPER,
            BlockEntityType.DISPENSER,
            BlockEntityType.DROPPER,
            BlockEntityType.FURNACE,
            BlockEntityType.BLAST_FURNACE,
            BlockEntityType.SMOKER,
            BlockEntityType.BREWING_STAND,
            BlockEntityType.ENCHANTING_TABLE,
            BlockEntityType.LECTERN,
            BlockEntityType.CRAFTER,
            BlockEntityType.CHISELED_BOOKSHELF,
            BlockEntityType.SHELF,
            BlockEntityType.VAULT,
            BlockEntityType.SIGN,
            BlockEntityType.HANGING_SIGN,
            BlockEntityType.BED,
            BlockEntityType.JUKEBOX,
            BlockEntityType.BELL,
            BlockEntityType.CAMPFIRE,
            BlockEntityType.BANNER,
            BlockEntityType.SKULL,
            BlockEntityType.DECORATED_POT,
            BlockEntityType.BEACON,
            BlockEntityType.CONDUIT,
            BlockEntityType.END_PORTAL,
            BlockEntityType.END_GATEWAY);

    private static Frustum frustum;

    private static double cameraX;
    private static double cameraY;
    private static double cameraZ;

    private static boolean cameraValid;

    private BlockEntityCulling()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BLOCK_ENTITY_CULLING.getBooleanValue();
    }

    public static void captureFrustum(Camera camera, Frustum currentFrustum)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (camera == null)
        {
            cameraValid = false;
            frustum = null;
            return;
        }

        Vec3 position = camera.position();
        cameraX = position.x;
        cameraY = position.y;
        cameraZ = position.z;
        frustum = currentFrustum;
        cameraValid = true;
    }

    public static boolean shouldCull(BlockEntityRenderState state)
    {
        if (isEnabled() == false)
        {
            return false;
        }

        if (state == null || cameraValid == false)
        {
            return false;
        }

        BlockPos pos = state.blockPos;

        if (pos == null)
        {
            return false;
        }

        if (PersonalConfig.BlockEntityCulling.SKIP_SPECIAL.getBooleanValue()
                && (state.blockEntityType == null || isInteractive(state.blockEntityType)))
        {
            return false;
        }

        int range = PersonalConfig.BlockEntityCulling.DISTANCE.getIntegerValue();
        double dx = (pos.getX() + 0.5D) - cameraX;
        double dy = (pos.getY() + 0.5D) - cameraY;
        double dz = (pos.getZ() + 0.5D) - cameraZ;

        if (dx * dx + dy * dy + dz * dz > (double) range * (double) range)
        {
            return true;
        }

        Frustum currentFrustum = frustum;

        if (currentFrustum != null)
        {
            AABB box = new AABB(
                    pos.getX() - BOX_MARGIN, pos.getY() - BOX_MARGIN, pos.getZ() - BOX_MARGIN,
                    pos.getX() + 1.0D + BOX_MARGIN, pos.getY() + 1.0D + BOX_MARGIN,
                    pos.getZ() + 1.0D + BOX_MARGIN);

            if (currentFrustum.isVisible(box) == false)
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isInteractive(BlockEntityType<?> type)
    {
        if (type == null)
        {
            return false;
        }

        return INTERACTIVE_TYPES.contains(type);
    }
}
