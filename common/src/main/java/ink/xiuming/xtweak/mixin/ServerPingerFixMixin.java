package ink.xiuming.xtweak.mixin;

import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

@Mixin(net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.class)
public abstract class ServerPingerFixMixin
{
    @Mutable
    @Final
    @Shadow
    static ThreadPoolExecutor THREAD_POOL;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void xtweak$fixPingPool(CallbackInfo ci)
    {
        if (XTweakConfigs.Features.SERVER_PINGER_FIX.getBooleanValue() == false)
        {
            return;
        }

        try
        {
            final ThreadFactory factory = THREAD_POOL.getThreadFactory();
            THREAD_POOL.shutdown();
            THREAD_POOL = new ThreadPoolExecutor(1, Integer.MAX_VALUE,
                    PersonalConfig.ServerPingerFix.KEEP_ALIVE_SECONDS.getIntegerValue(), TimeUnit.SECONDS,
                    new SynchronousQueue<>(), factory);
        }
        catch (RuntimeException ignored)
        {
        }
    }
}
