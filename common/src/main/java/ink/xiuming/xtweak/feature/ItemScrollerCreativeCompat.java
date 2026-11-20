package ink.xiuming.xtweak.feature;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.AbstractContainerScreenInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * ItemScroller 的「丢弃所有同类物品」在创造模式背包里不工作。
 *
 * <p>ItemScroller 原逻辑依赖当前 HandledScreen 的 hoveredSlot / 容器关系，
 * 创造模式的 ItemPickerMenu / SlotWrapper 组合会让它提前退出。这里直接在
 * KeybindCallbacks 入口接管创造模式下的这个快捷键，按当前槽位所在容器
 * 找出所有同物品槽位，再调用原版 slotClicked(..., THROW) 丢弃。</p>
 */
public final class ItemScrollerCreativeCompat
{
    private static boolean initialized;
    private static Method getSlotUnderMouse;
    private static Object dropMatchingKeybind;
    private static Object dropMatchingToggle;

    private ItemScrollerCreativeCompat()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ITEMSCROLLER_CREATIVE_COMPAT.getBooleanValue();
    }

    public static boolean onKeyAction(KeyAction action, IKeybind key)
    {
        if (action != KeyAction.PRESS || isEnabled() == false)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || (minecraft.screen instanceof CreativeModeInventoryScreen) == false)
        {
            return false;
        }

        if (init() == false || key != dropMatchingKeybind || toggleEnabled() == false)
        {
            return false;
        }

        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) minecraft.screen;
        Slot hovered = hoveredSlot(screen);

        if (hovered == null || hovered.getItem().isEmpty())
        {
            return false;
        }

        ItemStack reference = hovered.getItem().copy();
        Object container = hovered.container;
        List<Slot> matches = new ArrayList<>();

        for (Slot slot : screen.getMenu().slots)
        {
            if (slot.container == container
                    && slot.getItem().isEmpty() == false
                    && ItemStack.isSameItemSameComponents(slot.getItem(), reference))
            {
                matches.add(slot);
            }
        }

        if (matches.isEmpty())
        {
            return false;
        }

        try
        {
            AbstractContainerScreenInvoker invoker = (AbstractContainerScreenInvoker) screen;

            for (Slot slot : matches)
            {
                invoker.xtweak$slotClicked(slot, slot.index, 1, ClickType.THROW);
            }

            XtweakLog.once("itemscrollerCreativeCompat.drop", "ItemScroller兼容", "丢弃",
                    "创造模式背包：已丢弃 " + matches.size() + " 组同类物品");

            return true;
        }
        catch (Throwable t)
        {
            XtweakLog.once("itemscrollerCreativeCompat.fail", "ItemScroller兼容", "丢弃",
                    "创造模式丢弃失败：" + t.getClass().getSimpleName() + ": " + t.getMessage());

            return false;
        }
    }

    private static Slot hoveredSlot(AbstractContainerScreen<?> screen)
    {
        try
        {
            return (Slot) getSlotUnderMouse.invoke(null, screen);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static boolean toggleEnabled()
    {
        try
        {
            return (boolean) dropMatchingToggle.getClass().getMethod("getBooleanValue")
                    .invoke(dropMatchingToggle);
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    private static boolean init()
    {
        if (initialized)
        {
            return true;
        }

        try
        {
            Class<?> accessor = Class.forName("fi.dy.masa.itemscroller.util.AccessorUtils");
            getSlotUnderMouse = accessor.getMethod("getSlotUnderMouse", AbstractContainerScreen.class);

            Class<?> hotkeys = Class.forName("fi.dy.masa.itemscroller.config.Hotkeys");
            Field dropField = hotkeys.getField("DROP_ALL_MATCHING");
            Object hotkey = dropField.get(null);
            dropMatchingKeybind = hotkey.getClass().getMethod("getKeybind").invoke(hotkey);

            Class<?> toggles = Class.forName("fi.dy.masa.itemscroller.config.Configs$Toggles");
            dropMatchingToggle = toggles.getField("DROP_MATCHING").get(null);

            initialized = true;
            return true;
        }
        catch (Throwable t)
        {
            XtweakLog.once("itemscrollerCreativeCompat.init", "ItemScroller兼容", "初始化",
                    "ItemScroller 创造兼容初始化失败：" + t.getClass().getSimpleName() + ": " + t.getMessage());

            return false;
        }
    }
}
