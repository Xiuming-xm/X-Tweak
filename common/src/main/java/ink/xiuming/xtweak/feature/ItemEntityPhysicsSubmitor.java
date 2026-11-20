package ink.xiuming.xtweak.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;

public final class ItemEntityPhysicsSubmitor
{
    private static final double RANDOM_Y_OFFSET_SCALE = 0.05 / (Math.PI * 2);

    private static final float BLOCK_Y_OFFSET = -0.2F;

    private static final float BLOCK_Z_OFFSET = -0.08F;

    private static final float FLAT_OFFSET_Z = -0.04F;

    private static final float FLAT_OFFSET_Z_WITH_EXTRA = -0.14F;

    private static final float FLAT_STACK_STEP_Z = 0.09375F;

    private ItemEntityPhysicsSubmitor()
    {
    }

    public static boolean submit(ItemEntityRenderState state, PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera, RandomSource rand)
    {
        if (state.ageInTicks < 1.0F)
        {
            return false;
        }

        if ((state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return false;
        }

        ItemEntityPhysicsRenderState ext = (ItemEntityPhysicsRenderState) (Object) state;

        if (ext.isPhysicsApplied() == false)
        {
            return false;
        }

        pose.pushPose();

        try
        {
            rand.setSeed(state.seed);

            int modelCount = DropStyleManager.getModelCount(state.count);

            boolean isBlockLike = ext.isBlock();

            AABB box = state.item.getModelBoundingBox();
            float boxSizeX = (float) box.getXsize();
            float boxSizeY = (float) box.getYsize();
            float boxSizeZ = (float) box.getZsize();

            pose.mulPose(Axis.XP.rotation((float) Math.PI / 2));

            pose.mulPose(Axis.ZP.rotation(ext.getYRot()));

            if (state.ageInTicks != 0.0F)
            {
                if (isBlockLike)
                {
                    pose.translate(0.0F, BLOCK_Y_OFFSET, BLOCK_Z_OFFSET);
                }
                else if (ext.hasAdditionalOffset())
                {
                    pose.translate(0.0F, 0.0F, FLAT_OFFSET_Z_WITH_EXTRA - state.bobOffset * RANDOM_Y_OFFSET_SCALE);
                }
                else
                {
                    pose.translate(0.0F, 0.0F, FLAT_OFFSET_Z - state.bobOffset * RANDOM_Y_OFFSET_SCALE);
                }

                if (isBlockLike)
                {
                    pose.translate(0.0F, boxSizeY, 0.0F);
                }

                pose.mulPose(Axis.YP.rotation(ext.getXRot()));

                if (isBlockLike)
                {
                    pose.translate(0.0F, -boxSizeY, 0.0F);
                }
            }

            if (isBlockLike == false)
            {
                float stackOffsetX = 0.0F;
                float stackOffsetY = 0.0F;
                float stackOffsetZ = -FLAT_STACK_STEP_Z * (modelCount - 1) * 0.5F;
                pose.translate(stackOffsetX, stackOffsetY, stackOffsetZ);
            }

            float scaleX = boxSizeX;
            float scaleY = boxSizeY;
            float scaleZ = boxSizeZ;

            for (int index = 0; index < modelCount; ++index)
            {
                pose.pushPose();

                try
                {
                    if (index > 0 && isBlockLike)
                    {
                        float offsetX = (rand.nextFloat() * 2.0F - 1.0F) * scaleX;
                        float offsetY = (rand.nextFloat() * 2.0F - 1.0F) * scaleY;
                        float offsetZ = (rand.nextFloat() * 2.0F - 1.0F) * scaleZ;
                        pose.translate(offsetX, offsetY, offsetZ);
                    }

                    state.item.submit(pose, collector, state.lightCoords,
                            OverlayTexture.NO_OVERLAY, state.outlineColor);
                }
                finally
                {
                    pose.popPose();
                }

                if (isBlockLike == false)
                {
                    pose.translate(0.0F, 0.0F, FLAT_STACK_STEP_Z * scaleZ);
                }
            }
        }
        finally
        {
            pose.popPose();
        }

        return true;
    }
}
