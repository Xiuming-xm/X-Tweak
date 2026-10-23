package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

/**
 * <b>双击无法放回修复</b>（MC-306262）—— 双击收集同类物品之后，短时间内点不回槽位里。
 *
 * <h2>1. 玩家看到的现象</h2>
 *
 * <p>光标上拿着一堆物品，在同类物品的槽上双击 ⇒ 整箱同类的物品被一次性「收集」进光标
 * （这是原版有意的功能）。<b>但是紧接着想把它们放回槽里时，连着点好几下都没反应</b>，
 * 停手等一会儿再点又正常了 —— 也就是「短时间内无法放回」。</p>
 *
 * <h2>2. 原版为什么会有这个 bug（字节码依据）</h2>
 *
 * <p>三份字节码拼起来就是完整的因果链（{@code javap -p -c}，1.21.11 官方映射 jar）：</p>
 *
 * <h3>① 双击收集 = 松开鼠标时发 {@code ClickType.PICKUP_ALL}</h3>
 * <pre>
 * AbstractContainerScreen.mouseReleased:
 *   64: aload_0 / 65: getfield  doubleclick:Z          ← 只看这个布尔
 *   75: invokevirtual MouseButtonEvent.button:()I / 79: ifne 246   ← 只认左键
 *  224: aload_0 / 225: aload_2                          ← 松开位置底下那个槽
 *  232: getstatic  ClickType.PICKUP_ALL
 *  235: invokevirtual slotClicked:(...ClickType;)V
 * </pre>
 *
 * <h3>② {@code doubleclick} 是怎么来的：同槽 + 250 ms 内 + 同一个界面 + 同一个键</h3>
 * <pre>
 * AbstractContainerScreen.mouseClicked:
 *   61..80: doubleclick = (lastClickSlot == 按下位置那个槽) && &lt;外部传进来的双击标志&gt;
 * 508..511: lastClickSlot = 本次按下位置那个槽      ← 方法末尾，点槽必经
 *
 * MouseHandler.onButton（那个「外部传进来的双击标志」的出处）:
 *  271: Util.getMillis() / 274: lstore 14
 *  283: (now - lastClick.time) &lt; 250L
 *  300: lastClick.screen() == 当前界面
 *  312: lastClickButton == 本次按键
 *  324: 四条全真 ⇒ 标志 = true
 * </pre>
 * <p><b>注意 {@code lastClickSlot} 不会被清空，250 ms 也是滑动窗口</b>：
 * 第 3 次、第 4 次……只要还在 250 ms 之内点同一个槽，{@code doubleclick} 依然是 true，
 * 于是<b>每一次松开都再发一遍 PICKUP_ALL</b>。</p>
 *
 * <h3>③ PICKUP_ALL 永远不会「放回去」</h3>
 * <pre>
 * AbstractContainerMenu.doClick(IIL...ClickType;...) 的 PICKUP_ALL 分支（偏移 1613 起）:
 * 1729: ItemStack.getCount()I / 1734: ItemStack.getMaxStackSize()I
 * 1739: if_icmpge 1869        ← 光标那堆已经满了 ⇒ 直接跳出去，整个分支什么都不做
 * 1849: ItemStack.grow:(I)V    ← 分支里唯一会改物品的调用就是「往光标里加」
 * 1875: return                 ← 全文没有 setByPlayer / safeInsert，没有任何放置路径
 * </pre>
 * <p>而双击收集之后光标那堆<b>恰好就是满的</b>，所以后续那些被误判成 PICKUP_ALL 的点击
 * 每一下都是彻底的空操作 —— 玩家看到的正是「点不回去」。停手超过 250 ms，
 * {@code MouseHandler} 的窗口过期，下一次点击恢复成普通 {@code PICKUP}，于是又能放下。</p>
 *
 * <h2>3. 修法（本工程为什么这么做）</h2>
 *
 * <p>这是<b>纯客户端</b>的判断：发哪个 {@code ClickType} 完全由客户端的
 * {@code AbstractContainerScreen} 决定，改它不影响服务端校验，也不需要自建网络包。
 * 原则是「<b>一次双击手势最多收集一次</b>」：</p>
 *
 * <ol>
 *   <li>{@code slotClicked} 的 HEAD 记账：真的发出了 {@link ClickType#PICKUP_ALL}
 *       （记录它作用在哪个槽、什么时候）；</li>
 *   <li>{@code mouseReleased} 的 HEAD：如果这一次松开又要命中同一个槽、而且还在
 *       {@link #WINDOW_MILLIS} 窗口内，就把原版那个 {@code doubleclick} 布尔压成 false，
 *       让它走原版<b>普通点击</b>的那条路（那条路是 PICKUP，能放回）；</li>
 *   <li>每次压制都刷新时间戳 —— 玩家只要在同一个槽上持续快速连点，就一直按普通点击处理；
 *       真的停手 {@value #WINDOW_MILLIS} 毫秒之后状态自动过期，双击收集功能<b>原样恢复</b>。</li>
 * </ol>
 *
 * <p>只改 {@code doubleclick} 一个布尔：不碰 {@code quickCraftSlots}、不碰
 * {@code isQuickCrafting}、不碰光标、不碰服务端，所以「拖动分堆」等其它鼠标手势
 * 一个字都没变。窗口长度刻意取 {@value #WINDOW_MILLIS} —— 与原版双击判定同源，
 * 比它长或短都会让行为变得难以解释。</p>
 *
 * <p><b>开关关闭时</b>：{@link #isEnabled()} 为 false，两个入口第一行就返回 false，
 * mixin 那边不会写任何字段，原版逐字不变。</p>
 */
