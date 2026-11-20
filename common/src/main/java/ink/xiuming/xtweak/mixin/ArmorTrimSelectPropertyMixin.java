package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import ink.xiuming.xtweak.feature.armortrim.ArmorTrimItemFix;
import ink.xiuming.xtweak.feature.armortrim.ArmorTrimProperty;

@Mixin(SelectItemModelProperties.class)
public abstract class ArmorTrimSelectPropertyMixin
{
    @Shadow
    @Final
    private static ExtraCodecs.LateBoundIdMapper<Identifier, SelectItemModelProperty.Type<?, ?>> ID_MAPPER;

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void xtweak$registerArmorTrimProperty(CallbackInfo ci)
    {
        ID_MAPPER.put(ArmorTrimItemFix.id("armor_trim"), ArmorTrimProperty.TYPE);
    }
}
