package ink.xiuming.xtweak.mixin.compat.preview;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import fi.dy.masa.litematica.gui.GuiSchematicBrowserBase;
import fi.dy.masa.litematica.gui.widgets.WidgetSchematicBrowser;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase;
import fi.dy.masa.malilib.gui.widgets.WidgetFileBrowserBase.DirectoryEntry;
import fi.dy.masa.malilib.render.GuiContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ink.xiuming.xtweak.feature.litematica.preview.gui.widget.SchematicBrowserPatch;
import ink.xiuming.xtweak.feature.litematica.preview.gui.widget.SchematicPreviewWidget;

@Mixin({WidgetSchematicBrowser.class})
abstract class WidgetSchematicBrowserMixin extends WidgetFileBrowserBase implements SchematicBrowserPatch {
   @Shadow(
      remap = false
   )
   @Final
   protected int infoHeight;
   @Shadow(
      remap = false
   )
   @Final
   protected GuiSchematicBrowserBase parent;
   @Shadow(
      remap = false
   )
   @Final
   protected int infoWidth;

   private WidgetSchematicBrowserMixin() {
      super(0, 0, 0, 0, null, null, null, null, null);
      throw new AssertionError();
   }

   @ModifyExpressionValue(
      method = {"drawSelectedSchematicInfo"},
      at = {@At(
         value = "INVOKE",
         target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"
      )},
      remap = false
   )
   private Object modifyIcon(Object original) {
      return this.schematicpreview_getSideWidget() != null ? null : original;
   }

   @Inject(
      method = {"drawSelectedSchematicInfo"},
      at = {@At("TAIL")},
      remap = false
   )
   private void drawPreview(GuiContext drawContext, DirectoryEntry entry, CallbackInfo ci, @Local(name = {"y"}) int currentY) {
      if (ink.xiuming.xtweak.feature.litematica.preview.PreviewRenderGuard.failed) {
         return;
      }

      SchematicPreviewWidget widget = this.schematicpreview_getSideWidget();

      if (widget != null && entry != null) {
         try {
            int x = this.posX + this.totalWidth - this.infoWidth;
            int height = Math.min(this.infoHeight, this.parent.getMaxInfoHeight());
            int allowedHeight = height - (currentY - this.posY);
            widget.setSchematic(entry.getFullPath());
            widget.renderPreviewAndOverlay(drawContext, x, currentY, this.infoWidth, allowedHeight);
         } catch (Throwable throwable) {
            ink.xiuming.xtweak.feature.litematica.preview.PreviewRenderGuard.failed = true;
            ink.xiuming.xtweak.feature.XtweakLog.once("litematicaPreview.renderFail", "投影预览", "渲染",
                    "预览渲染抛异常，本次会话内已关闭预览：{}", throwable.toString());
         }
      }
   }
}
