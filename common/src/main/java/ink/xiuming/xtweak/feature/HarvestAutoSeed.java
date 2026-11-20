package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class HarvestAutoSeed
{
    private static final int OFFHAND_SWAP_BUTTON = 40;

    private static final int INVENTORY_MENU_ID = 0;

    private static BlockPos pendingPos;
    private static Direction pendingFace;
    private static boolean pendingOffhand;

    private static int previousSelectedSlot = -1;
    private static int offhandSwapMenuSlot = -1;

    private static int mainHandSwapMenuSlot = -1;
    private static int mainHandSwapButton = -1;

    private static boolean swapOffhand;

    private static Item swappedItem;

    private static boolean replanting;

    private HarvestAutoSeed()
    {
    }

    public static boolean isMature(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof CropBlock crop)
        {
            return crop.isMaxAge(state);
        }

        if (block instanceof CocoaBlock)
        {
            return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        }

        if (block instanceof NetherWartBlock)
        {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        }

        return false;
    }

    public static boolean tryHarvest(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult,
            MultiPlayerGameMode gameMode)
    {
        if (SelfActionGuard.isOwned())
        {
            return false;
        }

        if (XTweakConfigs.Features.CLIENT_HARVEST.getBooleanValue() == false)
        {
            return false;
        }

        if (player == null || gameMode == null || hand != InteractionHand.MAIN_HAND)
        {
            return false;
        }

        if (replanting)
        {
            return false;
        }

        if (pendingPos != null)
        {
            return false;
        }

        BlockPos pos = hitResult.getBlockPos();
        BlockState state = player.level().getBlockState(pos);

        if (isMature(state) == false)
        {
            return false;
        }

        boolean offhand = true;

        swapOffhand = offhand;

        if (PersonalConfig.ClientHarvest.AUTO_SEED.getBooleanValue())
        {
            ItemStack seed = seedFor(player, pos, state);

            if (seed.isEmpty() == false && hasSeed(player, seed.getItem()))
            {
                if (holdsItem(player, seed.getItem(), offhand) == false)
                {
                    swapSeedIn(player, gameMode, seed.getItem(), offhand);
                }
            }
        }

        pendingPos = pos;
        pendingFace = hitResult.getDirection();
        pendingOffhand = offhand;

        boolean started;

        try
        {
            started = gameMode.startDestroyBlock(pos, hitResult.getDirection());
        }
        catch (RuntimeException e)
        {
            pendingPos = null;
            pendingFace = null;
            pendingOffhand = false;
            settleSwap(player, gameMode);

            XtweakLog.warn("客户端收割", "破坏成熟作物",
                    "startDestroyBlock 抛异常，已撤销待补种并换回原来的手: {}", e.toString());

            return false;
        }

        if (started == false)
        {
            pendingPos = null;
            pendingFace = null;
            pendingOffhand = false;
            settleSwap(player, gameMode);

            XtweakLog.once("clientHarvest.destroyRejected", "客户端收割", "破坏成熟作物",
                    "这次破坏没有被接受（冒险模式 / 领地保护 / 世界边界 / 被其它模组取消？），"
                            + "本次不接管右键，已撤销待补种并换回种子");

            return false;
        }

        return true;
    }

    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;

        if (player == null || gameMode == null)
        {
            pendingPos = null;
            pendingFace = null;
            pendingOffhand = false;
            clearSwapState();
            return;
        }

        if (pendingPos == null)
        {
            if (hasOutstandingSwap())
            {
                XtweakLog.debug("客户端收割", "补偿收尾",
                        "发现一次未收尾的换种子记录（上一次补种被打断），本 tick 补做换回");
                settleSwap(player, gameMode);
            }

            return;
        }

        BlockPos pos = pendingPos;
        Direction face = pendingFace;
        boolean offhand = pendingOffhand;

        pendingPos = null;
        pendingFace = null;
        pendingOffhand = false;

        BlockHitResult hitResult = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
        InteractionHand hand = offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;

        replanting = true;

        try
        {
            gameMode.useItemOn(player, hand, hitResult);
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn("客户端收割", "自动补种", "补种调用抛异常，仍会换回原来的手: {}", e.toString());
        }
        finally
        {
            replanting = false;

            if (PersonalConfig.ClientHarvest.AUTO_SWAP_BACK.getBooleanValue())
            {
                settleSwap(player, gameMode);
            }
            else
            {
                clearSwapState();
            }
        }
    }

    private static ItemStack seedFor(LocalPlayer player, BlockPos pos, BlockState state)
    {
        Item item = state.getBlock().asItem();

        if (item != null && item != Items.AIR)
        {
            return new ItemStack(item);
        }

        return state.getCloneItemStack(player.level(), pos, false);
    }

    private static boolean hasSeed(LocalPlayer player, Item item)
    {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < 36; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return true;
            }
        }

        return false;
    }

    private static boolean holdsItem(LocalPlayer player, Item item, boolean offhand)
    {
        ItemStack held = offhand ? player.getOffhandItem() : player.getMainHandItem();

        return held.isEmpty() == false && held.getItem() == item;
    }


    private static boolean hasOutstandingSwap()
    {
        return previousSelectedSlot >= 0 || offhandSwapMenuSlot >= 0 || mainHandSwapMenuSlot >= 0;
    }

    private static void clearSwapState()
    {
        previousSelectedSlot = -1;
        offhandSwapMenuSlot = -1;
        mainHandSwapMenuSlot = -1;
        mainHandSwapButton = -1;
        swapOffhand = false;
        swappedItem = null;
    }

    private static boolean swapSeedIn(LocalPlayer player, MultiPlayerGameMode gameMode, Item item, boolean offhand)
    {
        Inventory inventory = player.getInventory();

        if (hasOutstandingSwap())
        {
            return false;
        }

        previousSelectedSlot = inventory.getSelectedSlot();
        swapOffhand = offhand;

        int hotbarSlot = findHotbarSlot(inventory, item);

        if (hotbarSlot < 0)
        {
            int inventorySlot = findMainInventorySlot(inventory, item);

            if (inventorySlot < 0)
            {
                clearSwapState();
                return false;
            }

            if (offhand)
            {
                return swapToOffhand(gameMode, player, toMenuSlot(inventorySlot), item);
            }

            if (Minecraft.getInstance().screen == null)
            {
                clearSwapState();
                XtweakLog.once("clientHarvest.noScreenSwap", "客户端收割", "换种子",
                        "种子在主背包里、需要发容器点击换到手上，但当前没有打开背包界面（服务端会拒绝这次点击）；"
                                + "本次跳过补种。把种子放进快捷栏，或打开背包再右键，即可正常补种");
                return false;
            }

            int menuSlot = toMenuSlot(inventorySlot);
            int button = inventory.getSelectedSlot();
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, button, ClickType.SWAP, player);
            mainHandSwapMenuSlot = menuSlot;
            mainHandSwapButton = button;
            return true;
        }

        if (offhand)
        {
            return swapToOffhand(gameMode, player, toMenuSlot(hotbarSlot), item);
        }

        inventory.setSelectedSlot(hotbarSlot);
        return true;
    }

    private static boolean swapToOffhand(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, Item item)
    {
        gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);

        if (player.getOffhandItem().is(item) == false)
        {
            clearSwapState();

            XtweakLog.once("clientHarvest.offhandNotApplied", "客户端收割", "换种子",
                    "副手换装点击发出后副手仍是 {}（期望 {}）—— 这次点击没有生效（服务端可能拒绝了这次 SWAP），"
                            + "已放弃换种子，不会发反向 SWAP",
                    player.getOffhandItem().getItem(), item);

            return false;
        }

        offhandSwapMenuSlot = menuSlot;
        swappedItem = item;
        return true;
    }

    private static void settleSwap(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (hasOutstandingSwap() == false)
        {
            clearSwapState();

            return;
        }

        boolean offhand = swapOffhand;

        try
        {
            if (offhand)
            {
                if (offhandSwapMenuSlot >= 0)
                {
                    ItemStack offhandStack = player.getOffhandItem();
                    boolean stillOurs = swappedItem != null
                            && (offhandStack.isEmpty() || offhandStack.is(swappedItem));

                    if (stillOurs)
                    {
                        gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, offhandSwapMenuSlot,
                                OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);
                    }
                    else if (offhandStack.isEmpty() == false)
                    {
                        XtweakLog.once("clientHarvest.offhandChanged", "客户端收割", "换回副手",
                                "收尾时副手已经不是本轮换进去的 {}（现在是 {}）—— 跳过反向 SWAP，只清记账，"
                                        + "避免把两边物品错位", swappedItem, offhandStack.getItem());
                    }
                }

                return;
            }

            if (previousSelectedSlot >= 0)
            {
                player.getInventory().setSelectedSlot(previousSelectedSlot);
            }

            if (mainHandSwapMenuSlot >= 0)
            {
                gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, mainHandSwapMenuSlot,
                        mainHandSwapButton, ClickType.SWAP, player);
            }
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn("客户端收割", "换回原槽位",
                    "换回时抛异常（服务端可能拒绝了这次容器点击），已清掉记账: {}", e.toString());
        }
        finally
        {
            clearSwapState();
        }
    }

    private static int findHotbarSlot(Inventory inventory, Item item)
    {
        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMainInventorySlot(Inventory inventory, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return i;
            }
        }

        return -1;
    }

    private static int toMenuSlot(int inventorySlot)
    {
        return inventorySlot < 9 ? inventorySlot + 36 : inventorySlot;
    }
}
