package ink.xiuming.xtweak.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface PbGameModeAccessor
{
    @Accessor("destroyProgress")
    float getDestroyProgress();

    @Accessor("destroyProgress")
    void setDestroyProgress(float value);

    @Accessor("isDestroying")
    boolean isDestroyingBlock();

    @Accessor("destroyBlockPos")
    BlockPos getDestroyBlockPos();

    @Accessor("destroyingItem")
    ItemStack getDestroyingItem();

    @Accessor("destroyDelay")
    int getDestroyDelay();

    @Accessor("destroyDelay")
    void setDestroyDelay(int value);
}
