package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.ShieldStance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ConditionalItemModel;
import net.minecraft.client.renderer.item.properties.conditional.IsUsingItem;
import net.minecraft.client.renderer.item.properties.conditional.ItemModelPropertyTest;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

@Mixin(ConditionalItemModel.class)
public abstract class ShieldStanceShieldModelMixin
{
    @WrapOperation(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/item/properties/conditional/"
                            + "ItemModelPropertyTest;get(Lnet/minecraft/world/item/ItemStack;"
                            + "Lnet/minecraft/client/multiplayer/ClientLevel;"
                            + "Lnet/minecraft/world/entity/LivingEntity;I"
                            + "Lnet/minecraft/world/item/ItemDisplayContext;)Z"))
    private boolean xtweak$unblockedShieldModel(ItemModelPropertyTest property, ItemStack stack,
            ClientLevel level, LivingEntity entity, int seed, ItemDisplayContext context,
            Operation<Boolean> original)
    {
        boolean result = original.call(property, stack, level, entity, seed, context);

        if (result == false || !(property instanceof IsUsingItem))
        {
            return result;
        }

        return ShieldStance.shouldUseUnblockedShieldModel(stack, entity) == false;
    }
}
