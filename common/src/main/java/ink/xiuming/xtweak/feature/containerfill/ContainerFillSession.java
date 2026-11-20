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

public final class ContainerFillSession
{
    private static final String LOG_TAG = "容器填充";

    private static final int OPEN_TIMEOUT_TICKS = 50;

    private static final int SETTLE_TICKS = 2;

    private static ContainerFillSession active;

    private static boolean internalOpen;

    private final Minecraft minecraft;
    private final BlockPos pos;
    private final BlockState originalState;
    private final String blockId;
    private final int expectedContainerSlots;
    private final boolean strictSlots;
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

    public static ContainerFillSession open(Minecraft minecraft, BlockPos pos)
    {
        return open(minecraft, pos, true);
    }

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
                minecraft.getConnection().send(new ServerboundPlayerInputPacket(previousInput));
            }
        }

        XtweakLog.debug(LOG_TAG, "静默会话", "发起静默开箱：{} @ {}（probe={}，服务端临时松开潜行={}）",
                session.blockId, pos.toShortString(), session.probe, releasedServerSneak);

        return session;
    }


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

    public static void onContentPacket(int containerId)
    {
        ContainerFillSession session = active;

        if (session != null && session.containerId == containerId && session.opened)
        {
            session.contentSeen = true;
            session.settleTicks = 0;
        }
    }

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

    public static boolean isOpeningInternally()
    {
        return internalOpen;
    }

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

        if (session.opened && session.menu != null)
        {
            return containerScreen.getMenu() != null
                    && containerScreen.getMenu().containerId == session.containerId;
        }

        if (session.probe)
        {
            return true;
        }

        if (session.expectedMenuType == null)
        {
            return false;
        }

        return containerScreen.getMenu() != null
                && containerScreen.getMenu().getType() == session.expectedMenuType;
    }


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

    public List<Integer> containerSlotIds()
    {
        return this.containerSlotIds;
    }

    public Component title()
    {
        return this.title;
    }

    public int menuSlotIndex(int containerIndex)
    {
        return containerIndex >= 0 && containerIndex < containerSlotIds.size() ? containerSlotIds.get(containerIndex) : -1;
    }

    public ItemStack getItem(int containerIndex)
    {
        int menuSlot = menuSlotIndex(containerIndex);
        Slot slot = menuSlot < 0 || menu == null ? null : menu.slots.get(menuSlot);
        ItemStack stack = slot == null ? ItemStack.EMPTY : slot.getItem();

        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    public List<ItemStack> snapshotSlots()
    {
        List<ItemStack> stacks = new ArrayList<>(containerSlotIds.size());

        for (int i = 0; i < containerSlotIds.size(); i++)
        {
            stacks.add(getItem(i));
        }

        return stacks;
    }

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

    public boolean isClosed()
    {
        return closed;
    }

    public void clickMenuSlot(int menuSlot, int button, ClickType clickType)
    {
        if (menu == null || (menuSlot < 0 && menuSlot != -999) || menuSlot >= menu.slots.size())
        {
            return;
        }

        minecraft.gameMode.handleInventoryMouseClick(containerId, menuSlot, button, clickType,
                minecraft.player);
    }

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
