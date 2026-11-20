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

public final class ContainerFill
{
    public static final String FEATURE_ID = "containerFill";

    private static final String LOG_TAG = "容器填充";

    private static final int MAX_CLICKS_PER_TICK = 4;

    private static final int VERIFY_WAIT_TICKS = 3;

    private static final int BUSY_MESSAGE_INTERVAL = 20;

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
    private static int abCopyTarget;
    private static int abPasteIndex;

    private static BlockPos targetPos;
    private static BlockPos probePos;
    private static ResourceKey<Level> targetDimension;
    private static String targetBlockId;
    private static boolean pasteOperation;
    private static boolean pseudoSingle;
    private static ContainerFillSnapshot probeSnapshot;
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


    public static void installHotkeyCallbacks()
    {
        ContainerFillConfig.MODE_TOGGLE_HOTKEY.getKeybind().setCallback(
                (action, key) -> toggleMode());

        ContainerFillConfig.ACTION_HOTKEY.getKeybind().setCallback(
                (action, key) -> tryAction());

        ContainerFillConfig.CLEAR_HOTKEY.getKeybind().setCallback(
                (action, key) -> clearSnapshotsFromHotkey());
    }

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

    private static boolean tryAction()
    {
        return tryAction(Minecraft.getInstance().hitResult);
    }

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


    public static void onClientTick(Minecraft minecraft)
    {
        if (minecraft == null)
        {
            return;
        }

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
