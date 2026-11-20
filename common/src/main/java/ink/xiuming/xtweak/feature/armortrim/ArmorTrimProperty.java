package ink.xiuming.xtweak.feature.armortrim;

import java.util.Objects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

public final class ArmorTrimProperty implements SelectItemModelProperty<ArmorTrimProperty.Data>
{
    public static final Type<ArmorTrimProperty, Data> TYPE =
            Type.create(MapCodec.unit(new ArmorTrimProperty()), Data.CODEC);

    @Override
    public Data get(ItemStack stack, ClientLevel level, LivingEntity entity, int seed,
            ItemDisplayContext context)
    {
        ArmorTrim trim = stack.get(DataComponents.TRIM);

        if (trim == null)
        {
            return null;
        }

        Identifier pattern = unwrapId(trim.pattern());
        Identifier material = unwrapId(trim.material());

        if (pattern == null || material == null)
        {
            return null;
        }

        return new Data(pattern, material);
    }

    @Override
    public Codec<Data> valueCodec()
    {
        return Data.CODEC;
    }

    @Override
    public Type<ArmorTrimProperty, Data> type()
    {
        return TYPE;
    }

    private static Identifier unwrapId(Holder<?> holder)
    {
        ResourceKey<?> key = holder.unwrapKey().orElse(null);

        return key == null ? null : key.identifier();
    }

    public record Data(Identifier pattern, Identifier material)
    {
        public static final Codec<Data> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("pattern").forGetter(Data::pattern),
                Identifier.CODEC.fieldOf("material").forGetter(Data::material)
        ).apply(instance, Data::new));

        @Override
        public boolean equals(Object obj)
        {
            if (obj instanceof Data(Identifier dataPattern, Identifier dataMaterial))
            {
                return Objects.equals(this.pattern, dataPattern)
                        && Objects.equals(this.material, dataMaterial);
            }

            return false;
        }
    }
}
