package ink.xiuming.xtweak.feature.litematica.preview;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.util.StringRepresentable;

public record ItemIconState(String itemId, ItemIconState.Pos pos) {
   public static final Codec<ItemIconState> CODEC = Codec.withAlternative(
      RecordCodecBuilder.create(
         inst -> inst.group(
               Codec.STRING.fieldOf("itemId").forGetter(ItemIconState::itemId), ItemIconState.Pos.CODEC.fieldOf("pos").forGetter(ItemIconState::pos)
            )
            .apply(inst, ItemIconState::new)
      ),
      Codec.STRING.xmap(ItemIconState::new, ItemIconState::itemId)
   );

   public ItemIconState(String itemId) {
      this(itemId, ItemIconState.Pos.DEFAULT);
   }

   public static enum Pos implements StringRepresentable {
      DEFAULT("default"),
      CENTER("center"),
      DEFAULT_WITH_SCHEMATIC("default with schematic");

      public static final Codec<ItemIconState.Pos> CODEC = StringRepresentable.fromValues(ItemIconState.Pos::values);
      public static final List<ItemIconState.Pos> VALUES = List.of(DEFAULT, CENTER, DEFAULT_WITH_SCHEMATIC);
      private final String key;

      private Pos(String key) {
         this.key = key;
      }

      public ItemIconState.Pos next() {
         return VALUES.get((VALUES.indexOf(this) + 1) % VALUES.size());
      }

      public String getSerializedName() {
         return this.key;
      }
   }
}
