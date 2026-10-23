package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.fix.DoubleClickRestoreFix;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

/**
 * <b>双击无法放回修复</b>（MC-306262）的注入层 —— 逻辑全在
 * {@link DoubleClickRestoreFix}，本类只做两处转调。
 *
 * <h2>1. 目标类是 class（硬约束第 1 条，javap 实测）</h2>
 * <pre>
 * javap -p -classpath &lt;1.21.11 官方映射 jar&gt; net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
 *   → public abstract class ...AbstractContainerScreen&lt;T extends AbstractContainerMenu&gt; extends Screen ...
 * </pre>
 * <p>所以本 mixin 写成 {@code public abstract class}（不是 interface）。</p>
 *
 * <h2>2. 两个注入点，全部只用 {@code @At("HEAD")}</h2>
 *
 * <p><b>本文件一个 {@code @At(target = "Lnet/minecraft/...")} 字符串都没有</b>，
 * 因此不会踩「Loom 把 {@code Lnet/minecraft/...} 二次加前缀成 {@code LLnet/minecraft/...}」
 * 那个启动即崩的坑，也不需要任何 ordinal / target 猜测。</p>
 *
 * <h3>注入点 A：{@code slotClicked} 的 HEAD（只记账）</h3>
 * <pre>
 * javap -p -c ...AbstractContainerScreen → slotClicked(Slot,int,int,ClickType)V
 *    0: aload_1 / 1: ifnull 9 / 4: aload_1 / 5: getfield Slot.index:I / 8: istore_2
 *    9: aload_0 / 10: aload_1 / 11: aload 4
 *   13: invokevirtual onMouseClickAction:(Slot,ClickType)V
 *   16..41: getfield Minecraft.gameMode → handleInventoryMouseClick(containerId, slotId, button, clickType, player)
 * </pre>
 * <p>这个方法收到的 {@code ClickType} 是<b>最终确定</b>的那一个（原版整类里只有
 * {@code mouseReleased} 偏移 235 一处会传 {@code PICKUP_ALL}），所以在 HEAD 记一笔最准；
 * 而且 HEAD 在 {@code onMouseClickAction} 与实际发包之前，记账没有副作用。
 * 方法返回 void ⇒ 回调用 {@link CallbackInfo}（硬约束第 7 条）。</p>
 *
 * <h3>注入点 B：{@code mouseReleased} 的 HEAD（唯一一处写字段）</h3>
 * <pre>
 * javap -p -c ...AbstractContainerScreen → mouseReleased(MouseButtonEvent)Z
 *    0..12: getHoveredSlot(event.x(), event.y()) → astore_2
 *   13..62: hasClickedOutside → istore 5 / 槽号计算 → istore 6
 *   64: getfield doubleclick:Z / 68: ifeq 246      ← 第一条决定「收集」还是「普通点击」的分支
 *  224..235: slotClicked(..., ClickType.PICKUP_ALL) / ClickType.PICKUP
 * </pre>
 * <p>HEAD 在该分支之前，所以在这里把 {@code doubleclick} 置 false，
 * 原版就会走它自己那条「普通点击 ⇒ PICKUP」的路 —— 我们不重写任何原版逻辑，
 * 只是把「这次算不算双击」这一个输入改掉。方法返回 boolean ⇒ 回调用
 * {@link CallbackInfoReturnable}{@code <Boolean>}（硬约束第 7 条）；
 * 本注入不取消、不改返回值，{@code cir} 只用来满足签名。</p>
 *
 * <h2>3. {@code @Shadow} 的两个成员都声明在靶类自己身上（硬约束第 1 条）</h2>
 * <pre>
 * javap -p ...AbstractContainerScreen
 *   private net.minecraft.world.inventory.Slot lastClickSlot;
 *   private boolean doubleclick;
 * </pre>
 * <p>两个字段都是 {@code AbstractContainerScreen} <b>自己声明的</b>私有字段（不是从父类继承的），
 * 所以直接 {@code @Shadow} 合法，不需要 {@code @Accessor} 接口 mixin。
 * {@code lastClickSlot} 只读；{@code doubleclick} 只在「压制重复收集」时写 false。</p>
 *
 * <h2>4. 与原版语义的边界</h2>
 * <ul>
 *   <li>开关关闭时：{@link DoubleClickRestoreFix} 的两个入口第一行就返回，本类
 *       <b>不写任何字段</b>，原版逐字不变。</li>
 *   <li>开关打开时：只影响「真的发出过 PICKUP_ALL 的那个槽」+ {@code 250 ms} 窗口内
 *       的同槽后续点击；其余鼠标手势（拖动分堆 {@code isQuickCrafting}、
 *       Shift 快速移动、右键取半、界面外点击）一个字都没动。</li>
 * </ul>
 */
@Mixin(AbstractContainerScreen.class)
public abstract class DoubleClickRestoreFixMixin
{
    /**
     * 原版「这一次松开算不算双击」的布尔（靶类自己的私有字段，javap 实测）。
     *
     * <p>只在注入点 B 里被写成 {@code false}；其余时候连读都不读。</p>
     */
    @Shadow
    private boolean doubleclick;

    /**
     * 原版记的「上一次按下位置那个槽」（靶类自己的私有字段，javap 实测）。
     *
     * <p>原版算 {@code doubleclick} 用的就是它，我们沿用它来确认「还是同一个槽」，
     * 免得把相邻槽上的正常双击收集也一起压制掉。</p>
     */
    @Shadow
    private Slot lastClickSlot;

    /**
     * 记账：这一次点击真的会带 {@link ClickType#PICKUP_ALL} 发出去。
     *
     * <p>一行转调；开关判断与容错都在 {@link DoubleClickRestoreFix#onSlotClicked} 内部。</p>
     */
    @Inject(method = "slotClicked", at = @At("HEAD"))
    private void xtweak$recordDoubleClickCollect(Slot slot, int slotId, int button, ClickType clickType,
            CallbackInfo ci)
    {
        DoubleClickRestoreFix.onSlotClicked(clickType, slot);
    }

    /**
     * 压制「同一槽上连续连点导致的重复收集」。
     *
     * <p>返回 false（开关关闭 / 不是刚收集过的那个槽 / 已过 250 ms）时直接放行，
     * 原版一个字节都不改。返回 true 时只把 {@code doubleclick} 置 false ——
     * 这是本 mixin 唯一一次写靶类字段，也是「让下一次松开退回普通点击」的全部实现。</p>
     */
    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void xtweak$downgradeRepeatedCollect(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir)
    {
        if (DoubleClickRestoreFix.shouldDowngradeToPickup(this.lastClickSlot) == false)
        {
            return;
        }

        this.doubleclick = false;
    }
}
