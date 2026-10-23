package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.CrossbowNoCooldown;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemCooldowns;

/**
 * <b>「无冷却弩」的主注入</b>：{@code ItemCooldowns.addCooldown(ItemStack, int)} 的 HEAD。
 *
 * <p>javap 实测（1.21.11）：{@code class_1796} 有两个 {@code addCooldown} 重载 ——
 * {@code (ItemStack, int)}（弩装填结算走这个）与 {@code (Identifier, int)}（按冷却组）。
 * 本类只拦 <b>ItemStack</b> 那个，且只在 {@link CrossbowNoCooldown#shouldCancelCooldown}
 * 判定成立时 cancel：<b>只弩、只客户端</b>。</p>
 *
 * <p>为什么不拦 {@code (Identifier, int)}：那条被 {@code UseCooldown}/{@code ServerboundPlayerAction}
 * 等共用，取消它会把所有物品的冷却一起抹掉（任务书明确警告过）。</p>
 */
@Mixin(ItemCooldowns.class)
public abstract class CrossbowNoCooldownMixin
{
    @Inject(
            method = "addCooldown(Lnet/minecraft/world/item/ItemStack;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void xtweak$skipCrossbowCooldown(ItemStack stack, int ticks, CallbackInfo ci)
    {
        ink.xiuming.xtweak.feature.XtweakLog.once("diag.crossbow.addCooldown", "无冷却弩", "诊断", "addCooldown 拦截器 已触发（本会话只打这一条）");
        if (CrossbowNoCooldown.shouldCancelCooldown(stack))
        {
            // 只有弩、只有客户端：这次冷却不记。
            ci.cancel();
        }
    }
    /**
     * 另一个重载：{@code addCooldown(Identifier, int)}（按冷却组）。
     *
     * <p>原版两条路径都可能用到它（{@code UseCooldown} 按组件分组时）。
     * 只取消<b>冷却组名里含 crossbow</b> 的，其它物品一律原样。</p>
     */
    @Inject(
            method = "addCooldown(Lnet/minecraft/resources/Identifier;I)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void xtweak$skipCrossbowGroupCooldown(net.minecraft.resources.Identifier group, int ticks,
            CallbackInfo ci)
    {
        if (group != null && group.getPath().contains("crossbow")
                && CrossbowNoCooldown.isEnabled())
        {
            ci.cancel();
        }
    }
}