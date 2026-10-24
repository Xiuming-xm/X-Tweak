package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.FishingHookAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * <b>客户端 tick 状态机（需求 #16）的客户端 tick 状态机</b> —— 农夫 / 除草 / 喂食（自动繁殖）/ 剪毛 / 钓鱼
 * 五类模式。
 *
 * <h2>一、纯客户端的可行性校准（1.21.11）</h2>
 *
 * <p>2026-10-16 对一份 1.21.11 客户端构建包做 {@code javap} 核对。
 * 它是<b>纯客户端</b>的：{@code 元数据} 里只声明了 {@code client} 与 {@code modmenu}
 * 两个入口点、{@code "environment": "*"}、{@code "mixins": []}，jar 里<b>没有任何 mixin 配置与
 * 服务端包</b>，全部动作都走原版客户端 API
 * （{@code ClientPlayerInteractionManager.attackBlock / interactBlock / interactEntity / interactItem}）
 * —— 所以「纯客户端能做到这一点」本身已被证明。</p>
 *
 * <h2>二、逐条对照（ → 本工程）</h2>
 *
 *
 * <h2>三、触发与判定细节（逐模式）</h2>
 *
 * <ul>
 *
 *
 *   <li><b>除草清单 / 除花</b>：见 {@code FarmFeedTables.WEED_BLOCKS}（30 项）与
 *       {@link #weedRound}；「除花」是极性相反的同一个开关。</li>
 *   
 *   <li><b>喂食 / 剪毛已彻底分开</b>：{@link #feedRound} 只喂食（手上是不是剪刀都不管），
 *       {@link #shearRound} 只剪毛（拿着剪刀才动作，没剪刀时按本组自己的「自动切出剪刀」 +
 *       通用总开关「从背包中取出物品」把它取出来）。两者各自有一级开关，同一 tick 的先后见 {@link #runRound}。</li>
 *   <li><b>钓鱼咬钩</b>：<b>两档可选</b>（{@code farmAutoFishingDetectionMode}）。
 *       默认 <b>实体检测</b>：直接读浮标本体同步下来的咬钩状态（{@code FishingHook.biting}，
 *       由 {@code DATA_BITING} 驱动，见 {@link #isFishBitingByEntity} 与
 *       {@code mixin/FishingHookAccessor}）——
 *       服务端宣布咬钩的那一刻就为真，并持续 20~40 刻，所以更快更准；
 *       兼容档 <b>位置下沉检测</b>：浮标落水 30 刻后锁基线 Y，
 *       然后「水平位移 &lt; 0.01 且相对基线下沉 &gt; 0.06」就是咬钩
 *       （见 {@link #isFishBitingByMotion}，阈值与等价）。
 *       实体检测读不到状态时自动按位置下沉检测处理，并只提示一次。</li>
 * </ul>
 *
 * <h2>四、破坏 / 放置的间隔与每刻数量</h2>
 *
 * <p>只有一个旋钮：{@code ticksPerAction}（{@code counter++ >= interval} 才跑一刻，
 * 而每一刻里<b>每个模式只做一件事</b>）。本工程：</p>
 * <ol>
 *   <li>{@link #ROUND_COUNTERS} / {@code farmAutoFarmer/Weed/Feed/Shear/FishingTicksPerAction}
 *       —— 与它等价（五个功能各一份）；</li>
 *   <li>{@code farmAutoFarmer/Weed/Feed/Shear/FishingActionsPerTick} —— 在「一刻」之上再给每个功能
 *       一个动作预算，按同类逻辑的 {@code breakBlocksPerTick} /
 *       {@code placeBlocksPerTick}；<b>默认 1</b>，也就是与行为相同。</li>
 * </ol>
 *
 * <p>两者都不做「一 tick 内换槽 → 动作 → 换回 → 再换槽 → 再动作」的循环：
 * 换槽的记账在一刻内是单笔的（{@link FarmHotbarSupply} 只有一份账），
 * 所以每个模式一刻最多对<b>同一种</b>物品换一次槽，动作可以连做
 * （与「每模式每刻只做一件事」相比，多出来的只是「预算 &gt; 1」这一个可选加速）。</p>
 *
 * <h2>五、换槽 / 记账 / 中断（比更稳的地方）</h2>
 *
 * <p>的做法：换槽是<b>同步</b>的（{@code Inventory.setSelectedSlot} 当刻生效、
 * 不还原），补货是<b>异步</b>的（{@code client.execute(() -> ...)} 丢到任务队列尾部）。</p>
 *
 * <p>本工程沿用自己那套（{@link HarvestAutoSeed} 的修复经验），因为它更耐中断：</p>
 * <pre>
 * beginTick()            // 清认领标记
 * try   { 一刻动作 }      // 可能换槽
 * finally { endTick() }  // 补偿校验：没人认领的记账立刻换回
 * </pre>
 * <ol>
 *   <li><b>收尾一定执行</b>：动作包在 {@code try/finally} 里，失败 / 抛异常都收尾；</li>
 *   <li><b>记账只在真正收尾时清除</b>，绝不「因为新的一刻开始了」就重置；</li>
 *   <li><b>每 tick 补偿校验</b>：没人认领的记账在 tick 末尾补做换回；</li>
 *   <li><b>已经拿在手上就一个槽都不动</b>。</li>
 * </ol>
 * <p>另外的 {@code onDisable()} 会在关闭 / 断线时清掉钓鱼状态，本工程用
 * {@link #resetRuntimeState()} 做同一件事。</p>
 *
 * <h2>六、为什么每次都先做「服务端交互距离」判定</h2>
 *
 * <p>javap 实测 1.21.11 服务端的三个入口都会<b>先用玩家自己的交互距离判定拒绝越界动作</b>：</p>
 * <pre>
 * ServerPlayerGameMode.handleBlockBreakAction       偏移 0-9  ： player.isWithinBlockInteractionRange(pos, 1.0D)
 * ServerGamePacketListenerImpl.handleUseItemOn      偏移 84-91： player.isWithinBlockInteractionRange(pos, 1.0D)
 * ServerGamePacketListenerImpl.handleInteract       偏移 27-35： player.isWithinEntityInteractionRange(e, 3.0D)
 * </pre>
 * <p>而 {@code Player.isWithinBlockInteractionRange} 的语义是
 * {@code AABB(pos).distanceToSqr(eyePosition) < (blockInteractionRange()+padding)^2}
 * （javap：{@code blockInteractionRange()} 读 {@code Attributes.BLOCK_INTERACTION_RANGE}，
 * 默认 4.5 ⇒ 实际 5.5 格；{@code entityInteractionRange()} 默认 3.0 ⇒ 实际 6.0 格）。</p>
 *
 * <p>所以「范围 6」的最外一圈已经贴着服务端上限，再远一点的动作会被服务端直接丢掉，
 * 而客户端已经按预测把方块改成了「收掉了」的样子 ⇒ <b>表现就是作物凭空弹回来</b>。
 * 本工程把<b>服务端用的同一个谓词</b>搬到客户端做前置过滤，动作只要发出去就一定会被接受。
 * 没有这一层（它只管半径，不管服务端收不收），这是本工程比它稳的地方。</p>
 *
 * <h2>七、与「客户端收割」（{@code XTweakConfigs.Features.CLIENT_HARVEST}）的共存</h2>
 *
 * <p><b>2026-10-19 审计修正：这两者目前<b>没有</b>自动互斥，请不要同时开。</b></p>
 *
 * <p>这里原本写着「{@code farmAutoRespectClientHarvest} 默认开，客户端收割一开就跳过收割与补种
 * （{@link #skipOverlappingHarvest()}）」，但全代码搜索证明<b>那个配置项、那个方法都不存在</b>
 * —— 文档描述的是一个从未落地的设计。两者的实际关系是：</p>
 *
 * <ul>
 *   <li>客户端收割负责「玩家自己右键那一格」，自动农夫负责「范围内所有作物」；
 *       同开时同一批成熟作物会被两套逻辑各收割一次；</li>
 *   <li>两者各自维护一套换种子账本（{@code HarvestAutoSeed} 与 {@link FarmHotbarSupply}），
 *       彼此完全看不见，副手格与容器点击通道是共享的。</li>
 * </ul>
 *
 * <p>要做真正的互斥，得先抽出一个「本刻谁占用副手 / 谁占用槽位」的仲裁层 ——
 * 这属于新增功能（例如后续的「大自动化」）应先建的地基，而不是在本类里补一个布尔判断。</p>
 *
 * <h2>八、崩溃面控制</h2>
 *
 * <p>整刻动作包在 {@link FeatureGuard#run} 里（需求 #24：单功能出错标黄禁用、不整体崩）；
 * 单点判定（{@code isFood} / {@code isValidBonemealTarget} / 触及距离）另外各自 try/catch，
 * 避免「一个奇怪的方块 / 实体」把整个功能标记成故障。</p>
 */
public final class FarmAutomationController
{
    /** 功能标识 —— 必须等于总开关配置名（界面标黄 / 日志归因都按它查）。 */
    public static final String FEATURE_ID = "farmAuto";

    /** 服务端 {@code handleBlockBreakAction} / {@code handleUseItemOn} 用的 padding。 */
    private static final double BLOCK_REACH_PADDING = 1.0D;

    /** 服务端 {@code handleInteract} 用的 padding。 */
    private static final double ENTITY_REACH_PADDING = 3.0D;

    /** 五个「范围」的统一上限（用户要求：不再分作弊 / 不作弊档，一律 0~30）。 */
    public static final int RANGE_MAX = 30;

    /** 「每刻数量」配置的允许上限（与 GUI 滑块一致）。 */
    public static final int ACTIONS_PER_TICK_MAX = 20;

    /**
     * 抛竿 / 重抛之间的<b>最小</b>间隔（ tick）—— 本工程独有的兜底。
     *
     * <p>只在「检测到咬钩之后」才等 {@code fishingReCastDelay}；
     * 而本工程还多一条「没有浮标 ⇒ 抛竿」的路径，如果服务端因为别的原因拒了这次 {@code useItem}，
     * 这一路径会<b>每 tick 发一次包</b>。所以这里给两次抛竿之间加一个硬下限
     * （4 刻，与 {@code Minecraft.rightClickDelay} 同量级），用户把「自动钓鱼延迟」填 0 也不会刷包。</p>
     */
    private static final int FISHING_MIN_GAP_TICKS = 4;

    /**  {@code HoeMode} 里那套锄头的清单 —— 收割时运工具判定按它挑。 */
    private static final Set<net.minecraft.world.item.Item> HARVEST_TOOLS = Set.of(
            Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE,
            Items.GOLDEN_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE,
            Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE,
            Items.GOLDEN_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE,
            Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.IRON_SHOVEL,
            Items.GOLDEN_SHOVEL, Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL,
            Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE,
            Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);

    /**
     * 五个功能<b>各自</b>的速度计数器 —— 每个功能各记各的。
     *
     * <p>用户要求「自动农作不是一个功能，他的子功能才应该是正常的功能[且都要有独立的配置]」，
     * 所以「操作间隔」也是每个功能各自一份（配置项分别在
     * {@link PersonalConfig.FarmCropRunner} / {@link PersonalConfig.FarmWeedRunner} /
     * {@link PersonalConfig.FarmFeedRunner} / {@link PersonalConfig.FarmShearRunner} /
     * {@link PersonalConfig.FarmFishingRunner} 的 {@code TICKS_PER_ACTION}）。</p>
     *
     * <p>每个功能每 tick 的步进逻辑：
     * {@code tickCounter++; if (tickCounter >= interval) { run(); counter = 0; }}</p>
     *
     * <p>{@link #MODE_SHEAR} 用了新的下标 4（<b>没有</b>插在中间去改 {@link #MODE_FISHING} 的旧值）——
     * 这几个常量只在本类内当数组下标用，不持久化、不外传，所以「末尾追加」比「按顺序重排」
     * 改动更小、也不会影响任何既有行为。</p>
     */
    private static final int MODE_FARMER = 0;
    private static final int MODE_WEED = 1;
    private static final int MODE_FEED = 2;
    private static final int MODE_FISHING = 3;
    /** 自动剪毛 —— 2026-10-17 从 {@link #MODE_FEED} 里拆出来的第五个一级功能。 */
    private static final int MODE_SHEAR = 4;
    private static final int[] ROUND_COUNTERS = new int[5];

    /**
     * 「换出账本」的归属编号 —— 开账时交给 {@link FarmHotbarSupply#setAcquireOwner(int)} 记录。
     *
     * <p>为什么不用 {@link #MODE_FARMER} 这类 mode 编号：农夫三条子流程共用 {@code MODE_FARMER}，
     * 而它们的物品完全不同（种子 / 可可豆 / 骨粉）。如果只按 mode 区分，
     * 「补种没有种子」时的收账就可能把同一刻里骨粉的账收掉。所以这里给每个
     * <b>会用到「没有目标就立刻收账」的子流程</b>各一个独立编号。</p>
     */
    private static final int LEDGER_OWNER_NONE = 0;
    private static final int LEDGER_OWNER_PLANT = 1;
    private static final int LEDGER_OWNER_COCOA = 2;
    private static final int LEDGER_OWNER_FEED = 3;
    private static final int LEDGER_OWNER_SHEAR = 4;

    /**
     * 催熟两轮（骨粉 / 烈焰粉）<b>各用各的编号</b>。
     *
     * <p>它们是同一刻里先后跑的两轮、材料不同。共用一个编号时，「骨粉轮这一刻没有可催熟的
     * 目标」触发的收账会把「烈焰粉轮上一刻刚换出来的烈焰粉」也收掉，下一刻再换回来 ——
     * 每刻来回倒腾。分开之后各收各的。</p>
     */
    private static final int LEDGER_OWNER_BONEMEAL = 6;
    private static final int LEDGER_OWNER_BLAZE = 7;

    /**
     * 当前这一刻属于哪个功能（{@link #MODE_FARMER} 等）。
     *
     * <p>只用来在 {@link #acquireForAutoSwitch} 与
     * {@link FarmHotbarSupply} 里挑<b>对应功能自己的</b>
     * 「自动切换快捷栏 / 从背包换出物品」子设置 —— 用户要求每个功能都有独立的配置。</p>
     */
    private static int currentMode = MODE_FARMER;

    /** 钓鱼：持续模式下一次检查浮标是否还在的时刻（固定 10 秒查一次）。 */
    private static final int PERSISTENT_CHECK_INTERVAL_TICKS = 200;

    /** open-water-only 不满足时，下一次尝试抛竿的等待刻数（5 秒）。 */
    private static final int OPEN_WATER_RETRY_TICKS = 100;

    private static long fishRecastAt;
    private static Item lastSeed;
    private static boolean abortRestOfTick;

    /**
     * 这一 tick 里「收割后立即补种」({@code replantSameCrop}) 是否已经用同一笔「补种」账本。
     *
     * <p>2026-10-24 新增：它和 {@link #plantRound} 共用 {@link #LEDGER_OWNER_PLANT} 这笔账
     * （补种两种路径用的就是同一种种子）。{@code plantRound} 在「附近没有空耕地」时会立刻收掉
     * 补种的账；但如果本 tick 的 {@code replantSameCrop} 刚刚换出种子、正要连续种下一个成熟作物，
     * 那一收就会变成「收掉 → 下一刻重新换出」的每 tick 来回倒腾。所以有它参与时这一 tick 不收，
     * 等真正没有成熟作物可补种的那一 tick 再收。</p>
     */
    private static boolean replantRanThisTick;

    private static boolean warnedNoRod;
    private static boolean warnedFishingFilter;
    private static boolean warnedFishingFluid;
    private static boolean warnedOpenWater;
    /** 上一次的开放水域判定结果（{@code null} = 还没判过）—— 只在翻转时提示。 */
    private static Boolean lastOpenWater;
    /** 实体检测：已经就「读不到浮标咬钩状态」提示过一次（{@link XtweakLog#once} 自己也会去重）。 */
    private static boolean warnedBitingAccessor;
    /** 实体检测不可用时用的兜底键（{@link XtweakLog#once}）。 */
    private static final String ONCE_KEY_BITING_ACCESSOR = "farmAuto.fishingBitingAccessor";

    // ---- 钓鱼状态（六个字段）----

    /** 浮标出水时刻（0 = 没在计时）。 */
    private static long bobberSpawnTime;
    /** 上一刻看到的浮标 Y（用来在「稳定期」内取最低点）。 */
    private static double prevHookY = Double.NaN;
    /** 稳定期结束那一刻锁定的基线 Y。 */
    private static double baselineY = Double.NaN;
    /** 刚检测到咬钩的那一刻（0 = 没有待重抛）。 */
    private static long fishBitesAt;

    // ---- 钓鱼：几档时序配置需要的额外状态 ----

    /** 还欠几次「收竿」动作（0 = 不欠）。 */
    private static int reelInLeft;
    /** 欠着的收竿动作下一刻能在哪一刻做（避免同一 tick 刷包）。 */
    private static long reelInNextAt;
    /** 持续模式：上一次检查浮标的时刻。 */
    private static long persistentCheckAt;
    /** 自动转动视角：转到哪一刻为止（0 = 没在转）。 */
    private static long turnUntil;
    /** 自动转动视角：转之前玩家自己的偏航角 / 俯仰角，到点要还回去。 */
    private static float savedYaw;
    private static float savedPitch;
    private static boolean turnActive;
    /** 统计：本次会话已经钓到多少条（提示里会带上）。 */
    private static int fishCaught;
    /** 统计：上一次判定到咬钩的时刻（用来算「多久没咬钩」）。 */
    private static long lastBiteAt;

    // ---- 喂食冷却（对应 喂食模式.INTERACT_COOLDOWN）----

    /** 动物 UUID → 冷却到期 tick。 */
    private static final Map<UUID, Long> FEED_COOLDOWN_UNTIL = new HashMap<>();

    private FarmAutomationController()
    {
    }

    // ==================================================================
    // 入口
    // ==================================================================

    /**
     * 客户端 tick 末尾（注入点见 {@code mixin/FarmAutomationTickMixin}）。
     *
     * <p>结构固定成三段，保证「无论发生什么，槽位记账都会收尾」：</p>
     * <pre>
     * beginTick()            // 清认领标记
     * try   { 一刻动作 }      // 可能换槽（快捷栏当刻还原 / 背包下一刻还原）
     * finally { endTick() }  // 补偿校验：没人认领的记账立刻换回
     * </pre>
     */
    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;

        FarmHotbarSupply.beginTick();

        try
        {
            if (canRun(minecraft, player, gameMode))
            {
                runRound(player, gameMode);
            }
            else
            {
                resetRuntimeState();

                // ---- 2026-10-24：「停止工作 / 玩家离开」时<b>当 tick</b>还原换出账本 ----
                //
                // 走不到这里时（功能全关 / 玩家死亡或旁观 / 玩家离开世界 / 真正的容器界面开着），
                // 旧实现只在 resetRuntimeState() 里清运行期状态，<b>账本不动</b>：
                // 换出来的种子 / 食物 / 剪刀仍然留在手上或副手，要靠 FarmHotbarSupply.endTick 的
                // 「闲置 100 刻（5 秒）」兜底才归还；副手尤其明显 —— 被寄存到背包里的盾牌 / 工具
                // 要等 5 秒才回来，玩家看到的是「功能都关了，东西还卡在副手」。
                //
                // 为什么要在这个 tick 就收：这一刻控制器已经明确知道「不再干活」了，
                // 再等下一刻 / 等闲置，只会在玩家走远、切换物品之后才去还原，
                // 那时账本里记的槽位索引很可能已经对不上。releaseImmediately 内部复用 settle，
                // 自带「真正的别的容器开着 / 光标有物品时不动、只等条件放开」的保护，
                // 所以每 tick 调用是安全且幂等的。
                FarmHotbarSupply.releaseImmediately(player, gameMode);
            }
        }
        finally
        {
            FarmHotbarSupply.endTick(player, gameMode);
        }
    }

    private static boolean canRun(Minecraft minecraft, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (minecraft == null || player == null || gameMode == null || minecraft.level == null)
        {
            return false;
        }

        // 五个功能是平级的顶层配置项（不再有「自动农作」总开关）—— 全关就什么都不做
        if (anyFeatureOn() == false)
        {
            return false;
        }

        // 开着界面 / 容器时一律不动手：这时候玩家的意图不是「让机器人干活」，
        // 而且容器打开时 containerId 不是 0，背包换出的点击会打到别的容器上。
        //
        // ---- 2026-10-24 修正：不再「任何界面 ⇒ 停摆」 ----
        //
        // 旧判断是 {@code minecraft.screen != null ⇒ return false}，于是玩家只是
        // 打开背包整理一下 / 看一眼聊天 / 按 ESC，自动农商的整条 tick 都被跳过，
        // 表现为「一开背包功能就停」。
        //
        // 现在与新口径对齐（同 {@code ArmorSlotSwap.canClick}）：
        //   · screen == null            ⇒ 允许；
        //   · 真正的别的容器（containerMenu != inventoryMenu，例如箱子 / 工作台 /
        //     创造物品栏）⇒ 拦，点击会落到那个容器上；
        //   · 光标里有物品              ⇒ 拦（玩家正在拖拽，绝不能抢槽；用户明确要求保持）；
        //   · 背包 / 聊天 / ESC 菜单等不替换 containerMenu 的界面 ⇒ 允许。
        if (minecraft.screen != null
                && (player.containerMenu != player.inventoryMenu
                        || player.containerMenu.getCarried().isEmpty() == false))
        {
            return false;
        }

        if (player.isAlive() == false || player.isSpectator())
        {
            return false;
        }

        return true;
    }

    /**
     * 五个平级功能里有没有一个开着 —— 需求 #16 的配置结构重构（2026-10-16）之后，
     * 不再有「自动农作」总开关，所以「要不要干活」看的是这五个。
     *
     * <p><b>漏一个的后果是静默失效</b>：这里返回 false 时 {@link #canRun} 会直接
     * {@code return false}，整个控制器连 {@link #resetRuntimeState} 之外什么都不会做，
     * 那个功能看起来「打开了却没反应」。所以 2026-10-17 新增 {@link #MODE_SHEAR} 时，
     * 这里和 {@link #modeOn} 是必须同时补上的两处。</p>
     */
    private static boolean anyFeatureOn()
    {
        return XTweakConfigs.Features.AUTO_HARVEST_FARMER.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_WEED.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_FEED.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_SHEAR.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_FISHING.getBooleanValue();
    }

    /**
     * 某个功能自己的开关是不是开着（下标用 {@link #MODE_FARMER} 等）。
     *
     * <p>五个 mode 一律<b>显式列出</b>，不用 {@code default:} 兜底 ——
     * 兜底会让「新加的 mode 忘了接线」变成静默走错分支（返回 false 时功能不动作、
     * 却又不报错），显式 case 至少让这处遗漏在评审时一眼可见。</p>
     */
    private static boolean modeOn(int mode)
    {
        switch (mode)
        {
            case MODE_FARMER:
                return XTweakConfigs.Features.AUTO_HARVEST_FARMER.getBooleanValue();
            case MODE_WEED:
                return XTweakConfigs.Features.AUTO_HARVEST_WEED.getBooleanValue();
            case MODE_FEED:
                return XTweakConfigs.Features.AUTO_HARVEST_FEED.getBooleanValue();
            case MODE_SHEAR:
                return XTweakConfigs.Features.AUTO_HARVEST_SHEAR.getBooleanValue();
            case MODE_FISHING:
                return XTweakConfigs.Features.AUTO_HARVEST_FISHING.getBooleanValue();
            default:
                return false;
        }
    }

    private static void resetRuntimeState()
    {
        for (int i = 0; i < ROUND_COUNTERS.length; ++i)
        {
            ROUND_COUNTERS[i] = 0;
        }

        fishRecastAt = 0L;
        resetFishingState();
        FEED_COOLDOWN_UNTIL.clear();
        abortRestOfTick = false;
    }

    /** 复位全部钓鱼状态（由「功能被禁用」时触发）。 */
    private static void resetFishingState()
    {
        bobberSpawnTime = 0L;
        prevHookY = Double.NaN;
        baselineY = Double.NaN;
        fishBitesAt = 0L;
        reelInLeft = 0;
        reelInNextAt = 0L;
        persistentCheckAt = 0L;
        cancelTurn();
    }

    /**
     * 把「自动转动视角」借走的视角还回去。
     *
     * <p>功能被关掉 / 状态被重置时也必须还（{@link #resetFishingState} 会调它），
     * 否则玩家会卡在一个被我们转过去的角度上 —— 这也是它默认关的原因。
     * {@code turnDuration} 填 0 时按「不自动还原」处理，所以这一项在界面上写明了不推荐 0。</p>
     */
    private static void cancelTurn()
    {
        if (turnActive == false)
        {
            return;
        }

        turnActive = false;
        turnUntil = 0L;

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player != null)
        {
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
    }

    // ==================================================================
    // 一刻：顺序 = 钓鱼 → 喂食 → 剪毛 → 除草 → 农夫
    // ==================================================================

    /**
     * 一刻的全部派发 —— <b>顺序即优先级</b>。
     *
     * <h2>喂食 vs 剪毛：谁优先、为什么是「喂食优先」</h2>
     *
     * <p>两个功能都要动快捷栏（喂食要切食物、剪毛要切剪刀），所以「同时打开时会不会打架」
     * 必须说清楚。结论：<b>喂食排在剪毛前面 = 喂食优先</b>，理由是三条：</p>
     *
     * <ol>
     *   <li><b>保持既有顺序，改动最小</b>：重构前这一刻的顺序就是「钓鱼 → 喂食 → 除草 → 农夫」，
     *       剪毛原来根本不在这个列表里（它藏在 {@code feedRound} 内部的分岔里、跟着喂食那一段跑）。
     *       现在把它拆出来插在喂食<b>正后面</b>，等于「原来喂食内部先喂食后剪毛」的相对顺序不变，
     *       同一 tick 内两者的先后与拆分前相同，行为可预期。</li>
     *   
     *   
     * </ol>
     *
     * <p><b>每 tick 只允许一次「从背包换出」</b>：走 {@link FarmHotbarSupply#RESULT_PENDING_SWAP}
     * 那条路时（{@code allowBackpack} 打开、且物品不在快捷栏、只在主背包里），
     * 这一刻<b>只做换出</b>、动作留到下一刻；派发处因此立刻置
     * {@code abortRestOfTick = true} 并 {@code return}，
     * 后面所有功能（剪毛、除草、农夫）<b>本刻全部不跑</b>。
     * 于是「抢快捷栏」这件事在上限上就是明确的：<b>同一 tick 最多一笔换出记账、最多一次真正的槽位改动</b>。
     * 代价是喂食走背包取物时会把剪毛推迟到下一刻（反之亦然，只要把两段对调）——
     * 这是刻意的取舍：宁可慢一刻，也不让两个功能在同一 tick 里对同一份记账互相踩。</p>
     */
    private static void runRound(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        clampRanges();

        abortRestOfTick = false;

        // ---- 速度闸门：与 ModeManager.tick() 等价，但每个功能各记各的计数器 ----
        // 顺序 = 钓鱼 → 喂食 → 剪毛 → 除草 → 农夫
        // （钓鱼排在最前、喂食之后紧邻剪毛、除草 / 农夫在最后，都是既有顺序；剪毛是本次插入的）
        if (modeOn(MODE_FISHING) && speedGate(MODE_FISHING, PersonalConfig.FarmFishingRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_FISHING);
            fishingRound(player, gameMode, budget(PersonalConfig.FarmFishingRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_FEED) && speedGate(MODE_FEED, PersonalConfig.FarmFeedRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_FEED);
            feedRound(player, gameMode, budget(PersonalConfig.FarmFeedRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        // 剪毛紧跟在喂食后面：喂食优先（三条理由见本方法的注释），
        // 且两段各自的 release 已经把快捷栏还原，谁都不会踩到对方留下的槽位。
        if (modeOn(MODE_SHEAR) && speedGate(MODE_SHEAR, PersonalConfig.FarmShearRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_SHEAR);
            shearRound(player, gameMode, budget(PersonalConfig.FarmShearRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_WEED) && speedGate(MODE_WEED, PersonalConfig.FarmWeedRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_WEED);
            weedRound(player, gameMode, budget(PersonalConfig.FarmWeedRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_FARMER) && speedGate(MODE_FARMER, PersonalConfig.FarmCropRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_FARMER);
            farmerRound(player, gameMode, perTick(PersonalConfig.FarmCropRunner.ACTIONS_PER_TICK));
        }
    }

    /**
     * 每个功能各自的速度闸门：
     * {@code counter++; if (counter >= interval) { run(); counter = 0; }}
     *
     * <p>重构前这些模式共用一个计数器（因为它们在同一个「自动农作」总开关下）；
     * 现在它们是平级功能、各自有「操作间隔」，所以各记各的。</p>
     *
     * @return true = 这一刻该跑这个功能
     */
    private static boolean speedGate(int mode, fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        int interval = Mth.clamp(config.getIntegerValue(), 1, 20);

        ROUND_COUNTERS[mode]++;

        if (ROUND_COUNTERS[mode] < interval)
        {
            return false;
        }

        ROUND_COUNTERS[mode] = 0;

        return true;
    }

    /** 每一刻动作开始前把「当前功能」记下来，供取物逻辑挑对应功能自己的子设置。 */
    private static void beginMode(int mode)
    {
        currentMode = mode;
        FarmHotbarSupply.setAllowBackpack(searchBackpack());

        // 2026-10-19 新增两项每刻下发：
        //   ① 「允许换出的快捷栏槽位」白名单 —— 只有农夫有这一项配置（用户要求
        //      「不然老把我的工具顶掉」），其它功能传空集合 = 沿用旧行为；
        //   ② 副手偏好 —— 让换出来的种子 / 骨粉 / 食物 / 剪刀走副手，
        //      主手全程不动，这样连「顶掉工具」都不会发生。
        FarmHotbarSupply.setAllowedHotbarSlots(allowedBackpackSlots());
        FarmHotbarSupply.setPreferOffhand(preferOffhand());
        FarmHotbarSupply.setRestoreOffhand(restoreOffhand());
    }

    /**
     * 当前功能允许「从背包换出」时占用的快捷栏格（0~8）。
     *
     * <p>只有农夫有这一项配置（{@code farmAutoFarmerBackpackSlots}，
     * 形如 {@code 6,7,8,9}）。其它功能返回空集合 ⇒ {@code FarmHotbarSupply}
     * 退回「用当前选中格」的旧行为。</p>
     */
    private static java.util.Set<Integer> allowedBackpackSlots()
    {
        if (currentMode != MODE_FARMER)
        {
            return java.util.Set.of();
        }

        return FarmHotbarSupply.parseHotbarSlots(
                PersonalConfig.FarmCropRunner.BACKPACK_SLOT_WHITELIST.getStringValue());
    }

    /**
     * 当前功能的「交互手」是不是副手。
     *
     * <p>2026-10-19 用户要求：农夫 / 喂食 / 剪毛都改成「像客户端收割那样走副手」，
     * 并且把开关从布尔改成<b>下拉枚举</b>（主手 / 副手）。这样主手永远不动，
     * 最彻底地解决「工具被顶掉」，而且两种模式各自的子配置可以按取值显隐。</p>
     *
     * <p>钓鱼不在此列：鱼竿必须在主手才能收竿（副手甩竿原版不认）。</p>
     */
    private static boolean preferOffhand()
    {
        switch (currentMode)
        {
            case MODE_FARMER:
                return PersonalConfig.FarmCropRunner.usesOffHand();
            case MODE_FEED:
                return PersonalConfig.FarmFeedRunner.usesOffHand();
            case MODE_SHEAR:
                return PersonalConfig.FarmShearRunner.usesOffHand();
            case MODE_FISHING:
            case MODE_WEED:
            default:
                return false;
        }
    }

    /**
     * 副手用完要不要把副手恢复成使用前的样子。
     *
     * <p>只有「交互手 = 副手」时才有意义：副手换出是「背包那一格 ↔ 副手」互换，
     * 所以用完再点一次同一格就能把「剩下的物品」和「原本在副手的东西」一起归位。
     * 用户要求把它做成独立开关（默认开）。</p>
     */
    private static boolean restoreOffhand()
    {
        switch (currentMode)
        {
            case MODE_FARMER:
                return PersonalConfig.FarmCropRunner.RESTORE_OFFHAND.getBooleanValue();
            case MODE_FEED:
                return PersonalConfig.FarmFeedRunner.RESTORE_OFFHAND.getBooleanValue();
            case MODE_SHEAR:
                return PersonalConfig.FarmShearRunner.RESTORE_OFFHAND.getBooleanValue();
            case MODE_FISHING:
            case MODE_WEED:
            default:
                return true;
        }
    }

    /**
     * 「从背包中取出物品」<b>总开关</b>（{@code XTweakConfigs.Features.SEARCH_BACKPACK}）。
     *
     * <p>与「自动切换快捷栏」一起构成了取物的两层。除草不需要物品，所以不受它影响。</p>
     *
     * <p><b>2026-10-24 收敛</b>：以前农夫 / 喂食 / 剪毛 / 钓鱼<b>各有一份</b>同名子设置，
     * 四处机制完全相同、默认值却不一样（鱼竿默认开、其它默认关），用户在界面里要分别找。
     * 现在统一成「通用」分类里的一个总开关，读取点只剩这一处 —— 底下所有
     * {@code acquire*} 通道都经由 {@code beginMode} 把同一个布尔值下发给
     * {@link FarmHotbarSupply#setAllowBackpack(boolean)}。</p>
     */
    private static boolean searchBackpack()
    {
        return XTweakConfigs.Features.SEARCH_BACKPACK.getBooleanValue();
    }

    /** 把某个功能的「每刻数量」配置读成一个动作预算。 */
    private static Budget budget(fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        return new Budget(perTick(config));
    }

    /** 把某个功能的「每刻数量」配置钳到允许区间（农夫那条路用的是裸整数）。 */
    private static int perTick(fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        return Mth.clamp(config.getIntegerValue(), 1, ACTIONS_PER_TICK_MAX);
    }

    /**
     * 农夫模式 = <b>三条互不依赖的流程</b>：收割（含收割后同种作物补种）→ 补种空地 → 催熟。
     *
     * <h2>为什么是「互不依赖」而不是「一条流水线」</h2>
     *
     * <p>用户明确要求：</p>
     * <ul>
     *   <li><b>没种子</b>，只要作物成熟了就照样收割；</li>
     *   <li><b>没骨粉</b>，不影响收割；</li>
     *   <li><b>没成熟作物</b>，也不影响拿种子往空地上种。</li>
     * </ul>
     * <p>所以这里三条各自判自己的前置条件，任何一条缺料都<b>不会</b>把另外两条一起停掉。
     * （早先的写法把「补种」放在「收割」之前、还共用同一个种子选择，
     * 于是没种子时连收割都不做、收割后又容易种错作物 —— 都已修正。）</p>
     *
     * <h2>顺序只是「同一 tick 内的执行次序」</h2>
     *
     * <p>先收割（收完立刻用<b>同一种</b>作物补种回原位，见 {@code replantSameCrop}），
     * 再给其余空耕地补种，最后催熟。顺序只影响同一刻内的动作先后，<b>不构成依赖</b>：
     * 收割不看有没有种子、补种不看有没有成熟作物、催熟不看前两者是否成功。</p>
     */
    private static void farmerRound(LocalPlayer player, MultiPlayerGameMode gameMode, int perTick)
    {
        // 2026-10-19 审计修正：三条子流程<b>共用一份预算</b>。
        //
        // 配置项「每刻数量」的文案写的是「补种 / 收割 / 催熟合计」，而旧实现给每条子流程
        // 各 new 了一份 Budget —— 用户设 1 时实际一刻最多能做 4 个动作（收割 / 补种 /
        // 可可 / 催熟各 1）。共用之后才与「合计」一致，也才真的能起到「别让服务端把这一刻
        // 当异常高频」的作用。
        Budget budget = new Budget(perTick);

        // 本 tick 还没有「收割后就地补种」参与；replantSameCrop 一旦真的换出种子就会置 true，
        // plantRound 看到它就不会在「附近没有空耕地」时把同一笔账收掉（理由见字段注释）。
        replantRanThisTick = false;

        // ---- 1) 收割（收完就地补种同一种作物；没种子也照样收）----
        harvestRound(player, gameMode, budget);

        if (abortRestOfTick)
        {
            return;
        }

        // ---- 2) 补种空耕地（没成熟作物也能做）----
        if (PersonalConfig.FarmCropRunner.REPLANT.getBooleanValue())
        {
            plantRound(player, gameMode, budget);

            // ---- 2026-10-19 修复「骨粉完全不催熟」----
            //
            // 【根因】plantRound 一旦走了「从背包换出种子」那条路，就会返回
            // RESULT_PENDING_SWAP 并置 abortRestOfTick = true，于是这里直接 return，
            // 下面的 bonemealRound <b>永远不会执行</b>。
            //
            // 而实际上「换出种子」只是把动作推迟到下一刻，与「催熟」没有任何依赖关系 ——
            // 用户明确要求过三条流程互不依赖。所以这里<b>不能</b>因为补种待办就跳过催熟。
            //
            // 现在的处理：补种待办时跳过 cocoa 和后续（它们共用同一个「换出」通道，
            // 同一刻只能有一笔记账），但<b>仍然让催熟跑一次</b> —— 催熟的 acquire
            // 会看到有未收尾记账而先 settle，或者直接用手上已有的骨粉。
            boolean replantPending = abortRestOfTick;

            if (replantPending == false)
            {
                // 可可豆：把它混在 PlantMode 里（找丛林木而不是耕地），这里单独一刻
                cocoaRound(player, gameMode, budget);

                if (abortRestOfTick)
                {
                    return;
                }
            }
            else
            {
                // 清掉标记：下面还要跑催熟（催熟自己会重新置位）
                abortRestOfTick = false;
            }
        }

        // ---- 3) 催熟（没材料就不做，但不影响上面两步）----
        //
        // 2026-10-19：这一段现在<b>无条件有机会执行</b> —— 不再被补种待办挡住。
        // 这正是「骨粉放着也完全不催熟」的修复点。
        //
        // 2026-10-19 新增：下界疣走「烈焰粉」通道（原版骨粉对它无效）。它是「骨粉催熟」的子项，
        // 所以只在骨粉催熟打开时才有机会执行；两轮共用同一份每刻预算（先骨粉轮、再烈焰粉轮），
        // 不会突破用户设的「每刻数量」。
        if (PersonalConfig.FarmCropRunner.BONEMEAL.getBooleanValue())
        {
            bonemealRound(player, gameMode, budget);
            blazePowderRound(player, gameMode, budget);
        }
    }

    // ==================================================================
    // 一、农夫：收割
    // ==================================================================

    private static void harvestRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);
        boolean replantAfterHarvest = PersonalConfig.FarmCropRunner.REPLANT.getBooleanValue();

        for (BlockPos pos : scan(player, radius))
        {
            BlockState state = player.level().getBlockState(pos);

            if (FarmFeedTables.isMature(player.level(), pos, state) == false)
            {
                continue;
            }

            BlockPos target = FarmFeedTables.harvestTarget(player.level(), pos, state);

            if (target == null)
            {
                continue;
            }

            if (isWithinBlockReach(player, target) == false)
            {
                continue;
            }

            // 2026-10-19：共用预算已经用光时，别再往下做「换空手 / 换时运工具」这类
            // 会改槽位的准备工作（take() 反正会失败，白切一次槽只是给玩家看闪烁）。
            if (budget.isEmpty())
            {
                return;
            }

            if (FarmFeedTables.isUseHarvest(state))
            {
                // ---- 甜浆果丛：必须是<b>主手</b>右键，但不需要空手（2026-10-19 审计修正）----
                //
                // 【机制】javap 实测 1.21.11 的 {@code ServerPlayerGameMode.useItemOn} 流程是
                // 「先问方块状态 → 方块返回 {@code TryEmptyHandInteraction} 时回落到
                // {@code useWithoutItem} → 都不是才轮到手上的物品」。而
                // {@code SweetBerryBushBlock} 在非骨粉情况下<b>恒</b>返回这个值，
                // 所以主手拿着什么都能摘 —— 空手不是必要条件。
                //
                // 【那条回落只对主手生效】vanilla 只在 {@code hand == MAIN_HAND} 时才回落，
                // 副手不回落 ⇒ 一旦 {@code handForAction} 因为「副手有东西」返回了 OFF_HAND，
                // 浆果丛就摘不下来了。这正是副手模式下「浆果一颗都不采」的根因。
                //
                // 【所以】手型写死 MAIN_HAND；「先换到空快捷栏格」这一步只在主手模式下保留
                // （副手模式下 {@code acquire(Items.AIR)} 会因为副手非空直接返回 MISSING，
                // 反而把整片浆果丛全跳过）。
                boolean needEmptyHand = FarmHotbarSupply.useOffhandMode() == false;

                if (needEmptyHand)
                {
                    int handResult = FarmHotbarSupply.acquire(player, gameMode, Items.AIR);

                    if (handResult == FarmHotbarSupply.RESULT_MISSING)
                    {
                        // 快捷栏一个空槽都没有 —— 这一株摘不了，但不算动作，不消耗预算
                        continue;
                    }
                }

                try
                {
                    if (budget.take() == false)
                    {
                        return;
                    }

                    BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
                    gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
                }
                finally
                {
                    if (needEmptyHand)
                    {
                        FarmHotbarSupply.release(player, gameMode);
                    }
                }
            }
            else
            {
                switchToFortuneTool(player);

                if (budget.take() == false)
                {
                    return;
                }

                gameMode.startDestroyBlock(target, Direction.UP);
            }

            // ---- 收割之后立刻补种回「同一种作物」 ----
            // 用户要求：收完小麦就种小麦、收完胡萝卜就种胡萝卜，
            // 绝不能「收完一看这块地空了，就拿快捷栏里第一种能种的种子乱撒」。
            // 所以这里按 target 收割前的方块类型反查它自己的种子；
            // 反查不到（例如没开补种 / 手里没那种种子）就什么都不做，让它空着等下轮。
            if (replantAfterHarvest)
            {
                replantSameCrop(player, gameMode, target, state, budget);
            }

            if (budget.isEmpty())
            {
                return;
            }
        }
    }

    /**
     * 把刚收割的这块地<b>用同一种作物</b>补种回去。
     *
     * <p>为什么要单独一个方法、而不是丢给下一刻的 {@code plantRound}：
     * {@code plantRound} 只看「哪里是空的」，它并不知道那块地原本种的是什么，
     * 于是会拿快捷栏里第一种能种的种子乱撒 —— 收完胡萝卜的地里长出小麦就是这么来的。
     * 收割这一刻手里正好握着「收之前那株作物是什么」这个信息，就地补种才不会错配。</p>
     *
     * <p>如果手里没有对应种子（或者从背包换不出来），这里<b>什么都不做</b>，
     * 那块地就空着 —— 宁可空着，也不要种上别的作物。</p>
     */
    private static void replantSameCrop(LocalPlayer player, MultiPlayerGameMode gameMode,
            BlockPos harvestedPos, BlockState harvestedState, Budget budget)
    {
        // 甘蔗 / 甜浆果丛这类「用自身物品回种」的也一并覆盖（见 seedForCrop 的注释）
        Item seed = FarmFeedTables.seedForCrop(harvestedState.getBlock());

        if (seed == null)
        {
            return;
        }

        // 手里没有这种种子就别动（不要退化成「拿别的种子顶上」）。
        // 2026-10-19 审计修正：门禁必须和取物层的通道口径一致 —— 副手 / 主背包（开了
        // 「从背包换出物品」时）里的种子也算「有」，否则开了那一项对补种仍是空转；
        // 副手模式下上一刻换出来的种子会留在副手，旧门禁看不见它，于是收割后的地一直空着。
        if (isItemReachable(player, seed) == false)
        {
            return;
        }

        if (budget.isEmpty())
        {
            return;
        }

        // 与 {@link #plantRound} 共用「补种」这一个账本归属：两条路径用的就是同一种种子，
        // 分开编号反而会出现「这条路径换出来、另一条收不掉」的漏账。
        int swap = acquireForAutoSwitch(player, gameMode, seed, LEDGER_OWNER_PLANT);

        if (swap == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (swap == FarmHotbarSupply.RESULT_MISSING)
        {
            return;
        }

        // 种子已经到手（HELD / SWITCHED）：本 tick 由「收割后补种」占着这笔补种账本。
        // 下面 if (hasTarget) 的「没有空耕地就收账」这一 tick 不能收，否则会每 tick 反复换出换回。
        replantRanThisTick = true;

        try
        {
            Block seedBlockType = FarmFeedTables.seedBlock(new ItemStack(seed));

            if (seedBlockType == null)
            {
                return;
            }

            BlockState plantState = seedBlockType.defaultBlockState();

            // 耕地里的作物：右键目标是耕地（收割位下面那一格），判定也用那一格
            BlockPos soil = harvestedPos.below();

            if (FarmFeedTables.canPlantAt(player.level(), harvestedPos, plantState) == false)
            {
                return;
            }

            if (isWithinBlockReach(player, soil) == false)
            {
                return;
            }

            budget.take();

            BlockHitResult hit = new BlockHitResult(
                    new Vec3(harvestedPos.getX() + 0.5D, harvestedPos.getY(), harvestedPos.getZ() + 0.5D),
                    Direction.UP, soil, false);

            // 与 plantRound 一致：客户端预测会自己扣掉手上那一粒，这里不要再手动扣
            gameMode.useItemOn(player, handForAction(player, seed), hit);
            lastSeed = seed;
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    /**
     *  {@code 收割模式.findFortuneToolSlot} + {@code tryHarvest} 的换槽部分。
     *
     * <p>它<b>只在</b>「当前主手不是任何收割工具」时才去快捷栏找时运工具
     * （{@code if (!isHarvestTool(mainHand)) { ... } }）。本工程沿用这个门，
     * 并且只要用户没关「自动切换快捷栏」就不动手。</p>
     *
     * <p>与的差别：它用 {@code Enchantments.FORTUNE} 的注册表 holder 比对附魔等级，
     * 本工程用 {@code ItemStack.getEnchantmentLevel} 需要额外的 holder 参数，所以改用
     * 「物品本身是收割工具 + {@code isEnchanted()}」这一层更粗但不会误判的判定
     * （保守取向：宁可不时运，也不要乱换槽）。</p>
     */
    private static void switchToFortuneTool(LocalPlayer player)
    {
        if (PersonalConfig.FarmCropRunner.AUTO_SWITCH_HOTBAR.getBooleanValue() == false)
        {
            return;
        }

        ItemStack held = player.getMainHandItem();

        if (held.isEmpty() == false && HARVEST_TOOLS.contains(held.getItem()))
        {
            return;
        }

        int slot = findFortuneToolSlot(player);

        if (slot >= 0)
        {
            // 2026-10-19 审计修正：切格必须<b>立刻同步给服务端</b>。
            //
            // 紧接着的 {@code gameMode.startDestroyBlock} 是全工程唯一<b>不调</b>
            // {@code ensureHasSentCarriedItem()} 的动作入口（javap 实测；useItemOn /
            // interact / continueDestroyBlock / attack 都会自己补发）。
            // 所以裸 setSelectedSlot 会让这一刀的 START_DESTROY_BLOCK 先到服务端，
            // 服务端仍按<b>旧的那一格</b>结算掉落 —— 时运附魔对「切换后的第一刀」不生效，
            // 而客户端画面已经显示换了工具，看起来就像「附魔没起作用」。
            FarmHotbarSupply.selectSlotNow(player, slot);
        }
    }

    private static int findFortuneToolSlot(LocalPlayer player)
    {
        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() || HARVEST_TOOLS.contains(stack.getItem()) == false)
            {
                continue;
            }

            if (stack.isEnchanted())
            {
                return i;
            }
        }

        return -1;
    }

    // ==================================================================
    // 二、农夫：补种
    // ==================================================================

    /**
     * 农夫：补种（把种子种到<b>空着的耕地</b>上）。
     *
     * <h2>它现在是「独立流程」，不是「收割的后续」</h2>
     *
     * <p>用户明确要求三条流程互不依赖：</p>
     * <ul>
     *   <li>没种子 ⇒ 成熟作物照样收（{@link #harvestRound} 不依赖本方法）；</li>
     *   <li>没骨粉 ⇒ 不影响收割（{@link #bonemealRound} 独立）；</li>
     *   <li>没成熟作物 ⇒ 照样能往空地种（就是本方法）。</li>
     * </ul>
     *
     * <p><b>与「收割后立即补种」的分工</b>：收割那一刻已经用
     * {@code replantSameCrop} 把<b>同一种作物</b>种回原位了（那样才不会错配）。
     * 本方法只负责<b>其余本来就空着</b>的耕地 —— 用快捷栏里现有的种子去种，
     * 这是「没作物也能种」这条独立流程的落点。</p>
     */
    private static void plantRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        // 2026-10-19：三条子流程共用一份预算后，收割可能已经把这一刻的额度用光 ——
        // 预算为 0 时不要再做「选种子 / 换出」这种会改槽位的准备工作。
        if (budget.isEmpty())
        {
            return;
        }

        Item seedItem = chooseSeedItem(player);

        if (seedItem == null)
        {
            XtweakLog.once("farmAuto.noSeed", FEATURE_ID, "补种",
                    "主手 / 副手 / 快捷栏里都没有可种的种子，本功能的「补种」不会做任何事"
                            + "（如需从主背包自动换出，请打开「通用」分类的「从背包中取出物品」总开关）");

            // 2026-10-19：目标确实不存在时别让上一刻留下的账本一直等到 100 刻闲置兜底。
            // 用 releaseNoTarget（按「补种」这个账本归属匹配）—— 目标不存在就意味着「这一轮结束了」，
            // 哪怕那笔账里的种子还拿在手上也要立刻还原；同时不会误收同一刻其它子流程（骨粉 / 可可）的账。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);

            return;
        }

        // ---- 2026-10-24：先扫目标，再取种子（与 fertilizeRound 同一套理由）----
        //
        // 旧顺序是「先 acquire 种子 → 再扫可种位置」。玩家走出农田 / 附近没有空耕地时，
        // acquire 仍然每刻被调用（副手模式返回 HELD 并「认领」本刻），而 finally 的 release
        // 又因为「种子还在副手」而保留账本 —— 那笔账就永远不会结算：副手里的种子、
        // 被寄存的盾牌 / 工具要等玩家彻底关掉功能后才靠 100 刻闲置兜底回来。
        // 先扫目标、没有目标就直接 releaseNoTarget，「离开农田」当刻就能还原。
        net.minecraft.world.level.block.Block seedBlock =
                FarmFeedTables.seedBlock(new ItemStack(seedItem));

        if (seedBlock == null)
        {
            // 这个物品在种子表里查不到对应方块 ⇒ 这一轮没有可种目标。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);

            return;
        }

        BlockState plantState = seedBlock.defaultBlockState();
        Level level = player.level();
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);

        // 与催熟轮相同：scan() 返回的是共享缓冲，acquireForAutoSwitch 不会调用 scan，
        // 所以预扫结果可以直接给下面的正式循环复用（不要在这里再 scan 一次）。
        List<BlockPos> positions = scan(player, radius);
        boolean hasTarget = false;

        for (BlockPos pos : positions)
        {
            if (FarmFeedTables.canPlantAt(level, pos, plantState) == false)
            {
                continue;
            }

            if (level.getBlockState(pos.below()).getBlock() == Blocks.KELP_PLANT)
            {
                continue;
            }

            if (isWithinBlockReach(player, pos.below()) == false)
            {
                continue;
            }

            hasTarget = true;
            break;
        }

        if (hasTarget == false)
        {
            // 目标刚才还有、这一刻没了 ⇒ 立刻收掉「补种」这笔账（按 owner 精确匹配，
            // 不会误收同一 tick 里骨粉 / 可可豆的账）。
            //
            // 唯一的例外：本 tick 的「收割后立即补种」刚刚换出种子、还要连续种下一个成熟作物
            // （{@link #replantRanThisTick}）。那种情况下这笔账正被使用，收了就会变成
            // 「收掉 → 下一刻重新换出」的每 tick 来回倒腾；等真正没有成熟作物可补种时才收。
            if (replantRanThisTick == false)
            {
                FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);
            }

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, seedItem, LEDGER_OWNER_PLANT);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            // 种子取不到（没开总开关 / 手上与可及位置都没有）：这一刻不做补种，
            // 并把「补种」之前留下的账收掉（目标已存在，只是拿不到种子）。
            // 按「去诊断化」要求，这里不再逐刻输出日志。
            if (replantRanThisTick == false)
            {
                FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);
            }

            return;
        }

        // 手上剩几粒就最多种几颗（理由同催熟：白做的动作每次都要一次服务端往返）
        budget.capToHeldCount(FarmHotbarSupply.heldCount(player, seedItem));

        try
        {
            for (BlockPos pos : positions)
            {
                if (FarmFeedTables.canPlantAt(level, pos, plantState) == false)
                {
                    continue;
                }

                BlockPos below = pos.below();

                // 不在海带上再种一根海带（海带会往上长，重复种会白费）
                if (level.getBlockState(below).getBlock() == Blocks.KELP_PLANT)
                {
                    continue;
                }

                if (isWithinBlockReach(player, below) == false)
                {
                    continue;
                }

                if (budget.take() == false)
                {
                    return;
                }

                BlockHitResult hit = new BlockHitResult(
                        new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D),
                        Direction.UP, below, false);

                // 客户端预测会自己扣掉手上的那一粒（javap：useItemOn → startPrediction → BlockItem.place），
                // 所以这里**不要**再手动扣一次（手动扣会变成重复扣减）
                gameMode.useItemOn(player, handForAction(player, seedItem), hit);
                lastSeed = seedItem;

                // ---- 2026-10-19 新增（借鉴外部实现返回「拿到多少」的思路）----
                //
                // 每次种下之后查一次「手上还剩多少目标物品」。用完了就立刻停，
                // 不要继续在一个已经空手的状态下扫位置、发 useItemOn ——
                // 那样的动作必然失败，只会白白消耗预算、并在下一刻重复「换出 → 用掉 → 换回」。
                //
                // 下一刻 acquire() 会重新换出（如果背包里还有），所以这里只是提前收工，
                // 不影响「连续种很多颗」的总体效果。
                if (FarmHotbarSupply.stillHolding(player, seedItem) == false)
                {
                    return;
                }

                if (budget.isEmpty())
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    /**
     * 这一刻用哪种种子（返回<b>物品</b>而不是方块）。
     *
     * <p> {@code PlantMode.findBestSeed} 的优先级是
     * 「主手 → 副手 → 快捷栏里离当前槽位最近的那一格」。
     * 本工程保留自己那条 {@link #lastSeed}「记住上次用过的那种」的记忆（更好用），
     * 并把它作为快捷栏内部的优先项。</p>
     *
     * <h2>2026-10-19 审计修正：把副手与主背包也算进来</h2>
     *
     * <p>旧实现只看「主手 + 快捷栏」，造成两个用户可见问题：</p>
     * <ul>
     *   <li><b>副手账本持有时种子「消失」</b>：副手模式换出种子后账本会跨 tick保留（种子在副手），
     *       下一刻这里看不见它 ⇒ 明明有种子却不种，只能等 100 刻闲置兜底把种子换回快捷栏 ——
     *       表现就是「补种 5 秒才动一次」。</li>
     *   <li><b>「从背包换出物品」对种子空转</b>：种子只在主背包时这里直接返回 null，
     *       后面的 acquire 根本没机会把种子换出来。</li>
     * </ul>
     *
     * <p><b>为什么返回物品而不是方块</b>：javap 实测 {@code StemBlock}
     * （西瓜 / 南瓜藤）<b>没有覆写</b> {@code asItem()}，所以
     * {@code Blocks.MELON_STEM.asItem()} 拿到的是 {@code Items.AIR}；
     * {@code SEED_BLOCKS} 的键本来就是「手上要拿的物品」，直接用键最准。</p>
     */
    private static Item chooseSeedItem(LocalPlayer player)
    {
        // 副手 → 主手：两只手里已经有的优先（副手模式换出来的种子就在副手）。
        ItemStack offhand = player.getOffhandItem();

        if (FarmFeedTables.isSeed(offhand))
        {
            return offhand.getItem();
        }

        ItemStack held = player.getMainHandItem();

        if (FarmFeedTables.isSeed(held))
        {
            return held.getItem();
        }

        // 快捷栏：上次用过的那种优先，其次按快捷栏顺序。
        if (lastSeed != null && isInHotbar(player, lastSeed))
        {
            return lastSeed;
        }

        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (FarmFeedTables.isSeed(stack))
            {
                return stack.getItem();
            }
        }

        // 主背包：只有开了「从背包换出物品」才有意义（否则 acquire 也取不出来）。
        if (searchBackpack())
        {
            for (int i = 9; i < 36; ++i)
            {
                ItemStack stack = player.getInventory().getItem(i);

                if (FarmFeedTables.isSeed(stack))
                {
                    return stack.getItem();
                }
            }
        }

        return null;
    }

    private static boolean isInHotbar(LocalPlayer player, Item item)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (player.getInventory().getItem(i).is(item))
            {
                return true;
            }
        }

        return false;
    }

    /** 主背包（9~35）里有没有这个物品。 */
    private static boolean isInMainInventory(LocalPlayer player, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (player.getInventory().getItem(i).is(item))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * 这个物品<b>取物层能不能拿到</b> —— 与 {@code FarmHotbarSupply} 的通道口径保持一致：
     * 两只手 → 快捷栏 →（开了「从背包换出物品」时的）主背包。
     *
     * <p>用它做「有没有种子 / 可可」的前置门禁，就不会再出现「门禁说没有、取物层其实能取」
     * 这种自相矛盾（旧代码只看主手 + 快捷栏）。</p>
     */
    private static boolean isItemReachable(LocalPlayer player, Item item)
    {
        if (player.getMainHandItem().is(item)
                || player.getOffhandItem().is(item)
                || isInHotbar(player, item))
        {
            return true;
        }

        return searchBackpack() && isInMainInventory(player, item);
    }

    // ==================================================================
    // 三、农夫：种可可（ PlantMode 里的丛林木分支）
    // ==================================================================

    /**
     * 附近有没有「这一刻能种可可豆」的丛林木（预扫：不取物、不消耗预算）。
     *
     * <p>2026-10-24：与 {@link #plantRound} / {@link #fertilizeRound} 同一套「先扫目标再取物」。
     * 否则玩家带着可可豆走出丛林后，{@code acquire} 每刻认领、{@code release} 又因为
     * 「豆子还在手上」而保留账本，那笔账就永远不会结算 —— 副手最明显。</p>
     */
    private static boolean hasCocoaTarget(LocalPlayer player, Level level, int radius)
    {
        int centerX = Mth.floor(player.getX());
        int centerY = Mth.floor(player.getY() + 0.2D);
        int centerZ = Mth.floor(player.getZ());

        for (int dy = 0; dy <= 7; ++dy)
        {
            for (int dz = -radius; dz <= radius; ++dz)
            {
                for (int dx = -radius; dx <= radius; ++dx)
                {
                    BlockPos logPos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);

                    if (isWithinSphere(player, logPos, radius) == false)
                    {
                        continue;
                    }

                    if (level.getBlockState(logPos).getBlock() != Blocks.JUNGLE_LOG)
                    {
                        continue;
                    }

                    for (Direction face : HORIZONTAL_DIRECTIONS)
                    {
                        BlockPos cocoaPos = logPos.relative(face);
                        BlockState cocoa = Blocks.COCOA.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.CocoaBlock.FACING, face);

                        if (cocoa.canSurvive(level, cocoaPos) && isWithinBlockReach(player, logPos))
                        {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    private static void cocoaRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        // 2026-10-19：与 plantRound 同一理由 —— 共用预算已经用光时不要白换手。
        if (budget.isEmpty())
        {
            return;
        }

        // 2026-10-19 审计修正：门禁与取物层口径一致 —— 副手 / 主背包里的可可豆也算有，
        // 否则「从背包换出物品」对可可豆是空转，副手账本持有时也会误判成没有。
        if (isItemReachable(player, Items.COCOA_BEANS) == false)
        {
            // 目标确实不存在 ⇒ 立刻把本子流程（可可豆）那笔账收掉，不靠 100 刻闲置兜底。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_COCOA);

            return;
        }

        Level level = player.level();
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);

        // 2026-10-24：先确认附近真的有能种的丛林木，没有就「当刻」把可可豆那笔账收掉。
        if (hasCocoaTarget(player, level, radius) == false)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_COCOA);

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, Items.COCOA_BEANS, LEDGER_OWNER_COCOA);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_COCOA);

            return;
        }

        try
        {
            int centerX = Mth.floor(player.getX());
            int centerY = Mth.floor(player.getY() + 0.2D);
            int centerZ = Mth.floor(player.getZ());

            for (int dy = 0; dy <= 7; ++dy)
            {
                for (int dz = -radius; dz <= radius; ++dz)
                {
                    for (int dx = -radius; dx <= radius; ++dx)
                    {
                        BlockPos logPos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);

                        if (isWithinSphere(player, logPos, radius) == false)
                        {
                            continue;
                        }

                        if (level.getBlockState(logPos).getBlock() != Blocks.JUNGLE_LOG)
                        {
                            continue;
                        }

                        for (int f = 0; f < HORIZONTAL_DIRECTIONS.length; ++f)
                        {
                            Direction face = HORIZONTAL_DIRECTIONS[f];
                            BlockPos cocoaPos = logPos.relative(face);
                            BlockState cocoa = Blocks.COCOA.defaultBlockState()
                                    .setValue(net.minecraft.world.level.block.CocoaBlock.FACING, face);

                            if (cocoa.canSurvive(level, cocoaPos) == false)
                            {
                                continue;
                            }

                            if (isWithinBlockReach(player, logPos) == false)
                            {
                                continue;
                            }

                            if (budget.take() == false)
                            {
                                return;
                            }

                            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(logPos), face, logPos, false);

                            // 2026-10-19 审计修正：手型必须按「可可豆」判，不能传 null。
                            // handForAction(null) 的语义是「不校验物品身份」，于是只要副手非空就返回
                            // OFF_HAND —— 主手明明拿着可可豆，却用副手里的盾牌 / 火把去右键丛林木，
                            // 结果一颗都种不上。
                            gameMode.useItemOn(player, handForAction(player, Items.COCOA_BEANS), hit);

                            if (budget.isEmpty())
                            {
                                return;
                            }
                        }
                    }
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    // ==================================================================
    // 四、农夫：催熟（骨粉 / 烈焰粉催熟下界疣）
    // ==================================================================

    /**
     * 骨粉催熟轮次（小麦 / 胡萝卜 / 马铃薯 / 甜菜 / 西瓜南瓜藤 / 甜浆果丛）。
     *
     * <p>下界疣不在这里：原版骨粉对下界疣无效，它走 {@link #blazePowderRound()} 的烈焰粉通道。
     * 两轮共用调用方传进来的同一份 {@link Budget}，所以「每刻数量」是两轮合计。</p>
     */
    private static void bonemealRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        fertilizeRound(player, gameMode, budget, LEDGER_OWNER_BONEMEAL, Items.BONE_MEAL,
                (pos, state) -> FarmFeedTables.isRipenable(player.level(), pos, state));
    }

    /**
     * 烈焰粉催熟下界疣轮次（<b>默认关</b>，由 {@code FarmCropRunner.BONEMEAL_NETHER_WART} 控制）。
     *
     * <p>关闭时：下界疣既不会被骨粉轮次选中（{@link FarmFeedTables#isRipenable} 恒 false），
     * 也不会走这里 —— 行为与旧版完全一致，只留一条 DEBUG 便于排查
     * （{@code XtweakLog.once} 本身是 DEBUG 级、整个会话只输出一次）。</p>
     *
     * <p>开启时：目标为「下界疣且 {@code AGE < 3}」，拿烈焰粉右键（手型沿用
     * {@code handForAction(player, BLAZE_POWDER)} 的统一判据）。材料不足（手上 / 快捷栏 /
     * 允许的背包通道都拿不到烈焰粉）时这一轮直接跳过，不会拿别的东西硬右键。</p>
     */
    private static void blazePowderRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        if (PersonalConfig.FarmCropRunner.BONEMEAL_NETHER_WART.getBooleanValue() == false)
        {
            XtweakLog.once("farmAuto.bonemealNetherWartOff", FEATURE_ID, "烈焰粉催熟",
                    "「烈焰粉催熟下界疣」未开启（farmAutoBonemealNetherWart=false）—— 下界疣不参与催熟");

            return;
        }

        fertilizeRound(player, gameMode, budget, LEDGER_OWNER_BLAZE, Items.BLAZE_POWDER,
                (pos, state) -> FarmFeedTables.isBlazePowderTarget(state));
    }

    /**
     * 催熟轮次的公共实现（骨粉 / 烈焰粉只差「材料 + 目标谓词」）。
     *
     * <h2>先扫目标，再取材料</h2>
     *
     * <p>这一步是必须的：骨粉轮与烈焰粉轮是两轮，各自 {@code acquire} 不同的材料；
     * 而 {@code acquire} 在「目标物品变了」时会先把上一笔账 settle 掉。如果某一轮在没有目标时
     * 也去拿材料，就会把另一轮刚换出来的材料账本收掉、下一刻再换回来 —— 每刻来回倒腾。
     * 所以先扫「这一刻到底有没有可催熟的」，没有就直接返回，连材料都不取。</p>
     *
     * <p>扫描结果复用 {@link #scan} 的缓冲：{@code acquireForAutoSwitch} 只走
     * {@link FarmHotbarSupply}，<b>不会</b>调用 {@code scan}，所以预扫与正式循环可以共用同一份列表；
     * 以后若在取物路径里加了 {@code scan}，这里需要改成拷贝。</p>
     *
     * <p>流程：预扫目标 → 拿材料（同一套换手 / 背包通道）→ 按手上实际数量给预算封顶 →
     * 对每个目标右键 → 材料用光或预算用光就收工 → {@code finally} 收尾账本。</p>
     *
     * @param ledgerOwner 本轮在 {@link FarmHotbarSupply} 账本里的归属编号
     *                    （{@link #LEDGER_OWNER_BONEMEAL} / {@link #LEDGER_OWNER_BLAZE}）
     * @param material 催熟材料（骨粉 / 烈焰粉）
     * @param isTarget 目标判定：{@code (pos, state)} → 是否值得催熟
     */
    private static void fertilizeRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget,
            int ledgerOwner, Item material, java.util.function.BiPredicate<BlockPos, BlockState> isTarget)
    {
        // 2026-10-19：与 plantRound 同一理由 —— 共用预算已经用光时不要白换手。
        if (budget.isEmpty())
        {
            return;
        }

        Level level = player.level();
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);

        // 与同款的球形扫描（它遍历的是完整立方体，球判定在遍历里过滤；
        // 本工程的 scan() 已经做到「由内到外 + 球内」两件事）
        List<BlockPos> positions = scan(player, radius);
        boolean hasTarget = false;

        for (BlockPos pos : positions)
        {
            if (isTarget.test(pos, level.getBlockState(pos)) && isWithinBlockReach(player, pos))
            {
                hasTarget = true;
                break;
            }
        }

        if (hasTarget == false)
        {
            // 没有目标：不取材料（避免把骨粉轮 / 烈焰粉轮中另一轮的账本顶掉，也避免白换手）。
            //
            // 2026-10-24：但「目标刚才还有、这一刻没了」时必须<b>立刻</b>把本轮的账收掉
            // （按 owner 精确匹配，不会误收另一轮）。否则材料一直留在手上 / 副手，
            // 要等 FarmHotbarSupply 的 100 刻闲置兜底才归还 —— 就是用户说的
            // 「走开以后东西迟迟不换回去，副手尤其明显」。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, ledgerOwner);

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, material, ledgerOwner);

        // 材料取不到（没开总开关 / 手上 + 快捷栏 + 允许的背包通道都没有）：
        // 这一刻不做催熟，也不拿别的物品硬右键；本轮之前留下的账也一并收掉。
        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, ledgerOwner);

            return;
        }

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        // 手上只有几个就最多用几次：不封顶的话，预算 6 但手上只剩 1 个时会白做 5 次
        // 必然失败的 useItemOn（每次都要一次服务端往返，还会让作物「凭空弹一下」）。
        // 创造模式 heldCount 恒返回 64，等价于不限制。
        budget.capToHeldCount(FarmHotbarSupply.heldCount(player, material));

        try
        {
            for (BlockPos pos : positions)
            {
                if (isTarget.test(pos, level.getBlockState(pos)) == false)
                {
                    continue;
                }

                if (isWithinBlockReach(player, pos) == false)
                {
                    continue;
                }

                if (budget.take() == false)
                {
                    return;
                }

                BlockHitResult hit = new BlockHitResult(
                        new Vec3(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D),
                        Direction.UP, pos, false);

                gameMode.useItemOn(player, handForAction(player, material), hit);

                // （借鉴外部实现返回数量的思路）：材料用完了就停。
                // 继续扫位置 + 发 useItemOn 只会做无效动作，还会拖慢整刻。
                if (FarmHotbarSupply.stillHolding(player, material) == false)
                {
                    return;
                }

                if (budget.isEmpty())
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    // ==================================================================
    // 五、除草
    // ==================================================================

    private static void weedRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        boolean removeFlowers = PersonalConfig.FarmWeedRunner.WEED_FLOWERS.getBooleanValue();
        Level level = player.level();
        int radius = range(MODE_WEED, PersonalConfig.FarmWeedRunner.RANGE_WEED);

        for (BlockPos pos : scan(player, radius))
        {
            BlockState state = level.getBlockState(pos);

            // 的判定顺序：先过 WEED_BLOCKS，再看「是不是花、要不要跳过」。
            // 注意它的 isFlower=true 表示**跳过**花；本工程的 WEED_FLOWERS=true 表示**除**花。
            if (FarmFeedTables.isWeed(state) == false)
            {
                continue;
            }

            if (removeFlowers == false && FarmFeedTables.isFlower(state))
            {
                continue;
            }

            if (isWithinBlockReach(player, pos) == false)
            {
                continue;
            }

            if (budget.take() == false)
            {
                return;
            }

            gameMode.startDestroyBlock(pos, Direction.UP);

            if (budget.isEmpty())
            {
                return;
            }
        }
    }

    // ==================================================================
    // 六、自动喂食（只管喂食；剪羊毛 2026-10-17 已拆成 六之二）
    // ==================================================================

    /**
     * 喂附近的动物 —— <b>只喂食</b>。
     *
     * <p>改造前这个方法的第一条语句就是「手上是剪刀 ⇒ 转 {@code shearRound} 并 return」；
     * 那一段已按用户要求拆成独立的一级功能（{@link #shearRound} +
     * {@code XTweakConfigs.Features.AUTO_HARVEST_SHEAR}），
     * 所以现在这里既不会去剪羊毛、也不会因为手上拿着剪刀而提前返回 ——
     * 拿着剪刀只是「手上这种物品不在喂食表里」，走正常的取食物流程即可。</p>
     *
     * <h2>2026-10-19 审计修正：先定「一种食物」，再走全通道取物</h2>
     *
     * <p>旧实现有两个错位，凑成了「副手模式喂食完全没打通」：</p>
     * <ol>
     *   <li>取物走 {@code acquireAnyHotbar}，它只有快捷栏通道 —— 副手模式压根没有
     *       「把食物放进副手」的路径；</li>
     *   <li>取完物又用<b>主手</b>的堆叠算「该喂谁」，副手有食物时永远看不到。</li>
     * </ol>
     *
     * <p>现在先按「副手 → 主手 → 快捷栏 → 主背包」定出一个具体的 {@link Item}，
     * 再交给 {@link FarmHotbarSupply#acquire}（它支持副手直达 + 主背包换出）取物；
     * 喂食时使用<b>真正持有食物的那只手</b>的堆叠（副手优先）。</p>
     */
    private static void feedRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        ClientLevel level = player.level() instanceof ClientLevel clientLevel ? clientLevel : null;

        if (level == null)
        {
            return;
        }

        int radius = range(MODE_FEED, PersonalConfig.FarmFeedRunner.RANGE_FEED);
        boolean breedableOnly = PersonalConfig.FarmFeedRunner.FEED_BREEDABLE_ONLY.getBooleanValue();

        // ---- 2026-10-19 实机回归修正：先扫「有没有值得喂的动物」，没有就绝不取物 ----
        //
        // 旧顺序是「先选食物 → acquire → 再扫动物」。周围没有动物时照样每刻把食物换到手上：
        //   · 副手模式：副手账本每刻被 acquire 认领、release 又因为「食物还在手上」保留 →
        //     账本永远不结算，副手里的食物 / 被寄存的盾牌再也不会还原；
        //   · 主手模式：每刻切一次选中格（tick 末尾才还原），玩家看到快捷栏一直在跳。
        // 先扫目标之后，没有目标的那一刻连 acquire 都不会发生。
        AABB box = new AABB(
                player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);

        List<Animal> candidates = level.getEntitiesOfClass(Animal.class, box,
                animal -> feedCandidate(animal, player, breedableOnly));

        if (candidates.isEmpty())
        {
            // 目标刚才还有、这一刻没了 ⇒ 立刻结算本模式留下的账本（不能靠 100 刻闲置兜底）。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_FEED);

            return;
        }

        // ---- 选一种「这些动物真的爱吃」的食物 ----
        Item foodItem = chooseFeedItem(player, candidates);

        if (foodItem == null)
        {
            XtweakLog.once("farmAuto.noFeed", FEATURE_ID, "喂食",
                    "附近有可喂的动物，但手上 / 快捷栏 / 主背包里没有它们爱吃的食物"
                            + "（关着「自动切换快捷栏」时只认两只手已经拿着的；"
                            + "如需从主背包自动换出，请打开「通用」分类的「从背包中取出物品」总开关）");

            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_FEED);

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, foodItem, LEDGER_OWNER_FEED);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            // 食物取不到（没开对应通道 / 手上与可及位置都没有）：这一刻不喂。
            // 按「去诊断化」要求，这里不再逐刻输出日志。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_FEED);

            return;
        }

        try
        {
            // 取物之后食物真正落在哪只手：副手优先（副手模式换出后就在副手）。
            ItemStack feed = player.getOffhandItem().is(foodItem)
                    ? player.getOffhandItem()
                    : player.getMainHandItem();

            List<Class<? extends Animal>> targets = FarmFeedTables.feedTargets(feed);

            if (feed.isEmpty() || targets.isEmpty())
            {
                return;
            }

            // 2026-10-19 审计修正：手里有几份就最多喂几只。
            // 旧实现不封顶：手上只剩 1 份食物、预算却是 6 时，会对 6 只动物各发一次
            // interact（后 5 次是空手 / 食物已空），既白发包又给它们错打 5 秒冷却。
            budget.capToHeldCount(FarmHotbarSupply.heldCount(player, foodItem));

            for (Class<? extends Animal> type : targets)
            {
                if (feedAnimals(level, player, type, feed, radius, breedableOnly, gameMode, budget) == false)
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    /**
     * 这一刻喂哪种食物 —— 优先级：<b>副手 → 主手 → 快捷栏按喂食表顺序 → 主背包按喂食表顺序</b>，
     * 但每一档都要求「这种食物确实能喂附近任意一只候选动物」。
     *
     * <h2>为什么必须按「附近的动物」筛（2026-10-19 实机回归）</h2>
     *
     * <p>旧实现只看「是不是喂食表里的物品」。玩家副手常放金胡萝卜（喂马 / 兔），
     * 附近却是牛 / 猪 / 鸡 ⇒ 仍然把金胡萝卜当成本刻食物，acquire 直接拿副手那份用，
     * 于是永远不去主背包取小麦 —— 现象正是「主手模式不会从背包里切出食物」。
     * 现在先看附近候选动物，只有真能喂到其中一只的食物才会被选中。</p>
     *
     * <p>「自动切换快捷栏」关掉时只认两只手已经拿着的（与其它模式同一语义）；
     * 主背包只在开了「从背包换出物品」时才作为候选（否则取物层也不会去取）。</p>
     */
    private static Item chooseFeedItem(LocalPlayer player, List<Animal> candidates)
    {
        ItemStack offhand = player.getOffhandItem();

        if (FarmFeedTables.isFeedItem(offhand) && canFeedAny(candidates, offhand))
        {
            return offhand.getItem();
        }

        ItemStack held = player.getMainHandItem();

        if (FarmFeedTables.isFeedItem(held) && canFeedAny(candidates, held))
        {
            return held.getItem();
        }

        if (autoSwitchHotbar() == false)
        {
            return null;
        }

        for (Item item : FarmFeedTables.feedItems())
        {
            if (isInHotbar(player, item) && canFeedAny(candidates, item))
            {
                return item;
            }
        }

        if (searchBackpack())
        {
            for (Item item : FarmFeedTables.feedItems())
            {
                if (isInMainInventory(player, item) && canFeedAny(candidates, item))
                {
                    return item;
                }
            }
        }

        return null;
    }

    /** 这些候选动物里，有没有至少一只吃这个物品（按原版 {@code isFood} 判，最权威）。 */
    private static boolean canFeedAny(List<Animal> candidates, ItemStack stack)
    {
        for (Animal animal : candidates)
        {
            try
            {
                if (animal.isFood(stack))
                {
                    return true;
                }
            }
            catch (RuntimeException e)
            {
                // 单个实体的食物判定炸了不能连累整轮
            }
        }

        return false;
    }

    /** 物品版（喂食表候选没有现成堆叠，临时包一个；每刻最多几十次，开销可忽略）。 */
    private static boolean canFeedAny(List<Animal> candidates, Item item)
    {
        return item == null || item == Items.AIR ? false : canFeedAny(candidates, new ItemStack(item));
    }

    /**
     * 两只手加起来有多少个该物品。
     *
     * <p>喂食要判「这一下到底吃掉了一份没有」：{@code handForAction} 在两只手拿着同一种食物时
     * 会优先用副手，所以不能只看主手那一堆的数量变化；按两只手的合计比对才准。
     * （{@code FarmHotbarSupply.heldCount} 是取「任意一只手的堆叠数」、且带创造模式 64 的语义，
     * 拿来做预算封顶合适，拿来做「少没少一份」的比对不合适。）</p>
     */
    private static int countInHands(LocalPlayer player, Item item)
    {
        int total = 0;
        ItemStack main = player.getMainHandItem();

        if (main.is(item))
        {
            total += main.getCount();
        }

        ItemStack off = player.getOffhandItem();

        if (off.is(item))
        {
            total += off.getCount();
        }

        return total;
    }

    // ==================================================================
    // 六之二、自动剪毛（2026-10-17 从自动喂食里拆出来的独立一级功能）
    // ==================================================================

    /**
     * 自动剪毛 ——  {@code 喂食模式.tick()} 里
     * {@code if (holdingShears) { 找 isShearable 的羊、按距离排序、剪第一只 } } 的那一段，
     * 2026-10-17 按用户要求从 {@link #feedRound} 里拆出来，独立成第五个一级功能
     * （{@code XTweakConfigs.Features.AUTO_HARVEST_SHEAR}）。两件事从此互不触发。
     *
     * <p><b>手型与「自动切出剪刀」</b>（用户明确要求，照喂食那条路做，不另发明一套）：</p>
     * <ol>
     *   
     *   <li>两只手都不是剪刀 ⇒ 走与喂食<b>完全相同</b>的取物路径
     *       {@link #acquireForAutoSwitch(LocalPlayer, MultiPlayerGameMode, Item)} + {@code Items.SHEARS}：
     *       由本组自己的「自动切出剪刀」决定要不要在快捷栏里切、由「通用」分类的
     *       「从背包中取出物品」总开关决定要不要从主背包 SWAP 出来
     *       （{@link #beginMode} 已经把 {@link #searchBackpack()} 设好了）。
     *       换出来的剪刀必然在主手，所以这时手型取 {@link InteractionHand#MAIN_HAND}；</li>
     *   
     * </ol>
     *
     * <p>过滤条件里<b>没有</b>「只剪没剪过的」这一层（靠
     * {@code isShearable} 自己为假），本工程同样只用 {@code isShearable} + 触及距离判定。
     * 正因为「剪过一次的羊在羊毛长回来之前 {@code isShearable()} 恒为假」，
     * 本组才刻意不带喂食那个「交互冷却」子设置（理由写在
     * {@link PersonalConfig.FarmShearRunner} 的类注释里）。</p>
     */
    private static void shearRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        ClientLevel level = player.level() instanceof ClientLevel clientLevel ? clientLevel : null;

        if (level == null)
        {
            return;
        }

        int radius = range(MODE_SHEAR, PersonalConfig.FarmShearRunner.RANGE_SHEAR);
        AABB box = new AABB(
                player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);

        // ---- 2026-10-19 实机回归修正：先扫羊，再决定要不要拿剪刀 ----
        //
        // 旧顺序是「先 acquire 剪刀 → 再扫羊」。周围没有可剪的羊时照样每刻取剪：
        //   · 副手模式：剪刀账本每刻被 acquire 认领、release 又因为「剪刀还在手上」保留 →
        //     账本永远不结算，副手里的剪刀 / 被寄存的盾牌再也不会还原；
        //   · 主手模式：每刻把选中格切到剪刀、tick 末尾再切回 —— 玩家看到的就是
        //     「哪怕周围没有羊也一直在切剪刀」。
        // 先扫目标之后，没有目标的那一刻连 acquire 都不会发生。
        List<Sheep> found = level.getEntitiesOfClass(Sheep.class, box,
                sheep -> sheep.isAlive() && FarmFeedTables.isShearable(sheep)
                        && player.isWithinEntityInteractionRange(sheep, ENTITY_REACH_PADDING));

        if (found.isEmpty())
        {
            // 目标刚才还有、这一刻没了 ⇒ 立刻结算本模式留下的账本（不能靠 100 刻闲置兜底）。
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_SHEAR);

            return;
        }

        found.sort(Comparator.comparingDouble(sheep -> sheep.distanceToSqr(player)));

        boolean needAcquire = shearsHand(player) == null;

        if (needAcquire)
        {
            int result = acquireForAutoSwitch(player, gameMode, Items.SHEARS, LEDGER_OWNER_SHEAR);

            if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
            {
                // 与喂食那条路相同：这一刻只换出、动作留到下一刻，
                // 并且本刻后面的功能一律不跑（见 runRound 的注释）。
                abortRestOfTick = true;

                return;
            }

            if (result == FarmHotbarSupply.RESULT_MISSING)
            {
                XtweakLog.once("farmAuto.noShears", FEATURE_ID, "剪毛",
                        "快捷栏里没有剪刀，本功能的「自动剪毛」不会做任何事");

                // 有羊但拿不到剪刀 ⇒ 尽快收掉上一刻可能留下的账本。
                FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_SHEAR);

                return;
            }
        }

        // 注意 try 从「已经拿到剪刀之后」开始：只要这一刻真的换过槽 / 换过背包，
        // finally 里的 release 就一定会把账收尾（哪怕扫描到的羊在这一刻已经被剪完）。
        try
        {
            InteractionHand hand = shearsHand(player);

            if (hand == null)
            {
                // 理论上到不了这里（acquire 成功后剪刀必在主手）；真到了也不能空手右键，
                // 直接交给 finally 收尾。
                return;
            }

            for (Sheep sheep : found)
            {
                if (budget.take() == false)
                {
                    return;
                }

                gameMode.interact(player, sheep, hand);

                if (budget.isEmpty())
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    /**
     * <b>本刻动作该用哪只手</b>（2026-10-19 新增）。
     *
     * <p>用户要求农夫 / 喂食 / 剪毛「做成类似客户端收割的副手切换和交互」。
     * 规则：</p>
     * <ol>
     *   <li>开着本功能的「用副手交互」<b>且副手确实拿着目标物品</b> ⇒ {@code OFF_HAND}；</li>
     *   <li>否则退回 {@code MAIN_HAND}（旧行为，保证任何情况下都能干活）。</li>
     * </ol>
     *
     * <p>这条判据是「副手真的拿到了」而不是「配置开着」：副手换装是一次容器点击，
     * 服务端可能拒绝；此时副手其实没东西，若还硬走副手就会「动作发出去了但什么都没发生」。
     * 用 {@code player.getOffhandItem()} 的实际内容判定最可靠。</p>
     *
     * @param player 玩家
     * @param wanted 本刻想用副手操作的目标物品（可为 {@code null} = 不校验身份）
     */
    private static InteractionHand handForAction(LocalPlayer player, net.minecraft.world.item.Item wanted)
    {
        if (player == null)
        {
            return InteractionHand.MAIN_HAND;
        }

        ItemStack offhand = player.getOffhandItem();

        // ---- 2026-10-19 修正：副手真的拿着目标物品时，无论「交互手」选的哪种都走副手 ----
        //
        // 【为什么必须放最前】FarmHotbarSupply.acquire 的「已经拿在手上」判据是
        // <b>两只手都查</b>（副手有目标物品就直接返回 RESULT_HELD，不再动手换）。
        // 而这里旧代码一见「交互手 = 主手」就无条件返回 MAIN_HAND，两边口径不一致：
        // 副手放着骨粉 + 交互手选主手 ⇒ 催熟拿到 HELD ⇒ 却用主手（可能是锄头）右键
        // ⇒ 服务端判定「手上不是骨粉」⇒ 每刻空挥，骨粉永远用不掉。
        // shearsHand / rodHand 一直是「两只手都查」，这里补齐成同一口径。
        if (wanted != null && offhand.is(wanted))
        {
            return InteractionHand.OFF_HAND;
        }

        if (FarmHotbarSupply.useOffhandMode() == false)
        {
            return InteractionHand.MAIN_HAND;
        }

        if (offhand.isEmpty())
        {
            return InteractionHand.MAIN_HAND;
        }

        // 走到这里：副手有东西但不是目标物品（wanted != null 的情形上面已经排除了
        // 「副手正好拿着目标」），那就只能主手。
        if (wanted != null)
        {
            return InteractionHand.MAIN_HAND;
        }

        return InteractionHand.OFF_HAND;
    }

    /**
     * 主手 / 副手里哪一只手是剪刀（两只手都不是 ⇒ {@code null}）。
     *
     * <p>主手优先，与拆分类之前 {@code isShears(mainHand) ? MAIN_HAND : OFF_HAND} 的取法一致。</p>
     */
    private static InteractionHand shearsHand(LocalPlayer player)
    {
        if (player == null)
        {
            return null;
        }

        // 2026-10-19：副手模式下优先副手（主手全程不动，工具不会被顶掉）。
        if (FarmHotbarSupply.useOffhandMode() && FarmFeedTables.isShears(player.getOffhandItem()))
        {
            return InteractionHand.OFF_HAND;
        }

        if (FarmFeedTables.isShears(player.getMainHandItem()))
        {
            return InteractionHand.MAIN_HAND;
        }

        if (FarmFeedTables.isShears(player.getOffhandItem()))
        {
            return InteractionHand.OFF_HAND;
        }

        return null;
    }

    /**
     * 主手 / 副手里哪一只手拿着鱼竿（两只手都不是 ⇒ {@code null}）。<b>2026-10-18 ② 新增</b>。
     *
     * <p>{@link #fishingRound} 开头的「没竿就别空手抛」闸门用它。<b>副手拿竿也算拿着竿</b>：
     * 原版 {@code MultiPlayerGameMode.useItem} 用的是传入的那只手，
     * 所以 {@link #useRod} 会按这里返回的手发，而不是把「副手有竿」当成「没竿」白白停掉自动钓鱼。</p>
     *
     * <p>主手优先，与 {@link #shearsHand} 的取法一致。</p>
     */
    private static InteractionHand rodHand(LocalPlayer player)
    {
        if (player == null)
        {
            return null;
        }

        if (FarmFeedTables.isFishingRod(player.getMainHandItem()))
        {
            return InteractionHand.MAIN_HAND;
        }

        if (FarmFeedTables.isFishingRod(player.getOffhandItem()))
        {
            return InteractionHand.OFF_HAND;
        }

        return null;
    }

    /**
     * 物品 id（{@code minecraft:fishing_rod}），空栈返回 {@code air}。
     *
     * <p>2026-10-18 ②：{@code fishingRound} 的「没竿」日志要用它说清两只手各拿着什么。</p>
     */
    private static String itemId(ItemStack stack)
    {
        return stack == null || stack.isEmpty() ? "air" : stack.getItem().toString();
    }

    /**
     * 喂一个动物类里的所有可喂目标。
     *
     * @return false 表示「本刻的预算用完 / 该退出了」
     */
    private static <T extends Animal> boolean feedAnimals(ClientLevel level, LocalPlayer player, Class<T> type,
            ItemStack feed, int radius, boolean breedableOnly, MultiPlayerGameMode gameMode, Budget budget)
    {
        // 先记下「这一刻喂的是什么物品」：堆叠喂空之后 {@code feed.getItem()} 会变成 air，
        // 后面按它数两只手还剩多少就用不了了。
        Item food = feed.getItem();

        AABB box = new AABB(
                player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);

        List<T> found = level.getEntitiesOfClass(type, box,
                animal -> acceptsFeed(animal, player, feed, breedableOnly));

        // 也按距离排序（Comparator.comparingDouble(e -> e.squaredDistanceTo(player))）
        found.sort(Comparator.comparingDouble(animal -> animal.distanceToSqr(player)));

        for (T animal : found)
        {
            // 食物在循环中途喂完了：后面的目标不再喂（空手 interact 只会白发包、白记冷却）。
            if (player.isCreative() == false && countInHands(player, food) <= 0)
            {
                return false;
            }

            if (budget.take() == false)
            {
                return false;
            }

            // 2026-10-19 审计修正：手型必须按「这一刻在喂的食物」判（原来传 null =
            // 不校验身份 ⇒ 副手有东西就用副手物品去 interact，服务端判定「不是食物」⇒ 静默不喂）。
            int before = countInHands(player, food);
            gameMode.interact(player, animal, handForAction(player, food));

            // ---- 2026-10-19 审计修正：只有「真的喂成功」才记冷却 ----
            //
            // 旧实现无条件 markFed：食物在循环里喂完后，后面几只动物拿到的是空手 interact，
            // 却照样被记 5 秒冷却 —— 玩家看到的是「明明还有一堆食物、动物却整齐地不吃」。
            // 判据用「两只手合计有没有变少」（本地预测会扣掉吃掉的那一份）；
            // 创造模式不扣物品，所以按成功处理（acceptsFeed 已经按原版 isFood 复核过）。
            boolean fed = player.isCreative() || countInHands(player, food) < before;

            if (fed)
            {
                markFed(animal);
            }

            if (budget.isEmpty())
            {
                return false;
            }
        }

        return true;
    }

    /**
     * 这只动物现在值不值得喂。
     *
     * <ul>
     *   
     *   <li><b>冷却</b>：{@link #feedOnCooldown}，对应那张 {@code INTERACT_COOLDOWN} 表；</li>
     *   <li><b>交互距离</b>：服务端 {@code handleInteract} 用
     *       {@code isWithinEntityInteractionRange(entity, 3.0)} 拒绝越界交互，
     *       这里用同一个谓词（不满足就是「白喂」：客户端预测会喂上，服务端当没发生）；</li>
     *   <li><b>{@code isFood} 复核</b>：1.21.11 所有 {@code Animal.isFood} 都委托给
     *       {@code ItemTags.*_FOOD} 数据标签（javap 实测），是原版权威判定。
     *       喂食表里过时的行到这一步会被过滤掉，结果只是「不触发」，不会浪费食物；</li>
     *   <li><b>只喂能繁殖</b>（子设置，默认开）：跳过已经在恋爱中的动物。</li>
     * </ul>
     */
    private static <T extends Animal> boolean acceptsFeed(T animal, LocalPlayer player, ItemStack feed,
            boolean breedableOnly)
    {
        // 2026-10-19：先做「和食物无关」的候选过滤，再问它吃不吃这一种。
        // 拆成 feedCandidate() 是为了让取物之前能先扫一遍「附近有没有值得喂的动物」。
        if (feedCandidate(animal, player, breedableOnly) == false)
        {
            return false;
        }

        try
        {
            return animal.isFood(feed);
        }
        catch (RuntimeException e)
        {
            return false;
        }
    }

    /**
     * 这只动物是不是「本刻值得喂的候选」—— <b>与具体食物无关</b>的过滤。
     *
     * <p>喂食的取物顺序是「先扫候选动物 → 再选一种它们爱吃的食物 → 才 acquire」，
     * 所以距离 / 冷却 / 是否幼年 / 是否已在恋爱这些判断必须先单独成一份，
     * 扫描阶段与真正的 {@code isFood} 复核阶段共用同一套口径。</p>
     */
    private static boolean feedCandidate(Animal animal, LocalPlayer player, boolean breedableOnly)
    {
        if (animal.isRemoved() || animal.isAlive() == false)
        {
            return false;
        }

        if (FarmFeedTables.canBreed(animal) == false)
        {
            return false;
        }

        if (player.isWithinEntityInteractionRange(animal, ENTITY_REACH_PADDING) == false)
        {
            return false;
        }

        if (feedOnCooldown(animal))
        {
            return false;
        }

        if (breedableOnly && FarmFeedTables.isInLove(animal))
        {
            return false;
        }

        return true;
    }

    /**
     *  {@code coolDown}（秒 → tick）的同款冷却表。
     *
     * <p>用 {@link FarmHotbarSupply#ticks()} 这个 tick 时钟而不是
     * {@code System.currentTimeMillis()}（的做法）—— 单机暂停 / 卡顿时 tick 时钟更准，
     * 而且与钓鱼的重抛间隔共用同一个时钟。</p>
     */
    private static boolean feedOnCooldown(Entity animal)
    {
        UUID id = animal.getUUID();
        Long until = FEED_COOLDOWN_UNTIL.get(id);

        if (until == null)
        {
            return false;
        }

        if (FarmHotbarSupply.ticks() >= until)
        {
            FEED_COOLDOWN_UNTIL.remove(id);

            return false;
        }

        return true;
    }

    private static void markFed(Entity animal)
    {
        int seconds = Mth.clamp(PersonalConfig.FarmFeedRunner.FEED_COOLDOWN.getIntegerValue(), 1, 60);

        // 每 5 秒会 removeIf 清一次过期条目，本工程在同一个地方做
        if (FEED_COOLDOWN_UNTIL.size() > 64)
        {
            long now = FarmHotbarSupply.ticks();
            FEED_COOLDOWN_UNTIL.entrySet().removeIf(entry -> now >= entry.getValue());
        }

        FEED_COOLDOWN_UNTIL.put(animal.getUUID(), FarmHotbarSupply.ticks() + seconds * 20L);
    }

    // ==================================================================
    // 七、自动钓鱼
    // ==================================================================

    /**
     * 自动钓鱼 —— 一刻动作。
     *
     * <h2>流程</h2>
     * <pre>
     * 环境闸门（天气 / 维度）
     *   → 选竿（保竿 / 多杆自动切换）
     *   → [欠着的连续收竿]
     *   → [已咬钩：等「咬钩后收竿延迟」再收]
     *   → [没有浮标 ⇒ 抛竿]
     *   → [持续模式：浮标不在钓鱼流体里就收竿]
     *   → [只在开阔水域：不满足就收竿并推迟重抛]
     *   → 咬钩判定（ENTITY：读浮标同步状态 → 降级 MOTION
     *                 MOTION：稳定期 → 锁基线 → 水平 + 下沉阈值）
     * </pre>
     *
     * <h2>咬钩判定与重抛节奏</h2>
     *
     * <p>把三个常量做成了配置项
     * （{@code STABLE_DELAY} / {@code HORIZONTAL_THRESHOLD} / {@code DEPTH_THRESHOLD}），
     * 所以<b>判定方式选 MOTION 时</b>：
     * 浮标落水 30 刻后才判、水平位移 &lt; 0.01 且相对基线下沉 &gt; 0.06 才算咬钩、
     * 收竿后等 {@code CAST_DELAY}（默认 10 刻）再抛下一竿。</p>
     *
     * <p>{@code ENTITY} 档（<b>默认</b>）把「怎么判咬钩」换成读浮标本体同步下来的
     * {@code biting} 状态（见 {@link #isFishBitingByEntity}），
     * 上面那三个阈值只在 MOTION 档与降级路径里生效。</p>
     *
     * <h2>钓鱼这一组包含的子项</h2>
     *
     * <p>保竿 / 多杆自动切换、持续模式、开放水域检测（以及「只在开阔水域」）、钓鱼流体、
     * 重抛随机幅度、收竿延迟与连续收竿次数、自动转动视角、手臂摆动、钓到东西的提示、
     * 天气与维度过滤。各项说明见
     * {@link PersonalConfig.FarmFishingRunner} 的类注释。</p>
     */
    private static void fishingRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        // ---- 1) 环境闸门：只在指定天气 / 维度才钓（用户点名要的两项）----
        if (fishingEnvAllowed(player) == false)
        {
            resetFishingState();

            return;
        }

        long now = FarmHotbarSupply.ticks();

        // ---- 2) 自动转动视角：到点了先把视角还给玩家 ----
        if (turnActive && now >= turnUntil)
        {
            cancelTurn();
        }

        // ---- 2.5) 2026-10-18 ②：主手 / 副手都不是鱼竿时，绝不空手抛竿 ----
        //
        // 旧行为的毛病：手上没有鱼竿时，这一段照样每刻走到「没有浮标 ⇒ useRod」，
        // useRod 对一只空手 useItem 什么都不发生，于是变成「一直空抛、一直没浮标、再空抛」，
        // 玩家只看到手臂一直挥、什么也没发生，还要等到 10 秒冷却才偶尔出一条「快捷栏里没有鱼竿」。
        //
        // 现在：两只手都不是鱼竿时，先走既有的换手逻辑（只在「自动切换快捷栏」打开时才会去换）；
        // 换不来就<b>本刻直接返回</b>，并用 once 日志说清楚原因，不再重复空抛。
        // 注意「副手拿竿」也算拿着竿（useRod 会按实际拿竿的那只手 useItem）。
        if (rodHand(player) == null)
        {
            // 关着「自动切换快捷栏」时不该去动快捷栏，直接按「没竿」处理。
            int fetched = autoSwitchHotbar()
                    ? acquireForAutoSwitch(player, gameMode, stack -> FarmFeedTables.isFishingRod(stack))
                    : FarmHotbarSupply.RESULT_MISSING;

            if (fetched == FarmHotbarSupply.RESULT_PENDING_SWAP)
            {
                // 这一刻只做了「从背包换出鱼竿」，动作留到下一刻（与其它功能同一套记账）。
                abortRestOfTick = true;

                return;
            }

            if (rodHand(player) == null)
            {
                XtweakLog.once("autoharvest.noRod", FEATURE_ID, "钓鱼",
                        "主手（{}）与副手（{}）都不是鱼竿，快捷栏里也没有换得出来的鱼竿 —— "
                                + "本刻不抛竿（不会再出现「空手一直抛」）；"
                                + "想让它自动换手，请打开「自动切换快捷栏」",
                        itemId(player.getMainHandItem()), itemId(player.getOffhandItem()));
                warnedNoRod = true;
                resetFishingState();

                return;
            }
        }

        // ---- 3) 选竿：保竿（断裂保护）与多杆自动切换都落在「谓词排不排除快坏的竿」上 ----
        boolean durableOnly = PersonalConfig.FarmFishingRunner.KEEP_ROD_ALIVE.getBooleanValue()
                || PersonalConfig.FarmFishingRunner.MULTI_ROD.getBooleanValue();

        int result = acquireForAutoSwitch(player, gameMode,
                stack -> FarmFeedTables.isFishingRod(stack)
                        && (durableOnly == false || stack.getMaxDamage() - stack.getDamageValue() > 1));

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            if (warnedNoRod == false)
            {
                warnedNoRod = true;
                XtweakLog.debug(FEATURE_ID, "钓鱼",
                        "快捷栏里没有（还能用的）鱼竿，本功能的「自动钓鱼」不会做任何事");
            }

            resetFishingState();

            return;
        }

        // 2026-10-18 ②：从「没竿」恢复成「有竿」时提示一次（不再刷屏，走 once 键）。
        if (warnedNoRod)
        {
            warnedNoRod = false;
            XtweakLog.once("autoharvest.rodBack", FEATURE_ID, "钓鱼",
                    "手上又有鱼竿了（主手 {} / 副手 {}），自动钓鱼恢复抛竿",
                    itemId(player.getMainHandItem()), itemId(player.getOffhandItem()));
        }

        try
        {
            // ---- 4) 还欠着的「连续收竿次数」（预算不够就下一刻再补）----
            if (reelInLeft > 0)
            {
                if (now >= reelInNextAt && budget.take())
                {
                    useRod(player, gameMode);
                    reelInLeft--;
                    reelInNextAt = now;

                    if (reelInLeft <= 0)
                    {
                        afterReel(now);
                    }
                }

                return;
            }

            FishingHook hook = player.fishing;

            // ---- 5) 已经咬过钩：等「咬钩后收竿延迟」再收 ----
            if (fishBitesAt != 0L)
            {
                if (now >= fishBitesAt + fishingReelInDelay())
                {
                    beginReel(player, gameMode, hook, budget, now);
                }

                return;
            }

            if (hook == null || hook.isRemoved())
            {
                // ---- 6) 没有浮标 ⇒ 抛竿；用最小间隔兜底，避免「服务端拒了 useItem」时每刻发包 ----
                if (now >= fishRecastAt && budget.take())
                {
                    useRod(player, gameMode);
                    fishRecastAt = now + FISHING_MIN_GAP_TICKS;
                }

                clearBobberState();

                return;
            }

            // ---- 7) 持续模式：浮标不在「钓鱼流体」里就收竿重来 ----
            if (PersonalConfig.FarmFishingRunner.PERSISTENT_MODE.getBooleanValue() && now >= persistentCheckAt)
            {
                persistentCheckAt = now + PERSISTENT_CHECK_INTERVAL_TICKS;

                if (isFishingFluid(player, hook.blockPosition()) == false)
                {
                    useRod(player, gameMode);
                    fishRecastAt = now + FISHING_MIN_GAP_TICKS;
                    clearBobberState();

                    return;
                }
            }

            // ---- 8) 只在开阔水域（用户点名要的；本实现是硬拦截，不只是提示）----
            if (PersonalConfig.FarmFishingRunner.OPEN_WATER_ONLY.getBooleanValue()
                    && isOpenWater(player, hook) == false)
            {
                if (warnedOpenWater == false)
                {
                    warnedOpenWater = true;
                    XtweakLog.debug(FEATURE_ID, "钓鱼",
                            "「只在开阔水域」已打开，但浮标附近不是开阔水域 —— 已收竿并把下一次抛竿推迟 {} 刻。"
                                    + "岸边 / 有睡莲 / 有水草的位置都可能被判成不开放",
                            OPEN_WATER_RETRY_TICKS);
                }

                useRod(player, gameMode);
                fishRecastAt = now + OPEN_WATER_RETRY_TICKS;
                clearBobberState();

                return;
            }

            // ---- 9) 咬钩判定（两种判定方式；阈值全部可调，默认值 = 常量）----
            boolean entityMode = fishingDetectionMode() == ConfigEnums.FarmFishingDetection.ENTITY;

            // 9a) 实体检测（默认档）：读浮标本体同步下来的咬钩状态，
            //     javap 证据与「咬钩窗口 20~40 刻」的推导见 mixin/FishingHookAccessor。
            //     它不依赖稳定期、也不依赖两个阈值 —— 服务端说咬了就是咬了。
            //     ⚠ 这里刻意<b>不</b>退回位置判定去补一刀：实体检测档下 MOTION 那一刀正好是
            //     「浮标被咬得往下沉」本身，补上去等于把默认档变成了两个判定的并集、
            //     把误判重新引回来。真正需要位置判定时请显式选 MOTION 档。
            if (entityMode)
            {
                // 「读不到状态」的降级只在<b>注入失效</b>时发生（见 bitingAccessorAvailable）：
                // 那时本档整体按 MOTION 档处理，并已在日志里说明过一次。
                boolean biting = bitingAccessorAvailable() && isFishBitingByEntity(hook);

                if (biting)
                {
                    fishBitesAt = now;
                    lastBiteAt = now;

                    // 「咬钩后收竿延迟」填 0（默认）= 当刻就收，与重构前相同
                    if (fishingReelInDelay() <= 0)
                    {
                        beginReel(player, gameMode, hook, budget, now);
                    }

                    return;
                }

                // 注入可用 ⇒ 判定结果就是「没咬钩」：基线不再有意义，等下一刻即可。
                // （拿不到浮标时上面那一行就是 false，于是整档落到下面的 MOTION 路径上。）
                if (bitingAccessorAvailable())
                {
                    return;
                }
            }

            // 9b) 位置 / 下沉检测（原来的实现，逐字未动）：
            //     MOTION 档走这里，ENTITY 档「注入失效」的降级也走这里。
            if (bobberSpawnTime == 0L)
            {
                bobberSpawnTime = now;
                prevHookY = hook.getY();
            }

            if (now >= bobberSpawnTime + fishingStableDelay())
            {
                // 稳定期结束 ⇒ 锁定基线（baselineY 为 NaN 时取当前 Y）
                if (Double.isNaN(baselineY))
                {
                    baselineY = hook.getY();
                }

                if (isFishBitingByMotion(hook, baselineY))
                {
                    fishBitesAt = now;
                    lastBiteAt = now;

                    // 「咬钩后收竿延迟」填 0（默认）= 当刻就收，与重构前相同
                    if (fishingReelInDelay() <= 0)
                    {
                        beginReel(player, gameMode, hook, budget, now);
                    }
                }
            }
            else if (Double.isNaN(baselineY) || hook.getY() < baselineY)
            {
                // 稳定期内持续取最低点（baselineY 为 NaN 或浮标更低就更新）
                if (Double.isNaN(prevHookY) || hook.getY() < prevHookY)
                {
                    baselineY = hook.getY();
                }
            }

            prevHookY = hook.getY();
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    /** 用一次鱼竿 —— 可选摆臂 + 原版客户端 useItem。 */
    private static void useRod(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        // 2026-10-18 ②：按「实际拿竿的那只手」发；两只手都没竿就什么都不做
        // （正常流程走不到这里 —— fishingRound 开头的闸门已经拦住了空手）。
        InteractionHand hand = rodHand(player);

        if (hand == null)
        {
            return;
        }

        if (PersonalConfig.FarmFishingRunner.ARM_SWING.getBooleanValue())
        {
            player.swing(hand, true);
        }

        gameMode.useItem(player, hand);
    }

    /**
     * 开始收竿：浮标还在的时候做一次开放水域检测、
     * 可选转视角，然后连续用竿 {@code REEL_IN_COUNT} 次（受这一刻的动作预算限制）。
     */
    private static void beginReel(LocalPlayer player, MultiPlayerGameMode gameMode, FishingHook hook,
            Budget budget, long now)
    {
        int count = Mth.clamp(PersonalConfig.FarmFishingRunner.REEL_IN_COUNT.getIntegerValue(), 1, 5);
        int done = 0;

        while (done < count && budget.take())
        {
            useRod(player, gameMode);
            done++;
        }

        if (done <= 0)
        {
            // 这一刻的预算被别人用掉了：什么都不改，下一刻还会再进来
            return;
        }

        // 收竿这一刻浮标还在，正好做开放水域检测
        if (hook != null && PersonalConfig.FarmFishingRunner.OPEN_WATER_DETECT.getBooleanValue())
        {
            notifyOpenWater(player, hook);
        }

        armTurn(player, hook, now);

        fishBitesAt = 0L;
        reelInLeft = count - done;
        reelInNextAt = now;
        fishCaught++;
        notifyFishing(player, "自动钓鱼：已钓到 " + fishCaught + " 条（连续收竿还剩 " + reelInLeft + " 次）");

        if (reelInLeft <= 0)
        {
            afterReel(now);
        }
    }

    /** 收竿动作全部做完：按「收竿后重抛延迟」（可带随机幅度）安排下一竿。 */
    private static void afterReel(long now)
    {
        fishRecastAt = now + Math.max(FISHING_MIN_GAP_TICKS, recastDelayTicks());
    }

    /** 浮标状态（出水时刻 / 基线）清零，但<b>不动</b>收竿记账。 */
    private static void clearBobberState()
    {
        bobberSpawnTime = 0L;
        prevHookY = Double.NaN;
        baselineY = Double.NaN;
    }

    /** 「咬钩后收竿延迟」（ tick）—— 默认 0 = 当刻收。 */
    private static int fishingReelInDelay()
    {
        return Mth.clamp(PersonalConfig.FarmFishingRunner.REEL_IN_DELAY.getIntegerValue(), 0, 100);
    }

    /** 「浮标稳定期」（ tick）—— 常量，默认 30。 */
    private static int fishingStableDelay()
    {
        return Mth.clamp(PersonalConfig.FarmFishingRunner.STABLE_DELAY.getIntegerValue(), 0, 100);
    }

    /**
     * 「收竿后重抛延迟」的实际刻数 —— 先把配置钳到 0~100，再按
     * {@code RECAST_RANDOM_PERCENT} 加一个 ±N% 的随机量。
     */
    private static int recastDelayTicks()
    {
        int base = Mth.clamp(PersonalConfig.FarmFishingRunner.CAST_DELAY.getIntegerValue(), 0, 100);
        int percent = Mth.clamp(PersonalConfig.FarmFishingRunner.RECAST_RANDOM_PERCENT.getIntegerValue(), 0, 100);

        if (percent <= 0 || base <= 0)
        {
            return base;
        }

        double ratio = percent * 0.01D;
        double offset = (Math.random() * 2.0D - 1.0D) * ratio;

        return Math.max(0, (int) Math.round(base * (1.0D + offset)));
    }

    // ------------------------------------------------------------------
    // 钓鱼 · 环境过滤（用户点名要的「只在雨天 / 雷雨」「只在特定维度」）
    // ------------------------------------------------------------------

    /**
     * 当前环境允不允许钓鱼 —— 天气与维度两项过滤（都不限时恒为 true）。
     *
     * <p>判据全是原版已经同步到客户端的字段：{@code Level.isRaining()} /
     * {@code Level.isThundering()} / {@code Level.dimension()}（javap 实测 1.21.11 都在）。</p>
     */
    private static boolean fishingEnvAllowed(LocalPlayer player)
    {
        Level level = player.level();

        ConfigEnums.FarmFishingDimension dimension =
                (ConfigEnums.FarmFishingDimension) PersonalConfig.FarmFishingRunner.DIMENSION.getOptionListValue();

        boolean dimensionOk;

        if (dimension == ConfigEnums.FarmFishingDimension.OVERWORLD)
        {
            dimensionOk = level.dimension().equals(Level.OVERWORLD);
        }
        else if (dimension == ConfigEnums.FarmFishingDimension.NETHER)
        {
            dimensionOk = level.dimension().equals(Level.NETHER);
        }
        else if (dimension == ConfigEnums.FarmFishingDimension.END)
        {
            dimensionOk = level.dimension().equals(Level.END);
        }
        else
        {
            dimensionOk = true;
        }

        ConfigEnums.FarmFishingWeather weather =
                (ConfigEnums.FarmFishingWeather) PersonalConfig.FarmFishingRunner.WEATHER.getOptionListValue();

        boolean weatherOk;

        if (weather == ConfigEnums.FarmFishingWeather.THUNDER)
        {
            weatherOk = level.isThundering();
        }
        else if (weather == ConfigEnums.FarmFishingWeather.RAIN)
        {
            weatherOk = level.isRaining();
        }
        else
        {
            weatherOk = true;
        }

        boolean ok = dimensionOk && weatherOk;

        if (ok == false && warnedFishingFilter == false)
        {
            warnedFishingFilter = true;
            XtweakLog.debug(FEATURE_ID, "钓鱼",
                    "「只在特定天气 / 维度钓鱼」的条件当前不满足（维度 {}，下雨 {}，雷雨 {}），自动钓鱼已停止抛竿",
                    level.dimension().identifier(), level.isRaining(), level.isThundering());
        }

        return ok;
    }

    // ------------------------------------------------------------------
    // 钓鱼 · 钓鱼流体与开放水域
    // ------------------------------------------------------------------

    /** 配置项 {@code FLUID} 的出厂默认值。 */
    private static final String DEFAULT_FISHING_FLUID = "minecraft:water";

    /**
     * 某个方块位置的流体是不是配置里那一种。
     *
     * <p>比较的是「源流体」（{@code FlowingFluid.getSource()}），所以流动的水与静止的水算同一种。
     * ID 解析失败就退回 {@code minecraft:water} 并提示一次。</p>
     */
    private static boolean isFishingFluid(LocalPlayer player, BlockPos pos)
    {
        FluidState state = player.level().getFluidState(pos);
        Fluid fluid = state.getType();
        Fluid source = fluid instanceof FlowingFluid ? ((FlowingFluid) fluid).getSource() : fluid;

        String want = PersonalConfig.FarmFishingRunner.FLUID.getStringValue();

        if (want == null || want.equals(DEFAULT_FISHING_FLUID))
        {
            return source == Fluids.WATER;
        }

        Identifier id = Identifier.tryParse(want);

        if (id == null)
        {
            if (warnedFishingFluid == false)
            {
                warnedFishingFluid = true;
                XtweakLog.debug(FEATURE_ID, "钓鱼",
                        "「钓鱼流体」填的不是合法 ID（{}），已退回 {}", want, DEFAULT_FISHING_FLUID);
            }

            return source == Fluids.WATER;
        }

        return BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.WATER) == source;
    }

    /**
     * 浮标是不是在「开阔水域」。
     *
     * <p>原版规则（1.16+）：浮标周围那块 5×5×5 的区域里，每一层水平面要么全是钓鱼流体、
     * 要么全是空气 / 睡莲，才会出宝藏战利品。水平半宽固定成 2；本工程把它做成配置项
     * {@code RANGE_FISHING}（默认 2），所以不调的时候判定完全相同。</p>
     */
    private static boolean isOpenWater(LocalPlayer player, FishingHook hook)
    {
        BlockPos center = hook.blockPosition();
        int r = range(MODE_FISHING, PersonalConfig.FarmFishingRunner.RANGE_FISHING);

        for (int dy = -2; dy <= 2; ++dy)
        {
            if (isOpenWaterLayer(player, center, r, dy) == false)
            {
                return false;
            }
        }

        return true;
    }

    private static boolean isOpenWaterLayer(LocalPlayer player, BlockPos center, int r, int dy)
    {
        return openWaterLayerAll(player, center, r, dy, true)
                || openWaterLayerAll(player, center, r, dy, false);
    }

    /** 某一层是不是「整层都是钓鱼流体」（{@code fluid = true}）或「整层都是空气 / 睡莲」。 */
    private static boolean openWaterLayerAll(LocalPlayer player, BlockPos center, int r, int dy, boolean fluid)
    {
        for (int dx = -r; dx <= r; ++dx)
        {
            for (int dz = -r; dz <= r; ++dz)
            {
                BlockPos pos = center.offset(dx, dy, dz);

                if (fluid)
                {
                    if (isFishingFluid(player, pos) == false)
                    {
                        return false;
                    }
                }
                else
                {
                    BlockState state = player.level().getBlockState(pos);

                    if (state.isAir() == false && state.getBlock() != Blocks.LILY_PAD)
                    {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    /** 开放水域状态变化时提示一次（只在状态翻转时提示，避免刷屏）。 */
    private static void notifyOpenWater(LocalPlayer player, FishingHook hook)
    {
        boolean open = isOpenWater(player, hook);

        if (lastOpenWater != null && lastOpenWater.booleanValue() == open)
        {
            return;
        }

        lastOpenWater = Boolean.valueOf(open);
        notifyFishing(player, open
                ? "自动钓鱼：当前是开阔水域（能钓到宝藏战利品）"
                : "自动钓鱼：当前不是开阔水域（钓得到鱼，但钓不到宝藏战利品）");
    }

    /** 统计提示：钓到多少条、距上次咬钩多久（走动作栏提示那一套）。 */
    private static void notifyFishing(LocalPlayer player, String text)
    {
        ConfigEnums.FarmFishingNotify mode =
                (ConfigEnums.FarmFishingNotify) PersonalConfig.FarmFishingRunner.NOTIFY.getOptionListValue();

        if (mode == null || mode == ConfigEnums.FarmFishingNotify.OFF)
        {
            return;
        }

        boolean actionBar = mode == ConfigEnums.FarmFishingNotify.ACTIONBAR;

        player.displayClientMessage(Component.literal(text), actionBar);
    }

    /**
     * 「自动转动视角」：记住玩家原来的视角，朝浮标方向转（最多 {@code TURN_ANGLE} 度），
     * 并记下 {@code TURN_DURATION} 刻之后还原。
     *
     * <p>纯本地视角改动 —— 不发包、不改移动。{@code TURN_DURATION} 填 0 表示不还原（不推荐），
     * 这也是它默认关的原因。</p>
     */
    private static void armTurn(LocalPlayer player, FishingHook hook, long now)
    {
        if (hook == null
                || turnActive
                || PersonalConfig.FarmFishingRunner.AUTO_TURN_VIEW.getBooleanValue() == false)
        {
            return;
        }

        float maxAngle = (float) Mth.clamp(
                PersonalConfig.FarmFishingRunner.TURN_ANGLE.getIntegerValue(), 0, 180);
        int duration = Mth.clamp(PersonalConfig.FarmFishingRunner.TURN_DURATION.getIntegerValue(), 0, 200);

        savedYaw = player.getYRot();
        savedPitch = player.getXRot();

        double dx = hook.getX() - player.getX();
        double dy = hook.getY() - player.getEyeY();
        double dz = hook.getZ() - player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(Mth.atan2(dy, horizontal) * (180.0D / Math.PI)));

        player.setYRot(savedYaw + Mth.clamp(Mth.wrapDegrees(targetYaw - savedYaw), -maxAngle, maxAngle));
        player.setXRot(Mth.clamp(savedPitch + Mth.wrapDegrees(targetPitch - savedPitch), -90.0F, 90.0F));

        turnActive = true;
        turnUntil = duration <= 0 ? Long.MAX_VALUE : now + duration;
    }

    /**
     * 当前配置的咬钩判定方式 —— 配置坏了（{@code null}）时按<b>实体检测</b>处理，
     * 与出厂默认值一致；实体检测读不到状态时会自己降级成位置判定，所以这个兜底是安全的。
     */
    private static ConfigEnums.FarmFishingDetection fishingDetectionMode()
    {
        Object value = PersonalConfig.FarmFishingRunner.DETECTION_MODE.getOptionListValue();

        return value instanceof ConfigEnums.FarmFishingDetection
                ? (ConfigEnums.FarmFishingDetection) value
                : ConfigEnums.FarmFishingDetection.ENTITY;
    }

    /**
     * 实体检测那一步<b>本刻能不能用</b> —— 只看 {@code FishingHookAccessor} 这个注入是否生效。
     *
     * <p>判据是「{@code FishingHook} 有没有真的 implements 我们那个访问器接口」：
     * 注入生效时为 true；没生效（mixin 配置漏注册、被别的模组抢了、类加载顺序异常等）时为 false。
     * 它与「这一刻有没有咬钩」是两件事 —— 所以它只在 {@link #isFishBitingByEntity} 拿不到状态、
     * 以及 {@link #fishingRound} 第 9 步决定要不要整体降级到 MOTION 档时才用。</p>
     */
    private static boolean bitingAccessorAvailable()
    {
        try
        {
            return FishingHookAccessor.class.isAssignableFrom(FishingHook.class);
        }
        catch (LinkageError e)
        {
            return false;
        }
    }

    /**
     * <b>实体检测</b>：浮标这一刻是不是「有东西咬钩了」—— 直接读浮标本体同步下来的咬钩状态。
     *
     * <h2>读的是什么（javap 证据见 {@code mixin/FishingHookAccessor}）</h2>
     *
     * <p>读 {@code net.minecraft.world.entity.projectile.FishingHook.biting}
     * （{@code private boolean}，intermediary {@code field_23232}）。它是<b>服务端下发</b>的：
     * 1.21.11 的 {@code FishingHook.catchingFish(BlockPos)} 在咬钩那一刻
     * （{@code timeUntilHooked} 递减到 0）播 {@code FISHING_BOBBER_SPLASH} 音效、撒冒泡粒子，
     * 然后 {@code nibble = Mth.nextInt(random, 20, 40)}、
     * {@code getEntityData().set(DATA_BITING, Boolean.valueOf(true))}；
     * 客户端由 {@code onSyncedDataUpdated(EntityDataAccessor)} 把它抄进 {@code biting} 字段。
     * 咬钩窗口走完（{@code nibble} 递减到 0）才置回 false。</p>
     *
     * <p>与位置判定相比：位置判定是从浮标的运动<b>反推</b>「刚才是不是咬了」，
     * 所以必须等稳定期、必须靠两个阈值；而 {@code biting} 是服务端<b>亲口宣布</b>的，
     * 为真的时长是 20~40 刻（1~2 秒），所以判得更准也更快。</p>
     *
     * <h2>读到 / 读不到分别怎么处理</h2>
     *
     * <ul>
     *   <li><b>读得到</b>（注入生效且有浮标）：返回 {@code biting} 本身，
     *       {@code false} 就是「这一刻确实还没咬钩」，<b>不会</b>再去跑位置判定
     *       （理由见 {@link #fishingRound} 第 9a 步的注释：那一刀正好是误判来源）；</li>
     *   <li><b>读不到</b>（注入失效）：返回 {@code false}，
     *       {@link #fishingRound} 第 9 步会据此把整档降级到位置 / 下沉判定，
     *       并由 {@link #warnBitingAccessorOnce} 在日志里说明<b>一次</b> —— 不会停止钓鱼、不会刷屏。
     *       注意「这一刻没有浮标 / 浮标刚被移除」不算降级：那只是「还没抛竿」，
     *       {@link #fishingRound} 第 6 步早就处理掉了，走不到这里。</li>
     * </ul>
     *
     * @param hook 当前主手那根竿的浮标（可能为 {@code null}）
     * @return true = 服务端已宣布「有东西咬钩了」
     */
    private static boolean isFishBitingByEntity(FishingHook hook)
    {
        if (hook == null || hook.isRemoved())
        {
            return false;
        }

        try
        {
            return ((FishingHookAccessor) hook).xtweak$isBiting();
        }
        catch (ClassCastException | LinkageError e)
        {
            // 注入没生效 / 类加载异常：本刻起本档整体退回位置判定（只提示一次）
            warnBitingAccessorOnce(hook, e);

            return false;
        }
    }

    /**
     * 实体检测整体降级时提示一次 —— 用 {@link XtweakLog#once}，
     * 所以即使每刻都进来也只会打一条日志（这也是「优雅降级」里「说明一次」的落点）。
     */
    private static void warnBitingAccessorOnce(FishingHook hook, Throwable cause)
    {
        if (warnedBitingAccessor)
        {
            return;
        }

        warnedBitingAccessor = true;

        XtweakLog.once(ONCE_KEY_BITING_ACCESSOR, FEATURE_ID, "钓鱼",
                "咬钩判定方式选了「实体检测」，但浮标的同步咬钩状态读不到（{}），本次会话起自动按"
                        + "「位置下沉检测」处理；如果想彻底避免这条降级路径，可以把这一项切回「位置下沉检测」。"
                        + "原因归因：{}",
                hook == null ? "浮标为空" : hook.getClass().getName(),
                XtweakLog.blameOf(cause));
    }

    /**
     * <b>位置 / 下沉检测</b>（MOTION 档，也是实体检测整体降级时的实现）——
     * 两个阈值改成了可配置（默认值与常量相同：0.01 / 0.06）。
     *
     * <pre>
     * double dx = bobber.getX() - bobber.xOld;
     * double dz = bobber.getZ() - bobber.zOld;
     * boolean horizontalStill = Math.abs(dx) &lt; 0.01 &amp;&amp; Math.abs(dz) &lt; 0.01;
     * boolean hasSunk = baselineY - bobber.getY() &gt; 0.06;
     * return horizontalStill &amp;&amp; hasSunk;
     * </pre>
     *
     * <p>1.21.11 官方映射下：{@code prevX/prevZ} 就是 {@code Entity.xOld/zOld}
     * （javap 实测是 {@code public double}），{@code baselineY} 是本类在稳定期结束后锁定的值。</p>
     *
     * <p><b>阈值证据</b>：javap {@code FishingHook.onSyncedDataUpdated} 在
     * {@code DATA_BITING} 变成 true 时执行
     * {@code setDeltaMovement(dm.x, -0.4 * rand, dm.z)}，且 {@code FishingHook.tick} 在
     * {@code biting} 为真时每 tick 再叠 {@code -0.1 * rand * rand}。
     * 所以咬钩当刻一定是「水平几乎不动 + 向下」，0.06 这个门槛正好把咬钩那一刻与
     * 「浮标在水面上下浮动」区分开。</p>
     */
    private static boolean isFishBitingByMotion(FishingHook hook, double baselineY)
    {
        if (hook == null || hook.isRemoved() || Double.isNaN(baselineY))
        {
            return false;
        }

        double horizontal = Mth.clamp(
                PersonalConfig.FarmFishingRunner.HORIZONTAL_THRESHOLD.getDoubleValue(), 0.0D, 1.0D);
        double depth = Mth.clamp(
                PersonalConfig.FarmFishingRunner.DEPTH_THRESHOLD.getDoubleValue(), 0.0D, 1.0D);

        double dx = hook.getX() - hook.xOld;
        double dz = hook.getZ() - hook.zOld;
        boolean horizontalStill = Math.abs(dx) < horizontal && Math.abs(dz) < horizontal;

        return horizontalStill && (baselineY - hook.getY()) > depth;
    }

    // ==================================================================
    // 范围（用户要求：五个功能一律 0~30，不再分作弊档）
    // ==================================================================

    /**
     * 把五个「范围」配置项钳制回上限（{@link #RANGE_MAX} = 30）。
     *
     * <p><b>为什么还要钳</b>：malilib 的 {@code ConfigInteger} 把
     * {@code minValue}/{@code maxValue} 存成 {@code private final}（javap 实测，且没有 setter），
     * 同一个配置实例在运行期改不了区间；这里对「手改过 JSON、或从旧版本升级上来」的越界值
     * 做一次兜底收敛（五个功能现在共用同一个 0~30 区间，此前是各自按作弊档钳到 6 或 30）。</p>
     *
     * <p>{@link PersonalConfig.FarmShearRunner#RANGE_SHEAR} 同样要在这里登记：
     * 它的声明区间虽然也是 0~30，但手改 JSON 写入越界值时，只有登记过的配置项才会被收敛。</p>
     */
    private static void clampRanges()
    {
        clampOne(PersonalConfig.FarmCropRunner.RANGE_FARMER);
        clampOne(PersonalConfig.FarmWeedRunner.RANGE_WEED);
        clampOne(PersonalConfig.FarmFeedRunner.RANGE_FEED);
        clampOne(PersonalConfig.FarmShearRunner.RANGE_SHEAR);
        clampOne(PersonalConfig.FarmFishingRunner.RANGE_FISHING);
    }

    private static void clampOne(fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        if (config.getIntegerValue() > RANGE_MAX)
        {
            config.setIntegerValue(RANGE_MAX);
        }
        else if (config.getIntegerValue() < 0)
        {
            config.setIntegerValue(0);
        }
    }

    /**
     * 取某个功能真正生效的范围值（0~{@link #RANGE_MAX}）。
     *
     * <p>{@code mode} 参数保留只是为了不改动 {@code runRound} 那一侧的调用点；
     * 五个功能现在共用同一个 0~30 区间，所以它不再参与计算。</p>
     */
    private static int range(int mode, fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        return Mth.clamp(config.getIntegerValue(), 0, RANGE_MAX);
    }

    /**
     * 供 mixin 之外的地方（例如配置界面的说明）查询范围上限。
     *
     * <p>五个功能现在共用同一个 0~30 区间，所以这里恒为 {@link #RANGE_MAX}；
     * 保留这个方法是因为它的调用面（界面提示）与 {@code capFor} 时代一致。</p>
     */
    public static int currentRangeCap()
    {
        return RANGE_MAX;
    }

    // ==================================================================
    // 扫描（ BoxUtil + BlockPos.iterateOutwards 的等价实现）
    // ==================================================================

    /**  {@code BoxUtil.createSearchBox} 的水平四方向（可可豆那一段用它）。 */
    private static final Direction[] HORIZONTAL_DIRECTIONS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    /**
     * 由内到外的球形扫描 ——
     * {@code for (pos : BlockPos.iterateOutwards(center, r, r, r)) if (box.contains(center(pos)) && !isInSphere(...))}
     * 的等价实现。
     *
     * <p>javap 实测 1.21.11 的 {@code BlockPos} 上<b>没有</b> public 的 {@code iterateOutwards}
     * （只有 {@code betweenClosed} / {@code withinManhattan} / {@code spiralAround} 等），
     * 所以这里按切比雪夫距离 {@code max(|dx|,|dy|,|dz|)} 分壳层生成，
     * 壳层内部再按 {@code |dx|+|dy|+|dz|} 升序 —— 保证「第一个命中的就是最近的那个」，
     * 与「由内到外取第一个命中」的手感一致。</p>
     *
     * <p>球判定用「方块中心点到玩家位置的距离 &lt; 半径」，
     * 与 {@code BoxUtil.isInSphere} 同源（它写成
     * {@code !playerPos.isInRange(pos.toCenterPos(), radius)}，
     * {@code isInRange} 在范围内返回 false，所以取反后「在范围内」才通过）。</p>
     */
    /**
     * 扫描范围内的方块位置，<b>由内到外</b>（近的先处理）。
     *
     * <h2>2026-10-19 性能优化（借鉴一份成熟同类实现的做法）</h2>
     *
     * <p>旧实现有三处浪费：</p>
     * <ol>
     *   <li>每个壳层都 {@code new ArrayList<>()} —— 半径 30 时 31 个临时列表；</li>
     *   <li>每层都做一次 {@code sort()} —— 排序的比较器还在每次比较时重算三重绝对值；</li>
     *   <li>整个结果再被 {@code addAll} 拷一遍。</li>
     * </ol>
     *
     * <p>改为<b>复用同一份缓冲 + 一次性排序</b>：</p>
     * <ul>
     *   <li>输出列表用静态 {@link #SCAN_BUFFER}（{@code clear()} 后复用，稳态下 0 分配）；</li>
     *   <li>距离在<b>构造时就算好</b>并缓存进 {@link ScanHit}，排序只读缓存值；</li>
     *   <li>只做<b>一次</b> {@code sort}（按距离），等价于原来「逐层排序再拼接」的结果，
     *       因为距离本身就是从内到外的度量。</li>
     * </ul>
     *
     * <p>语义完全不变：仍然是「球内、由内到外」，调用方无需改动。</p>
     */
    private static List<BlockPos> scan(LocalPlayer player, int radius)
    {
        int centerX = Mth.floor(player.getX());
        int centerY = Mth.floor(player.getY());
        int centerZ = Mth.floor(player.getZ());
        int shell = Math.max(0, radius);

        // 复用缓冲：稳态下不再每刻分配（半径 30 时旧实现每刻要造 30+ 个 ArrayList）
        List<ScanHit> hits = SCAN_HITS;
        hits.clear();

        double radiusSqr = (double) radius * (double) radius;
        Vec3 playerPos = player.position();

        for (int dy = -shell; dy <= shell; ++dy)
        {
            for (int dz = -shell; dz <= shell; ++dz)
            {
                for (int dx = -shell; dx <= shell; ++dx)
                {
                    // 球判定（与原 isWithinSphere 同几何）。radius <= 0 时只有玩家所在那一格。
                    BlockPos pos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);
                    double distSqr;

                    if (radius <= 0)
                    {
                        if (pos.equals(BlockPos.containing(playerPos)) == false)
                        {
                            continue;
                        }

                        distSqr = 0.0D;
                    }
                    else
                    {
                        distSqr = playerPos.distanceToSqr(
                                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

                        if (distSqr >= radiusSqr)
                        {
                            continue;
                        }
                    }

                    // 距离在构造时算好并缓存，排序只读它（避免比较器里反复重算）
                    hits.add(new ScanHit(pos, distSqr));
                }
            }
        }

        // 一次排序 = 由内到外（与旧「逐层排序再拼接」等价，且更快）
        hits.sort(SCAN_ORDER);

        List<BlockPos> out = SCAN_BUFFER;
        out.clear();

        for (ScanHit hit : hits)
        {
            out.add(hit.pos());
        }

        return out;
    }

    /** 扫描结果缓冲（复用，避免每刻分配）。 */
    private static final List<ScanHit> SCAN_HITS = new ArrayList<>();

    /**
     * 扫描输出缓冲（复用）。
     *
     * <p><b>⚠ 约束：调用方只读，不要保存引用，也不要在遍历它的过程中再次调用
     * {@link #scan}</b> —— 第二次调用会 {@code clear()} 掉这份缓冲，
     * 正在遍历的列表会被就地清空（表现为「只处理了第一个方块就结束」）。</p>
     *
     * <p>当前 4 个调用点（收割 / 种植 / 催熟 / 除草）都是「取一次、单层遍历」，
     * 循环体里不会再调 {@code scan}，所以是安全的。将来如果有人要写嵌套扫描，
     * 必须改成接收 {@code List} 参数或自己拷贝一份。</p>
     */
    private static final List<BlockPos> SCAN_BUFFER = new ArrayList<>();

    /** 按缓存的平方距离升序。 */
    private static final Comparator<ScanHit> SCAN_ORDER =
            Comparator.comparingDouble(ScanHit::distSqr);

    /** 一个「命中位置 + 它到玩家的平方距离」。距离在构造时算好，排序不再重算。 */
    private record ScanHit(BlockPos pos, double distSqr)
    {
    }

    /**
     * 方块中心点是否落在以玩家位置为球心、半径 {@code radius} 的球内 ——
     * {@code BoxUtil.isInSphere} 的同款几何。
     *
     * <p>用它而不用「整格坐标在立方体内」：判的是
     * {@code !playerPos.isInRange(pos.toCenterPos(), radius)}（取反后 = 在球内），
     * 用整格坐标会让有效范围整体偏移半格、并且四个角会多扫进来一批方块。</p>
     */
    private static boolean isWithinSphere(LocalPlayer player, BlockPos pos, int radius)
    {
        if (radius <= 0)
        {
            return pos.equals(BlockPos.containing(player.position()));
        }

        Vec3 center = pos.getCenter();

        return player.position().distanceToSqr(center) < (double) radius * (double) radius;
    }

    // ==================================================================
    // 工具
    // ==================================================================

    /**
     * 当前功能自己的「自动切换快捷栏」子设置。
     *
     * <p>重构前这些模式共用一个 {@code farmAutoAutoSwitchHotbar}（因为它们在同一个总开关下）；
     * 现在它们是平级功能，农夫 / 喂食 / 剪毛 / 钓鱼各自有一份（用户要求「都要有独立的配置」）。
     * 除草不需要手上拿任何工具（直接破坏方块），所以它<b>没有</b>这一项 ——
     * 这里为它返回 true 只是为了保持 {@code acquire} 的旧语义（万一以后加进来）。</p>
     *
     * <p>剪毛这一项在界面上叫「自动切出剪刀 / Auto switch out shears」，
     * 语义就是喂食那一项的剪刀版（见 {@link #shearRound} 第 2 条）。</p>
     */
    private static boolean autoSwitchHotbar()
    {
        switch (currentMode)
        {
            case MODE_FARMER:
                return PersonalConfig.FarmCropRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_FEED:
                return PersonalConfig.FarmFeedRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_SHEAR:
                return PersonalConfig.FarmShearRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_FISHING:
                return PersonalConfig.FarmFishingRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_WEED:
            default:
                return true;
        }
    }

    /**
     * 按「自动切换快捷栏」开关决定用哪种取用方式。
     *
     * <p>对种植 / 催熟 / 锄地 / 喂食都有 {@code if (autoSwitchHotbar) setSelectedSlot(...)}；
     * 关掉它时它<b>仍然</b>会用「已经拿在手上的那一个」（
     * {@code usedHand = getXInHand(player)} 在开关之前就判了）。本工程沿用这个层次：
     * 关掉开关 ⇒ 只用主手 / 副手已经拿着的东西（{@link FarmHotbarSupply#acquireHotbar} 的谓词版
     * 只在当前槽位命中时返回 HELD，但它会换槽 —— 所以这里显式只判「当前槽位」）。</p>
     */
    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        if (autoSwitchHotbar() == false)
        {
            // 2026-10-19 审计修正：副手也要认。「只用手上已经拿着的」是两只手，
            // 只判主手会让「交互手 = 副手 + 关掉自动切换」这个组合永远报「拿不到」。
            return player.getInventory().getSelectedItem().is(item) || player.getOffhandItem().is(item)
                    ? FarmHotbarSupply.RESULT_HELD
                    : FarmHotbarSupply.RESULT_MISSING;
        }

        return FarmHotbarSupply.acquire(player, gameMode, item);
    }

    /**
     * 带「账本归属」的取物：把这次开出来的账标记为 {@code ledgerOwner}。
     *
     * <p>只给「没有目标时要立刻收自己账本」的子流程用（补种 / 可可 / 喂食 / 剪毛）。
     * 收账用 {@link FarmHotbarSupply#releaseNoTarget} 按同一个编号匹配，
     * 不会把同一刻里别人的账收掉。</p>
     */
    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode,
            Item item, int ledgerOwner)
    {
        FarmHotbarSupply.setAcquireOwner(ledgerOwner);

        try
        {
            return acquireForAutoSwitch(player, gameMode, item);
        }
        finally
        {
            FarmHotbarSupply.setAcquireOwner(LEDGER_OWNER_NONE);
        }
    }

    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode,
            java.util.function.Predicate<ItemStack> matcher)
    {
        if (autoSwitchHotbar() == false)
        {
            // 同上：两只手都认。
            return matcher.test(player.getInventory().getSelectedItem()) || matcher.test(player.getOffhandItem())
                    ? FarmHotbarSupply.RESULT_HELD
                    : FarmHotbarSupply.RESULT_MISSING;
        }

        return FarmHotbarSupply.acquireHotbar(player, gameMode, matcher);
    }

    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode, List<Item> items)
    {
        if (autoSwitchHotbar() == false)
        {
            ItemStack selected = player.getInventory().getSelectedItem();
            ItemStack offhand = player.getOffhandItem();

            // 2026-10-19 审计修正：副手也要认（理由同上面两个重载）。
            for (Item item : items)
            {
                if (item != null && item != Items.AIR && (selected.is(item) || offhand.is(item)))
                {
                    return FarmHotbarSupply.RESULT_HELD;
                }
            }

            return FarmHotbarSupply.RESULT_MISSING;
        }

        return FarmHotbarSupply.acquireAnyHotbar(player, gameMode, items);
    }

    /** 用服务端的同一个谓词做前置过滤（见类注释第六节）。 */
    private static boolean isWithinBlockReach(LocalPlayer player, BlockPos pos)
    {
        try
        {
            return player.isWithinBlockInteractionRange(pos, BLOCK_REACH_PADDING);
        }
        catch (RuntimeException e)
        {
            return false;
        }
    }

    /** 一刻里每个模式各自的动作预算（按同类逻辑的 maxEffectiveExecutionsPerTick）。 */
    private static final class Budget
    {
        private int left;

        private Budget(int count)
        {
            this.left = Math.max(1, Math.min(count, ACTIONS_PER_TICK_MAX));
        }

        /**
         * <b>用「手上实际持有的数量」给本刻预算封顶</b>（2026-10-19 新增，借鉴外部实现）。
         *
         * <p>外部那份成熟实现在「换出物品」之后立刻做一件事：
         * {@code limitReservedTimes(count)} —— <b>手上拿到几个，这一刻就最多做几次动作</b>。
         * 创造模式跳过这个限制（原版会无限补货）。</p>
         *
         * <p>为什么重要：手上只有 2 个种子却把预算设成 8，后 6 次 {@code useItemOn}
         * 必然是空挥 —— 既浪费服务端往返、又会让「作物凭空弹回来」这类现象变多。
         * 用数量封顶后，每一次动作都是「手上真有东西」的有效操作。</p>
         *
         * @param held 手上该物品的堆叠数量（{@code <= 0} 时不动预算，由调用方的
         *             {@code stillHolding} 判断负责收工）
         */
        private void capToHeldCount(int held)
        {
            if (held > 0 && this.left > held)
            {
                this.left = held;
            }
        }

        private boolean take()
        {
            if (this.left <= 0)
            {
                return false;
            }

            this.left--;

            return true;
        }

        private boolean isEmpty()
        {
            return this.left <= 0;
        }
    }
}
