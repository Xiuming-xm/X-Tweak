package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

/**
 * <b>访问 {@code CrossbowItem.performShooting(...)}</b>（intermediary {@code method_7777}）。
 *
 * <p>{@code CrossbowItem.use} 在"已装填"时调用的就是它（javap 实测偏移 46），
 * 也就是<b>真正开火</b>的那一步。我们直接调它，就不必经过 {@code use} ——
 * 从而避免"按住右键时原版先射一发、再进入装填流程"的时序问题。</p>
 *
 * <p>签名（javap）：{@code (Level, LivingEntity, InteractionHand, ItemStack, float, float, LivingEntity)}。
 * 这里用默认值调用（power 取 1.0，其余交给原版）。</p>
 */
@Mixin(CrossbowItem.class)
public interface CrossbowShootInvoker
{
    /**
     * 用原版方式发射已装填的弩。
     *
     * <p>{@code performShooting} 是 <b>protected</b>（非静态），所以这里用实例方法调用；
     * 通过 {@code CrossbowItem} 的某个实例拿不到（它是物品单例，但仍需 entity/level），
     * 因此改为直接调静态包装 —— 见 {@link #xtweak$performShooting}。</p>
     */
    @Invoker(value = "method_7777", remap = false)
    void xtweak$shoot(net.minecraft.world.level.Level level, LivingEntity shooter,
            InteractionHand hand, ItemStack stack, float power, float uncertainty,
            LivingEntity target);

    /**
     * 便捷入口：从玩家所在世界取 Level 后调用原版 {@code performShooting}。
     *
     * <p>只处理主手/副手，power 用 1.0（满蓄力），不指定目标。</p>
     */
    static void xtweak$performShooting(net.minecraft.client.player.LocalPlayer player,
            InteractionHand hand, ItemStack stack)
    {
        if (player == null || player.level() == null || stack == null || stack.isEmpty())
        {
            return;
        }

        net.minecraft.world.item.Item item = stack.getItem();

        if (item instanceof CrossbowItem crossbow)
        {
            // 通过 invoker 接口调用实例方法（CrossbowItem 是单例物品，可直接强转）。
            ((CrossbowShootInvoker) crossbow).xtweak$shoot(player.level(), player, hand, stack,
                    1.0F, 0.0F, null);
        }
    }
}