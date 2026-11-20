package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/** 启动完成后做一次 GC（放在客户端初始化收尾）。 */
@Mixin(net.minecraft.client.Minecraft.class)
public abstract class LazyDfuMixin
{
    @Inject(method = "<init>(Lnet/minecraft/client/main/GameConfig;)V", at = @At("TAIL"))
    private void xtweak$afterInitGc(CallbackInfo ci)
    {
        if (XTweakConfigs.Features.LAZY_DFU.getBooleanValue()
                && PersonalConfig.LazyDfu.GC_AFTER_INIT.getBooleanValue())
        {
            System.gc();
        }
    }
}
