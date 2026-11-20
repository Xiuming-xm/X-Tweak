package ink.xiuming.xtweak.feature.litematica.preview.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderPass.Draw;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.ByteBufferBuilder.Result;
import com.mojang.blaze3d.vertex.MeshData.SortState;
import com.mojang.blaze3d.vertex.VertexFormat.IndexType;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import fi.dy.masa.litematica.render.schematic.IBufferBuilderPatch;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.DynamicUniforms.ChunkSectionInfo;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.SectionBuffers;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview;

public class SchematicPreviewRenderer implements AutoCloseable {
   private final WorldSchematicWrapper world;
   private final BlockRenderDispatcher blockRenderManager;
   private final BlockEntityRenderDispatcher blockEntityRenderManager;
   private final SubmitNodeStorage orderedRenderCommandQueue;
   private final CustomVertexConsumerProvider customVertexConsumerProvider;
   private final FeatureRenderDispatcher renderDispatcher;
   private final List<SchematicPreviewRenderer.ChunkEntry> chunks = new ArrayList<>();
   private final Vector3f pos = new Vector3f(Float.MIN_VALUE, Float.MIN_VALUE, Float.MIN_VALUE);
   private ChunkPos chunkPos = new ChunkPos(Integer.MIN_VALUE, Integer.MIN_VALUE);
   private CameraRenderState cameraRenderState;
   private boolean updated;
   private boolean canceled;
   private RenderTarget target;

   public SchematicPreviewRenderer(Minecraft mc) {
      this.world = new WorldSchematicWrapper(mc);
      this.blockRenderManager = mc.getBlockRenderer();
      this.blockEntityRenderManager = mc.getBlockEntityRenderDispatcher();
      this.orderedRenderCommandQueue = new SubmitNodeStorage();
      this.customVertexConsumerProvider = new CustomVertexConsumerProvider(mc.renderBuffers().bufferSource());
      this.renderDispatcher = new FeatureRenderDispatcher(
         this.orderedRenderCommandQueue,
         this.blockRenderManager,
         this.customVertexConsumerProvider,
         mc.getAtlasManager(),
         new DummyOutlineVertexConsumerProvider(),
         new DummyVertexConsumerProvider(),
         mc.font
      );
   }

   public void setup(LitematicaSchematic schematic) {
      this.close();
      this.world.setSchematic(schematic);
      int height = this.world.getSize().getY();
      int chunksX = this.world.getSize().getX() >>> 4;
      int chunksZ = this.world.getSize().getZ() >>> 4;

      for (int chunkX = 0; chunkX <= chunksX; chunkX++) {
         for (int chunkZ = 0; chunkZ <= chunksZ; chunkZ++) {
            ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
            this.chunks
               .add(
                  new SchematicPreviewRenderer.ChunkEntry(
                     chunkPos,
                     CompletableFuture.supplyAsync(
                        () -> {
                           RandomSource random = new SingleThreadedRandomSource(0L);
                           SchematicPreviewRenderer.BuiltChunk chunk = new SchematicPreviewRenderer.BuiltChunk();
                           PoseStack matrices = new PoseStack();
                           MutableBlockPos worldPos = new MutableBlockPos();
                           int chunkStartX = chunkPos.getMinBlockX();
                           int chunkStartZ = chunkPos.getMinBlockZ();
                           int chunkEndX = chunkStartX + 16;
                           int chunkEndZ = chunkStartZ + 16;

                           for (int y = 0; y < height; y++) {
                              for (int z = chunkStartZ; z < chunkEndZ; z++) {
                                 for (int x = chunkStartX; x < chunkEndX; x++) {
                                    if (this.canceled) {
                                       chunk.close();
                                       return null;
                                    }

                                    worldPos.set(x, y, z);
                                    BlockState state = this.world.getBlockState(worldPos);
                                    FluidState fluid = state.getFluidState();
                                    boolean renderFluid = !fluid.isEmpty();
                                    boolean renderBlock = state.getRenderShape() == RenderShape.MODEL;
                                    if (renderFluid || renderBlock) {
                                       matrices.pushPose();
                                       matrices.translate(worldPos.getX() & 15, worldPos.getY(), worldPos.getZ() & 15);
                                       if (renderFluid) {
                                          ChunkSectionLayer layer = ItemBlockRenderTypes.getRenderLayer(fluid);
                                          BufferBuilder builder = chunk.getBuilderByLayer(layer);
                                          ((IBufferBuilderPatch)builder).litematica$setOffsetY(worldPos.getY() >> 4 << 4);
                                          this.blockRenderManager.renderLiquid(worldPos, this.world, builder, state, fluid);
                                          ((IBufferBuilderPatch)builder).litematica$setOffsetY(0.0F);
                                       }

                                       if (renderBlock) {
                                          ChunkSectionLayer layer = ItemBlockRenderTypes.getChunkRenderType(state);
                                          BufferBuilder builder = chunk.getBuilderByLayer(layer);
                                          this.blockRenderManager
                                             .getModelRenderer()
                                             .tesselateWithAO(
                                                this.world,
                                                this.blockRenderManager.getBlockModel(state).collectParts(random),
                                                state,
                                                worldPos,
                                                matrices,
                                                builder,
                                                true,
                                                OverlayTexture.NO_OVERLAY
                                             );
                                       }

                                       matrices.popPose();
                                    }
                                 }
                              }
                           }

                           return chunk;
                        }
                     )
                  )
               );
         }
      }
   }

