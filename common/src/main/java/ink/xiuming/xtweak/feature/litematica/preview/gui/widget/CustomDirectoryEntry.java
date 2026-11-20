package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

import com.google.common.base.Suppliers;
import fi.dy.masa.malilib.gui.interfaces.IDirectoryNavigator;
import fi.dy.masa.malilib.gui.interfaces.IFileBrowserIconProvider;
import fi.dy.masa.malilib.gui.interfaces.IGuiIcon;
import fi.dy.masa.malilib.gui.widgets.WidgetDirectoryEntry;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase.DirectoryEntry;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase.DirectoryEntryType;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;
import ink.xiuming.xtweak.feature.litematica.preview.ItemIconState;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreviewCache;
import ink.xiuming.xtweak.feature.litematica.preview.gui.GuiEntryIconEdit;

public class CustomDirectoryEntry extends WidgetDirectoryEntry {
   private final SchematicPreviewType previewType;
   private final ScreenRectangle scissor;
   private final Function<Path, SchematicPreviewWidget> widgets;
   private final String name;
   private final Supplier<Path> firstSchematicSubFile = Suppliers.memoize(() -> {
      try {
         Iterator i$ = Files.newDirectoryStream(this.entry.getFullPath(), CustomSchematicBrowser.getSchematicFileFilter()).iterator();
         if (i$.hasNext()) {
            return (Path)i$.next();
         }
      } catch (Exception var3) {
         SchematicPreview.LOGGER.error("Failed to list files in {}", this.entry.getFullPath(), var3);
      }

      return null;
   });
   @Nullable
   private ItemStack iconStack;
   private ItemIconState.Pos iconStatePos;
   @Nullable
   private String trimmedName;
   private ScreenRectangle iconPos;

   public CustomDirectoryEntry(
      int x,
      int y,
      int width,
      int height,
      boolean isOdd,
      DirectoryEntry entry,
      int listIndex,
      IDirectoryNavigator navigator,
      IFileBrowserIconProvider iconProvider,
      SchematicPreviewType previewType,
      ScreenRectangle scissor,
      Function<Path, SchematicPreviewWidget> widgets
   ) {
      super(x, y, width, height, isOdd, entry, listIndex, navigator, iconProvider);
      this.previewType = previewType;
      this.scissor = scissor;
      this.widgets = widgets;
      this.name = this.getDisplayName();
      this.updateCustomIcon();
   }

   private String getCacheKey() {
      return this.entry.getFullPath().toString().replace('\\', '/');
   }

   private void updateCustomIcon() {
      this.iconStack = null;
      this.iconStatePos = ItemIconState.Pos.DEFAULT;
      String key = this.getCacheKey();
      ItemIconState state = SchematicPreviewCache.ICONS.get(key);
      if (state != null) {
         if (!state.itemId().isEmpty()) {
            try {
               Item item = (Item)BuiltInRegistries.ITEM.getValue(Identifier.parse(state.itemId()));
               if (item != Items.AIR) {
                  this.iconStack = item.getDefaultInstance();
               }
            } catch (Exception var4) {
               SchematicPreviewCache.ICONS.remove(key);
               SchematicPreviewCache.markDirty();
               SchematicPreview.LOGGER.warn("Invalid icon for schematic browser entry: {}", state.itemId());
            }
         }

         this.iconStatePos = state.pos();
      }
   }

