package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ExtraClimbable;
import ink.xiuming.xtweak.feature.StepHeightAssist;
import net.minecraft.client.player.LocalPlayer;

/**
 * 客户端玩家 tick 钩子 —— 驱动「步高增强」与「额外攀爬」这两件需要每 tick 做的事。
 *
 * <p><b>注入点选 {@code LocalPlayer.tick()} 的 TAIL</b>（javap：{@code public void tick()}，
 * 末尾偏移 185 是这一支唯一的 {@code areturn} 之后的 {@code return}；
 * intermediary 名与父类 {@code Entity.tick()} 同一方法族，即 {@code method_5773}）。
 * 方法体开头先调 {@code AbstractClientPlayer.tick()} → {@code Player/LivingEntity.tick()} →
 * {@code aiStep()} → {@code travel()} → {@code move()}，之后才发位置包
 * （偏移 144 {@code sendPosition()}），所以 TAIL 正好落在：</p>
 *
 * <ul>
 *   <li>本 tick 的移动<b>已经算完</b> —— 这里写下的 {@code deltaMovement} 会被下一 tick 的
 *       {@code travelInAir} 使用（与常见的 {@code TickEvent.Post} 同一时序，分析文档 §C-2 坑 3
 *       要求的“{@code travel()} 之后、{@code move()} 之前生效”的等价落点）；</li>
 *   <li>游戏暂停（单人）时 {@code LocalPlayer} 根本不会 tick —— 不需要额外判 {@code Minecraft.isPaused()}，
 *       也不会在暂停中反复往 {@code deltaMovement} 里塞速度。</li>
 * </ul>
 *
 * <p>另外两个功能不需要 tick：{@code ExtraClimbable} 只动速度，
 * 而「攀爬加速 / 不减速」由 {@link LivingEntityClimbMixin} 在 {@code handleOnClimbable} 里就地完成。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerTickMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$movementAssistTick(CallbackInfo ci)
    {
        StepHeightAssist.onClientTick();
        ExtraClimbable.onClientTick();
    }
}
