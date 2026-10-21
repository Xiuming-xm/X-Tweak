package ink.xiuming.xtweak.feature.piston;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * <b>自动活塞强制破坏</b>（Piston Force Break，配置 id {@code pistonForceBreak}）——
 * 区域批量门面。
 *
 * <h2>1. 它和「手动活塞强制破坏」是什么关系</h2>
 *
 * <p>用户实机后要求把功能拆成两个独立开关：</p>
 * <ul>
 *   <li><b>手动</b>（{@code manualPistonForceBreak}）：只有「准星指着的那一格」一种行为，
 *       按热键做一次强制破坏；入口是 {@link #tryBreakOne}，没有模式、没有选区、没有批量。</li>
 *   <li><b>自动</b>（本类，{@code pistonForceBreak}）：按选区（角点 / MiniHUD / 投影）
 *       逐格自动处理，入口是 {@link #startBatch} / {@link #toggleBatchFromHotkey}。</li>
 * </ul>
 *
 * <p>两者共用同一份「破坏白名单」（{@link PbSharedConfig#WHITELIST}）与同一套单格状态机
 * {@link PbBreaker}。</p>
 *
 * <h2>2. 自动功能的三个选区模式</h2>
 *
 * <table border="1">
 *   <caption>模式与完成度</caption>
 *   <tr><th>模式</th><th>区域来源</th><th>状态</th></tr>
 *   <tr><td>{@link PbMode#CORNER}</td><td>两个角点（角点1 / 角点2）框出的长方体</td>
 *       <td><b>完整可用</b>（批量队列逐格处理）</td></tr>
 *   <tr><td>{@link PbMode#MINIHUD}</td><td>名字以 {@code PB} 开头的 MiniHUD 形状</td>
 *       <td>桩（软依赖探测 + 不可用降级，读取待接入）</td></tr>
 *   <tr><td>{@link PbMode#LITEMATICA}</td><td>Litematica 当前选区</td>
 *       <td>桩（同上）</td></tr>
 * </table>
 *
 * <h2>3. 为什么自动功能的判定入口只做「纯判定」</h2>
 *
 * <p>{@link #shouldProcess(BlockPos)} 必须是<b>无副作用、可重复调用</b>的：
 * 批量队列会在建队时筛一次、每格开始前再复核一次。所以它只读配置、算区域、算坐标过滤，
 * <b>不发包、不改状态、不记非一次性日志</b>
 * （只在区域求解失败时由 {@link PbRegions} 打一条一次性提示）。</p>
 *
 * <h2>4. 手动入口为什么静默</h2>
 *
 * <p>用户明确要求：手动按热键时如果准星方块不在白名单里，<b>不要弹任何提示</b>，
 * 直接什么都不做（以前会弹「该方块不在白名单里」，在探索时非常吵）。
 * 其它失败（准星没指方块、状态机忙、材料不够）仍然给动作栏提示。</p>
 *
 * <h2>5. 坐标过滤只作用于两个软依赖模式</h2>
 *
 * <p>角点是玩家自己框出来的，不需要再按坐标裁一刀；坐标过滤只用于
 * MiniHUD / 投影这种「别人给的区域」。适用性判断集中在 {@link PbFilter#appliesTo(PbMode)}。</p>
 *
 * <h2>6. 已知上限（写进注释，别当 bug 报）</h2>
 *
 * <ol>
 *   <li>它依赖「活塞能推动 / 破坏该方块」这一原版行为；Mojang 修掉对应机制它就失效 ——
 *       这是这类功能的<b>上限</b>，不是实现缺陷。</li>
 *   <li>每格装置需要 <b>1 个布置活塞 + 1 个替换活塞 + 1 个拉杆</b>（复用已有装置时更少）；
 *       单格由 {@link PbBreaker}、整批由 {@link PbQueue} 做材料校验，不够就不开工。</li>
 *   <li>被完全包裹、没有任何相邻空气面的方块放不下活塞，必须跳过
 *       （由 {@link PbBlockFinder} 判「空间不足」）。</li>
 * </ol>
 *
 * <h2>7. 纯客户端与软依赖</h2>
 *
 * <p>本类（以及整个 {@code piston} 包）是普通实现类，不是 mixin；只读配置与客户端世界。
 * MiniHUD / Litematica 只做<b>软依赖</b>：未安装时对应模式不可用，其余功能正常工作，
 * 探测方式见 {@link PbCompat}。</p>
 */
public final class PistonForceBreak
{
    /** 自动功能标识 —— 必须等于总开关配置名（界面标黄 / 日志归因 / 凭证 owner 都按它查）。 */
    public static final String FEATURE_ID = "pistonForceBreak";

    /** 日志里的中文功能名。 */
    private static final String LOG_TAG = "活塞强制破坏";

    /** 热键 / 按钮回调是否已经挂过（{@link #installHotkeyCallbacks()} 的幂等标记）。 */
    private static boolean hotkeyCallbacksInstalled;

    private PistonForceBreak()
    {
    }

    // ==================================================================
    // 一、自动功能：统一出口
    // ==================================================================

    /**
     * <b>自动功能的这一格该不该处理</b> —— 批量队列建队与每格复核都调它。
     *
     * <p>成立条件 = 自动功能开关开着 ∩ 这一格在区域内 ∩ 坐标过滤通过（仅 MiniHUD / 投影模式）。</p>
     *
     * <p>没有副作用、可重复调用（见类注释第 3 节）。</p>
     *
     * @param pos 候选方块坐标；{@code null} 一律 false
     * @return true = 应该在批量处理里处理这一格
     */
    public static boolean shouldProcess(BlockPos pos)
    {
        if (pos == null)
        {
            return false;
        }

        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        PbMode mode = currentMode();

        // 区域求值：软依赖模式本轮还是桩 ⇒ null = 不处理。
        PbRegions.Region region = PbRegions.forMode(mode);

        if (region == null || region.contains(pos) == false)
        {
            return false;
        }

        return PbFilter.appliesTo(mode) == false || PbFilter.passes(pos);
    }

    /** 当前选区模式（配置值异常时回退到角点模式，绝不让判定路径抛异常）。 */
    public static PbMode currentMode()
    {
        Object value = PersonalConfig.PistonForceBreak.MODE.getOptionListValue();

        return value instanceof PbMode mode ? mode : PbMode.CORNER;
    }

    private static boolean cornerSelectionSet = true;
    private static net.minecraft.client.multiplayer.ClientPacketListener cornerLastConnection;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> cornerLastDimension;

    /** 当前角点选区是否还有效（换维度/重连会清空）。 */
    public static boolean isCornerSelectionSet()
    {
        return cornerSelectionSet;
    }

    /** 清空角点选区，并在动作栏提示。 */
    public static void clearCornerSelection(String reason)
    {
        cornerSelectionSet = false;
        actionBarCorner("角点选区已清空" + (reason == null ? "" : "（" + reason + "）") + "，请重新设置");
    }

    /** 注册换维度/重连时自动清空角点的 tick 回调（由配置静态初始化调用）。 */
    public static void registerCornerLifecycleTick()
    {
        try
        {
            TickHandler.getInstance().registerClientTickHandler(PistonForceBreak::cornerLifecycleTick);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void cornerLifecycleTick(net.minecraft.client.Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        net.minecraft.client.multiplayer.ClientPacketListener connection = minecraft.getConnection();
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = minecraft.level.dimension();

        if (cornerLastConnection != null && connection != null && cornerLastConnection != connection)
        {
            if (cornerSelectionSet)
            {
                clearCornerSelection("重新连接");
            }
        }
        else if (cornerLastDimension != null && dimension != null && cornerLastDimension.equals(dimension) == false)
        {
            if (cornerSelectionSet)
            {
                clearCornerSelection("切换维度");
            }
        }

        cornerLastConnection = connection;
        cornerLastDimension = dimension;
    }

    private static void actionBarCorner(String message)
    {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft != null && minecraft.player != null)
        {
            minecraft.player.displayClientMessage(net.minecraft.network.chat.Component.literal("[活塞强制破坏] " + message), true);
        }
    }

    /** 角点选区的最小/最大方块坐标（渲染白色框用；配置异常时回退到 0）。 */
    public static BlockPos cornerMin()
    {
        if (cornerSelectionSet == false)
        {
            return null;
        }

        return new BlockPos(
                Math.min(PersonalConfig.PistonForceBreak.CORNER_1X.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2X.getIntegerValue()),
                Math.min(PersonalConfig.PistonForceBreak.CORNER_1Y.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Y.getIntegerValue()),
                Math.min(PersonalConfig.PistonForceBreak.CORNER_1Z.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Z.getIntegerValue()));
    }

    public static BlockPos cornerMax()
    {
        if (cornerSelectionSet == false)
        {
            return null;
        }

        return new BlockPos(
                Math.max(PersonalConfig.PistonForceBreak.CORNER_1X.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2X.getIntegerValue()),
                Math.max(PersonalConfig.PistonForceBreak.CORNER_1Y.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Y.getIntegerValue()),
                Math.max(PersonalConfig.PistonForceBreak.CORNER_1Z.getIntegerValue(),
                        PersonalConfig.PistonForceBreak.CORNER_2Z.getIntegerValue()));
    }

    /** 当前模式求出的区域；{@code null} = 该模式本轮没有可用区域。 */
    public static PbRegions.Region currentRegion()
    {
        return PbRegions.forMode(currentMode());
    }

    // ==================================================================
    // 二、角点按钮：把玩家当前位置存成角点1 / 角点2
    // ==================================================================

    /**
     * 把角点1 / 角点2 设为<b>玩家当前所在方块</b>的坐标（角点按钮的动作）。
     *
     * <p>用 {@code getBlockX/Y/Z()} 而不是 {@code getX/Y/Z()}：角点坐标是方块坐标，
     * 玩家站在哪一格就该框哪一格，不需要再自己 floor（{@code getBlockX} 已经做了）。</p>
     *
     * @param corner1 true = 设角点1；false = 设角点2
     * @return true = 已经写入；false = 还不在世界里（此时不改任何配置）
     */
    public static boolean captureCorner(boolean corner1)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            XtweakLog.once("pistonForceBreak.corner.noPlayer", LOG_TAG, "设置角点",
                    "还不在世界里，无法读取玩家坐标，本次没有改角点");

            return false;
        }

        int x = player.getBlockX();
        int y = player.getBlockY();
        int z = player.getBlockZ();

        cornerSelectionSet = true;

        if (corner1)
        {
            PersonalConfig.PistonForceBreak.CORNER_1X.setIntegerValue(x);
            PersonalConfig.PistonForceBreak.CORNER_1Y.setIntegerValue(y);
            PersonalConfig.PistonForceBreak.CORNER_1Z.setIntegerValue(z);
        }
        else
        {
            PersonalConfig.PistonForceBreak.CORNER_2X.setIntegerValue(x);
            PersonalConfig.PistonForceBreak.CORNER_2Y.setIntegerValue(y);
            PersonalConfig.PistonForceBreak.CORNER_2Z.setIntegerValue(z);
        }

        XtweakLog.debug(LOG_TAG, "设置角点", "角点 {} 已设为 ({}, {}, {})",
                corner1 ? "1" : "2", x, y, z);

        return true;
    }

    // ==================================================================
    // 三、坐标过滤热键：当前调整目标 ±1 格
    // ==================================================================

    /**
     * 把「当前调整目标（最大值 / 最小值）」的过滤坐标平移 {@code delta} 格（热键回调）。
     *
     * <p>具体逻辑在 {@link PbFilter#move(int)} —— 轴为「关闭」时它只记一次日志、不做事，
     * 这里只做转发，避免两处各写一套。</p>
     */
    public static boolean nudgeFilter(int delta)
    {
        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        return PbFilter.move(delta);
    }

    // ==================================================================
    // 四、手动单格：独立功能入口
    // ==================================================================

    /**
     * 手动功能的单次触发：对准星指着的那一格执行一次强制破坏。
     *
     * <p>流程：手动功能开关 → 自动批量没在跑 → 状态机不忙 → 准星指方块 →
     * <b>白名单检查（不在白名单时静默返回，不弹提示）</b> → 交给 {@link PbBreaker}
     * 做空间 / 材料校验并开工。其它失败原因显示在动作栏。</p>
     *
     * @return true = 已开始处理（之后由客户端 tick 驱动状态机）；false = 没开始
     */
    public static boolean tryBreakOne(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (XTweakConfigs.Features.MANUAL_PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            // 功能没开：热键按下去什么都不做，不打扰玩家；但日志要留一条，证明入口确实被触发。

            return false;
        }

        if (PbQueue.isBatching())
        {
            return rejectManual("自动批量破坏进行中，先停止批量再手动触发");
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (player == null || gameMode == null || minecraft == null || minecraft.hitResult == null
                || minecraft.hitResult.getType() != HitResult.Type.BLOCK
                || (minecraft.hitResult instanceof BlockHitResult) == false)
        {
            return rejectManual("准星没有指着方块");
        }

        BlockPos target = ((BlockHitResult) minecraft.hitResult).getBlockPos();
        ClientLevel level = minecraft.level;

        if (level == null)
        {
            return rejectManual("还不在世界里");
        }

        BlockState state = level.getBlockState(target);

        // 需求：手动触发时，准星方块不在白名单里就静默什么都不做（不弹任何提示）。
        if (PbBlockFinder.isWhitelisted(state) == false)
        {

            return false;
        }

        if (PbBreaker.isBusy())
        {
            return false;
        }

        if (PbBreaker.startBreak(player, gameMode, target) == false)
        {
            showActionBarFailure(player, PbBreaker.lastFailureReason());

            return false;
        }

        return true;
    }

    /** 手动触发热键的回调包装（热键回调要求返回 boolean）。 */
    public static boolean tryBreakOneFromHotkey()
    {
        if (XTweakConfigs.Features.MANUAL_PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        String hitBlock = "miss";
        String targetName = "<无>";

        if (minecraft != null && minecraft.hitResult instanceof BlockHitResult blockHit)
        {
            targetName = blockHit.getBlockPos().toShortString();

            if (minecraft.level != null)
            {
                hitBlock = minecraft.level.getBlockState(blockHit.getBlockPos()).toString();
            }
        }

        // 入口第一行：只要热键回调真的被触发就一定出现；没有这一行 = 回调没挂上 / 热键没绑定 / 游戏没收到输入。

        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null)
        {

            return false;
        }

        return tryBreakOne(minecraft.player, minecraft.gameMode);
    }

    /** 手动入口的统一失败出口：记日志 + 动作栏提示。 */
    private static boolean rejectManual(String reason)
    {
        Minecraft minecraft = Minecraft.getInstance();

        showActionBarFailure(minecraft == null ? null : minecraft.player, reason);

        return false;
    }

    /** 把失败原因显示在动作栏（物品栏上方），并写一条 DEBUG 日志。 */
    private static void showActionBar(LocalPlayer player, Component message)
    {
        if (player != null)
        {
            player.displayClientMessage(message, true);
        }
    }

    private static void showActionBarFailure(LocalPlayer player, String reason)
    {
        String text = reason == null ? "未知原因" : reason;


        if (player != null)
        {
            player.displayClientMessage(
                    Component.translatable("xtweak.message.pistonForceBreakFailure", text), true);
        }
    }

    // ==================================================================
    // 五、自动批量入口
    // ==================================================================

    /**
     * 开始一批自动破坏（角点 / MiniHUD / 投影模式）。
     *
     * <p>全部校验在 {@link PbQueue#start} 里（自动功能开关、模式、区域、扫描体积、
     * 坐标过滤是否裁空、整批材料预检）；任何一条不满足都会返回一句可直接展示的拒绝原因，
     * 这里负责显示到动作栏并记日志。通过后由 {@link PbQueue} 的客户端 tick 回调逐格驱动，
     * 一次只把一格交给 {@link PbBreaker}。</p>
     *
     * @return true = 已开始
     */
    public static boolean startBatch(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        PbMode mode = currentMode();
        PbRegions.Region region = PbRegions.forMode(mode);


        if (PbQueue.isBatching())
        {
            showActionBarFailure(player, "已经有一批在跑");

            return false;
        }

        String refusal = PbQueue.start(player, gameMode);

        if (refusal != null)
        {
            showActionBarFailure(player, refusal);
            XtweakLog.debug(LOG_TAG, "批量开始", "拒绝：{}", refusal);

            return false;
        }

        return true;
    }

    /**
     * 停止自动批量破坏。
     *
     * <p>不是立刻清空：当前这一格如果在半路，会先让 {@link PbBreaker} 走清理流程
     * （把已放的活塞 / 拉杆收回来），清理完再汇总。</p>
     */
    public static void stopBatch()
    {
        PbQueue.stop();
    }

    /** 当前是否有一批自动破坏正在跑。 */
    public static boolean isBatching()
    {
        return PbQueue.isBatching();
    }

    /**
     * 「开始 / 停止自动破坏」单热键的回调：同一颗键按一次开始、再按一次停止。
     *
     * <p>用户明确要求只用一个热键；是否在跑以 {@link PbQueue#isBatching()} 为准，
     * 不在跑就尝试开始（失败原因照常显示在动作栏），在跑就请求停止。</p>
     */
    public static boolean toggleBatchFromHotkey()
    {
        if (XTweakConfigs.Features.PISTON_FORCE_BREAK.getBooleanValue() == false)
        {
            return false;
        }

        if (PbQueue.isBatching())
        {
            PbQueue.stop();

            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null)
        {
            XtweakLog.once("pistonForceBreak.batch.noPlayer", LOG_TAG, "自动开始",
                    "还不在世界里，自动破坏热键被忽略");

            return false;
        }

        return startBatch(minecraft.player, minecraft.gameMode);
    }

    // ==================================================================
    // 六、回调安装
    // ==================================================================

    /**
     * 挂上本功能所有回调：两个角点按钮、自动开始 / 停止热键、坐标过滤 ± 热键、
     * 手动单格触发热键。
     *
     * <p><b>为什么在这里而不是在模组入口</b>：本工程的热键由
     * {@code XTweakKeybindProvider} 统一登记，但「按下时要做什么」必须在某个
     * <b>一定会在启动期执行</b>的位置挂回调；由 {@code XTweakConfigs.Features} 的
     * 静态块在全部配置构造完成后统一调用。</p>
     *
     * <p>幂等：重复调用只挂一次。回调体只调用本类的方法，<b>不在初始化期读配置静态字段</b>，
     * 所以不会形成静态初始化循环。</p>
     */
    public static void installHotkeyCallbacks()
    {
        if (hotkeyCallbacksInstalled)
        {
            return;
        }

        hotkeyCallbacksInstalled = true;

        // 角点：按钮点一下就把玩家所在方块写进角点（不再占热键）。
        PersonalConfig.PistonForceBreak.SET_CORNER_1.action(() -> captureCorner(true));
        PersonalConfig.PistonForceBreak.SET_CORNER_2.action(() -> captureCorner(false));

        // 自动开始 / 停止：一个热键切换。
        PersonalConfig.PistonForceBreak.TOGGLE_BATCH.getKeybind().setCallback(
                (action, key) -> toggleBatchFromHotkey());

        // 坐标过滤：两个热键，作用于当前「调整目标」。
        PersonalConfig.PistonForceBreak.FILTER_INCREASE.getKeybind().setCallback(
                (action, key) -> nudgeFilter(1));

        PersonalConfig.PistonForceBreak.FILTER_DECREASE.getKeybind().setCallback(
                (action, key) -> nudgeFilter(-1));

        // 手动单格触发（独立功能）。
        PersonalConfig.ManualPistonForceBreak.MANUAL_TRIGGER.getKeybind().setCallback(
                (action, key) -> tryBreakOneFromHotkey());
    }
}
