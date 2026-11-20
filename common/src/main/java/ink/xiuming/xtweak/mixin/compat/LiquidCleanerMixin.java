package ink.xiuming.xtweak.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShulkerExtraction;

/**
 * 静默开盒期间如果 LPCTools 自己看到了一次 GUIOpened，先不要真的把流体清理关掉。
 * 我们的菜单不显示界面，但其他模组/瞬间状态仍可能让 LPCTools 走进 disableTool；
 * 等取物结束再让它按原逻辑判断。
 */
@Mixin(targets = "lpctools.tools.liquidCleaner.LiquidCleaner")
public abstract class LiquidCleanerMixin
{
    @Inject(method = "disableTool", at = @At("HEAD"), cancellable = true)
    private static void xtweak$keepAliveWhileStealthMenu(String reason, CallbackInfo ci)
    {
        if ("GUIOpened".equals(reason) && ShulkerExtraction.isBusy())
        {
            ci.cancel();
        }
    }
}
