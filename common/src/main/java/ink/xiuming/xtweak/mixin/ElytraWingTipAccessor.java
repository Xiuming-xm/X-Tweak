package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import ink.xiuming.xtweak.feature.ElytraWingModels;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;

@Mixin(ElytraModel.class)
public interface ElytraWingTipAccessor extends ElytraWingModels
{
    @Override
    @Accessor("leftWing")
    ModelPart xtweak$getLeftWing();

    @Override
    @Accessor("rightWing")
    ModelPart xtweak$getRightWing();
}
