package ink.xiuming.xtweak.feature;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * <b>通用「伪造 {@link BlockHitResult} → 让方块落到指定格」工具</b>
 * （2026-10-20 新增；首个使用者是 {@link PreciseSlabBreaking}）。
 *
 * <h2>1. 为什么需要这一层</h2>
 *
 * <p>本工程有一类需求是「<b>方块要放到 P，但玩家根本没瞄 P</b>」——
 * 精确台阶破坏要补回被拆掉的那一半、活塞强制破坏要贴活塞/拉杆、将来的投影打印机同理。
 * 原版的放置动作 {@code MultiPlayerGameMode.useItemOn(player, hand, hitResult)}
 * 只认一个 {@link BlockHitResult}，所以我们要自己合成一个「看起来像玩家点了某处」的 hit。</p>
 *
 * <p>难点不在发包，而在<b>算清这个 hit 会落到哪一格</b>。原版不是「hit.blockPos 就是落点」，
 * 而是经过 {@code BlockPlaceContext} 再算一次。搞错这一步的后果是「包发出去了、
 * 方块落在隔壁格」，而客户端预测还会先成功一下，非常难查。</p>
 *
 * <h2>2. 落点由什么决定（javap 实测 1.21.11 官方映射）</h2>
 *
 * <p>{@code BlockPlaceContext} 的构造里：</p>
 *
 * <pre>
 * relativePos    = hitResult.getBlockPos().relative(hitResult.getDirection());
 * replaceClicked = level.getBlockState(hitResult.getBlockPos()).canBeReplaced(context);
 *
 * // 然后：
 * public BlockPos getClickedPos() {
 *     return replaceClicked ? super.getClickedPos()        // = hitResult.getBlockPos()
 *                           : relativePos;                 // = hitPos.relative(face)
 * }
 * </pre>
 *
 * <p>也就是说<b>只有两条路</b>，而本类正好各提供一个工厂方法：</p>
 *
 * <ul>
 *   <li><b>{@link #atEmpty}</b> —— 让 {@code hitPos} 自己就是<b>可替换方块</b>（空气 / 水 / 草…），
 *       于是 {@code replaceClicked = true}，落点 = {@code hitPos} <b>本身</b>。
 *       这就是「<b>点空气，方块就放进这格空气里</b>」。Meteor 的 {@code AirPlace}
 *       用的正是这条（hitVec 取命中格中心、pos 取命中格自己）。</li>
 *   <li><b>{@link #borrowFace}</b> —— 让 {@code hitPos} 是一个<b>不可替换</b>的邻居，
 *       落点 = {@code hitPos.relative(face)}。<b>老代码（精确台阶破坏）走的是这条</b>，
 *       所以它必须有「周围有附着方块」才工作。</li>
 * </ul>
 *
 * <h2>3. 服务端会查什么（这是「能不能凭空放」的物理上限）</h2>
 *
 * <p>{@code ServerGamePacketListenerImpl.handleUseItemOn} 的完整校验链（javap 实测）：</p>
 *
 * <ol>
 *   <li>{@code hasClientLoaded()}</li>
 *   <li>{@code ackBlockChangesUpTo(packet.getSequence())} ——
 *       <b>1.21.11 的 {@code ServerboundUseItemOnPacket} 确实带 {@code sequence}</b>；
 *       它用于「方块变更确认」，与放置是否被接受无关</li>
 *   <li>{@code heldStack.isItemEnabled(level.enabledFeatures())}</li>
 *   <li>{@code player.isWithinBlockInteractionRange(hitPos, 1.0D)} —— 距离按<b>命中方块</b>算</li>
 *   <li><b>{@code |hitVec - Vec3.atCenterOf(hitPos)| 每个轴 &lt; 1.0000001D}</b> ——
 *       否则 {@code LOGGER.warn("Rejecting UseItemOnPacket ... too far away from hit block")} 后
 *       {@code return}。<i>Tweakeroo 的 {@code ITEM_USE_PACKET_CHECK_BYPASS}
 *       就是 WrapOperation 掉这个 {@code Vec3.subtract} 来跳过它——那是给「hitVec 与 hitPos 差得远」
 *       的协议用的；我们用不到，见第 5 节。</i></li>
 *   <li>{@code hitPos.getY() <= level.getMaxY()}、{@code awaitingPositionFromClient == null}、
 *       {@code level.mayInteract(player, hitPos)}</li>
 * </ol>
 *
 * <p><b>注意这条链里没有的东西</b>（这决定了本类的可行性）：</p>
 *
 * <ul>
 *   <li>❌ <b>没有「相邻性」检查</b> —— 服务端从不检查 {@code hitPos} 旁边有没有别的不空气方块。</li>
 *   <li>❌ <b>没有「hitPos 不能是空气」检查</b> —— 老说法「必须点一个实体面」在 1.21.11 不成立；
 *       真正决定落点的是 {@code replaceClicked}，而空气是可替换的。</li>
 * </ul>
 *
 * <p>所以「<b>平地上凭空放</b>」在协议层是<b>完全合法</b>的：只要
 * {@code hitPos}（空气）在交互距离内、{@code hitVec} 靠近它、{@code mayInteract} 通过即可。
 * 剩下的唯一关卡是 {@code BlockItem.canPlace → state.canSurvive(...)}，
 * 那是<b>方块自己</b>的规则（台阶的 {@code canSurvive} 是默认 true，可以悬空放）。</p>
 *
 * <h2>4. 客户端预测</h2>
 *
 * <p>{@code MultiPlayerGameMode.useItemOn} 入口第一步是 {@code ensureHasSentCarriedItem()}，
 * 随后 {@code startPrediction(...)} → {@code performUseItemOn} → {@code itemStack.useOn}
 * → {@code BlockItem.place}，<b>在本地就把方块放下去</b>（{@code Level.setBlock(pos, state, 11)}），
 * 再由 {@code BlockStatePredictionHandler} 拿服务端回包对账。
 * 所以调用方在 {@code useItemOn} 返回后<b>立刻读一次世界</b>，就能判断这次到底成没成。</p>
 *
 * <h2>5. 为什么不顺手把 hitVec 校验也绕掉</h2>
 *
 * <p>Tweakeroo 能改的是<b>服务端</b>的 {@code handleUseItemOn}，
 * 那意味着改服务端行为（只在自己开服/单机时成立）。本工程是纯客户端模组，
 * <b>不可能</b>去 WrapOperation 服务端方法。本类的做法是老老实实让
 * {@code hitVec} 落在合法范围内（{@link #atEmpty}/{@link #borrowFace} 都只取面中心，
 * 偏差恒为 0.5 格），<b>不需要也不应该</b>去碰那条校验。</p>
 *
 * <h2>6. 与 {@link SelfActionGuard} 的关系</h2>
 *
 * <p>本类提供 {@link #useItemOnOwned}，把动作包在「本模组自主动作」凭证里。
 * 原因见 {@link SelfActionGuard} 的类注释：本工程有多个功能挂在 {@code useItemOn} 的 HEAD 上做拦截
 * （成熟作物自动收割 {@link HarvestAutoSeed}、告示牌穿透 {@link SignClickThrough}），
 * 我们自己发的放置如果被它们接管，就会「方块没放上去、反而割了一株作物 / 点开了后面的方块」。
 * <b>凡是本模组自己发起的放置，都应该走 {@code useItemOnOwned}。</b></p>
 */
public final class PlacementPackets
{
    /**
     * 服务端 {@code handleUseItemOn} 容许的 {@code hitVec} 偏差（每个轴，严格小于）。
     *
     * <p>来自 javap 常量池 {@code ldc2_w #2632 // double 1.0000001d}。
     * 本类所有工厂方法的偏差都远小于它（面中心 ⇒ 正好 0.5），这里只用于
     * {@link #isHitVecAcceptable} 做自检。</p>
     */
    public static final double MAX_HIT_VEC_OFFSET = 1.0000001D;

    private PlacementPackets()
    {
    }

    // ==================================================================
    // 一、两个落点工厂（对应 getClickedPos 的两条分支）
    // ==================================================================

    /**
     * <b>「点空气自己」</b>：构造一个 hit，使 {@code getClickedPos() == airPos}。
     *
     * <p>做法：{@code hitPos = airPos}（它必须是<b>可替换</b>方块，通常是空气），
     * {@code hitVec} 取该格 {@code face} 面的中心 —— 这样
     * {@code replaceClicked = true} ⇒ 落点 = {@code hitPos} 本身。</p>
     *
     * <p><b>这是平地/悬空放置的关键</b>：周围一个实体方块都没有时，老做法
     * （{@link #borrowFace}）挑不出任何邻居，而这里照样成立。</p>
     *
     * <p><b>只选 {@code UP} / {@code DOWN} 这两个面</b>是有意的：台阶的
     * {@code getStateForPlacement} 对这两个面是<b>无条件</b>的
     * （{@code face == DOWN ⇒ TOP}、{@code face == UP ⇒ BOTTOM}），
     * 不依赖命中点的 y 分数，结果完全可预测。侧面则要靠
     * {@code clickY - pos.y > 0.5} 的浮点比较，容易差之毫厘。</p>
     *
     * @param airPos 目标格（<b>必须是可替换方块</b>，否则落点会跑到隔壁去）
     * @param face   点击面，用 {@code UP} 放下半砖 / {@code DOWN} 放上半砖
     * @return 合成的 hit（{@code hitPos == airPos}、{@code hitVec == 该面中心}）
     */
    public static BlockHitResult atEmpty(BlockPos airPos, Direction face)
    {
        return new BlockHitResult(faceCenter(airPos, face), face, airPos.immutable(), false);
    }

    /**
     * <b>「借邻居的面」</b>：构造一个 hit，使 {@code getClickedPos() == neighbour.relative(face)}。
     *
     * <p>做法：{@code hitPos = neighbour}（<b>必须不可替换</b>，否则落点会跑到邻居自己身上），
     * {@code hitVec} 取 {@code neighbour} 的 {@code face} 面中心 ⇒
     * {@code replaceClicked = false} ⇒ 落点 = {@code neighbour.relative(face)}。</p>
     *
     * <p>这是原版「站在地上往脚下看、点地面顶面放砖」的同款路径，最像正常玩家操作；
     * 代价是<b>必须有 {@code neighbour} 这个实体方块存在</b>，而且它自己响应右键时
     * 会把这次点击吃掉（门 / 活板门 / 箱子 / 按钮 / 拉杆 …）。</p>
     *
     * @param neighbour 要借面的邻居方块位置（<b>必须不可替换</b>）
     * @param face      点在邻居的哪个面上（落点 = {@code neighbour.relative(face)}）
     * @return 合成的 hit
     */
    public static BlockHitResult borrowFace(BlockPos neighbour, Direction face)
    {
        return new BlockHitResult(faceCenter(neighbour, face), face, neighbour.immutable(), false);
    }

    /**
     * 格子的某一面的中心点。
     *
     * <p>例如 {@code face == UP} 时返回 {@code (x+0.5, y+1.0, z+0.5)}。
     * 到方块中心的距离恒为 0.5 格（单轴），稳稳在服务端 1.0000001 的容许范围内。</p>
     */
    public static Vec3 faceCenter(BlockPos pos, Direction face)
    {
        return Vec3.atCenterOf(pos).add(
                face.getStepX() * 0.5D,
                face.getStepY() * 0.5D,
                face.getStepZ() * 0.5D);
    }

    // ==================================================================
    // 二、落点预测 / 自检（发包之前就能知道会不会放错格）
    // ==================================================================

    /**
     * <b>发包前预测落点</b>：照着 {@code BlockPlaceContext.getClickedPos()} 的两分支算一遍。
     *
     * <p>给调用方一个「这次伪造的 hit 到底会落到哪一格」的答案，
     * 从而能在真正发包<b>之前</b>就否掉错的候选，而不是靠「发完再看世界」来事后发现。</p>
     *
     * <p><b>精度说明</b>：这里用无参的 {@code state.canBeReplaced()}，也就是
     * {@code BlockPlaceContext} 里那条 {@code canBeReplaced(context)} 的默认实现。
     * 绝大多数方块两者一致；唯一的差别是少数方块（如 {@code SlabBlock}）
     * 覆写了带参版本（允许同类半砖合并成双半砖）。对「目标是空气 / 水」这种
     * <b>可替换方块</b>来说，两者结果相同，所以本方法在
     * {@link #atEmpty} 那条路上是精确的。</p>
     *
     * @param level 客户端世界
     * @param hit   待发送的 hit
     * @return 原版将会使用的位置；{@code level} 或 {@code hit} 为空时返回 {@code null}
     */
    public static BlockPos clickedPosOf(Level level, BlockHitResult hit)
    {
        if (level == null || hit == null)
        {
            return null;
        }

        BlockPos hitPos = hit.getBlockPos();

        if (level.getBlockState(hitPos).canBeReplaced())
        {
            return hitPos;
        }

        return hitPos.relative(hit.getDirection());
    }

    /**
     * 自检：这个 hit 的 {@code hitVec} 是否满足服务端的距离校验。
     *
     * <p>全部 {@link #atEmpty} / {@link #borrowFace} 造出来的 hit 都应该返回 {@code true}
     * （偏差恒为 0.5 &lt; 1.0000001）。留着这条是为了<b>防御手写 hit</b>：
     * 一旦有人在别处直接 {@code new BlockHitResult(随便一个 Vec3, ...)}，
     * 发包前自检就能提前发现「服务端一定会 warn + return」的那种情况。</p>
     */
    public static boolean isHitVecAcceptable(BlockHitResult hit)
    {
        if (hit == null || hit.getBlockPos() == null || hit.getLocation() == null)
        {
            return false;
        }

        Vec3 delta = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));

        return Math.abs(delta.x) < MAX_HIT_VEC_OFFSET
                && Math.abs(delta.y) < MAX_HIT_VEC_OFFSET
                && Math.abs(delta.z) < MAX_HIT_VEC_OFFSET;
    }

    // ==================================================================
    // 三、发送
    // ==================================================================

    /**
     * 发一次放置，并把它标记成「本模组自主动作」（见 {@link SelfActionGuard}）。
     *
     * <p>返回的是<b>客户端预测</b>的结果：{@code consumesAction()} 为真是「原版认为这次放置成立」，
     * 且本地世界应当已经变了（{@code Level.setBlock(..., 11)}）。调用方仍应<b>回读一次世界</b>
     * 做落地自检（服务端可能事后拒绝并回滚）。</p>
     *
     * @param ownerId  发起者标识（约定用功能 id，例如 {@code "preciseSlabBreaking"}）
     * @param gameMode 客户端交互管理器（{@code Minecraft.gameMode}）
     * @param player   本地玩家
     * @param hand     用哪只手
     * @param hit      伪造好的 hit（建议先用 {@link #isHitVecAcceptable} 自检）
     * @return 原版返回的 {@link InteractionResult}；入参不全会返回 {@link InteractionResult#FAIL}
     */
    public static InteractionResult useItemOnOwned(String ownerId, MultiPlayerGameMode gameMode,
            LocalPlayer player, InteractionHand hand, BlockHitResult hit)
    {
        if (gameMode == null || player == null || hand == null || hit == null)
        {
            return InteractionResult.FAIL;
        }

        // runOwned 只收 Runnable，这里用一个单元素数组把返回值带出来。
        // 之所以不复制一份 SelfActionGuard 的逻辑：凭证的「finally 一定清 + 每 tick 兜底清」
        // 是唯一实现，绕开它自己 set/clear 迟早会漏。
        InteractionResult[] result = { InteractionResult.FAIL };

        SelfActionGuard.runOwned(ownerId, () ->
                result[0] = gameMode.useItemOn(player, hand, hit));

        return result[0];
    }

    /**
     * 给日志用的一句话描述（哪个格子的哪个面、落点算出来是哪）。
     *
     * <p>只读，不改任何状态；{@code level} 为空时省略落点。</p>
     */
    public static String describe(Level level, BlockHitResult hit)
    {
        if (hit == null)
        {
            return "hit=null";
        }

        BlockPos clicked = clickedPosOf(level, hit);

        return "点 " + hit.getBlockPos().toShortString() + " 的 " + hit.getDirection()
                + " 面（落点 " + (clicked == null ? "?" : clicked.toShortString()) + "）";
    }
}
