package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 客户端收割 + 自动切出对应种子。
 *
 * <p><b>本功能的做法</b>：本身一个 mixin 都没有 —— 靠 Fabric API 的 {@code UseBlockCallback}，
 * 在回调里对成熟作物调 {@code interactionManager.attackBlock(...)} 并返回 {@code SUCCESS}；
 * Fabric 的 mixin 看到 consuming 结果后<b>补发一个 {@code ServerboundUseItemOnPacket}</b>，
 * 作物已被破坏的位置此时是空气+耕地，服务端就把手上的种子种回去。
 * 也就是说<b>“必须手持种子”是原版种植的要求，没有任何种子判定代码</b>。</p>
 *
 * <pre>
 * public ActionResult onBlockUse(PlayerEntity player, World world, Hand hand, BlockHitResult hitResult) {
 *     if (!enabled) return ActionResult.PASS;
 *     if (!isMature(state)) return ActionResult.PASS;
 *     client.interactionManager.attackBlock(hitResult.getBlockPos(), hitResult.getSide());
 *     return ActionResult.SUCCESS;
 * }
 * </pre>
 *
 * <p><b>自动换种子</b>这一半的流程是：</p>
 * <pre>
 * prevslot = player.getInventory().getSelectedSlot();
 * ItemStack placeItem = new ItemStack(state.getBlock().asItem());
 * if (player.getMainHandItem().getItem() != placeItem.getItem()) {
 *     for (int i = 0; i &lt; 9; i++) {                       // 先找快捷栏
 *         if (player.getInventory().getItem(i).getItem() == placeItem.getItem()) {
 *             player.getInventory().setSelectedSlot(i); break;
 *         }
 *     }
 * }
 * client.gameMode.startDestroyBlock(pos, face);
 * pendingPos = pos; pendingFace = face;                   // 下一刻再补种
 * </pre>
 * <pre>
 * public void clientTick() {                              // END_CLIENT_TICK
 *     if (pendingPos == null) return;
 *     BlockHitResult placeHit = new BlockHitResult(Vec3.atCenterOf(pendingPos), pendingFace, pendingPos, false);
 *     client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, placeHit);
 *     pendingPos = null;
 *     if (config.BackSlot) client.player.getInventory().setSelectedSlot(prevslot);
 * }
 * </pre>
 *
 * <p><b>为什么必须等下一刻</b>：{@code MultiPlayerGameMode.useItemOn} 在入口第一步就调私有方法
 * {@code ensureHasSentCarriedItem()}（javap 偏移 0-3：比较 {@code Inventory.getSelectedSlot()}
 * 与私有字段 {@code carriedIndex}，不同才发 {@code ServerboundSetCarriedItemPacket}）。
 * 不过 1.21.11 的 {@code MultiPlayerGameMode.tick()} 每 tick 也会做同一件事，
 * 所以“换槽 → 补种”只要保证是同一条连接上<b>先换槽包、后使用包</b>即可；
 * 这里用“下一刻补种”，因为它同时给了换槽包一个完整的 tick 去落地。</p>
 *
 * <p><b>本实现的增强</b>：除了快捷栏，还会去背包里找（用 {@code ClickType.SWAP} 换进当前快捷栏槽位）；
 * 并且支持把种子换到<b>副手</b>（{@code ClickType.SWAP} + button 40 即原版 F 键的换副手）。</p>
 *
 * <h2>【本次修复】“切回主手时种子没换回 / 换回了错误的槽 / 顺序错乱”</h2>
 *
 * <p>旧实现的换回逻辑有四处结构性缺陷，都会让「主手」这一路在异常或时序不利时收不了尾：</p>
 *
 * <ol>
 *   <li><b>补种抛异常就永远不换回</b>：{@code gameMode.useItemOn(...)} 之后才调
 *       {@code restoreHand(...)}，中间任何异常（容器同步、预测、被别的 mixin 打断）
 *       都会把换回去那一步整个跳过 —— 种子留在手上，锄头留在背包。⇒ 改成
 *       <b>{@code try/finally} 语义</b>，无论补种成功、失败还是抛异常都收尾。</li>
 *   <li><b>换回记录会被下一次收割直接擦掉</b>：旧代码在 {@code tryHarvest} 开头无条件
 *       把 {@code previousSelectedSlot / offhandSwapMenuSlot / mainHandSwapMenuSlot}
 *       全部重置成 {@code -1}。只要上一轮还没收尾（例如补种那一刻 {@code player == null}
 *       提前 return 掉了），这次重置就把「原来拿的是什么、种子是从哪个槽 SWAP 来的」
 *       永久丢失 —— 表现就是<b>种子没换回</b>或<b>换到错误的槽 / 顺序错乱</b>。
 *       ⇒ 改成：收尾信息只在真正收尾时清除；并且每 tick 做一次
 *       <b>补偿校验</b>（没有待补种却还有未收尾的换种子 ⇒ 立刻补做）。</li>
 *   
 *   <li><b>补种那一刻会重新进入 {@code tryHarvest}</b>：{@code onClientTick} 自己调
 *       {@code useItemOn}，而本功能的注入点就在 {@code useItemOn} 的 HEAD。虽然正常情况下
 *       此时作物已是空气（{@code isMature} 为假）会提前返回，但一旦客户端预测没落地
 *       （例如服务端拒绝破坏），就会把当前这一轮的换种子记录当成“上一轮残留”再处理一次，
 *       造成顺序错乱。⇒ 加一个 {@code replanting} 自旋锁，补种调用期间直接放行。</li>
 * </ol>
 *
 * <p><b>关于“纯客户端能不能完全保证”</b>：{@code ClickType.SWAP} 走的是
 * {@code ServerboundContainerClickPacket}（1.21.x 起带 {@code HashedStack} 校验），
 * 服务端有权拒绝并回滚。因此**换槽本身**不是客户端能单方面保证的；本类保证的是
 * 「客户端<b>记账</b>与<b>收尾动作</b>在任何异常 / 中断下都不会丢」——
 * 也就是把可控的那一半做成幂等且必然执行。若服务端拒绝了某次 SWAP，
 * 客户端会收到一次全量容器同步，手上的物品以服务端为准（这与不装本模组时一致）。</p>
 */
