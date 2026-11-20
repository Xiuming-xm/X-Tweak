package ink.xiuming.xtweak.feature.litematica.preview.render;

import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMap.Builder;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.malilib.util.data.tag.converter.DataConverterNbt;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel.ClientLevelData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter.ScopedCollector;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.ChunkAccess.PackedTicks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.TickContainerAccess;
import org.jetbrains.annotations.Nullable;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview;

public class WorldSchematicWrapper extends Level implements LightChunkGetter {
   private final LevelLightEngine lightingProvider = new WorldSchematicWrapper.FakeLightingProvider(this);
   private final WorldSchematicWrapper.FakeChunkManager fakeChunkManager = new WorldSchematicWrapper.FakeChunkManager();
   private final WorldBorder worldBorder = new WorldBorder();
   private final PalettedContainerFactory palettesFactory;
   private final Map<String, BlockPos> areaPoses = new HashMap<>();
   private final Biome biome;
   private LitematicaSchematic schematic;
   private Vec3i areasOrigin = new Vec3i(0, 0, 0);
   private Vec3i size = new Vec3i(0, 0, 0);
   private BlockState[] blocksData;
   private Map<BlockPos, Supplier<BlockEntity>> blockEntities;

   public WorldSchematicWrapper(Minecraft mc) {
      super(
         new ClientLevelData(Difficulty.PEACEFUL, false, true),
         Level.OVERWORLD,
         mc.level.registryAccess(),
         mc.level.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD),
         true,
         false,
         0L,
         0
      );
      this.palettesFactory = mc.level.palettedContainerFactory();
      this.biome = (Biome)this.registryAccess().lookupOrThrow(Registries.BIOME).getValue(Biomes.PLAINS);
   }

   public void setSchematic(LitematicaSchematic schematic) {
      this.schematic = schematic;
      this.areaPoses.clear();
      schematic.getAreas().forEach((region, box) -> this.areaPoses.put(region, BlockPos.min(box.getPos1(), box.getPos2())));
      MutableBlockPos areasOrigin = new MutableBlockPos(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
      MutableBlockPos areasEnd = new MutableBlockPos(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
      this.areaPoses
         .forEach(
            (region, areaPos) -> {
               areasOrigin.set(
                  Math.min(areasOrigin.getX(), areaPos.getX()),
                  Math.min(areasOrigin.getY(), areaPos.getY()),
                  Math.min(areasOrigin.getZ(), areaPos.getZ())
               );
               Vec3i areaSize = schematic.getSubRegionContainer(region).getSize();
               areasEnd.set(
                  Math.max(areasEnd.getX(), areaPos.getX() + areaSize.getX()),
                  Math.max(areasEnd.getY(), areaPos.getY() + areaSize.getY()),
                  Math.max(areasEnd.getZ(), areaPos.getZ() + areaSize.getZ())
               );
            }
         );
      this.areasOrigin = areasOrigin;
      this.size = areasEnd.subtract(areasOrigin);
      this.blocksData = new BlockState[this.size.getX() * this.size.getY() * this.size.getZ()];
      Builder<BlockPos, Supplier<BlockEntity>> blockEntitiesBuilder = ImmutableMap.builder();
      this.areaPoses
         .forEach(
            (region, areaPos) -> {
               BlockPos shift = areaPos.subtract(areasOrigin);
               schematic.getBlockEntityMapForRegion(region)
                  .forEach(
                     (relPos, nbtCompound) -> {
                        BlockPos pos = relPos.offset(shift);
                        blockEntitiesBuilder.put(
                           pos,
                           Suppliers.memoize(
                              () -> {
                                 BlockEntity blockEntity = silentCreateTileFromNbt(
                                    pos, this.getBlockState(pos), DataConverterNbt.toVanillaCompound(nbtCompound), this.registryAccess()
                                 );
                                 if (blockEntity != null) {
                                    blockEntity.setLevel(this);
                                 }

                                 return blockEntity;
                              }
                           )
                        );
                     }
                  );
            }
         );
      this.blockEntities = blockEntitiesBuilder.buildKeepingLast();
   }

   @Nullable
   private static BlockEntity silentCreateTileFromNbt(BlockPos pos, BlockState state, CompoundTag nbt, Provider registries) {
      String string = nbt.getStringOr("id", "");
      Identifier identifier = Identifier.tryParse(string);
      return identifier == null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(identifier).map(type -> {
         try {
            return type.create(pos, state);
         } catch (Exception var4x) {
            return null;
         }
      }).map(blockEntity -> {
         try {
            ScopedCollector logging = new ScopedCollector(blockEntity.problemPath(), SchematicPreview.LOGGER);

            BlockEntity t$;
            try {
               blockEntity.loadWithComponents(TagValueInput.create(logging, registries, nbt));
               t$ = blockEntity;
            } catch (Throwable var7) {
               try {
                  logging.close();
               } catch (Throwable var6) {
                  var7.addSuppressed(var6);
               }

               throw var7;
            }

            logging.close();
            return t$;
         } catch (Exception var8) {
            return null;
         }
      }).orElse(null);
   }

   public Vec3i getSize() {
      return this.size;
   }

   public float getShade(Direction direction, boolean shaded) {
      return 1.0F;
   }

   public LevelLightEngine getLightEngine() {
      return this.lightingProvider;
   }

   public int getBlockTint(BlockPos pos, ColorResolver colorResolver) {
      return colorResolver.getColor(this.biome, pos.getX(), pos.getZ());
   }

   public Holder<Biome> getUncachedNoiseBiome(int biomeX, int biomeY, int biomeZ) {
      return this.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
   }

   public int getSeaLevel() {
      return 0;
   }

   @Nullable
   public BlockEntity getBlockEntity(BlockPos pos) {
      Supplier<BlockEntity> supplier = this.blockEntities.get(pos);
      return supplier != null ? supplier.get() : null;
   }

   public void setRespawnData(RespawnData spawnPoint) {
   }

   public RespawnData getRespawnData() {
      return null;
   }

   @Nullable
   public Entity getEntity(int id) {
      return null;
   }

   public Collection<EnderDragonPart> dragonParts() {
      return List.of();
   }

   public TickRateManager tickRateManager() {
      return null;
   }

   @Nullable
   public MapItemSavedData getMapData(MapId id) {
      return null;
   }

   public void destroyBlockProgress(int entityId, BlockPos pos, int progress) {
   }

   public Scoreboard getScoreboard() {
      return null;
   }

   public RecipeAccess recipeAccess() {
      return null;
   }

   protected LevelEntityGetter<Entity> getEntities() {
      return null;
   }

   public EnvironmentAttributeSystem environmentAttributes() {
      return EnvironmentAttributeSystem.builder().addDefaultLayers(this).build();
   }

   public PotionBrewing potionBrewing() {
      return null;
   }

   public FuelValues fuelValues() {
      return null;
   }

   public Map<BlockPos, Supplier<BlockEntity>> getBlockEntities() {
      return this.blockEntities;
   }

   public BlockState getBlockState(BlockPos pos) {
      if (this.blocksData != null && !isOutOfSize(pos.getX(), pos.getY(), pos.getZ(), this.size)) {
         int index = this.getBlocksDataIndex(pos);
         BlockState state = this.blocksData[index];
         if (state == null) {
            for (Entry<String, BlockPos> areaEntry : this.areaPoses.entrySet()) {
               LitematicaBlockStateContainer container = this.schematic.getSubRegionContainer(areaEntry.getKey());
               int x = pos.getX() - areaEntry.getValue().getX() + this.areasOrigin.getX();
               int y = pos.getY() - areaEntry.getValue().getY() + this.areasOrigin.getY();
               int z = pos.getZ() - areaEntry.getValue().getZ() + this.areasOrigin.getZ();
               if (!isOutOfSize(x, y, z, container.getSize())) {
                  return this.blocksData[index] = container.get(x, y, z);
               }
            }
         }

         return state != null ? state : Blocks.AIR.defaultBlockState();
      } else {
         return Blocks.AIR.defaultBlockState();
      }
   }

   private static boolean isOutOfSize(int x, int y, int z, Vec3i size) {
      return x < 0 || x >= size.getX() || y < 0 || y >= size.getY() || z < 0 || z >= size.getZ();
   }

   private int getBlocksDataIndex(BlockPos pos) {
      return pos.getY() * this.size.getX() * this.size.getZ() + pos.getZ() * this.size.getX() + pos.getX();
   }

   public FluidState getFluidState(BlockPos pos) {
      return this.getBlockState(pos).getFluidState();
   }

   public void playSeededSound(
      @Nullable Entity source, double x, double y, double z, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed
   ) {
   }

   public void playSeededSound(@Nullable Entity source, Entity entity, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed) {
   }

   public void explode(
      @Nullable Entity entity,
      @Nullable DamageSource damageSource,
      @Nullable ExplosionDamageCalculator behavior,
      double x,
      double y,
      double z,
      float power,
      boolean createFire,
      ExplosionInteraction explosionSourceType,
      ParticleOptions smallParticle,
      ParticleOptions largeParticle,
      WeightedList<ExplosionParticleInfo> blockParticles,
      Holder<SoundEvent> soundEvent
   ) {
   }

   public String gatherChunkSourceStats() {
      return this.getClass().getSimpleName();
   }

   public int getHeight() {
      return 384;
   }

   public int getMinY() {
      return 0;
   }

   public FeatureFlagSet enabledFeatures() {
      return FeatureFlags.DEFAULT_FLAGS;
   }

   public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
   }

   @org.jspecify.annotations.Nullable
   public LightChunk getChunkForLighting(int i, int j) {
      return null;
   }

   public BlockGetter getLevel() {
      return this;
   }

   public LevelTickAccess<Block> getBlockTicks() {
      return BlackholeTickAccess.emptyLevelList();
   }

   public LevelTickAccess<Fluid> getFluidTicks() {
      return BlackholeTickAccess.emptyLevelList();
   }

   public ChunkSource getChunkSource() {
      return this.fakeChunkManager;
   }

   public void levelEvent(@Nullable Entity source, int eventId, BlockPos pos, int data) {
   }

   public void gameEvent(Holder<GameEvent> event, Vec3 emitterPos, Context emitter) {
   }

   public List<? extends Player> players() {
      return List.of();
   }

   public WorldBorder getWorldBorder() {
      return this.worldBorder;
   }

   private class FakeChunk extends ChunkAccess {
      private final BlockPos chunkOrigin;

      public FakeChunk(ChunkPos pos) {
         super(
            pos,
            new UpgradeData(new CompoundTag(), WorldSchematicWrapper.this),
            WorldSchematicWrapper.this,
            WorldSchematicWrapper.this.palettesFactory,
            0L,
            null,
            null
         );
         this.chunkOrigin = pos.getWorldPosition();
      }

      @Nullable
      public BlockState setBlockState(BlockPos pos, BlockState state, int flags) {
         return null;
      }

      public void setBlockEntity(BlockEntity blockEntity) {
      }

      public void addEntity(Entity entity) {
      }

      public ChunkStatus getPersistedStatus() {
         return ChunkStatus.FULL;
      }

      public void removeBlockEntity(BlockPos pos) {
      }

      @Nullable
      public CompoundTag getBlockEntityNbtForSaving(BlockPos pos, Provider registries) {
         BlockEntity blockEntity = this.getBlockEntity(pos);
         if (blockEntity != null) {
            CompoundTag nbtCompound = blockEntity.saveWithFullMetadata(registries);
            nbtCompound.putBoolean("keepPacked", false);
            return nbtCompound;
         } else {
            return null;
         }
      }

      public TickContainerAccess<Block> getBlockTicks() {
         return BlackholeTickAccess.emptyContainer();
      }

      public TickContainerAccess<Fluid> getFluidTicks() {
         return BlackholeTickAccess.emptyContainer();
      }

      public PackedTicks getTicksForSerialization(long time) {
         return new PackedTicks(List.of(), List.of());
      }

      @Nullable
      public BlockEntity getBlockEntity(BlockPos pos) {
         return WorldSchematicWrapper.this.getBlockEntity(this.chunkOrigin.offset(pos));
      }

      public BlockState getBlockState(BlockPos pos) {
         return WorldSchematicWrapper.this.getBlockState(this.chunkOrigin.offset(pos));
      }

      public FluidState getFluidState(BlockPos pos) {
         return WorldSchematicWrapper.this.getFluidState(this.chunkOrigin.offset(pos));
      }
   }

   private class FakeChunkManager extends ChunkSource {
      private final Map<ChunkPos, WorldSchematicWrapper.FakeChunk> fakeChunks = new HashMap<>();

      @Nullable
      public ChunkAccess getChunk(int x, int z, ChunkStatus leastStatus, boolean create) {
         ChunkPos chunkPos = new ChunkPos(x, z);
         return this.fakeChunks.computeIfAbsent(chunkPos, x$0 -> WorldSchematicWrapper.this.new FakeChunk(x$0));
      }

      public void tick(BooleanSupplier shouldKeepTicking, boolean tickChunks) {
      }

      public String gatherStats() {
         return "FakeChunkManager";
      }

      public int getLoadedChunksCount() {
         return 0;
      }

      public LevelLightEngine getLightEngine() {
         return WorldSchematicWrapper.this.lightingProvider;
      }

      public BlockGetter getLevel() {
         return WorldSchematicWrapper.this;
      }
   }

   private static class FakeLightingProvider extends LevelLightEngine {
      private final LayerLightEventListener FULL_BRIGHT_VIEW = new LayerLightEventListener() {
         @Nullable
         public DataLayer getDataLayerData(SectionPos pos) {
            return null;
         }

         public int getLightValue(BlockPos pos) {
            return 15;
         }

         public void checkBlock(BlockPos pos) {
         }

         public boolean hasLightWork() {
            return false;
         }

         public int runLightUpdates() {
            return 15;
         }

         public void updateSectionStatus(SectionPos pos, boolean notReady) {
         }

         public void setLightEnabled(ChunkPos pos, boolean retainData) {
         }

         public void propagateLightSources(ChunkPos chunkPos) {
         }
      };

      public FakeLightingProvider(LightChunkGetter chunkProvider) {
         super(chunkProvider, false, false);
      }

      public LayerLightEventListener getLayerListener(LightLayer lightType) {
         return this.FULL_BRIGHT_VIEW;
      }
   }
}
