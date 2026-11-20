package ink.xiuming.xtweak.feature.opt;

import java.util.concurrent.TimeoutException;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ConnectionTimeoutGuard
{
    private ConnectionTimeoutGuard()
    {
    }

    public static boolean shouldIgnore(Throwable cause)
    {
        return cause instanceof TimeoutException
                && XTweakConfigs.Features.DISABLE_CONNECTION_TIMEOUT.getBooleanValue();
    }
}
