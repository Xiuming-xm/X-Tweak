package ink.xiuming.xtweak.feature.containerfill;

import java.util.ArrayList;
import java.util.List;

import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 「静默容器会话」—— 真实右键开容器菜单，但不渲染界面。
 *
 * <p>做法与 UniTerm 的隐形菜单同源：</p>
 * <ol>
 *   <li>对目标方块发一次 {@code useItemOn}，让服务端正常创建容器菜单；</li>
 *   <li>{@code ClientPacketListener.handleOpenScreen} 里的 {@code MenuScreens.create(...)} 被
 *       {@link ink.xiuming.xtweak.mixin.ClientPacketListenerMixin} 拦掉 —— 不建界面；</li>
 *   <li>用服务端下发的菜单类型 + containerId 手动 {@code type.create(id, inventory)} 建一份
 *       客户端菜单镜像，并赋给 {@code player.containerMenu}，这样后续
 *       {@code handleInventoryMouseClick} 的 containerId / 槽位号才有效；</li>
 *   <li>等 {@code handleContainerContent}（全量槽位）到达后再读/点；</li>
 *   <li>收尾发 {@code ServerboundContainerClosePacket} 并把 {@code containerMenu} 复位。</li>
 * </ol>
 *
 * <p>整个过程不设置 {@code Minecraft.screen}，所以玩家看不到任何容器界面。玩家一旦自己打开
 * 界面（例如背包），由 {@link ContainerFill} 检测到并中止。</p>
 */
public final class ContainerFillSession
{
    private static final String LOG_TAG = "容器填充";

    /** 等 OpenScreen + 内容包的超时（tick）。 */
    private static final int OPEN_TIMEOUT_TICKS = 50;

    /** 内容包到达后再等几个 tick 才算「稳定」（防止半同步）。 */
    private static final int SETTLE_TICKS = 2;

    private static ContainerFillSession active;

    /** 正在由本模组内部发起开箱交互（MinecraftSetScreen/交互守卫要放过）。 */
    private static boolean internalOpen;

    private final Minecraft minecraft;
    private final BlockPos pos;
    private final BlockState originalState;
    private final String blockId;
    private final int expectedContainerSlots;
    private final boolean strictSlots;
    /** 探测会话（读下游容器内容）：没有期望菜单类型，需要按“任意容器界面”抑制 GUI。 */
    private final boolean probe;
    private final MenuType<?> expectedMenuType;

    private AbstractContainerMenu menu;
    private Component title;
    private int containerId = -1;
    private int ticks;
    private int settleTicks;
    private boolean openRequested;
    private boolean opened;
    private boolean contentSeen;
    private boolean closed;
    private List<Integer> containerSlotIds = List.of();

    private ContainerFillSession(Minecraft minecraft, BlockPos pos, boolean strictSlots)
    {
        this.minecraft = minecraft;
        this.pos = pos.immutable();
        this.strictSlots = strictSlots;
        this.probe = strictSlots == false;
        ClientLevel level = minecraft.level;
        this.originalState = level == null ? null : level.getBlockState(pos);
        this.blockId = this.originalState == null ? "" : ContainerFillBlockType.blockId(this.originalState);
        this.expectedContainerSlots = ContainerFillBlockType.containerSlots(this.originalState);
        this.expectedMenuType = strictSlots ? ContainerFillBlockType.menuType(this.originalState) : null;
    }

    /**
     * 打开一个静默容器会话。
     *
     * @return 会话对象；启动失败返回 {@code null}（调用方负责提示）
     */
    public static ContainerFillSession open(Minecraft minecraft, BlockPos pos)
    {
        return open(minecraft, pos, true);
    }

    /**
     * 打开一个「探测」会话：不要求槽数等于方块类型的标准槽数（下游可能是大箱子等）。
     */
    public static ContainerFillSession openProbe(Minecraft minecraft, BlockPos pos)
    {
        return open(minecraft, pos, false);
    }

    private static ContainerFillSession open(Minecraft minecraft, BlockPos pos, boolean strictSlots)
    {
        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null || minecraft.level == null)
        {
            return null;
        }

