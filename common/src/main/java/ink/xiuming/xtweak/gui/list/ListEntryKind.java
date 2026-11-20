package ink.xiuming.xtweak.gui.list;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;


public enum ListEntryKind
{
    BLOCK,
    ITEM,
    BLOCK_OR_TAG,
    ENTITY,
    PARTICLE,
    BIOME,
    STRUCTURE;

    public boolean isCatalog()
    {
        return this == BIOME || this == STRUCTURE;
    }

    private List<String> idCache;

    public String normalize(String raw)
    {
        if (raw == null)
        {
            return null;
        }

        String text = raw.trim();

        if (text.isEmpty())
        {
            return null;
        }

        if (this == BIOME)
        {
            int biome = ListBiomePalette.idOf(text);

            return biome < 0 ? null : ListBiomePalette.keyOf(biome);
        }

        if (this == STRUCTURE)
        {
            ListStructureKind type = ListStructureKind.byId(stripNamespace(text));

            return type == null ? null : type.id();
        }

        if (text.startsWith("#"))
        {
            if (this != BLOCK_OR_TAG)
            {
                return null;
            }

            Identifier id = Identifier.tryParse(withNamespace(text.substring(1)));

            return id == null ? null : "#" + id;
        }

        Identifier id = Identifier.tryParse(withNamespace(text));

        if (id == null)
        {
            return null;
        }

        if (this == ITEM)
        {
            return item(id) != null ? id.toString() : null;
        }

        if (this == ENTITY)
        {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(id).isPresent() ? id.toString() : null;
        }

        if (this == PARTICLE)
        {
            return BuiltInRegistries.PARTICLE_TYPE.getOptional(id).isPresent() ? id.toString() : null;
        }

        return block(id) != null ? id.toString() : null;
    }

    public boolean isKnown(String id)
    {
        if (id == null || id.isEmpty())
        {
            return false;
        }

        if (this.isCatalog())
        {
            return this.normalize(id) != null;
        }

        if (id.startsWith("#"))
        {
            return this == BLOCK_OR_TAG && Identifier.tryParse(id.substring(1)) != null;
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed == null)
        {
            return false;
        }

        if (this == ITEM)
        {
            return item(parsed) != null;
        }

        if (this == ENTITY)
        {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).isPresent();
        }

        if (this == PARTICLE)
        {
            return BuiltInRegistries.PARTICLE_TYPE.getOptional(parsed).isPresent();
        }

