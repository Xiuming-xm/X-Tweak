package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.player.LocalPlayer;

/**
 * <b>无冷却弩 · 自动发射的每 tick 驱动</b>。
 *
 * <p>挂在 {@code LocalPlayer.tick()} 的 TAIL（与工程的 {@code LocalFlightPlayerMixin}
 * 同一套写法）：单人暂停时 {@code LocalPlayer} 不 tick，天然不会在暂停里乱射。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerAutoFireMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$autoFire(CallbackInfo ci)
    {
        CrossbowNoCooldown.onClientTick();
    }
}