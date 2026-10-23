package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * <b>「无冷却弩 · 自动发射」的松开检测</b>：使用键从"按下"变成"松开"时补一次装填。
 *
 * <p>用户口径：「搭配秒装填，能否每次松开右键后装填一次，确保松开时都装上一根箭」。
 * 挂在 {@code Minecraft.handleKeybinds()} 的 TAIL：那里按键状态已经更新，
 * 我们只做一次"上一 tick 按下 / 这一 tick 松开"的比较，然后交给
 * {@link CrossbowNoCooldown#onUseKeyReleased()} 补装填（走原版 useItem，服务端正常校验）。</p>
 *
 * <p>只在客户端、只在持弩时动作；弓等其它物品完全不受影响。</p>
 */
@Mixin(Minecraft.class)
public abstract class CrossbowUseReleaseMixin
{
    /** 上一 tick 使用键是否按下。 */
    @org.spongepowered.asm.mixin.Unique
    private boolean xtweak$useWasDown;

    @Inject(method = "handleKeybinds", at = @At("TAIL"), require = 0)
    private void xtweak$onKeybinds(CallbackInfo ci)
    {
        Minecraft minecraft = (Minecraft) (Object) this;

        if (minecraft.options == null || minecraft.options.keyUse == null)
        {
            return;
        }

        boolean down = minecraft.options.keyUse.isDown();

        if (this.xtweak$useWasDown && down == false)
        {
            CrossbowNoCooldown.onUseKeyReleased();
        }

        this.xtweak$useWasDown = down;
    }
}