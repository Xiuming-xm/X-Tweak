package ink.xiuming.xtweak.mixin.compat.preview;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.gui.GuiMaterialList;
import fi.dy.masa.litematica.gui.widgets.WidgetListMaterialList;
import fi.dy.masa.litematica.gui.widgets.WidgetMaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListBase;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListPlacement;
import fi.dy.masa.litematica.materials.MaterialListSchematic;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.SchematicMetadata;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Vec3i;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ink.xiuming.xtweak.feature.litematica.preview.gui.GuiBlockSelect;

@Mixin({WidgetListMaterialList.class})
abstract class WidgetListMaterialListMixin {
   @Shadow(
      remap = false
   )
   @Final
   private GuiMaterialList gui;

   @Inject(
      method = {"createListEntryWidget(IIIZLfi/dy/masa/litematica/materials/MaterialListEntry;)Lfi/dy/masa/litematica/gui/widgets/WidgetMaterialListEntry;"},
      at = {@At("TAIL")},
      remap = false
   )
   private void modifyEntry(int x, int y, int listIndex, boolean isOdd, MaterialListEntry e, CallbackInfoReturnable<WidgetMaterialListEntry> cir) {
      if (this.gui.getMaterialList() instanceof MaterialListSchematic || this.gui.getMaterialList() instanceof MaterialListPlacement) {
         WidgetMaterialListEntry entry = (WidgetMaterialListEntry)cir.getReturnValue();
         String text = StringUtils.translate("gui.schematicpreview.replace_block", new Object[0]);
         int w = Minecraft.getInstance().font.width(text);
         ButtonGeneric button = new ButtonGeneric(
            entry.getX() + entry.getWidth() - w - 53, entry.getY() + (entry.getHeight() - 20 >> 1), w + 8, 20, text, new String[0]
         );
         button.setActionListener(
            (b, mouseButton) -> {
               if (e.getStack().getItem() instanceof BlockItem blockItem) {
                  Block oldBlock = blockItem.getBlock();
                  Minecraft.getInstance()
                     .setScreen(
                        new GuiBlockSelect(
                           Minecraft.getInstance().screen,
                           StringUtils.translate(
                              "gui.schematicpreview.replace_block.title", new Object[]{StringUtils.translate(oldBlock.getDescriptionId(), new Object[0])}
                           ),
                           oldBlock,
                           newBlock -> {
                              int c = this.schematicpreview_replaceBlocks(oldBlock, newBlock, this.gui.getMaterialList());
                              if (c > 0) {
                                 this.gui.getMaterialList().reCreateMaterialList();
                              }

                              InfoUtils.showInGameMessage(
                                 MessageType.INFO,
                                 5000L,
                                 "gui.schematicpreview.replace_block.result",
                                 new Object[]{c, StringUtils.translate(newBlock.getDescriptionId(), new Object[0])}
                              );
                           }
                        )
                     );
               }
            }
         );
         ((WidgetContainerInvoker)entry).schematicpreview_addWidget(button);
      }
   }

   @Unique
   private int schematicpreview_replaceBlocks(Block oldBlock, Block newBlock, MaterialListBase materialList) {
      return switch (materialList) {
         case MaterialListSchematic materialListSchematic -> {
            LitematicaSchematic schematic = ((MaterialListSchematicAccessor)materialListSchematic).schematicpreview_schematic();
            ImmutableList<String> regions = ((MaterialListSchematicAccessor)materialListSchematic).schematicpreview_regions();
            yield this.schematicpreview_replaceBlocks(oldBlock, newBlock, schematic, regions);
         }
         case MaterialListPlacement materialListPlacement -> {
            LitematicaSchematic schematic = ((MaterialListPlacementAccessor)materialListPlacement).schematicpreview_placement().getSchematic();
            yield this.schematicpreview_replaceBlocks(oldBlock, newBlock, schematic, schematic.getAreas().keySet());
         }
         case null, default -> 0;
      };
   }

   @Unique
   private int schematicpreview_replaceBlocks(Block oldBlock, Block newBlock, LitematicaSchematic schematic, Collection<String> regions) {
      if (oldBlock == newBlock) {
         return 0;
      } else {
         int count = 0;
         BlockState newBlockState = newBlock.defaultBlockState();
         Property<?>[] props = oldBlock.defaultBlockState().getProperties().stream().filter(newBlockState::hasProperty).toArray(Property[]::new);

         for (String regionName : regions) {
            LitematicaBlockStateContainer container = schematic.getSubRegionContainer(regionName);
            if (container != null) {
               Vec3i size = container.getSize();
               int endY = size.getY();
               int endZ = size.getZ();
               int endX = size.getX();

               for (int y = 0; y < endY; y++) {
                  for (int z = 0; z < endZ; z++) {
                     for (int x = 0; x < endX; x++) {
                        BlockState oldState = container.get(x, y, z);
                        if (oldState.getBlock() == oldBlock) {
                           for (Property<?> prop : props) {
                              newBlockState = this.schematicpreview_copyProp(newBlockState, prop, oldState.getValue(prop));
                           }

                           container.set(x, y, z, newBlockState);
                           count++;
                        }
                     }
                  }
               }
            }
         }

         if (count > 0) {
            SchematicMetadata metadata = schematic.getMetadata();
            boolean oldAir = oldBlock.defaultBlockState().isAir();
            boolean newAir = newBlock.defaultBlockState().isAir();
            if (oldAir != newAir) {
               metadata.setTotalBlocks(metadata.getTotalBlocks() + count * (newAir ? -1 : 1));
            }

            metadata.setTimeModifiedToNow();
            metadata.setModifiedSinceSaved();
            DataManager.getSchematicPlacementManager().markAllPlacementsOfSchematicForRebuild(schematic);
         }

         return count;
      }
   }

   @Unique
   private <T extends Comparable<T>> BlockState schematicpreview_copyProp(BlockState state, Property<?> prop, T value) {
      return (BlockState) state.setValue((Property) prop, (Comparable) value);
   }
}
