package ink.xiuming.xtweak.feature.litematica.preview.render;

import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.util.FileType;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import ink.xiuming.xtweak.feature.litematica.preview.gui.widget.SchematicPreviewWidget;

public class PreviewsCache implements AutoCloseable {
   private final Map<Path, CompletableFuture<LitematicaSchematic>> schematics = new HashMap<>();
   private final Map<Path, SchematicPreviewWidget> smallWidgets = new HashMap<>();
   private boolean closed = false;

   public CompletableFuture<LitematicaSchematic> getSchematic(Path file) {
      this.closed = false;
      return this.schematics
         .computeIfAbsent(
            file,
            f -> CompletableFuture.supplyAsync(
               () -> LitematicaSchematic.createFromFile(f.getParent(), f.getFileName().toString(), FileType.fromFile(f)), Util.nonCriticalIoPool()
            )
         );
   }

   public SchematicPreviewWidget getSmallWidget(Path file) {
      this.closed = false;
      return this.smallWidgets.computeIfAbsent(file, f -> {
         SchematicPreviewWidget w = new SchematicPreviewWidget(this, false);
         w.setSchematic(f);
         return w;
      });
   }

   public void tickClose() {
      if (!this.closed && Minecraft.getInstance().screen == null) {
         this.close();
      }
   }

   @Override
   public void close() {
      this.schematics.values().forEach(f -> f.cancel(true));
      this.schematics.clear();
      this.smallWidgets.values().forEach(SchematicPreviewWidget::removed);
      this.smallWidgets.clear();
      this.closed = true;
   }
}
