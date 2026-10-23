package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraAutoSwitch;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ElytraBounce;
import ink.xiuming.xtweak.feature.ElytraSwapState;
import ink.xiuming.xtweak.feature.ElytraDurabilityGuard;
import ink.xiuming.xtweak.feature.HarvestAutoSeed;
import ink.xiuming.xtweak.feature.PiglinGoldArmor;
import ink.xiuming.xtweak.feature.SelfActionGuard;
import net.minecraft.client.Minecraft;

/**
 * 客户端 tick 钩子 —— 给「收割自动换种子」做补种的第二刻。
 *
 * <p>流程见 {@link HarvestAutoSeed}：右键的当刻只做 {@code startDestroyBlock}（破坏成熟作物），
 * 补种必须等下一 tick 再调 {@code useItemOn}，否则换槽包来不及发（原版
 * {@code useItemOn} 入口的 {@code ensureHasSentCarriedItem()} 已经执行过了）。</p>
 *
 * <p>用原版 {@code Minecraft.tick()} 而不是 Fabric API 的 {@code ClientTickEvents}：
 * X-Tweak 不把 Fabric API 当依赖（元数据 里只在 recommends）。</p>
 *
 * <p><b>2026-10-17 追加</b>：同一个 {@code TAIL} 钩子顺带驱动几个需要「每 tick 跑一次」的功能
 * （{@link ElytraDurabilityGuard} 无限鞘翅耐久 / {@link PiglinGoldArmor} 猪灵防仇恨自动换金装 /
 * {@link ElytraAutoSwitch} 自动切换鞘翅 / {@link ElytraBounce} 鞘翅弹跳的「弹起后续滑翔」重试）。
 * 这么做的原因：本工程「能用现有机制就别新建」——
 * 再建一个 {@code @Mixin(Minecraft.class)} + 一个 {@code @Inject} 只是把同一件事做两遍，
 * 还会让 mixin 数 / 注入点数无意义地涨。这几个功能自己也都是「开关关着时第一行就 return」，
 * 对原版 tick 没有可观测影响。</p>
 *
 * <p><b>顺序很重要</b>：自动切换排在无限鞘翅耐久之后 —— 它要在「耐久功能这一刻已经把
 * 胸甲槽还给我 / 仍然占着胸甲槽」之后再做决定，看到别人的账就按 owner 优先级仲裁。
 * 鞘翅弹跳的重试排在最后：它只在「本 tick 弹过、还没续上滑翔」时才动作。</p>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$harvestAutoSeedTick(CallbackInfo ci)
    {
        // 加载时可交互：重载完成后替原版调用 onFinish 收尾。
        // 必须放在「空场景守卫」之前 —— 加载遮罩正是在没有世界的时候存在。
        ink.xiuming.xtweak.feature.ClickableLoading.onClientTick();

        // 放在最前面：这里已经是本刻所有动作（输入、交互、各功能的 tick 回调）都结束之后，
        // 清一次「本模组自主动作凭证」不会误伤正在执行的动作，又能保证下一刻从干净状态开始。
        // 正常路径上 runOwned 的 finally 已经清过，这里只是异常 / 手写状态的兜底。
        SelfActionGuard.resetForTick();

        // ---- 空场景守卫（经验库 core-03）----
        //
        // 标题界面 / 加载中时 player 或 level 为 null。此时<b>不要</b>让各功能继续跑：
        //   · 它们内部大多会各自判空返回，但每次调用仍有开销与「静默分支」风险；
        //   · 更糟的是某些功能在 player==null 时会走进"收尾/复位"路径，
        //     在标题界面每 tick 无意义地执行一次（经验库记录过 1436 条/秒级刷屏的真实案例）。
        //
        // 所以在这里统一挡一次，并且<b>只做</b>必要的状态复位（让各功能忘掉上一个世界的状态），
        // 不执行完整业务逻辑。
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            // 离开世界：让"带跨世界状态"的功能复位，避免把上个世界的记录带进新世界。
            ink.xiuming.xtweak.feature.fix.CrashGuard.onWorldUnavailable();

            // 渲染归因登记簿同理：上一局「谁往哪条管线写过几何」不能带到这一局，
            // 否则下一次渲染崩溃可能被归因到一个上一局才开过的功能上。
            ink.xiuming.xtweak.feature.fix.GeometrySources.clear();

            // 传送淡入淡出：扣住的位置包绝不能跨世界留着（否则新世界第一步就被人为延迟）
            ink.xiuming.xtweak.feature.display.TeleportFade.onWorldUnavailable();

            return;
        }

        HarvestAutoSeed.onClientTick();

        // 鞘翅自动换装（弹跳 / 无限耐久）—— 统一状态机。
        //
        // ⚠️ 2026-10-23 关键修复：这里<b>不再</b>调用 ElytraDurabilityGuard 与
        // ElytraAutoSwitch —— 它们是<b>旧的两套</b>换甲实现（各自有账本 / 缓冲格 /
        // 重试预算），与 ElytraSwapState 同时运行时会<b>三方争抢胸甲槽</b>：
        //
        //   用户实测现象：空中连按 3 次空格 ⇒ 换上鞘翅 → 被旧逻辑当成"盔甲"又卸下
        //   → 胸甲不复原 / 穿着鞘翅直接掉下来 / 开自动换鞘翅反而飞不起来。
        //
        // 现在胸甲槽的自动换装<b>只有 ElytraSwapState 一个owner</b>，
        // 旧类的代码保留（不删，避免大面积改动）但<b>不再驱动</b>。
        // 猪灵防仇恨（PiglinGoldArmor）走的是其它槽位，不受影响。
        ElytraSwapState.onClientTick(
                XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue(),
                XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue());

        PiglinGoldArmor.onClientTick();
        ElytraBounce.onClientTick();


        // 调试类：挖掘耗时统计（纯观测，不改任何游戏行为）
        ink.xiuming.xtweak.feature.debug.MiningTimeDisplay.onClientTick();

        // 特殊类：阈值挖掘（把客户端进度提前推到阈值，让原版提前发 STOP）
        ink.xiuming.xtweak.feature.ThresholdMining.onClientTick();

        // 修复类：常见崩溃拦截 —— 清理「玩家已走远」的提示记录（离开再回来会重新提示）
        ink.xiuming.xtweak.feature.fix.CrashGuard.onClientTick();

        // 显示类：传送淡入淡出 —— 推进「淡入 → 转移 → 淡出」阶段
        ink.xiuming.xtweak.feature.display.TeleportFade.onClientTick(minecraft);
    }
}
