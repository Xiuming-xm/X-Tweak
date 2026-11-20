package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public interface ElytraBounceEntityAccessor
{
    @Invoker("setSharedFlag")
    void xtweak$setSharedFlag(int flag, boolean value);
}
