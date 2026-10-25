package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.ShieldInteractionFix;
import net.minecraft.client.Minecraft;

/**
 * <b>「举盾交互不冲突」的挂点</b>：{@code Minecraft.handleKeybinds()} 的 <b>HEAD</b>。
 *
 * <h2>为什么必须是 HEAD</h2>
 *
 * <p>原版 {@code handleKeybinds} 在 {@code player.isUsingItem()} 分支里用
 * {@code while (keyAttack.consumeClick()) {}} 把攻击点击<b>直接排空</b>；
 * 注入到 TAIL 或 {@code LocalPlayer.tick} 时点击计数已经是 0，拿不到「这一 tick 按了一下」。
 * HEAD 早于那段排空，是唯一能同时看到「点击」和「按住状态」的位置。</p>
 *
 * <p>{@code handleKeybinds} 只会在没有打开界面的情况下被 {@code Minecraft.tick} 调用，
 * 所以这里不需要再判 {@code screen}（{@link ShieldInteractionFix} 里仍留了一道保险）。</p>
 *
 * <p>开关关闭时辅助类第一行就返回，点击队列不动 ⇒ 与原版逐字一致。</p>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftShieldAttackMixin
{
    @Inject(method = "handleKeybinds()V", at = @At("HEAD"))
    private void xtweak$attackWhileBlocking(CallbackInfo ci)
    {
        ShieldInteractionFix.onHandleKeybinds((Minecraft) (Object) this);
    }
}
