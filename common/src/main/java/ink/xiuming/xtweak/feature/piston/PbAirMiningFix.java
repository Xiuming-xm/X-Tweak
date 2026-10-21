package ink.xiuming.xtweak.feature.piston;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 「空中破坏不减速」（活塞强制破坏的专用修正）。
 *
 * <h2>原版机制：这两处 ÷5 到底是什么</h2>
 *
 * <p>javap 实测 {@code Player.getDestroySpeed(BlockState)}（1.21.11，intermediary
 * {@code class_1657.method_7351}）末尾两条指令就是全部答案：</p>
 *
 * <pre>
 * 161: aload_0
 * 162: invokevirtual method_24828:()Z   // onGround()
 * 165: ifne 174                        // 在地上 → 跳过惩罚
 * 168: fload_2
 * 169: ldc_w  5.0f                     // ← 就是这个 5.0f
 * 172: fdiv
 * 173: fstore_2
 * 174: fload_2
 * 175: freturn
 * </pre>
 *
 * <p>也就是：<b>只要 {@code !onGround()}，挖掘速度直接 ÷5</b>。另一处同款在
 * {@code LocalPlayer}/{@code Player} 的水下分支（眼在水里 ÷5）。
 * 这是<b>纯公式</b>、没有额外的网络校验环节 —— 客户端自己算一遍、服务端也算一遍，
 * 两边都用各自的 {@code onGround} 状态。</p>
 *
 * <h2>为什么会"跳起来就判不能秒破、甚至放错朝向"</h2>
 *
 * <ol>
 *   <li><b>判定</b>：{@link PbInstantBreak} 已经刻意把这两项乘回去了，所以「能不能秒破」的
 *       判定本身不受跳跃影响 —— 这一点上一版已修好。</li>
 *   <li><b>真正被影响的是「实际挖得动」</b>：{@code startMining} 里 {@code progressBefore} 走的是
 *       <b>原版</b> {@code getDestroyProgress}，跳起来那一下真变成 1/5 速 ⇒ 慢路径节流按错误的
 *       每刻进度安排完成时刻，于是「空中破坏减速导致失误」。</li>
 *   <li><b>朝向放错</b>：活塞 {@code FACING} 由服务端按玩家视角推导；在空中时视角/位置抖动 +
 *       慢速挖掘让关键包序错位，活塞可能被放到「拉杆够不到它」的方向 ⇒ 拉杆无法激活。
 *       这不是 ÷5 直接导致的，而是「挖得慢 ⇒ 关键包序拖后 ⇒ 与视角包/位置包错位」的连锁反应。</li>
 * </ol>
 *
 * <h2>怎么在纯客户端解除</h2>
 *
 * <p>÷5 是客户端<b>自己</b>算的（{@code Player.getDestroySpeed} 是客户端方法），
 * 所以完全可以在客户端侧把它抵消掉，不需要碰服务端。两种做法：</p>
 *
 * <ul>
 *   <li><b>发包伪造 {@code onGround=true}</b>（本项目 {@code LocalNoFall} 已有这套机制）：
 *       让服务端也认为我们在地上。缺点：会顺带影响摔落伤害/反作弊判定，属于"副作用面大"。</li>
 *   <li><b>只在本模组自己的挖掘路径里补偿速度</b>（本类采用）：不改 {@code onGround}、
 *       不发任何额外包，只在<b>我们主动发起的那次挖掘</b>里把 ÷5 乘回，让推进节奏与"站定"一致。
 *       副作用面最小：只影响 PB 自己的挖掘，不改变玩家状态、不影响其它功能、不影响服务端。</li>
 * </ul>
 *
 * <p>这也是为什么做成"PB 专用"而不是全局功能：全局解除空中减速会让玩家在空中挖一切方块都快 5 倍，
 * 那是明显的作弊特征；而 PB 本来就只在破基岩这一件事上用，且用户要求的是"别因为跳一下就失败"。</p>
 */
public final class PbAirMiningFix
{
    /** 原版离地惩罚倍数（{@code Player.getDestroySpeed} 里的 {@code 5.0f}）。 */
    public static final float AIR_PENALTY = 5.0F;

    /** 原版水下惩罚倍数（同一处公式的另一分支）。 */
    public static final float WATER_PENALTY = 5.0F;

    /**
     * 当前是否处于「会被原版 ÷5 惩罚」的状态。
     *
     * <p>只用于诊断日志。</p>
     */
    public static boolean isPenalized(LocalPlayer player)
    {
        if (player == null)
        {
            return false;
        }

        return player.onGround() == false || player.isEyeInFluid(FluidTags.WATER);
    }

    /**
     * 把原版已经除过的速度乘回来（用于「让 PB 的挖掘节奏与站定一致」）。
     *
     * <p>只在 {@code enabled} 且玩家确实处于惩罚状态时才乘，避免在正常状态下
     * 把速度又放大 5 倍（那会变成真正的加速作弊）。</p>
     *
     * @param vanillaSpeed 原版算出来的速度（已含 ÷5 惩罚）
     * @return 补偿后的速度
     */
    public static float compensate(float vanillaSpeed, LocalPlayer player, boolean enabled)
    {
        if (enabled == false || vanillaSpeed <= 0.0F || player == null)
        {
            return vanillaSpeed;
        }

        float result = vanillaSpeed;

        if (player.onGround() == false)
        {
            result *= AIR_PENALTY;
        }

        if (player.isEyeInFluid(FluidTags.WATER))
        {
            result *= WATER_PENALTY;
        }

        return result;
    }

    /**
     * 补偿「每刻挖掘进度」（进度与速度线性，所以乘同一个倍数即可）。
     *
     * @param vanillaProgress 原版 {@code BlockState.getDestroyProgress} 的结果
     * @return 补偿后的每刻进度
     */
    public static float compensateProgress(float vanillaProgress, LocalPlayer player, boolean enabled)
    {
        return compensate(vanillaProgress, player, enabled);
    }

    /**
     * 补偿后的「挖掉这个方块需要几刻」—— 给节流逻辑安排完成时刻用。
     *
     * @return 刻数；进度无效返回 {@link Integer#MAX_VALUE}
     */
    public static int compensatedMineTicks(float vanillaProgressPerTick, LocalPlayer player, boolean enabled)
    {
        return PbInstantBreak.mineTicks(compensateProgress(vanillaProgressPerTick, player, enabled));
    }

    /**
     * 诊断用：解释这一格为什么会慢（写进日志，方便用户判断是否该开这个开关）。
     */
    public static String penaltyReason(LocalPlayer player)
    {
        if (player == null)
        {
            return "无玩家";
        }

        StringBuilder reason = new StringBuilder();

        if (player.onGround() == false)
        {
            reason.append("离地");
        }

        if (player.isEyeInFluid(FluidTags.WATER))
        {
            if (reason.length() > 0)
            {
                reason.append(" + ");
            }

            reason.append("眼在水里");
        }

        return reason.length() == 0 ? "无惩罚" : reason.toString();
    }

    private PbAirMiningFix()
    {
    }
}
