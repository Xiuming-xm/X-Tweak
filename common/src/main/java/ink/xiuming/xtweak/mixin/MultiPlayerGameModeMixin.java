package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.SignClickThrough;
import ink.xiuming.xtweak.feature.containerfill.ContainerFill;
import ink.xiuming.xtweak.feature.containerfill.ContainerFillSession;
import ink.xiuming.xtweak.feature.debug.BlockHighlightTest;
import ink.xiuming.xtweak.feature.HarvestAutoSeed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 自由破坏。
 *
 * <p>原实现（1.20+ 版本）：</p>
 * <pre>
 * &#64;Mixin(ClientPlayerInteractionManager.class)          // Yarn 名
 * public class ClientPlayerInteractionManagerMixin120 {
 *     &#64;Shadow private ItemStack selectedStack;             // = Mojang 名 destroyingItem
 *     &#64;ModifyVariable(method = "isCurrentlyBreaking", at = &#64;At("STORE"))
 *     private ItemStack stack(ItemStack stack) { return this.selectedStack; }
 * }
 * </pre>
 *
 * <p>对应到 1.21.11 的 Mojang 映射就是 {@code MultiPlayerGameMode#sameDestroyTarget(BlockPos)}，
 * 其字节码为：</p>
 * <pre>
 *   this.minecraft.player.getMainHandItem()            // astore_2（要改的就是这个 STORE）
 *   pos.equals(this.destroyBlockPos)
 *       &amp;&amp; ItemStack.isSameItemSameComponents(stack, this.destroyingItem)
 * </pre>
 *
 * <p>把 STORE 的值换成本次挖掘开始时记录的手持物 {@code destroyingItem}，
 * 于是“换手/换工具”不会再被判定为挖错目标，破坏进度得以保持。</p>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin
{
    @Shadow
    private ItemStack destroyingItem;

    @ModifyVariable(method = "sameDestroyTarget", at = @At("STORE"))
    private ItemStack xtweak$keepBreakingStack(ItemStack stack)
    {
        if (XTweakConfigs.Features.BREAK_FREE.getBooleanValue())
        {
            return this.destroyingItem;
        }

        return stack;
    }

    /**
     * 客户端收割 + 自动换种子。
     *
     * <p>接入点选 {@code MultiPlayerGameMode#useItemOn}：
     * 这与 Fabric API 的 {@code UseBlockCallback} 同一个落点，
     * 这里直接在 HEAD 判断并接管，不依赖 Fabric API。</p>
     *
     * <p>用 HEAD 是为了在原版任何逻辑之前换好种子：{@code useItemOn} 入口第一步就调私有方法
     * {@code ensureHasSentCarriedItem()}（比较 {@code getSelectedSlot()} 与私有字段 {@code carriedIndex}），
     * 换槽必须发生在它之前。真正的补种推迟到下一 tick，见 {@link HarvestAutoSeed#onClientTick()}。</p>
     */
    /**
     * 容器填充「仅潜行时使用」：潜行右击白名单容器时屏蔽原版交互，
     * 避免弹出容器 GUI；真正的复制/粘贴由容器填充热键通过内部标记发起。
     */
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$containerFillSneakGuard(LocalPlayer player, InteractionHand hand,
            BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir)
    {
        if (ContainerFillSession.shouldBlockSneakInteraction(player, hitResult))
        {
            // 潜行右击白名单容器 = 直接执行当前模式的复制/粘贴，不打开原版 GUI。
            ContainerFill.handleSneakInteraction(player, hitResult);
            cir.setReturnValue(InteractionResult.CONSUME);
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void xtweak$farmAutomationWithSeed(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (HarvestAutoSeed.tryHarvest(player, hand, hitResult, (MultiPlayerGameMode) (Object) this))
        {
            cir.setReturnValue(InteractionResult.CONSUME);
        }
    }

    /**
     * 「高亮测试」（调试）—— 右键方块把它记进高亮列表（再右键同一格 = 取消）。
     *
     * <p><b>不 cancel</b>：这个功能是观察器，不是「工具模式」。拦截的话开着它就没法开箱子、
     * 没法放方块了，而排查渲染问题恰恰需要正常操作世界。所以这里只顺手记一笔，
     * 原版逻辑（{@code startPrediction} → {@code performUseItemOn} → 发包）全部照常走。</p>
     *
     * <p>为什么不挂在 {@code Minecraft.startUseItem}：{@code useItemOn} 是右键交互的<b>唯一</b>
     * 入口（主手 / 副手各调一次，见本类 {@code xtweak$signClickThrough} 的注释），
     * 而且手上拿着方块时「右键地面」也会走到这里 —— 一个点就覆盖全部右键场景。</p>
     *
     * <p><b>只认主手</b>：原版 {@code startUseItem} 在命中方块时是
     * {@code for (InteractionHand hand : InteractionHand.values())} 逐只手试的 ——
     * 空手右键一格，主手返回 {@code PASS} 之后还会再用副手调一次。
     * 不判手的话同一次右键会「加了又取消」，框根本不会出现。</p>
     */
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void xtweak$blockHighlightTest(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult,
            CallbackInfoReturnable<InteractionResult> cir)
    {
        if (hand != InteractionHand.MAIN_HAND)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || hitResult == null)
        {
            return;
        }

        BlockHighlightTest.toggle(minecraft.level.dimension(), hitResult.getBlockPos());
    }

    /**
     * 穿牌开箱（2026-10-17 新增）—— 把 {@code useItemOn} 收到的 {@link BlockHitResult}
     * 换成「告示牌后面真正可交互的方块」。
     *
     * <p><b>为什么落在这里</b>：javap 实测 {@code Minecraft.startUseItem()} 是把同一个
     * {@code this.hitResult} 直接传给 {@code useItemOn} 的（主手 / 副手各一次），而
     * {@code useItemOn} 是整个右键交互唯一的入口：它内部 {@code startPrediction(...)} →
     * {@code performUseItemOn} → {@code BlockState.useItemOn} / {@code ItemStack.useOn}，
     * 最后发出带同一个 {@code BlockHitResult} 的 {@code ServerboundUseItemOnPacket}。
     * 所以只要在参数上换一次命中结果，客户端预测、发包、服务端处理全都作用在真正的目标上，
     * 既不必伪造 {@code Minecraft.hitResult} 字段，也不新增 mixin（本工程优先级）。</p>
     *
     * <p>{@code argsOnly = true} 表示只改方法参数（{@code useItemOn} 的第三个参数就是
     * 唯一的 {@code BlockHitResult}），{@code @At("HEAD")} 保证在原版任何逻辑之前完成替换。
     * 开关关掉 / 不是告示牌 / 后面没有可交互方块时，{@code SignClickThrough.modifyHit}
     * 原样返回同一个实例 —— 行为与原版等价。</p>
     */
    @ModifyVariable(method = "useItemOn", at = @At("HEAD"), argsOnly = true)
    private BlockHitResult xtweak$signClickThrough(BlockHitResult hitResult)
    {
        Minecraft minecraft = Minecraft.getInstance();

        return SignClickThrough.modifyHit(minecraft == null ? null : minecraft.player, hitResult);
    }

    /*
     * 穿牌开箱不需要「潜行绕过」（2026-10-20）：
     *
     * performUseItemOn 里 `flag = isSecondaryUseActive() && 手上有物品` 成立时会跳过方块交互
     * （javap：intermediary method_41934 偏移 54-75，flag7 在 75 处 ifne 跳过整段）。这是原版行为 ——
     * 潜行 + 手持物品时打不开容器，与原版一致，用户确认**不需要**在本模组里拦掉。
     *
     * 因此原来那处 @WrapOperation（以及 SignClickThrough.forceBlockUse / consumeForceBlockUse）
     * 已删除；想编辑告示牌时改用可绑定的「临时禁用穿牌开箱」热键
     * （PersonalConfig.SignClickThrough.BYPASS_HOTKEY，按住即恢复原版）。
     */
}
