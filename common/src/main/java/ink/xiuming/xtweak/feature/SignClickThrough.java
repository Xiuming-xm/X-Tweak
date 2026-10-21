package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * <b>穿牌开箱</b>（2026-10-17 新增）—— 右键点到告示牌时，跳过它继续向后射线，
 * 把后面真正可交互的方块（箱子等）当作这次右键的目标。
 *
 * <h2>1. 落点：{@code MultiPlayerGameMode.useItemOn} 的 {@code BlockHitResult} 参数</h2>
 *
 * <p>javap 实测 1.21.11 的右键调用链：</p>
 *
 * <pre>
 * Minecraft.startUseItem()
 *   遍历 InteractionHand.values()
 *     把同一个 this.hitResult 交给 MultiPlayerGameMode.useItemOn(LocalPlayer, InteractionHand, BlockHitResult)
 *       → startPrediction(level, predict → performUseItemOn(player, hand, hitResult))
 *         → BlockState.useItemOn(...) / ItemStack.useOn(...)
 *         → ServerboundUseItemOnPacket（带的就是这个 BlockHitResult 的 pos / face / location）
 * </pre>
 *
 * <p>所以只要在 {@code useItemOn} 的 <b>参数</b>上换一次 {@link BlockHitResult}，后面整条原版链路
 * （客户端预测、发包、服务端 {@code handleUseItemOn}）都会作用在「真正的目标」上，
 * 不需要自己发包，也不需要伪造 {@code Minecraft.hitResult} 字段。
 * 注入点只有一处，复用已有的 {@code MultiPlayerGameModeMixin}：
 * {@code useItemOn} 的 {@code @ModifyVariable(at = HEAD, argsOnly = true)} —— 换命中结果。
 * <b>不新增 mixin</b>。</p>
 *
 * <h2>2. 穿透规则（只放告示牌类）</h2>
 *
 * <ul>
 *   <li>**可穿透方块**：原版标签 {@code BlockTags.ALL_SIGNS}（所有站立 / 墙上的告示牌与
 *       悬挂告示牌）。压力板 / 按钮不在默认列表里 —— 它们本身就是可交互的，
 *       穿透它们只会让人踩到就误触，收益为负；</li>
 *   <li>**目标必须是「真正可交互」的方块**：{@code state.getMenuProvider(level, pos) != null}
 *       （箱子 / 桶 / 熔炉 / 漏斗 / 工作台 / 附魔台 / 铁砧 / 信标 / 切石机 / 织布机 …），
 *       或者按钮 / 门 / 活板门 / 栅栏门 / 床 / 蜡烛类标签，或者拉杆 / 音符盒 / 唱片机 / 钟。
 *       后面是墙 / 空气 / 石头时<b>保持原版</b> —— 否则「拿着方块右键告示牌」会变成
 *       对着后面的墙放方块，那是误触而不是开箱；</li>
 *   <li>**距离**：向后最多追 {@link #FIXED_MAX_DISTANCE} 格（告示牌基本都贴在容器上，2 格足够，
 *       不再做成配置项）；目标还必须满足 {@code player.isWithinBlockInteractionRange(pos, 1.0)}
 *       （与服务端 {@code handleUseItemOn} 同口径），避免被服务端丢弃甚至判定为超距；</li>
 * </ul>
 *
 * <h2>2.5 生效范围（2026-10-20 新增）</h2>
 *
 * <p>{@code signClickThroughScope} 三档：<b>空手</b>（只有主手为空时穿透）、
 * <b>持有物品</b>（只有主手拿着物品时穿透）、<b>均有</b>（默认，两种情况都穿透）。</p>
 *
 * <h2>3. 想编辑告示牌时：按住「临时禁用」热键</h2>
 *
 * <p>本功能对任何右键生效。因为「告示牌后面就是箱子」时右键已经无法编辑告示牌，
 * 所以提供一个<b>可绑定</b>的热键 {@code signClickThroughBypassHotkey}：
 * <b>按住它</b>时本次右键完全按原版处理（可以正常编辑告示牌），松开即恢复穿透。
 * 按键在 malilib 配置界面的「穿牌开箱」分组里自行绑定。</p>
 *
 * <p>不再有「只在潜行时穿透」的配置：潜行 + 手持物品打不开容器是<b>原版行为</b>，
 * 本功能不拦它（2026-10-20 用户确认）。</p>
 *
 * <h2>4. 与原版的关系</h2>
 *
 * <p>不伪造任何原版状态，只换「这一次右键作用于哪个方块」；发包仍然是原版
 * {@code ServerboundUseItemOnPacket}，服务端看到的就是一次普通右键，<b>纯客户端</b>。</p>
 *
 * <p>总开关关闭 / 按住禁用热键 / 不是告示牌 / 后面没有可交互方块 ⇒
 * {@link #modifyHit} 原样返回同一个 {@link BlockHitResult} 实例，行为与原版等价。</p>
 */
public final class SignClickThrough
{
    /** 功能标识（日志 / 故障隔离用）—— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "signClickThrough";

    /** 日志标签。 */
    private static final String LOG_TAG = "穿牌开箱";

    /** 每次继续射线的推进量（格）：用来把起点挪出当前告示牌的碰撞盒。 */
    private static final double STEP_EPSILON = 0.03D;

    /** 最多跳几次告示牌（防御性上限，正常 1~2 次就够）。 */
    private static final int MAX_SKIP_STEPS = 8;

    /**
     * 向后最多追几格（固定值，不再做成配置项）。
     *
     * <p>告示牌基本都贴在箱子/桶上，射线从告示牌表面出发 2 格足够覆盖；原来暴露成
     * 「最多向后穿透几格」配置没有实际意义，2026-10-20 按用户要求删除。</p>
     */
    private static final double FIXED_MAX_DISTANCE = 2.0D;

    private SignClickThrough()
    {
    }

    /**
     * 替换 {@code useItemOn} 收到的命中结果（由 {@code MultiPlayerGameModeMixin} 的
     * {@code @ModifyVariable} 调用）。
     *
     * @param player    本地玩家（{@code Minecraft.player}，可能为 null）
     * @param hitResult 原版这次右键的命中结果
     * @return 要真正作用的目标；不需要穿透时<b>原样返回同一个实例</b>
     */
    public static BlockHitResult modifyHit(LocalPlayer player, BlockHitResult hitResult)
    {
        // 本模组自己发起的右键（例如活塞强制破坏要放活塞）：凭证放行，不改写命中结果。
        // 放在功能开关判断之前 —— 开关是否打开都不该改写自家动作的目标；否则活塞可能被
        // 换到「告示牌后面的方块」上去，放置位置和发包里的位置就全错了。
        if (SelfActionGuard.isOwned())
        {
            return hitResult;
        }

        if (XTweakConfigs.Features.CLICK_THROUGH_BLOCKS.getBooleanValue() == false)
        {
            return hitResult;
        }

        if (hitResult == null || hitResult.getType() != HitResult.Type.BLOCK)
        {
            return hitResult;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.screen != null || player == null || player != minecraft.player)
        {
            return hitResult;
        }

        // 按住「临时禁用穿牌开箱」热键 ⇒ 本次右键完全按原版处理（告示牌可编辑）。
        if (PersonalConfig.SignClickThrough.BYPASS_HOTKEY.getKeybind().isKeybindHeld())
        {
            return hitResult;
        }

        // 生效范围：空手 / 持有物品 / 均有（默认均有）。
        if (handScopeAllows(player) == false)
        {
            return hitResult;
        }

        ClientLevel level = minecraft.level;

        if (level == null)
        {
            return hitResult;
        }

        BlockPos signPos = hitResult.getBlockPos();
        BlockState signState = level.getBlockState(signPos);

        if (isPassThrough(signState) == false)
        {
            return hitResult;
        }

        BlockHitResult behind = findBehind(player, level, hitResult);

        if (behind == null)
        {
            return hitResult;
        }

        BlockPos behindPos = behind.getBlockPos();

        if (behindPos.equals(signPos))
        {
            return hitResult;
        }

        BlockState behindState = level.getBlockState(behindPos);

        if (isPassThrough(behindState) || isInteractable(level, behindPos, behindState) == false)
        {
            return hitResult;
        }

        // 与服务端 handleUseItemOn 同口径的距离校验：超距的包服务端会直接丢掉。
        if (player.isWithinBlockInteractionRange(behindPos, 1.0D) == false)
        {
            XtweakLog.once("signClickThrough.tooFar." + signPos.asLong() + "." + behindPos.asLong(),
                    LOG_TAG, "距离校验", "告示牌 {} 后面命中了 {}，但它超出交互距离，保持原版",
                    signPos.toShortString(), behindPos.toShortString());

            return hitResult;
        }

        XtweakLog.once("signClickThrough.pass." + signPos.asLong() + "." + behindPos.asLong(),
                LOG_TAG, "穿透", "右键 {}（告示牌）改为作用在它后面的 {}（{}）",
                signPos.toShortString(), behindPos.toShortString(),
                behindState.getBlock().toString());

        return refineHit(player, level, behind);
    }

    /**
     * 当前「生效范围」设置是否允许这一次右键穿透（2026-10-20 新增）。
     *
     * <p>空手 = 主手为空；持有物品 = 主手拿着物品；均有 = 不限制。</p>
     */
    private static boolean handScopeAllows(LocalPlayer player)
    {
        ConfigEnums.SignClickThroughScope scope =
                (ConfigEnums.SignClickThroughScope) PersonalConfig.SignClickThrough.SCOPE.getOptionListValue();

        return switch (scope)
        {
            case EMPTY_HAND -> player.getMainHandItem().isEmpty();
            case HOLDING_ITEM -> player.getMainHandItem().isEmpty() == false;
            case BOTH -> true;
        };
    }

    /**
     * 把「继续射线得到的命中」修成从玩家眼睛看过去的<b>真正入射面</b>。
     *
     * <p>为什么需要这一步：告示牌紧贴在箱子正面时，继续射线的起点已经在箱子的碰撞盒里，
     * {@code Level.clip} 会返回箱子的<b>背面</b>命中。容器（箱子 / 熔炉 / 工作台……）打开菜单
     * 时根本不看命中面，所以不影响；但床 / 讲台这类用 {@code hitResult.getDirection()} 判断
     * 交互的方块会表现不自然。用目标方块自己的碰撞形状 + 「眼睛 → 目标」这条线重新 clip 一次，
     * 就能拿到真正的入射点与入射面；形状为空（纯空气方块）时退回原命中。</p>
     */
    private static BlockHitResult refineHit(LocalPlayer player, ClientLevel level, BlockHitResult behind)
    {
        BlockState state = level.getBlockState(behind.getBlockPos());

        if (state.isAir())
        {
            return behind;
        }

        VoxelShape shape = state.getCollisionShape(level, behind.getBlockPos());

        if (shape.isEmpty())
        {
            return behind;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 end = eye.add(look.scale(player.blockInteractionRange() + 1.0D));
        BlockHitResult precise = shape.clip(eye, end, behind.getBlockPos());

        return precise == null ? behind : precise;
    }

    /**
     * 从告示牌表面沿视线继续射线，跳过所有可穿透方块，返回第一个「非穿透」的方块命中。
     *
     * @return 后面的第一个方块命中；射线一路走空则返回 {@code null}
     */
    private static BlockHitResult findBehind(LocalPlayer player, ClientLevel level, BlockHitResult signHit)
    {
        Vec3 look = player.getViewVector(1.0F).normalize();
        double budget = FIXED_MAX_DISTANCE;
        double travelled = 0.0D;
        Vec3 cursor = signHit.getLocation().add(look.scale(STEP_EPSILON));

        // 如果起点已经在告示牌盒子里，第一次 clip 会返回它的「背面」命中点；
        // 继续往前挪一点点再射，最多跳 MAX_SKIP_STEPS 次（防止浮点误差原地打转）。
        for (int step = 0; step < MAX_SKIP_STEPS && travelled < budget; ++step)
        {
            double remaining = budget - travelled;
            Vec3 end = cursor.add(look.scale(remaining));
            BlockHitResult probe = level.clip(
                    new ClipContext(cursor, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

            if (probe.getType() != HitResult.Type.BLOCK)
            {
                return null;
            }

            BlockState state = level.getBlockState(probe.getBlockPos());

            if (isPassThrough(state) == false)
            {
                return probe;
            }

            double advanced = cursor.distanceTo(probe.getLocation()) + STEP_EPSILON;
            travelled += advanced;
            cursor = probe.getLocation().add(look.scale(STEP_EPSILON));
        }

        return null;
    }

    /** 可穿透方块：默认只放原版所有告示牌 / 悬挂告示牌。 */
    private static boolean isPassThrough(BlockState state)
    {
        return state.is(BlockTags.ALL_SIGNS);
    }

    /**
     * 后面这个方块值不值得把右键交给它。
     *
     * <p>「有界面 / 有菜单」的方块用原版自己的 {@code getMenuProvider} 判定（箱子、桶、
     * 熔炉、漏斗、工作台、附魔台、铁砧、信标、切石机、织布机、制图台、锻造台、末影箱、
     * 潜影盒、酿造台、发射器、投掷器、堆肥桶、讲台……都在这一条里）；没有界面的常见交互方块
     * 用原版方块标签 + 几个明确的类补齐。</p>
     */
    private static boolean isInteractable(ClientLevel level, BlockPos pos, BlockState state)
    {
        if (state.getMenuProvider(level, pos) != null)
        {
            return true;
        }

        if (state.is(BlockTags.BUTTONS) || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.BEDS)
                || state.is(BlockTags.CANDLES) || state.is(BlockTags.CANDLE_CAKES))
        {
            return true;
        }

        return state.getBlock() instanceof LeverBlock
                || state.getBlock() instanceof NoteBlock
                || state.getBlock() instanceof JukeboxBlock
                || state.getBlock() instanceof BellBlock;
    }
}