        if (active != null)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "已有静默会话未结束，拒绝再开一个");

            return null;
        }

        if (minecraft.screen != null)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "玩家当前有界面打开，无法静默开箱");

            return null;
        }

        // 原版“潜行 + 手持物品”不会把右键交给方块。这里只让**服务端**临时以为玩家站起来了
        // （发一帧 Input.shift=false），客户端仍保持潜行视角/模型；开箱包发完后立刻恢复。
        boolean sneaking = minecraft.player.isSecondaryUseActive();
        Input previousInput = null;
        boolean releasedServerSneak = false;

        if (sneaking && minecraft.player.getMainHandItem().isEmpty() == false
                && minecraft.getConnection() != null)
        {
            Input last = minecraft.player.getLastSentInput();

            if (last == null)
            {
                last = Input.EMPTY;
            }

            previousInput = last;
            Input released = new Input(last.forward(), last.backward(), last.left(), last.right(),
                    last.jump(), false, last.sprint());
            minecraft.getConnection().send(new ServerboundPlayerInputPacket(released));
            releasedServerSneak = true;
        }

        if (minecraft.player.containerMenu != minecraft.player.inventoryMenu)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "玩家当前还挂着其它容器菜单");

            return null;
        }

        ContainerFillSession session = new ContainerFillSession(minecraft, pos, strictSlots);

        if (session.expectedContainerSlots <= 0 && strictSlots)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "不是支持的容器方块：{}", session.blockId);

            return null;
        }

        active = session;
        session.openRequested = true;

        LocalPlayer player = minecraft.player;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);

        try
        {
            internalOpen = true;
            minecraft.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "发送开箱交互失败：{}", e.toString());
            active = null;

            return null;
        }
        finally
        {
            internalOpen = false;

            if (releasedServerSneak && previousInput != null && minecraft.getConnection() != null)
            {
                // 恢复服务端的潜行输入；客户端从未真的站起来。
                minecraft.getConnection().send(new ServerboundPlayerInputPacket(previousInput));
            }
        }

        XtweakLog.info(LOG_TAG, "静默会话", "发起静默开箱：{} @ {}（probe={}，服务端临时松开潜行={}）",
                session.blockId, pos.toShortString(), session.probe, releasedServerSneak);
        XtweakLog.debug(LOG_TAG, "静默会话", "已发送静默开箱请求：{} @ {}（服务端临时松开潜行={}）",
                session.blockId, pos.toShortString(), releasedServerSneak);

        return session;
    }

    // ==================================================================
    // mixin 回调
    // ==================================================================

    /**
     * 由 {@code handleOpenScreen} 的 TAIL 调用：原版已经完成 {@code MenuScreens.create}
     * （创建了菜单并赋给 {@code player.containerMenu}），这里只记录下来。
     */
    public static void onOpenScreenPacket(int containerId, MenuType<?> type)
    {
        ContainerFillSession session = active;

        if (session == null || session.openRequested == false || session.opened)
        {
            return;
        }

        if (session.expectedMenuType != null && type != session.expectedMenuType)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "打开的不是期望的菜单类型：期望 {}，实际 {}",
                    session.expectedMenuType, type);

            session.fail();

            return;
        }

        Minecraft minecraft = session.minecraft;
        LocalPlayer player = minecraft.player;

        if (player == null || player.containerMenu == null)
        {
            XtweakLog.warn(LOG_TAG, "静默会话", "服务端开了菜单，但客户端菜单为空");
            session.fail();

            return;
        }

        session.menu = player.containerMenu;
        session.containerId = containerId;
        session.opened = true;

        XtweakLog.debug(LOG_TAG, "静默会话", "菜单已建立：type={} containerId={}", type, containerId);
    }

    /** 全量槽位包到达。 */
    public static void onContentPacket(int containerId)
    {
        ContainerFillSession session = active;

        if (session != null && session.containerId == containerId && session.opened)
        {
            session.contentSeen = true;
            session.settleTicks = 0;
        }
    }

    /** 服务端主动关闭菜单。 */
    public static void onClosePacket(int containerId)
    {
        ContainerFillSession session = active;

        if (session == null || session.containerId != containerId)
        {
            return;
        }

        session.closed = true;
        session.menu = null;
        session.containerSlotIds = List.of();
        active = null;

        LocalPlayer player = session.minecraft.player;

        if (player != null && player.containerMenu != player.inventoryMenu)
        {
            player.containerMenu = player.inventoryMenu;
        }
    }

    /** 是否正在由本模组内部发起开箱（交互守卫要放过）。 */
    public static boolean isOpeningInternally()
    {
        return internalOpen;
    }

    /**
     * 开启「仅潜行时使用」+ 容器填充时，潜行右击白名单容器应被屏蔽（避免弹出原版 GUI）。
     */
    public static boolean shouldBlockSneakInteraction(LocalPlayer player,
            net.minecraft.world.phys.BlockHitResult hitResult)
    {
        if (internalOpen || player == null || hitResult == null)
        {
            return false;
        }

        if (ink.xiuming.xtweak.config.XTweakConfigs.Features.CONTAINER_FILL.getBooleanValue() == false
                || ink.xiuming.xtweak.config.ContainerFillConfig.ONLY_WHEN_SNEAKING.getBooleanValue() == false
                || player.isSecondaryUseActive() == false)
        {
            return false;
        }

        net.minecraft.client.multiplayer.ClientLevel level = minecraftLevel();

        if (level == null)
        {
            return false;
        }

        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(hitResult.getBlockPos());

        if (ContainerFillBlockType.isSupportedContainer(state) == false)
        {
            return false;
        }

        return true;
    }

    private static net.minecraft.client.multiplayer.ClientLevel minecraftLevel()
    {
        Minecraft minecraft = Minecraft.getInstance();

        return minecraft == null ? null : minecraft.level;
    }

    /** {@code Minecraft.setScreen} 兜底：只拦「我方正在等待的静默菜单」界面。 */
    public static boolean shouldSuppressScreen(Screen screen)
    {
        ContainerFillSession session = active;

        if (session == null || session.openRequested == false || session.closed)
        {
            return false;
        }

        if (!(screen instanceof AbstractContainerScreen<?> containerScreen))
        {
            return false;
        }

        // 已建立：按 containerId 精确匹配。
        if (session.opened && session.menu != null)
        {
            return containerScreen.getMenu() != null
                    && containerScreen.getMenu().containerId == session.containerId;
        }

        // 探测会话：读下游容器内容期间绝不能把任何容器界面弹出来（包括大箱子等
        // expectedMenuType 为 null 的情况）。
        if (session.probe)
        {
            return true;
        }

        // 等开箱阶段：setScreen 发生在原版建菜单过程中，此时 menu/containerId 还没记录，
        // 用「菜单类型」判断，避免误拦玩家自己打开的背包/其它界面。
        if (session.expectedMenuType == null)
        {
            return false;
        }

        return containerScreen.getMenu() != null
                && containerScreen.getMenu().getType() == session.expectedMenuType;
    }

    // ==================================================================
    // 状态
    // ==================================================================

    /** 每客户端 tick 推进一次；返回 true = 菜单 + 内容已稳定，可以读写。 */
    public boolean tick()
    {
        if (closed)
        {
            return false;
        }

        ticks++;

        if (opened == false || contentSeen == false)
        {
            if (ticks > OPEN_TIMEOUT_TICKS)
            {
                XtweakLog.warn(LOG_TAG, "静默会话", "等待静默菜单超时（containerId={}）", containerId);
                fail();

                return false;
            }

            return false;
        }

        settleTicks++;

        if (settleTicks < SETTLE_TICKS)
        {
            return false;
        }

        if (containerSlotIds.isEmpty())
        {
            containerSlotIds = collectContainerSlotIds();

            if (strictSlots && containerSlotIds.size() != expectedContainerSlots)
            {
                XtweakLog.warn(LOG_TAG, "静默会话",
                        "容器槽数不符：期望 {}，实际 {}（方块={}）",
                        expectedContainerSlots, containerSlotIds.size(), blockId);
                fail();

                return false;
            }
        }

        return true;
    }

    private void fail()
    {
        close();
    }

    /** 关闭会话：发关闭包 + 复位菜单。可重复调用。 */
    public void close()
    {
        if (closed)
        {
            return;
        }

        closed = true;
        Minecraft minecraft = this.minecraft;
        LocalPlayer player = minecraft.player;

        if (player != null && containerId >= 0 && minecraft.getConnection() != null)
        {
            try
            {
                minecraft.getConnection().send(new ServerboundContainerClosePacket(containerId));
            }
            catch (RuntimeException ignored)
            {
                // 连接已断时关闭包发不出去；本地复位仍然要做。
            }
        }

        if (player != null && menu != null && player.containerMenu == menu)
        {
            player.containerMenu = player.inventoryMenu;
        }

        menu = null;
        containerSlotIds = List.of();

        if (active == this)
        {
            active = null;
        }
    }

    // ==================================================================
    // 读写
    // ==================================================================

    public boolean isReady()
    {
        return closed == false && opened && contentSeen && menu != null && containerSlotIds.isEmpty() == false;
    }

    public BlockPos pos()
    {
        return this.pos;
    }

    public String blockId()
    {
        return this.blockId;
    }

    public AbstractContainerMenu menu()
    {
        return this.menu;
    }

    public int containerId()
    {
        return this.containerId;
    }

    public int containerSlotCount()
    {
        return containerSlotIds.size();
    }

    /** 容器槽在菜单里的列表下标（复制用；只读）。 */
    public List<Integer> containerSlotIds()
    {
        return this.containerSlotIds;
    }

    /** 服务端下发的菜单标题（可能为 null）。 */
    public Component title()
    {
        return this.title;
    }

    /** 容器槽（不含玩家背包槽）在 {@code menu.slots} 列表里的下标。 */
    public int menuSlotIndex(int containerIndex)
    {
        return containerIndex >= 0 && containerIndex < containerSlotIds.size() ? containerSlotIds.get(containerIndex) : -1;
    }

    /** 读取容器槽内容（副本；槽位无效时返回空）。 */
    public ItemStack getItem(int containerIndex)
    {
        int menuSlot = menuSlotIndex(containerIndex);
        Slot slot = menuSlot < 0 || menu == null ? null : menu.slots.get(menuSlot);
        ItemStack stack = slot == null ? ItemStack.EMPTY : slot.getItem();

        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    /** 读取全部容器槽（副本）。 */
    public List<ItemStack> snapshotSlots()
    {
        List<ItemStack> stacks = new ArrayList<>(containerSlotIds.size());

        for (int i = 0; i < containerSlotIds.size(); i++)
        {
            stacks.add(getItem(i));
        }

        return stacks;
    }

    /** 合成器每格是否 disabled（非合成器容器返回全 false）。 */
    public boolean[] crafterDisabled()
    {
        boolean[] disabled = new boolean[containerSlotIds.size()];

        if (menu instanceof CrafterMenu crafterMenu)
        {
            for (int i = 0; i < disabled.length; i++)
            {
                disabled[i] = crafterMenu.isSlotDisabled(containerSlotIds.get(i));
            }
        }

        return disabled;
    }

    /** 设置合成器槽位启用/禁用（会同时更新本地菜单并上报服务端）。 */
    public boolean setCrafterEnabled(int containerIndex, boolean enabled)
    {
        if (!(menu instanceof CrafterMenu crafterMenu))
        {
            return false;
        }

        int menuSlot = menuSlotIndex(containerIndex);

        if (menuSlot < 0)
        {
            return false;
        }

        try
        {
            crafterMenu.setSlotState(menuSlot, enabled);
            minecraft.gameMode.handleSlotStateChanged(menuSlot, containerId, enabled);

            return true;
        }
        catch (RuntimeException e)
        {
            XtweakLog.warn(LOG_TAG, "合成器", "切换槽位 {} 锁定状态失败：{}", menuSlot, e.toString());

            return false;
        }
    }

    /** 会话是否已被关闭/服务端关闭。 */
    public boolean isClosed()
    {
        return closed;
    }

    /** 对菜单槽列表下标发一次点击（供点击计划使用）。 */
    public void clickMenuSlot(int menuSlot, int button, ClickType clickType)
    {
        if (menu == null || (menuSlot < 0 && menuSlot != -999) || menuSlot >= menu.slots.size())
        {
            return;
        }

        minecraft.gameMode.handleInventoryMouseClick(containerId, menuSlot, button, clickType,
                minecraft.player);
    }

    /** 对某个容器槽发一次点击（PICKUP 等）。 */
    public void clickContainer(int containerIndex, int button, ClickType clickType)
    {
        int menuSlot = menuSlotIndex(containerIndex);

        if (menuSlot < 0 || menu == null)
        {
            return;
        }

        minecraft.gameMode.handleInventoryMouseClick(containerId, menuSlot, button, clickType,
                minecraft.player);
    }

    /** 对某个玩家背包索引发一次点击（用于放回/取出）。 */
    public void clickPlayerInventory(int inventoryIndex, int button, ClickType clickType)
    {
        int menuSlot = findPlayerMenuSlot(inventoryIndex);

        if (menuSlot < 0 || menu == null)
        {
            return;
        }

        minecraft.gameMode.handleInventoryMouseClick(containerId, menuSlot, button, clickType,
                minecraft.player);
    }

    /** 玩家背包索引 0..35 对应的菜单槽列表下标；没有返回 -1。 */
    public int findPlayerMenuSlot(int inventoryIndex)
    {
        if (menu == null)
        {
            return -1;
        }

        for (int i = 0; i < menu.slots.size(); i++)
        {
            Slot slot = menu.slots.get(i);

            if (slot.container instanceof net.minecraft.world.entity.player.Inventory
                    && slot.getContainerSlot() == inventoryIndex)
            {
                return i;
            }
        }

        return -1;
    }

    /** 光标是否为空（新一轮规划的硬前提）。 */
    public boolean isCursorEmpty()
    {
        return menu == null || menu.getCarried().isEmpty();
    }

    private List<Integer> collectContainerSlotIds()
    {
        List<Integer> ids = new ArrayList<>();

        if (menu == null)
        {
            return ids;
        }

        for (int i = 0; i < menu.slots.size(); i++)
        {
            Slot slot = menu.slots.get(i);

            if (slot.container instanceof net.minecraft.world.entity.player.Inventory == false
                    && slot.container instanceof ResultContainer == false)
            {
                ids.add(i);
            }
        }

        return ids;
    }
}
