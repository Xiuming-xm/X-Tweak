package ink.xiuming.xtweak.feature.litematica.preview.gui;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.client.gui.screens.Screen;
import ink.xiuming.xtweak.feature.litematica.preview.gui.widget.SchematicPreviewWidget;

public class GuiSchematicPreviewFullscreen extends GuiBase {
   private final SchematicPreviewWidget preview;

   public GuiSchematicPreviewFullscreen(Screen parent, SchematicPreviewWidget preview) {
      this.setParent(parent);
      this.preview = preview;
   }

   public void initGui() {
      super.initGui();
      this.addWidget(this.preview);
      this.preview.setFullScreen(true);
   }

   protected void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks) {
      this.preview.renderPreviewAndOverlay(ctx, 0, 0, this.width, this.height);
   }

   public void onClose() {
      this.mc.setScreen(this.getParent());
   }

   public void removed() {
      this.preview.setFullScreen(false);
   }
}
