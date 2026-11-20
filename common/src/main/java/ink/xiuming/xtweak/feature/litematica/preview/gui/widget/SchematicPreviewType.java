package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import java.util.Locale;
import java.util.function.IntUnaryOperator;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreviewConfigs;

public enum SchematicPreviewType implements IConfigOptionListEntry {
   LIST(1, w -> SchematicPreviewConfigs.LIST_ENTRY_HEIGHT.getIntegerValue()),
   LIST_PREVIEW(1, w -> SchematicPreviewConfigs.LIST_PREVIEW_ENTRY_HEIGHT.getIntegerValue()),
   TILE_5(5, SchematicPreviewType::tileWidthToHeight),
   TILE_4(4, SchematicPreviewType::tileWidthToHeight),
   TILE_3(3, SchematicPreviewType::tileWidthToHeight);

   private final int columns;
   private final IntUnaryOperator widthToHeight;

   private SchematicPreviewType(int columns, IntUnaryOperator widthToHeight) {
      this.columns = columns;
      this.widthToHeight = widthToHeight;
   }

   public int getColumns() {
      return this.columns;
   }

   public int getHeight(int width) {
      return this.widthToHeight.applyAsInt(width);
   }

   public boolean isList() {
      return this == LIST || this == LIST_PREVIEW;
   }

   public boolean isTile() {
      return this == TILE_5 || this == TILE_4 || this == TILE_3;
   }

   public boolean hasPreview() {
      return this == LIST_PREVIEW || this.isTile();
   }

   public String getStringValue() {
      return this.toString().toLowerCase(Locale.ROOT);
   }

   public String getDisplayName() {
      return fi.dy.masa.malilib.util.StringUtils.translate(
            "xtweak.config.value.litematicaPreviewType." + this.getStringValue());
   }

   public IConfigOptionListEntry cycle(boolean forward) {
      return values()[(this.ordinal() + (forward ? 1 : -1)) % values().length];
   }

   public IConfigOptionListEntry fromString(String value) {
      try {
         return valueOf(value.toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException var3) {
         return LIST;
      }
   }

   private static int tileWidthToHeight(int width) {
      return (int)(width * SchematicPreviewConfigs.TILE_HEIGHT_RATIO.getDoubleValue());
   }
}
