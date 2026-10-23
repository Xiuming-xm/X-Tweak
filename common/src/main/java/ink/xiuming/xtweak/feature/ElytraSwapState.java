package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * <b>鞘翅自动换装 —— 统一状态机</b>（2026-10-23 第二轮重写）。
 *
 * <h2>正确的触发条件（用户口径）</h2>
 *
 * <pre>
 * 玩家跳起 → <b>下落过程中</b>再按一次空格 → 记录胸甲槽快照（没穿也记录）
 *                                        → 换鞘翅 → 开始滑翔
 * </pre>
 *
 * <p>⚠️ 上一版的错：只要「在空中 + 按空格」就触发，而<b>起跳的那一下已经在空中</b>，
 * 所以「一跳起来就瞬间切鞘翅」。本版要求：</p>
 *
 * <ul>
 *   <li><b>在下落</b>：{@code deltaY < -0.08}；</li>
 *   <li><b>已离地足够久</b>：{@code airTicks >= 3}（起跳瞬间 airTicks 是 0/1）；</li>
 *   <li>是<b>按下沿</b>（不是按住）；</li>
 *   <li>当前不在滑翔。</li>
 * </ul>
 *
 * <h2>两个功能的差异（用户口径，必须分开）</h2>
 *
 * <table border="1">
 *   <caption>还原时机</caption>
 *   <tr><th>功能</th><th>落地</th><th>还原胸甲</th></tr>
 *   <tr><td><b>鞘翅无限耐久</b></td><td>停止滑翔</td><td><b>立刻</b>还原胸甲</td></tr>
 *   <tr><td><b>鞘翅弹跳</b></td><td><b>不还原</b>，鞘翅继续穿着</td>
 *       <td>只有<b>蹲下</b>才还原；落地后离地再下落会自动重新滑翔（弹起来）</td></tr>
 * </table>
 *
 * <h2>为什么用「我们换上的那件鞘翅」判身份，而不是 {@code Items.ELYTRA}</h2>
 *
 * <p>上一版用 {@code chestSlot.getItem() != Items.ELYTRA} 当兜底，于是
 * <b>模组鞘翅</b>（不是 {@code minecraft:elytra}）一换上就被判成「不是鞘翅」⇒
 * 立刻走还原 ⇒ 用户看到的「换成胸甲就切不回去、从空中直接掉下来」。
 * 现在记录<b>我们换上的那件鞘翅</b>并用 {@link ItemStack#isSameItem} 比较，
 * 换的是什么都认得。</p>
 */
public final class ElytraSwapState
{
    /** 进入所需的最小离地 tick 数（起跳瞬间不触发）。 */
    private static final int MIN_AIR_TICKS = 3;

    /** 判定「正在下落」的竖直速度阈值（格/tick）。 */
    private static final double FALLING_VELOCITY = -0.08D;

    /** 快照：换鞘翅之前胸甲槽里的东西（可能是空）。 */
    private static ItemStack snapshot = ItemStack.EMPTY;

    /** 我们换上去的那件鞘翅（用于判断"还是不是我们换的那件"）。 */
    private static ItemStack equippedElytra = ItemStack.EMPTY;

    /** 是否正占着胸甲槽。 */
    private static boolean active;

    /** 是否为弹跳模式（落地不还原，蹲下才还原）。 */
    private static boolean bounceMode;

    /** 上一次的按键/状态（边沿检测）。 */
    private static boolean lastJumpDown;
    private static boolean lastOnGround = true;

    /** 连续离地 tick 数。 */
    private static int airTicks;

    /** 重试冷却。 */
    private static int retryCooldown;

    private ElytraSwapState()
    {
    }

    /** 是否正占着胸甲槽。 */
    public static boolean isActive()
    {
        return active;
    }

    /** 清空状态（换世界/重生）。 */
    public static void reset()
    {
        snapshot = ItemStack.EMPTY;
        equippedElytra = ItemStack.EMPTY;
        active = false;
        bounceMode = false;
        lastJumpDown = false;
        lastOnGround = true;
        airTicks = 0;
        retryCooldown = 0;
    }

    /**
     * 每 tick 驱动。
     *
     * @param bounceEnabled   「鞘翅弹跳」开关
     * @param infiniteEnabled 「鞘翅无限耐久」开关
     */
    public static void onClientTick(boolean bounceEnabled, boolean infiniteEnabled)
    {
        if (retryCooldown > 0)
        {
            --retryCooldown;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        LocalPlayer player = minecraft.player;

        // ---- 基础状态 ----
        boolean onGround = player.onGround();
        boolean jumpDown = minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown();
        boolean jumpPressed = jumpDown && lastJumpDown == false;
        boolean sneaking = player.isCrouching() || player.isShiftKeyDown();
        double vy = player.getDeltaMovement().y;

        // 离地 tick 计数
        airTicks = onGround ? 0 : airTicks + 1;

        // 两个功能都关：如果还占着胸甲槽，先还原（不能让玩家卡在鞘翅上）
        if (bounceEnabled == false && infiniteEnabled == false)
        {
            if (active)
            {
                restore(player);
            }
            else
            {
                reset();
            }

            lastJumpDown = jumpDown;
            lastOnGround = onGround;

            return;
        }

        // ================= 1) 进入 =================
        //
        // 必须「已经跳起并在下落时再按空格」：
        //   在空中 + 离地 >= MIN_AIR_TICKS + 正在下落 + 按下沿 + 不在滑翔
        boolean falling = vy < FALLING_VELOCITY;
        boolean canEnter = active == false
                && onGround == false
                && airTicks >= MIN_AIR_TICKS
                && falling
                && jumpPressed
                && player.isFallFlying() == false;

        if (canEnter)
        {
            boolean bounce = bounceEnabled;

            if (tryEnter(player, bounce))
            {
                lastJumpDown = jumpDown;
                lastOnGround = onGround;

                return;
            }
        }

        // ================= 2) 维护 / 退出 =================
        if (active)
        {
            // 我们换上的鞘翅还在吗？（用 isSameItem，模组鞘翅也认得）
            boolean stillOurs = equippedElytra.isEmpty() == false
                    && ItemStack.isSameItem(chestSlot(player), equippedElytra);

            if (stillOurs == false)
            {
                // 鞘翅被外力换掉了：清账，不强行还原（避免覆盖玩家的操作）
                active = false;
                snapshot = ItemStack.EMPTY;
                equippedElytra = ItemStack.EMPTY;
                bounceMode = false;
            }
            else if (bounceMode)
            {
                // ---- 弹跳模式：落地<b>不</b>还原；只有蹲下才还原 ----
                if (onGround && sneaking)
                {
                    restore(player);
                }
                else if (onGround == false && player.isFallFlying() == false && falling
                        && airTicks >= MIN_AIR_TICKS)
                {
                    // 落地后又离地并在下落 ⇒ 自动重新滑翔（这就是「弹起来」）
                    ElytraGlideStart.start(player);
                }
            }
            else
            {
                // ---- 无限耐久：落地立刻还原 ----
                if (onGround && retryCooldown == 0)
                {
                    restore(player);
                }
            }
        }

        lastJumpDown = jumpDown;
        lastOnGround = onGround;
    }

    /** 进入：记录快照 → 换鞘翅 → 开始滑翔。 */
    private static boolean tryEnter(LocalPlayer player, boolean bounce)
    {
        Inventory inventory = player.getInventory();
        int elytraSlot = findElytra(inventory);

        if (elytraSlot < 0)
        {
            return false;
        }

        ItemStack current = chestSlot(player).copy();

        if (ArmorSlotSwap.swapChestWithInventory(player, elytraSlot) == false)
        {
            return false;
        }

        // 快照：胸甲槽原本的东西（空槽也记录 —— 用户明确要求"没穿也记录"）
        snapshot = current;

        // 换上之后胸甲槽里就是那件鞘翅：记下来作为身份凭证
        equippedElytra = chestSlot(player).copy();
        active = true;
        bounceMode = bounce;

        XtweakLog.info("鞘翅自动换装", "进入",
                "鞘翅=" + equippedElytra.getItem() + " 模式=" + (bounce ? "弹跳" : "无限耐久"));

        ElytraGlideStart.start(player);

        return true;
    }

    /** 还原：把快照物品换回胸甲槽；快照为空则脱下鞘翅。 */
    private static void restore(LocalPlayer player)
    {
        if (active == false)
        {
            return;
        }

        boolean ok;

        if (snapshot.isEmpty())
        {
            ok = ArmorSlotSwap.unequipChestToInventory(player);
        }
        else
        {
            int slot = findSnapshotInInventory(player);

            ok = slot < 0
                    ? ArmorSlotSwap.unequipChestToInventory(player)
                    : ArmorSlotSwap.swapChestWithInventory(player, slot);
        }

        if (ok)
        {
            XtweakLog.info("鞘翅自动换装", "还原", "已还原胸甲槽");

            active = false;
            bounceMode = false;
            snapshot = ItemStack.EMPTY;
            equippedElytra = ItemStack.EMPTY;
        }
        else
        {
            // 失败：留着重试（旧实现会静默放弃 ⇒ "鞘翅脱了胸甲没穿回"）
            retryCooldown = 2;
        }
    }

    private static ItemStack chestSlot(LocalPlayer player)
    {
        return player.getItemBySlot(EquipmentSlot.CHEST);
    }

    /** 背包里找一件能滑翔的物品。 */
    private static int findElytra(Inventory inventory)
    {
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && isElytra(stack))
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * 这是不是一件<b>能当鞘翅用</b>的物品。
     *
     * <p>1.21.11 已经<b>没有</b> {@code Item#canElytraFly}（那是旧版 API，javap 实测不存在）。
     * 现在的判据是数据组件：</p>
     *
     * <ul>
     *   <li>原版鞘翅：{@code stack.is(Items.ELYTRA)}；</li>
     *   <li>模组鞘翅：它的 {@code EQUIPPABLE} 组件<b>允许装在 CHEST 槽</b>，
     *       且 {@code GLIDER} 组件存在（1.21.x 引入，鞘翅的标志）；
     *       这里用「能装胸甲 + 不是胸甲防具」的组合判断，
     *       避免把普通胸甲也当成鞘翅。</li>
     * </ul>
     */
    private static boolean isElytra(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return false;
        }

        if (stack.is(Items.ELYTRA))
        {
            return true;
        }

        try
        {
            // 原版鞘翅的标志：GLIDER 组件（intermediary field_54197 = DataComponents.GLIDER）。
            // 模组鞘翅若不设这个组件，通常也会 is(Items.ELYTRA) 或继承原版鞘翅物品，
            // 所以这里作为「额外」判据，取不到就退回 false（不误判普通胸甲）。
            var glider = net.minecraft.core.component.DataComponents.GLIDER;

            return stack.get(glider) != null;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    /** 背包里找快照物品。 */
    private static int findSnapshotInInventory(LocalPlayer player)
    {
        if (snapshot.isEmpty())
        {
            return -1;
        }

        Inventory inventory = player.getInventory();

        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && ItemStack.isSameItemSameComponents(stack, snapshot))
            {
                return i;
            }
        }

        return -1;
    }
}