package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.ExploitProbeGuard;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.world.item.ItemStack;

/**
 * 「禁用漏洞反查」的<b>铁砧重命名出口</b>（2026-10-18 新增）。
 *
 * <h2>1. 目标与注入点（javap 实测 1.21.11 官方映射）</h2>
 *
 * <pre>
 * target : net.minecraft.client.gui.screens.inventory.AnvilScreen
 *          （public class … extends ItemCombinerScreen&lt;AnvilMenu&gt;，这里写成 abstract class）
 * 方法   : public void slotChanged(AbstractContainerMenu, int, ItemStack)
 *          LVT 实测：slot 0 = this，1 = abstractContainerMenu，2 = i（槽位号），3 = itemStack
 *          slot == 0 时：this.name.setValue(stack.isEmpty() ? "" : stack.getHoverName().getString())
 * 回传   : private void onNameChanged(String) 里 new ServerboundRenameItemPacket(name.getValue()).send()
 * </pre>
 *
 * <p>泄漏链：服务端把槽位 0 物品的 {@code custom_name} 写成翻译键组件 → 客户端把它翻译成文字
 * 填进重命名输入框 → 玩家确认（或直接关界面）时输入框内容被发回服务端。</p>
 *
 * <h2>2. 为什么用 @ModifyVariable（argsOnly + index = 3）</h2>
 *
 * <p>只要在 {@code slotChanged} 的<b>入口</b>把 {@code ItemStack} 实参换成一个「
 * {@code custom_name} 已被还原成键名」的<b>副本</b>，后续原版逻辑
 * （{@code getHoverName().getString()} 预填、{@code onNameChanged} 回传）就会自然使用净化后的文字，
 * 不用重写方法体、也不碰输入框控件。</p>
 *
 * <ul>
 *   <li>{@code argsOnly = true} + {@code index = 3}：目标方法<b>非 static</b>，LVT slot 3 就是那个
 *       {@code ItemStack} 实参（同上 LVT 实测）；</li>
 *   <li>只改<b>实参副本</b>：返回 {@code stack.copy()} 后再 {@code set(CUSTOM_NAME, …)}，
 *       菜单里 / 服务端同步来的原始物品栈与上行数据一律不动；</li>
 *   <li>不写 {@code @At(target = "Lnet/minecraft/…")} 字符串，避免 Loom 二次加前缀成
 *       {@code LLnet/minecraft/…} 的启动崩溃。</li>
 * </ul>
 *
 * <h2>3. 关闭时与原版等价</h2>
 *
 * <p>回调只有一行，逻辑全部在 {@link ExploitProbeGuard#sanitizeAnvilStack}：
 * 开关关闭 / 单人游戏 / 没有 {@code CUSTOM_NAME} / 没有命中时，<b>原样返回入参</b>，
 * {@code slotChanged} 看到的还是同一个物品栈。</p>
 */
@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin
{
    /**
     * 净化铁砧槽位 0 物品的 {@code custom_name}（副本，不改原栈）。
     *
     * @param stack 目标方法第三个实参（LVT slot 3）
     * @return 需要替换时是净化后的副本，否则就是入参本身
     */
    @ModifyVariable(
            method = "slotChanged(Lnet/minecraft/world/inventory/AbstractContainerMenu;ILnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            argsOnly = true,
            index = 3)
    private ItemStack xtweak$sanitizeAnvilHoverName(ItemStack stack)
    {
        return ExploitProbeGuard.sanitizeAnvilStack(stack);
    }
}
