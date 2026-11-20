package ink.xiuming.xtweak.mixin.compat.preview;

import fi.dy.masa.litematica.gui.GuiSchematicBrowserBase;
import fi.dy.masa.litematica.gui.widgets.WidgetSchematicBrowser;
import fi.dy.masa.malilib.gui.interfaces.ISelectionListener;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase.DirectoryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreviewConfigs;
import ink.xiuming.xtweak.feature.litematica.preview.gui.widget.CustomSchematicBrowser;

@Mixin({GuiSchematicBrowserBase.class})
abstract class GuiSchematicBrowserBaseMixin {
   @Shadow(
      remap = false
   )
   protected abstract ISelectionListener<DirectoryEntry> getSelectionListener();

   @Inject(
      method = {"createListWidget(II)Lfi/dy/masa/litematica/gui/widgets/WidgetSchematicBrowser;"},
      remap = false,
      at = {@At("HEAD")},
      cancellable = true
   )
   private void modifyWidget(int listX, int listY, CallbackInfoReturnable<WidgetSchematicBrowser> cir) {
      if (SchematicPreviewConfigs.ENABLED.getBooleanValue()) {
         cir.setReturnValue(new CustomSchematicBrowser(listX, listY, 100, 100, (GuiSchematicBrowserBase) (Object) this, this.getSelectionListener()));
      }
   }
}
