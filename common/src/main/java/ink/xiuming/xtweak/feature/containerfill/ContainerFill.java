package ink.xiuming.xtweak.feature.containerfill;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.ContainerFillConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.item.ItemStack;

/**
 * <b>「容器填充」</b>（配置 id {@code containerFill}）。
 *
 * <h2>做什么</h2>
 * <ul>
 *   <li>复制模式：对准星指向的白名单容器做一次静默开箱，把内容存成快照（物品组件/NBT 全保留，
 *       合成器还会记录每格锁定状态）；</li>
 *   <li>粘贴模式：对目标同类容器静默开箱，先做容量/材料模拟，再按「逐格修复」执行点击；</li>
 *   <li>单类 / AB 片两种填充类型：AB 片保存 A、B 两份快照，粘贴按 A→B→A→B 轮换。</li>
 * </ul>
 *
 * <h2>为什么「静默开箱」</h2>
 * <p>容器内容只有服务端开菜单后才会下发；为了不在玩家面前弹出 GUI（也为了满足「粘贴过程中禁止
 * 打开 UI」），本功能拦掉 {@code MenuScreens.create}，自己维护客户端菜单镜像，见
 * {@link ContainerFillSession}。</p>
 *
 * <h2>安全规则</h2>
 * <ul>
 *   <li>粘贴前先模拟：目标容器现有物品必须能全部搬回玩家背包、快照材料必须够，否则一个点击都不发；</li>
 *   <li>粘贴过程中如果玩家打开任何界面 → 立即中止，并把目标方块橙色高亮到下一次粘贴；</li>
 *   <li>材料不足 / 类型不匹配 / 漏斗不安全等失败同样保留橙色高亮；</li>
 *   <li>重连（连接对象变化）清空快照并切回复制模式；切维度 / 死亡不清空。</li>
 * </ul>
 */
public final class ContainerFill
{
    /** 功能标识 —— 必须等于总开关配置名。 */
    public static final String FEATURE_ID = "containerFill";

    private static final String LOG_TAG = "容器填充";

    /** 每个游戏刻最多发几次点击（服务端 revision 敏感，过多会触发全量重发）。 */
    private static final int MAX_CLICKS_PER_TICK = 4;

    /** 点击队列发完后等几个 tick 再做最终校验。 */
    private static final int VERIFY_WAIT_TICKS = 3;

    /** 等静默菜单期间动作栏提示间隔。 */
    private static final int BUSY_MESSAGE_INTERVAL = 20;

    /** 复制模式 / 粘贴模式。 */
    public enum Mode
    {
        COPY,
        PASTE
    }

    private enum State
    {
        IDLE,
        OPENING,
        SAFETY_PROBE,
        TARGET_RESUME,
        CLICKS,
        VERIFY
    }

    private static Mode mode = Mode.COPY;
    private static State state = State.IDLE;
    private static ContainerFillSession session;
    private static ContainerFillSnapshot singleSnapshot;
    private static ContainerFillSnapshot snapshotA;
    private static ContainerFillSnapshot snapshotB;
    /** AB 复制时下一次覆盖哪一份（0=A，1=B）。 */
    private static int abCopyTarget;
    /** AB 粘贴时下一次用哪一份（0=A，1=B）。 */
    private static int abPasteIndex;

    private static BlockPos targetPos;
    private static BlockPos probePos;
    private static ResourceKey<Level> targetDimension;
    private static String targetBlockId;
    private static boolean pasteOperation;
    private static boolean pseudoSingle;
    private static ContainerFillSnapshot probeSnapshot;
    /** 当前粘贴的是哪一片（"A"/"B"/空 = 单类）。 */
    private static String pastingSliceLabel = "";

    private static List<ContainerFillPlanner.ClickOp> pendingClicks = List.of();
    private static List<ItemStack> expectedSlots = List.of();
    private static int clickIndex;
    private static int stateTicks;
    private static int openRetries;
    private static int verifyTicks;
    private static int messageCooldown;

