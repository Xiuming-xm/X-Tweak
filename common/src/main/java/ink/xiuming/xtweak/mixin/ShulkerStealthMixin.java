package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ServerInventoryState;
import ink.xiuming.xtweak.feature.ShulkerExtraction;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;









@Mixin(ClientPacketListener.class)
public abstract class ShulkerStealthMixin
{
    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void xtweak$stealthShulkerOpen(ClientboundOpenScreenPacket packet, CallbackInfo ci)
    {
        if (ShulkerExtraction.shouldStealthOpen(packet.getType()) == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            return;
        }

        try
        {
            AbstractContainerMenu menu = packet.getType().create(packet.getContainerId(), player.getInventory());
            player.containerMenu = menu;
            ShulkerExtraction.onStealthMenuOpened(packet.getContainerId());
            XtweakLog.debug("全局取物", "潜影盒", "已静默接管盒菜单 syncId={}（不显示界面）",
                    packet.getContainerId());
            ci.cancel();
        }
        catch (Throwable t)
        {
            
            ci.cancel();
            XtweakLog.warn("全局取物", "潜影盒", "静默接管盒菜单失败：{}", t.toString());
            ShulkerExtraction.onStealthOpenFailed("静默接管盒菜单失败：" + t);
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void xtweak$serverSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null && player.containerMenu != null
                && packet.getSlot() >= 0 && packet.getSlot() < player.containerMenu.slots.size())
        {
            var slot = player.containerMenu.slots.get(packet.getSlot());

            if (slot.container instanceof Inventory inventory)
            {
                ServerInventoryState.onServerSlot(player, inventory, slot.getContainerSlot(), packet.getItem());
            }
        }

        if (ShulkerExtraction.isBusy())
        {
            ShulkerExtraction.onServerSlot(packet.getContainerId(), packet.getSlot(), packet.getItem());
        }
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void xtweak$serverContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null && player.containerMenu != null)
        {
            java.util.List<ItemStack> items = packet.items();

            for (int i = 0; i < items.size() && i < player.containerMenu.slots.size(); ++i)
            {
                var slot = player.containerMenu.slots.get(i);

                if (slot.container instanceof Inventory inventory)
                {
                    ServerInventoryState.onServerSlot(player, inventory, slot.getContainerSlot(), items.get(i));
                }
            }
        }

        if (ShulkerExtraction.isBusy())
        {
            ShulkerExtraction.onServerContent(packet.containerId(), packet.items());
        }
    }
}
