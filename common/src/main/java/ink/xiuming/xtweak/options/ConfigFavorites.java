package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.gui.IFavoritesScreen;
import net.minecraft.client.Minecraft;

/**
 * 配置项收藏夹 —— <b>作用域是「所有 malilib 配置页面」</b>（X-Tweak 自己的页面，
 * 以及malilib 模组 / 其它基于 malilib 的模组 等任何基于 malilib 的模组页面）。
 *
 * <h2>为什么改成按 modId 分桶</h2>
 * <p>上一版只在我们自己的 {@code XTweakWidget*} 子类里做，收藏表里只有配置名
 * （{@code getName()}），而不同模组的配置名会撞（{@code enabled} / {@code color} …）。
 * 现在按同类逻辑的 {@code 收藏数据结构}：内存里是
 * {@code Map<modId, Set<configName>>}，modId 取自
 * {@link fi.dy..malilib.gui.GuiConfigsBase#getModId()}；
 * 持久化仍然只有<b>一份</b> {@link PersonalConfig.ConfigFavorites#FAVORITE_IDS}
 * （{@code ConfigStringList}，随 {@code xtweak.json} 读写），
 * 每个条目编码成 <code>modId=configName</code>。</p>
 *
 * <p>老数据（上一版写进去的裸配置名，例如 {@code "breakFree"}）在读取时按
 * 「属于 X-Tweak 自己」解释（{@code xtweak=breakFree}），<b>不需要用户手动迁移</b>；
 * 下一次星标点击会把整表按新格式重写。</p>
 *
 * <h2>星标 / 置顶 / 过滤的落点</h2>
 * <p>真正的界面作用点不在本类，而在三个 malilib mixin 里（目标在 malilib ⇒
 * {@code remap = false}）：</p>
 * <ul>
 *   <li>{@code ConfigFavoritesOptionMixin} → {@code WidgetConfigOption.addConfigOption}
 *       HEAD：给<b>顶层</b>配置行加 ★（子设置行永远不加）；</li>
 *   <li>{@code ConfigFavoritesListMixin} → {@code WidgetListConfigOptions.reCreateListEntryWidgets}
 *       HEAD：调用 {@link FavoritesOrdering} 把「父项 + 子设置」整块置顶 / 只看收藏过滤；</li>
 *   <li>{@code ConfigFavoritesScreenMixin} → {@code GuiConfigsBase.initGui} TAIL：
 *       给其它模组的配置页右上角加「只看收藏 / 显示全部」按钮，
 *       并把当前列表的桥接方法（{@link IFavoritesScreen}）暴露给上面两个 mixin。</li>
 * </ul>
 *
 * <p>总开关是 {@link XTweakConfigs.Features#CONFIG_FAVORITES}（{@code configFavorites}，
 * 默认 true）。关闭时上述三个 mixin 都在第一行直接 return ——
 * 不画 ★、不过滤、不置顶、不加过滤按钮，其它模组的页面行为与本模组安装前相同。</p>
 */
public final class ConfigFavorites
{
    /** ★ 按钮的 tooltip：当前未收藏（点击 = 收藏）。 */
    public static final String TOOLTIP_ADD = "xtweak.gui.button.favorite.set";

    /** ★ 按钮的 tooltip：当前已收藏（点击 = 取消收藏）。 */
    public static final String TOOLTIP_REMOVE = "xtweak.gui.button.favorite.cancel";

    /** 「只看收藏」过滤按钮的两种文案。 */
    public static final String FILTER_ONLY = "xtweak.gui.button.favoritesFilter.only";
    public static final String FILTER_ALL = "xtweak.gui.button.favoritesFilter.all";

    /** 收藏夹版本号：每次星标 / 过滤状态变化 +1（驱动「打开着的配置界面」重建）。 */
    private static volatile long revision;

    /** 上一次因为收藏变化而重建界面时的版本号（避免每次配置变化都重建）。 */
    private static long refreshedRevision = -1L;

    static
    {
        // 收藏状态变了要重建「当前打开着的任一 malilib 配置界面」（其它模组的页面也认）
        ConfigLiveUpdate.addListener(ConfigFavorites::refreshOpenScreenIfFavoritesChanged);
    }

    private ConfigFavorites()
    {
    }

