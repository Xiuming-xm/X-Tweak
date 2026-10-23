package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ElytraAutoSwitch;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ElytraBounce;
import ink.xiuming.xtweak.feature.ElytraFastDurability;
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

        // ==================================================================
        // 鞘翅：职责划分（2026-10-23 第二次修正）
        // ==================================================================
        //
        // 上一轮我把 ElytraDurabilityGuard 与 ElytraAutoSwitch 都停掉了，
        // 导致<b>「18 tick 秒切一次胸甲」这个防耐久机制消失</b> ——
        // 用户实测：手动滑翔后不再周期性切胸甲，鞘翅耐久会一路掉。
        //
        // 现在的职责划分（两个功能语义不同，实现也不同）：
        //
        //   ① 【鞘翅无限耐久】(elytraDurability)
        //      = 由 <b>ElytraDurabilityGuard</b> 负责。它的核心是
        //        「滑翔到 trigger 刻（默认 18）前把胸甲换出来、停一下滑翔、
        //          再换回鞘翅续飞」，从而永远赶在原版第 19 刻扣耐久之前。
        //      这是它本来的设计，<b>不应该</b>被 ElytraSwapState 抢 owner。
        //
        //   ② 【鞘翅弹跳】(elytraBounce)
        //      = 由 <b>ElytraSwapState</b> 负责。语义是
        //        「空中下落按空格 → 换鞘翅 → 滑翔；落地不还原；蹲下才还原；
        //          落地后再落体会自动重新滑翔」。
        //      用户实测这个模式是<b>正常</b>的。
        //
        // 两者互斥：同 tick 只让<b>一个</b> owner 动胸甲槽，避免互相覆盖。
        // ==================================================================
        boolean durabilityOn = XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue();
        boolean bounceOn = XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue();

        if (durabilityOn)
        {
            // 无限耐久：<b>快速切甲循环</b>（穿胸甲 → 等退滑翔 → 换回鞘翅 + 立刻重滑翔 + 恢复速度）。
            //
            // 为什么换掉旧的 ElytraDurabilityGuard：它靠"等确认/RTT 自适应"，
            // 中断滑翔的窗口太长，用户实测<b>减速非常严重</b>。
            // 新版在同一个 tick 内换回并重发 START_FALL_FLYING，并把速度写回去。
            // 平滑模式：不切甲，只负责「自动穿鞘翅起飞」；耐久由 mixin 直接跳过扣耐久判定。
            // 非平滑模式：跑周期切甲循环（会短暂中断滑翔）。
            boolean smooth = PersonalConfig.ElytraDurability.SMOOTH_MODE.getBooleanValue();

            ElytraFastDurability.onClientTick(
                    PersonalConfig.ElytraDurability.AUTO_SWITCH.getBooleanValue(),
                    PersonalConfig.ElytraDurability.SWAP_TICKS.getIntegerValue(),
                    smooth == false,
                    PersonalConfig.ElytraDurability.PRESERVE_SPEED.getBooleanValue());

            // 状态机在此模式下不接管。
            ElytraSwapState.onClientTick(false, false);
        }
        else
        {
            // 弹跳模式（或都关）：状态机负责，弹跳语义完全按用户口径。
            ElytraSwapState.onClientTick(bounceOn, false);
        }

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
