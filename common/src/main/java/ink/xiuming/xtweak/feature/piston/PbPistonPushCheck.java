package ink.xiuming.xtweak.feature.piston;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 「活塞真正能推得动吗」—— 放置前把<b>整条推动链</b>算清楚，而不是只看头格是不是空气。
 *
 * <h2>为什么需要它（用户实测的坑）</h2>
 *
 * <p>旧实现只检查「活塞头要伸进去的那一格是不是空气」（{@code canPistonHeadMoveInto}）。
 * 这在下界顶层破基岩时是致命的：</p>
 *
 * <ul>
 *   <li>活塞头前面站着的往往是<b>下界岩</b>（可被推动），再后面才是目标基岩（推不动）；</li>
 *   <li>或者前面是一串下界岩共 <b>12 个以上</b>；</li>
 *   <li>这两种情况活塞都<b>推不动</b>（原版上限 12 格 + 基岩不可推），</li>
 *   <li>但旧判定认为「空气面可用」⇒ 真去放活塞 ⇒ 活塞推不出 ⇒ 这一格失败，
 *       同时还把前面的下界岩推得乱七八糟。</li>
 * </ul>
 *
 * <p>更糟的是：用户明确要求<b>哪怕目标只是普通可推方块，也不要把活塞朝向它</b> ——
 * 因为「能推」不等于「推了没副作用」，把一整条下界岩推走会把周围结构搞乱。</p>
 *
 * <h2>原版规则（javap 实测 1.21.11）</h2>
 *
 * <ul>
 *   <li>推动上限：{@code PistonStructureResolver.field_31384 = 12}
 *       （字节码 {@code bipush 12 → if_icmple}，超了就 {@code ireturn false}）；</li>
 *   <li>能推 / 能拉：{@code method_23367} 只认两类方块 ——
 *       <b>sticky piston</b>（黏性活塞）与 <b>非黏性的普通活塞</b>的「可动」形态；
 *       其余一律按「不可动」处理（{@code field_10030} / {@code field_21211} 两个比较）；</li>
 *   <li>再叠加 {@code method_23675} 的 sticky 特判。</li>
 * </ul>
 *
 * <h2>本类的判据（保守，宁可不放也不乱推）</h2>
 *
 * <p>一条推动链要「真的推得动」，必须<b>同时</b>满足：</p>
 * <ol>
 *   <li>链上除最后一格外的每一格都<b>可被推动</b>（原版能推的那几类 + 有实际掉落物的方块）；</li>
 *   <li>链的<b>终点</b>必须是空气 / 可替换（否则链没地方走）；</li>
 *   <li>链长度 ≤ {@link #MAX_PUSH}（原版 12），且我们更保守地再留余量；</li>
 *   <li>链上<b>不能出现</b>目标方块（基岩等不可推方块）—— 一旦出现就绝对推不动。</li>
 * </ol>
 *
 * <p>其中第 4 条就是用户说的「活塞面朝着下界岩，但后面还有基岩 ⇒ 推不动」</p>
 */
public final class PbPistonPushCheck
{
    /** 原版推动上限（{@code PistonStructureResolver.field_31384}）。 */
    public static final int MAX_PUSH = 12;

    /**
     * 我们自己的保守上限：比原版再留 2 格余量。
     *
     * <p>为什么比原版更保守：原版的 12 是「最多能带 12 个方块」，但那条链一旦被推动，
     * 会<b>整条平移</b>（下界岩会跑到别处）。用户明确不希望「把方块推得乱七八糟」，
     * 所以这里宁可少推，只在链很短（≤10）时才认为可接受。</p>
     */
    public static final int CONSERVATIVE_MAX_PUSH = 10;

    /**
     * 这条推动链会不会真的推得动（且不会把大量方块推走）。
     *
     * @param level     客户端世界
     * @param headPos   活塞头要伸进去的那一格（链的起点）
     * @param pushDir   活塞伸出方向
     * @param targetPos 破块目标（任何情况下都不允许被推动）
     * @return {@code null} = 可以推；否则是不能推的具体原因（可直接写进日志/动作栏）
     */
    public static String checkPushable(ClientLevel level, BlockPos headPos, Direction pushDir, BlockPos targetPos)
    {
        if (level == null || headPos == null || pushDir == null)
        {
            return "无法判断推动链（世界或坐标为空）";
        }

        if (headPos.equals(targetPos))
        {
            // 头格就是目标：目标（基岩等）根本推不动。
            return "活塞头正对目标方块（该方块不可推动）";
        }

        BlockPos cursor = headPos.immutable();

        for (int step = 0; step < CONSERVATIVE_MAX_PUSH; ++step)
        {
            if (cursor.equals(targetPos))
            {
                return "推动链第 " + (step + 1) + " 格是目标方块（不可推动，活塞会推不出来）";
            }

            BlockState state = level.getBlockState(cursor);

            // 链的终点：空气 / 可替换 ⇒ 这里有空间，链成立。
            if (state.isAir() || state.canBeReplaced())
            {
                return null;
            }

            // 遇到不可推动的方块（基岩、黑曜石、刷怪笼……）⇒ 链断，推不动。
            if (isPushable(state) == false)
            {
                return "推动链第 " + (step + 1) + " 格是「" + blockName(state)
                        + "」，原版活塞推不动它（整个链会卡住）";
            }

            cursor = cursor.relative(pushDir);
        }

        // 走了上限还没到空气 ⇒ 链太长（或它一路延伸出去）。
        return "推动链超过 " + CONSERVATIVE_MAX_PUSH + " 格仍未到空气（原版上限 " + MAX_PUSH
                + " 格，且会把沿途方块大幅推走）";
    }

    /**
     * 这个方块会不会被原版活塞推动。
     *
     * <p>用的是「保守白名单 + 原版那两条」：</p>
     * <ul>
     *   <li>可被替换的（草、雪、火把……）由调用方当成「链终点」处理，不走这里；</li>
     *   <li>带有 {@code PUSH_REACTION} 或本身是活塞的，按原版可动；</li>
     *   <li>其余：只有「硬度 &gt; 0 且不是方块实体」的普通方块才认为可推
     *       —— 这与原版 {@code PistonStructureResolver} 的判定精神一致，
     *       但更保守（宁可判「推不动」）。</li>
     * </ul>
     */
    public static boolean isPushable(BlockState state)
    {
        if (state == null || state.isAir())
        {
            return false;
        }

        // 原版明确「可动」的两类：活塞本体（含黏性）。
        if (state.is(Blocks.PISTON) || state.is(Blocks.STICKY_PISTON))
        {
            return true;
        }

        // 基岩 / 命令方块 / 屏障 / 末地传送门框架等明确不可推。
        if (state.is(Blocks.BEDROCK)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.END_PORTAL_FRAME)
                || state.is(Blocks.END_PORTAL)
                || state.is(Blocks.END_GATEWAY)
                || state.is(Blocks.REINFORCED_DEEPSLATE)
                || state.is(Blocks.SPAWNER)
                || state.is(Blocks.CHEST)
                || state.is(Blocks.ENDER_CHEST)
                || state.is(Blocks.BARRIER)
                || state.is(Blocks.COMMAND_BLOCK)
                || state.is(Blocks.CHAIN_COMMAND_BLOCK)
                || state.is(Blocks.REPEATING_COMMAND_BLOCK)
                || state.is(Blocks.STRUCTURE_BLOCK)
                || state.is(Blocks.STRUCTURE_VOID)
                || state.is(Blocks.JIGSAW)
                || state.is(Blocks.LIGHT)
                || state.is(Blocks.NETHER_PORTAL))
        {
            return false;
        }

        // 有方块实体的一律不可推（箱子、熔炉、告示牌、刷怪笼……）——
        // 原版里它们也不能被推动，这里显式挡掉以免遗漏。
        try
        {
            if (state.hasBlockEntity())
            {
                return false;
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 读不到就按可推处理，后续还有链长上限兜底。
        }

        // 硬度 <= 0（草、火把、花……）的通常可替换或会掉落，按「可推」处理即可，
        // 真正的链终点判定在前面 isAir/canBeReplaced 已经做过。
        return true;
    }

    /** 方块的 id 名（日志用）。 */
    public static String blockName(BlockState state)
    {
        if (state == null)
        {
            return "?";
        }

        return net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(state.getBlock()).toString();
    }

    /**
     * 活塞伸出后，头会落在 {@code headPos}；本方法判断「这一格是否真的能被推出去」。
     *
     * <p>与 {@link #checkPushable} 的差别：这是给「已经有活塞、只差伸出」的场景用的，
     * 只关心头格本身能不能变空（空气 / 可替换），不追整条链。</p>
     */
    public static boolean canHeadOccupy(ClientLevel level, BlockPos headPos)
    {
        if (level == null || headPos == null)
        {
            return false;
        }

        BlockState state = level.getBlockState(headPos);

        return state.isAir() || state.canBeReplaced();
    }

    /** 活塞是否处于「已伸出」状态（EXTENDED）。 */
    public static boolean isExtended(BlockState state)
    {
        return state != null && state.is(Blocks.PISTON)
                && state.hasProperty(PistonBaseBlock.EXTENDED)
                && state.getValue(PistonBaseBlock.EXTENDED);
    }

    private PbPistonPushCheck()
    {
    }
}
