package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ShallowSwimming;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 浅水游泳的<b>决策点</b>注入 —— 这是真正让它生效的那一次。
 *
 * <p><b>目标核对</b>（1.21.11 官方映射 jar，{@code javap -p -c}）：</p>
 * <pre>
 * // Entity（intermediary method_5790）
 * public void updateSwimming() {
 *     if (this.isSwimming()) this.setSwimming(this.isSprinting() &amp;&amp; this.isInWater() &amp;&amp; !this.isPassenger());
 *     else this.setSwimming(this.isSprinting() &amp;&amp; this.isUnderWater() &amp;&amp; !this.isPassenger()
 *             &amp;&amp; this.level().getFluidState(this.blockPosition()).is(FluidTags.WATER));
 * }
 *
 * // Player 覆写（偏移 0-22）：abilities.flying 时 setSwimming(false)，否则 invokespecial Avatar.updateSwimming()
 * public void updateSwimming();
 *
 * // 调用者：Entity.baseTick() 偏移 98 —— 即"每 tick 开头"
 * </pre>
 *
 * <p><b>为什么要挂在这里</b>：原版是在 {@code baseTick()}（每 tick 开头）判定游泳状态，
 * 而水里 {@code LocalPlayer} 的疾跑逻辑会在同一 tick 稍后把 {@code isSprinting()} 置回 false，
 * 所以只在 {@code Minecraft.tick()} 结尾强制置位的话，下一 tick 的判定点会立刻把它清掉 ——
 * 表现就是<b>完全没反应</b>。在 {@code updateSwimming} 的 TAIL 覆盖结果，
 * 既在判定点上、又早于本 tick 的 {@code travel()}，当 tick 立刻生效。</p>
 *
 * <p>只对 {@code LocalPlayer} 生效；{@code Player} 是注入目标类，{@code this instanceof LocalPlayer}
 * 既排除其它玩家实体，也排除集成服务器里的服务端玩家。</p>
 */
@Mixin(Player.class)
public abstract class PlayerUpdateSwimmingMixin
{
    @Inject(method = "updateSwimming", at = @At("TAIL"))
    private void xtweak$forceShallowSwim(CallbackInfo ci)
    {
        // 注意必须先转 Object：mixin 类与 LocalPlayer 没有继承关系，
        // 直接写 `this instanceof LocalPlayer p` 会被 javac 判为“不可能的类型转换”而编译报错
        if ((Object) this instanceof LocalPlayer player)
        {
            ShallowSwimming.onUpdateSwimmingTail(player);
        }
    }
}
