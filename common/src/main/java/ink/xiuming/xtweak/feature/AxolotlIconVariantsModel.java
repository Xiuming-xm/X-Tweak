package ink.xiuming.xtweak.feature;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;


public final class AxolotlIconVariantsModel
{
    public static final Identifier ITEM_DEFINITION = Identifier.fromNamespaceAndPath("minecraft", "items/axolotl_bucket.json");

    public static final String TARGET_NAMESPACE = "minecraft";

    private static final String BABY_PROPERTY = "xtweak:axolotl_baby";

    private static final String VARIANT_PROPERTY = "xtweak:axolotl_variant";

    private static final String VANILLA_MODEL = "minecraft:item/axolotl_bucket";

    private static final String[][] BABY_CASES = {
            {"lucy", "xtweak:item/axolotl_bucket_baby"},
            {"wild", "xtweak:item/axolotl_bucket_2_baby"},
            {"gold", "xtweak:item/axolotl_bucket_1_baby"},
            {"cyan", "xtweak:item/axolotl_bucket_3_baby"},
            {"blue", "xtweak:item/axolotl_bucket_4_baby"},
            {"lucia", "xtweak:item/axolotl_bucket_lucia_baby"},
            {"wilder", "xtweak:item/axolotl_bucket_wilder_baby"},
            {"golden", "xtweak:item/axolotl_bucket_golden_baby"},
            {"green", "xtweak:item/axolotl_bucket_green_baby"},
            {"skulk", "xtweak:item/axolotl_bucket_skulk_baby"},
            {"black", "xtweak:item/axolotl_bucket_black_baby"},
            {"red", "xtweak:item/axolotl_bucket_red_baby"},
            {"glowxolotl", "xtweak:item/axolotl_bucket_glowxolotl_baby"},
    };

    private static volatile boolean overrideReported;

    private AxolotlIconVariantsModel()
    {
    }

    public static boolean isTarget(Identifier id)
    {
        return ITEM_DEFINITION.equals(id);
    }

    public static boolean isClientResources(String namespace)
    {
        return TARGET_NAMESPACE.equals(namespace);
    }

    public static Map<Identifier, Resource> merge(Map<Identifier, Resource> resources)
    {
        if (resources == null || resources.isEmpty())
        {
            return resources;
        }

        Resource original = resources.get(ITEM_DEFINITION);

        if (original == null)
        {
            return resources;
        }

        JsonObject merged;

        try
        {
            merged = wrap(original);
        }
        catch (Throwable error)
        {
            ink.xiuming.xtweak.feature.XtweakLog.warn("美西螈桶", "合并定义", "合并失败，退回原定义：{}", error.toString());
            return resources;
        }

        if (merged == null)
        {
            return resources;
        }

        if (overrideReported == false)
        {
            overrideReported = true;
            ink.xiuming.xtweak.feature.XtweakLog.debug("美西螈桶", "接管定义",
                    "已接管 {} 的物品定义（来源包：{}），补上「幼年」派发层 —— 即使被资源包整体覆盖，幼年桶也能画出幼年图标。",
                    ITEM_DEFINITION, original.sourcePackId());
        }

        Map<Identifier, Resource> result = new HashMap<>(resources);
        result.put(ITEM_DEFINITION, synthetic(merged.toString(), original.source()));
        return result;
    }

    private static JsonObject wrap(Resource original) throws IOException
    {
        JsonElement parsed;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(original.open(), StandardCharsets.UTF_8)))
        {
            parsed = JsonParser.parseReader(reader);
        }

        if (parsed == null || parsed.isJsonObject() == false)
        {
            return null;
        }

        JsonObject root = parsed.getAsJsonObject();
        JsonElement modelElement = root.get("model");

        if (modelElement == null || modelElement.isJsonObject() == false)
        {
            return null;
        }

        JsonObject model = modelElement.getAsJsonObject();

        if (BABY_PROPERTY.equals(asString(model.get("property"))))
        {
            return null;
        }

        JsonObject wrapped = new JsonObject();
        wrapped.add("model", buildModel(model));
        return wrapped;
    }

    private static JsonObject buildModel(JsonObject adult)
    {
        JsonObject baby = new JsonObject();
        baby.addProperty("type", "minecraft:select");
        baby.addProperty("property", VARIANT_PROPERTY);

        JsonObject fallback = new JsonObject();
        fallback.addProperty("type", "minecraft:model");
        fallback.addProperty("model", VANILLA_MODEL);
        baby.add("fallback", fallback);

        JsonArray cases = new JsonArray();

        for (String[] entry : BABY_CASES)
        {
            JsonObject one = new JsonObject();
            one.addProperty("when", entry[0]);

            JsonObject model = new JsonObject();
            model.addProperty("type", "minecraft:model");
            model.addProperty("model", entry[1]);

            one.add("model", model);
            cases.add(one);
        }

        baby.add("cases", cases);

        JsonObject root = new JsonObject();
        root.addProperty("type", "minecraft:condition");
        root.addProperty("property", BABY_PROPERTY);
        root.add("on_true", baby);
        root.add("on_false", adult);
        return root;
    }

    private static String asString(JsonElement element)
    {
        if (element == null || element.isJsonPrimitive() == false)
        {
            return null;
        }

        return element.getAsString();
    }

    private static Resource synthetic(String json, PackResources source)
    {
        IoSupplier<InputStream> streamSupplier =
                () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

        IoSupplier<ResourceMetadata> metadataSupplier = () -> {
            throw new IOException("xtweak synthetic resource has no metadata");
        };

        return new Resource(SyntheticSource.wrap(source), streamSupplier, metadataSupplier);
    }

    private static final class SyntheticSource implements PackResources
    {
        private static final String ID = "xtweak/axolotl_bucket";

        private final PackResources delegate;

        private SyntheticSource(PackResources delegate)
        {
            this.delegate = delegate;
        }

        static PackResources wrap(PackResources delegate)
        {
            return delegate == null ? null : new SyntheticSource(delegate);
        }

        @Override
        public String packId()
        {
            return ID;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path)
        {
            return this.delegate.getRootResource(path);
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier id)
        {
            return this.delegate.getResource(type, id);
        }

        @Override
        public void listResources(PackType type, String namespace, String directory, ResourceOutput output)
        {
            this.delegate.listResources(type, namespace, directory, output);
        }

        @Override
        public java.util.Set<String> getNamespaces(PackType type)
        {
            return this.delegate.getNamespaces(type);
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionType<T> type) throws IOException
        {
            return this.delegate.getMetadataSection(type);
        }

        @Override
        public PackLocationInfo location()
        {
            return this.delegate.location();
        }

        @Override
        public void close()
        {
        }
    }

    public static String wrapForVerification(String json)
    {
        JsonElement parsed = JsonParser.parseString(json);

        if (parsed == null || parsed.isJsonObject() == false)
        {
            return null;
        }

        JsonObject model = parsed.getAsJsonObject().getAsJsonObject("model");

        if (model == null || BABY_PROPERTY.equals(asString(model.get("property"))))
        {
            return null;
        }

        JsonObject wrapped = new JsonObject();
        wrapped.add("model", buildModel(model));
        return wrapped.toString();
    }
}
