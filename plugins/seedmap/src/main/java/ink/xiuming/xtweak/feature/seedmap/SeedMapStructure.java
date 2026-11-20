package ink.xiuming.xtweak.feature.seedmap;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public enum SeedMapStructure
{
    FEATURE("feature", "地形特征", 0, Items.AIR, false),

    DESERT_PYRAMID("desert_pyramid", "沙漠神殿", 0, Items.SANDSTONE, true),
    JUNGLE_TEMPLE("jungle_temple", "丛林神庙", 0, Items.MOSSY_COBBLESTONE, true),
    SWAMP_HUT("swamp_hut", "女巫小屋", 0, Items.CAULDRON, true),
    IGLOO("igloo", "雪屋", 0, Items.SNOW_BLOCK, true),
    VILLAGE("village", "村庄", 0, Items.BELL, true),
    OCEAN_RUIN("ocean_ruin", "海底废墟", 0, Items.PRISMARINE_SHARD, true),
    SHIPWRECK("shipwreck", "沉船", 0, Items.OAK_BOAT, true),
    MONUMENT("monument", "海底神殿", 0, Items.SEA_LANTERN, true, true),
    MANSION("mansion", "林地府邸", 0, Items.DARK_OAK_LOG, true, true),
    OUTPOST("outpost", "掠夺者前哨", 0, Items.CROSSBOW, true),
    RUINED_PORTAL("ruined_portal", "废弃传送门", 0, Items.OBSIDIAN, true),
    RUINED_PORTAL_NETHER("ruined_portal_nether", "下界废弃传送门", -1, Items.CRYING_OBSIDIAN, true),
    ANCIENT_CITY("ancient_city", "远古城市", 0, Items.SCULK, true, true),
    TREASURE("treasure", "埋藏的宝藏", 0, Items.CHEST, true),
    MINESHAFT("mineshaft", "废弃矿井", 0, Items.IRON_PICKAXE, true),
    DESERT_WELL("desert_well", "沙漠水井", 0, Items.SANDSTONE_SLAB, true),
    GEODE("geode", "紫水晶洞", 0, Items.AMETHYST_CLUSTER, true),
    FORTRESS("fortress", "下界要塞", -1, Items.NETHER_BRICKS, true, true),
    BASTION("bastion", "堡垒遗迹", -1, Items.GOLD_BLOCK, true, true),
    NETHER_FOSSIL("nether_fossil", "下界化石", -1, Items.BONE_BLOCK, true),
    END_CITY("end_city", "末地城", 1, Items.PURPUR_BLOCK, true, true),
    END_GATEWAY("end_gateway", "末地折跃门", 1, Items.END_STONE, true),
    END_ISLAND("end_island", "末地小岛", 1, Items.END_STONE_BRICKS, true),
    TRAIL_RUINS("trail_ruins", "古迹废墟", 0, Items.BRUSH, true),
    TRIAL_CHAMBERS("trial_chambers", "试炼密室", 0, Items.COPPER_BLOCK, true),
    ABANDONED_CAMP("abandoned_camp", "废弃营地", 0, Items.CAMPFIRE, true),

    STRONGHOLD("stronghold", "要塞", 0, Items.ENDER_EYE, false, true),

    WORLD_SPAWN("world_spawn", "世界出生点", 0, Items.RED_BED, false, true);

    private final String id;
    private final String displayName;
    private final int dimension;
    private final Item icon;
    private final boolean drawable;
    private final boolean rare;

    SeedMapStructure(String id, String displayName, int dimension, Item icon, boolean drawable)
    {
        this(id, displayName, dimension, icon, drawable, false);
    }

    SeedMapStructure(String id, String displayName, int dimension, Item icon, boolean drawable, boolean rare)
    {
        this.id = id;
        this.displayName = displayName;
        this.dimension = dimension;
        this.icon = icon;
        this.drawable = drawable;
        this.rare = rare;
    }

    public String id()
    {
        return this.id;
    }

    public String nameKey()
    {
        return "xtweak.seedmap.structure." + this.id;
    }

    public String displayName()
    {
        return fi.dy.masa.malilib.util.StringUtils.getTranslatedOrFallback(this.nameKey(), this.displayName);
    }

    public int dimension()
    {
        return this.dimension;
    }

    public Item icon()
    {
        return this.icon;
    }

    public boolean drawable()
    {
        return this.drawable;
    }

    public boolean rare()
    {
        return this.rare;
    }

    public int nativeOrdinal()
    {
        return this == WORLD_SPAWN ? -1 : this.ordinal();
    }

    public static SeedMapStructure byId(String id)
    {
        if (id == null)
        {
            return null;
        }

        String trimmed = id.trim().toLowerCase(java.util.Locale.ROOT);

        for (SeedMapStructure type : values())
        {
            if (type.id.equals(trimmed) || type.name().toLowerCase(java.util.Locale.ROOT).equals(trimmed))
            {
                return type;
            }
        }

        return null;
    }

    public static java.util.List<SeedMapStructure> forDimension(int dimension)
    {
        java.util.List<SeedMapStructure> list = new java.util.ArrayList<>();

        for (SeedMapStructure type : values())
        {
            if (type.drawable && type.dimension == dimension)
            {
                list.add(type);
            }
        }

        return list;
    }
}
