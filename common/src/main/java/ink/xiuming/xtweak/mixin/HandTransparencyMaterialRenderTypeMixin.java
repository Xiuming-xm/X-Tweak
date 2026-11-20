package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.Material;

import ink.xiuming.xtweak.feature.display.HandTransparency;

@Mixin(Material.class)
public abstract class HandTransparencyMaterialRenderTypeMixin
{
    @ModifyReturnValue(require = 0, method = "renderType", at = @At("RETURN"))
    private RenderType xtweak$translucentSpecialModel(RenderType original)
    {
        Material self = (Material) (Object) this;

        return (RenderType) HandTransparency.prepareSpecialModelRenderType(original, self.atlasLocation());
    }
}
