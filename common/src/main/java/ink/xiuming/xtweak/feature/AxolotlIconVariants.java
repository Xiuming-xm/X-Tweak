package ink.xiuming.xtweak.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class AxolotlIconVariants
{
    public static final Identifier VARIANT_PROPERTY_ID = Identifier.fromNamespaceAndPath("xtweak", "axolotl_variant");

    public static final Identifier BABY_PROPERTY_ID = Identifier.fromNamespaceAndPath("xtweak", "axolotl_baby");

    public static final float VARIANT_STEP = 0.01F;

    public static final int VANILLA_VARIANT_COUNT = 5;

    private AxolotlIconVariants()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.AXOLOTL_BUCKET_FIX.getBooleanValue();
    }

    public static boolean showBaby()
    {
        return PersonalConfig.AxolotlIconVariants.BABY.getBooleanValue();
    }

    public static void registerConditionalProperties(
            ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ConditionalItemModelProperty>> idMapper)
    {
        idMapper.put(BABY_PROPERTY_ID, BabyProperty.INSTANCE.type());
    }

    public static void registerSelectProperties(
            ExtraCodecs.LateBoundIdMapper<Identifier, SelectItemModelProperty.Type<?, ?>> idMapper)
    {
        idMapper.put(VARIANT_PROPERTY_ID, VariantProperty.TYPE);
    }

    public static void registerProperties(
            ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends RangeSelectItemModelProperty>> idMapper)
    {
        idMapper.put(VARIANT_PROPERTY_ID, LegacyVariantProperty.INSTANCE.type());
        idMapper.put(BABY_PROPERTY_ID, LegacyBabyProperty.INSTANCE.type());
    }

    public static final class VariantProperty implements SelectItemModelProperty<String>
    {
        public static final VariantProperty INSTANCE = new VariantProperty();

        private final MapCodec<VariantProperty> codec = MapCodec.unit(this);

        public static final SelectItemModelProperty.Type<VariantProperty, String> TYPE =
                SelectItemModelProperty.Type.create(INSTANCE.codec, Codec.STRING);

        private VariantProperty()
        {
        }

        @Override
        public String get(ItemStack stack, ClientLevel level, LivingEntity entity, int seed, ItemDisplayContext context)
        {
            if (isEnabled() == false)
            {
                return null;
            }

            Axolotl.Variant variant = stack.get(DataComponents.AXOLOTL_VARIANT);

            if (variant == null)
            {
                return null;
            }

            if (variant.getId() >= VANILLA_VARIANT_COUNT)
            {
                return null;
            }

            return variant.getSerializedName();
        }

        @Override
        public SelectItemModelProperty.Type<VariantProperty, String> type()
        {
            return TYPE;
        }

        @Override
        public Codec<String> valueCodec()
        {
            return Codec.STRING;
        }
    }

    public static final class BabyProperty implements ConditionalItemModelProperty
    {
        public static final BabyProperty INSTANCE = new BabyProperty();

        private final MapCodec<BabyProperty> codec = MapCodec.unit(this);

        private BabyProperty()
        {
        }

        @Override
        public boolean get(ItemStack stack, ClientLevel level, LivingEntity entity, int seed, ItemDisplayContext context)
        {
            if (isEnabled() == false || showBaby() == false)
            {
                return false;
            }

            return isBabyBucket(stack);
        }

        @Override
        public MapCodec<? extends ConditionalItemModelProperty> type()
        {
            return this.codec;
        }
    }

    public static final class LegacyVariantProperty implements RangeSelectItemModelProperty
    {
        public static final LegacyVariantProperty INSTANCE = new LegacyVariantProperty();

        private final MapCodec<LegacyVariantProperty> codec = MapCodec.unit(this);

        private LegacyVariantProperty()
        {
        }

        @Override
        public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed)
        {
            if (isEnabled() == false)
            {
                return 0.0F;
            }

            Axolotl.Variant variant = stack.get(DataComponents.AXOLOTL_VARIANT);

            if (variant == null)
            {
                return 0.0F;
            }

            if (variant.getId() >= VANILLA_VARIANT_COUNT)
            {
                return 0.0F;
            }

            return variant.getId() * VARIANT_STEP;
        }

        @Override
        public MapCodec<? extends RangeSelectItemModelProperty> type()
        {
            return this.codec;
        }
    }

    public static final class LegacyBabyProperty implements RangeSelectItemModelProperty
    {
        public static final float BABY_VALUE = 1.0F;

        public static final LegacyBabyProperty INSTANCE = new LegacyBabyProperty();

        private final MapCodec<LegacyBabyProperty> codec = MapCodec.unit(this);

        private LegacyBabyProperty()
        {
        }

        @Override
        public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed)
        {
            if (isEnabled() == false || showBaby() == false)
            {
                return 0.0F;
            }

            return isBabyBucket(stack) ? BABY_VALUE : 0.0F;
        }

        @Override
        public MapCodec<? extends RangeSelectItemModelProperty> type()
        {
            return this.codec;
        }
    }

    private static boolean isBabyBucket(ItemStack stack)
    {
        CustomData data = stack.get(DataComponents.BUCKET_ENTITY_DATA);

        if (data == null || data.isEmpty())
        {
            return false;
        }

        CompoundTag tag = data.copyTag();

        return tag.getIntOr(AGE_KEY, ADULT_AGE) < 0;
    }

    private static final String AGE_KEY = "Age";

    private static final int ADULT_AGE = 0;
}
