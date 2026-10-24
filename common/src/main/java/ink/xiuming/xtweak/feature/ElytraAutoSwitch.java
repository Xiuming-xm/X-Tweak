package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>鞘翅无限耐久 · ①「自动切换鞘翅」（起飞 + 落地）</b> —— 与绕过行为<b>完全分开</b>的一个关注点。
 *
 * <h2>1. 用户口径（一个字都不能改）</h2>
 *
 * <p>玩家胸甲槽穿着<b>胸甲 / 空 / 鞘翅</b>，在空中<b>再按下一次空格</b>进入滑翔
 * —— 原版行为本来就是这样，只是没穿鞘翅时触发不了，所以我们要在那一刻把鞘翅换上再让它起飞。
 * ⚠️ 必须是「<b>在空中再按一次</b>」：<b>不是</b>起跳就换。</p>
 *
 * <p>落地（身穿鞘翅 + 踩到地面）→ 把鞘翅换成快照记录的盔甲，删掉快照。</p>
 *
 * <h2>1.1 开关：<b>两个都要开</b>才动手（但落地还原例外）</h2>
 *
 * <p><b>起飞</b>（{@link #onTryStartFallFlying}）要求<b>同时</b>满足：</p>
 *
 * <ul>
 *   <li>一级开关 {@code XTweakConfigs.Features.ELYTRA_DURABILITY}（默认 <b>false</b>）；</li>
 *   <li>子开关 {@code PersonalConfig.ElytraDurability.AUTO_SWITCH}（默认 true）。</li>
 * </ul>
 *
 * <p>为什么要两级都判：一级开关默认是关的，而子开关默认是开的 ——
 * 只判子开关会变成「一个默认关闭的功能，在玩家什么都没开的情况下就去换人家背包里的装备」。
 * 本工程所有功能都遵守「默认关 = 零行为」。</p>
 *
 * <p><b>唯一例外是落地还原</b>（{@link #onClientTick}）：它<b>刻意不判任何开关</b>。
 * 玩家在滑翔途中把开关关掉、或者开着功能起飞后想收手，都必须把胸甲槽还回去 ——
 * 否则人会被永久卡在鞘翅上（下一步跳起来就是「没胸甲直接挨打」）。
 * 「欠了就要还」比「开关状态」优先。</p>
 *
 * <h2>2. 为什么挂在 {@code LocalPlayer.aiStep} 里 vanilla 调 tryToStartFallFlying 之前</h2>
 *
 * <p>javap 实测（1.21.11 官方映射，{@code net.minecraft.client.player.LocalPlayer.aiStep()}）：</p>
 *
 * <pre>
 * 663: invokevirtual onClimbable()Z
 * 666: ifne 694                      // 攀爬中不滑翔
 * 669: aload_0
 * 670: invokevirtual tryToStartFallFlying()Z   // ← 我们注入在它之前（案发地）
 * 673: ifeq  694
 * 676: ... new ServerboundPlayerCommandPacket(this, START_FALL_FLYING)
 * 691: invokevirtual ClientPacketListener.send(Packet)
 * 694: ... isFallFlying() → wasFallFlying
 * </pre>
 *
 * <p>这条分支就是「空中按跳跃键」那条（{@code input.keyPresses.jump() && !flag6 && !flag1 && !onClimbable()}），
 * 也是<b>整个客户端唯一进入滑翔的出口</b>。我们把换装点击排在 {@code tryToStartFallFlying()} 之前，
 * 于是：</p>
 *
 * <ol>
 *   <li>换装点击（{@code ServerboundContainerClickPacket}）先发；</li>
 *   <li>vanilla 紧接着 {@code tryToStartFallFlying()} 在<b>本地预测已生效</b>的胸甲槽上求值
 *       ⇒ {@code canGlide()} 为真 ⇒ 本地进入滑翔；</li>
 *   <li>vanilla 再发 {@code START_FALL_FLYING}。</li>
 * </ol>
 *
 * <p>同一个 TCP 连接保序 ⇒ 服务端<b>先</b>处理容器点击（胸甲槽=鞘翅）<b>再</b>处理命令，
 * 那时 {@code canGlide()} 才为真，滑翔才起得来。这就是「换装包必须排在起飞包之前」的全部理由
 * —— 我们自己一个包都不用发。</p>
 *
 * <h2>3. ⚠️ 为什么要自己补守卫（vanilla 那段分支不检查是否在空中）</h2>
 *
 * <p>{@code tryToStartFallFlying()} 内部的 {@code canGlide()} 才检查
 * {@code !onGround() && !isPassenger() && !hasEffect(LEVITATION)}，
 * 但它<b>是在我们之后</b>才被调用的。如果我们在注入点无脑换鞘翅，就会出现：
 * 玩家站在地上按跳（{@code keyPresses.jump()} 为真）⇒ 我们把鞘翅穿上身 ⇒
 * vanilla 的 {@code tryToStartFallFlying()} 因为 {@code onGround()} 失败 ⇒
 * <b>玩家白白被换上一件鞘翅</b>（而且还记了一份快照，落地才还原）。</p>
 *
 * <p>所以 {@link #onTryStartFallFlying(LocalPlayer)} 自己把 {@code canGlide()} 的这套前提
 * 逐条补齐：{@code !onGround() && !isPassenger() && !isInWater() && !hasEffect(LEVITATION)}，
 * 再加「是否已经在滑翔」（{@code tryToStartFallFlying()} 的第一条就是 {@code !isFallFlying()}）。</p>
 *
 * <h2>4. 与绕过行为（{@link ElytraDurabilityBypass}）的关系：只有两处单向读取</h2>
 *
 * <p>两者<b>不共用任何状态变量</b>（用户明确要求）。本类只在两处<b>读</b>别人的账：</p>
 * <ul>
 *   <li>{@link ElytraDurabilitySnapshot#isActive()}：已经欠着一次还原 ⇒ 这一轮绝不能再记第二份快照；</li>
 *   <li>{@link ElytraSwapState#isActive()}：鞘翅弹跳正占着胸甲槽 ⇒ 放行，别去抢。</li>
 * </ul>
 *
 * <p>反过来，绕过行为「穿快照」的那一格（胸甲槽是快照盔甲、鞘翅在暂存格）会走到
 * {@code ElytraDurabilitySnapshot.isActive()} 为真的分支，因此本类在那一格<b>什么都不会做</b>
 * —— 这正是我们要的：那一刻胸甲槽的账归绕过行为。</p>
 *
 * <p><b>纯客户端</b>：只用原版容器点击原语 + 快照，不含任何自定义包。</p>
 */
public final class ElytraAutoSwitch
{
    /** {@code Inventory} 的可用下标上界（0~35；36~39 是装备槽的转发口，不是背包格）。 */
    private static final int INVENTORY_SIZE = 36;

    /** 快捷栏下标上界（0~8）。这一档一次 SWAP 就能对调，是原子的。 */
    private static final int HOTBAR_SIZE = 9;

    private ElytraAutoSwitch()
    {
    }

    /**
     * 「玩家此刻按下了空中跳跃键、vanilla 正要调 {@code tryToStartFallFlying()}」的钩子。
     *
     * <p>由 {@code LocalPlayerElytraSwitchMixin} 在 {@code LocalPlayer.aiStep()} 里
     * {@code INVOKE tryToStartFallFlying()Z} 的<b>前一条指令</b>调用。</p>
     *
     * <p>本方法<b>不发任何包</b>：换好鞘翅就返回，起飞由 vanilla 紧接着自己完成
     *（它会 {@code tryToStartFallFlying()} 并发出 {@code START_FALL_FLYING}）。</p>
     */
    public static void onTryStartFallFlying(LocalPlayer player)
    {
        if (player == null)
        {
            return;
        }

        // ---- 0) 一级开关（默认 false）----
        // 它是「默认关 = 零行为」的那道闸：不判它的话，一个默认关闭的功能会在玩家
        // 什么都没开的情况下就去换人家背包里的装备。
        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue() == false)
        {
            return;
        }

        // ---- 1) 子开关关着：零副作用（连读都不多读一次）----
        if (PersonalConfig.ElytraDurability.AUTO_SWITCH.getBooleanValue() == false)
        {
            return;
        }

        // ---- 2) 已经在滑翔 ----
        // tryToStartFallFlying() 的第一条就是 !isFallFlying()，别做无用功。
        if (player.isFallFlying())
        {
            return;
        }

        // ---- 3) 胸甲槽本来就能滑翔 ⇒ 原版自己会成功，绝不插手 ----
        // 判据统一用 LivingEntity.canGlideUsing（javap：public static
        // boolean canGlideUsing(ItemStack, EquipmentSlot)），它已经包含了
        // 「有 GLIDER 组件 + EQUIPPABLE.slot == CHEST + 下一次伤害不会把它打碎」。
        if (canGlideFromChest(player))
        {
            return;
        }

        // ---- 4) ⚠️ 守卫：必须自己在空中（见类注释第 3 节）----
        // 把 Player/LivingEntity.canGlide() 的前提逐条抄一遍。
        if (player.onGround() || player.isPassenger() || player.isInWater())
        {
            return;
        }

        if (player.hasEffect(MobEffects.LEVITATION))
        {
            return;
        }

        // ---- 5) 已经欠着一次还原 ⇒ 不再记第二份快照 ----
        //（比如绕过行为「穿快照」的那一格：胸甲槽是盔甲、鞘翅在暂存格，
        //  这时若再换一次，快照会被第二份覆盖，绕过行为那一轮就收不了尾。）
        if (ElytraDurabilitySnapshot.isActive())
        {
            return;
        }

        // ---- 6) 鞘翅弹跳正占着胸甲槽：放行，别抢 ----
        if (ElytraSwapState.isActive())
        {
            return;
        }

        // ---- 6.5) 别的功能在胸甲槽上有一笔没收尾的换甲账：这一刻一个点击都不发 ----
        // （历史教训 D-5：账本被别人从底下换掉之后，对方收尾时会点到错误的格子上，
        //   轻则这次飞行作废，重则把玩家的东西放错格。宁可这一 tick 不起飞 ——
        //   跳跃键是按住的、aiStep 每 tick 都会再问一次，账一放手下一 tick 就正常了。）
        if (ArmorSlotSwap.isActive(EquipmentSlot.CHEST))
        {
            XtweakLog.once("elytraAutoSwitch.foreignLedger", "鞘翅无限耐久", "自动切换",
                    "胸甲槽上有别的功能的换甲账（{}）—— 这一 tick 不换鞘翅，等它收尾",
                    ArmorSlotSwap.ownerOf(EquipmentSlot.CHEST));

            return;
        }

        // ---- 7) 背包里得有件能滑翔的鞘翅，且这一刻点得动 ----
        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        int slot = findGliderSlot(player);

        if (slot < 0)
        {
            // 一次会话只打一条（这是每 tick 都可能命中的路径，绝不能刷屏）。
            XtweakLog.once("elytraAutoSwitch.noGlider", "鞘翅无限耐久", "自动切换",
                    "空中按了跳跃键，但背包里没有能滑翔的鞘翅（胸甲槽也没穿）—— 原版行为不变");

            return;
        }

        // 快照要在换装之前取：换完再取就是鞘翅自己了。
        ItemStack chestBefore = player.getItemBySlot(EquipmentSlot.CHEST).copy();

        // 一次 SWAP（快捷栏）或三段 PICKUP（主背包），本地预测立即生效。
        if (ArmorSlotSwap.swapChestWithInventory(player, slot) == false)
        {
            return;
        }

        ElytraDurabilitySnapshot.begin(chestBefore, slot);

        XtweakLog.debug("鞘翅无限耐久", "起飞",
                "空中再按空格：背包第 {} 格（{}）→ 胸甲槽，快照={}；换装包已排在 START_FALL_FLYING 之前",
                slot, slot < HOTBAR_SIZE ? "快捷栏" : "主背包",
                chestBefore.isEmpty() ? "空（原本没穿）" : chestBefore.getItem());

        // ⚠️ 这里什么都不发：vanilla 紧接着的 tryToStartFallFlying() 会本地成功并发出
        // START_FALL_FLYING（换装包已经在它前面）。自己再补一个包只会在服务端已经滑翔时
        // 触发 stopFallFlying()（见 ElytraDurabilityBypass 类注释第 3 节）。
    }

    /**
     * 每 tick 的<b>落地还原</b>驱动（由 {@code MinecraftTickMixin} 的 {@code Minecraft.tick()} TAIL 调用）。
     *
     * <p>用户口径：身穿鞘翅的情况下落地 → 把鞘翅换回快照记录的盔甲，删掉快照。</p>
     *
     * <p><b>刻意不看任何开关</b>（一级开关 {@code ELYTRA_DURABILITY} 与子开关
     * {@code AUTO_SWITCH} 都不看）：开关在滑翔途中被关掉时也必须还原，
     * 否则玩家会被永久卡在鞘翅上（下一步跳起来就是「没胸甲直接挨打」）。
     * 见类注释第 1.1 节的「唯一例外」。</p>
     *
     * <p><b>发不出点击就下一 tick 重试，绝不丢账</b>（{@link ArmorSlotSwap#canClick} 为假时直接返回）。</p>
     */
    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            reset();

            return;
        }

        if (ElytraDurabilitySnapshot.isActive() == false)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        // ==================================================================
        // ⚠️「落地」判据必须是「着地 + 已经不在滑翔」，不能只看 onGround()
        // ==================================================================
        //
        // 2026-10-24 实机故障根因（用户报：「换回鞘翅后客户端尝试滑翔，一瞬间变回站立，随后下落」）：
        // 滑翔中 {@code player.onGround()} 会因为擦地 / 贴到方块边缘而在某一刻为真
        //（客户端碰撞判定，这正是「鞘翅弹跳」存在的理由）。旧代码只看 onGround() ⇒ 顺序变成：
        //
        //   ① 绕过行为在本 tick <b>先</b>跑：把鞘翅换回胸甲槽 + 补发 START_FALL_FLYING
        //      （本地预测 → 翅膀张开 = 用户看到的「客户端尝试滑翔」）；
        //   ② <b>同一 tick</b> 紧接着跑到这里：onGround()==true ⇒ 我们立刻把鞘翅又换走、盔甲穿上身；
        //   ③ 服务端下一刻 canGlide()==false ⇒ setSharedFlag(7,false) ⇒ 客户端「一瞬间变回站立」；
        //   ④ 玩家在半空没有鞘翅 ⇒ 一路下落。
        //
        // 真正的落地一定会伴随服务端清掉 flag 7（落地 ⇒ !canGlide() ⇒ setSharedFlag(7,false)），
        // 所以加上 !isFallFlying() 最多让还原<b>晚 1~2 刻</b>（等那条同步包到），不会不还原。
        // 这条守卫同时盖住下面「落地时胸甲槽不是鞘翅 ⇒ 作废快照」的分支 —— 擦地时若作废快照，
        // 盔甲会留在身上、鞘翅丢在暂存格，玩家同样在半空掉下去。
        if (player.onGround() == false || player.isFallFlying())
        {
            // 擦地（着地但仍被服务端认为在滑翔）不是真落地：等 flag 7 同步下来再还原。

            return;
        }

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        if (LivingEntity.canGlideUsing(chest, EquipmentSlot.CHEST) == false)
        {
            // 落地这一刻胸甲槽已经不是「能滑翔的鞘翅」了 —— 这份快照没有欠账可还：
            //   · 绕过行为「穿快照」的那一格落地：鞘翅在暂存格、盔甲已经穿在身上，
            //     绕过行为看到落地就结束这一轮、<b>不会再换回鞘翅</b>（见 ElytraDurabilityBypass），
            //     所以这里直接结清就是正确结果；
            //   · 玩家自己把鞘翅换成别的东西 / 把鞘翅丢了：账跟着作废，免得永远挂着
            //     （挂着会让下一次空中按空格被 ElytraDurabilitySnapshot.isActive() 挡住）。
            //
            // ⚠️ 顺序保证：Minecraft.tick() TAIL 里绕过行为<b>先</b>跑，所以走到这里时
            //    它这一 tick 的 OUT 窗口已经处理完了，不会出现「我们刚结清、它又把鞘翅换回来」。
            XtweakLog.onStateChange("elytraAutoSwitch.discard", "鞘翅无限耐久", "落地还原",
                    chest.isEmpty() ? "空" : chest.getItem(),
                    "落地时胸甲槽不是鞘翅（{}）—— 快照作废（物品都在背包里，不会丢）",
                    chest.isEmpty() ? "空" : chest.getItem());

            ElytraDurabilitySnapshot.clear();

            return;
        }

        // ---- 这一刻点不动：下一 tick 重试，账留着 ----
        if (ArmorSlotSwap.canClick(player) == false)
        {
            return;
        }

        // 还原目标格：先信快照记下的那一格（要求它此刻确实是快照物品 / 该是空的），
        // 再按身份在背包里搜（卡车位 / 被玩家挪走都还能找回来）。
        int target = findRestoreSlot(player);
        boolean ok;

        if (target < 0)
        {
            // 兜底：绝不把鞘翅留在地上，也绝不会让它掉出去。
            ok = ArmorSlotSwap.unequipChestToInventory(player);
        }
        else
        {
            ok = ArmorSlotSwap.swapChestWithInventory(player, target);
        }

        if (ok == false)
        {
            // 发不出 / 没成功：账留着，下一 tick 继续（绝不静默放弃，否则鞘翅永远穿在身上）。
            return;
        }

        ItemStack restored = ElytraDurabilitySnapshot.stack();

        ElytraDurabilitySnapshot.clear();

        XtweakLog.debug("鞘翅无限耐久", "落地还原",
                "落地：鞘翅 → {}，胸甲槽 = {}",
                target < 0 ? "背包空位（兜底：按身份没找到快照格）" : ("背包第 " + target + " 格"),
                restored.isEmpty() ? "空（起飞前就没穿）" : restored.getItem());
    }

    /** 换世界 / 重生：本类自己没有跨刻状态，只有一处日志节流键要忘掉。 */
    public static void reset()
    {
        XtweakLog.forgetState("elytraAutoSwitch.discard");
        XtweakLog.forgetState("elytraAutoSwitch.noGlider");
    }

    // ==================================================================
    // 内部
    // ==================================================================

    /** 胸甲槽里这件东西现在能不能滑翔（唯一判据）。 */
    private static boolean canGlideFromChest(LocalPlayer player)
    {
        return LivingEntity.canGlideUsing(player.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST);
    }

    /**
     * 在背包里找一件「现在就能滑翔」的鞘翅。
     *
     * <p><b>优先快捷栏 0~8</b>：那一档 {@link ArmorSlotSwap#swapChestWithInventory} 走的是
     * <b>单次原子 SWAP</b>（一个包，成功/失败都干脆）；主背包（9~35）只能拆成三段 PICKUP，
     * 中间任何一步被服务端回滚都会留下半截状态。同档内优先<b>未损坏</b>的那件
     * （能少掉耐久就少掉）。</p>
     *
     * @return 背包下标 0~35；找不到返回 -1
     */
    private static int findGliderSlot(LocalPlayer player)
    {
        int hotbar = pickBestInRange(player, 0, HOTBAR_SIZE);

        if (hotbar >= 0)
        {
            return hotbar;
        }

        return pickBestInRange(player, HOTBAR_SIZE, INVENTORY_SIZE);
    }

    /** 在 {@code [from, to)} 里挑一件能滑翔的鞘翅，优先耐久没掉过的。 */
    private static int pickBestInRange(LocalPlayer player, int from, int to)
    {
        Inventory inventory = player.getInventory();
        int best = -1;
        int bestDamage = Integer.MAX_VALUE;

        for (int i = from; i < to; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() || LivingEntity.canGlideUsing(stack, EquipmentSlot.CHEST) == false)
            {
                continue;
            }

            int damage = stack.getDamageValue();

            if (best < 0 || damage < bestDamage)
            {
                best = i;
                bestDamage = damage;

                if (damage == 0)
                {
                    // 未损坏：同档内已经没有更好的了。
                    break;
                }
            }
        }

        return best;
    }

    /**
     * 还原目标格：先信快照记下的 {@code parkedSlot}，再按身份全背包搜。
     *
     * <p>快照为空时「匹配」= 空格 —— 也就是「把鞘翅脱到一个空位」，
     * 与 {@link ElytraDurabilitySnapshot#matches} 的语义天然一致。</p>
     *
     * @return 背包下标 0~35；找不到返回 -1（调用方走 {@link ArmorSlotSwap#unequipChestToInventory} 兜底）
     */
    private static int findRestoreSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        int parked = ElytraDurabilitySnapshot.parkedSlot();

        if (parked >= 0 && parked < INVENTORY_SIZE
                && ElytraDurabilitySnapshot.matches(inventory.getItem(parked)))
        {
            return parked;
        }

        // 快捷栏优先：同样是为了走单包原子 SWAP。
        for (int i = 0; i < HOTBAR_SIZE; ++i)
        {
            if (ElytraDurabilitySnapshot.matches(inventory.getItem(i)))
            {
                return i;
            }
        }

        for (int i = HOTBAR_SIZE; i < INVENTORY_SIZE; ++i)
        {
            if (ElytraDurabilitySnapshot.matches(inventory.getItem(i)))
            {
                return i;
            }
        }

        return -1;
    }
}
