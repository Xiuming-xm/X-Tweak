package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.DoubleClickRestoreFix;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

/**
 * <b>双击无法放回修复</b>（MC-306262）在<b>创造物品栏</b>里的记账入口 —— 纯追加，
 * 一行转调<b>同一个</b> {@link DoubleClickRestoreFix} 静态状态，不复制任何状态。
 *
 * <h2>1. 为什么需要这个追加的 mixin</h2>
 *
 * <p>{@link DoubleClickRestoreFixMixin} 把「记账」注入在
 * {@code AbstractContainerScreen.slotClicked}（mixin 靶 {@code class_465}）的 HEAD。
 * 生存玩家背包（{@code class_490} / InventoryScreen）不覆写该方法 ⇒ 走父类实现、注入生效；
 * 但<b>创造物品栏覆写了它且不调用 super</b>：</p>
 * <pre>
 * javap -p -c（1.21.11 intermediary jar）net.minecraft.class_481：
 *   protected void method_2383(net.minecraft.class_1735, int, int, net.minecraft.class_1713);
 *   全文 grep 'class_465.method_2383' → 0 处
 * </pre>
 * <p>所以创造物品栏里那个记账注入<b>永不执行</b>，{@code collectedSlot} 恒为 -1，
 * 功能 A 在该界面完全无效 —— 缺的只是「记账」，因为
 * {@code class_481} 的 {@code method_25406}（mouseReleased）<b>会调 super</b>（偏移 92
 * {@code invokespecial class_465.method_25406}），父类那边的压制注入照常会跑。</p>
 *
 * <h2>2. 创造物品栏里到底走不走 {@code PICKUP_ALL}（javap 取证）</h2>
 *
 * <p>先给结论：<b>走</b>。三条证据合起来成立：</p>
 *
 * <ol>
 *   <li><b>创造界面没有 PICKUP_ALL 分支，但会把收到的 ClickType 原样转交菜单。</b>
 *       整个 {@code class_481} 的常量池里 {@code class_1713.field_7793}（= {@code PICKUP_ALL}）
 *       出现 <b>0 次</b> —— {@code method_2383} 只识别
 *       {@code field_7794 QUICK_MOVE}、{@code field_7790 PICKUP}、{@code field_7795 THROW}、
 *       {@code field_7789 QUICK_CRAFT}、{@code field_7791 SWAP}、{@code field_7796 CLONE}。
 *       但它的通用路径（偏移 896–961）把 {@code clickType} <b>原封不动</b>传下去：
 *       <pre>
 *  939: aload_1 (slot) / 940: ifnonnull 947 ...        // 取 slot.index
 *  952: aload 4                                        // ← 收到的 ClickType
 *  961: invokevirtual class_481$class_483.method_7593:(IILnet/minecraft/class_1713;Lnet/minecraft/class_1657;)V
 *              // class_1703.method_7593 = AbstractContainerMenu.clicked(...) → doClick(...)
 *       </pre>
 *       玩家背包那些槽（{@code slot.container != CONTAINER_LOCATION}）走的正是这条
 *       （偏移 505–512 判断后跳到 896）。</li>
 *
 *   <li><b>创造菜单没有覆写承接链上的任何一环。</b>{@code javap -p class_481$class_483}：
 *       {@code method_7613}（{@code canTakeItemForPickAll}）与 {@code method_7593}（{@code clicked}）
 *       都没有覆写 ⇒ 直接落到 {@code AbstractContainerMenu} 的
 *       {@code doClick} 的 {@code PICKUP_ALL} 分支（那一段只有 {@code ItemStack.grow}、
 *       光标满时直接跳出，从设计上就无法「放回去」——见
 *       {@link DoubleClickRestoreFix} 类注释第 2 节）。</li>
 *
 *   <li><b>PICKUP_ALL 是父类那边的双击判定产出的，而创造界面照样具备这个前提。</b>
 *       {@code javap -p class_481}：{@code method_25407}（{@code mouseClicked}）<b>没有覆写</b>
 *       ⇒ 父类 {@code class_465.mouseClicked} 里 {@code doubleclick = (lastClickSlot == 槽) && 双击标志}
 *       照常生效；{@code class_481} 覆写的 {@code method_25406}（{@code mouseReleased}）
 *       又会调 super ⇒ 父类偏移 224–235 那次
 *       {@code slotClicked(..., ClickType.PICKUP_ALL)} 照常发出，只是<b>虚分派</b>到本类的重写上。
 *       前置条件 {@code menu.canTakeItemForPickAll(EMPTY, slot)} 也必然为真：
 *       {@code javap -c class_1703} → {@code public boolean method_7613(...) { iconst_1; ireturn; }}
 *       而创造菜单没有覆写它。</li>
 * </ol>
 *
 * <p>⇒ 创造物品栏里「双击收集同类物品后短时间内无法放回」与原版生存路径<b>是同一套机制</b>，
 * 只是记账入口被覆写挡住了。故按 task-7 的首选做法<b>纯追加</b>本 mixin。</p>
 *
 * <h2>3. 注入点（沿用既有口径，零风险）</h2>
 * <pre>
 * 靶类：net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen（intermediary class_481）
 *       javap 实测 → public class class_481 extends class_465&lt;class_481$class_483&gt;  ⇒ 是 class，mixin 写 class
 * 方法：method_2383 / slotClicked，签名 protected void (class_1735, int, int, class_1713)
 * 注元：@Inject(method = "slotClicked", at = @At("HEAD"))      ← 只有 HEAD，没有任何 @At(target="L...")
 * </pre>
 * <p>HEAD 是方法第一条指令，命中数恰好 1；{@code class_481} 没有 {@code slotClicked} 重载。</p>
 *
 * <h2>4. 结算口径一致 / 不破坏生存路径</h2>
 * <ul>
 *   <li>两侧记账入口调用的是<b>同一个</b> {@link DoubleClickRestoreFix#onSlotClicked}，
 *       写的是同一对静态字段（没有副本、没有第二份状态机）。</li>
 *   <li>判定与压制仍全在 {@link DoubleClickRestoreFix}（{@code WINDOW_MILLIS = 250}、同槽、续期规则）
 *       与 {@link DoubleClickRestoreFixMixin}（{@code mouseReleased} HEAD）里，本类一行逻辑都没有。</li>
 *   <li>创造界面<b>不会</b>出现重复记账：{@code class_481.method_2383} 全文 0 处调用
 *       {@code class_465.method_2383}，所以父类那份注入在创造界面里根本不会跑。</li>
 *   <li>{@link DoubleClickRestoreFix#onSlotClicked} 只在 {@code clickType == ClickType.PICKUP_ALL}
 *       且槽非 null 时才写状态，其余点击一律早退 ⇒ 即便某个创造界面分支的行为与预期不同，
 *       本注入也只会「什么都不做」。</li>
 * </ul>
 *
 * <h2>5. 开关关闭时</h2>
 * <p>{@link DoubleClickRestoreFix#onSlotClicked} 第一行就因
 * {@link DoubleClickRestoreFix#isEnabled()} 为 false 而返回，本类不写任何状态，原版逐字不变。</p>
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class DoubleClickRestoreCreativeMixin
{
    /**
     * 记账：创造物品栏里这一次点击真的会带 {@link ClickType#PICKUP_ALL} 发出去。
     *
     * <p>一行转调，与 {@link DoubleClickRestoreFixMixin} 在
     * {@code AbstractContainerScreen.slotClicked} HEAD 上做的是同一件事，
     * 目的是让「生存路径」与「创造物品栏」共用同一份状态。</p>
     */
    @Inject(method = "slotClicked", at = @At("HEAD"))
    private void xtweak$recordDoubleClickCollectCreative(Slot slot, int slotId, int button, ClickType clickType,
            CallbackInfo ci)
    {
        DoubleClickRestoreFix.onSlotClicked(clickType, slot);
    }
}
