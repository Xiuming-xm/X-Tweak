package ink.xiuming.xtweak.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;

import ink.xiuming.xtweak.feature.armortrim.ArmorTrimItemFix;

@Mixin(ItemModelGenerator.class)
public abstract class ArmorTrimItemModelGeneratorMixin
{
    @WrapOperation(
            method = {"processFrames", "createSideElements"},
            at = @At(value = "NEW",
                    target = "(Lorg/joml/Vector3fc;Lorg/joml/Vector3fc;Ljava/util/Map;)"
                            + "Lnet/minecraft/client/renderer/block/model/BlockElement;"))
    private static BlockElement xtweak$expandLayers(Vector3fc to, Vector3fc from,
            Map<Direction, BlockElementFace> faces, Operation<BlockElement> original,
            @Local(argsOnly = true) int layerIndex)
    {
        if (ArmorTrimItemFix.isEnabled() == false || layerIndex <= 0)
        {
            return original.call(to, from, faces);
        }

        return original.call(
                ArmorTrimItemFix.expand(to, layerIndex, faces.containsKey(Direction.WEST) == false),
                ArmorTrimItemFix.expand(from, layerIndex, faces.containsKey(Direction.EAST)),
                faces);
    }
}
