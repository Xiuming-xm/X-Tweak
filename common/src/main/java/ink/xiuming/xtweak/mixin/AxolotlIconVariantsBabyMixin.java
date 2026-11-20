package ink.xiuming.xtweak.mixin;

import com.mojang.serialization.MapCodec;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import ink.xiuming.xtweak.feature.AxolotlIconVariants;

@Mixin(ConditionalItemModelProperties.class)
public abstract class AxolotlIconVariantsBabyMixin
{
    @Accessor("ID_MAPPER")
    private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ConditionalItemModelProperty>> xtweak$getIdMapper()
    {
        throw new AssertionError("mixin accessor was not applied");
    }

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void xtweak$registerAxolotlBabyProperty(CallbackInfo ci)
    {
        AxolotlIconVariants.registerConditionalProperties(xtweak$getIdMapper());
    }
}
