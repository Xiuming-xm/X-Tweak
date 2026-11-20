package ink.xiuming.xtweak.feature.litematica.preview.gui;

import fi.dy.masa.malilib.gui.GuiTextInputBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import net.minecraft.Optionull;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;
import ink.xiuming.xtweak.feature.litematica.preview.ItemIconState;

public class GuiEntryIconEdit extends GuiTextInputBase {
   private final GuiEntryIconEdit.Feedback feedback;
   private String lastInput = "";
   private ItemIconState.Pos pos = ItemIconState.Pos.DEFAULT;

   public GuiEntryIconEdit(Screen parent, @Nullable ItemIconState oldState, GuiEntryIconEdit.Feedback feedback) {
      super(64, "gui.schematicpreview.change_directory_icon", (String)Optionull.map(oldState, ItemIconState::itemId), parent);
      this.feedback = feedback;
      if (oldState != null) {
         this.lastInput = oldState.itemId();
         this.pos = oldState.pos();
      }

      this.setWidthAndHeight(260, 125);
   }

   public void initGui() {
      int x = this.dialogLeft + 10;
      int y = this.dialogTop + 70;
      this.addButton(new ButtonGeneric(x, y, 240, 20, this.getPosButtonText(), new String[0]), (button, i) -> {
         this.pos = this.pos.next();
         button.setDisplayString(this.getPosButtonText());
         this.apply();
      });
      y += 25;
      x += this.createButton(x, y, ButtonType.OK) + 2;
      x += this.createButton(x, y, ButtonType.RESET) + 2;
      this.createButton(x, y, ButtonType.CANCEL);
   }

   private String getPosButtonText() {
      return I18n.get("gui.schematicpreview.change_directory_icon.pos", new Object[]{this.pos.getSerializedName()});
   }

   protected boolean applyValue(String s) {
      this.lastInput = s;
      return this.apply();
   }

   protected boolean apply() {
      return this.feedback.accept(new ItemIconState(this.lastInput, this.pos));
   }

   public interface Feedback {
      boolean accept(ItemIconState var1);
   }
}
