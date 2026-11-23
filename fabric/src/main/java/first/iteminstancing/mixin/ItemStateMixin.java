package first.iteminstancing.mixin;

import first.iteminstancing.client.ItemBatchRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.ArrayList;
import java.util.List;

@Mixin(ItemStackRenderState.class)
public abstract class ItemStateMixin implements ItemBatchRenderer.ItemStateAccess {
    @Shadow private ItemDisplayContext displayContext;

    
    
    
    @Unique private ItemStack imo$stack;
    @Unique private List<Object> imo$identity;

    @Override public ItemStack imo$stack() {
        return imo$stack == null ? ItemStack.EMPTY : imo$stack;
    }

    @Override public void imo$stack(ItemStack stack) { imo$stack = stack; }

    @Override public List<Object> imo$identity() { return imo$identityOrCreate(); }

    @Unique private List<Object> imo$identityOrCreate() {
        List<Object> identity = imo$identity;
        if (identity == null) {
            identity = new ArrayList<>();
            imo$identity = identity;
        }
        return identity;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void imo$clear(CallbackInfo ci) {
        imo$stack = ItemStack.EMPTY;
        if (imo$identity != null) {
            imo$identity.clear();
        }
    }

    @Inject(method = "appendModelIdentityElement", at = @At("HEAD"))
    private void imo$identity(Object element, CallbackInfo ci) {
        imo$identityOrCreate().add(element);
    }
}