   public void prepareRender(CameraRenderState cameraRenderState, RenderTarget target) {
      this.cameraRenderState = cameraRenderState;
      this.target = target;
      this.updated = !this.pos
         .equals(
            (float)cameraRenderState.pos.x, (float)cameraRenderState.pos.y, (float)cameraRenderState.pos.z
         );
      if (this.updated) {
         this.pos.set(cameraRenderState.pos.x, cameraRenderState.pos.y, cameraRenderState.pos.z);
         ChunkPos chunkPos = new ChunkPos(
            Mth.floor(cameraRenderState.pos.x) >> 4, Mth.floor(cameraRenderState.pos.z) >> 4
         );
         if (!this.chunkPos.equals(chunkPos)) {
            this.chunkPos = chunkPos;
            this.chunks
               .sort(
                  Comparator.comparingInt(
                     chunk -> -(Math.abs(chunk.pos.x - chunkPos.x) + Math.abs(chunk.pos.z - chunkPos.z))
                  )
               );
         }
      }
   }

   private ChunkSectionsToRender prepareChunks() {
      Iterator<SchematicPreviewRenderer.ChunkEntry> chunkIterator = this.chunks.iterator();
      EnumMap<ChunkSectionLayer, List<Draw<GpuBufferSlice[]>>> enumMap = new EnumMap<>(ChunkSectionLayer.class);
      int i = 0;

      for (ChunkSectionLayer chunkSectionLayer : ChunkSectionLayer.values()) {
         enumMap.put(chunkSectionLayer, new ArrayList<>());
      }

      List<ChunkSectionInfo> list = new ArrayList<>();
      GpuTextureView gpuTextureView = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
      int j = gpuTextureView.getWidth(0);
      int k = gpuTextureView.getHeight(0);

      while (chunkIterator.hasNext()) {
         SchematicPreviewRenderer.ChunkEntry chunk = chunkIterator.next();
         if (chunk.future.isDone()) {
            SchematicPreviewRenderer.BuiltChunk built = chunk.future.join();
            if (built != null) {
               VertexSorting vertexSorter = VertexSorting.byDistance(
                  this.pos.x - chunk.pos().getMinBlockX(), this.pos.y, this.pos.z - chunk.pos().getMinBlockZ()
               );
               int m = -1;

               for (ChunkSectionLayer chunkSectionLayer2 : ChunkSectionLayer.values()) {
                  built.uploadBuffer(chunkSectionLayer2, vertexSorter);
                  if (this.updated) {
                     built.resortTransparent(chunkSectionLayer2, vertexSorter);
                  }

                  SectionBuffers sectionBuffers = built.buffers.get(chunkSectionLayer2);
                  if (sectionBuffers != null) {
                     if (m == -1) {
                        m = list.size();
                        list.add(
                           new ChunkSectionInfo(
                              new Matrix4f(RenderSystem.getModelViewMatrix()), chunk.pos().getMinBlockX(), 0, chunk.pos().getMinBlockZ(), 1.0F, j, k
                           )
                        );
                     }

                     GpuBuffer gpuBuffer;
                     IndexType indexType;
                     if (sectionBuffers.getIndexBuffer() == null) {
                        if (sectionBuffers.getIndexCount() > i) {
                           i = sectionBuffers.getIndexCount();
                        }

                        gpuBuffer = null;
                        indexType = null;
                     } else {
                        gpuBuffer = sectionBuffers.getIndexBuffer();
                        indexType = sectionBuffers.getIndexType();
                     }

                     int finalM = m;
                     enumMap.get(chunkSectionLayer2)
                        .add(
                           new Draw<GpuBufferSlice[]>(
                              0,
                              sectionBuffers.getVertexBuffer(),
                              gpuBuffer,
                              indexType,
                              0,
                              sectionBuffers.getIndexCount(),
                              (GpuBufferSlice[] gpuBufferSlicesx, RenderPass.UniformUploader uniformUploader) -> uniformUploader.upload("ChunkSection", gpuBufferSlicesx[finalM])
                           )
                        );
                  }
               }
            }
         }
      }

      GpuBufferSlice[] gpuBufferSlices = RenderSystem.getDynamicUniforms().writeChunkSections(list.toArray(new ChunkSectionInfo[0]));
      return new ChunkSectionsToRender(gpuTextureView, enumMap, i, gpuBufferSlices);
   }

