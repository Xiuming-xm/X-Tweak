package ink.xiuming.xtweak.feature.litematica.preview.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat.IndexType;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup.TextureAndSampler;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class CustomVertexConsumerProvider extends BufferSource {
   private RenderTarget framebuffer;

   protected CustomVertexConsumerProvider(BufferSource delegate) {
      super(delegate.sharedBuffer, delegate.fixedBuffers);
   }

   public void setFramebuffer(RenderTarget framebuffer) {
      this.framebuffer = framebuffer;
   }

   protected void endBatch(RenderType renderType, BufferBuilder builder) {
      if (this.framebuffer != null) {
         MeshData meshData = builder.build();
         if (meshData != null) {
            if (renderType.sortOnUpload()) {
               ByteBufferBuilder byteBufferBuilder = this.fixedBuffers.getOrDefault(renderType, this.sharedBuffer);
               meshData.sortQuads(byteBufferBuilder, RenderSystem.getProjectionType().vertexSorting());
            }

            Matrix4fStack matrix4fStack = RenderSystem.getModelViewStack();
            Consumer<Matrix4fStack> consumer = renderType.state.layeringTransform.getModifier();
            if (consumer != null) {
               matrix4fStack.pushMatrix();
               consumer.accept(matrix4fStack);
            }

            GpuBufferSlice gpuBufferSlice = RenderSystem.getDynamicUniforms()
               .writeTransform(
                  RenderSystem.getModelViewMatrix(), new Vector4f(1.0F, 1.0F, 1.0F, 1.0F), new Vector3f(), renderType.state.textureTransform.getMatrix()
               );
            Map<String, TextureAndSampler> map = renderType.state.getTextures();
            MeshData var6 = meshData;

            try {
               GpuBuffer gpuBuffer = renderType.state.pipeline.getVertexFormat().uploadImmediateVertexBuffer(meshData.vertexBuffer());
               GpuBuffer gpuBuffer2;
               IndexType indexType;
               if (meshData.indexBuffer() == null) {
                  AutoStorageIndexBuffer autoStorageIndexBuffer = RenderSystem.getSequentialBuffer(meshData.drawState().mode());
                  gpuBuffer2 = autoStorageIndexBuffer.getBuffer(meshData.drawState().indexCount());
                  indexType = autoStorageIndexBuffer.type();
               } else {
                  gpuBuffer2 = renderType.state.pipeline.getVertexFormat().uploadImmediateIndexBuffer(meshData.indexBuffer());
                  indexType = meshData.drawState().indexType();
               }

               RenderTarget renderTarget = this.framebuffer;
               GpuTextureView gpuTextureView = RenderSystem.outputColorTextureOverride != null
                  ? RenderSystem.outputColorTextureOverride
                  : renderTarget.getColorTextureView();
               GpuTextureView gpuTextureView2 = renderTarget.useDepth
                  ? (RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : renderTarget.getDepthTextureView())
                  : null;
               RenderPass renderPass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(() -> "Immediate draw for SchematicPreview", gpuTextureView, OptionalInt.empty(), gpuTextureView2, OptionalDouble.empty());

               try {
                  renderPass.setPipeline(renderType.state.pipeline);
                  ScissorState scissorState = RenderSystem.getScissorStateForRenderTypeDraws();
                  if (scissorState.enabled()) {
                     renderPass.enableScissor(
                        scissorState.x(), scissorState.y(), scissorState.width(), scissorState.height()
                     );
                  }

                  RenderSystem.bindDefaultUniforms(renderPass);
                  renderPass.setUniform("DynamicTransforms", gpuBufferSlice);
                  renderPass.setVertexBuffer(0, gpuBuffer);

                  for (Entry<String, TextureAndSampler> entry : map.entrySet()) {
                     renderPass.bindTexture(entry.getKey(), entry.getValue().textureView(), entry.getValue().sampler());
                  }

                  renderPass.setIndexBuffer(gpuBuffer2, indexType);
                  renderPass.drawIndexed(0, 0, meshData.drawState().indexCount(), 1);
               } catch (Throwable var21) {
                  if (renderPass != null) {
                     try {
                        renderPass.close();
                     } catch (Throwable var201) {
                        var21.addSuppressed(var201);
                     }
                  }

                  throw var21;
               }

               if (renderPass != null) {
                  renderPass.close();
               }
            } catch (Throwable var22) {
               if (meshData != null) {
                  try {
                     var6.close();
                  } catch (Throwable var19) {
                     var22.addSuppressed(var19);
                  }
               }

               throw var22;
            }

            if (meshData != null) {
               meshData.close();
            }

            if (consumer != null) {
               matrix4fStack.popMatrix();
            }
         }

         if (renderType.equals(this.lastSharedType)) {
            this.lastSharedType = null;
         }
      }
   }
}
