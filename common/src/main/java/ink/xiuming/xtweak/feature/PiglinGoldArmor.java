package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>猪灵防仇恨自动换金装</b>（2026-10-17 新增）。
 *
 * <h2>1. 原版机制（javap 证实）</h2>
 *
 * <p>猪灵不攻击「穿着金装」的玩家，判定在 {@code PiglinAi.isWearingSafeArmor(LivingEntity)}
 * 里（javap 原文）：遍历 {@code EquipmentSlotGroup.ARMOR} 的四个槽，
 * 只要<b>任意一件</b>的 {@code ItemStack.is(ItemTags.PIGLIN_SAFE_ARMOR)} 为真就返回 true。
 * 所以「任意一件金装」就够；本功能给的是<b>逐槽可勾选</b>的那几件。</p>
 *
 * <p>目标实体只认 {@code net.minecraft.world.entity.monster.piglin.Piglin}：
 * <ul>
 *   <li>{@code PiglinBrute}（猪灵蛮兵）<b>不吃金装</b>，它是另一个类，不会被 {@code instanceof Piglin}
 *       命中；</li>
 *   <li>{@code ZombifiedPiglin}（僵尸猪灵）是另一个类，也不算；</li>
 *   <li>成年 / 幼年猪灵都算（幼年不主动攻击，但判成「有猪灵」只会让我们多穿一件金装，
 *       方向是安全的一侧）。</li>
 * </ul>
 *
 * <h2>2. 流程</h2>
 *
 * <pre>
 * 每 tick：
 *   开关关  → 把换上的金装全部换回原装备（点不了就等，不丢账）
 *   每 2 刻扫一次：玩家包围盒外扩「侦测范围」格内有没有存活的 Piglin，再按真实距离过滤
 *   有猪灵 且 当前一件金装都没穿（PiglinAi.isWearingSafeArmor == false，且还没有账）
 *        → 对每个勾选的槽：该槽不是金装就找出「同一槽能穿的金装」→ 换上去
 *   没有猪灵 → 把换上的金装全部换回原装备
 * </pre>
 *
 * <p>换装走 {@link ArmorSlotSwap}（原版容器 SWAP 点击，两步：备用金装挪进快捷栏缓冲格 → 与装备槽对调），
 * 与原装备是对称的，换回来之后背包顺序完全复原。</p>
 *
 * <h2>3. 安全阀</h2>
 *
 * <ol>
 *   <li><b>滑翔中不动胸甲槽</b>：换掉鞘翅会中断滑翔（同 ③ 的风险），所以当勾了「金胸甲」
 *       而玩家正在滑翔时，跳过胸甲槽并记一条 once 日志；</li>
 *   <li><b>不跟 ③ 抢胸甲槽</b>：{@link ElytraDurabilityGuard#holdsChestSlot()} 为真时跳过胸甲槽；</li>
 *   <li><b>没有对应金装就不动</b>：这一槽找不到「能穿在该槽的金装」⇒ 跳过 + 一条 once 日志；</li>
 *   <li><b>点击失败不硬重试</b>：一次点击链失败就冷却 20 刻（容器点击可能被服务端拒绝并回滚）；</li>
 *   <li><b>旁观 / 创造 / 死亡</b>：先把换上的金装还原，再收摊（创造玩家本来就不会被猪灵攻击）；</li>
 *   <li><b>换维度 / 传送</b>：<b>不收摊</b>（2026-10-17 D-3）。账本跨维度存活 —— 背包跟着人走，
 *       槽位号在新维度依然有效；新维度加载后、能发容器点击的第一刻先把金装换回原装备。
 *       旧的「直接收摊」正是用户反馈的「tp 走 / 换维度时金头盔不换回」的根因。</li>
 * </ol>
 *
 * <h2>4. D-3（2026-10-17）：换维度 / 传送不还原的修复</h2>
 *
 * <p>用户原话：「tp 走 / 换维度时不会把金头盔换回」。根因是收尾路径分叉：</p>
 *
 * <ul>
 *   <li>离开范围 / 关功能 / 旁观 / 死亡 → 走 {@code restore()}，会真的发容器点击；</li>
 *   <li>换维度（{@code minecraft.level} 换成了另一个 {@code ClientLevel}）→ 旧代码
 *       直接 {@code forgetAll()}，<b>只清账、不换回</b>，金头盔就留在头上了。</li>
 * </ul>
 *
 * <p>现在：换维度只把账本标成「待还原」（{@link #pendingRestore}），<b>不丢账</b>；
 * 玩家不在世界里的那一两刻（{@code player == null}）同样只等不丢。等新维度加载完、
 * {@code canClick} 成立，第一件事就是还原，然后才重新判断要不要再穿金装。
 * 只有「账本与背包对不上」（死亡掉落 / 玩家自己整理过）时才放弃并记一条日志。</p>
 *
 * <h2>5. 已知风险（诚实交代）</h2>
 *
 * <ul>
 *   <li><b>14 格 → 猪灵侦测 12 格，只有 2 格余量</b>：步行约 0.46 秒、疾跑约 0.36 秒，
 *       够本地点击（同一刻全部发完）但不够一次网络往返；飞鞘翅过来基本来不及。
 *       真要稳就把它调到 18~24 格（本项可配，范围 4~32）。</li>
 *   <li><b>容器点击可能被服务端拒绝并回滚</b>（HashedStack 校验）：客户端本地预测会立刻生效，
 *       服务端回滚后会在下一 tick 被复查发现，届时记一条日志并放弃这一轮。</li>
 *   <li><b>换装期间掉防护</b>：换下来的原装备（例如钻石头盔）在缓冲格里，那几刻的护甲值会变。</li>
 *   
 * </ul>
 *
 * <h2>6. 纯客户端</h2>
 *
 * <p>只读客户端世界的实体列表与自己的背包，只调原版 {@code MultiPlayerGameMode.handleInventoryMouseClick}。
 * 不发自定义包、不写实体、不影响服务端逻辑（服务端看到的只是玩家自己换了装备）。</p>
 */
public final class PiglinGoldArmor
{
    /** 功能标识（日志 / 故障隔离用）—— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "piglinGoldArmor";

    /** 日志里的中文功能名。 */
    private static final String FEATURE = "猪灵防仇恨自动换金装";

    /**
     * 换甲账本的归属（D-5）。
     *
     * <p>没有这个 owner 之前，{@code restore()} 只按「槽位上有账」判断，于是会去收
     * <b>无限鞘翅耐久</b>的胸甲账 —— 用户在滑翔时看到的「+0 刻换上了备用胸甲、+1 刻又被改回鞘翅」
     * 就是本功能在同一 tick 里把鞘翅的鞘翅换回去造成的（详见 {@link ArmorSlotSwap} 类注释第 4 节）。</p>
     */
    private static final String OWNER = ArmorSlotSwap.OWNER_PIGLIN_GOLD_ARMOR;

    /** 四个可勾选的盔甲槽（顺序固定：头盔 → 胸甲 → 护腿 → 靴子）。 */
    private static final EquipmentSlot[] SLOTS =
            { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    /** 每几刻重新扫一次猪灵（2 刻 = 0.1 秒，远快于猪灵从 14 格走到 12 格）。 */
    private static final int SCAN_INTERVAL = 2;

    /** 点击链失败后的冷却（刻）。 */
    private static final int FAILURE_COOLDOWN_TICKS = 20;

    /** 上一次扫描结果：范围内有没有猪灵。 */
    private static boolean piglinInRange;

    /** 扫描节拍计数。 */
    private static int scanTicks;

    /** 下一次允许点击的 tick 编号（{@link #tickCounter} 口径）。 */
    private static long clickBlockedUntil;

    /** 单调递增的 tick 计数（只给冷却用）。 */
    private static long tickCounter;

    /** 上一次看到的世界 / 维度（换世界就清账）。 */
    private static ClientLevel lastLevel;
    private static ResourceKey<Level> lastDimension;

    /** 上一次看到的连接（换**连接**才是真的换世界 / 重连；换维度用的是同一条连接）。 */
    private static Object lastConnection;

    /**
     * 有「待还原」的金装：换维度 / 换世界 / 传送之后立刻先把原装备换回来，
     * 还完之前不重新穿金装。
     *
     * <p>2026-10-17 D-3：这是「tp 走 / 换维度时金头盔不换回」的修复点 ——
     * 旧代码在 {@code level != lastLevel} 分支里直接 {@code forgetAll()}，
     * 账丢了就再也没人去还原那顶金头盔。</p>
     */
    private static boolean pendingRestore;

    private PiglinGoldArmor()
    {
    }

    // ==================================================================
    // 每 tick 驱动（由 MinecraftTickMixin 在 Minecraft.tick() 的 TAIL 调用）
    // ==================================================================

    /** 客户端 tick 入口（异常按功能隔离）。 */
    public static void onClientTick()
    {
        FeatureGuard.run(FEATURE_ID, "每 tick 检查", PiglinGoldArmor::tick);
    }

    private static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        ClientLevel level = minecraft.level;
        ++tickCounter;

        if (XTweakConfigs.Features.PIGLIN_GOLD_ARMOR.getBooleanValue() == false)
        {
            // 关功能也要先把金装换回去；这一刻点不了就保留账、下一刻继续，
            // 绝不「账丢了但金装还穿在身上」。
            restore(player, gameMode, "功能已关闭");

            return;
        }

        // 换维度 / 重生的交界处 player / gameMode 会短暂为 null：
        // 账必须留着等玩家回来再还原（旧代码在这里 forgetAll，是 ③ 的根因之一）。
        if (player == null || gameMode == null || level == null)
        {
            return;
        }

        // 连接换了才可能是「真的换世界 / 重连」。换维度走的是同一条连接，账本必须跨维度存活。
        if (lastConnection != player.connection)
        {
            if (lastConnection != null)
            {
                XtweakLog.debug(FEATURE, "换世界", "连接变化：保留未收尾的换甲账本，等能点时先还原");
                pendingRestore = pendingRestore || hasAnyLedger();
            }

            lastConnection = player.connection;
        }

        if (level != lastLevel
                || (lastDimension != null && lastDimension.equals(level.dimension()) == false))
        {
            // ★ 2026-10-17 D-3：换维度 / 传送不再 forgetAll。
            //   背包跟着人走，账本里的（装备槽 / 缓冲快捷栏 / 来源主背包）槽位号在新维度依然有效，
            //   所以先记成「待还原」，等新维度加载完、能发容器点击时第一时间换回原装备。
            boolean hadLedger = hasAnyLedger();
            pendingRestore = pendingRestore || hadLedger;
            lastLevel = level;
            lastDimension = level.dimension();
            piglinInRange = false;
            scanTicks = 0;

            if (hadLedger)
            {
                XtweakLog.once(FEATURE_ID + ".dimension", FEATURE, "换维度",
                        "检测到维度 / 世界切换：已换上的金装会在新维度加载后第一时间换回原装备（账本保留）");
            }
        }

        if (player.isRemoved() || player.isDeadOrDying()
                || player.isSpectator() || player.isCreative())
        {
            restore(player, gameMode, "旁观 / 创造 / 已死亡");

            return;
        }

        // ★ 换维度 / 传送之后的第一优先级：先把金装还原，还原完再谈其它。
        if (pendingRestore)
        {
            if (restore(player, gameMode, "换维度 / 传送后还原"))
            {
                pendingRestore = false;
            }

            return;
        }

        if (scanTicks % SCAN_INTERVAL == 0)
        {
            piglinInRange = hasPiglinNearby(player, level,
                    PersonalConfig.PiglinGoldArmor.RANGE.getIntegerValue());
        }

        ++scanTicks;

        if (piglinInRange == false)
        {
            restore(player, gameMode, "猪灵已离开范围");

            return;
        }

        // 2026-10-19（需求 A+B）：不再「有界面就一律不动」，统一交给 canClick。
        // 背包 / 聊天 / ESC 菜单允许，容器界面禁止，光标有东西时让开。
        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        if (tickCounter < clickBlockedUntil)
        {
            return;
        }

        // 已经自然安全（身上本来就有金装）且我们一件都没换 ⇒ 不折腾玩家的装备
        boolean hasLedger = hasAnyLedger();

        if (hasLedger == false && PiglinAi.isWearingSafeArmor(player))
        {
            return;
        }

        applyGoldArmor(player, gameMode);
    }

    // ==================================================================
    // 检测
    // ==================================================================

    /** 范围内有没有存活的普通 {@code Piglin}（真实球面距离）。 */
    private static boolean hasPiglinNearby(LocalPlayer player, ClientLevel level, int range)
    {
        double rangeSqr = (double) range * (double) range;

        for (Piglin piglin : level.getEntitiesOfClass(Piglin.class,
                player.getBoundingBox().inflate(range)))
        {
            if (piglin.isRemoved() || piglin.isDeadOrDying())
            {
                continue;
            }

            if (player.distanceToSqr(piglin) <= rangeSqr)
            {
                return true;
            }
        }

        return false;
    }

    // ==================================================================
    // 换金装 / 换回原装备
    // ==================================================================

    private static void applyGoldArmor(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        for (EquipmentSlot slot : SLOTS)
        {
            if (isChecked(slot) == false)
            {
                // 刚刚被取消勾选：之前换过就换回去
                if (ArmorSlotSwap.isActive(slot, OWNER))
                {
                    ArmorSlotSwap.release(player, gameMode, slot, OWNER);
                }

                continue;
            }

            if (ArmorSlotSwap.isActive(slot, OWNER))
            {
                // 我们换上去的那件金装还在身上 ⇒ 保持，什么都不做
                if (ArmorSlotSwap.isEquipped(player, slot))
                {
                    continue;
                }

                // 账还在但槽里已经不是我们的金装（玩家自己换过 / 服务端回滚）⇒ 收账，下一刻重来
                ArmorSlotSwap.release(player, gameMode, slot, OWNER);

                continue;
            }

            // D-5：这一槽的账是别的功能开的（例如无限鞘翅耐久的胸甲槽）⇒ 绝不去抢
            if (ArmorSlotSwap.isActive(slot))
            {
                continue;
            }

            // 这一槽本来就是金装（玩家自己穿的）⇒ 不折腾
            if (player.getItemBySlot(slot).is(ItemTags.PIGLIN_SAFE_ARMOR))
            {
                continue;
            }

            if (slot == EquipmentSlot.CHEST && isChestSlotBusy(player))
            {
                XtweakLog.once(FEATURE_ID + ".chestBusy", FEATURE, "换金胸甲",
                        "玩家正在滑翔（或无限鞘翅耐久正占着胸甲槽），这一槽跳过："
                                + "把鞘翅换成金胸甲会中断滑翔");
                continue;
            }

            Item gold = findGoldArmorFor(player, slot);

            if (gold == null)
            {
                XtweakLog.once(FEATURE_ID + ".noGold." + slot.getName(),
                        FEATURE, "换金装",
                        "背包里没有能穿在 {} 槽的金装，该槽跳过（其它勾选的槽不受影响）", slot);
                continue;
            }

            if (ArmorSlotSwap.prepare(player, gameMode, slot, gold, OWNER) == false)
            {
                clickBlockedUntil = tickCounter + FAILURE_COOLDOWN_TICKS;

                return;
            }

            if (ArmorSlotSwap.equip(player, gameMode, slot) == false)
            {
                ArmorSlotSwap.release(player, gameMode, slot, OWNER);
                clickBlockedUntil = tickCounter + FAILURE_COOLDOWN_TICKS;

                return;
            }
        }
    }

    /**
     * 把本功能换上去的金装全部换回原装备；点不了就保留账、下一刻再收。
     *
     * <p><b>2026-10-17 D-3：任何收尾都必须先还原</b>。玩家不在世界里（换维度 / 重生交界）
     * 时只返回「还有没有账」，<b>不再丢账</b>：账是唯一还记得「原装备在哪」的东西，
     * 丢了就再也没人能把金头盔换回去。</p>
     *
     * @return 是否已经没有任何待还原的账（{@code true} = 还原干净或本来就没有）
     */
    private static boolean restore(LocalPlayer player, MultiPlayerGameMode gameMode, String reason)
    {
        if (player == null || gameMode == null)
        {
            return hasAnyLedger() == false;
        }

        boolean allDone = true;

        for (EquipmentSlot slot : SLOTS)
        {
            // D-5：只处理「本功能开的账」。别的功能（例如无限鞘翅耐久）的胸甲账一个字节都不许碰。
            if (ArmorSlotSwap.isActive(slot, OWNER) == false)
            {
                continue;
            }

            if (isLedgerBroken(player, slot))
            {
                XtweakLog.once(FEATURE_ID + ".ledgerBroken." + slot.getName(), FEATURE, "换回原装备",
                        "{} 槽的换甲账本对不上（我们换上的金装既不在身上、也不在快捷栏缓冲格里）——"
                                + "原装备找不到，只能放弃这一槽的还原（物品不会丢，但位置可能被重排）",
                        slot);
                ArmorSlotSwap.forget(slot, OWNER);

                continue;
            }

            if (ArmorSlotSwap.release(player, gameMode, slot, OWNER))
            {
                XtweakLog.debug(FEATURE, "换回原装备", "已把 {} 槽换回原装备（{}）", slot, reason);
            }
            else
            {
                allDone = false;

                // 点不了（界面开着 / 当前不是背包界面 / 服务端刚拒绝）：账留着，下一刻再试。
                XtweakLog.once(FEATURE_ID + ".restoreBlocked", FEATURE, "换回原装备",
                        "现在发不出容器点击（有界面打开或容器不是背包），金装还原推迟到下一刻（{}）", reason);
            }
        }

        return allDone;
    }

    /**
     * 这一槽的账本还对不对得上现实。
     *
     * <p>账本里的目标物品（我们换上去的金装）此刻<b>要么穿在身上、要么在缓冲快捷栏格里</b>，
     * 两者都不成立就说明背包被外力改过（死亡掉落 / 玩家手动整理 / 换世界换了背包），
     * 这时再点击只会把杂物换进装备槽 —— 放弃这一槽并记日志。</p>
     */
    private static boolean isLedgerBroken(LocalPlayer player, EquipmentSlot slot)
    {
        Item target = ArmorSlotSwap.targetOf(slot);

        if (target == null)
        {
            return true;
        }

        int buffer = ArmorSlotSwap.bufferSlotOf(slot);
        boolean worn = player.getItemBySlot(slot).is(target);
        boolean inBuffer = buffer >= 0 && player.getInventory().getItem(buffer).is(target);

        return worn == false && inBuffer == false;
    }

    private static boolean hasAnyLedger()
    {
        return ArmorSlotSwap.hasAny(OWNER);
    }

    /**
     * 胸甲槽现在能不能安全地换。
     *
     * <p>两条：玩家没在滑翔（换掉鞘翅会中断滑翔），且 ③ 无限鞘翅耐久没有占着这一槽。</p>
     */
    private static boolean isChestSlotBusy(LocalPlayer player)
    {
        return player.isFallFlying() || ElytraDurabilityGuard.holdsChestSlot();
    }

    // ==================================================================
    // 配置 / 查找
    // ==================================================================

    /** 这个槽在配置里勾了吗。 */
    private static boolean isChecked(EquipmentSlot slot)
    {
        return switch (slot)
        {
            case HEAD -> PersonalConfig.PiglinGoldArmor.HELMET.getBooleanValue();
            case CHEST -> PersonalConfig.PiglinGoldArmor.CHESTPLATE.getBooleanValue();
            case LEGS -> PersonalConfig.PiglinGoldArmor.LEGGINGS.getBooleanValue();
            case FEET -> PersonalConfig.PiglinGoldArmor.BOOTS.getBooleanValue();
            default -> false;
        };
    }

    /**
     * 在背包（快捷栏 + 主背包）里找一件「金装 且 能穿在这个槽」的物品。
     *
     * <p>「金装」用原版标签 {@code ItemTags.PIGLIN_SAFE_ARMOR}（就是
     * {@code PiglinAi.isWearingSafeArmor} 用的那个标签），「能穿在这个槽」用原版
     * {@code isEquippableInSlot}（就是装备槽的 {@code mayPlace}）。这样模组加的金装也能认。</p>
     *
     * @return 物品类型；找不到返回 null
     */
    private static Item findGoldArmorFor(LocalPlayer player, EquipmentSlot slot)
    {
        for (int i = 0; i < 36; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() || stack.is(ItemTags.PIGLIN_SAFE_ARMOR) == false)
            {
                continue;
            }

            if (player.isEquippableInSlot(stack, slot))
            {
                return stack.getItem();
            }
        }

        return null;
    }
}