   private void renderChunkSectionsLayer(ChunkSectionsToRender chunks, ChunkSectionLayerGroup group) {
      AutoStorageIndexBuffer autoStorageIndexBuffer = RenderSystem.getSequentialBuffer(Mode.QUADS);
      GpuBuffer gpuBuffer = chunks.maxIndicesRequired() == 0 ? null : autoStorageIndexBuffer.getBuffer(chunks.maxIndicesRequired());
      IndexType indexType = chunks.maxIndicesRequired() == 0 ? null : autoStorageIndexBuffer.type();
      ChunkSectionLayer[] chunkSectionLayers = group.layers();
      Minecraft minecraft = Minecraft.getInstance();
      RenderPass renderPass = RenderSystem.getDevice()
         .createCommandEncoder()
         .createRenderPass(
            () -> "Section layers for " + group.label(),
            this.target.getColorTextureView(),
            OptionalInt.empty(),
            this.target.getDepthTextureView(),
            OptionalDouble.empty()
         );

      try {
         RenderSystem.bindDefaultUniforms(renderPass);
         renderPass.bindTexture("Sampler2", minecraft.gameRenderer.lightTexture().getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));

         for (ChunkSectionLayer chunkSectionLayer : chunkSectionLayers) {
            List<Draw<GpuBufferSlice[]>> list = (List<Draw<GpuBufferSlice[]>>)chunks.drawsPerLayer().get(chunkSectionLayer);
            if (!list.isEmpty()) {
               if (chunkSectionLayer == ChunkSectionLayer.TRANSLUCENT) {
                  list = list.reversed();
               }

               renderPass.setPipeline(chunkSectionLayer.pipeline());
               renderPass.bindTexture("Sampler0", chunks.textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
               renderPass.drawMultipleIndexed(list, gpuBuffer, indexType, List.of("ChunkSection"), chunks.chunkSectionInfos());
            }
         }
      } catch (Throwable var15) {
         if (renderPass != null) {
            try {
               renderPass.close();
            } catch (Throwable var14) {
               var15.addSuppressed(var14);
            }
         }

         throw var15;
      }

      if (renderPass != null) {
         renderPass.close();
      }
   }

   public void renderBlocks() {
      ChunkSectionsToRender chunkSectionsToRender = this.prepareChunks();
      this.renderChunkSectionsLayer(chunkSectionsToRender, ChunkSectionLayerGroup.OPAQUE);
      this.renderChunkSectionsLayer(chunkSectionsToRender, ChunkSectionLayerGroup.TRANSLUCENT);
      this.renderChunkSectionsLayer(chunkSectionsToRender, ChunkSectionLayerGroup.TRIPWIRE);
   }

   public void renderBlockEntities(PoseStack stack, float tickDelta) {
      if (this.getBuiltChunksCount() == this.chunks.size()) {
         this.customVertexConsumerProvider.setFramebuffer(this.target);
         this.world.getBlockEntities().forEach((pos, blockEntitySupplier) -> {
            BlockEntity blockEntity = blockEntitySupplier.get();
            if (blockEntity != null) {
               BlockEntityRenderer renderer = this.blockEntityRenderManager.getRenderer(blockEntity);
               if (renderer != null) {
                  BlockEntityRenderState renderState = renderer.createRenderState();
                  stack.pushPose();
                  stack.translate(pos.getX() - this.pos.x, pos.getY() - this.pos.y, pos.getZ() - this.pos.z);

                  try {
                     renderer.extractRenderState(blockEntity, renderState, tickDelta, this.cameraRenderState.pos, null);
                     renderer.submit(renderState, stack, this.orderedRenderCommandQueue, this.cameraRenderState);
                  } catch (Exception var9) {
                     SchematicPreview.LOGGER.debug("Exception while rendering preview block entity", var9);
                  }

                  stack.popPose();
               }
            }
         });
         this.renderDispatcher.renderAllFeatures();
         this.customVertexConsumerProvider.endBatch();
      }
   }

