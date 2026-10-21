package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.CropBreakGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 阻止破坏未成熟的作物（需求 #20）—— 客户端取消破坏开始，不发
 * {@code ServerboundPlayerActionPacket}。
 *
 * <h2>1. 目标类型：<b>是 class</b>（硬约束第 2 条，已 javap 核对）</h2>
 *
 * <pre>
 * javap -p -classpath &lt;1.21.11 官方映射 jar&gt; net.minecraft.client.multiplayer.MultiPlayerGameMode
 *   → public class net.minecraft.client.multiplayer.MultiPlayerGameMode { ... }
 * </pre>
 *
 * <p>所以本 mixin 写成 {@code public abstract class}（不是 interface）。
 * 目标 jar：{@code .gradle\loom-cache\minecraftMaven\net\minecraft\minecraft-merged-3e23b60c67\
 * 1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\...jar}。</p>
 *
 * <h2>2. 本工程既有做法（1.21.11）与本实现的差别</h2>
 *
 * <p>常见的
 * {@code handleBreak} 返回 {@code ActionResult.FAIL} 来拦住未成熟作物，
 * 挂载点是 Architectury 的 {@code InteractionEvent.LEFT_CLICK_BLOCK}；
 * 本身的那个 mixin（{@code ClientPlayerInteractionManagerMixin}）只发了一个
 * 「方块已被破坏」的事件，用于收割后补种，<b>不负责拦截</b>。</p>
 *
 * <p>X-Tweak 的 common 子项目没有 Architectury，改成就地注入
 * {@code MultiPlayerGameMode} 的两个破坏入口，在 HEAD 取消：</p>
 *
 * <pre>
 * 「左键点方块」→ Minecraft.startAttack()            （javap Minecraft.txt:3842-3972）
 *                     └─ gameMode.startDestroyBlock(pos, dir)   ← 注入点 A（:3972）
 * 「按住左键」  → Minecraft.continueAttack(boolean)   （javap Minecraft.txt:3770-3840）
 *                     └─ gameMode.continueDestroyBlock(pos, dir) ← 注入点 B（:3825）
 * </pre>
 *
 * <p>javap 实测这两个调用点在整个 {@code Minecraft} 类里<b>各只出现 1 次</b>
 * （{@code Select-String -Pattern 'startDestroyBlock'} 只命中 :3972 那一行），
 * 而且 {@code gameMode.destroyBlock(BlockPos)} 在同一份字节码里<b>没有任何调用者</b>
 * （它是给外部用的公开方法），所以只要拦住这两个入口，客户端就不可能再发出
 * 破方块包。两个入口分别覆盖：</p>
 *
 * <ul>
 *   <li><b>A</b>：生存模式第一次按下左键；<b>以及创造模式</b> ——
 *       {@code startDestroyBlock} 自身字节码 46-59 行就是
 *       {@code if (player.getAbilities().instabuild)} 分支，取消 HEAD 连那段一起封住。</li>
 *   <li><b>B</b>：按住不放时每 tick 的进度推进 / 最终破坏；<b>以及创造模式的一碰就碎</b> ——
 *       {@code continueDestroyBlock} 字节码 23-36 行的 instabuild 分支
 *       （置 {@code destroyDelay = 5} 后 {@code startPrediction} 并 return true）同样在方法体内。
 *       顺带封住字节码 133-138 行「目标变了就转调 {@code startDestroyBlock}」那条路
 *       （即便漏了，那条也会再撞上注入点 A）。</li>
 * </ul>
 *
 * <p>取消时 {@code ci.setReturnValue(true)}（返回 <b>true</b> 而不是 false）是刻意的：
 * {@code Minecraft.continueAttack} 的字节码 116-140 行是
 * 「{@code continueDestroyBlock} 返回 true 才调 {@code ClientLevel.addBreakingBlockEffect}
 * 与 {@code LocalPlayer.swing(MAIN_HAND)}」，返回 false 等于「原版什么也没做」，
 * 同一个 tick 里别的路径还有可能再摸一次这个方块；返回 true 是「这件事我已经处理完了」，
 * 更干净也更省（不会有挥空动画和碎屑粒子，因为那两项在外面被跳过了）。</p>
 *
 * <h2>3. 注入点计数（硬约束第 3 条：先数候选）</h2>
 *
 * <pre>
 * startDestroyBlock      : 目标类里同名方法 1 个，用 @At("HEAD") ⇒ 候选恰好 1，不需要 ordinal
 * continueDestroyBlock   : 目标类里同名方法 1 个，用 @At("HEAD") ⇒ 候选恰好 1，不需要 ordinal
 * </pre>
 *
 * <p>两个方法都没有重载（javap 里 {@code startDestroyBlock(BlockPos, Direction)Z} 与
 * {@code continueDestroyBlock(BlockPos, Direction)Z} 各只有一份），
 * 回调参数按 {@code (BlockPos, Direction, CallbackInfoReturnable<Boolean>)} 写即可，
 * 描述符由 Mixin 从参数自动推导。</p>
 *
 * <h2>4. 硬约束遵守情况</h2>
 *
 * <ul>
 *   <li>第 1 条：本类是<b>真正的 mixin</b>，唯一的普通工具类
 *       {@link CropBreakGuard} 放在 {@code feature/} 包；{@code mixin/} 包里不放任何普通类。</li>
 *   <li>第 2 条：目标是 {@code class}（上面 javap 原文），所以 mixin 写成 class。</li>
 *   <li>第 3 条：{@code defaultRequire = 1} 下两处 {@code @At("HEAD")} 都只有一个候选（见上）。</li>
 *   <li>第 4 条：<b>本文件一个 {@code @At(target = "Lnet/minecraft/...")} 字符串都没有</b> ——
 *       只用 {@code @At("HEAD")}，所以不会踩 Loom 把 {@code Lnet/minecraft/...}
 *       重映射成 {@code LLnet/minecraft/...} 的坑。</li>
 *   <li>第 5 条：本文件没有 {@code @ModifyArg}，碰不到 {@code index} 不含接收者那条。</li>
 * </ul>
 *
 * <h2>5. 纯客户端与服务端一致性</h2>
 *
 * <p>{@code MultiPlayerGameMode} 只存在于客户端（专用服务端根本没有这个类），
 * 本 mixin 也注册在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 构成双重保证。被拦下时<b>一个包都不发</b>，服务端因此完全不知道这次破坏，
 * 也就不会出现「服务端拒绝 / 回弹 / 幽灵方块」；客户端也不会本地改方块
 * （生存模式等服务端的 {@code ClientboundBlockUpdatePacket}，
 * 创造模式的 instabuild 分支同样是走 {@code startPrediction} 发包请求）。
 * 详见 {@link CropBreakGuard} 类注释第 4 节。</p>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class CropBreakGuardMixin
{
    /**
     * 原版 {@code MultiPlayerGameMode.minecraft}（javap 原文：
     * {@code private final net.minecraft.client.Minecraft minecraft;}），
     * 用来读客户端世界。
     *
     * <p>与同包的 {@code MultiPlayerGameModeMixin} 完全同款写法（那边 shadow 的是
     * {@code private ItemStack destroyingItem}）：本工程 common 子项目没有 AccessWidener，
     * 打开私有字段一律走 {@code @Shadow}，不用改任何构建配置。
     * {@code final} 字段可以 shadow 只读，本类也只读不写。</p>
     */
    @Shadow
    @Final
    private Minecraft minecraft;

    /**
     * 注入点 A —— 左键第一次点上方块。
     *
     * <p>对应 javap {@code MultiPlayerGameMode.startDestroyBlock(BlockPos, Direction)Z}。
     * 被取消时<b>不会</b>执行方法体里任何一步：创造模式的 instabuild 分支、
     * 「中止旧目标」的 {@code ABORT_DESTROY_BLOCK}、以及最后的
     * {@code startPrediction(...)}（真正发出 {@code START_DESTROY_BLOCK} 的地方）全部跳过。</p>
     *
     * <p>返回 {@code false}（而不是 true）：这里对应的是「原版 {@code startDestroyBlock}
     * 返回 false」的语义。原版 {@code Minecraft.startAttack} 的字节码把返回值 {@code pop} 掉了
     * （javap {@code Minecraft.txt:286-289}），所以返回值对原版流程没有影响；
     * 但其它模组（自动收割类）会读它来判断「这次破坏有没有真的开始」，
     * 返回 false 更符合直觉。</p>
     */
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void xtweak$cropBreakGuardStart(BlockPos pos, Direction direction,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (this.xtweak$cropBreakGuard(pos))
        {
            CropBreakGuard.onBlocked(pos);
            cir.setReturnValue(Boolean.FALSE);
        }
    }

    /**
     * 注入点 B —— 按住左键时的每一次推进 / 收尾。
     *
     * <p>对应 javap {@code MultiPlayerGameMode.continueDestroyBlock(BlockPos, Direction)Z}。
     * 被取消时跳过：创造模式的一碰就碎分支（字节码 23-36）、
     * 普通模式的进度累加与打击音（167-311）、以及进度满时的
     * {@code startPrediction(...)}（发出 {@code STOP_DESTROY_BLOCK}）。</p>
     *
     * <p>返回 {@code true}：见类注释第 2 节末段 —— {@code Minecraft.continueAttack}
     * 只在返回 true 时才画碎屑 / 挥手臂，返回 true 表示「这次已经处理完」。</p>
     */
    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void xtweak$cropBreakGuardContinue(BlockPos pos, Direction direction,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (this.xtweak$cropBreakGuard(pos))
        {
            CropBreakGuard.onBlocked(pos);
            cir.setReturnValue(Boolean.TRUE);
        }
    }

    /**
     * 读客户端世界里 {@code pos} 处的方块状态，交给 {@link CropBreakGuard#shouldBlock} 判定。
     *
     * <p>用 {@code @Shadow} 打开的 {@code minecraft} 字段（原版是
     * {@code private final Minecraft minecraft;}，javap 实测）而不是
     * {@code Minecraft.getInstance().gameMode}：后者在「世界刚卸载 / gameMode 已被置空」
     * 的窗口里会读到 {@code null}，而本方法本身就挂在 {@code gameMode} 实例上，
     * 直接从 {@code this} 取上下文最稳。</p>
     *
     * @return true = 这次破坏应当被取消
     */
    private boolean xtweak$cropBreakGuard(BlockPos pos)
    {
        ClientLevel level = this.minecraft.level;

        // 还没进世界 / 世界已卸载：放行（此时也不会有方块可破坏）
        if (level == null || pos == null)
        {
            return false;
        }

        BlockState state = level.getBlockState(pos);

        // 空气（例如服务端刚撤掉）不是作物，直接放行
        if (state.isAir())
        {
            return false;
        }

        return CropBreakGuard.shouldBlock(state);
    }
}
