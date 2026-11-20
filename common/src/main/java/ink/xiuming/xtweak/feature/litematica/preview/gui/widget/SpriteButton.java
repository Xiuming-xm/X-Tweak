package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import net.minecraft.resources.Identifier;

public class SpriteButton extends ButtonGeneric {
   private final Identifier sprite;

   public SpriteButton(int x, int y, int width, int height, Identifier sprite) {
      super(x, y, width, height, "", new String[0]);
      this.sprite = sprite;
      this.renderDefaultBackground = true;
   }

   public void render(GuiContext drawContext, int mouseX, int mouseY, boolean selected) {
      super.render(drawContext, mouseX, mouseY, selected);
      if (this.hovered) {
         RenderUtils.drawOutline(drawContext, this.x - 1, this.y - 1, this.width + 2, this.height + 2, -1);
      }
   }

   protected Identifier getTexture(boolean isMouseOver) {
      return this.sprite;
   }
}
