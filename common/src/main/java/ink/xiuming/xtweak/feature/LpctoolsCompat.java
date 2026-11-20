package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.Minecraft;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;

/** LPCTools 的 HandRestock 只会看当前容器槽位；这里把潜影盒取物接到它前面。 */
public final class LpctoolsCompat
{
    private static long lastValidSearchTick = -1L;
    private static int lastWatchedMaterialCount = -1;

    private LpctoolsCompat()
    {
    }

    /** LPCTools 搜索命中过真实物品时调用；用于判断“刚用完”而不是“范围外一直空手”。 */
    public static void noteSearchHit()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.level != null)
        {
            lastValidSearchTick = minecraft.level.getGameTime();
        }
    }

    /**
     * 最近是否真的有一件可补货物品在背包里。
     *
     * <p>LPCTools 的流体清理/填充工具即使附近没有目标，也会每 tick 调一次 search；
     * 如果只看到 search 返回 -1 就开盒，范围外也会白取一组。这里要求最近 40 tick
     * 内 search 曾命中过真实物品，才认为是“刚用完补货”。</p>
     */
    /**
     * 只有“这一轮确实消耗了物品”才允许提前补货。
     *
     * <p>LPCTools 的流体清理/填充在范围外也会每 tick 调 search，命中背包里的物品
     * 并不代表它正在消耗。之前的预补充只要 search 命中且数量低就开盒，所以在
     * 特殊距离下会反复取物。这里记录上一次看到的同种物品总数，只有总数下降
     * （真的用掉了一个）才返回 true。</p>
     */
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
        // 手里有目标物品时，即使正在开盒也可以继续清理；
        // 只有手里空了、必须等这一组取过来时才暂停。
        return enabled() && ShulkerExtraction.isBusy()
                && ShulkerExtraction.playerHasTargetInHand() == false;
    }

    /** 让 LPCTools 的 IRestockTest 也能复用同一套潜影盒扫描。 */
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

    /** 供 LPCTools 搜索命中客户端假物品时复核服务端真值。 */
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
