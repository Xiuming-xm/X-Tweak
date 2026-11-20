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

/** LPCTools 的搜索失败后再尝试从潜影盒排队取物。 */
@Mixin(targets = "lpctools.util.HandRestock")
public abstract class HandRestockMixin
{
    @Inject(method = "search", at = @At("RETURN"), cancellable = true)
    private static void xtweak$searchShulker(@Coerce Object restockTest, int offhandPriority,
            CallbackInfoReturnable<Integer> cir)
    {
        int found = cir.getReturnValueI();
        LocalPlayer player = Minecraft.getInstance().player;

        // 取物菜单开着，但手里已有同种目标物品：让 LPCTools 继续清理，
        // 不要让它对着潜影盒菜单做 restock（-2 = 已在手上/副手，restock 会直接跳过）。
        if (LpctoolsCompat.enabled()
                && ShulkerExtraction.isBusy() && ShulkerExtraction.playerHasTargetInHand())
        {
            cir.setReturnValue(-2);

            return;
        }

        // 不让 LPCTools 把“潜影盒物品”当成补货物。fluid cleaner 的 offhandPriority=-1 时，
        // restock 会把 search 命中的槽位直接 SWAP 到副手；如果命中潜影盒，就会把整盒
        // （例如装着黏液块的那一盒）塞到副手。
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
                    // 背包里完全没有散装目标物品时，LPCTools 第一次 search 必然返回 -1，
                    // 不能因此永远不取潜影盒。只要潜影盒里确实有目标物品就允许起始一次；
                    // 取出的散装物品会写进背包，后续正常命中，不会反复开盒。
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
            // 只把“玩家背包里的真实物品”算作最近命中；潜影盒菜单里的命中不算，
            // 否则范围外反复打开盒菜单也会被误判成“刚用完”。
            LpctoolsCompat.noteSearchHit();
        }

        // LPCTools 搜索到的是客户端背包时，可能命中“服务端早已用完”的假物品。
        // 用服务端最后确认过的槽位复核；假物品按未找到处理，并改为潜影盒补货。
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
            // 每次都让动态阈值看到当前总量（消耗/空闲都算一次采样），
            // 但只有真的消耗了物品才开盒，避免 LPCTools 在范围外扫描时误触发。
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