public final class HarvestAutoSeed
{
    /** 原版「与副手交换」用的 SWAP 按钮号（背包界面里按 F 键就是它；SWAP 的 button = 40 即副手槽）。 */
    private static final int OFFHAND_SWAP_BUTTON = 40;

    /**
     * 原版背包界面的容器 id（{@code InventoryMenu} 恒为 0）。
     *
     * <p>容器点击只认「包里那个 containerId」：没开界面时玩家的 {@code containerMenu} 就是背包
     * （id = 0），所以能直接点；若这时开着箱子 / 工作台，id 不是 0，点击会被客户端直接丢弃
     * （{@code MultiPlayerGameMode.handleInventoryMouseClick} 打一条 warn 就返回，不发包）。</p>
     */
    private static final int INVENTORY_MENU_ID = 0;

    private static BlockPos pendingPos;
    private static Direction pendingFace;
    private static boolean pendingOffhand;

    /** 换种子前的状态，用于补种后切回 */
    private static int previousSelectedSlot = -1;
    private static int offhandSwapMenuSlot = -1;

    /**
     * 主手模式下，为了把「主背包里的种子」换进快捷栏而做的那次 {@code ClickType.SWAP} 点击。
     *
     * <p>必须记住它，否则换不回来：SWAP 是对称的，对同一个槽位用同一个 button 再做一次，
     * 种子就回到背包原槽、原来的物品回到快捷栏。</p>
     */
    private static int mainHandSwapMenuSlot = -1;
    private static int mainHandSwapButton = -1;

    /** 本次换种子是换到副手（true）还是主手（false）—— 收尾时要用，不能从 {@code pendingOffhand} 读（那个已经清了）。 */
    private static boolean swapOffhand;

    /**
     * 这一轮<b>实际被换进副手</b>的是哪种种子（收尾做身份校验用）。
     *
     * <p>为什么必须记住具体物品而不能只记「是种子」：收尾的反向 SWAP 是「对同一个槽位再换一次」，
     * 只有确认副手里<b>还是我们换进去的那一堆</b>时做才安全。这期间一旦副手被玩家按 F 换过、
     * 或又捡到了别的东西，再换一次就会把两边错位（副手的原物进背包格、背包格的种子跑到副手）
     * —— 玩家看到的就是「东西自己乱跑」。所以这里记的是{@link Item} 身份，判据用
     * {@code ItemStack.is(Item)}（同一物品类型即算同一堆，数量变少是正常的消耗）。</p>
     */
    private static Item swappedItem;

    /** 自旋锁：{@code onClientTick} 自己发起的补种调用期间，不再让 {@code tryHarvest} 进来。 */
    private static boolean replanting;

    private HarvestAutoSeed()
    {
    }

