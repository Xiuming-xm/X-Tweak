package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.FreestyleSwim;
import ink.xiuming.xtweak.feature.ShallowSwimming;
import net.minecraft.client.Minecraft;

/**
 * 客户端 tick 钩子 —— 驱动「浅水游泳」与「自由泳」这两件需要每 tick 做的事。
 *
 * <p><b>为什么单独建一个 mixin 而不是塞进 {@code MinecraftTickMixin}</b>：
 * 那个文件被并行开发的「收割自动换种子」占着，多个 mixin 同时注入
 * {@code Minecraft.tick()} 的 TAIL 是 Mixin 明确允许的（互不干扰，按注册顺序依次执行），
 * 所以这里用独立文件名，避免两边互相覆盖。</p>
 *
 * <p><b>注入点核对</b>（javap -p -c）：{@code Minecraft} 只有一个无参
 * {@code public void Minecraft.tick()}；它的偏移 626 才调
 * {@code ClientLevel.tick(BooleanSupplier)} → {@code tickEntities()} → 玩家 tick，
 * 所以 TAIL 是“本 tick 玩家物理已经跑完”的等价落点
 * （与「玩家 tick 之后」这一类钩子语义相同）。</p>
 *
 * <p>顺序说明：先 {@link ShallowSwimming}（把 {@code swimming} 状态置起来），
 * 再 {@link FreestyleSwim}（读这个状态锁 y 速度）—— 自由泳依赖浅水游泳的本地状态。</p>
 *
 * <p>用原版 {@code Minecraft.tick()} 而不是 Fabric API 的 {@code ClientTickEvents}：
 * X-Tweak 不把 Fabric API 当依赖（{@code 元数据} 里只在 recommends）。</p>
 */
@Mixin(Minecraft.class)
public abstract class MovementAssistTickMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$climbSwimTick(CallbackInfo ci)
    {
        ShallowSwimming.onClientTick();
        FreestyleSwim.onClientTick();
    }
}
