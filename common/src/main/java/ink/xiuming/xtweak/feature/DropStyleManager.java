package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.DropPhysicsEntityAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

public final class DropStyleManager
{
    private static volatile boolean iteminstancingGpuPhysics;

    public static boolean isItemInstancingGpuPhysics()
    {
        return iteminstancingGpuPhysics;
    }

    public static void setItemInstancingGpuPhysics(boolean active)
    {
        iteminstancingGpuPhysics = active;
    }

    public static int getModelCount(int count)
    {
        if (count > 48)
        {
            return 5;
        }

        if (count > 32)
        {
            return 4;
        }

        if (count > 16)
        {
            return 3;
        }

        if (count > 1)
        {
            return 2;
        }

        return 1;
    }

    private DropStyleManager()
    {
    }


    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ITEM_ENTITY_STYLE.getBooleanValue();
    }

    /** 关闭「掉落物形式」时返回 null，表示不对掉落物做任何样式处理。 */
    public static ConfigEnums.DropStyleMode getMode()
    {
        if (isEnabled() == false)
        {
            return null;
        }

        Object value = PersonalConfig.ItemEntityStyle.MODE.getOptionListValue();

        return value instanceof ConfigEnums.DropStyleMode mode
                ? mode
                : ConfigEnums.DropStyleMode.PHYSICS;
    }

    /** 物理模式（含合并实例）：两者都用同一套物理姿态，区别在是否交给实例化管线合批。 */
    public static boolean isPhysicsMode()
    {
        ConfigEnums.DropStyleMode mode = getMode();
        return mode == ConfigEnums.DropStyleMode.PHYSICS || mode == ConfigEnums.DropStyleMode.PHYSICS_MERGED;
    }

    /** 合并实例模式：物理姿态 + 实例化合批。 */
    public static boolean isMergedPhysicsMode()
    {
        return getMode() == ConfigEnums.DropStyleMode.PHYSICS_MERGED;
    }

    public static boolean isFlat2DMode()
    {
        return getMode() == ConfigEnums.DropStyleMode.FLAT_2D;
    }

    public static boolean isRenderPaused()
    {
        return Minecraft.getInstance().isPaused();
    }


    public static boolean isOldRotation()
    {
        return PersonalConfig.ItemEntityStyle.OLD_ROTATION.getBooleanValue();
    }

    public static float getRotateSpeed()
    {
        return (float) PersonalConfig.ItemEntityStyle.ROTATE_SPEED.getDoubleValue();
    }

    public static float getAirRotateMultiplier()
    {
        return (float) PersonalConfig.ItemEntityStyle.AIR_ROTATE_MULTIPLIER.getDoubleValue();
    }

    public static boolean requiresAdditionalOffset(Level level, BlockPos pos)
    {
        if (level == null || pos == null)
        {
            return false;
        }

        return isOffsetBlock(level.getBlockState(pos))
                || isOffsetBlock(level.getBlockState(pos.below()));
    }

    private static final List<String> OFFSET_BLOCK_IDS = List.of(
            "minecraft:snow",
            "minecraft:soul_sand",
            "minecraft:mud");

    private static boolean isOffsetBlock(net.minecraft.world.level.block.state.BlockState state)
    {
        if (state == null || state.isAir())
        {
            return false;
        }

        if (state.is(net.minecraft.world.level.block.Blocks.SNOW)
                || state.is(net.minecraft.world.level.block.Blocks.SOUL_SAND)
                || state.is(net.minecraft.world.level.block.Blocks.MUD))
        {
            return true;
        }

        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

        return OFFSET_BLOCK_IDS.contains(id);
    }


    public static void calculateRotation(ItemEntity entity, net.minecraft.client.renderer.entity.state.ItemEntityRenderState state)
    {
        if (entity == null || (state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        float rotateBy = minecraft.getDeltaTracker().getRealtimeDeltaTicks()
                * BASE_ROTATE_MULTIPLIER
                * getRotateSpeed();

        if (minecraft.isPaused())
        {
            rotateBy = 0.0F;
        }

        Vec3 motionMultiplier = ((DropPhysicsEntityAccessor) entity).xtweak$getStuckSpeedMultiplier();

        if (motionMultiplier != null && motionMultiplier.lengthSqr() > 0.0D)
        {
            rotateBy *= motionMultiplier.x * 0.2;
        }

        boolean gui3d = ((ItemEntityPhysicsRenderState) (Object) state).isBlock();

        if (gui3d)
        {
            if (entity.onGround() == false)
            {
                rotateBy *= getAirRotateMultiplier();

                Fluid fluid = calculateFluid(entity);
                if (fluid == null)
                {
                    fluid = calculateFluid(entity, true);
                }

                if (fluid != null)
                {
                    rotateBy /= (1.0F + getViscosity(fluid, entity.level()));
                }

                entity.setXRot(entity.getXRot() + rotateBy);
            }
            else if (isOldRotation())
            {
                for (int side = 0; side < 4; side++)
                {
                    double rotation = side * 90;
                    double range = 5;

                    if (entity.getXRot() > rotation - range && entity.getXRot() < rotation + range)
                    {
                        entity.setXRot((float) rotation);
                    }
                }

                if (entity.getXRot() != 0 && entity.getXRot() != 90
                        && entity.getXRot() != 180 && entity.getXRot() != 270)
                {
                    double abstand0 = Math.abs(entity.getXRot());
                    double abstand90 = Math.abs(entity.getXRot() - 90);
                    double abstand180 = Math.abs(entity.getXRot() - 180);
                    double abstand270 = Math.abs(entity.getXRot() - 270);

                    if (abstand0 <= abstand90 && abstand0 <= abstand180 && abstand0 <= abstand270)
                    {
                        if (entity.getXRot() < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }

                    if (abstand90 < abstand0 && abstand90 <= abstand180 && abstand90 <= abstand270)
                    {
                        if (entity.getXRot() - 90 < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }

                    if (abstand180 < abstand90 && abstand180 < abstand0 && abstand180 <= abstand270)
                    {
                        if (entity.getXRot() - 180 < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }

                    if (abstand270 < abstand90 && abstand270 < abstand180 && abstand270 < abstand0)
                    {
                        if (entity.getXRot() - 270 < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }
                }
            }
        }
        else if (Double.isNaN(entity.getX()) == false
                && Double.isNaN(entity.getY()) == false
                && Double.isNaN(entity.getZ()) == false
                && entity.level() != null)
        {
            if (entity.onGround())
            {
                entity.setXRot(0.0F);
            }
            else
            {
                rotateBy *= getAirRotateMultiplier();

                Fluid fluid = calculateFluid(entity);
                if (fluid != null)
                {
                    rotateBy /= (1.0F + getViscosity(fluid, entity.level()));
                }

                entity.setXRot(entity.getXRot() + rotateBy);
            }
        }
    }

    public static Fluid calculateFluid(ItemEntity item, boolean below)
    {
        if (item.level() == null)
        {
            return null;
        }

        BlockPos pos = item.blockPosition();
        if (below)
        {
            pos = pos.below();
        }

        FluidState state = item.level().getFluidState(pos);
        Fluid fluid = state.getType();

        if (fluid == null || fluid.getTickDelay(item.level()) == 0)
        {
            return null;
        }

        if (below)
        {
            return fluid;
        }

        double filled = state.getHeight(item.level(), pos);

        if (item.position().y - pos.getY() - 0.2D <= filled)
        {
            return fluid;
        }

        return null;
    }

    public static Fluid calculateFluid(ItemEntity item)
    {
        return calculateFluid(item, false);
    }

    public static float getViscosity(Fluid fluid, Level level)
    {
        if (fluid == null)
        {
            return 0.0F;
        }

        if (fluid.isSame(net.minecraft.world.level.material.Fluids.WATER)
                || fluid.isSame(net.minecraft.world.level.material.Fluids.FLOWING_WATER))
        {
            return 1.0F;
        }

        if (fluid.isSame(net.minecraft.world.level.material.Fluids.LAVA)
                || fluid.isSame(net.minecraft.world.level.material.Fluids.FLOWING_LAVA))
        {
            return 3.0F;
        }

        return WATER_VISCOSITY_DIVISOR;
    }

    private static final float BASE_ROTATE_MULTIPLIER = 0.25F;

    private static final float WATER_VISCOSITY_DIVISOR = 0.5F;


    public static boolean shouldHideItemSides()
    {
        return isFlat2DMode() && PersonalConfig.ItemEntityStyle.RENDER_SIDES.getBooleanValue() == false;
    }

    public static boolean shouldCastShadows()
    {
        return PersonalConfig.ItemEntityStyle.CAST_SHADOWS.getBooleanValue();
    }

    public static boolean shouldAffect3DModels()
    {
        return PersonalConfig.ItemEntityStyle.AFFECT_3D_MODELS.getBooleanValue();
    }

    public static List<BakedQuad> flattenQuads(List<BakedQuad> quads, net.minecraft.world.item.ItemDisplayContext displayContext)
    {
        if (shouldHideItemSides() == false
                || displayContext != net.minecraft.world.item.ItemDisplayContext.GROUND
                || quads == null
                || quads.isEmpty())
        {
            return quads;
        }

        List<BakedQuad> flattened = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads)
        {
            if (quad.direction() == Direction.SOUTH)
            {
                flattened.add(quad);
            }
        }

        return flattened.isEmpty() ? quads : flattened;
    }
}
