package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class OnOffButton extends AbstractWidget {
   private final Component name;
   private final BooleanConsumer listener;
   private final Identifier onSprite;
   private final Identifier onSpriteFocused;
   private final Identifier offSprite;
   private final Identifier offSpriteFocused;
   private boolean on;

   public OnOffButton(
      int width,
      int height,
      Component name,
      BooleanConsumer listener,
      Identifier onSprite,
      Identifier onSpriteFocused,
      Identifier offSprite,
      Identifier offSpriteFocused
   ) {
      super(0, 0, width, height, CommonComponents.EMPTY);
      this.name = name;
      this.listener = listener;
      this.onSprite = onSprite;
      this.onSpriteFocused = onSpriteFocused;
      this.offSprite = offSprite;
      this.offSpriteFocused = offSpriteFocused;
      this.updateTooltip();
   }

   protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
      context.blitSprite(
         RenderPipelines.GUI_TEXTURED,
         this.on ? (this.isHovered() ? this.offSpriteFocused : this.offSprite) : (this.isHovered() ? this.onSpriteFocused : this.onSprite),
         this.getX(),
         this.getY(),
         this.getWidth(),
         this.getHeight()
      );
   }

   protected void updateWidgetNarration(NarrationElementOutput builder) {
      this.defaultButtonNarrationText(builder);
   }

   public void onClick(MouseButtonEvent click, boolean doubled) {
      this.on = !this.on;
      this.listener.accept(this.on);
      this.updateTooltip();
   }

   private void updateTooltip() {
      this.setTooltip(
         Tooltip.create(Component.translatable(this.on ? "button.schematicpreview.disable" : "button.schematicpreview.enable", new Object[]{this.name}))
      );
   }
}
