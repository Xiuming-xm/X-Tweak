package ink.xiuming.xtweak.feature.armortrim;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

import ink.xiuming.xtweak.feature.XtweakLog;

public final class TrimDataReloadManager
{
    public static final List<TrimMaterialData> TRIM_MATERIALS = new ArrayList<>();
    public static final List<Identifier> TRIM_PATTERNS = new ArrayList<>();
    public static final List<TrimmableItemData> TRIMMABLE_ITEMS = new ArrayList<>();

    private static final FileToIdConverter MATERIALS_LISTER = ArmorTrimItemFix.createLister("materials");
    private static final FileToIdConverter ITEMS_LISTER = ArmorTrimItemFix.createLister("trimmables");

    private TrimDataReloadManager()
    {
    }

    public static void loadAll(ResourceManager manager)
    {
        loadMaterials(manager);
        loadPatterns(manager);
        loadItems(manager);
    }

    public static void loadMaterials(ResourceManager manager)
    {
        Map<Identifier, TrimMaterialData> resources = new HashMap<>();
        SimpleJsonResourceReloadListener.scanDirectory(manager, MATERIALS_LISTER, JsonOps.INSTANCE,
                TrimMaterialData.CODEC, resources);

        TRIM_MATERIALS.clear();
        TRIM_MATERIALS.addAll(resources.values());
    }

    public static void loadPatterns(ResourceManager manager)
    {
        List<Identifier> patterns = new ArrayList<>();
        Identifier jsonId = ArmorTrimItemFix.id(ArmorTrimItemFix.NAMESPACE + "/patterns.json");

        for (Resource resource : manager.getResourceStack(jsonId))
        {
            try (Reader reader = resource.openAsReader())
            {
                JsonElement element = JsonParser.parseReader(reader);
                TrimPatternData data = TrimPatternData.CODEC
                        .parse(new Dynamic<>(JsonOps.INSTANCE, element))
                        .getOrThrow();

                if (data.replace())
                {
                    patterns.clear();
                }

                for (Identifier pattern : data.values())
                {
                    if (patterns.contains(pattern) == false)
                    {
                        patterns.add(pattern);
                    }
                }
            }
            catch (Exception e)
            {
                XtweakLog.warn(ArmorTrimItemFix.logTag(), "读取图案清单",
                        "读取 {} 失败（来自 {}）：{}", jsonId, resource.sourcePackId(), e.toString());
            }
        }

        TRIM_PATTERNS.clear();
        TRIM_PATTERNS.addAll(patterns);
    }

    public static void loadItems(ResourceManager manager)
    {
        Map<Identifier, TrimmableItemData> resources = new HashMap<>();
        SimpleJsonResourceReloadListener.scanDirectory(manager, ITEMS_LISTER, JsonOps.INSTANCE,
                TrimmableItemData.CODEC, resources);

        TRIMMABLE_ITEMS.clear();
        TRIMMABLE_ITEMS.addAll(resources.values());
    }
}
