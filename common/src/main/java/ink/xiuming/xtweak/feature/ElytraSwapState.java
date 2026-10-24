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
 * <h2>身份判定与还原匹配（2026-10-23 修正）</h2>
 *
 * <p>鞘翅<b>就是原版鞘翅</b>（{@code Items.ELYTRA}），没有别的种类。</p>
 *
 * <ul>
 *   <li><b>是否还是我们换上的鞘翅</b>：只比<b>物品类型</b>（{@code isSameItem}）。
 *       不能比组件 —— 鞘翅耐久会随飞行下降，比组件会判成"不是了"从而误还原。</li>
 *   <li><b>还原快照物品</b>：同样只比<b>物品类型</b>。之前用
 *       {@code isSameItemSameComponents}，胸甲掉一点耐久就找不到 ⇒
 *       走"背包里没有"分支 ⇒ 只脱下鞘翅、胸甲悬空 —— 这正是用户报的
 *       「切成胸甲就切不回去、从空中直接掉下来」。</li>
 * </ul>
 */
public final class ElytraSwapState
{
    /** 进入所需的最小离地 tick 数（起跳瞬间不触发）。 */
    private static final int MIN_AIR_TICKS = 3;

    /** 判定「正在下落」的竖直速度阈值（格/tick）。 */
    private static final double FALLING_VELOCITY = -0.08D;

    /** SWAP 点击到服务端确认需要几 tick。 */
    private static final int SWAP_CONFIRM_TICKS = 4;

    /**
     * 换装后允许继续尝试「接上滑翔」的 tick 窗口。
     *
     * <p>为什么需要：换装（SWAP 点击）要等一 tick 服务端才确认，当刻
     * {@code tryToStartFallFlying()} 可能因为「胸甲槽还没同步成鞘翅」而返回 false
     * —— 用户实测的「第二步尝试滑翔然后瞬间恢复站立、飞不起来」就是它。</p>
     */
    private static final int GLIDE_RETRY_WINDOW = 10;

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

    /** 换装后经过的 tick 数（SWAP 确认窗口）。 */
    private static int confirmTicks;

    /** 重试冷却。 */
    private static int retryCooldown;

    /**
     * 换上鞘翅之后，还剩几 tick 可以继续尝试「接上滑翔」。
     *
     * <p>为什么需要重试：换装（SWAP 点击）<b>要等一 tick</b> 服务端才确认，
     * 当刻 {@code tryToStartFallFlying()} 可能因为"胸甲槽还没同步成鞘翅"而返回 false
     * —— 用户实测的「第二步尝试滑翔然后瞬间恢复站立、飞不起来」就是它。
     * 这里给它几 tick 的窗口，每次 tick 都试，成功即停。</p>
     */
    private static int glideRetryTicks;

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
        confirmTicks = 0;
        glideRetryTicks = 0;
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

        // ================= 1.5) 接滑翔重试 =================
        //
        // 换装那一 tick 服务端可能还没确认胸甲槽已变成鞘翅，
        // tryToStartFallFlying() 会失败 ⇒ 在窗口内继续尝试，直到真的滑翔起来。
        // ⚠️ 2026-10-23 修：以前"成功启动滑翔"就把 glideRetryTicks 清 0。
        // 但滑翔刚起来时，服务端同步包可能又把它清掉（本地预测被覆盖），
        // 于是出现「滑翔一瞬间又站立」，而且再也没有重试。
        // 现在把整个窗口跑满：期间只要"在空中 + 没在滑翔"就继续 start（每 tick 纠偏）。
        if (glideRetryTicks > 0 && active && onGround == false)
        {
            if (player.isFallFlying() == false)
            {
                ElytraGlideStart.start(player);
            }

            --glideRetryTicks;
        }

