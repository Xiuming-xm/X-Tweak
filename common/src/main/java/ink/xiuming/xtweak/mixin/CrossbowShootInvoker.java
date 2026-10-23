package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * <b>访问 {@code CrossbowItem.performShooting(...)}</b>（intermediary {@code method_7777}）。
 *
 * <h2>为什么用「类 mixin + abstract 实例方法」</h2>
 *
 * <p>{@code CrossbowItem} 是<b>类</b>不是接口，所以 {@code @Mixin} 不能写成 {@code interface}
 * （实机报过错：{@code @Mixin target type mismatch: net.minecraft.class_1764 is not an interface}）。
 * 正确写法是 {@code public abstract class}，把 {@code @Invoker} 声明成
 * {@code abstract} 实例方法，通过 {@code (CrossbowShootInvoker) (Object) crossbowItem} 调用。</p>
 *
 * <p>javap 实测 {@code CrossbowItem.use} 在"已装填"时调的就是它（偏移 46），
 * 也就是真正开火的那一步。直接调用它就能绕开 {@code use}，
 * 避免"按住右键时原版先射一发、再进入装填流程"。</p>
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowShootInvoker
{
    /**
     * 原版 {@code performShooting}。
     *
     * <p>javap 签名：{@code (Level, LivingEntity, InteractionHand, ItemStack, float, float, LivingEntity)}
     * —— 后两个 float 是 power / uncertainty，最后一个 LivingEntity 是 target。</p>
     */
    @Invoker(value = "method_7777", remap = false)
    public abstract void xtweak$shoot(Level level, LivingEntity shooter, InteractionHand hand,
            ItemStack stack, float power, float uncertainty, LivingEntity target);
}