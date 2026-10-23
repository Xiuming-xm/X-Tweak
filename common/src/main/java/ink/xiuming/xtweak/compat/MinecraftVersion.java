package ink.xiuming.xtweak.compat;

import net.fabricmc.loader.api.FabricLoader;

/**
 * <b>当前 Minecraft 版本</b>的解析与比较（多版本移植的基础设施）。
 *
 * <h2>为什么要自己解析</h2>
 *
 * <p>2026 起 Mojang 改成日期式版本号（26.1 / 26.1.2 / 26.2 …），和旧的
 * {@code 1.21.11} 不是同一套格式，字符串比较会出错（{@code "26.1"} < {@code "1.21.11"}
 * 在字典序上成立，但语义上完全相反）。所以这里统一解析成
 * {@code major.minor.patch} 三元组再比较。</p>
 *
 * <p>解析失败时退回 {@code 0.0.0} 并标记 {@code unknown}，所有版本判断都会走
 * "未验证 ⇒ 不支持"的安全分支。</p>
 */
public final class MinecraftVersion
{
    private static MinecraftVersion current;

    private final int major;
    private final int minor;
    private final int patch;
    private final String raw;
    private final boolean unknown;

    private MinecraftVersion(int major, int minor, int patch, String raw, boolean unknown)
    {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.raw = raw;
        this.unknown = unknown;
    }

    /** 当前运行的游戏版本（懒加载，第一次调用时才读 FabricLoader）。 */
    public static synchronized MinecraftVersion current()
    {
        if (current != null)
        {
            return current;
        }

        String raw = "unknown";

        try
        {
            raw = FabricLoader.getInstance().getModContainer("minecraft")
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("unknown");
        }
        catch (Throwable ignored)
        {
            // 取不到就当未知版本，走安全分支。
        }

        current = parse(raw);

        return current;
    }

    /** 解析 {@code 1.21.11} / {@code 26.1.2} 这类版本串。 */
    public static MinecraftVersion parse(String text)
    {
        if (text == null || text.isEmpty())
        {
            return new MinecraftVersion(0, 0, 0, "unknown", true);
        }

        // 只取开头连续的数字与点，忽略 -rc1 / +build 之类的后缀。
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?")
                .matcher(text.trim());

        if (matcher.find() == false)
        {
            return new MinecraftVersion(0, 0, 0, text, true);
        }

        try
        {
            int major = Integer.parseInt(matcher.group(1));
            int minor = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
            int patch = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));

            return new MinecraftVersion(major, minor, patch, text, false);
        }
        catch (NumberFormatException ignored)
        {
            return new MinecraftVersion(0, 0, 0, text, true);
        }
    }

    public int major() { return this.major; }
    public int minor() { return this.minor; }
    public int patch() { return this.patch; }
    public String raw() { return this.raw; }
    public boolean isUnknown() { return this.unknown; }

    /** {@code this >= other}（其它版本用同格式字符串表示）。 */
    public boolean isAtLeast(String other)
    {
        return this.compareTo(parse(other)) >= 0;
    }

    /** {@code this < other}。 */
    public boolean isBefore(String other)
    {
        return this.compareTo(parse(other)) < 0;
    }

    /** 是否落在 {@code [min, maxExclusive)} 区间内。 */
    public boolean isBetween(String minInclusive, String maxExclusive)
    {
        return isAtLeast(minInclusive) && isBefore(maxExclusive);
    }

    /** 是否属于 1.21.x 这一代（旧混淆体系 + 旧版本号格式）。 */
    public boolean isLegacy1_21()
    {
        return this.unknown == false && this.major == 1 && this.minor == 21;
    }

    private int compareTo(MinecraftVersion other)
    {
        int result = Integer.compare(this.major, other.major);

        if (result != 0)
        {
            return result;
        }

        result = Integer.compare(this.minor, other.minor);

        if (result != 0)
        {
            return result;
        }

        return Integer.compare(this.patch, other.patch);
    }

    @Override
    public String toString()
    {
        return this.raw + " (" + this.major + "." + this.minor + "." + this.patch + ")";
    }
}