    private static ClientPacketListener lastConnection;
    private static boolean levelWasNull;

    private ContainerFill()
    {
    }

    // ==================================================================
    // 初始化
    // ==================================================================

    /** 挂热键回调（由 {@code XTweakConfigs.Features} 静态初始化调用）。 */
    public static void installHotkeyCallbacks()
    {
        ContainerFillConfig.MODE_TOGGLE_HOTKEY.getKeybind().setCallback(
                (action, key) -> toggleMode());

        ContainerFillConfig.ACTION_HOTKEY.getKeybind().setCallback(
                (action, key) -> tryAction());

        ContainerFillConfig.CLEAR_HOTKEY.getKeybind().setCallback(
                (action, key) -> clearSnapshotsFromHotkey());
    }

    /** 注册客户端 tick 回调。 */
    public static void registerTickHandler()
    {
        try
        {
            TickHandler.getInstance().registerClientTickHandler(ContainerFill::onClientTick);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "注册 tick", "注册容器填充 tick 回调失败：{}", throwable.toString());
        }
    }

    // ==================================================================
    // 热键
    // ==================================================================

    private static boolean toggleMode()
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (state != State.IDLE)
        {
            actionBar("操作进行中，先等它结束再切换模式");

            return true;
        }

        mode = mode == Mode.COPY ? Mode.PASTE : Mode.COPY;
        actionBar(mode == Mode.COPY ? "已切换：复制模式" : "已切换：粘贴模式");

        return true;
    }

    /** 热键入口：读当前准星目标。 */
    private static boolean tryAction()
    {
        return tryAction(Minecraft.getInstance().hitResult);
    }

    /** 潜行右击容器入口：由交互守卫直接调用，使用它拿到的 hitResult。 */
    public static void handleSneakInteraction(LocalPlayer player, BlockHitResult hitResult)
    {
        if (player != null && ContainerFillConfig.ONLY_WHEN_SNEAKING.getBooleanValue()
                && player.isSecondaryUseActive())
        {
            tryAction(hitResult);
        }
    }

    private static boolean tryAction(HitResult hitResult)
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (state != State.IDLE)
        {
            actionBar("上一个容器操作还没结束");

            return true;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null || Minecraft.getInstance().level == null)
        {
            return true;
        }

        if (Minecraft.getInstance().screen != null)
        {
            actionBar("请先关闭当前界面");

            return true;
        }

        boolean sneakOnly = ink.xiuming.xtweak.config.ContainerFillConfig.ONLY_WHEN_SNEAKING.getBooleanValue();
        boolean sneaking = player.isSecondaryUseActive();

        if (sneakOnly && sneaking == false)
        {
            // 「仅潜行」开启时，普通状态右击/热键都不打扰玩家；只保留正常容器交互。
            return false;
        }

        if (player.containerMenu != player.inventoryMenu)
        {
            actionBar("当前还有未关闭的容器菜单");

            return true;
        }

        if (!(hitResult instanceof BlockHitResult blockHit))
        {
            actionBar("准星没有指向方块");

            return true;
        }

        BlockPos pos = blockHit.getBlockPos();
        BlockState state = Minecraft.getInstance().level.getBlockState(pos);

        if (ContainerFillBlockType.isSupportedContainer(state) == false)
        {
            actionBar("该方块不在白名单里（只支持漏斗/投掷器/发射器/合成器）");

            return true;
        }

        if (player.isWithinBlockInteractionRange(pos, 1.0D) == false)
        {
            actionBar("距离太远，靠近一点再试");

            return true;
        }

        return mode == Mode.COPY ? startCopy(pos, state) : startPaste(pos, state);
    }

    private static boolean clearSnapshotsFromHotkey()
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (state != State.IDLE)
        {
            actionBar("操作进行中，先等它结束再清空");

            return true;
        }

        clearSnapshots();
        actionBar("已清空容器快照");

        return true;
    }

    // ==================================================================
    // 复制
    // ==================================================================

    private static boolean startCopy(BlockPos pos, BlockState state)
    {
        targetPos = pos.immutable();
        targetDimension = Minecraft.getInstance().level.dimension();
        targetBlockId = ContainerFillBlockType.blockId(state);
        pasteOperation = false;
        openRetries = 0;
        beginSession(pos);

        return true;
    }

    // ==================================================================
    // 粘贴
    // ==================================================================

    private static boolean startPaste(BlockPos pos, BlockState state)
    {
        pseudoSingle = false;
        ContainerFillSnapshot snapshot = selectPasteSnapshot();

        if (snapshot == null)
        {
            actionBar("还没有保存快照，先复制一个容器");

            return true;
        }

        targetPos = pos.immutable();
        targetDimension = Minecraft.getInstance().level.dimension();
        targetBlockId = ContainerFillBlockType.blockId(state);
        pasteOperation = true;
        pastingSliceLabel = currentPasteSliceLabel();
        openRetries = 0;

        // 新一次粘贴开始：上一次的橙色失败高亮先清掉。
        ContainerFillHighlight.clearFailed();

        if (snapshot.blockId().equals(targetBlockId) == false)
        {
            fail("目标容器与快照不是同一种方块（快照=" + shortId(snapshot.blockId()) + "）", true);

            return true;
        }

        ContainerFillSafety.Check safety = ContainerFillSafety.inspect(Minecraft.getInstance().level, pos, state, snapshot);

        if (safety.error() != null)
        {
            fail(safety.error(), true, safety.highlightPos());

            return true;
        }

        if (safety.probePos() != null)
        {
            startSafetyProbe(safety.probePos(), snapshot);

            return true;
        }

        beginSession(pos);

        return true;
    }

    private static void beginSession(BlockPos pos)
    {
        session = ContainerFillSession.open(Minecraft.getInstance(), pos);

        if (session == null)
        {
            fail("无法打开容器（距离/界面/方块状态不满足）", pasteOperation);

            return;
        }

        state = State.OPENING;
        stateTicks = 0;
        messageCooldown = 0;
        pendingClicks = List.of();
        expectedSlots = List.of();
        clickIndex = 0;

        if (pasteOperation)
        {
            ContainerFillHighlight.setActive(targetPos, targetDimension);
        }
    }

    private static ContainerFillSnapshot selectPasteSnapshot()
    {
        if (fillType() == ConfigEnums.ContainerFillType.SINGLE)
        {
            return singleSnapshot;
        }

        boolean hasA = snapshotA != null;
        boolean hasB = snapshotB != null;

        if (hasA && hasB)
        {
            return abPasteIndex == 0 ? snapshotA : snapshotB;
        }

        if (hasA || hasB)
        {
            pseudoSingle = true;

            return hasA ? snapshotA : snapshotB;
        }

        return null;
    }

    // ==================================================================
    // tick 驱动
    // ==================================================================

    /** 客户端 tick 回调。 */
    public static void onClientTick(Minecraft minecraft)
    {
        if (minecraft == null)
        {
            return;
        }

        // 连接对象变化 = 重连 / 换存档：快照清空、模式复位（切维度不会换连接对象）。
        ClientPacketListener connection = minecraft.getConnection();

        if (connection == null)
        {
            lastConnection = null;
            levelWasNull = true;
            abortSession("已断开连接");

            return;
        }

        if (connection != lastConnection)
        {
            lastConnection = connection;
            abortSession("重新连接");
            clearSnapshots();
            mode = Mode.COPY;

            if (levelWasNull)
            {
                levelWasNull = false;
            }
        }

        if (minecraft.player == null || minecraft.level == null)
        {
            levelWasNull = true;
            abortSession("不在世界里");

            return;
        }

        if (state == State.IDLE)
        {
            return;
        }

        // 操作过程中玩家自己打开了任何界面 → 失败。
        if (minecraft.screen != null)
        {
            fail("操作过程中打开了界面，已中止", pasteOperation);

            return;
        }

        if (targetPos != null && targetDimension != null && minecraft.level != null
                && minecraft.level.dimension().equals(targetDimension) == false)
        {
            fail("操作过程中切换了维度，已中止", pasteOperation);

            return;
        }

        if (targetPos != null && minecraft.player.isWithinBlockInteractionRange(targetPos, 1.0D) == false)
        {
            fail("离目标太远，操作中止", pasteOperation);

            return;
        }

        if (session != null && session.menu() != null && minecraft.player.containerMenu != session.menu())
        {
            fail("容器菜单被其它操作替换，已中止", pasteOperation);

            return;
        }

        // TARGET_RESUME 是「刚关掉下游探测、等 1 tick 再开目标」的过渡态，此刻 session 本来就是
        // null —— 不能当成菜单失效。之前这里漏了这个状态，导致所有需要探测下游的粘贴都在
        // 这一 tick 直接失败，日志就是“容器菜单已失效（可能被服务端关闭）”。
        // 「会话还在建立中」或「过渡态」不能按“菜单失效”判死：
        // OPENING / SAFETY_PROBE 的 session 尚未 ready 是正常的；
        // TARGET_RESUME 是关闭探测后、等 1 tick 再开目标的过渡态，session 本来就是 null。
        // 新增状态时务必同步维护 isSessionEstablishing()，否则会重现“探测第一 tick 必失败”。
        if (isSessionEstablishing(state) == false
                && (session == null || session.isReady() == false))
        {
            fail("容器菜单已失效（可能被服务端关闭）", pasteOperation);

            return;
        }

        stateTicks++;

        switch (state)
        {
            case OPENING -> tickOpening(minecraft);
            case SAFETY_PROBE -> tickSafetyProbe(minecraft);
            case TARGET_RESUME -> tickTargetResume(minecraft);
            case CLICKS -> tickClicks(minecraft);
            case VERIFY -> tickVerify(minecraft);
            default ->
            {
            }
        }
    }

    private static void startSafetyProbe(BlockPos probePos, ContainerFillSnapshot snapshot)
    {
        probeSnapshot = snapshot;
        ContainerFill.probePos = probePos == null ? null : probePos.immutable();
        session = ContainerFillSession.openProbe(Minecraft.getInstance(), probePos);

        if (session == null)
        {
            probeSnapshot = null;
            fail("无法打开下游容器（距离/界面限制），无法确认是否已满", true);

            return;
        }

        state = State.SAFETY_PROBE;
        stateTicks = 0;
        messageCooldown = 0;
        ContainerFillHighlight.setActive(targetPos, targetDimension);
        actionBar("正在检查漏斗下游容器…");
    }

    private static void tickSafetyProbe(Minecraft minecraft)
    {
        if (session == null || session.isClosed())
        {
            retryOrFail("下游容器在检查时被关闭");

            return;
        }

        if (session.tick() == false)
        {
            if (stateTicks % BUSY_MESSAGE_INTERVAL == 0)
            {
                actionBar("正在检查漏斗下游容器…");
            }

            return;
        }

        BlockPos probePos = session.pos();
        List<ItemStack> downstream = session.snapshotSlots();
        String error = ContainerFillSafety.evaluateProbe(downstream, probeSnapshot);

        closeSession();
        probeSnapshot = null;

        if (error != null)
        {
            fail(error, true, probePos);

            return;
        }

        // 等 1 tick，避免「关闭下游菜单」与「打开目标菜单」两个包挤在同一 tick。
        state = State.TARGET_RESUME;
        stateTicks = 0;
    }

    private static void tickTargetResume(Minecraft minecraft)
    {
        if (stateTicks < 1)
        {
            return;
        }

        if (targetPos == null)
        {
            fail("目标坐标丢失", true);

            return;
        }

        beginSession(targetPos);
    }

    private static void tickOpening(Minecraft minecraft)
    {
        if (session == null)
        {
            fail("容器菜单已失效", pasteOperation);

            return;
        }

        if (session.isClosed())
        {
            retryOrFail("服务端关闭了容器菜单");

            return;
        }

        if (session.tick() == false)
        {
            if (stateTicks % BUSY_MESSAGE_INTERVAL == 0)
            {
                actionBar(pasteOperation ? "粘贴进行中：正在打开容器…" : "复制中：正在打开容器…");
            }

            return;
        }

        if (pasteOperation)
        {
            beginPastePlan(minecraft);
        }
        else
        {
            finishCopy(minecraft);
        }
    }

    // ==================================================================
    // 复制完成
    // ==================================================================

    private static void finishCopy(Minecraft minecraft)
    {
        BlockState blockState = minecraft.level.getBlockState(session.pos());

        if (ContainerFillBlockType.isSupportedContainer(blockState) == false
                || ContainerFillBlockType.blockId(blockState).equals(session.blockId()) == false)
        {
            fail("容器在复制过程中发生了变化", false);

            return;
        }

        List<ItemStack> slots = session.snapshotSlots();
        boolean[] disabled = session.crafterDisabled();
        ContainerFillSnapshot snapshot = new ContainerFillSnapshot(session.blockId(), slots, disabled);

        String slice = fillType() == ConfigEnums.ContainerFillType.AB ? nextCopySliceLabel() : "";
        storeSnapshot(snapshot);

        String containerName = blockState.getBlock().getName().getString();
        chat("已复制" + sliceSuffix(slice) + " " + containerName + "：" + describeSnapshot(snapshot));

        closeSession();
        state = State.IDLE;
        ContainerFillHighlight.clearActive();
    }

    private static void storeSnapshot(ContainerFillSnapshot snapshot)
    {
        if (fillType() == ConfigEnums.ContainerFillType.SINGLE)
        {
            singleSnapshot = snapshot;

            return;
        }

        if (snapshotA == null)
        {
            snapshotA = snapshot;
            abCopyTarget = 1;
        }
        else if (snapshotB == null)
        {
            snapshotB = snapshot;
            abCopyTarget = 0;
        }
        else if (abCopyTarget == 0)
        {
            snapshotA = snapshot;
            abCopyTarget = 1;
        }
        else
        {
            snapshotB = snapshot;
            abCopyTarget = 0;
        }
    }

    // ==================================================================
    // 粘贴计划 / 执行
    // ==================================================================

    private static void beginPastePlan(Minecraft minecraft)
    {
        ContainerFillSnapshot snapshot = selectPasteSnapshot();

        if (snapshot == null)
        {
            fail("快照丢失，请重新复制", true);

            return;
        }

        if (pseudoSingle)
        {
            actionBar("当前只有一份容器数据，按伪单片模式粘贴");
        }

        ContainerFillPlanner.Plan plan = ContainerFillPlanner.plan(session.menu(), minecraft.player,
                session.containerSlotIds(), snapshot);

        if (plan.failed())
        {
            fail(plan.error(), true);

            return;
        }

        // 合成器：先把所有槽位临时解锁，否则 disabled 槽拒绝放物品；最终锁定状态在校验后还原。
        enableCrafterSlotsForFill();

        pendingClicks = plan.clicks();
        expectedSlots = plan.expected();
        clickIndex = 0;
        state = State.CLICKS;
        stateTicks = 0;

        XtweakLog.info(LOG_TAG, "粘贴", "开始：点击 {} 次，容器 {} @ {}，片={}",
                pendingClicks.size(), shortId(session.blockId()), session.pos().toShortString(),
                pastingSliceLabel.isEmpty() ? "单类" : pastingSliceLabel);
        actionBar("粘贴进行中" + sliceSuffix(pastingSliceLabel) + "…");
    }

    private static void enableCrafterSlotsForFill()
    {
        if (session == null || session.menu() instanceof net.minecraft.world.inventory.CrafterMenu == false)
        {
            return;
        }

        for (int i = 0; i < session.containerSlotCount(); i++)
        {
            session.setCrafterEnabled(i, true);
        }
    }

    private static void tickClicks(Minecraft minecraft)
    {
        if (session == null)
        {
            fail("容器菜单已失效", true);

            return;
        }

        int budget = MAX_CLICKS_PER_TICK;

        while (budget-- > 0 && clickIndex < pendingClicks.size())
        {
            ContainerFillPlanner.ClickOp op = pendingClicks.get(clickIndex);
            session.clickMenuSlot(op.menuSlot(), op.button(), op.clickType());
            clickIndex++;
        }

        if (clickIndex >= pendingClicks.size())
        {
            clearCursorFallback(minecraft);
            state = State.VERIFY;
            verifyTicks = 0;
        }
        else if (stateTicks % BUSY_MESSAGE_INTERVAL == 0)
        {
            int percent = pendingClicks.isEmpty() ? 100 : clickIndex * 100 / pendingClicks.size();
            actionBar("粘贴进行中" + sliceSuffix(pastingSliceLabel) + "… " + percent + "%");
        }
    }

    /**
     * 收尾保险：计划执行完后光标必须为空。
     * 创造模式直接点界面外丢弃（不写回背包）；生存模式优先放回空背包格，找不到就保留给 close 处理，
     * 绝不把服务端光标物品静默吞掉。
     */
    private static void clearCursorFallback(Minecraft minecraft)
    {
        if (session == null || session.isReady() == false || session.isCursorEmpty())
        {
            return;
        }

        if (minecraft.player == null)
        {
            return;
        }

        if (minecraft.player.getAbilities().instabuild)
        {
            session.clickMenuSlot(-999, 0, net.minecraft.world.inventory.ClickType.PICKUP);

            return;
        }

        for (int i = 0; i < 36; i++)
        {
            if (minecraft.player.getInventory().getItem(i).isEmpty())
            {
                session.clickPlayerInventory(i, 0, net.minecraft.world.inventory.ClickType.PICKUP);

                return;
            }
        }

        XtweakLog.warn(LOG_TAG, "收尾", "光标仍有物品且背包没有空位，交由关闭菜单时原版退回");
    }

    private static void tickVerify(Minecraft minecraft)
    {
        verifyTicks++;

        if (verifyTicks < VERIFY_WAIT_TICKS)
        {
            return;
        }

        if (session == null || session.isReady() == false)
        {
            fail("容器菜单已失效，粘贴可能未完成", true);

            return;
        }

        List<ItemStack> actual = session.snapshotSlots();

        if (actual.size() != expectedSlots.size())
        {
            fail("粘贴校验失败：槽数不一致", true);

            return;
        }

        for (int i = 0; i < actual.size(); i++)
        {
            if (stacksEqual(actual.get(i), expectedSlots.get(i)) == false)
            {
                fail("粘贴校验失败：第 " + (i + 1) + " 格内容不对", true);

                return;
            }
        }

        // 合成器锁定状态最后还原（先放物品、后上锁）。
        applyCrafterLockStates();

        ContainerFillSnapshot completedSnapshot = selectPasteSnapshot();
        advanceAbPasteIndex();

        closeSession();
        state = State.IDLE;
        ContainerFillHighlight.clearActive();
        ContainerFillHighlight.clearFailed();
        if (pasteOperation)
        {
            actionBar("粘贴完成" + sliceSuffix(pastingSliceLabel)
                    + (completedSnapshot == null ? "" : "：" + summarizeSnapshot(completedSnapshot)));
        }
        else
        {
            actionBar("复制完成");
        }
        XtweakLog.info(LOG_TAG, "粘贴", "完成校验通过");
    }

    private static void applyCrafterLockStates()
    {
        ContainerFillSnapshot snapshot = selectPasteSnapshot();

        if (snapshot == null || session == null)
        {
            return;
        }

        if (session.menu() instanceof net.minecraft.world.inventory.CrafterMenu == false)
        {
            return;
        }

        for (int i = 0; i < snapshot.slotCount() && i < snapshot.crafterDisabled().length; i++)
        {
            boolean shouldBeDisabled = snapshot.crafterDisabled()[i];
            session.setCrafterEnabled(i, shouldBeDisabled == false);
        }
    }

    private static void advanceAbPasteIndex()
    {
        if (fillType() == ConfigEnums.ContainerFillType.AB && snapshotA != null && snapshotB != null)
        {
            abPasteIndex = abPasteIndex == 0 ? 1 : 0;
        }
    }

    // ==================================================================
    // 失败 / 收尾
    // ==================================================================

    /** 开箱中途被服务端关闭时，最多重试两次（其它模组/服务端修正可能会顶掉菜单）。 */
    private static void retryOrFail(String reason)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)
        {
            minecraft.setScreen(null);
        }

        if (openRetries < 2 && targetPos != null)
        {
            openRetries++;

            boolean wasProbe = state == State.SAFETY_PROBE;
            closeSession();
            ContainerFillHighlight.clearActive();

            if (wasProbe)
            {
                // 探测失败时不能“降级成不探测直接开目标”，否则会在没确认下游是否满的情况下
                // 粘贴，可能漏物品。这里重试探测；仍失败就明确中止。
                if (probePos == null)
                {
                    fail("下游探测状态丢失，已中止", true);

                    return;
                }

                session = ContainerFillSession.openProbe(Minecraft.getInstance(), probePos);

                if (session == null)
                {
                    fail("重新打开下游容器失败，无法确认是否已满，已中止", true);

                    return;
                }

                state = State.SAFETY_PROBE;
                stateTicks = 0;

                return;
            }

            state = State.TARGET_RESUME;
            stateTicks = 0;
            ContainerFillHighlight.setActive(targetPos, targetDimension);
            actionBar("容器菜单被关闭，正在重试…（" + openRetries + "/2）");

            return;
        }

        fail(reason, pasteOperation);
    }

    private static void fail(String message, boolean highlightFailed)
    {
        fail(message, highlightFailed, null);
    }

    private static void fail(String message, boolean highlightFailed, BlockPos extraHighlight)
    {
        XtweakLog.warn(LOG_TAG, "失败", "{}", message);

        if (highlightFailed && targetPos != null)
        {
            ContainerFillHighlight.setFailed(targetPos, targetDimension);
        }

        // 无论界面是探测泄漏还是操作过程中被打开，失败后都关掉容器界面，避免“卡在下方容器 UI”。
        // （玩家背包界面也在这里关掉：本次操作已经中止，界面不该继续吞输入。）
        try
        {
            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)
            {
                XtweakLog.info(LOG_TAG, "失败", "关闭残留容器界面：{} containerId={}",
                        screen.getClass().getSimpleName(), screen.getMenu() == null ? -1 : screen.getMenu().containerId);
                minecraft.setScreen(null);
            }
        }
        catch (Throwable ignored)
        {
        }

        if (highlightFailed && extraHighlight != null)
        {
            ContainerFillHighlight.setSecondaryFailed(extraHighlight, targetDimension);
        }

        ContainerFillHighlight.clearActive();
        closeSession();
        state = State.IDLE;
        pendingClicks = List.of();
        expectedSlots = List.of();
        actionBar(message);
    }

    private static void abortSession(String reason)
    {
        if (state == State.IDLE && session == null)
        {
            return;
        }

        if (session != null)
        {
            session.close();
            session = null;
        }

        state = State.IDLE;
        pendingClicks = List.of();
        expectedSlots = List.of();
        ContainerFillHighlight.clearActive();
    }

    private static void closeSession()
    {
        if (session != null)
        {
            session.close();
            session = null;
        }
    }

    // ==================================================================
    // 工具
    // ==================================================================

    private static String currentPasteSliceLabel()
    {
        if (fillType() == ConfigEnums.ContainerFillType.SINGLE)
        {
            return "";
        }

        boolean hasA = snapshotA != null;
        boolean hasB = snapshotB != null;

        if (hasA && hasB)
        {
            return abPasteIndex == 0 ? "A" : "B";
        }

        if (hasA)
        {
            return "A";
        }

        return hasB ? "B" : "";
    }

    private static String nextCopySliceLabel()
    {
        if (snapshotA == null)
        {
            return "A";
        }

        if (snapshotB == null)
        {
            return "B";
        }

        return abCopyTarget == 0 ? "A" : "B";
    }

    private static String sliceSuffix(String label)
    {
        return label == null || label.isEmpty() ? "" : "（" + label + "片）";
    }

    /** 这些状态下 session 尚未 ready 或本来为 null，是正常过渡，不应判“菜单失效”。 */
    private static boolean isSessionEstablishing(State value)
    {
        return value == State.OPENING
                || value == State.SAFETY_PROBE
                || value == State.TARGET_RESUME;
    }

    private static boolean isFeatureOn()
    {
        return XTweakConfigs.Features.CONTAINER_FILL.getBooleanValue();
    }

    private static ConfigEnums.ContainerFillType fillType()
    {
        Object value = ContainerFillConfig.FILL_TYPE.getOptionListValue();

        return value instanceof ConfigEnums.ContainerFillType type ? type : ConfigEnums.ContainerFillType.SINGLE;
    }

    private static void clearSnapshots()
    {
        singleSnapshot = null;
        snapshotA = null;
        snapshotB = null;
        abCopyTarget = 0;
        abPasteIndex = 0;
    }

    private static boolean stacksEqual(ItemStack a, ItemStack b)
    {
        if (a == null || a.isEmpty())
        {
            return b == null || b.isEmpty();
        }

        if (b == null || b.isEmpty())
        {
            return false;
        }

        return a.getCount() == b.getCount() && ItemStack.isSameItemSameComponents(a, b);
    }

    private static String summarizeSnapshot(ContainerFillSnapshot snapshot)
    {
        if (snapshot == null || snapshot.isEmpty())
        {
            return "空";
        }

        int kinds = 0;
        int count = 0;
        String first = null;

        for (ItemStack stack : snapshot.slots())
        {
            if (stack == null || stack.isEmpty())
            {
                continue;
            }

            kinds++;
            count += stack.getCount();

            if (first == null)
            {
                first = stack.getHoverName().getString() + "×" + stack.getCount();
            }
        }

        return first + (kinds > 1 ? " 等 " + kinds + " 项/" + count + " 个" : "");
    }

    private static String describeSnapshot(ContainerFillSnapshot snapshot)
    {
        if (snapshot.isEmpty())
        {
            return "空";
        }

        List<String> parts = new ArrayList<>();

        for (int i = 0; i < snapshot.slotCount() && parts.size() < 9; i++)
        {
            ItemStack stack = snapshot.slots().get(i);

            if (stack != null && stack.isEmpty() == false)
            {
                parts.add((i + 1) + "槽 " + stack.getHoverName().getString() + "×" + stack.getCount());
            }
        }

        if (parts.isEmpty())
        {
            return "空";
        }

        return parts.size() > 9 ? String.join("；", parts.subList(0, 9)) + "…" : String.join("；", parts);
    }

    private static String shortId(String id)
    {
        int index = id == null ? -1 : id.indexOf(':');

        return index >= 0 ? id.substring(index + 1) : String.valueOf(id);
    }

    private static void actionBar(String message)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null)
        {
            player.displayClientMessage(Component.literal("[容器填充] " + message), true);
        }
    }

    private static void chat(String message)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null)
        {
            player.displayClientMessage(Component.literal("[容器填充] " + message), false);
        }
    }
}
