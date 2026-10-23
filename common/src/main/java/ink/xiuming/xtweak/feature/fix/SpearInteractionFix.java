package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>长矛交互修复</b>（修复类）—— 修原版 bug <b>MC-304551</b>：
 * 手持长矛贴脸时无法右键与近处实体（展示框、村民等）交互，左键也敲不到它。
 *
 * <h2>根因（javap 实测 1.21.11 的真实路径）</h2>
 *
 * <p>客户端准星拾取在 {@code LocalPlayer.raycastHitResult(float, Entity)}
 * （intermediary {@code method_76762}），逻辑是：</p>
 *
 * <pre>
 * ItemStack stack = 主手物品;
 * AttackRange range = stack.get(DataComponents.ATTACK_RANGE);   // 长矛带这个组件（minRange ≈ 2）
 * if (range != null) {
 *     hit = range.getClosesetHit(entity, partialTick, predicate);   // 2 格内的实体在这里被排除
 *     if (hit instanceof BlockHitResult) hit = 特殊处理(hit, ...);   // 结果变成方块命中
 * }
 * if (hit == null || hit.getType() == MISS) {                        // 只有 MISS 才回退
 *     hit = pick(entity, entityRange, blockRange, partialTick);      // 永远走不到
 * }
 * </pre>
 *
 * <p>即：长矛那次拾取返回<b>方块命中</b>（背后的墙），<b>回退分支被跳过</b>，点击落在墙上。
 * 单号：<b>MC-304551</b>（主问题）、MC-305781、MC-305982（重复报告）；
 * <b>MC-304421</b> 只修了长矛对<b>方块</b>的近距离交互。</p>
 *
 * <h2>本实现</h2>
 *
 * <p>在 {@code raycastHitResult} 返回后：结果是<b>实体命中</b> ⇒ 原样返回；
 * 否则用原版那条<b>不含 AttackRange 的普通拾取</b>（{@code pick}，私有静态，经 invoker 调用）
 * 重算一次，算出实体命中就采用。</p>
 *
 * <p>用原版自己的普通拾取路径 ⇒ 不存在「抢方块」：普通拾取只在实体真的更近时才返回实体。
 * 纯客户端，开关关闭时逐字节回原版。</p>
 */
public final class SpearInteractionFix
{
    private SpearInteractionFix()
    {
    }

    /** 开关（一级开关 {@code spearInteractionFix}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SPEAR_INTERACTION_FIX.getBooleanValue();
    }
}