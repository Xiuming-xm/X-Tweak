package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.AttackCanSprint;
import net.minecraft.client.player.LocalPlayer;

/**
 * <b>长矛冲刺攻击不打断疾跑</b> —— 挂在 {@code LocalPlayer.aiStep()} 的 <b>TAIL</b>。
 *
 * <h2>为什么在 TAIL 补状态，而不是去拦那 4 处 setSprinting</h2>
 *
 * <p>javap 实测 {@code LocalPlayer.aiStep()} 里有 4 处 {@code setSprinting(Z)}：
 * 偏移 396 / 440 是 {@code true}（起跑），466 / 481 是 {@code false}（停跑）。
 * 用 {@code @Redirect} + {@code ordinal} 去点名「使用物品那一条」虽然能行，
 * 但原版一旦调整顺序就会错位（本工程踩过这个坑）。这里改成<b>事后校正</b>：
 * 让原版照常跑完，再按「该不该还在疾跑」把状态补回来 —— 序号怎么变都不影响。</p>
 *
 * <h2>时序上的关键点</h2>
 *
 * <p>{@code LocalPlayer.tick()} 是「{@code super.tick() → aiStep() → sendIsSprintingIfNeeded()}」，
 * 所以在本注入点（aiStep TAIL）把状态补成 {@code true} 之后，
 * {@code sendIsSprintingIfNeeded()} 看到的是「一直没变」⇒ <b>不会每 tick 刷 START_SPRINTING 包</b>。
 * 只有真正被清掉的那一帧才会由 {@link AttackCanSprint#resendStartSprinting} 补一条。</p>
 *
 * <p>开关沿用「攻击不打断疾跑」，且只在<b>手持带 {@code ATTACK_RANGE} 组件的武器</b>
 * （长矛类）时生效 —— 普通吃东西 / 拉弓 / 举盾不受影响。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class SpearDashSprintMixin
{
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void xtweak$keepSprintingWhileDashing(CallbackInfo ci)
    {
        LocalPlayer self = (LocalPlayer) (Object) this;

        if (AttackCanSprint.shouldKeepSprintingWhileUsing(self) == false)
        {
            return;
        }

        self.setSprinting(true);
        AttackCanSprint.resendStartSprinting(self);
    }
}