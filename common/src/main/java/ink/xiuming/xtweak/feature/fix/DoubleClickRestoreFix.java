package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

public final class DoubleClickRestoreFix
{
    public static final long WINDOW_MILLIS = 250L;

    private static int collectedSlot = -1;

    private static long collectedAt = 0L;

    private DoubleClickRestoreFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DOUBLE_CLICK_RESTORE_FIX.getBooleanValue();
    }

    public static void onSlotClicked(ClickType clickType, Slot slot)
    {
        if (isEnabled() == false || clickType != ClickType.PICKUP_ALL || slot == null)
        {
            return;
        }

        FeatureGuard.run(XTweakConfigs.Features.DOUBLE_CLICK_RESTORE_FIX, "记录一次双击收集", () ->
        {
            collectedSlot = slot.index;
            collectedAt = Util.getMillis();
        });
    }

    public static boolean shouldDowngradeToPickup(Slot lastClickSlot)
    {
        if (isEnabled() == false)
        {
            return false;
        }

        return FeatureGuard.call(XTweakConfigs.Features.DOUBLE_CLICK_RESTORE_FIX, "压制重复的双击收集",
                () -> computeDowngrade(lastClickSlot), Boolean.FALSE);
    }

    private static boolean computeDowngrade(Slot lastClickSlot)
    {
        if (collectedSlot < 0 || lastClickSlot == null || lastClickSlot.index != collectedSlot)
        {
            return false;
        }

        long now = Util.getMillis();

        if (now - collectedAt >= WINDOW_MILLIS)
        {
            collectedSlot = -1;
            return false;
        }

        collectedAt = now;
        return true;
    }
}
