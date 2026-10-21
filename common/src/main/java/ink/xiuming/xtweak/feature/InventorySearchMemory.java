package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.ConfigManager;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.CreativeModeTab;

import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 创造模式物品栏搜索词记忆 —— 关掉创造物品栏 / 切换页签再回来时，搜索框里的文字不丢
 *
 * <h2>一、目标版本</h2>
 *
 * <p>本工程的目标版本是 <b>1.21.11</b>（{@code minecraft_version=1.21.11} + Java 21），
 * 而且用的是 <b>Mojang 官方映射</b> —— 源码里的类名直接写
 * {@code net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen} /
 * {@code net.minecraft.client.input.KeyEvent} / {@code net.minecraft.world.item.CreativeModeTab}，
 * 没有 yarn / intermediary 名，所以目标类与方法可以逐字对照，无需翻译。</p>
 *
 * <h2>二、它记什么、记在哪、什么时候恢复</h2>
 *
 * <p>本功能要做的事很小，机制整段列出来是：</p>
 *
 * <h2>三、为什么「切页签」这一条跑不掉（javap 实测的原版行为）</h2>
 *
 * <p>{@code javap -p -c net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen}
 * （1.21.11 官方映射 jar）显示 {@code private void selectTab(CreativeModeTab)} 的尾部
 * （字节码 offset 660~768，方法体 1405~1753 行）是这样：</p>
 *
 * <pre>
 *  660: getstatic     #241   // Field selectedTab:LCreativeModeTab;
 *  663: invokevirtual #245   // CreativeModeTab.getType()LCreativeModeTab$Type;
 *  666: getstatic     #313   // Field CreativeModeTab$Type.SEARCH
 *  669: if_acmpne     718
 *  672: searchBox.setVisible(true)
 *  681: searchBox.setCanLoseFocus(false)
 *  689: searchBox.setFocused(true)
 *  696: aload_2              // 局部变量 2 = 进入本方法时的旧 selectedTab
 *  697: aload_1              // 参数 = 新页签
 *  698: if_acmpeq     711
 *  701: searchBox.setValue("")        &lt;-- ⚠ 切到搜索页签时原版会清空搜索框
 *  711: refreshSearchResults()          &lt;-- 恢复动作要赶在这之后重新塞值
 *  715: goto          752
 *  718: searchBox.setVisible(false)     &lt;-- 非搜索页签分支
 *  727: searchBox.setCanLoseFocus(true)
 *  735: searchBox.setFocused(false)
 *  743: searchBox.setValue("")        &lt;-- ⚠ 离开搜索页签时原版也会清空
 *  752: scrollOffs = 0.0
 *  758: menu.scrollTo(0.0f)
 *  768: return
 * </pre>
 *
 * <p>也就是说<b>原版每次切页签都会主动把搜索框清空</b>（离开时 offset 743、进入时 offset 701），
 * 所以「切页签不丢」必须靠我们自己把值塞回去。在 {@code refreshSearchResults()} 调用<b>之前</b>塞值
 * 可以省一次刷新；本实现改用 {@code @At("TAIL")} +
 * {@code @Shadow refreshSearchResults()}（原因见
 * {@link ink.xiuming.xtweak.mixin.InventorySearchMemoryMixin} 第四节：
 * 本工程<b>禁止</b>新增 {@code @At(target = "Lnet/minecraft/...")} 字符串）。</p>
 *
 * <p>另外 {@code init()V} 里原版自己也调了两次 {@code selectTab}（offset 126 与 191），
 * 所以 {@code init} 那次恢复与 {@code selectTab} 那次恢复会重叠触发 —— <b>幂等</b>，
 * 值一样、刷新两次，无害。</p>
 *
 * <h2>四、本实现补的两个子设置</h2>
 *
 * <p>按本工程惯例（与其它一级功能同一套写法）拆成总开关 + 两个子设置，
 * 见 {@link PersonalConfig.InventorySearchMemory}：</p>
 *
 *
 * <h2>五、纯客户端 &amp; 关闭总开关时</h2>
 *
 * <p>只碰 {@code CreativeModeInventoryScreen} / {@code EditBox} 这两个纯客户端类型，
 * 不发任何网络包、不注册任何服务端内容；注入点登记在 {@code xtweak-common.mixins.json} 的
 * {@code client} 数组里，专用服务端不会加载。总开关关闭时
 * {@link #isEnabled()} 恒 false，四个注入点全部在入口直接返回 ——
 * 搜索框的行为与不装本模组<b>逐字节一致</b>（该清空就清空）。</p>
 */
public final class InventorySearchMemory
{
    /**
     * 记忆的搜索词。
     *
     * <p><b>为什么是 static</b>：搜索词与具体哪个界面实例无关，
     * 而 {@code CreativeModeInventoryScreen} 每次打开都是新实例 —— 挂在实例上关界面就丢了。
     * 本实现把它放在 feature 类里
     * （本工程约定：逻辑在 {@code feature/}，mixin 只做注入）。</p>
     *
     * <p>只有一个客户端主线程会碰它，不需要加锁。</p>
     */
    private static String query = "";

    /** 内存里的搜索词与待持久化的值不一致时为 true（只有开了「跨重启记住」才可能为 true）。 */
    private static boolean dirty = false;

    private InventorySearchMemory()
    {
    }

    /** 总开关 —— {@code xtweak.config} 里的 {@code persistentInventorySearch}。每次调用实时读取。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.PERSISTENT_INVENTORY_SEARCH.getBooleanValue();
    }

    /**
     * 当前页签是不是搜索页签 —— 判的是
     * {@code selectedTab.getType() == CreativeModeTab.Type.SEARCH}。
     *
     * <p>1.21.11 的 {@code CreativeModeTab$Type} 是枚举，javap 实测四个常量：
     * {@code CATEGORY} / {@code INVENTORY} / {@code HOTBAR} / {@code SEARCH}
     * （{@code getType()} 是 public 方法）。用 {@code ==} 比 {@code equals} 更直接，
     * 枚举常量本来就是同一实例。</p>
     */
    public static boolean isSearchTab(CreativeModeTab tab)
    {
        return tab != null && tab.getType() == CreativeModeTab.Type.SEARCH;
    }

    /**
     * 保存时机 —— 由 mixin 在 {@code keyReleased(KeyEvent)Z} 的 HEAD 调到。
     *
     * <p>判定条件：只有搜索框<b>既可见又处于焦点</b>时才记。
     * 原版在搜索页签上把 {@code searchBox} 设为可见 + {@code setCanLoseFocus(false)} + 聚焦，
     * 所以在搜索页签上打字时每个字符的松开都会经过这里，
     * 搜索词在打字过程中就一直在内存里，不需要额外的「关闭界面」时机。</p>
     *
     * @param searchBox 目标界面上的搜索框（可能为 null —— 例如非创造模式玩家走的是
     *                  {@code init()} 的提前返回分支）
     */
    public static void onKeyReleased(EditBox searchBox)
    {
        if (isEnabled() == false || searchBox == null)
        {
            return;
        }

        if (searchBox.isFocused() == false || searchBox.isVisible() == false)
        {
            return;
        }

        remember(searchBox.getValue());
    }

    /**
     * 关闭界面时再记一次 —— <b>本实现补的保险</b>，没有这一处。
     *
     * <p>只靠 {@code keyReleased} 攒值，理论上「打完最后一个字符的那次松键」一定发生过，
     * 但万一键盘事件被别的模组吞掉、或者玩家用鼠标把搜索框里的字选中删掉后直接按 E 关界面，
     * 那套就可能漏一次。{@code removed()} 是原版关界面必经的一步，在这里补记一次最省事：
     * 顺便也把「跨重启」那一份落盘。</p>
     */
    public static void onScreenRemoved(EditBox searchBox)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (searchBox != null)
        {
            remember(searchBox.getValue());
        }

        flush();
    }

    /**
     * 把记忆的搜索词写回搜索框。
     *
     * @return <b>true 表示已经写进去了，调用方必须再调一次 {@code refreshSearchResults()}</b>；
     *         false 表示什么都没做（功能关着 / 没有记忆值 / 搜索框不存在）
     */
    public static boolean restore(EditBox searchBox)
    {
        if (isEnabled() == false || searchBox == null)
        {
            return false;
        }

        String saved = getSavedQuery();

        if (saved.isEmpty())
        {
            return false;
        }

        searchBox.setValue(saved);

        return true;
    }

    /**
     * 切换页签时的恢复 —— 多一层子设置判定。
     *
     * @return 同 {@link #restore(EditBox)}
     */
    public static boolean restoreOnTabSwitch(EditBox searchBox)
    {
        if (PersonalConfig.InventorySearchMemory.RESTORE_ON_TAB_SWITCH.getBooleanValue() == false)
        {
            return false;
        }

        return restore(searchBox);
    }

    /**
     * 当前该恢复成什么文字。
     *
     * <p>优先用本次游戏内存里记下的值（{@link #query}）；内存里是空的、而且玩家开了
     * 「跨重启记住」时，才回落到配置文件里那一份。空串表示「没有可恢复的东西」。</p>
     */
    public static String getSavedQuery()
    {
        if (query.isEmpty() == false)
        {
            return query;
        }

        if (PersonalConfig.InventorySearchMemory.PERSIST_ACROSS_RESTART.getBooleanValue())
        {
            String stored = PersonalConfig.InventorySearchMemory.STORED_QUERY.getStringValue();

            return stored == null ? "" : stored;
        }

        return "";
    }

    /**
     * 记下搜索词。开了「跨重启记住」时顺手把隐藏配置项写成同样的值并标脏。
     *
     * <p><b>空串也照记</b>：玩家主动清空搜索框就是「不想再恢复了」的意思，
     * 如果这里把空串当成「没变化」跳过，重新打开界面时旧词又会冒出来。</p>
     */
    public static void remember(String text)
    {
        String value = text == null ? "" : text;
        query = value;

        if (PersonalConfig.InventorySearchMemory.PERSIST_ACROSS_RESTART.getBooleanValue() == false)
        {
            return;
        }

        if (value.equals(PersonalConfig.InventorySearchMemory.STORED_QUERY.getStringValue()))
        {
            return;
        }

        PersonalConfig.InventorySearchMemory.STORED_QUERY.setStringValue(value);
        dirty = true;
    }

    /**
     * 立即落盘：通知 malilib 的配置管理器「xtweak 的配置脏了」，
     * 它会转调 {@code XTweakConfigHandler#save()} —— 那个方法是<b>递归</b>写出的，
     * 会连本功能的隐藏子设置 {@code inventorySearchMemoryStoredQuery} 一起写进
     * {@code config/xtweak.json}（沿用 {@code ModListScrollMemoryFeature.flush()} 的写法）。
     *
     * <p>只在真的变了值时才会被 {@link #onScreenRemoved} 调到，也就是
     * <b>每次关创造物品栏最多写一次盘</b>；没开「跨重启记住」时 {@link #dirty} 恒为 false，
     * 一次盘都不写。</p>
     */
    public static void flush()
    {
        if (dirty == false)
        {
            return;
        }

        dirty = false;

        try
        {
            ConfigManager.getInstance().onConfigsChanged(Reference.MOD_ID);
        }
        catch (Exception e)
        {
            XtweakLog.error("创造栏搜索记忆", "写入配置", "把搜索词写进配置文件失败（仅影响跨重启记忆，游戏继续运行）", e);
        }
    }
}
