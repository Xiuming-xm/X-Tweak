package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 「附魔台自动补青金石」—— 打开附魔台界面时，只要背包里还有青金石，
 * 就把附魔台的青金石槽填满。
 *
 * <h2>为什么不直接改槽位内容</h2>
 *
 * <p>附魔台的槽位是<b>服务端容器</b>。客户端直接改 {@code ItemStack} 只会改本地那一份，
 * 服务端不知道，下一次同步就会被覆盖回去，严重时还会因为「客户端容器内容与服务端不一致」
 * 触发反作弊 / 回弹。</p>
 *
 * <p>所以这里走<b>和玩家手动操作完全同一条路</b>：
 * {@link net.minecraft.client.multiplayer.MultiPlayerGameMode#handleInventoryMouseClick
 * handleInventoryMouseClick(..., ClickType.QUICK_MOVE, ...)} ——
 * 等价于「在背包里的青金石上按一下 Shift + 左键」。
 * 原版 {@code EnchantmentMenu.quickMoveStack} 对青金石的目标就是槽位 1（青金石槽），
 * 会自动合并到不溢出为止，所以不必自己算数量。</p>
 *
 * <h2>触发条件</h2>
 *
 * <ul>
 *   <li>功能开关打开；</li>
 *   <li>玩家手上没拿着东西（正在拖拽时绝不插手，否则会和玩家的点击抢）；</li>
 *   <li>青金石槽为空，或槽内数量 <b>≤ 补充阈值</b>（子设置，3–63，默认 3）；
 *       槽里放着别的东西时不动它；</li>
 *   <li>背包（含快捷栏）里能找到青金石。</li>
 * </ul>
 *
 * <p>每次点击后等 {@value #REFILL_COOLDOWN_TICKS} tick 再允许下一次：
 * 服务端的容器同步回来之前，本地看到的还是旧内容，不等一下会连着发好几个
 * 同一个槽位的点击。</p>
 */
public final class EnchantTableAutoLapis
{
    /** 功能标识 —— 与功能总开关同名。 */
    public static final String FEATURE_ID = "enchantTableAutoLapis";

    /** 两次自动点击之间的最小间隔（tick）。 */
    private static final int REFILL_COOLDOWN_TICKS = 4;

    /**
     * 原版 {@code EnchantmentMenu} 的槽位布局：
     * {@code 0} = 待附魔物品，{@code 1} = 青金石，{@code 2} 起是玩家背包（27 格）+ 快捷栏（9 格）。
     */
    private static final int LAPIS_SLOT = 1;
    private static final int FIRST_PLAYER_SLOT = 2;

    /** 下一次允许点击的 {@code player.tickCount}。 */
    private static int nextAllowedTick = Integer.MIN_VALUE;

    private EnchantTableAutoLapis()
    {
    }

    /**
     * 附魔台界面每 tick 调一次（{@code EnchantmentScreen#containerTick} 的 TAIL）。
     *
     * @param menu 当前附魔台的菜单；为 {@code null} 时什么都不做
     */
    public static void onContainerTick(EnchantmentMenu menu)
    {
        if (menu == null)
        {
            return;
        }

        if (XTweakConfigs.Features.ENCHANT_TABLE_AUTO_LAPIS.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || minecraft.gameMode == null)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "自动补青金石",
                () -> tryRefill(minecraft, player, menu));
    }

    private static void tryRefill(Minecraft minecraft, LocalPlayer player, EnchantmentMenu menu)
    {
        // 玩家正拿着东西（拖拽 / 分堆）时让路，避免和人的点击打架
        if (menu.getCarried().isEmpty() == false)
        {
            return;
        }

        Slot lapisSlot = menu.getSlot(LAPIS_SLOT);
        ItemStack inSlot = lapisSlot.getItem();

        // 槽里有别的物品：不是我们能动的东西（正常情况下放不进去，但装模组可能）
        if (inSlot.isEmpty() == false && inSlot.is(Items.LAPIS_LAZULI) == false)
        {
            return;
        }

        // 已经满了就没有「补充」这回事
        int threshold = PersonalConfig.EnchantTableAutoLapis.REFILL_THRESHOLD.getIntegerValue();
        int current = inSlot.isEmpty() ? 0 : inSlot.getCount();

        // 阈值语义：槽内数量 ≤ 阈值才补。补的动作是「Shift + 左键」搬一整叠，
        // 所以补完通常直接到 64；64 > 阈值（阈值最大 63），下一 tick 自然不会再点。
        if (current > threshold)
        {
            return;
        }

        if (player.tickCount < nextAllowedTick)
        {
            return;
        }

        // 注意：最后一个参数是「菜单里的槽位序号」（{@code menu.slots} 的下标），
        // 不是 {@code Slot#index}（那是槽位在自己容器里的下标，玩家背包从 0 数起）。
        // 两者在玩家背包段正好差 2，用错会把点击发到别的格子上。
        for (int menuIndex = FIRST_PLAYER_SLOT; menuIndex < menu.slots.size(); menuIndex++)
        {
            Slot slot = menu.getSlot(menuIndex);

            // 只碰玩家背包（含快捷栏）里的格子；附魔台自己的两个槽不是 Inventory
            if ((slot.container instanceof Inventory) == false || slot.hasItem() == false)
            {
                continue;
            }

            if (slot.getItem().is(Items.LAPIS_LAZULI) == false || slot.mayPickup(player) == false)
            {
                continue;
            }

            nextAllowedTick = player.tickCount + REFILL_COOLDOWN_TICKS;
            minecraft.gameMode.handleInventoryMouseClick(menu.containerId, menuIndex, 0,
                    ClickType.QUICK_MOVE, player);
            return;
        }
    }
}