   protected boolean onMouseClickedImpl(MouseButtonEvent click, boolean doubleClick) {
      if (click.button() == 1) {
         if (this.canEditIcon((int)click.x(), (int)click.y())) {
            String key = this.getCacheKey();
            Minecraft client = Minecraft.getInstance();
            client.setScreen(
               new GuiEntryIconEdit(
                  client.screen,
                  SchematicPreviewCache.ICONS.get(key),
                  state -> {
                     String itemId = state.itemId();
                     if (!itemId.isEmpty()) {
                        Optional<Item> opt = Identifier.read(state.itemId())
                           .result()
                           .<Item>map(BuiltInRegistries.ITEM::getValue)
                           .filter(i -> i != Items.AIR);
                        if (opt.isEmpty()) {
                           return false;
                        }

                        itemId = BuiltInRegistries.ITEM.getKey(opt.get()).toString();
                     }

                     SchematicPreviewCache.ICONS.put(key, new ItemIconState(itemId, state.pos()));
                     SchematicPreviewCache.markDirty();
                     this.updateCustomIcon();
                     return true;
                  }
               )
            );
         }

         return false;
      } else {
         return super.onMouseClickedImpl(click, doubleClick);
      }
   }

   public boolean isMouseOver(int mouseX, int mouseY) {
      return super.isMouseOver(mouseX, mouseY) && this.scissor.containsPoint(mouseX, mouseY);
   }

   public void render(GuiContext context, int mouseX, int mouseY, boolean selected) {
      context.enableScissor(this.scissor.left(), this.scissor.top(), this.scissor.right(), this.scissor.bottom());
      RenderUtils.drawRect(
         context, this.x, this.y, this.width, this.height, !selected && !this.isMouseOver(mouseX, mouseY) ? (this.isOdd ? 553648127 : 956301311) : 1895825407
      );
      int xOffset = 2;
      int centerHeight = this.previewType.isList() ? this.height - 4 : this.height - 18;
      int centerWidth = this.previewType.isList() ? Math.min(this.width * 2 / 3, (int)(centerHeight * 1.6F)) : this.width - 4;
      int centerX = this.x + xOffset;
      int centerY = this.y + (this.previewType.isList() ? 2 : 16);
      if (!this.renderIconAtCenter(context, centerX, centerY, centerWidth, centerHeight)) {
         Path schematicToRender = this.getSchematicToRender();
         if (schematicToRender != null) {
            context.enableScissor(centerX, centerY, centerX + centerWidth, centerY + centerHeight);
            SchematicPreviewWidget widget = this.widgets.apply(schematicToRender);
            widget.renderPreviewAndOverlay(context, this.x + xOffset, centerY, centerWidth, centerHeight);
            context.disableScissor();
         }
      }

      if (this.previewType.isList()) {
         xOffset += centerWidth + 2;
      }

      if (this.renderIconAtCorner(context, this.x + xOffset)) {
         xOffset += this.iconPos.width() + 2;
      }

      if (selected) {
         RenderUtils.drawOutline(context, this.x, this.y, this.width, this.height, -286331154);
      }

      int yOffset = this.previewType.isTile() ? 3 : (this.height - this.fontHeight >> 1) + 1;
      int textX = this.x + xOffset + 2;
      int textY = this.y + yOffset;
      int maxTextWidth = this.x + this.width - textX;
      int exceedingWidth = this.textRenderer.width(this.name) - maxTextWidth;
      if (exceedingWidth > 0) {
         if (mouseX >= textX && mouseX < textX + maxTextWidth && mouseY >= textY && mouseY < textY + 9) {
            context.enableScissor(textX, textY, textX + maxTextWidth, textY + 9);
            this.drawString(context, textX - Math.round((float)(mouseX - textX) / maxTextWidth * exceedingWidth), textY, -1, this.name);
            context.disableScissor();
         } else {
            if (this.trimmedName == null) {
               this.trimmedName = this.textRenderer.plainSubstrByWidth(this.name, maxTextWidth - this.textRenderer.width("...")) + "...";
            }

            this.drawString(context, textX, textY, -1, this.trimmedName);
         }
      } else {
         this.drawString(context, textX, textY, -1, this.name);
      }

      this.drawSubWidgets(context, mouseX, mouseY);
      context.disableScissor();
   }

   public void postRenderHovered(GuiContext drawContext, int mouseX, int mouseY, boolean selected) {
      if (this.canEditIcon(mouseX, mouseY)) {
         RenderUtils.drawHoverText(drawContext, mouseX, mouseY, List.of(I18n.get("button.schematicpreview.change_directory_icon", new Object[0])));
      }

      super.postRenderHovered(drawContext, mouseX, mouseY, selected);
   }

