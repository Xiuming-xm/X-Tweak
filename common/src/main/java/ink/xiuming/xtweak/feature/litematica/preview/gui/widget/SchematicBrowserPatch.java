package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

public interface SchematicBrowserPatch {
   default SchematicPreviewWidget schematicpreview_getSideWidget() {
      return null;
   }
}