   public int getBuiltChunksCount() {
      return (int)this.chunks.stream().map(SchematicPreviewRenderer.ChunkEntry::future).filter(CompletableFuture::isDone).count();
   }

   public boolean isBuildingTerrain() {
      return !this.chunks.isEmpty() && this.chunks.stream().map(SchematicPreviewRenderer.ChunkEntry::future).noneMatch(CompletableFuture::isDone);
   }

   @Override
   public void close() {
      this.canceled = true;
      this.chunks
         .stream()
         .map(SchematicPreviewRenderer.ChunkEntry::future)
         .map(CompletableFuture::join)
         .filter(Objects::nonNull)
         .forEach(SchematicPreviewRenderer.BuiltChunk::close);
      this.canceled = false;
      this.chunks.clear();
      this.pos.set(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE);
      this.chunkPos = new ChunkPos(Integer.MIN_VALUE, Integer.MIN_VALUE);
      this.renderDispatcher.close();
   }

   private record BuiltChunk(
      Map<ChunkSectionLayer, BufferBuilder> builderCache,
      Map<ChunkSectionLayer, ByteBufferBuilder> allocatorCache,
      Map<ChunkSectionLayer, MeshData> builtBuffers,
      Map<ChunkSectionLayer, SortState> sortStates,
      Map<ChunkSectionLayer, SectionBuffers> buffers
   ) implements AutoCloseable {
      private BuiltChunk() {
         this(new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
      }

      private void uploadBuffer(ChunkSectionLayer layer, VertexSorting vertexSorter) {
         SectionBuffers buffers = this.buffers.get(layer);
         if (buffers == null) {
            BufferBuilder builder = this.builderCache.get(layer);
            if (builder != null && builder.building) {
               MeshData built = builder.build();
               if (built != null) {
                  this.builtBuffers.put(layer, built);
                  if (layer == ChunkSectionLayer.TRANSLUCENT) {
                     SortState sortState = built.sortQuads(this.allocatorCache.get(layer), vertexSorter);
                     if (sortState != null) {
                        this.sortStates.put(layer, sortState);
                     }
                  }

                  GpuBuffer vertexBuffer = RenderSystem.getDevice().createBuffer(() -> "SchematicPreview vertex buffer", 40, built.vertexBuffer());
                  GpuBuffer indexBuffer = built.indexBuffer() != null
                     ? RenderSystem.getDevice().createBuffer(() -> "SchematicPreview index buffer", 72, built.indexBuffer())
                     : null;
                  buffers = new SectionBuffers(vertexBuffer, indexBuffer, built.drawState().indexCount(), built.drawState().indexType());
                  this.buffers.put(layer, buffers);
               }
            }
         }
      }

      private void resortTransparent(ChunkSectionLayer layer, VertexSorting vertexSorter) {
         SortState sortState = this.sortStates.get(layer);
         if (sortState != null) {
            SectionBuffers buffers = this.buffers.get(layer);
            if (buffers != null) {
               GpuBuffer indexBuffer = buffers.getIndexBuffer();
               if (indexBuffer != null && !indexBuffer.isClosed()) {
                  ByteBufferBuilder allocator = this.getAllocatorByLayer(layer);
                  Result result = sortState.buildSortedIndexBuffer(allocator, vertexSorter);

                  try {
                     if (result != null) {
                        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(indexBuffer.slice(), result.byteBuffer());
                     }
                  } catch (Throwable var11) {
                     if (result != null) {
                        try {
                           result.close();
                        } catch (Throwable var10) {
                           var11.addSuppressed(var10);
                        }
                     }

                     throw var11;
                  }

                  if (result != null) {
                     result.close();
                  }
               }
            }
         }
      }

      private BufferBuilder getBuilderByLayer(ChunkSectionLayer layer) {
         return this.builderCache
            .computeIfAbsent(
               layer, l -> new BufferBuilder(this.getAllocatorByLayer(l), l.pipeline().getVertexFormatMode(), l.pipeline().getVertexFormat())
            );
      }

      private ByteBufferBuilder getAllocatorByLayer(ChunkSectionLayer layer) {
         return this.allocatorCache.computeIfAbsent(layer, l -> new ByteBufferBuilder(1536));
      }

      @Override
      public void close() {
         this.allocatorCache.values().forEach(ByteBufferBuilder::close);
         this.builtBuffers.values().forEach(MeshData::close);
         this.buffers.values().forEach(SectionBuffers::close);
      }
   }

   private record ChunkEntry(ChunkPos pos, CompletableFuture<SchematicPreviewRenderer.BuiltChunk> future) {
   }
}