   @Nullable
   private Path getSchematicToRender() {
      if (this.entry.type() == DirectoryEntryType.FILE) {
         return this.previewType.hasPreview() ? this.entry.getFullPath() : null;
      } else if (this.entry.type() == DirectoryEntryType.DIRECTORY) {
         return this.previewType.hasPreview() && this.iconStatePos == ItemIconState.Pos.DEFAULT_WITH_SCHEMATIC ? this.firstSchematicSubFile.get() : null;
      } else {
         return null;
      }
   }

   private boolean canEditIcon(int mouseX, int mouseY) {
      return this.entry.type() == DirectoryEntryType.DIRECTORY && this.iconPos != null && this.iconPos.containsPoint(mouseX, mouseY);
   }

   private boolean renderIconAtCorner(GuiContext context, int iconX) {
      if (this.shouldRenderIconAtCenter()) {
         return false;
      } else {
         ItemStack customIcon = this.iconStack;
         if (customIcon != null) {
            int iconY = this.y + (this.previewType.isTile() ? 2 : this.height - 12 >> 1);
            this.iconPos = new ScreenRectangle(iconX, iconY, 12, 12);
            Matrix3x2fStack matrixStack = context.pose();
            matrixStack.pushMatrix();
            matrixStack.translate(iconX, iconY);
            matrixStack.scale(0.75F, 0.75F);
            context.renderItem(customIcon, 0, 0);
            matrixStack.popMatrix();
            return true;
         } else {
            IGuiIcon icon = this.getDefaultIcon();
            if (icon != null) {
               int iconY = this.y + (this.previewType.isTile() ? 2 : this.height - icon.getHeight() >> 1);
               this.iconPos = new ScreenRectangle(iconX, iconY, icon.getWidth(), icon.getHeight());
               icon.renderAt(context, iconX, iconY, this.zLevel + 10, false, false);
               return true;
            } else {
               return false;
            }
         }
      }
   }

   private boolean renderIconAtCenter(GuiContext context, int centerX, int centerY, int centerWidth, int centerHeight) {
      if (!this.shouldRenderIconAtCenter()) {
         return false;
      } else {
         int side = Math.min(centerWidth, centerHeight);
         if (this.previewType.isList()) {
            side -= 2;
         } else {
            side = (int)(side * 0.8F);
         }

         int x = centerX + (centerWidth - side >> 1);
         int y = centerY + (centerHeight - side >> 1);
         this.iconPos = new ScreenRectangle(x, y, side, side);
         Matrix3x2fStack matrixStack = context.pose();
         matrixStack.pushMatrix();
         matrixStack.translate(x, y);
         ItemStack customIcon = this.iconStack;
         if (customIcon != null) {
            float scale = side / 16.0F;
            matrixStack.scale(scale, scale);
            context.renderItem(customIcon, 0, 0);
            matrixStack.popMatrix();
            return true;
         } else {
            IGuiIcon icon = this.getDefaultIcon();
            if (icon != null) {
               float scale = (float)side / icon.getWidth();
               matrixStack.scale(scale, scale);
               icon.renderAt(context, 0, 0, this.zLevel + 10, false, false);
               matrixStack.popMatrix();
               return true;
            } else {
               matrixStack.popMatrix();
               return false;
            }
         }
      }
   }

   private boolean shouldRenderIconAtCenter() {
      return this.entry.type() == DirectoryEntryType.DIRECTORY && this.previewType.hasPreview() && this.iconStatePos == ItemIconState.Pos.CENTER;
   }

   private IGuiIcon getDefaultIcon() {
      return this.entry.type() == DirectoryEntryType.DIRECTORY
         ? this.iconProvider.getIconDirectory()
         : this.iconProvider.getIconForFile(this.entry.getFullPath());
   }
}
