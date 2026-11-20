package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import ink.xiuming.xtweak.feature.AxolotlIconVariants;

@Mixin(SelectItemModelProperties.class)
public abstract class AxolotlIconVariantsVariantMixin
{
    @Accessor("ID_MAPPER")
    private static ExtraCodecs.LateBoundIdMapper<Identifier, SelectItemModelProperty.Type<?, ?>> xtweak$getIdMapper()
    {
        throw new AssertionError("mixin accessor was not applied");
    }

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void xtweak$registerAxolotlVariantProperty(CallbackInfo ci)
    {
        AxolotlIconVariants.registerSelectProperties(xtweak$getIdMapper());
    }
}
