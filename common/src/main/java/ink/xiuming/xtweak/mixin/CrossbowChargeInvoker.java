package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

@Mixin(CrossbowItem.class)
public interface CrossbowChargeInvoker
{
    @Invoker(value = "method_7767", remap = false)
    static boolean xtweak$tryLoadProjectiles(LivingEntity entity, ItemStack stack)
    {
        throw new AssertionError("mixin invoker");
    }
}