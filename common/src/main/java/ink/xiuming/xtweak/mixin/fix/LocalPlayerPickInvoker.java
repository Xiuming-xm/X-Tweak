package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import ink.xiuming.xtweak.compat.MixinTargets;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

@Mixin(LocalPlayer.class)
public interface LocalPlayerPickInvoker
{
    @Invoker(value = MixinTargets.SPEAR_NORMAL_PICK, remap = false)
    static HitResult xtweak$normalPick(Entity entity, double blockRange, double entityRange, float partialTick)
    {
        throw new AssertionError("mixin invoker");
    }
}