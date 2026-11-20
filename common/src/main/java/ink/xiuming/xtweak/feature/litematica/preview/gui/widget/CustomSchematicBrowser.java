package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

import fi.dy.masa.litematica.gui.GuiSchematicBrowserBase;
import fi.dy.masa.litematica.gui.widgets.WidgetSchematicBrowser;
import fi.dy.masa.malilib.gui.interfaces.ISelectionListener;
import fi.dy.masa.malilib.gui.widgets.WidgetDirectoryEntry;
import fi.dy.masa.malilib.gui.widgets.WidgetDirectoryNavigation;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase.DirectoryEntry;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase.FileFilter;
import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreviewConfigs;

public class CustomSchematicBrowser extends WidgetSchematicBrowser implements SchematicBrowserPatch {
   private static final Identifier PREVIEW_SELECT_BUTTON_TEXTURE = SchematicPreview.id("preview_select_button");
   protected SchematicPreviewWidget sidePreviewWidget;
   protected SpriteButton previewSelectButton;
   protected int customEntryWidth;
   protected int customEntryHeight;
   protected ScreenRectangle scissor;

   public CustomSchematicBrowser(int x, int y, int width, int height, GuiSchematicBrowserBase parent, ISelectionListener<DirectoryEntry> selectionListener) {
      super(x, y, width, height, parent, selectionListener);
   }

   public static FileFilter getSchematicFileFilter() {
      return SCHEMATIC_FILTER;
   }

   @Override
   public SchematicPreviewWidget schematicpreview_getSideWidget() {
      return this.sidePreviewWidget;
   }

   public void initGui() {
      super.initGui();
      if (this.sidePreviewWidget == null) {
         this.sidePreviewWidget = new SchematicPreviewWidget(SchematicPreview.PREVIEWS_CACHE, true);
      }

      this.addWidget(this.sidePreviewWidget);
      this.previewSelectButton = new SpriteButton(this.posX + 3, this.posY + 5, 12, 12, PREVIEW_SELECT_BUTTON_TEXTURE);
      this.previewSelectButton.setActionListener((button, mouse) -> {
         SchematicPreviewConfigs.PREVIEW_TYPE.setOptionListValue(SchematicPreviewConfigs.PREVIEW_TYPE.getOptionListValue().cycle(mouse == 0));
         this.reCreateListEntryWidgets();
      });
      this.addWidget(this.previewSelectButton);
   }

   protected void updateDirectoryNavigationWidget() {
      int x = this.posX + 2;
      int y = this.posY + 4;
      this.directoryNavigationWidget = new WidgetDirectoryNavigation(
         x + 15, y, this.browserEntryWidth - 15, 14, this.currentDirectory, this.getRootDirectory(), this, this.iconProvider
      );
      this.browserEntriesOffsetY = this.directoryNavigationWidget.getHeight() + 3;
      this.widgetSearchBar = this.directoryNavigationWidget;
   }

   protected void drawAdditionalContents(GuiContext context, int mouseX, int mouseY) {
      this.previewSelectButton.render(context, mouseX, mouseY, this.hoveredWidget == this.previewSelectButton);
      super.drawAdditionalContents(context, mouseX, mouseY);
   }

   protected void reCreateListEntryWidgets() {
      int gapX = SchematicPreviewConfigs.ENTRY_GAP_X.getIntegerValue();
      int gapY = SchematicPreviewConfigs.ENTRY_GAP_Y.getIntegerValue();
      SchematicPreviewType previewType = this.getPreviewType();
      int columns = previewType.getColumns();
      this.customEntryWidth = (this.browserEntryWidth - gapX * (columns - 1)) / columns;
      this.customEntryHeight = previewType.getHeight(this.customEntryWidth);
      this.listWidgets.clear();
      this.maxVisibleBrowserEntries = 0;
      int numEntries = this.listContents.size();
      int usableHeight = this.browserHeight - this.browserPaddingY - this.browserEntriesOffsetY;
      int leftX = this.posX + 2;
      int topY = this.posY + 4 + this.browserEntriesOffsetY;
      this.scissor = new ScreenRectangle(leftX, topY, this.browserEntryWidth, usableHeight);
      int viewIndex = 0;

      for (int i = this.scrollBar.getValue() / columns * columns; i < numEntries; i++) {
         int y = viewIndex / columns * (this.customEntryHeight + gapY);
         if (y > usableHeight) {
            break;
         }

         int x = viewIndex % columns * (this.customEntryWidth + gapX);
         this.listWidgets
            .add(this.createListEntryWidget(leftX + x, topY + y, i, (i % columns & 1) + (i / columns & 1) == 1, (DirectoryEntry)this.listContents.get(i)));
         this.maxVisibleBrowserEntries++;
         viewIndex++;
      }

      this.scrollBar.setMaxValue(this.listContents.size() - columns * (Mth.floorDiv(usableHeight, this.customEntryHeight) - 1));
   }

   protected WidgetDirectoryEntry createListEntryWidget(int x, int y, int i, boolean isOdd, DirectoryEntry entry) {
      SchematicPreviewType previewType = this.getPreviewType();
      return new CustomDirectoryEntry(
         x,
         y,
         this.customEntryWidth,
         this.customEntryHeight,
         isOdd,
         entry,
         i,
         this,
         this.iconProvider,
         previewType,
         this.scissor,
         SchematicPreview.PREVIEWS_CACHE::getSmallWidget
      );
   }

   protected SchematicPreviewType getPreviewType() {
      return (SchematicPreviewType)SchematicPreviewConfigs.PREVIEW_TYPE.getOptionListValue();
   }
}
