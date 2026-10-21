package ink.xiuming.xtweak.options;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * 收藏夹持久化条目的编解码（<b>纯字符串逻辑</b>，不依赖 malilib / Minecraft）。
 *
 * <p>存储仍然只有一份：{@code PersonalConfig.ConfigFavorites.FAVORITE_IDS}
 * （{@code ConfigStringList}，随 {@code xtweak.json} 读写）。
 * 每条目编码成 <code>modId=configName</code>，例如：</p>
 *
 * <pre>
 * "othermod=fastPlacement", "xtweak=configFavorites", "minihud=infoLines"
 * </pre>
 *
 * <p><b>老数据兼容</b>：上一版只存裸配置名（例如 {@code "breakFree"}），
 * 没有 modId 前缀。{@link #decode} 把这种条目按 {@code legacyModId}
 * （调用方传 {@link ink.xiuming.xtweak.Reference#MOD_ID}）解释，
 * 因此用户不需要手动迁移；下一次星标点击会用 {@link #normalize}
 * 把整表改写成新格式。</p>
 *
 * <p>配置名是 Java 标识符、modId 是 {@code [a-z0-9_-]}，都不会含 {@code '='}，
 * 所以「第一个 '=' 作为分隔符」是安全的。</p>
 *
 * <p>本类刻意做成静态纯函数，方便用普通 Java 程序直接验证
 * （见 {@code _dsh_fav2/verify/FavoritesCodecCheck.java}）。</p>
 */
public final class FavoritesCodec
{
    /** 条目编码分隔符：{@code modId=configName}。 */
    public static final char SEPARATOR = '=';

    private FavoritesCodec()
    {
    }

    /** 编码一条收藏。 */
    public static String encode(String modId, String configName)
    {
        return modId + SEPARATOR + configName;
    }

    /**
     * 把 {@code ConfigStringList} 的原始条目解析成 {@code [modId, configName]}。
     *
     * <p>没有 '=' 的老条目按 {@code legacyModId} 解释；空串 / null / 空 modId /
     * 空配置名一律跳过。</p>
     */
    public static List<String[]> decode(Iterable<String> raw, String legacyModId)
    {
        List<String[]> entries = new ArrayList<>();

        if (raw == null)
        {
            return entries;
        }

        for (String entry : raw)
        {
            if (entry == null)
            {
                continue;
            }

            String value = entry.trim();

            if (value.isEmpty())
            {
                continue;
            }

            int index = value.indexOf(SEPARATOR);
            String modId = index < 0 ? legacyModId : value.substring(0, index);
            String configName = index < 0 ? value : value.substring(index + 1);

            if (modId == null || modId.isEmpty() || configName.isEmpty())
            {
                continue;
            }

            entries.add(new String[] { modId, configName });
        }

        return entries;
    }

    /**
     * 读出来 → 规范化（老条目补上 {@code legacyModId}）→ 去重 → 按字符串排序。
     *
     * <p>这就是写盘前的形状：{@code TreeSet} 保证「同样的收藏集合永远写出同样的顺序」，
     * 不会因为点击顺序不同而让 {@code xtweak.json} 反复变动。</p>
     */
    public static TreeSet<String> normalize(Iterable<String> raw, String legacyModId)
    {
        TreeSet<String> ids = new TreeSet<>();

        for (String[] entry : decode(raw, legacyModId))
        {
            ids.add(encode(entry[0], entry[1]));
        }

        return ids;
    }
}
