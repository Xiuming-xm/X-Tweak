package ink.xiuming.xtweak.mixin;

import java.util.function.Function;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.rendertype.RenderType;

import ink.xiuming.xtweak.feature.display.HandTransparency;

@Mixin(Model.class)
public abstract class HandTransparencyModelRenderTypeMixin
{
    @WrapOperation(
            require = 0,
            method = "renderType(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object xtweak$translucentSpecialModel(Function<?, ?> function, Object identifier,
            Operation<Object> original)
    {
        Object result = original.call(function, identifier);

        return HandTransparency.prepareSpecialModelRenderType(result, identifier);
    }
}