    /** 成熟判定 —— 覆盖 {@code CropBlock} / {@code CocoaBlock} / {@code NetherWartBlock} 三类 */
    public static boolean isMature(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof CropBlock crop)
        {
            return crop.isMaxAge(state);
        }

        if (block instanceof CocoaBlock)
        {
            return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        }

        if (block instanceof NetherWartBlock)
        {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        }

        return false;
    }

    /**
     * @return true 表示已经接管这次右键（调用方应返回 CONSUME，不再走原版使用逻辑）
     */
    public static boolean tryHarvest(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult,
            MultiPlayerGameMode gameMode)
    {
        // 本模组自己发起的右键（例如活塞强制破坏要放活塞）：凭证放行，不接管成收割。
        // 必须放在功能开关判断之前 —— 否则自家合成的 useItemOn 只要碰到成熟作物，
        // 就会被拆掉并进入补种流程，动作完全走样。
        if (SelfActionGuard.isOwned())
        {
            return false;
        }

        if (XTweakConfigs.Features.CLIENT_HARVEST.getBooleanValue() == false)
        {
            return false;
        }

        if (player == null || gameMode == null || hand != InteractionHand.MAIN_HAND)
        {
            return false;
        }

        // 补种那一刻是我们自己调进来的一次 useItemOn，直接放行给原版逻辑去种。
        if (replanting)
        {
            return false;
        }

        // 同一 tick 里已经有一次待补种：让那一轮先收尾，别把它的换种子记录覆盖掉。
        if (pendingPos != null)
        {
            return false;
        }

        BlockPos pos = hitResult.getBlockPos();
        BlockState state = player.level().getBlockState(pos);

        if (isMature(state) == false)
        {
            return false;
        }

        // 2026-10-19 用户要求：<b>固定走副手</b>。
        // 主手模式已删除 —— 主手拿着工具时把种子换进主手会把玩家的工具挤走，
        // 收割体验很差。现在种子一律 SWAP 到副手（button 40），补种用 OFF_HAND，
        // 收尾再换回；主手从头到尾不动。
        boolean offhand = true;

        // 手上的手就决定了「补种要用哪只手」—— 无论这一刻要不要换种子，都必须先记下来。
        // ⚠️ 2026-10-19：旧代码只在 {@code swapSeedIn} 里写 {@code swapOffhand}，
        // 而「手上已经是这种种子」时会提前 return、不进 swapSeedIn ⇒
        // {@code swapOffhand} 留着上一轮的旧值，收尾时用错那只手去还原。
        swapOffhand = offhand;

        // 自动切种子是**可选子功能**：即使背包里没有对应种子，也照常收割
        // （补种能不能成，取决于你手上有没有种子）
        if (PersonalConfig.ClientHarvest.AUTO_SEED.getBooleanValue())
        {
            ItemStack seed = seedFor(player, pos, state);

            if (seed.isEmpty() == false && hasSeed(player, seed.getItem()))
            {
                // 闸门：手上已经是这种种子就什么都不动。
                // 缺了这一步会把选中槽切到“扫描到的第一个”有该种子的快捷栏槽，
                // 中途一旦被打断就会停在错误的槽上。
                if (holdsItem(player, seed.getItem(), offhand) == false)
                {
                    swapSeedIn(player, gameMode, seed.getItem(), offhand);
                }
            }
        }

        pendingPos = pos;
        pendingFace = hitResult.getDirection();
        pendingOffhand = offhand;

        boolean started;

        try
        {
            started = gameMode.startDestroyBlock(pos, hitResult.getDirection());
        }
        catch (RuntimeException e)
        {
            // 破坏这一步就炸了：绝不把「已经换到手上的种子」留在那里，
            // 撤销待补种并立刻换回原来的手 / 槽位，然后让原版右键逻辑自己去处理。
            pendingPos = null;
            pendingFace = null;
            pendingOffhand = false;
            settleSwap(player, gameMode);

            XtweakLog.warn("客户端收割", "破坏成熟作物",
                    "startDestroyBlock 抛异常，已撤销待补种并换回原来的手: {}", e.toString());

            return false;
        }

        // 破坏没被接受（冒险模式 / 领地保护 / 世界边界 / 被其它模组取消等）⇒ 作物还留在原地。
        // 这时绝不能接管这次右键：返回 true 会让注入点把右键 CONSUME 掉，
        // 而下一刻又会对着仍在的成熟作物补种 —— 玩家看到的就是「右键成熟作物完全没反应」。
        // 正确做法是撤销待补种、把种子换回去，返回 false 让原版右键逻辑照常跑。
        if (started == false)
        {
            pendingPos = null;
            pendingFace = null;
            pendingOffhand = false;
            settleSwap(player, gameMode);

            XtweakLog.once("clientHarvest.destroyRejected", "客户端收割", "破坏成熟作物",
                    "这次破坏没有被接受（冒险模式 / 领地保护 / 世界边界 / 被其它模组取消？），"
                            + "本次不接管右键，已撤销待补种并换回种子");

            return false;
        }

        return true;
    }

    /**
     * 客户端 tick 尾部：补种（第二刻）+ 换回原来的手 / 槽位。
     *
     * <p>关键点：<b>收尾一定执行</b>。补种用 {@code try/finally} 包住；
     * 没有待补种却还留着未收尾的换种子记录时，也在这里补做一次
     * （覆盖“上一次被异常 / 掉线 / 关界面打断”的情况）。</p>
     */
    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;

        if (player == null || gameMode == null)
        {
            // 已经不在世界里了：容器点击无从谈起，清掉记录，避免回到世界时按旧槽位乱点。
            pendingPos = null;
            pendingFace = null;
            pendingOffhand = false;
            clearSwapState();
            return;
        }

        if (pendingPos == null)
        {
            // 补偿校验：没有待补种，却还有没换回来的种子 —— 上一次收尾被中断了。
            if (hasOutstandingSwap())
            {
                XtweakLog.debug("客户端收割", "补偿收尾",
                        "发现一次未收尾的换种子记录（上一次补种被打断），本 tick 补做换回");
                settleSwap(player, gameMode);
            }

            return;
        }

        BlockPos pos = pendingPos;
        Direction face = pendingFace;
        boolean offhand = pendingOffhand;

        pendingPos = null;
        pendingFace = null;
        pendingOffhand = false;

        BlockHitResult hitResult = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
        InteractionHand hand = offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;

        replanting = true;

        try
        {
            gameMode.useItemOn(player, hand, hitResult);
        }
        catch (RuntimeException e)
        {
            // 补种本身失败不能连累收尾（finally 会收尾），但要让玩家看得到原因。
            XtweakLog.warn("客户端收割", "自动补种", "补种调用抛异常，仍会换回原来的手: {}", e.toString());
        }
        finally
        {
            replanting = false;

            if (PersonalConfig.ClientHarvest.AUTO_SWAP_BACK.getBooleanValue())
            {
                settleSwap(player, gameMode);
            }
            else
            {
                // 用户明确要求“不换回”：丢弃记账（否则下一 tick 的补偿校验会把它换回去）。
                clearSwapState();
            }
        }
    }

    /** 植物 → 种子：主用 {@code Block.asItem()}（CropBlock 覆写成了对应的种子），AIR 时回退到 getCloneItemStack */
    private static ItemStack seedFor(LocalPlayer player, BlockPos pos, BlockState state)
    {
        Item item = state.getBlock().asItem();

        if (item != null && item != Items.AIR)
        {
            return new ItemStack(item);
        }

        return state.getCloneItemStack(player.level(), pos, false);
    }

    private static boolean hasSeed(LocalPlayer player, Item item)
    {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < 36; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return true;
            }
        }

        return false;
    }

    /** 目标手（主手 / 副手）是否已经拿着这个物品 —— 用来免掉一次没有意义的换槽。 */
    private static boolean holdsItem(LocalPlayer player, Item item, boolean offhand)
    {
        ItemStack held = offhand ? player.getOffhandItem() : player.getMainHandItem();

        return held.isEmpty() == false && held.getItem() == item;
    }

    // ------------------------------------------------------------------
    // 换种子 / 收尾
    // ------------------------------------------------------------------

    /** 是否还有一次「换种子」没有换回来。 */
    private static boolean hasOutstandingSwap()
    {
        return previousSelectedSlot >= 0 || offhandSwapMenuSlot >= 0 || mainHandSwapMenuSlot >= 0;
    }

    /** 丢掉记账（不执行任何点击）。 */
    private static void clearSwapState()
    {
        previousSelectedSlot = -1;
        offhandSwapMenuSlot = -1;
        mainHandSwapMenuSlot = -1;
        mainHandSwapButton = -1;
        swapOffhand = false;
        swappedItem = null;
    }

    /**
     * 把种子拿到手上：先找快捷栏（直接切槽，最省事）；没有再找主背包，
     * 用 {@code ClickType.SWAP} 换进当前快捷栏槽位。副手模式则对目标槽位做
     * {@code ClickType.SWAP} + button 40（原版换副手的按键就是这个操作）。
     *
     * <p>注意：本方法会在动手之前先做一次 {@link #clearSwapState()} 之外的
     * {@link #settleSwap} 保护 —— 调用点已保证没有未收尾的记录。</p>
     */
    private static boolean swapSeedIn(LocalPlayer player, MultiPlayerGameMode gameMode, Item item, boolean offhand)
    {
        Inventory inventory = player.getInventory();

        // 记账必须是“干净”的：调用点已经排除了未收尾的情况，这里再兜一次底。
        if (hasOutstandingSwap())
        {
            return false;
        }

        previousSelectedSlot = inventory.getSelectedSlot();
        swapOffhand = offhand;

        int hotbarSlot = findHotbarSlot(inventory, item);

        if (hotbarSlot < 0)
        {
            int inventorySlot = findMainInventorySlot(inventory, item);

            if (inventorySlot < 0)
            {
                clearSwapState();
                return false;
            }

            if (offhand)
            {
                return swapToOffhand(gameMode, player, toMenuSlot(inventorySlot), item);
            }

            // 主手：把主背包里的种子 SWAP 进当前选中的快捷栏槽位（menu 槽 = 36 + 快捷栏索引）——
            // 并记住这次点击，补种后要原样换回来。
            //
            // ⚠️ 2026-10-19：SWAP 是<b>容器点击</b>，只在背包界面打开时才会被服务端接受。
            // 界面没开（正常边跑边收割的情形）时这一枪会被服务端拒绝，
            // 而点击本身不会报错 —— 结果就是「种子没换进来，补种失败」，
            // 用户看到的就是「主手拿着非种子物品时无法补种」。
            // 所以这里先确认「现在能发容器点击」；不能就<b>放弃这次换种子</b>，
            // 让收割照常进行（补种这一颗放弃，不影响其它作物）。
            if (Minecraft.getInstance().screen == null)
            {
                clearSwapState();
                XtweakLog.once("clientHarvest.noScreenSwap", "客户端收割", "换种子",
                        "种子在主背包里、需要发容器点击换到手上，但当前没有打开背包界面（服务端会拒绝这次点击）；"
                                + "本次跳过补种。把种子放进快捷栏，或打开背包再右键，即可正常补种");
                return false;
            }

            int menuSlot = toMenuSlot(inventorySlot);
            int button = inventory.getSelectedSlot();
            gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, button, ClickType.SWAP, player);
            mainHandSwapMenuSlot = menuSlot;
            mainHandSwapButton = button;
            return true;
        }

        if (offhand)
        {
            return swapToOffhand(gameMode, player, toMenuSlot(hotbarSlot), item);
        }

        inventory.setSelectedSlot(hotbarSlot);
        return true;
    }

    /**
     * 把目标物品换进副手（{@code ClickType.SWAP} + button 40 = 原版 F 键那条容器点击）。
     *
     * <p><b>发完必须立刻校验本地预测</b>：{@code handleInventoryMouseClick} 会先在客户端本地
     * 把这次点击模拟一遍（{@code AbstractContainerMenu.clicked}）再发包，所以只要点击有效，
     * 这一行之后副手就应该已经是目标物品。若仍不是，说明这次点击在本地就没生效
     * （当前 containerId 不是背包、槽位号不合法等），或者服务端的整份重推把它盖回去了 ——
     * 两种情况下都<b>没有</b>发生交换，必须清账并返回失败，绝不能让收尾再发一次反向 SWAP：
     * 那一次换的是「当时副手里的东西 ↔ 记账的那一格」，正好会把没换过的两边真的换掉
     * （副手原物进背包、背包里的种子跑到副手）。</p>
     *
     * @return true = 已确认副手拿着目标物品、记账已建立
     */
    private static boolean swapToOffhand(MultiPlayerGameMode gameMode, LocalPlayer player, int menuSlot, Item item)
    {
        gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, menuSlot, OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);

        // 本地预测校验：不成立就当「这次换种子根本没发生」，不留任何待反向的账。
        if (player.getOffhandItem().is(item) == false)
        {
            clearSwapState();

            XtweakLog.once("clientHarvest.offhandNotApplied", "客户端收割", "换种子",
                    "副手换装点击发出后副手仍是 {}（期望 {}）—— 这次点击没有生效（服务端可能拒绝了这次 SWAP），"
                            + "已放弃换种子，不会发反向 SWAP",
                    player.getOffhandItem().getItem(), item);

            return false;
        }

        offhandSwapMenuSlot = menuSlot;
        swappedItem = item;
        return true;
    }

    /**
     * 收尾：把选中的槽位与（背包 SWAP 情况下的）物品换回原处。
     *
     * <p><b>幂等且有界</b>：每种动作最多做一次，做完立刻清账；无论中间哪一步抛异常，
     * 都在 {@code finally} 里把账清掉，绝不会“记账留着但动作没做”而让下一 tick
     * 重复换槽。</p>
     */
    private static void settleSwap(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        // 这一刻根本没换过种子（手上本来就是那种种子 / 没有种子可换）⇒ 什么都不用还原。
        // ⚠️ 2026-10-19：旧代码无条件往下走，会用上一轮残留的 {@code previousSelectedSlot}
        // 把选中槽切回一个"很久以前"的位置，主观感受就是「主手拿着工具时补种把手上的东西弄没了」。
        if (hasOutstandingSwap() == false)
        {
            clearSwapState();

            return;
        }

        boolean offhand = swapOffhand;

        try
        {
            if (offhand)
            {
                if (offhandSwapMenuSlot >= 0)
                {
                    // 反向 SWAP 之前先做身份校验：只有副手「还是我们换进去的那一堆种子」
                    // （或者那一堆已经用光、副手变成空的）时才换回来。
                    //
                    // 若副手已经是别的东西（玩家按 F 换过、又捡了物品、另一条流程动过副手），
                    // 再换一次会把这些物品错位 —— 宁可让剩下的种子留在副手、副手原物暂存在
                    // 背包那一格，也绝不制造「东西自己乱跑」。剩下的种子留在副手不会白费：
                    // 下一轮 tryHarvest 的 holdsItem() 会直接认成「已经有种子」，
                    // 一个点击都不用发。
                    ItemStack offhandStack = player.getOffhandItem();
                    boolean stillOurs = swappedItem != null
                            && (offhandStack.isEmpty() || offhandStack.is(swappedItem));

                    if (stillOurs)
                    {
                        // SWAP 是对称的：对同一个槽位再做一次就换回来了
                        gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, offhandSwapMenuSlot,
                                OFFHAND_SWAP_BUTTON, ClickType.SWAP, player);
                    }
                    else if (offhandStack.isEmpty() == false)
                    {
                        XtweakLog.once("clientHarvest.offhandChanged", "客户端收割", "换回副手",
                                "收尾时副手已经不是本轮换进去的 {}（现在是 {}）—— 跳过反向 SWAP，只清记账，"
                                        + "避免把两边物品错位", swappedItem, offhandStack.getItem());
                    }
                }

                return;
            }

            // 先把选中槽位还原（本地字段），再做容器 SWAP ——
            // handleInventoryMouseClick 用的是“显式快捷栏索引 button”，不依赖当前选中槽，
            // 所以这个顺序只是为了把本地状态尽早恢复。
            if (previousSelectedSlot >= 0)
            {
                player.getInventory().setSelectedSlot(previousSelectedSlot);
            }

            // 主背包换进快捷栏的那种情况：再做一次同样的 SWAP，把种子的剩余部分放回背包原槽、
            // 原来的物品拿回快捷栏（与副手分支对称）
            if (mainHandSwapMenuSlot >= 0)
            {
                gameMode.handleInventoryMouseClick(INVENTORY_MENU_ID, mainHandSwapMenuSlot,
                        mainHandSwapButton, ClickType.SWAP, player);
            }
        }
        catch (RuntimeException e)
        {
            // 收尾失败也必须把账清干净（否则下一 tick 的补偿校验会重复点击）。
            XtweakLog.warn("客户端收割", "换回原槽位",
                    "换回时抛异常（服务端可能拒绝了这次容器点击），已清掉记账: {}", e.toString());
        }
        finally
        {
            clearSwapState();
        }
    }

    private static int findHotbarSlot(Inventory inventory, Item item)
    {
        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return i;
            }
        }

        return -1;
    }

    private static int findMainInventorySlot(Inventory inventory, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack.isEmpty() == false && stack.getItem() == item)
            {
                return i;
            }
        }

        return -1;
    }

    /** Inventory 索引 → InventoryMenu 槽位号：0~8 快捷栏 = 36~44，9~35 主背包 = 9~35 */
    private static int toMenuSlot(int inventorySlot)
    {
        return inventorySlot < 9 ? inventorySlot + 36 : inventorySlot;
    }
}
