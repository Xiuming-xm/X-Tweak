package ink.xiuming.xtweak.feature;

public final class SelfActionGuard
{
    private static String currentOwner;

    private SelfActionGuard()
    {
    }

    public static void runOwned(String ownerId, Runnable action)
    {
        if (action == null)
        {
            return;
        }

        String previous = currentOwner;
        currentOwner = ownerId == null ? "" : ownerId;

        try
        {
            action.run();
        }
        finally
        {
            currentOwner = previous;
        }
    }

    public static boolean isOwned()
    {
        return currentOwner != null;
    }

    public static boolean isOwnedBy(String ownerId)
    {
        return currentOwner != null && currentOwner.equals(ownerId == null ? "" : ownerId);
    }

    public static void resetForTick()
    {
        if (currentOwner == null)
        {
            return;
        }

        XtweakLog.debug("自主动作凭证", "兜底清理",
                "上一刻残留的凭证（owner={}）没有在 finally 里清掉，已强制清除："
                        + "请检查是否有动作没有用 runOwned 包起来", currentOwner);

        currentOwner = null;
    }
}
