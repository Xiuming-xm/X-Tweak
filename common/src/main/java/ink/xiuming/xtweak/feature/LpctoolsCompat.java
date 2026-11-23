package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.Minecraft;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;


public final class LpctoolsCompat
{
    private static long lastValidSearchTick = -1L;
    private static int lastWatchedMaterialCount = -1;

    private LpctoolsCompat()
    {
    }

    
    public static void noteSearchHit()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.level != null)
        {
            lastValidSearchTick = minecraft.level.getGameTime();
        }
    }

    






    







    public static boolean noteConsumption(Predicate<ItemStack> test)
    {
        if (test == null)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return false;
        }

        int total = ShulkerExtraction.countMatching(minecraft.player,
                stack -> stack.getMaxStackSize() > 1 && test.test(stack));
        boolean consumed = lastWatchedMaterialCount >= 0 && total < lastWatchedMaterialCount;
        lastWatchedMaterialCount = total;

        return consumed;
    }

    public static boolean hasRecentSearchHit()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || lastValidSearchTick < 0L)
        {
            return false;
        }

        return minecraft.level.getGameTime() - lastValidSearchTick <= 40L;
    }

    public static boolean available()
    {
        return ModRequirements.areAllLoaded("lpctools", "quickshulker");
    }

    public static boolean enabled()
    {
        return available() && SupplySettings.lpctoolsQuickShulkerEnabled();
    }

    public static boolean shouldPauseFilling()
    {
        
        
        return enabled() && ShulkerExtraction.isBusy()
                && ShulkerExtraction.playerHasTargetInHand() == false;
    }

    
    public static boolean requestFromShulker(Object restockTest)
    {
        if (enabled() == false || restockTest == null)
        {
            XtweakLog.once("lpctoolsCompat.notEnabled", "LPCTools兼容", "请求",
                    "LPCTools 搜索失败，但潜影盒兼容未启用（enabled={}，restockTest={}）",
                    enabled(), restockTest == null ? "null" : restockTest.getClass().getSimpleName());

            return false;
        }

        try
        {
            java.lang.reflect.Method test = findStackTest(restockTest);

            if (test == null)
            {
                XtweakLog.once("lpctoolsCompat.noTest", "LPCTools兼容", "请求",
                        "找不到 IRestockTest.isStackOk，无法判断潜影盒里的物品是否可补货（类型 {}）",
                        restockTest.getClass().getName());

                return false;
            }

            test.setAccessible(true);
            boolean queued = ShulkerExtraction.request(stack -> {
                try
                {
                    Object result = test.invoke(restockTest, stack);

                    return result instanceof Boolean value && value;
                }
                catch (Throwable ignored)
                {
                    return false;
                }
            });

            if (queued == false)
            {
                XtweakLog.once("lpctoolsCompat.notQueued", "LPCTools兼容", "请求",
                        "LPCTools 搜索失败，但潜影盒取物未排队：{}",
                        ShulkerExtraction.lastReason());
            }

            return queued;
        }
        catch (Throwable throwable)
        {
            XtweakLog.once("lpctoolsCompat.error", "LPCTools兼容", "请求",
                    "LPCTools 搜索失败后的潜影盒请求异常：{}", throwable.toString());

            return false;
        }
    }

    
    public static boolean isStackOk(Object restockTest, net.minecraft.world.item.ItemStack stack)
    {
        if (restockTest == null || stack == null)
        {
            return false;
        }

        java.lang.reflect.Method test = findStackTest(restockTest);

        if (test == null)
        {
            return false;
        }

        try
        {
            test.setAccessible(true);

            return Boolean.TRUE.equals(test.invoke(restockTest, stack));
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static java.lang.reflect.Method findStackTest(Object test)
    {
        for (Class<?> type : test.getClass().getInterfaces())
        {
            try
            {
                return type.getMethod("isStackOk", net.minecraft.world.item.ItemStack.class);
            }
            catch (Throwable ignored)
            {
            }
        }

        try
        {
            return test.getClass().getDeclaredMethod("isStackOk", net.minecraft.world.item.ItemStack.class);
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}