        // ================= 2) 维护 / 退出 =================
        if (active)
        {
            // 我们换上的鞘翅还在吗？
            //
            // ⚠️ 2026-10-23 修：以前这里 stillOurs == false 时**只清账、不还原**
            // （注释写的是"避免覆盖玩家的操作"），结果是：
            //   SWAP 点击要一 tick 服务端才确认，当刻读到的胸甲槽可能还是原胸甲
            //   ⇒ stillOurs == false ⇒ 清账 ⇒ **再也不还原胸甲**，玩家穿着鞘翅落地
            //   （用户实测：「切鞘翅后不滑翔」「落地也不自动切回盔甲」）。
            //
            // 现在改为宽容判定：只要 chest 槽是<b>空</b>或还是鞘翅，就认为账还在；
            // 只有在胸甲槽确实变成了"另一件非鞘翅物品"、且<b>已经过了确认窗口</b>时，
            // 才认定被外力换掉 —— 而且那种情况也要先尝试还原。
            ItemStack chestNow = chestSlot(player);
            boolean chestStillElytra = chestNow.isEmpty() || isElytra(chestNow);

            if (chestStillElytra)
            {
                // 账还在（哪怕暂时是空的）：刷新"我们那件鞘翅"的引用，继续维护。
                if (isElytra(chestNow))
                {
                    equippedElytra = chestNow.copy();
                }

                confirmTicks++;

                if (bounceMode)
                {
                    // ---- 弹跳模式：落地不还原；只有蹲下才还原 ----
                    if (onGround && sneaking)
                    {
                        restore(player);
                    }
                    else if (onGround == false && player.isFallFlying() == false && falling
                            && airTicks >= MIN_AIR_TICKS)
                    {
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
            else
            {
                // 胸甲槽变成了另一件物品：可能是玩家自己换的，也可能被别的功能动了。
                // 给一点确认窗口（SWAP 要一 tick 才同步），窗口过了仍不是鞘翅才收手。
                if (confirmTicks < SWAP_CONFIRM_TICKS)
                {
                    confirmTicks++;
                }
                else
                {
                    // 收手前先尝试把快照物品还原回去（绝不静默丢弃胸甲）。
                    restore(player);

                    if (active)
                    {
                        // 还原也失败：至少把账清掉，避免下一个 tick 重复尝试。
                        active = false;
                        snapshot = ItemStack.EMPTY;
                        equippedElytra = ItemStack.EMPTY;
                        bounceMode = false;
                    }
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

        // 每次换装都会走到这里：INFO 会刷屏（控制台已不显示 INFO，但日志文件里也没必要每轮一条）。
        XtweakLog.debug("鞘翅自动换装", "进入",
                "鞘翅=" + equippedElytra.getItem() + " 模式=" + (bounce ? "弹跳" : "无限耐久"));

        // ⚠️ 不在这里启动滑翔：SWAP 点击要等一 tick 服务端才确认，
        // 当刻 chest 槽可能还是原胸甲 ⇒ tryToStartFallFlying() 必然失败
        // （用户实测「切鞘翅后不滑翔」）。统一交给下一 tick 起的重试窗口。
        confirmTicks = 0;
        glideRetryTicks = GLIDE_RETRY_WINDOW;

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
            // 每次还原一条：与「进入」同一频率，降为 DEBUG 避免刷屏。
            XtweakLog.debug("鞘翅自动换装", "还原", "已还原胸甲槽");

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
     * 这是不是<b>鞘翅</b>。
     *
     * <p>就是原版鞘翅：{@code stack.is(Items.ELYTRA)}，没有别的种类。</p>
     *
     * <p>⚠️ 之前这里还额外比对 {@code GLIDER} 组件、并称"模组鞘翅"，
     * 那是多余的猜测 —— 用户明确说明<b>没有模组鞘翅，就是原版鞘翅</b>。
     * 判据越简单越不容易出错。</p>
     */
    private static boolean isElytra(ItemStack stack)
    {
        return stack.isEmpty() == false && stack.is(Items.ELYTRA);
    }

    /**
     * 两个物品栈是不是<b>同一件东西</b>。
     *
     * <h2>比较规则（用户口径）</h2>
     *
     * <p>名称、附魔、纹饰这类<b>不会变</b>的东西要参与比较（否则分不清两个同名胸甲）；
     * 只有 <b>{@code DAMAGE}（耐久）会随使用变化</b>，必须忽略 —— 否则
     * "穿鞘翅前满耐久的胸甲"与"落地时掉了耐久的胸甲"比对失败，
     * 找不到快照物品 ⇒ 只脱下鞘翅、胸甲悬空（就是「切成胸甲就切不回去」）。</p>
     *
     * <h2>做法</h2>
     *
     * <p>把两边的 {@code DAMAGE} 组件<b>临时归零</b>再比 {@code isSameItemSameComponents}，
     * 比完在 {@code finally} 里还原。于是：</p>
     *
     * <ul>
     *   <li>名称 / 附魔 / 纹饰 / 自定义名 / 其它组件 —— <b>全部参与比较</b>；</li>
     *   <li>只有耐久被排除；</li>
     *   <li>不改动玩家背包里的真实数据（还原为原值）。</li>
     * </ul>
     *
     * <p>{@code REPAIR_COST} 只在铁砧操作后变、飞行中不会动，保留比较是安全的。</p>
     */
    private static boolean sameStackIgnoringDamage(ItemStack a, ItemStack b)
    {
        if (a.isEmpty() != b.isEmpty())
        {
            return false;
        }

        if (a.isEmpty())
        {
            return true;
        }

        if (ItemStack.isSameItem(a, b) == false)
        {
            return false;
        }

        var damageType = net.minecraft.core.component.DataComponents.DAMAGE;
        Integer aDamage = a.get(damageType);
        Integer bDamage = b.get(damageType);

        // 两边都没有 DAMAGE（不可损物品）：直接比组件。
        if (aDamage == null && bDamage == null)
        {
            return ItemStack.isSameItemSameComponents(a, b);
        }

        try
        {
            a.set(damageType, Integer.valueOf(0));
            b.set(damageType, Integer.valueOf(0));

            return ItemStack.isSameItemSameComponents(a, b);
        }
        catch (Throwable ignored)
        {
            // 组件不可写时退回「只比物品类型」—— 宁可宽松，也不要卡住还原。
            return true;
        }
        finally
        {
            // 还原真实耐久（玩家背包数据必须保持原样）。
            a.set(damageType, aDamage);
            b.set(damageType, bDamage);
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

            // 名称/附魔要比，耐久忽略 —— 见 sameStackIgnoringDamage 的注释。
            if (sameStackIgnoringDamage(stack, snapshot))
            {
                return i;
            }
        }

        return -1;
    }
}