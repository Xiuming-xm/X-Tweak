package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.LpctoolsCompat;
import ink.xiuming.xtweak.feature.ServerInventoryState;
import ink.xiuming.xtweak.feature.ShulkerExtraction;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;


@Mixin(targets = "lpctools.util.HandRestock")
public abstract class HandRestockMixin
{
    @Inject(method = "search", at = @At("RETURN"), cancellable = true)
    private static void xtweak$searchShulker(@Coerce Object restockTest, int offhandPriority,
            CallbackInfoReturnable<Integer> cir)
    {
        int found = cir.getReturnValueI();
        LocalPlayer player = Minecraft.getInstance().player;

        
        
        if (LpctoolsCompat.enabled()
                && ShulkerExtraction.isBusy() && ShulkerExtraction.playerHasTargetInHand())
        {
            cir.setReturnValue(-2);

            return;
        }

        
        
        
        if (found >= 0 && player != null && player.containerMenu != null
                && found < player.containerMenu.slots.size())
        {
            ItemStack clientStack = player.containerMenu.slots.get(found).getItem();

            if (clientStack.getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof ShulkerBoxBlock)
            {
                XtweakLog.once("lpctoolsCompat.shulkerGuard", "LPCTools兼容", "请求",
                        "LPCTools 命中了潜影盒物品，已拒绝并改为从潜影盒取内容物");

                if (LpctoolsCompat.enabled())
                {
                    LpctoolsCompat.requestFromShulker(restockTest);
                }

                cir.setReturnValue(-1);
                return;
            }
        }

        if (found == -1)
        {
            if (LpctoolsCompat.enabled())
            {
                if (LpctoolsCompat.hasRecentSearchHit() == false)
                {
                    
                    
                    
                    boolean hasShulkerTarget = ShulkerExtraction.findAvailable(
                            stack -> LpctoolsCompat.isStackOk(restockTest, stack)).isEmpty() == false;

                    if (hasShulkerTarget == false)
                    {
                        XtweakLog.once("lpctoolsCompat.noRecentUse", "LPCTools兼容", "请求",
                                "LPCTools 背包与潜影盒里都没有补货物，本次不取潜影盒");

                        return;
                    }

                    XtweakLog.once("lpctoolsCompat.initialSupply", "LPCTools兼容", "请求",
                            "LPCTools 背包里没有散装目标物品，但潜影盒里有，开始首次取物");
                }

                XtweakLog.once("lpctoolsCompat.hook", "LPCTools兼容", "请求",
                        "HandRestock.search 返回 -1，开始尝试从潜影盒补货");

                LpctoolsCompat.requestFromShulker(restockTest);
            }

            return;
        }

        if (found == -2)
        {
            LpctoolsCompat.noteSearchHit();
        }
        else if (player != null && player.containerMenu != null
                && found >= 0 && found < player.containerMenu.slots.size()
                && player.containerMenu.slots.get(found).container instanceof Inventory)
        {
            
            
            LpctoolsCompat.noteSearchHit();
        }

        
        
        if (LpctoolsCompat.enabled() == false)
        {
            return;
        }

        if (player == null || player.containerMenu == null)
        {
            return;
        }

        ItemStack serverStack = ItemStack.EMPTY;

        if (found == -2)
        {
            serverStack = ServerInventoryState.get(player, player.getInventory(), Inventory.SLOT_OFFHAND);
        }
        else if (found >= 0 && found < player.containerMenu.slots.size())
        {
            var slot = player.containerMenu.slots.get(found);

            if (slot.container instanceof Inventory inventory)
            {
                serverStack = ServerInventoryState.get(player, inventory, slot.getContainerSlot());
            }
            else
            {
                return;
            }
        }
        else
        {
            return;
        }

        if (serverStack.isEmpty() || LpctoolsCompat.isStackOk(restockTest, serverStack) == false)
        {
            XtweakLog.once("lpctoolsCompat.ghost", "LPCTools兼容", "请求",
                    "LPCTools 搜索命中客户端假物品，已改为潜影盒补货");

            LpctoolsCompat.requestFromShulker(restockTest);
            cir.setReturnValue(-1);
        }
        else if (ShulkerExtraction.isBusy() == false)
        {
            
            
            boolean low = ShulkerExtraction.shouldPreSupply(
                    stack -> LpctoolsCompat.isStackOk(restockTest, stack));
            boolean consumed = LpctoolsCompat.noteConsumption(
                    stack -> LpctoolsCompat.isStackOk(restockTest, stack));

            if (low && consumed)
            {
                LpctoolsCompat.requestFromShulker(restockTest);
            }
        }
    }
}
