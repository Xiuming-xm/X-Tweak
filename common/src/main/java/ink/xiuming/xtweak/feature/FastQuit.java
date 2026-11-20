package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.server.IntegratedServer;

public final class FastQuit
{
    private static final String LOG_TAG = "快速退出";

    private static volatile IntegratedServer shuttingDownServer;

    private static boolean loggedActive;

    private FastQuit()
    {
    }

    public static boolean isEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.FAST_QUIT.getBooleanValue();
    }

    public static boolean shouldStopWaiting(IntegratedServer server)
    {
        if (server == null)
        {
            return true;
        }

        if (isEnabled() == false)
        {
            return server.isShutdown();
        }

        if (server.isShutdown())
        {
            return true;
        }

        if (shuttingDownServer != server)
        {
            shuttingDownServer = server;
            startBackgroundShutdown(server);
        }

        return true;
    }

    private static void startBackgroundShutdown(IntegratedServer server)
    {
        if (loggedActive == false)
        {
            loggedActive = true;
            XtweakLog.info(LOG_TAG, "生效",
                    "退出单人世界时立即返回标题界面，存档改在后台线程完成");
        }

        Thread thread = new Thread(() ->
        {
            try
            {
                if (server.isShutdown() == false)
                {
                    server.halt(true);
                }

                XtweakLog.info(LOG_TAG, "后台保存完成", "集成服务端已关闭，存档写入结束");
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "后台保存",
                        "集成服务端关闭时抛异常（存档可能未完整写入，请检查 latest.log）：{}",
                        XtweakLog.sanitize(String.valueOf(throwable)));
            }
        }, "X-Tweak Fast Quit Save");

        thread.setDaemon(true);
        thread.start();
    }
}