public final class DoubleClickRestoreFix
{
    /**
     * 双击窗口长度（毫秒）。
     *
     * <p>原版 {@code MouseHandler.onButton} 里就是 {@code ldc2_w 250L}（偏移 293），
     * 这里刻意用同一个值：我们的「压制窗口」必须与原版「双击窗口」同步，
     * 否则会出现「原版已经不认为是双击了、我们还在压制」这种无法解释的空档。</p>
     */
    public static final long WINDOW_MILLIS = 250L;

    /** 刚刚发出过 PICKUP_ALL 的那个菜单槽号；-1 = 当前没有有效记录。 */
    private static int collectedSlot = -1;

    /** 上面那次收集/上次压制的时间戳（{@code Util.getMillis()}，与原版同一时钟）。 */
    private static long collectedAt = 0L;

    private DoubleClickRestoreFix()
    {
    }

    /** 开关是否打开（默认 false：不改原版行为的底线）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.DOUBLE_CLICK_RESTORE_FIX.getBooleanValue();
    }

    /**
     * 记账：客户端刚刚决定发出一次双击收集。
     *
     * <p>由 mixin 注入在 {@code AbstractContainerScreen.slotClicked} 的 HEAD 调用。
     * 该方法收得到「最终确定的 ClickType」，所以这里能精确识别
     * {@link ClickType#PICKUP_ALL}（原版整个类里只有松开鼠标那一处会发它）。</p>
     *
     * @param clickType 本次真正要发出去的点击类型
     * @param slot      本次作用的槽（可为 null —— 点在界面外时原版传 -999）
     */
    public static void onSlotClicked(ClickType clickType, Slot slot)
    {
        if (isEnabled() == false || clickType != ClickType.PICKUP_ALL || slot == null)
        {
            return;
        }

        FeatureGuard.run(XTweakConfigs.Features.DOUBLE_CLICK_RESTORE_FIX, "记录一次双击收集", () ->
        {
            collectedSlot = slot.index;
            collectedAt = Util.getMillis();
        });
    }

    /**
     * 判断这一次松开是否应当<b>放弃</b>「双击收集」、退回普通点击。
     *
     * <p>由 mixin 注入在 {@code AbstractContainerScreen.mouseReleased} 的 HEAD 调用。
     * 只有在「上一次真的收集过 + 还是那个槽 + 仍在 {@link #WINDOW_MILLIS} 之内」三条同时成立
     * 时才返回 true；返回 true 时调用方会把 {@code doubleclick} 置为 false。</p>
     *
     * @param lastClickSlot 原版的 {@code lastClickSlot}（本次按下位置那个槽，可为 null）
     * @return true = 请把这次松开的 {@code doubleclick} 压成普通点击
     */
    public static boolean shouldDowngradeToPickup(Slot lastClickSlot)
    {
        if (isEnabled() == false)
        {
            return false;
        }

        // 单功能容错：这里一旦出事，只让「修复」失效，绝不能把整个容器界面拖下水
        return FeatureGuard.call(XTweakConfigs.Features.DOUBLE_CLICK_RESTORE_FIX, "压制重复的双击收集",
                () -> computeDowngrade(lastClickSlot), Boolean.FALSE);
    }

    private static boolean computeDowngrade(Slot lastClickSlot)
    {
        // 没记录 / 换了个槽：这不是「刚收集完又连点」，保持原版行为
        if (collectedSlot < 0 || lastClickSlot == null || lastClickSlot.index != collectedSlot)
        {
            return false;
        }

        long now = Util.getMillis();

        // 已经停手超过窗口：原版早就不会算双击了，清掉记录、彻底恢复原版
        if (now - collectedAt >= WINDOW_MILLIS)
        {
            collectedSlot = -1;
            return false;
        }

        // 续期：只要玩家还在同一个槽上快速连点，就一直按普通点击处理，
        // 免得「点两下放回、第三下又被吞掉」
        collectedAt = now;
        return true;
    }
}
