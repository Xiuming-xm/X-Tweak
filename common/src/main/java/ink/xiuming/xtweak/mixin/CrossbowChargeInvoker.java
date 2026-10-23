package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

/**
 * <b>访问 {@code CrossbowItem.tryLoadProjectiles(LivingEntity, ItemStack)}</b>
 * （私有静态，intermediary {@code method_7767}）。
 *
 * <p>javap 实测：它先取弹药、把弹药写进 {@code CHARGED_PROJECTILES} 组件，
 * 成功返回 true —— 也就是<b>原版"把弩变成已装填"的唯一入口</b>。
 * 瞬间装填直接调它，不再去模拟"按住使用"，从而彻底避免起手/取消的抖动。</p>
 */
@Mixin(CrossbowItem.class)
public interface CrossbowChargeInvoker
{
    @Invoker(value = "method_7767", remap = false)
    static boolean xtweak$tryLoadProjectiles(LivingEntity entity, ItemStack stack)
    {
        throw new AssertionError("mixin invoker");
    }
}