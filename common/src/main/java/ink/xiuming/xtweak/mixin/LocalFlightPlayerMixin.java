package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.LocalFlightState;
import net.minecraft.client.player.LocalPlayer;

/**
 * 两项功能（客户端飞行 / 落地无伤）的<b>每 tick 驱动</b>（需求 #19）。
 *
 * <p>注入 {@code LocalPlayer.tick()} 的 {@code TAIL}（与工程里已有的
 * {@code LocalPlayerTickMixin} / {@code MinecraftTickMixin} 同一套写法与理由）：</p>
 * <ul>
 *   
 *   <li>单人游戏暂停时 {@code LocalPlayer} 根本不 tick ⇒ 不需要额外判
 *       {@code Minecraft.isPaused()}，也不会在暂停里反复施加飞行状态；</li>
 *   
 * </ul>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalFlightPlayerMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$localFlightTick(CallbackInfo ci)
    {
        LocalFlightState.onClientTick();
    }
}
