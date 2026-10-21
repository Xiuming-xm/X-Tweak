package ink.xiuming.xtweak.feature.piston;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 「能否秒破活塞」测量 —— 红石火把模式的<b>硬性准入条件</b>。
 *
 * <p>无头活塞要求「断火把 / 挖活塞 / 放替换活塞」落在同一服务端 tick；慢镐下客户端预测
 * 与服务端 elapsed 无法稳定对齐，因此红石火把模式必须能秒破活塞。拉杆模式不受此限制。</p>
 *
 * <h2>为什么需要单独一个类</h2>
 *
 * <p>这条门槛被三处共用，口径必须<b>完全一致</b>，否则会出现「批量放行、单格拒绝」
 * 或者「判定说能秒破、实际挖了 4 tick」这种自相矛盾：</p>
 *
 * <ul>
 *   <li><b>批量入口</b>（{@link PbQueue#start}）：整批直接拒绝，给一句明确的动作栏提示；</li>
 *   <li><b>单格入口</b>（{@code PbBreakSession.startSession}）：开工前的最后一道闸，
 *       必须在<b>放下任何方块之前</b>拒绝；</li>
 *   <li><b>挖掘阶段</b>（{@code PbBreakSession.startMining}）：决定这一格走「快速路径」
 *       还是「慢速节流路径」。</li>
 * </ul>
 *
 * <h2>2026-10-20 决定性修正：判据从「一刻挖穿」改成「几刻内挖掉」</h2>
 *
 * <p><b>上一版用 {@code 每刻进度 >= 1.0}，是错的</b>，实测日志证据：</p>
 * <pre>
 * PB 慢镐 | 开始 ... 工具=minecraft:netherite_pickaxe 每刻进度=0.2800 预计刻数=4
 * PB 激励源 | 拒绝红石火把：... 当前工具/效果每刻进度 0.28
 * </pre>
 *
 * <p>也就是：玩家的下界合金镐挖活塞 <b>4 tick 就挖完</b>（体感就是「秒破」），
 * 但旧判据要求一刻直接挖穿（{@code >= 1.0}）—— <b>把明明能秒破的镐判成了不能秒破</b>，
 * 于是红石火把模式整批被跳过。这就是用户报的
 * 「我那把镐子是能秒破活塞的，但被判断为无法秒破」。</p>
 *
 * <p>同时旧实现还有两个独立缺陷：① 用 {@code player.blockPosition()} 而不是目标方块位置
 * 去算进度，日志里因此出现过 {@code 0.02} 这种明显不合理的值（那是在拿错误位置 / 错误手持物
 * 估算）；② 判定结果受「离地 ÷5 / 水下 ÷5」这类<b>判定瞬间</b>的玩家状态影响，
 * 玩家跳在空中按热键就会被误拒。</p>
 *
 * <h2>现在的口径：位置无关的「挖完活塞需要几刻」</h2>
 *
 * <p>判据是 <b>{@code ceil(1 / 每刻进度) <= 允许刻数}</b>，默认允许 {@value #DEFAULT_MAX_MINE_TICKS} tick
 * （配置项「秒破判定刻数」）。语义直接对上用户直觉：</p>
 *
 * <ul>
 *   <li>效率 V 下界合金镐：{@code ~0.76} ⇒ 2 tick ⇒ 通过；</li>
 *   <li>实测那把下界合金镐（带急迫 II）：{@code 0.28} ⇒ 4 tick ⇒ <b>通过</b>（旧版在这里被误拒）；</li>
 *   <li>空手 / 非正确工具：{@code 0.022} ⇒ 45 tick ⇒ 拒绝（红石火把在原理上撑不到那么久）。</li>
 * </ul>
 *
 * <p>速度计算完整包含：效率附魔（属性 {@code MINING_EFFICIENCY}）、急迫 / 挖掘疲劳状态效果、
 * 工具是否正确；并<b>刻意去掉</b>「离地 ÷5」「眼在水里 ÷5」这两个位置/瞬时状态惩罚 ——
 * 本判定回答的是「这把镐能不能快速挖掉活塞」这一能力问题，不是「这一刻能不能」。</p>
 *
 * <p>纯客户端只读：不切换选中格、不发包、不改任何世界或玩家状态。</p>
 */
public final class PbInstantBreak
{
    /** 「秒破判定刻数」的默认值（配置项缺省时用）。 */
    public static final int DEFAULT_MAX_MINE_TICKS = 8;

    /**
     * 状态机真正会用的那把工具<b>挖活塞的每刻进度</b>（位置无关，含附魔与状态效果）。
     *
     * @return 进度；不在世界里 / 算不出来返回 {@code 0}（按「不能秒破」处理）
     */
    public static float pistonProgressPerTick(LocalPlayer player, ClientLevel level)
    {
        if (player == null || level == null)
        {
            return 0.0F;
        }

        int slot = candidateToolSlot(player);

        return slot < 0 ? 0.0F : progressForSlot(player, slot);
    }

    /**
     * 指定工具挖活塞的每刻进度（位置无关）。
     *
     * <p>为了让「附魔 / 状态效果 / 工具正确性 / 除数」全部由原版保证（1.21.11 的效率附魔是
     * 玩家属性 {@code MINING_EFFICIENCY}，手工复刻极易漏项），这里把选中格临时切到那把工具，
     * 直接调原版 {@code BlockState.getDestroyProgress}，算完立刻切回。</p>
     */
    private static float progressForSlot(LocalPlayer player, int slot)
    {
        if (player == null || slot < 0)
        {
            return 0.0F;
        }

        Inventory inventory = player.getInventory();
        int previous = inventory.getSelectedSlot();
        boolean switched = slot != previous;

        if (switched)
        {
            // 只改本地字段：不发 ServerboundSetCarriedItemPacket、不改任何世界状态。
            inventory.setSelectedSlot(slot);
        }

        try
        {
            return vanillaProgress(player);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return 0.0F;
        }
        finally
        {
            if (switched)
            {
                inventory.setSelectedSlot(previous);
            }
        }
    }

    /**
     * 用「当前手持」按原版公式算挖活塞的每刻进度，但<b>去掉位置惩罚</b>。
     *
     * <p>原版 {@code Player.getDestroySpeed} 里有两项与位置有关的 ÷5：</p>
     * <ul>
     *   <li>离地（{@code !onGround()}）；</li>
     *   <li>眼在水里（{@code isEyeInFluid(WATER)}）。</li>
     * </ul>
     *
     * <p>本判定回答的是「<b>这把镐能不能快速挖掉活塞</b>」这个能力问题，不是「玩家此刻站没站好」。
     * 玩家跳在空中按一下热键就被判成「不能秒破」显然不对，所以这里把这两项乘回去。
     * 其余项目（附魔 / 急迫 / 疲劳 / 工具正确性 / 除数）全部保留原版结果。</p>
     */
    private static float vanillaProgress(LocalPlayer player)
    {
        BlockState piston = Blocks.PISTON.defaultBlockState();
        // 位置只影响上面那两项惩罚；硬度取方块自身（活塞 1.5）与 position 无关。
        net.minecraft.core.BlockPos pos = player.blockPosition();
        float progress = piston.getDestroyProgress(player, player.level(), pos);

        if (progress <= 0.0F)
        {
            return 0.0F;
        }

        // 乘回位置惩罚：原版是「速度 ÷5」，进度与速度线性，所以进度 ×5 即还原。
        if (player.onGround() == false)
        {
            progress *= 5.0F;
        }

        if (player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER))
        {
            progress *= 5.0F;
        }

        return progress;
    }

    /** 挖掉活塞需要多少 tick（{@code ceil(1 / 进度)}）；进度无效返回 {@link Integer#MAX_VALUE}。 */
    public static int mineTicks(float progressPerTick)
    {
        if (progressPerTick <= 0.0F)
        {
            return Integer.MAX_VALUE;
        }

        return (int) Math.ceil(1.0F / progressPerTick);
    }

    /** 按配置的「秒破判定刻数」判断这个进度算不算能秒破。 */
    public static boolean isInstantProgress(float progressPerTick)
    {
        return mineTicks(progressPerTick) <= maxMineTicks();
    }

    /** 当前工具 / 效果能不能秒破活塞（红石火把模式的硬性前提）。 */
    public static boolean canInstantlyBreakPiston(LocalPlayer player, ClientLevel level)
    {
        return isInstantProgress(pistonProgressPerTick(player, level));
    }

    /** 允许的最大挖活塞刻数（配置项，钳到区间内）。 */
    public static int maxMineTicks()
    {
        try
        {
            return Math.max(2, Math.min(20, PbSharedConfig.TORCH_MAX_MINE_TICKS.getIntegerValue()));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return DEFAULT_MAX_MINE_TICKS;
        }
    }

    /**
     * 统一的「红石火把模式拒绝」文案。
     *
     * <p>批量拒绝、单格拒绝、以及开工后兜底中止共用同一句，避免三个入口说法不一致
     * （用户把动作栏提示和日志对照时最容易发现这种不一致）。必须以
     * 「红石火把模式需要能秒破活塞」开头 —— 批量队列的跳过归因按这句话识别。</p>
     */
    public static String torchRefusalMessage(float progress)
    {
        int ticks = mineTicks(progress);
        String ticksText = ticks == Integer.MAX_VALUE ? "无法估算" : ("约 " + ticks + " tick");

        return "红石火把模式需要能秒破活塞（当前最好的镐挖活塞 " + ticksText
                + "，每刻进度 " + String.format(java.util.Locale.ROOT, "%.2f", progress)
                + "，上限 " + maxMineTicks() + " tick）；请改用拉杆模式，或换上更好的镐 / 叠上急迫效果后重试";
    }

    /** 当前状态下若用红石火把会被拒绝，返回拒绝原因；可用返回 {@code null}。 */
    public static String torchRefusalReason(LocalPlayer player, ClientLevel level)
    {
        float progress = pistonProgressPerTick(player, level);

        return isInstantProgress(progress) ? null : torchRefusalMessage(progress);
    }

    /**
     * 状态机真正会用的那把工具<b>所在的快捷栏格</b> —— 与 {@code PbBreakSession.startMining} 同序：
     * <ol>
     *   <li>快捷栏里「最快且对活塞是正确工具（镐）」的那一格；</li>
     *   <li>没有镐 ⇒ 第一个空手格（空手挖活塞要 45 tick —— 这正是要拒绝火把的场景）；</li>
     *   <li>两者都没有 ⇒ 当前选中格（状态机此时会在 startSession 更早处直接拒绝）。</li>
     * </ol>
     * 工具<b>不会</b>从主背包取（只有材料会），所以这里只看 0~8。
     */
    private static int candidateToolSlot(LocalPlayer player)
    {
        Inventory inventory = player.getInventory();
        BlockState piston = Blocks.PISTON.defaultBlockState();
        int bestSlot = -1;
        float bestSpeed = -1.0F;

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            ItemStack stack = inventory.getItem(i);

            if (stack == null || stack.isEmpty() || stack.isCorrectToolForDrops(piston) == false)
            {
                continue;
            }

            // 排序口径与 startMining 一致：都按「含附魔的挖活塞速度」挑，避免
            // 「判定用无附魔的那把、实际开挖用有附魔的那把」这种口径错位。
            float speed = stack.getDestroySpeed(piston);

            if (speed > bestSpeed)
            {
                bestSpeed = speed;
                bestSlot = i;
            }
        }

        if (bestSlot >= 0)
        {
            return bestSlot;
        }

        for (int i = 0; i < Inventory.getSelectionSize(); ++i)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }

        return inventory.getSelectedSlot();
    }

    private PbInstantBreak()
    {
    }
}
