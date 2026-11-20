package ink.xiuming.xtweak.compat;

import net.fabricmc.loader.api.FabricLoader;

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
        }

        current = parse(raw);

        return current;
    }

    public static MinecraftVersion parse(String text)
    {
        if (text == null || text.isEmpty())
        {
            return new MinecraftVersion(0, 0, 0, "unknown", true);
        }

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

    public boolean isAtLeast(String other)
    {
        return this.compareTo(parse(other)) >= 0;
    }

    public boolean isBefore(String other)
    {
        return this.compareTo(parse(other)) < 0;
    }

    public boolean isBetween(String minInclusive, String maxExclusive)
    {
        return isAtLeast(minInclusive) && isBefore(maxExclusive);
    }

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