        return block(parsed) != null;
    }

    public String displayName(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        if (this == BIOME)
        {
            int biome = ListBiomePalette.idOf(id);

            return biome < 0 ? id : ListBiomePalette.nameOf(biome);
        }

        if (this == STRUCTURE)
        {
            ListStructureKind type = ListStructureKind.byId(stripNamespace(id));

            return type == null ? id : type.displayName();
        }

        if (id.startsWith("#"))
        {
            return id;
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed != null)
        {
            if (this == ITEM)
            {
                Item resolved = item(parsed);

                if (resolved != null)
                {
                    return resolved.getName().getString();
                }
            }
            else if (this == ENTITY)
            {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).orElse(null);
                String key = type == null ? parsed.toLanguageKey("entity") : type.getDescriptionId();

                if (key != null && key.isEmpty() == false)
                {
                    String name = Component.translatable(key).getString();

                    if (name.equals(key) == false)
                    {
                        return name;
                    }
                }
            }
            else if (this == PARTICLE)
            {
                String key = parsed.toLanguageKey("particle");
                String name = Component.translatable(key).getString();

                if (name.equals(key) == false)
                {
                    return name;
                }
            }
            else
            {
                Block resolved = block(parsed);

                if (resolved != null)
                {
                    return resolved.getName().getString();
                }
            }
        }

        return id;
    }

    public ItemStack icon(String id)
    {
        if (id == null || id.isEmpty())
        {
            return Items.BARRIER.getDefaultInstance();
        }

        if (this == BIOME)
        {
            int biome = ListBiomePalette.idOf(id);

            return biome < 0 ? Items.BARRIER.getDefaultInstance()
                    : ListBiomePalette.iconOf(biome).getDefaultInstance();
        }

        if (this == STRUCTURE)
        {
            ListStructureKind type = ListStructureKind.byId(stripNamespace(id));

            return type == null ? Items.BARRIER.getDefaultInstance()
                    : type.icon().getDefaultInstance();
        }

        if (id.startsWith("#"))
        {
            return Items.NAME_TAG.getDefaultInstance();
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed == null)
        {
            return Items.BARRIER.getDefaultInstance();
        }

        if (this == PARTICLE)
        {
            return ItemStack.EMPTY;
        }

        if (this == ENTITY)
        {
            Identifier egg = Identifier.withDefaultNamespace(parsed.getPath() + "_spawn_egg");
            Item spawnEgg = item(egg);

            return spawnEgg == null ? Items.BARRIER.getDefaultInstance() : spawnEgg.getDefaultInstance();
        }

        if (this == ITEM)
        {
            Item resolved = item(parsed);

            if (resolved != null)
            {
                return resolved.getDefaultInstance();
            }
        }
        else
        {
            Block resolved = block(parsed);

            if (resolved != null)
            {
                Item asItem = resolved.asItem();
                return asItem == Items.AIR ? Items.BARRIER.getDefaultInstance() : asItem.getDefaultInstance();
            }
        }

        return Items.BARRIER.getDefaultInstance();
    }

    public Identifier iconTexture(String id)
    {
        if (this != PARTICLE || id == null || id.isEmpty())
        {
            return null;
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed == null)
        {
            return null;
        }

        return Identifier.withDefaultNamespace("textures/particle/" + parsed.getPath() + ".png");
    }

    public List<String> suggest(String filter, int limit)
    {
        List<String> result = new ArrayList<>();

        String needle = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);

        if (needle.isEmpty() || limit <= 0 || needle.startsWith("#"))
        {
            return result;
        }

        for (String id : allIds())
        {
            if (id.toLowerCase(Locale.ROOT).contains(needle))
            {
                result.add(id);

                if (result.size() >= limit)
                {
                    break;
                }
            }
        }

        return result;
    }


    private static String withNamespace(String text)
    {
        return text.indexOf(':') >= 0 ? text : "minecraft:" + text;
    }

    private static String stripNamespace(String text)
    {
        int colon = text.indexOf(':');

        return colon < 0 ? text : text.substring(colon + 1);
    }

    private static Block block(Identifier id)
    {
        return BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
    }

    private static Item item(Identifier id)
    {
        return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    public List<String> allIds()
    {
        if (this.idCache != null)
        {
            return this.idCache;
        }

        List<String> ids = new ArrayList<>();

        if (this == BIOME)
        {
            for (int biome = 0; biome < 256; biome++)
            {
                String key = ListBiomePalette.keyOf(biome);

                if (key != null)
                {
                    ids.add(key);
                }
            }
        }
        else if (this == STRUCTURE)
        {
            for (ListStructureKind type : ListStructureKind.values())
            {
                if (type.drawable() || type == ListStructureKind.STRONGHOLD)
                {
                    ids.add(type.id());
                }
            }
        }
        else if (this == ITEM)
        {
            for (Identifier id : BuiltInRegistries.ITEM.keySet())
            {
                ids.add(id.toString());
            }
        }
        else if (this == ENTITY)
        {
            for (Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet())
            {
                ids.add(id.toString());
            }
        }
        else if (this == PARTICLE)
        {
            for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet())
            {
                ids.add(id.toString());
            }
        }
        else
        {
            for (Identifier id : BuiltInRegistries.BLOCK.keySet())
            {
                ids.add(id.toString());
            }
        }

        ids.sort(String::compareTo);
        this.idCache = ids;

        return ids;
    }

}