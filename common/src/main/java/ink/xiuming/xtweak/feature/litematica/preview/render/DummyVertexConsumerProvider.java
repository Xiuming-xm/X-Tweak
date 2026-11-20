package ink.xiuming.xtweak.feature.litematica.preview.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.Object2ObjectSortedMaps;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

public class DummyVertexConsumerProvider extends BufferSource {
   public static final VertexConsumer DUMMY_VERTEX_CONSUMER = new VertexConsumer() {
      public VertexConsumer addVertex(float x, float y, float z) {
         return this;
      }

      public VertexConsumer setColor(int red, int green, int blue, int alpha) {
         return this;
      }

      public VertexConsumer setColor(int i) {
         return this;
      }

      public VertexConsumer setUv(float u, float v) {
         return this;
      }

      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      public VertexConsumer setNormal(float x, float y, float z) {
         return this;
      }

      public VertexConsumer setLineWidth(float f) {
         return this;
      }
   };
   public static final ByteBufferBuilder EMPTY_BUFFER_ALLOCATOR = ByteBufferBuilder.exactlySized(8);

   public DummyVertexConsumerProvider() {
      super(EMPTY_BUFFER_ALLOCATOR, Object2ObjectSortedMaps.emptyMap());
   }

   public VertexConsumer getBuffer(RenderType layer) {
      return DUMMY_VERTEX_CONSUMER;
   }

   protected void endBatch(RenderType layer, BufferBuilder builder) {
      this.lastSharedType = null;
   }
}
