package ink.xiuming.xtweak.feature.opt;

import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;

public final class OptRuntimeTicker implements IClientTickHandler
{
    private static boolean installed;

    private OptRuntimeTicker()
    {
    }

    public static void register()
    {
        if (installed)
        {
            return;
        }

        try
        {
            TickHandler.getInstance().registerClientTickHandler(new OptRuntimeTicker());
            installed = true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn("优化/QoL", "注册 tick",
                    "注册优化分组的客户端 tick 回调失败: {}", throwable.toString());
        }
    }

    @Override
    public void onClientTick(Minecraft minecraft)
    {
        if (!IrisDebugPipelineCompat.isEnabled())
        {
            return;
        }

        IrisDebugPipelineCompat.tick();
    }
}