    /** 收藏夹总开关是否打开。 */
    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.CONFIG_FAVORITES.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            // 配置还没初始化完时按「关」处理，宁可少一个按钮也不要让界面炸掉
            return false;
        }
    }

    /** 「只看收藏」是否生效（总开关关掉时恒为 false）。 */
    public static boolean isOnlyFavorites()
    {
        return isEnabled() && PersonalConfig.ConfigFavorites.ONLY_FAVORITES.getBooleanValue();
    }

    /** 设置「只看收藏」；总开关关掉时强制写 false，避免留下一个看不见的过滤状态。 */
    public static void setOnlyFavorites(boolean onlyFavorites)
    {
        PersonalConfig.ConfigFavorites.ONLY_FAVORITES.setBooleanValue(onlyFavorites && isEnabled());

        // 过滤状态会改变列表的行集合，显式广播一次（不依赖值回调是否成功挂上）
        revision++;
        ConfigLiveUpdate.markChanged();
        save();
    }

    /** 该配置项在指定 modId 的页面里是否已收藏。 */
    public static boolean isFavorite(String modId, IConfigBase config)
    {
        return config != null && isFavorite(modId, config.getName());
    }

    /** 按 {@code modId + 配置名} 判断是否已收藏。 */
    public static boolean isFavorite(String modId, String configName)
    {
        if (modId == null || configName == null || configName.isEmpty())
        {
            return false;
        }

        for (String[] entry : readEntries())
        {
            if (modId.equals(entry[0]) && configName.equals(entry[1]))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * 切换一个配置项的收藏状态，并立即写盘。
     *
     * <p>只有<b>顶层</b>配置项才应该调用本方法（★ 只加在顶层行上）。
     * 取消收藏一个分组时，会顺手把老数据里可能残留的「子设置单条收藏」一起清掉，
     * 保证「父项整块取消」不会留下孤儿条目。</p>
     *
     * @return 切换后的状态：true = 现在已收藏
     */
    public static boolean toggle(String modId, IConfigBase config)
    {
        if (modId == null || config == null)
        {
            return false;
        }

        String configName = config.getName();
        TreeSet<String> ids = readEncodedIds();
        String key = FavoritesCodec.encode(modId, configName);

        boolean favorite;

        if (ids.remove(key))
        {
            favorite = false;

            if (config instanceof IConfigWithSettings group)
            {
                removeDescendants(ids, modId, group);
            }
        }
        else
        {
            ids.add(key);
            favorite = true;
        }

        write(ids);

        // 收藏项会换位置 / 被过滤掉，显式广播一次（ConfigLiveUpdate 的兜底轮询跳过字符串列表，
        // 不能只依赖 setStrings 触发的值回调）
        revision++;
        ConfigLiveUpdate.markChanged();
        save();

        return favorite;
    }

    /** 指定 modId 已收藏的配置名（只读副本，按字符串排序）。 */
    public static List<String> getFavoriteIds(String modId)
    {
        TreeSet<String> names = new TreeSet<>();

        if (modId != null)
        {
            for (String[] entry : readEntries())
            {
                if (modId.equals(entry[0]))
                {
                    names.add(entry[1]);
                }
            }
        }

        return new ArrayList<>(names);
    }

    /** 全部 modId → 收藏名集合（只读快照，给日志 / 调试用）。 */
    public static Map<String, Set<String>> getFavoritesByModId()
    {
        Map<String, Set<String>> map = new LinkedHashMap<>();

        for (String[] entry : readEntries())
        {
            map.computeIfAbsent(entry[0], key -> new TreeSet<>()).add(entry[1]);
        }

        return map;
    }

    // ==================================================================
    // 持久化编解码
    // ==================================================================

    /**
     * 把 {@code ConfigStringList} 里的原始条目解析成 {@code [modId, configName]}。
     *
     * <p>没有 '=' 的老条目按本模组（{@link Reference#MOD_ID}）解释；
     * 空串 / null 直接跳过。编解码本身在 {@link FavoritesCodec} 里（纯字符串逻辑，可独立测试）。</p>
     */
    private static List<String[]> readEntries()
    {
        return FavoritesCodec.decode(PersonalConfig.ConfigFavorites.FAVORITE_IDS.getStrings(), Reference.MOD_ID);
    }

    /** 读出「规范化后」的编码表（老条目在这里统一改写成 {@code xtweak=name}）。 */
    private static TreeSet<String> readEncodedIds()
    {
        return FavoritesCodec.normalize(PersonalConfig.ConfigFavorites.FAVORITE_IDS.getStrings(), Reference.MOD_ID);
    }

    private static void write(TreeSet<String> ids)
    {
        PersonalConfig.ConfigFavorites.FAVORITE_IDS.setStrings(new ArrayList<>(ids));
    }

    private static void removeDescendants(TreeSet<String> ids, String modId, IConfigWithSettings group)
    {
        for (IConfigBase child : group.getSubSettings())
        {
            if (child == null)
            {
                continue;
            }

            ids.remove(FavoritesCodec.encode(modId, child.getName()));

            if (child instanceof IConfigWithSettings nested)
            {
                removeDescendants(ids, modId, nested);
            }
        }
    }

    /** 立即落盘（星标点击 / 过滤切换都要求立刻保存）。 */
    private static void save()
    {
        try
        {
            XTweakConfigHandler.saveNow();
        }
        catch (Throwable throwable)
        {
            // 写盘失败只影响「下次启动还记不记得」，不能让界面点击崩掉
            XtweakLog.warn("配置项收藏夹", "写入配置", "把收藏夹写进配置文件失败：{}", throwable.toString());
        }
    }

    // ==================================================================
    // 界面重建（客户端 tick 上派发，绝不能在建列表的过程中重建）
    // ==================================================================

    private static void refreshOpenScreenIfFavoritesChanged()
    {
        if (revision == refreshedRevision)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.screen instanceof IFavoritesScreen screen)
        {
            refreshedRevision = revision;
            screen.xtweak$refreshFavoritesList();
        }
    }
}
