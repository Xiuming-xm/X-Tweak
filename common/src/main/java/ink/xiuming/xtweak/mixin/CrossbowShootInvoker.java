package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

@Mixin(CrossbowItem.class)
public abstract class CrossbowShootInvoker
{
    @Invoker(value = "method_7777", remap = false)
    public abstract void xtweak$shoot(Level level, LivingEntity shooter, InteractionHand hand,
            ItemStack stack, float power, float uncertainty, LivingEntity target);
}