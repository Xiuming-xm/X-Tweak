package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * <b>精确台阶破坏</b>（<b>2026-10-17 新增</b>）—— 破坏「双半砖」时只拆掉你瞄的那一半。
 *
 * <h2>1. 语义</h2>
 *
 * <p>「两个台阶堆叠」= <b>双半砖</b>：<b>同一个方块</b>里下 + 上两块同类半砖
 * （原版两块同类半砖合成即得，即 {@code SlabType.DOUBLE}，不是上下两个方块）。</p>
 *
 * <ul>
 *   <li>玩家瞄这个双半砖的<b>下半部</b>并破坏 → 原版把整块拆掉（掉 2 个台阶）
 *       → 本功能立刻把同类台阶补回该方块的<b>上半部</b> → 净效果 = 只剩上半砖。</li>
 *   <li>玩家瞄<b>上半部</b> → 同理补回<b>下半部</b> → 净效果 = 只剩下半砖。</li>
 *   <li>完成后（子设置开着时）切回玩家原来的工具 / 物品（切回原快捷栏槽位）。</li>
 * </ul>
 *
 * <p><b>生效条件（2026-10-17 起）</b>：必须<b>按住</b>
 * {@link PersonalConfig.PreciseSlabBreaking#MODIFIER} 选定的修饰键
 * （默认 <b>Shift</b>）去破坏双半砖才会触发本功能；<b>不按修饰键 = 完全原版行为</b>。
 * 选「不按修饰键（点击即触发）」则点击即触发，也就是本功能过去的无条件行为。
 * 判定见 {@link #isModifierHeld}。</p>
 *
 * <h2>1.1 按住左键时补回的那一半会被接着拆掉 —— 这是刻意不做抑制的结果，不是缺陷</h2>
 *
 * <p>补砖发生在破坏<b>之后</b>。玩家<b>按住左键不放</b>、准心又停在同一层时，
 * 原版会接着把刚补回的那一半也拆掉（原版破坏完成后置
 * {@code destroyDelay = 5}，这几刻内继续挖就会命中新补的半砖），净效果退化成原版。</p>
 *
 * <p>本功能<b>刻意不做</b>任何「补回去之后抑制再破坏 / 短暂屏蔽该位置 / 等松开左键」
 * 之类的机制：<b>补完被继续挖掉属于使用者自己没瞄好，按设计接受</b>。
 * 正常瞄准独立的一层就不会继续瞄准其他层。这是本功能<b>主动选择的边界</b>，
 * 不是实现缺陷，也不再作为「已知限制」记录。</p>
 *
 * <h2>2. 状态机（IDLE → 等待方块变空气 → 放置 → 收尾）</h2>
 *
 * <pre>
 * IDLE
 *   │  MultiPlayerGameMode.startDestroyBlock 的 HEAD（本类 onDestroyStart）
 *   │  · 玩家实际瞄准的方块（Minecraft.hitResult）必须是双半砖，否则不介入
 *   │  · 记下 (pos, 补哪一半, 破坏前的台阶物品, 世界/维度, 原快捷栏槽位, 截止刻)
 *   ▼
 * WAIT_BLOCK     每 tick（malilib TickHandler 的客户端 tick 回调，位于 Minecraft.tick 末尾）
 *   │  level.getBlockState(pos) 仍是那个双半砖 → 什么都不做，继续等
 *   ▼
 * PLACE          该位置真的不再是那个双半砖了（客户端本地预测已把方块设成空气）
 *   │  · 位置不是可替换方块（被别人占了）→ 放弃
 *   │  · 快捷栏里没有同类台阶 → 继续等（不硬等掉落物，等到超时为止）
 *   │  · acquireHotbar 把台阶拿到手上 → 构造右键形状 → 原版预检 → useItemOn
 *   ▼
 * SETTLE         finally 里一定收尾：release(...) 切回原工具（子设置关掉则不切）
 *   │  无论成功 / 抛异常 / 放弃，记账都在这里清空
 *   ▼
 * IDLE
 * </pre>
 *
 * <h2>3. 中止条件（一条都不许把玩家卡住）</h2>
 * <ol>
 *   <li><b>超时</b>：从记录意图起超过 {@code preciseSlabTimeout} 刻（默认 20）→ 清状态，不做任何右键。</li>
 *   <li><b>功能被关</b>：开关中途关掉 → 立刻清状态。</li>
 *   <li><b>玩家死亡 / 已移除</b>：清状态。</li>
 *   <li><b>换世界 / 换维度</b>：{@link ClientLevel} 实例变了或 {@code level.dimension()} 变了 → 清状态。</li>
 *   <li><b>位置被占</b>：该位置现在不是可替换方块 → 放弃（绝不硬放、不覆盖别人的方块）。</li>
 *   <li><b>快捷栏里没有同类台阶</b>：等超时到点 → 放弃并记一条 {@link XtweakLog#once}。</li>
 *   <li><b>找不到合法右键形状</b> → 放弃并记一条日志（<b>2026-10-20 起平地与悬空已不再属于这一类</b>，
 *       见第 5 节）。</li>
 * </ol>
 *
 * <h2>4. 为什么用「合成一个 BlockHitResult + 原版预检」这条路</h2>
 *
 * <p>javap 实测（1.21.11 官方映射，证据见实现报告）：</p>
 * <ul>
 *   <li>{@code MultiPlayerGameMode.useItemOn(LocalPlayer, InteractionHand, BlockHitResult)}
 *       内部第一步是私有的 {@code ensureHasSentCarriedItem()}（把刚换的选中槽发给服务端），
 *       随后 {@code startPrediction(...)} → {@code ItemStack.useOn} → {@code BlockItem.place}
 *       <b>在客户端本地就把方块放下去</b>（{@code Level.setBlock(pos, state, 11)}），
 *       并由 {@code BlockStatePredictionHandler} 拿服务端回包对账。所以本功能在客户端
 *       能立刻看到放置结果，服务端看到的就是一次普通右键。</li>
 *   
 *   <li>{@code SlabBlock.getStateForPlacement}：{@code face == DOWN} ⇒ TOP、
 *       {@code face == UP} ⇒ BOTTOM、侧面 ⇒ {@code clickY - clickedPos.y > 0.5} 则 TOP 否则 BOTTOM。
 *       这两种形状各自<b>无条件</b>给出想要的半砖，侧面形状还要靠命中点的 y 分数。</li>
 * </ul>
 *
 * <p>因此本类先按「最稳的优先」造一小组候选形状，再用原版自己的
 * {@link BlockPlaceContext} 逐个预演（{@code getClickedPos().equals(P)} +
 * {@code canPlace()} + {@code getStateForPlacement} 出来的 {@code SlabType} 是否等于想要的），
 * 只有预演通过才真的调 {@code useItemOn}。预演是纯客户端对象运算，不发包、不改世界。</p>
 *
 * <h2>5. 落点怎么算 —— 为什么老版本「平地上不补砖」（2026-10-20 已修）</h2>
 *
 * <p>原版算落点的规则只有两条（javap 实测 {@code BlockPlaceContext}，证据见实现报告）：</p>
 *
 * <pre>
 * relativePos    = hitPos.relative(face);
 * replaceClicked = level.getBlockState(hitPos).canBeReplaced(context);
 * getClickedPos() = replaceClicked ? hitPos : relativePos;
 * </pre>
 *
 * <p><b>老版本只用第二条</b>（{@link PlacementPackets#borrowFace}）：必须找一个
 * <b>不可替换</b>的邻居、点它朝 P 的那一面，落点才等于 P。于是：</p>
 *
 * <ul>
 *   <li>双半砖<b>站在地面上</b>时，上半砖要靠「点 P 下方那块的顶面」（{@code face == UP} ⇒ BOTTOM），
 *       而下半砖要靠「点 P 上方那块的底面」（{@code face == DOWN} ⇒ TOP）——
 *       可上方几乎总是空气，于是退化成「借同层水平邻居的侧面 + 命中点 y 分数」，
 *       而那个邻居一旦不存在（<b>平地 / 悬空</b>），就<b>一条候选都造不出来</b> → 放弃。
 *       这正是用户报的「<b>周围没有附着方块就不补放</b>」。</li>
 * </ul>
 *
 * <p><b>现在的修法</b>：加第二条路 {@link PlacementPackets#atEmpty} ——
 * <b>直接点目标格自己的空气</b>。因为空气 {@code canBeReplaced()} 为真 ⇒
 * {@code replaceClicked = true} ⇒ {@code getClickedPos() = hitPos = P}，
 * 方块就落进这格空气里。这条不需要任何邻居，<b>平地与悬空都成立</b>。</p>
 *
 * <p>可行性依据（服务端 {@code handleUseItemOn} 的完整校验链，javap 实测）：
 * 只查 {@code hasClientLoaded} / {@code ackBlockChangesUpTo(sequence)} / {@code isItemEnabled} /
 * {@code isWithinBlockInteractionRange(hitPos, 1.0)} / <b>{@code |hitVec - center(hitPos)| < 1.0000001}</b> /
 * {@code y <= maxY} / {@code mayInteract}。<b>没有任何「必须相邻实体方块」或「hitPos 不能是空气」的检查</b>。
 * 所以凭空放在协议层完全合法；这也是 Meteor 的 {@code AirPlace} 一直能用的原因。</p>
 *
 * <p>剩下的唯一关卡是 {@code BlockItem.canPlace → state.canSurvive(...)}，
 * 而台阶的 {@code canSurvive} 是默认实现（恒真），可以悬空放。</p>
 *
 * <p>顺带一个同源的坑：借面那个邻居如果自己会响应右键（门 / 活板门 / 栅栏门 / 箱子 /
 * 按钮 / 拉杆 …），原版 {@code useItemOn} 会在它那里就 CONSUME 掉，补砖右键被吃掉。
 * 处理办法是<b>排三档优先级</b>（同方块 &gt; 其它台阶 &gt; 其余，见
 * {@link #rankOfNeighbour}）外加落地自检（{@link #ONCE_EATEN} 那条日志）；
 * 成熟作物则直接排除（{@link HarvestAutoSeed#isMature}）。
 * <b>2026-10-20 起这条也有了兜底</b>：借面候选全部失败（或被吃掉）时，
 * 会再试一次「点空气自己」，从而不再依赖邻居是否友好。</p>
 *
 * <h2>6. 纯客户端 / 不刷物品</h2>
 *
 * <p>只用原版客户端 API：{@code MultiPlayerGameMode.startDestroyBlock} / {@code useItemOn}、
 * {@code Inventory.setSelectedSlot}（经由 {@link FarmHotbarSupply}）、
 * {@code BlockPlaceContext} 预演。<b>不发任何自定义包</b>。</p>
 *
 * <p>双半砖的掉落本来就是 2 个同类台阶（原版战利品表里那条
 * {@code block_state_property: type=double → set_count 2}），
 * 破坏前世界 2 → 破坏后世界 0 + 背包 2 → 补 1 后世界 1 + 背包 1 = 2，总数守恒。</p>
 *
 * <p><b>破坏前就要把物品记下来</b>：{@code state.getBlock().asItem()}
 * （{@code Block.asItem()} 读的是该方块注册时绑定的物品，与 {@code SlabType} 无关），
 * 破坏后 state 变空气就再也取不到了。</p>
 *
 * <p>本类是普通工具类，放在 {@code feature/} 包；{@code mixin/} 包里只有
 * {@link ink.xiuming.xtweak.mixin.PreciseSlabBreakingMixin} 一个真正的 mixin。</p>
 */
public final class PreciseSlabBreaking
{
    /** 功能标识（日志 / 故障隔离用）—— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "preciseSlabBreaking";

    /** 日志里的中文功能名。 */
    private static final String FEATURE = "精确台阶破坏";

    /** 「快捷栏里没有同类台阶」这条日志的 once 键。 */
    private static final String ONCE_NO_SLAB = FEATURE_ID + ".noSlab";

    /** 「找不到合法右键形状」这条日志的 once 键。 */
    private static final String ONCE_NO_SHAPE = FEATURE_ID + ".noShape";

    /** 「右键被邻居方块交互吃掉 / 没变成放置」这条日志的 once 键。 */
    private static final String ONCE_EATEN = FEATURE_ID + ".rightClickEaten";

    /**
     * 侧面候选用的四个水平方向。
     *
     * <p>刻意写成显式数组而不是 {@code Direction.Plane.HORIZONTAL} 迭代：
     * 侧面的命中点要按方向算共享面中心，显式列表让这一步一眼可读。</p>
     */
    private static final Direction[] HORIZONTAL =
            { Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST };

    /** 状态机的四个阶段（只为自证日志与可读性，判定本身只看下面那几个字段）。 */
    private enum Phase
    {
        /** 没有待办的补砖。 */
        IDLE,
        /** 已经记下意图，等该位置真的不再是那个双半砖。 */
        WAIT_BLOCK,
        /** 方块已经不是双半砖了，这一刻尝试补砖。 */
        PLACE,
        /** 收尾（切回原工具 + 清账）。 */
        SETTLE
    }

    // ------------------------------------------------------------------
    // 记账（整局只有一个待办：同一时刻玩家只可能在拆一个方块）
    // ------------------------------------------------------------------

    /** 待补砖的方块位置。 */
    private static BlockPos targetPos;

    /** 要补哪一半：{@code TOP} = 补上半砖；{@code BOTTOM} = 补下半砖。 */
    private static SlabType wantedHalf;

    /** 补砖用的物品（破坏<b>前</b>从 {@code state.getBlock().asItem()} 记下来的）。 */
    private static Item restoreItem;

    /** 破坏前那个台阶方块 —— 用来判断「这个位置还是原来那个双半砖」。 */
    private static Block originalBlock;

    /** 记录意图时所在的世界实例（换世界 / 换维度就作废）。 */
    private static ClientLevel recordedLevel;

    /** 记录意图时所在的维度。 */
    private static ResourceKey<Level> recordedDimension;

    /** 记录意图时玩家所在的快捷栏槽位（诊断用；真正切回由 {@link FarmHotbarSupply} 记账）。 */
    private static int breakSelectedSlot = -1;

    /** 已经等了多少刻。 */
    private static int waitedTicks;

    /** 当前阶段（诊断用）。 */
    private static Phase phase = Phase.IDLE;

    /** malilib 的客户端 tick 回调是否已经注册。 */
    private static boolean tickHandlerInstalled;

    private PreciseSlabBreaking()
    {
    }

    // ==================================================================
    // 一、破坏入口（mixin 在 startDestroyBlock 的 HEAD 调这里，不取消原版破坏）
    // ==================================================================

    /**
     * 左键点到方块时的<b>记录意图</b>入口。
     *
     * <p>调用点：{@code MultiPlayerGameMode.startDestroyBlock(BlockPos, Direction)} 的
     * {@code HEAD}。<b>不取消</b>原版逻辑、不改任何参数 —— 原版该发的
     * {@code START_DESTROY_BLOCK} 照常发，破坏进度照常推进。</p>
     *
     * <p>判定读的是 {@code minecraft.hitResult}（玩家实际瞄准的那个方块），
     * 而不是只看传进来的 {@code pos}：两者都对上才介入，避免「别的模组重入
     * {@code startDestroyBlock}」这类情况下误判。{@code hitResult} 由
     * {@code GameRenderer.pick(float)} 每帧写一次（javap 实测
     * {@code putfield Minecraft.hitResult}），而 {@code Minecraft.startAttack()}
     * 就是读它拿到 {@code pos} / {@code direction} 再调本方法的，
     * 所以这里读到的必定是<b>本次点击</b>那一次的结果。</p>
     *
     * @param minecraft 客户端实例（mixin 用 {@code @Shadow} 拿到的 {@code minecraft} 字段）
     * @param pos       即将开始破坏的方块位置
     * @param direction 命中面
     */
    public static void onDestroyStart(Minecraft minecraft, BlockPos pos, Direction direction)
    {
        // 本模组自己发起的破坏（例如活塞强制破坏要挖掉活塞）：凭证放行，不记录补砖意图。
        // 必须放在功能开关判断之前 —— 自家动作不该被本功能接管（挖活塞的 pos 万一正好是
        // 双半砖、或者玩家还按着修饰键，就会把模组自己的破坏当成玩家拆砖去补一块）。
        if (SelfActionGuard.isOwned())
        {
            return;
        }

        if (minecraft == null || pos == null)
        {
            return;
        }

        if (XTweakConfigs.Features.PRECISE_SLAB_BREAKING.getBooleanValue() == false)
        {
            return;
        }

        // 生效条件（2026-10-17 新增）：必须按住子设置里选的修饰键。
        // 选「不按修饰键（点击即触发）」时 isModifierHeld 直接返回 true。
        // 不满足就早退 —— 下面一个字段都不写，走的完全是原版行为（不取消、不干预）。
        if (isModifierHeld(minecraft, (ConfigEnums.ModifierKey)
                PersonalConfig.PreciseSlabBreaking.MODIFIER.getOptionListValue()) == false)
        {
            return;
        }

        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;

        if (level == null || player == null)
        {
            return;
        }

        BlockState state = level.getBlockState(pos);

        // 只认双半砖：同一个方块里下 + 上两块同类半砖
        if ((state.getBlock() instanceof SlabBlock) == false
                || state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE)
        {
            return;
        }

        // 必须真的是玩家瞄着的那个方块
        HitResult hit = minecraft.hitResult;

        if (!(hit instanceof BlockHitResult blockHit))
        {
            return;
        }

        if (blockHit.getBlockPos().equals(pos) == false)
        {
            return;
        }

        SlabType want = wantedHalfFor(blockHit, pos);
        Item item = state.getBlock().asItem();

        if (item == null)
        {
            return;
        }

        if (targetPos != null && targetPos.equals(pos) == false)
        {
            XtweakLog.debug(FEATURE, "记录意图",
                    "上一次的补砖意图（{}）被新的破坏目标顶掉，已丢弃", targetPos.toShortString());
        }

        ensureTickHandler();

        targetPos = pos.immutable();
        wantedHalf = want;
        restoreItem = item;
        originalBlock = state.getBlock();
        recordedLevel = level;
        recordedDimension = level.dimension();
        breakSelectedSlot = player.getInventory().getSelectedSlot();
        waitedTicks = 0;
        phase = Phase.WAIT_BLOCK;

        XtweakLog.debug(FEATURE, "记录意图",
                "瞄到双半砖 {}（面 {}，命中 y 分数 {}），准备补 {}，物品 {}，原槽位 {}",
                pos.toShortString(), direction, hitFraction(blockHit, pos), want, item, breakSelectedSlot);
    }

    // ==================================================================
    // 一之二、修饰键判定（2026-10-17 新增）
    // ==================================================================

    /**
     * 子设置选的修饰键当前是否<b>按住</b>。
     *
     * <p><b>用的 API</b>：{@code InputConstants.isKeyDown(Window, int)}
     * —— javap 实测 1.21.11 官方映射原文
     * {@code public static boolean isKeyDown(com.mojang.blaze3d.platform.Window, int);}，
     * 实现是 {@code window.handle()} → {@code GLFW.glfwGetKey(handle, key) == GLFW_PRESS}。</p>
     *
     * <p><b>为什么选它</b>（本工程 {@code common} 子模块<b>没有 AccessWidener</b>，
     * 所以只能用公开 API / 已有的 {@code @Shadow} 写法）：</p>
     * <ul>
     *   <li>它是 {@code InputConstants} 的公开静态方法，<b>不碰任何私有成员</b>，
     *       不需要 AW、不需要 {@code @Shadow}。</li>
     *   <li>键码用同一批公开常量（{@code InputConstants.KEY_LSHIFT} 等），
     *       所以本类<b>完全不引入 GLFW 依赖</b>。</li>
     *   
     * </ul>
     *
     * <p><b>左右键都认</b>：Shift → LSHIFT/RSHIFT、Ctrl → LCONTROL/RCONTROL、
     * Alt → LALT/RALT。{@link ConfigEnums.ModifierKey#NONE}（「不按修饰键（点击即触发）」）
     * 直接返回 {@code true}，即点击就触发。</p>
     *
     * @param minecraft 客户端实例（mixin 用 {@code @Shadow} 拿到的 {@code minecraft} 字段）
     * @param modifier  子设置 {@code preciseSlabModifier} 的当前取值
     * @return 该修饰键是否按住；{@code NONE} 恒为 {@code true}，
     *         实例 / 窗口为 null 或判定失败一律 {@code false}
     */
    private static boolean isModifierHeld(Minecraft minecraft, ConfigEnums.ModifierKey modifier)
    {
        if (modifier == null || modifier == ConfigEnums.ModifierKey.NONE)
        {
            return true;
        }

        Window window = minecraft == null ? null : minecraft.getWindow();

        if (window == null)
        {
            return false;
        }

        if (modifier == ConfigEnums.ModifierKey.SHIFT)
        {
            return isEitherKeyDown(window, InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT);
        }

        if (modifier == ConfigEnums.ModifierKey.CONTROL)
        {
            return isEitherKeyDown(window, InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL);
        }

        if (modifier == ConfigEnums.ModifierKey.ALT)
        {
            return isEitherKeyDown(window, InputConstants.KEY_LALT, InputConstants.KEY_RALT);
        }

        // 理论上到不了这里（枚举只有上面四个值）；走不到的分支一律当作「没按」。
        return false;
    }

    /**
     * 两个键码里任意一个按住就算按住。
     *
     * <p><b>绝不抛异常</b>：GLFW 还没初始化时 {@code glfwGetKey} 会抛
     * {@code IllegalStateException}（{@code Window.handle()} 也可能抛），
     * 这里整段兜住并返回 {@code false}。判定失败最多是「本次不触发本功能」，
     * 绝不能把玩家的破坏流程带崩 —— 早退之后走的完全是原版行为。</p>
     */
    private static boolean isEitherKeyDown(Window window, int keyA, int keyB)
    {
        try
        {
            return InputConstants.isKeyDown(window, keyA) || InputConstants.isKeyDown(window, keyB);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    /**
     * 「瞄的是哪一半」⇒「要补回哪一半」。
     *
     * <p>规则与 {@code SlabBlock.getStateForPlacement} 对「面」的用法保持一致：
     * {@code DOWN} 面 = 打在方块底面 = 下半部；{@code UP} 面 = 打在顶面 = 上半部；
     * 侧面则用命中点的 y 分数（{@code clickY - pos.y}）以 0.5 为界。</p>
     *
     * @return 瞄下半部 ⇒ 补 {@link SlabType#TOP}；瞄上半部 ⇒ 补 {@link SlabType#BOTTOM}
     */
    private static SlabType wantedHalfFor(BlockHitResult hit, BlockPos pos)
    {
        Direction face = hit.getDirection();
        boolean aimedLower;

        if (face == Direction.DOWN)
        {
            aimedLower = true;
        }
        else if (face == Direction.UP)
        {
            aimedLower = false;
        }
        else
        {
            aimedLower = hitFraction(hit, pos) < 0.5D;
        }

        return aimedLower ? SlabType.TOP : SlabType.BOTTOM;
    }

    private static double hitFraction(BlockHitResult hit, BlockPos pos)
    {
        return hit.getLocation().y - pos.getY();
    }

    // ==================================================================
    // 二、每 tick 驱动（malilib 的客户端 tick 回调：Minecraft.tick 的 RETURN）
    // ==================================================================

    /**
     * 客户端 tick 回调 —— 状态机的推进器。
     *
     * <p>注册方式是复用工程现成机制：malilib 的
     * {@code TickHandler.getInstance().registerClientTickHandler(...)}
     * （{@link ink.xiuming.xtweak.options.ConfigLiveUpdate} 用的就是这一条）。
     * javap 实测 malilib 的 {@code MixinMinecraft.malilib_onPostKeyboardInput} 注入在
     * {@code Minecraft.tick()V} 的 {@code RETURN}，也就是在 {@code handleKeybinds()} 之后 ——
     * 而 {@code continueDestroyBlock} 的收尾（以及它内部的本地 {@code destroyBlock}）
     * 正好发生在 {@code handleKeybinds()} 里，所以<b>同一 tick</b> 就能看到方块已经变成空气，
     * 补砖的 {@code USE_ITEM_ON} 包紧跟在 {@code STOP_DESTROY_BLOCK} 后面发出，时序天然有序。
     * 走这条路<b>不需要新增任何 mixin 注入点</b>。</p>
     */
    public static void onClientTick(Minecraft minecraft)
    {
        if (phase == Phase.IDLE || targetPos == null)
        {
            return;
        }

        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;
        ClientLevel level = minecraft == null ? null : minecraft.level;

        // 功能被关掉：立刻清状态（不给玩家留任何跨 tick 的残留）
        if (XTweakConfigs.Features.PRECISE_SLAB_BREAKING.getBooleanValue() == false)
        {
            discard("功能已关闭");
            return;
        }

        // 已经不在世界里了：容器点击 / 右键都无从谈起，直接清账
        if (player == null || gameMode == null || level == null)
        {
            discard(null);
            return;
        }

        // 换世界 / 换维度
        if (level != recordedLevel
                || (recordedDimension != null && recordedDimension.equals(level.dimension()) == false))
        {
            discard("换世界或换维度");
            return;
        }

        if (player.isRemoved() || player.isDeadOrDying())
        {
            discard("玩家已死亡或已移除");
            return;
        }

        int timeout = PersonalConfig.PreciseSlabBreaking.TIMEOUT.getIntegerValue();
        ++waitedTicks;

        if (waitedTicks > timeout)
        {
            XtweakLog.once(FEATURE_ID + ".timeout", FEATURE, "补砖",
                    "等了 {} 刻还没等到方块消失，本次补砖已放弃（位置：{}）", timeout, targetPos.toShortString());
            discard(null);
            return;
        }

        BlockPos pos = targetPos;
        BlockState now = level.getBlockState(pos);

        // 还是原来那个双半砖 ⇒ 服务端还没确认（或玩家已经松手），继续等
        if (now.getBlock() == originalBlock && now.getValue(SlabBlock.TYPE) == SlabType.DOUBLE)
        {
            return;
        }

        // 位置被别的东西占了：绝不硬放、不覆盖别人的方块
        if (now.canBeReplaced() == false)
        {
            XtweakLog.once(FEATURE_ID + ".occupied", FEATURE, "补砖",
                    "位置 {} 已经被 {} 占用，本次补砖放弃", pos.toShortString(), now.getBlock());
            discard(null);
            return;
        }

        phase = Phase.PLACE;
        attemptPlace(gameMode, player, level, pos, timeout);
    }

    // ==================================================================
    // 三、放置
    // ==================================================================

    /**
     * 把「没被瞄到的那一半」补回去。
     *
     * <p>快捷栏里没有同类台阶时<b>不硬等掉落物</b>：本 tick 什么都不做，
     * 等下一次 tick 再看一眼，到超时到点才放弃并记一条日志。</p>
     */
    private static void attemptPlace(MultiPlayerGameMode gameMode, LocalPlayer player,
            ClientLevel level, BlockPos pos, int timeout)
    {
        Item item = restoreItem;

        if (item == null)
        {
            discard(null);
            return;
        }

        // 2026-10-24：「从背包中取出物品」已收敛成「通用」分类的一个总开关
        // （{@code XTweakConfigs.Features.SEARCH_BACKPACK}，默认开）。本功能借
        // {@link FarmHotbarSupply#acquireHotbar} 取同类台阶：先找快捷栏 / 副手，找不到才走主背包；
        // 是否允许走主背包由这个总开关决定 —— 这里必须显式把当前值写进 FarmHotbarSupply，
        // 不能让它停在上一刻自动农商留下的值上。关掉总开关时行为回退成「只用快捷栏」。
        FarmHotbarSupply.setAllowBackpack(XTweakConfigs.Features.SEARCH_BACKPACK.getBooleanValue());
        int acquired = FarmHotbarSupply.acquireHotbar(player, gameMode, stack -> stack.is(item));

        if (acquired == FarmHotbarSupply.RESULT_MISSING)
        {
            if (waitedTicks >= timeout)
            {
                XtweakLog.once(ONCE_NO_SLAB, FEATURE, "补砖",
                        "快捷栏里没有同类台阶，本次补砖已放弃（双半砖已被正常拆掉，掉落物留在世界里）");
                discard(null);
            }

            return;
        }

        try
        {
            ItemStack stack = player.getInventory().getSelectedItem();
            List<BlockHitResult> hits = chooseHits(level, player, stack, pos, wantedHalf);

            if (hits.isEmpty())
            {
                // 2026-10-20：平地 / 悬空已经不再落到这里（会有 atEmpty 候选），
                // 能走到这条说明「目标格不可替换」或「超出交互距离」——两者都被
                // isAirPlaceable 挡掉了，属于真正无解的情况。
                XtweakLog.once(ONCE_NO_SHAPE, FEATURE, "补砖",
                        "位置 {} 造不出任何合法右键形状（不在交互距离内，或目标格已不可替换），本次补砖放弃",
                        pos.toShortString());
                return;
            }

            // 逐个候选试：借面那个邻居自己响应右键时原版会 CONSUME 掉这次点击
            //（门 / 活板门 / 箱子 / 按钮 / 拉杆…），那就换下一个候选。
            // 最后一个候选恒为「点空气自己」，它不经过任何邻居，所以必然不会被吃掉。
            //
            // ⚠️ 候选列表是发包<b>前</b>算出来的，而每次 useItemOn 都可能改变世界
            //（比如第一个候选其实成功了、但落到了别的格）。所以每次尝试后都要
            // 重新看一次 P 的真实状态，不能只信「预算里还剩几个候选」。
            boolean placedOk = false;

            for (int i = 0; i < hits.size(); ++i)
            {
                BlockHitResult hit = hits.get(i);

                // 发包前自检：服务端 handleUseItemOn 会拒掉 |hitVec - center(hitPos)| >= 1.0000001 的包。
                // 本类所有候选的偏差都是 0.5，这里是防御将来有人手写 hit。
                if (PlacementPackets.isHitVecAcceptable(hit) == false)
                {
                    XtweakLog.warn(FEATURE, "补砖", "候选取舍：hitVec 不合法，跳过（{}）",
                            PlacementPackets.describe(level, hit));
                    continue;
                }

                // 每次发包前重查：上一个候选若已把 P 填上（哪怕是别的半砖），就不该再发。
                BlockState before = level.getBlockState(pos);

                if (before.getBlock() instanceof SlabBlock)
                {
                    break;
                }

                // P 已经不是可替换方块了（被别的方块占住）⇒ 所有候选都会落到别处，立即收手。
                if (before.canBeReplaced() == false)
                {
                    break;
                }

                PlacementPackets.useItemOnOwned(FEATURE_ID, gameMode, player, InteractionHand.MAIN_HAND, hit);

                // 落地自检：原版 useItemOn 会在客户端本地就把方块放下去
                // （javap：startPrediction → ItemStack.useOn → BlockItem.place → Level.setBlock(pos, state, 11)），
                // 所以这一刻就能看出这次右键到底有没有变成一次放置。
                BlockState after = level.getBlockState(pos);

                if (after.getBlock() instanceof SlabBlock && after.getValue(SlabBlock.TYPE) == wantedHalf)
                {
                    placedOk = true;

                    XtweakLog.debug(FEATURE, "补砖",
                            "已对 {} 补回 {}（物品 {}，{}，第 {} 个候选）",
                            pos.toShortString(), wantedHalf, item,
                            PlacementPackets.describe(level, hit), i + 1);

                    break;
                }

                XtweakLog.debug(FEATURE, "补砖",
                        "第 {} 个候选没成（{}，现在是 {}），换下一个",
                        i + 1, PlacementPackets.describe(level, hit), after.getBlock());
            }

            if (placedOk == false)
            {
                BlockState after = level.getBlockState(pos);

                XtweakLog.once(ONCE_EATEN, FEATURE, "补砖",
                        "所有候选右键都发出去了，但 {} 仍没有出现想要的半砖（现在是 {}）："
                                + "多半是目标格已被别的方块占住 / 服务端拒绝了这次放置，本次补砖放弃",
                        pos.toShortString(), after.getBlock());
            }
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn(FEATURE, "补砖",
                    "useItemOn 抛异常（服务端可能拒绝了这次右键），本次补砖放弃: {}", e.toString());
        }
        finally
        {
            phase = Phase.SETTLE;

            // 收尾一定执行：不管上面走哪条路，都把选中槽换回原来的工具
            if (PersonalConfig.PreciseSlabBreaking.RESTORE_TOOL.getBooleanValue())
            {
                FarmHotbarSupply.release(player, gameMode);
            }
            else if (FarmHotbarSupply.hasOpenLedger())
            {
                // 用户明确要求「不切回」：这里不能调 release（那会切回去）。
                // 但要让下一次 acquire 不被旧账干扰 —— Inventory 自己的
                // 补偿校验（endTick）也会在常见实现开着时把这笔账收掉，
                // 那种情况下选中槽会被切回，与本子设置的意图相反，属于已知交互，写在报告里。
                XtweakLog.debug(FEATURE, "收尾",
                        "子设置「完成后切回原工具」为关：保留补砖用的台阶在手上，不换回原工具");
            }

            discard(null);
        }
    }

    /**
     * 挑出<b>所有</b>能用的右键形状（按 {@link #candidates} 的优先级顺序），用原版自己的
     * {@link BlockPlaceContext} 逐个预演。
     *
     * <p>预演三问：① 原版算出来的 {@code clickedPos} 是不是就是目标位置 P
     * （否则砖会放到别人身上，例如点到一块<b>同类单半砖</b>时原版会把它合成双半砖）；
     * ② {@code canPlace()} 是否成立；③ {@code getStateForPlacement} 出来的
     * {@code SlabType} 是不是想要的那一半。<b>三问全过才留下</b>。</p>
     *
     * <p><b>为什么返回整个列表、而不是像老版本那样只返回第一个</b>（2026-10-20）：
     * 预演只能证明「落点算对了、方块自己的规则允许」，<b>不能证明</b>
     * 「借面的那个邻居不会把这次右键吃掉」—— 那取决于邻居的
     * {@code useItemOn}（门 / 活板门 / 箱子 / 按钮 / 拉杆都可能 CONSUME）。
     * 老版本遇到被吃掉就直接放弃（{@link #ONCE_EATEN} 那条日志）；
     * 现在改为<b>继续试下一个候选</b>，而列表最后一个恒为「点空气自己」，
     * 它不经过任何邻居，所以整条链最后一定有一个「不会被吃掉」的选择。</p>
     *
     * @return 通过预演的候选（可能为空 = 真正无解）；顺序即尝试顺序
     */
    private static List<BlockHitResult> chooseHits(ClientLevel level, LocalPlayer player, ItemStack stack,
            BlockPos pos, SlabType want)
    {
        List<BlockHitResult> ok = new ArrayList<>(4);

        if (!(stack.getItem() instanceof BlockItem blockItem))
        {
            return ok;
        }

        Block block = blockItem.getBlock();

        for (BlockHitResult candidate : candidates(level, player, pos, want))
        {
            BlockPlaceContext context =
                    new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, candidate);

            if (context.getClickedPos().equals(pos) == false || context.canPlace() == false)
            {
                continue;
            }

            BlockState placed = block.getStateForPlacement(context);

            if (placed == null
                    || (placed.getBlock() instanceof SlabBlock) == false
                    || placed.getValue(SlabBlock.TYPE) != want)
            {
                continue;
            }

            ok.add(candidate);
        }

        return ok;
    }

    /**
     * 候选右键形状。
     *
     * <p><b>顺序 = 从「最像正常玩家操作」到「最兜底」</b>：</p>
     *
     * <ol>
     *   <li>上下邻居顶/底面（{@link PlacementPackets#borrowFace}）—— 最稳，
     *       {@code face} 直接就决定 {@code SlabType}，不依赖命中点分数；</li>
     *   <li>同层水平邻居的侧面（同样 borrow，按借面优先级排三档）—— 依赖命中点 y 分数；</li>
     *   <li><b>点 P 自己的空气</b>（{@link PlacementPackets#atEmpty}）——
     *       <b>2026-10-20 新增</b>，不需要任何邻居，负责平地 / 悬空双半砖。
     *       放在最后是因为它「最不像正常操作」（点了空气），
     *       但只要前面有任何一个能成，就轮不到它。</li>
     * </ol>
     *
     * <p>三类候选都会被 {@link #chooseHits} 用原版 {@code BlockPlaceContext} 逐个预演，
     * 只有「落点 == P、canPlace、SlabType == want」三者全过的才会被采用，
     * 所以多一个候选<b>不会</b>让放错格的风险变大。</p>
     */
    private static List<BlockHitResult> candidates(ClientLevel level, LocalPlayer player, BlockPos pos, SlabType want)
    {
        List<BlockHitResult> out = new ArrayList<>(8);

        if (want == SlabType.BOTTOM)
        {
            // face == UP ⇒ getStateForPlacement 无条件返回 BOTTOM
            addVerticalCandidate(out, level, pos, Direction.UP);
            // 侧面：命中点落在 y 分数 0.25（≤ 0.5）⇒ BOTTOM
            addSideCandidates(out, level, pos, 0.25D);
            // 兜底：点 P 自己的空气，face == UP ⇒ BOTTOM
            addAirCandidate(out, level, player, pos, Direction.UP);
        }
        else
        {
            // face == DOWN ⇒ getStateForPlacement 无条件返回 TOP
            addVerticalCandidate(out, level, pos, Direction.DOWN);
            // 侧面：命中点落在 y 分数 0.75（> 0.5）⇒ TOP
            addSideCandidates(out, level, pos, 0.75D);
            // 兜底：点 P 自己的空气，face == DOWN ⇒ TOP
            addAirCandidate(out, level, player, pos, Direction.DOWN);
        }

        return out;
    }

    /**
     * 加一个「<b>点 P 自己的空气</b>」的候选（2026-10-20 新增，平地 / 悬空的关键）。
     *
     * <p>成立条件只有两条，任一不满足就不加（而不是加了让它失败）：</p>
     *
     * <ol>
     *   <li>P 现在确实是<b>可替换</b>方块（空气 / 水 / 草…）。
     *       否则 {@code replaceClicked = false}，落点会变成 {@code P.relative(face)}，
     *       砖就放到隔壁去了。调用方在 {@link #onClientTick} 里已经筛过一次
     *       {@code canBeReplaced()}，这里再查一遍是防御「同一 tick 内世界变了」。</li>
     *   <li>P 在玩家的<b>交互距离</b>内。这一条以前由「必须有邻居」间接保证
     *       （邻居存在 ⇒ 够得到），现在没有邻居了，必须显式判，
     *       否则会发出一个服务端必然丢弃的包（{@code isWithinBlockInteractionRange} 不过 ⇒ return）。</li>
     * </ol>
     *
     * <p><b>为什么够得到还要判</b>：{@code useItemOn} 的客户端预测是<b>本地</b>执行的，
     * 距离不够时客户端照样会把方块放下去（{@code Level.setBlock}），
     * 但服务端会丢掉这个包 → 客户端看到一个「凭空出现又凭空消失」的方块。
     * 这正是用户抱怨过的「作物凭空弹回来」的同源现象，所以必须在发包前用
     * <b>服务端同一个谓词</b>筛掉。</p>
     */
    private static void addAirCandidate(List<BlockHitResult> out, ClientLevel level, LocalPlayer player,
            BlockPos pos, Direction face)
    {
        if (isAirPlaceable(level, player, pos) == false)
        {
            return;
        }

        out.add(PlacementPackets.atEmpty(pos, face));
    }

    /**
     * 这一格现在能不能用「点空气自己」的方式放（{@link #addAirCandidate} 的判据，也被重试路径复用）。
     *
     * @return true = 可替换 + 在交互距离内（服务端会接受）
     */
    private static boolean isAirPlaceable(ClientLevel level, LocalPlayer player, BlockPos pos)
    {
        if (level == null || player == null || pos == null)
        {
            return false;
        }

        if (level.getBlockState(pos).canBeReplaced() == false)
        {
            return false;
        }

        // 与 ServerGamePacketListenerImpl.handleUseItemOn 里那条
        // player.isWithinBlockInteractionRange(hitPos, 1.0D) 用同一个谓词、同一个 padding，
        // 所以这里判过 ⇒ 服务端一定不会因为距离丢弃。
        return player.isWithinBlockInteractionRange(pos, 1.0D);
    }

    /**
     * 点 P 的上下邻居朝 P 的那一面。
     *
     * <p>命中点取该面的正中心：{@code dir == UP} 时邻居是 {@code P.below()}，命中的是它的顶面，
     * y 就是 {@code P.y}；{@code dir == DOWN} 时邻居是 {@code P.above()}，命中的是它的底面，
     * y 是 {@code P.y + 1}。两种情况下命中点到邻居方块中心的距离都只有 1 格的一半，
     * 稳稳落在服务端 {@code |hit - centerOf(hitPos)| < 1.0000001} 的检查里。</p>
     */
    private static void addVerticalCandidate(List<BlockHitResult> out, ClientLevel level, BlockPos pos,
            Direction dir)
    {
        BlockPos neighbour = pos.relative(dir.getOpposite());

        if (isUsableNeighbour(level, neighbour) == false)
        {
            // 邻居是空气/水这类可替换方块：原版会把 clickedPos 算成邻居自己，砖会放错格子
            return;
        }

        double y = dir == Direction.UP ? pos.getY() : pos.getY() + 1.0D;

        out.add(new BlockHitResult(new Vec3(pos.getX() + 0.5D, y, pos.getZ() + 0.5D), dir, neighbour, false));
    }

    /**
     * 点同层四个水平邻居里、朝 P 的那一面。
     *
     * <p>命中点取「共享面」的中心再按 {@code fracY} 抬高 / 压低：
     * 邻居在 {@code P.relative(d.getOpposite())} 时，它朝 P 的面就是 {@code d} 面，
     * 该面中心的 x/z 是 {@code P 的中心 - d 的一半格}，y 分数由调用方给定。</p>
     *
     * <p>顺序按「右键被邻居吃掉的概率」从小到大排三档
     * （见 {@link #rankOfNeighbour}）：和原来那个双半砖同方块 &gt; 其它台阶 &gt; 其余。
     * 台阶几乎一定不覆写 {@code useItemOn}，所以「一排双半砖」这种主场景永远先命中第一档。</p>
     */
    private static void addSideCandidates(List<BlockHitResult> out, ClientLevel level, BlockPos pos,
            double fracY)
    {
        for (int rank = 0; rank <= 2; ++rank)
        {
            for (Direction dir : HORIZONTAL)
            {
                BlockPos neighbour = pos.relative(dir.getOpposite());

                if (isUsableNeighbour(level, neighbour) == false)
                {
                    continue;
                }

                if (rankOfNeighbour(level.getBlockState(neighbour)) != rank)
                {
                    continue;
                }

                double x = pos.getX() + 0.5D - dir.getStepX() * 0.5D;
                double z = pos.getZ() + 0.5D - dir.getStepZ() * 0.5D;

                out.add(new BlockHitResult(new Vec3(x, pos.getY() + fracY, z), dir, neighbour, false));
            }
        }
    }

    /**
     * 这个邻居能不能当「借面」用。
     *
     * <p>两条排除：</p>
     * <ol>
     *   <li><b>可替换方块</b>（空气 / 水 / 草 …）—— 原版会把 {@code clickedPos} 算成邻居自己，
     *       半砖会放到邻居身上而不是 P。</li>
     *   <li><b>成熟作物</b> —— {@code clientHarvest}（{@link HarvestAutoSeed#tryHarvest}）
     *       在 {@code useItemOn} 的 HEAD 会把「右键成熟作物」整件事接管掉（拆掉并补种），
     *       我们的补砖右键会被它吃掉。直接借用工程里现成的
     *       {@link HarvestAutoSeed#isMature} 判定排除这一档，不自己另写一套作物名单。</li>
     * </ol>
     */
    private static boolean isUsableNeighbour(ClientLevel level, BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);

        return state.canBeReplaced() == false && HarvestAutoSeed.isMature(state) == false;
    }

    /** 邻居的「借面优先级」：0 = 与原来那个双半砖同一个方块，1 = 其它台阶，2 = 其余方块。 */
    private static int rankOfNeighbour(BlockState state)
    {
        Block block = state.getBlock();

        if (block == originalBlock)
        {
            return 0;
        }

        return block instanceof SlabBlock ? 1 : 2;
    }

    // ==================================================================
    // 四、tick 回调注册 / 清理
    // ==================================================================

    /**
     * 注册 malilib 的客户端 tick 回调（幂等）。
     *
     * <p>懒注册：第一次真正记录破坏意图时挂上。理由 —— 本功能默认关闭，
     * 没打开就一个回调都不挂，启动期也不碰 {@code TickHandler}
     * （{@code XTweakConfigHandler} 构造期刻意不提前初始化配置类，这里跟着这条纪律走）。</p>
     *
     * <p>注册失败只降级（本功能不工作），绝不影响游戏：与
     * {@link ink.xiuming.xtweak.options.ConfigLiveUpdate#install()} 同一套处理。</p>
     */
    private static void ensureTickHandler()
    {
        if (tickHandlerInstalled)
        {
            return;
        }

        try
        {
            TickHandler.getInstance().registerClientTickHandler(PreciseSlabBreaking::onClientTick);
 tickHandlerInstalled = true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(FEATURE, "注册 tick",
                    "注册客户端 tick 回调失败，本功能不会生效: {}", throwable.toString());
        }
    }

    /**
     * 清掉记账。
     *
     * <p>只清字段，<b>不</b>做任何右键、<b>不</b>切槽位 —— 切槽位由
     * {@link #attemptPlace} 的 {@code finally} 负责，避免「还没换出去就先换回来」这种空动作。</p>
     *
     * @param reason 非 null 时记一条 DEBUG 说明为什么放弃
     */
    private static void discard(String reason)
    {
        if (reason != null && targetPos != null)
        {
            XtweakLog.debug(FEATURE, "清理状态", "放弃本次补砖（{}），位置 {}", reason, targetPos.toShortString());
        }

        targetPos = null;
        wantedHalf = null;
        restoreItem = null;
        originalBlock = null;
        recordedLevel = null;
        recordedDimension = null;
        breakSelectedSlot = -1;
        waitedTicks = 0;
        phase = Phase.IDLE;
    }

    // ==================================================================
    // 五、只读自证（给日志 / 报告 / 后续排查用）
    // ==================================================================

    /** 当前是否有待办的补砖。 */
    public static boolean isPending()
    {
        return phase != Phase.IDLE && targetPos != null;
    }

    /** 当前阶段名（诊断用）。 */
    public static String phaseName()
    {
        return phase.name();
    }

    /** 待办位置（没有待办时返回 null）。 */
    public static BlockPos pendingPos()
    {
        return targetPos;
    }

    /** 要补的那一半（没有待办时返回 null）。 */
    public static SlabType pendingHalf()
    {
        return wantedHalf;
    }

    /** 已经等了多少刻（没有待办时为 0）。 */
    public static int waitedTicks()
    {
        return waitedTicks;
    }
}
