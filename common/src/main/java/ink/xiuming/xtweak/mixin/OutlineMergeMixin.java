package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MergedBlockOutlines;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

@Mixin(LevelRenderer.class)
public abstract class OutlineMergeMixin
{
    @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
    private void xtweak$mergedBlockOutlines(PoseStack poseStack,
                                         VertexConsumer vertexConsumer,
                                         double camX, double camY, double camZ,
                                         BlockOutlineRenderState renderState,
                                         int color,
                                         float lineWidth,
                                         CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MERGED_BLOCK_OUTLINES.getBooleanValue() == false)
        {
            return;
        }

        final boolean debugShapes = SharedConstants.DEBUG_SHAPES;

        if (debugShapes && PersonalConfig.MergedBlockOutlines.ONLY_WHEN_SELECTED.getBooleanValue())
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;

        if (level == null)
        {
            return;
        }

        BlockPos pos = renderState.pos();
        BlockState state = level.getBlockState(pos);
        Entity camera = minecraft.getCameraEntity();
        CollisionContext ctx = (camera != null) ? CollisionContext.of(camera) : CollisionContext.empty();
        VoxelShape merged = MergedBlockOutlines.getMergedShape(level, renderState, state, ctx);

        if (merged == null || merged.isEmpty())
        {
            return;
        }

        final double offsetX = pos.getX() - camX;
        final double offsetY = pos.getY() - camY;
        final double offsetZ = pos.getZ() - camZ;

        if (debugShapes)
        {
            ShapeRenderer.renderShape(poseStack, vertexConsumer, merged, offsetX, offsetY, offsetZ,
                    ARGB.colorFromFloat(1.0F, 1.0F, 1.0F, 1.0F), lineWidth);

            VoxelShape collisionShape = renderState.collisionShape();

            if (collisionShape != null)
            {
                ShapeRenderer.renderShape(poseStack, vertexConsumer, collisionShape, offsetX, offsetY, offsetZ,
                        ARGB.colorFromFloat(0.4F, 0.0F, 0.0F, 0.0F), lineWidth);
            }

            VoxelShape occlusionShape = renderState.occlusionShape();

            if (occlusionShape != null)
            {
                ShapeRenderer.renderShape(poseStack, vertexConsumer, occlusionShape, offsetX, offsetY, offsetZ,
                        ARGB.colorFromFloat(0.4F, 0.0F, 1.0F, 0.0F), lineWidth);
            }

            VoxelShape interactionShape = renderState.interactionShape();

            if (interactionShape != null)
            {
                ShapeRenderer.renderShape(poseStack, vertexConsumer, interactionShape, offsetX, offsetY, offsetZ,
                        ARGB.colorFromFloat(0.4F, 0.0F, 0.0F, 1.0F), lineWidth);
            }
        }
        else
        {
            ShapeRenderer.renderShape(poseStack, vertexConsumer, merged, offsetX, offsetY, offsetZ, color, lineWidth);
        }

        ci.cancel();
    }
}
