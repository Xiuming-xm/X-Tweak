package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.PreciseSlabBreaking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 精确台阶破坏的<b>破坏入口钩子</b>（新增于 2026-10-17）。
 *
 * <p>只做一件事：在 {@code MultiPlayerGameMode.startDestroyBlock(BlockPos, Direction)}
 * 的 {@code HEAD} 把「玩家要拆一个双半砖」这件事<b>记下来</b>，
 * 其余全部交给 {@link PreciseSlabBreaking} 的状态机。</p>
 *
 * <h2>1. 为什么不取消（与 {@code CropBreakGuardMixin} 的关键差别）</h2>
 *
 * <p>{@code CropBreakGuardMixin} 是要<b>拦下</b>破坏，所以在 HEAD
 * {@code cir.setReturnValue(...)}；本功能要的是<b>让破坏照常发生</b>（原版拆掉整块、
 * 掉 2 个台阶），随后再补一块回去。所以这里：
 * <b>没有</b> {@code cancellable = true}、<b>没有</b> {@code setReturnValue}、
 * 不改任何参数 —— 原版字节码逐条照跑，发的包与不装本模组时完全一样。</p>
 *
 * <h2>2. 目标类型与方法描述符（javap 实测）</h2>
 *
 * <pre>
 * javap -p -c &lt;1.21.11 官方映射 jar&gt; net.minecraft.client.multiplayer.MultiPlayerGameMode
 *   public class net.minecraft.client.multiplayer.MultiPlayerGameMode { ... }        ← 是 class
 *   public boolean startDestroyBlock(net.minecraft.core.BlockPos, net.minecraft.core.Direction);
 * </pre>
 *
 * <p>{@code startDestroyBlock} 没有重载，所以 {@code @Inject(method = "startDestroyBlock")}
 * 在 {@code defaultRequire = 1} 下候选恰好 1 个，{@code @At("HEAD")} 不需要 {@code ordinal}。
 * 目标返回 {@code boolean}，回调参数用 {@code CallbackInfoReturnable<Boolean>}
 * （{@code cancellable} 缺省为 false，这个类型只是为了让描述符与目标匹配）。</p>
 *
 * <h2>3. 覆盖到的路径</h2>
 *
 * <pre>
 * Minecraft.startAttack()      → gameMode.startDestroyBlock(pos, dir)   ← 本次注入
 * Minecraft.continueAttack(b)  → gameMode.continueDestroyBlock(pos, dir)
 *                                  └─ 「目标变了」时转调 startDestroyBlock(pos, dir) ← 本次注入
 * </pre>
 *
 * <p>也就是说：第一次左键、以及按住左键过程中换到别的方块，都会走到这里；
 * 中间「按住不放推进进度直到破坏完成」那一段在 {@code continueDestroyBlock} 里，
 * <b>不需要</b>再注入 —— 意图在第一次 {@code startDestroyBlock} 时就已经记下了。
 * 创造模式的一碰就碎同理（{@code startDestroyBlock} 的 instabuild 分支先跑，
 * {@code continueDestroyBlock} 下一刻才真的拆）。</p>
 *
 * <h2>4. 上下文怎么拿</h2>
 *
 * <p>用 {@code @Shadow @Final private Minecraft minecraft;}（javap 原文
 * {@code private final net.minecraft.client.Minecraft minecraft;}），
 * 与 {@code CropBreakGuardMixin} 完全同款写法：本工程 common 子项目没有 AccessWidener，
 * 打开私有字段一律走 {@code @Shadow}。只读不写。</p>
 *
 * <h2>5. 硬约束遵守情况</h2>
 *
 * <ul>
 *   <li>第 1 条：本类是真 mixin（带 {@code @Mixin}）；全部工具方法 / 状态机都在
 *       {@code feature/PreciseSlabBreaking}，{@code mixin/} 包里不放普通类；
 *       本类里<b>没有</b>匿名内部类 / 局部类。</li>
 *   <li>第 2 条：目标是 {@code class}（上面 javap 原文），所以写成
 *       {@code public abstract class}。</li>
 *   <li>第 3 条：{@code defaultRequire = 1} 下 {@code @At("HEAD")} 只有一个候选。</li>
 *   <li>第 4 条：本文件<b>一个 {@code @At(target = "Lnet/minecraft/...")} 字符串都没有</b>
 *       —— 只用 {@code @At("HEAD")}，不会踩 Loom 把 {@code Lnet/minecraft/...}
 *       重映射成 {@code LLnet/minecraft/...} 的坑。</li>
 * </ul>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class PreciseSlabBreakingMixin
{
    /**
     * 原版 {@code MultiPlayerGameMode.minecraft}（javap 原文：
     * {@code private final net.minecraft.client.Minecraft minecraft;}）。
     *
     * <p>直接用 {@code this} 身上的字段，而不是 {@code Minecraft.getInstance()}：
     * 本方法本身就挂在 {@code gameMode} 实例上，从这里取上下文最稳
     * （世界刚卸载 / gameMode 已被置空的窗口里 {@code getInstance()} 仍可能返回一个
     * 已经没有世界的实例，而挂在实例上的字段不会骗人）。</p>
     */
    @Shadow
    @Final
    private Minecraft minecraft;

    /**
     * 记录「这次破坏的是一个双半砖」。
     *
     * <p>非取消注入：不改原版任何行为，只转发给
     * {@link PreciseSlabBreaking#onDestroyStart(Minecraft, BlockPos, Direction)}。
     * 那边会二次校验（功能开关、方块类型、{@code Minecraft.hitResult} 是否就是本方块），
     * 不满足就一个字段都不写。</p>
     */
    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void xtweak$preciseSlabBreakingRecord(BlockPos pos, Direction direction,
            CallbackInfoReturnable<Boolean> cir)
    {
        PreciseSlabBreaking.onDestroyStart(this.minecraft, pos, direction);
    }
}
