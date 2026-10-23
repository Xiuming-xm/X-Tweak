package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import ink.xiuming.xtweak.compat.MixinTargets;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

/**
 * <b>访问 {@code LocalPlayer.pick(Entity, double, double, float)}</b> 的接口 mixin。
 *
 * <p>那个方法是 <b>private static</b>（intermediary {@code method_76763}），
 * 是原版「不含 AttackRange 的普通拾取」：只吃方块/实体交互距离，
 * 正是长矛之外的正常判定。长矛交互修复复用它，所以用 {@code @Invoker} 开静态入口。</p>
 *
 * <p>参数顺序与原版一致：{@code (entity, blockRange, entityRange, partialTick)}
 * （javap：{@code method_76763(Lnet/minecraft/class_1297;DDF)Lnet/minecraft/class_239;}）。</p>
 */
@Mixin(LocalPlayer.class)
public interface LocalPlayerPickInvoker
{
    @Invoker(value = MixinTargets.SPEAR_NORMAL_PICK, remap = false)
    static HitResult xtweak$normalPick(Entity entity, double blockRange, double entityRange, float partialTick)
    {
        throw new AssertionError("mixin invoker");
    }
}