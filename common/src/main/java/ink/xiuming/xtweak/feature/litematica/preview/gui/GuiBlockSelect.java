package ink.xiuming.xtweak.feature.litematica.preview.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview;

public class GuiBlockSelect extends GuiBase {
   private static final Identifier UNKNOWN_SPRITE_ID = SchematicPreview.id("unknown");
   private static final int WIDTH = 200;
   private static final int HEIGHT = 200;
   private static final int ROWS = 7;
   private static final int COLUMNS = 10;
   private static final int ITEMS_START_Y = 38;
   private final Consumer<Block> blockConsumer;
   private final GuiTextFieldGeneric searchField;
   @Nullable
   private Block selectedBlock;
   protected int x = 0;
   protected int y = 0;
   private List<Block> blocks;
   private int rowIndex = 0;
   private int selectedBlockIndex;

   public GuiBlockSelect(@Nullable Screen parent, String title, @Nullable Block initialBlock, Consumer<Block> blockConsumer) {
      this.selectedBlock = initialBlock;
      this.blockConsumer = blockConsumer;
      this.title = title;
      this.setParent(parent);
      this.useTitleHierarchy = false;
      this.updateBlockList("");
      this.searchField = new GuiTextFieldGeneric(0, 0, 196, 20, this.font);
      this.searchField
         .setHint(
            Component.translatable("gui.schematicpreview.block_select.search").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(true))
         );
      this.searchField.setMaxLengthWrapper(50);
      this.searchField.setResponder(this::updateBlockList);
   }

   private void updateBlockList(String searchInput) {
      this.rowIndex = 0;
      boolean searchInputBlank = searchInput.isBlank();
      if (!searchInputBlank) {
         searchInput = searchInput.trim().toLowerCase(Locale.ROOT);
      }

      String finalSearchInput = searchInput;
      this.blocks = BuiltInRegistries.BLOCK
         .listElements()
         .filter(
            ref -> searchInputBlank
               || ((ResourceKey)ref.unwrapKey().get()).toString().contains(finalSearchInput)
               || I18n.get(((Block)ref.value()).getDescriptionId()).contains(finalSearchInput)
         )
         .<Block>map(Reference::value)
         .sorted(Comparator.comparing(block -> I18n.get(block.getDescriptionId())))
         .toList();
      this.selectedBlockIndex = this.blocks.indexOf(this.selectedBlock);
      this.movePageTo(this.selectedBlockIndex);
   }

   private void selectBlock(int index) {
      this.selectedBlockIndex = index;
      this.selectedBlock = this.blocks.get(index);
      this.movePageTo(index);
   }

   private void movePageTo(int index) {
      if (index != -1) {
         int newRowIndex = this.rowIndex;
         int itemsOnPage = 70;

         while (index >= newRowIndex * 10 + itemsOnPage) {
            newRowIndex++;
         }

         while (index < newRowIndex * 10) {
            newRowIndex--;
         }

         this.rowIndex = newRowIndex;
      }
   }

   private int getBlockIndexAtUnchecked(double mouseX, double mouseY) {
      int column = Mth.floor((mouseX - this.x) / 20.0);
      int row = Mth.floor((mouseY - this.y - 38.0) / 20.0);
      return column >= 0 && column < 10 && row >= 0 && row < 7 ? (this.rowIndex + row) * 10 + column : -1;
   }

   private int getBlockIndexAt(double mouseX, double mouseY) {
      int i = this.getBlockIndexAtUnchecked(mouseX, mouseY);
      return i < this.blocks.size() ? i : -1;
   }

   public boolean onKeyTyped(KeyEvent input) {
      return this.searchField.isFocused() ? this.searchField.keyPressed(input) : super.onKeyTyped(input);
   }

   public boolean onCharTyped(CharacterEvent input) {
      return this.searchField.isFocused() ? this.searchField.charTyped(input) : super.onCharTyped(input);
   }

   public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick) {
      if (click.button() == 0) {
         int hoveredBlockIndex = this.getBlockIndexAt(click.x(), click.y());
         if (hoveredBlockIndex != -1) {
            this.selectBlock(hoveredBlockIndex);
         }
      }

      return this.searchField.mouseClicked(click, doubleClick) || super.onMouseClicked(click, doubleClick);
   }

   public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (this.getBlockIndexAtUnchecked(mouseX, mouseY) != -1) {
         int newRowIndex = this.rowIndex + (verticalAmount < 0.0 ? 1 : -1);
         if (newRowIndex >= 0 && newRowIndex * 10 < this.blocks.size()) {
            this.rowIndex = newRowIndex;
         }
      }

      return super.onMouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   public void initGui() {
      super.initGui();
      this.x = this.width - 200 >> 1;
      this.y = this.height - 200 >> 1;
      this.addButton(new ButtonGeneric(this.x + 2, this.y + 200 - 22, 98, 20, CommonComponents.GUI_OK.getString(), new String[0]), (buttonBase, i) -> {
         if (this.selectedBlock != null) {
            this.closeGui(true);
            this.blockConsumer.accept(this.selectedBlock);
         }
      });
      this.addButton(
         new ButtonGeneric(this.x + 101, this.y + 200 - 22, 97, 20, CommonComponents.GUI_CANCEL.getString(), new String[0]),
         (buttonBase, i) -> this.closeGui(true)
      );
      this.searchField.setX(this.x + 2);
      this.searchField.setY(this.y + 15);
   }

   protected void drawContents(GuiContext drawContext, int mouseX, int mouseY, float partialTicks) {
      if (this.getParent() != null) {
         this.getParent().render(drawContext, mouseX, mouseY, partialTicks);
      }

      RenderUtils.drawOutlinedBox(drawContext, this.x, this.y, 200, 200, -1442840576, -1);
      String title = this.getTitleString();
      this.drawStringWithShadow(drawContext, title, this.x + (200 - this.font.width(title) >> 1), this.y + 4, -1);
      this.drawWidgets(drawContext, mouseX, mouseY);
      this.drawButtons(drawContext, mouseX, mouseY, partialTicks);
      int hoveredBlockIndex = this.getBlockIndexAt(mouseX, mouseY);
      int firstIndex = this.rowIndex * 10;
      int endIndex = firstIndex + 70;

      for (int i = firstIndex; i < endIndex; i++) {
         if (i < this.blocks.size()) {
            int pageI = i - firstIndex;
            int itemX = this.x + pageI % 10 * 20 + 2;
            int itemY = this.y + 38 + pageI / 10 * 20 + 2;
            RenderUtils.drawOutlinedBox(
               drawContext, itemX, itemY, 16, 16, 587202559, i == this.selectedBlockIndex ? -1 : (i == hoveredBlockIndex ? -1426063361 : 587202559)
            );
            Block block = this.blocks.get(i);
            Item item = block.asItem();
            if (item == Items.AIR && block != Blocks.AIR) {
               drawContext.blitSprite(RenderPipelines.GUI_TEXTURED, UNKNOWN_SPRITE_ID, itemX, itemY, 0, 16, 16);
            } else {
               drawContext.renderItem(item.getDefaultInstance(), itemX, itemY);
            }
         }
      }

      this.searchField.render(drawContext, mouseX, mouseY, partialTicks);
      if (hoveredBlockIndex != -1) {
         Block hoveredBlock = this.blocks.get(hoveredBlockIndex);
         RenderUtils.drawHoverText(
            drawContext,
            mouseX,
            mouseY,
            List.of(
               I18n.get(hoveredBlock.getDescriptionId()),
               "" + '§' + ChatFormatting.DARK_GRAY.getChar() + BuiltInRegistries.BLOCK.getKey(hoveredBlock)
            )
         );
      }
   }
}