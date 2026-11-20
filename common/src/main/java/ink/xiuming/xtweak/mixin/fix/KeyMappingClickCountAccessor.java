package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.KeyMapping;

@Mixin(KeyMapping.class)
public interface KeyMappingClickCountAccessor
{
    @Accessor("clickCount")
    int xtweak$clickCount();

    @Accessor("clickCount")
    void xtweak$setClickCount(int value);
}