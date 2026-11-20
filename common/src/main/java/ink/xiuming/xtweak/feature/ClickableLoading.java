package ink.xiuming.xtweak.feature;

import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ReloadInstance;

public final class ClickableLoading
{
    private static ReloadInstance pending;

    private static java.util.function.Consumer<Optional<Throwable>> onFinish;

    private static int done;

    private ClickableLoading()
    {
    }

    public static boolean isEnabled()
    {
        return SkipLoadingScreenManager.shouldDetachLoadingOverlay();
    }

    public static boolean begin(ReloadInstance reload,
            java.util.function.Consumer<Optional<Throwable>> finish)
    {
        if (isEnabled() == false || reload == null || finish == null)
        {
            return false;
        }

        try
        {
            if (reload.isDone())
            {
                return false;
            }
        }
        catch (Throwable error)
        {
            return false;
        }

        pending = reload;
        onFinish = finish;
        return true;
    }

    public static void onClientTick()
    {
        ReloadInstance reload = pending;

        if (reload == null)
        {
            return;
        }

        try
        {
            if (reload.isDone() == false)
            {
                return;
            }
        }
        catch (Throwable error)
        {
            pending = null;
            onFinish = null;
            XtweakLog.warn("加载时可交互", "查询重载状态", "查询失败，交回原版收尾（遮罩已被摘掉）", error);
            return;
        }

        java.util.function.Consumer<Optional<Throwable>> finish = onFinish;
        pending = null;
        onFinish = null;

        try
        {
            reload.checkExceptions();
            finish.accept(Optional.empty());
        }
        catch (Throwable error)
        {
            try
            {
                finish.accept(Optional.of(error));
            }
            catch (Throwable ignored)
            {
            }
        }

        done++;
    }

    public static String stats()
    {
        return "detached=" + done;
    }

    public static void reset()
    {
        pending = null;
        onFinish = null;
    }
}