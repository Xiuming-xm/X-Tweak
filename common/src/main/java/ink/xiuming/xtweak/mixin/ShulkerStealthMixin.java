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

/**
 * 让自动潜影盒取物完全在后台完成，不弹出潜影盒界面。
 *
 * <p>参考 UniTerm 的隐形菜单做法：拦截服务端开屏包，跳过原版
 * {@code HandledScreens.open(...)}，只手工建立 {@code player.containerMenu} 镜像。
 * 之后的点击、槽位同步都作用在这个镜像菜单上；关闭时由 {@link ShulkerExtraction}
 * 发关闭包并复位菜单。玩家自己开的容器不会被拦截。</p>
 */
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
            // 构造失败也不能把 UI 漏给玩家；直接取消原版开屏，让状态机走失败收尾。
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
