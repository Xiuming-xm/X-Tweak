package ink.xiuming.xtweak.feature.seedmap;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class SeedMapPalette
{
    public static final int UNKNOWN = 0xFF808080;

    private static final String[] KEYS = new String[256];

    private static final int[] COLORS = new int[256];

    private static Map<String, Integer> keyIndex;

    static
    {
        put(0, "ocean", 0x2E5FA3);
        put(1, "plains", 0x8DB360);
        put(2, "desert", 0xD8C67A);
        put(3, "windswept_hills", 0x8A8A8A);
        put(4, "forest", 0x4E8B3A);
        put(5, "taiga", 0x5C7A5C);
        put(6, "swamp", 0x4A5D32);
        put(7, "river", 0x3B7BC8);
        put(8, "nether_wastes", 0x8B2A2A);
        put(9, "the_end", 0xDDE6B0);
        put(10, "frozen_ocean", 0x7FA8D8);
        put(11, "frozen_river", 0x88B4DD);
        put(12, "snowy_plains", 0xE8EEF0);
        put(13, "snowy_mountains", 0xCFD8DC);
        put(14, "mushroom_fields", 0x9C8FB5);
        put(15, "mushroom_field_shore", 0xA79BC0);
        put(16, "beach", 0xE4DDB0);
        put(17, "desert_hills", 0xD2BF72);
        put(18, "wooded_hills", 0x457A33);
        put(19, "taiga_hills", 0x527052);
        put(20, "mountain_edge", 0x7D7D7D);
        put(21, "jungle", 0x2E7D32);
        put(22, "jungle_hills", 0x2A7230);
        put(23, "sparse_jungle", 0x3D8A42);
        put(24, "deep_ocean", 0x1F4780);
        put(25, "stony_shore", 0x9E9E9E);
        put(26, "snowy_beach", 0xE0E6E8);
        put(27, "birch_forest", 0x86A85B);
        put(28, "birch_forest_hills", 0x7E9F53);
        put(29, "dark_forest", 0x2F5A2A);
        put(30, "snowy_taiga", 0xAFC0BE);
        put(31, "snowy_taiga_hills", 0xA5B6B4);
        put(32, "old_growth_pine_taiga", 0x4F6B45);
        put(33, "old_growth_pine_taiga_hills", 0x48613F);
        put(34, "windswept_forest", 0x6B7B5A);
        put(35, "savanna", 0xB8A84A);
        put(36, "savanna_plateau", 0xC0B055);
        put(37, "badlands", 0xC4672E);
        put(38, "wooded_badlands", 0xB0602C);
        put(39, "badlands_plateau", 0xC9702F);
        put(40, "small_end_islands", 0xD9DCA8);
        put(41, "end_midlands", 0xD5D8A0);
        put(42, "end_highlands", 0xD0D398);
        put(43, "end_barrens", 0xC9CC92);
        put(44, "warm_ocean", 0x2A9DB5);
        put(45, "lukewarm_ocean", 0x2E86B5);
        put(46, "cold_ocean", 0x2C5F9E);
        put(47, "deep_warm_ocean", 0x1F7F96);
        put(48, "deep_lukewarm_ocean", 0x236C99);
        put(49, "deep_cold_ocean", 0x1E4A80);
        put(50, "deep_frozen_ocean", 0x27507F);
        put(51, "seasonal_forest", 0x6FA050);
        put(52, "rainforest", 0x2A8C3E);
        put(53, "shrubland", 0x9AA85E);

        put(127, "the_void", 0x101010);

        put(129, "sunflower_plains", 0xC9C94A);
        put(130, "desert_lakes", 0xD8C67A);
        put(131, "windswept_gravelly_hills", 0x8C8578);
        put(132, "flower_forest", 0x7FB35A);
        put(133, "taiga_mountains", 0x567056);
        put(134, "swamp_hills", 0x435428);
        put(140, "ice_spikes", 0xEDF4F7);
        put(149, "modified_jungle", 0x2E7D32);
        put(150, "modified_jungle_edge", 0x3D8A42);
        put(151, "old_growth_birch_forest", 0x8AAC5E);
        put(152, "tall_birch_hills", 0x82A356);
        put(155, "dark_forest_hills", 0x2A5226);
        put(156, "snowy_taiga_mountains", 0xA6B7B5);
        put(157, "old_growth_spruce_taiga", 0x4A6440);
        put(158, "old_growth_spruce_taiga_hills", 0x445C3B);
        put(159, "modified_gravelly_mountains", 0x8C8578);
        put(160, "windswept_savanna", 0xBFAF4F);
        put(161, "shattered_savanna_plateau", 0xC6B65C);
        put(162, "eroded_badlands", 0xD0762F);
        put(163, "modified_wooded_badlands_plateau", 0xB0602C);
        put(164, "modified_badlands_plateau", 0xC9702F);
        put(168, "bamboo_jungle", 0x3E8B2E);
        put(169, "bamboo_jungle_hills", 0x387F29);

        put(170, "soul_sand_valley", 0x4A3A38);
        put(171, "crimson_forest", 0x7A1F33);
        put(172, "warped_forest", 0x1F6B62);
        put(173, "basalt_deltas", 0x5A5A5E);
        put(174, "dripstone_caves", 0x8A6A52);
        put(175, "lush_caves", 0x3E7A3A);
        put(177, "meadow", 0x8FBF6A);
        put(178, "grove", 0xB9C9C0);
        put(179, "snowy_slopes", 0xE2EAEC);
        put(180, "jagged_peaks", 0xC9D2D6);
        put(181, "frozen_peaks", 0xDCE4E8);
        put(182, "stony_peaks", 0x9A9A96);
        put(183, "deep_dark", 0x1B2B33);
        put(184, "mangrove_swamp", 0x4F6B3A);
        put(185, "cherry_grove", 0xE8B7C8);
        put(186, "pale_garden", 0x9AA39A);
        put(187, "sulfur_caves", 0xB8A83A);
        put(188, "dappled_forest", 0x6E8F4A);
    }

    private SeedMapPalette()
    {
    }

    private static void put(int id, String key, int rgb)
    {
        KEYS[id] = key;
        COLORS[id] = 0xFF000000 | rgb;
    }

    public static int colorOf(int id)
    {
        if (id < 0 || id >= COLORS.length || COLORS[id] == 0)
        {
            return UNKNOWN;
        }

        return COLORS[id];
    }

    public static String keyOf(int id)
    {
        if (id < 0 || id >= KEYS.length)
        {
            return null;
        }

        String key = KEYS[id];

        return key == null ? null : "minecraft:" + key;
    }

    public static String shortNameOf(int id)
    {
        return (id < 0 || id >= KEYS.length) ? null : KEYS[id];
    }

    public static int count()
    {
        return KEYS.length;
    }

    public static String nameOf(int id)
    {
        String key = shortNameOf(id);

        if (key == null)
        {
            return String.valueOf(id);
        }

        String vanilla = "biome.minecraft." + key;
        String name = net.minecraft.network.chat.Component.translatable(vanilla).getString();

        if (name.equals(vanilla) == false)
        {
            return name;
        }

        String own = "xtweak.seedmap.biome." + key;
        String ownName = net.minecraft.network.chat.Component.translatable(own).getString();

        if (ownName.equals(own) == false)
        {
            return ownName;
        }

        return prettify(key);
    }

    public static net.minecraft.world.item.Item iconOf(int id)
    {
        String key = shortNameOf(id);

        if (key == null)
        {
            return net.minecraft.world.item.Items.BARRIER;
        }

        return switch (key)
        {
            case "ocean", "deep_ocean", "warm_ocean", "lukewarm_ocean", "cold_ocean",
                    "deep_warm_ocean", "deep_lukewarm_ocean", "deep_cold_ocean", "river" ->
                    net.minecraft.world.item.Items.WATER_BUCKET;
            case "frozen_ocean", "deep_frozen_ocean", "frozen_river" ->
                    net.minecraft.world.item.Items.ICE;

            case "beach" -> net.minecraft.world.item.Items.SAND;
            case "snowy_beach" -> net.minecraft.world.item.Items.SNOW_BLOCK;
            case "stony_shore" -> net.minecraft.world.item.Items.GRAVEL;

            case "plains" -> net.minecraft.world.item.Items.GRASS_BLOCK;
            case "sunflower_plains" -> net.minecraft.world.item.Items.SUNFLOWER;
            case "meadow" -> net.minecraft.world.item.Items.DANDELION;
            case "flower_forest" -> net.minecraft.world.item.Items.POPPY;

            case "snowy_plains", "snowy_mountains", "snowy_taiga", "snowy_taiga_hills",
                    "snowy_taiga_mountains", "grove" -> net.minecraft.world.item.Items.SNOW_BLOCK;
            case "ice_spikes", "jagged_peaks", "frozen_peaks", "snowy_slopes" ->
                    net.minecraft.world.item.Items.PACKED_ICE;

            case "desert", "desert_hills", "desert_lakes" -> net.minecraft.world.item.Items.SAND;
            case "badlands", "wooded_badlands", "badlands_plateau", "eroded_badlands",
                    "modified_wooded_badlands_plateau", "modified_badlands_plateau" ->
                    net.minecraft.world.item.Items.RED_SAND;

            case "forest", "wooded_hills", "seasonal_forest", "shrubland", "dappled_forest" ->
                    net.minecraft.world.item.Items.OAK_LOG;
            case "birch_forest", "birch_forest_hills", "old_growth_birch_forest", "tall_birch_hills" ->
                    net.minecraft.world.item.Items.BIRCH_LOG;
            case "dark_forest", "dark_forest_hills" -> net.minecraft.world.item.Items.DARK_OAK_LOG;
            case "pale_garden" -> net.minecraft.world.item.Items.PALE_OAK_LOG;
            case "cherry_grove" -> net.minecraft.world.item.Items.CHERRY_LOG;

            case "jungle", "jungle_hills", "modified_jungle" -> net.minecraft.world.item.Items.JUNGLE_LOG;
            case "sparse_jungle", "jungle_edge", "modified_jungle_edge", "rainforest" ->
                    net.minecraft.world.item.Items.VINE;
            case "bamboo_jungle", "bamboo_jungle_hills" -> net.minecraft.world.item.Items.BAMBOO;

            case "taiga", "taiga_hills", "taiga_mountains", "old_growth_pine_taiga",
                    "old_growth_pine_taiga_hills", "old_growth_spruce_taiga",
                    "old_growth_spruce_taiga_hills" -> net.minecraft.world.item.Items.SPRUCE_LOG;
            case "windswept_hills", "windswept_forest", "mountain_edge", "windswept_gravelly_hills",
                    "modified_gravelly_mountains", "stony_peaks" -> net.minecraft.world.item.Items.STONE;

            case "savanna", "savanna_plateau", "windswept_savanna", "shattered_savanna_plateau" ->
                    net.minecraft.world.item.Items.ACACIA_LOG;

            case "swamp", "swamp_hills" -> net.minecraft.world.item.Items.LILY_PAD;
            case "mangrove_swamp" -> net.minecraft.world.item.Items.MANGROVE_PROPAGULE;

            case "mushroom_fields", "mushroom_field_shore" ->
                    net.minecraft.world.item.Items.RED_MUSHROOM_BLOCK;
            case "dripstone_caves" -> net.minecraft.world.item.Items.POINTED_DRIPSTONE;
            case "lush_caves" -> net.minecraft.world.item.Items.MOSS_BLOCK;
            case "deep_dark" -> net.minecraft.world.item.Items.SCULK;
            case "sulfur_caves" -> net.minecraft.world.item.Items.GLOWSTONE;
            case "the_void" -> net.minecraft.world.item.Items.BARRIER;

            case "nether_wastes" -> net.minecraft.world.item.Items.NETHERRACK;
            case "soul_sand_valley" -> net.minecraft.world.item.Items.SOUL_SAND;
            case "crimson_forest" -> net.minecraft.world.item.Items.CRIMSON_NYLIUM;
            case "warped_forest" -> net.minecraft.world.item.Items.WARPED_NYLIUM;
            case "basalt_deltas" -> net.minecraft.world.item.Items.BASALT;

            case "the_end", "small_end_islands", "end_midlands", "end_highlands", "end_barrens" ->
                    net.minecraft.world.item.Items.END_STONE;

            default -> net.minecraft.world.item.Items.GRASS_BLOCK;
        };
    }

    private static String prettify(String key)
    {
        StringBuilder builder = new StringBuilder();

        for (String part : key.split("_"))
        {
            if (part.isEmpty())
            {
                continue;
            }

            if (builder.length() > 0)
            {
                builder.append(' ');
            }

            builder.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }

        return builder.toString();
    }

    public static int idOf(String text)
    {
        if (text == null)
        {
            return -1;
        }

        String value = text.trim().toLowerCase(Locale.ROOT);

        if (value.isEmpty())
        {
            return -1;
        }

        try
        {
            return Integer.parseInt(value);
        }
        catch (NumberFormatException ignored)
        {
        }

        if (value.startsWith("minecraft:"))
        {
            value = value.substring("minecraft:".length());
        }

        Integer id = index().get(value);

        return id == null ? -1 : id.intValue();
    }

    public static int idOfLoose(String text)
    {
        if (text == null)
        {
            return -1;
        }

        String value = text.trim();

        if (value.isEmpty())
        {
            return -1;
        }

        int direct = idOf(value);

        if (direct >= 0)
        {
            return direct;
        }

        String underscored = value.toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        int viaKey = idOf(underscored);

        if (viaKey >= 0)
        {
            return viaKey;
        }

        String squashed = squash(value);

        for (int id = 0; id < KEYS.length; id++)
        {
            if (KEYS[id] == null)
            {
                continue;
            }

            String name = nameOf(id);

            if (name.equalsIgnoreCase(value) || squash(name).equalsIgnoreCase(squashed))
            {
                return id;
            }
        }

        return -1;
    }

    private static String squash(String text)
    {
        StringBuilder builder = new StringBuilder(text.length());

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (Character.isWhitespace(c) || c == '_' || c == '-')
            {
                continue;
            }

            builder.append(Character.toLowerCase(c));
        }

        return builder.toString();
    }

    private static Map<String, Integer> index()
    {
        Map<String, Integer> map = keyIndex;

        if (map == null)
        {
            map = new HashMap<>();

            for (int id = 0; id < KEYS.length; id++)
            {
                if (KEYS[id] != null)
                {
                    map.put(KEYS[id], Integer.valueOf(id));
                }
            }

            keyIndex = map;
        }

        return map;
    }
}
