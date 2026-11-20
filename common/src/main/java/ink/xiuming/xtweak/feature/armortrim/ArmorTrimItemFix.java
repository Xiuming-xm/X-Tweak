package ink.xiuming.xtweak.feature.armortrim;

import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.TextureSlots;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class ArmorTrimItemFix
{
    private static final String FEATURE_ID = "armorTrimItemFix";
    private static final String LOG_TAG = "盔甲纹饰图标";

    public static final String NAMESPACE = "xtweak";

    public static final String PALETTES_DIRECTORY = "trims/color_palettes/";

    public static final Identifier PALETTE_KEY =
            Identifier.withDefaultNamespace(PALETTES_DIRECTORY + "trim_palette");

    public static final Identifier ITEMS_ATLAS = ModelManager.BLOCK_OR_ITEM;

    public static final Identifier GENERATED_MODEL = Identifier.withDefaultNamespace("item/generated");

    private static final float EXPAND_AMOUNT = 0.001F;

    private static Boolean lastKnownEnabled;

    private ArmorTrimItemFix()
    {
    }

    public static boolean isEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.ARMOR_TRIM_ITEM_FIX.getBooleanValue();
    }

    public static void onClientTick()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return;
        }

        boolean enabled = isEnabled();

        if (lastKnownEnabled == null)
        {
            lastKnownEnabled = enabled;
            return;
        }

        if (lastKnownEnabled == enabled)
        {
            return;
        }

        lastKnownEnabled = enabled;
        requestResourceReload(enabled);
    }

    private static void requestResourceReload(boolean enabled)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return;
        }

        XtweakLog.info(LOG_TAG, "开关变化",
                "开关已切换为 {}，正在自动重新加载资源以重建纹饰模型（无需手动按 F3+T）",
                enabled ? "开" : "关");

        try
        {
            minecraft.reloadResourcePacks();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "开关变化",
                    "自动重载资源失败，本次改动将在下次资源重载时生效：{}",
                    XtweakLog.sanitize(String.valueOf(throwable)));
        }
    }

    public static String featureId()
    {
        return FEATURE_ID;
    }

    public static String logTag()
    {
        return LOG_TAG;
    }

    public static Identifier id(String path)
    {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static Identifier redirectedId(String namespace, String path)
    {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static FileToIdConverter createLister(String directory)
    {
        return FileToIdConverter.json(NAMESPACE + "/" + directory);
    }

    public static void addTexture(TextureSlots.Data.Builder builder, int index, Identifier texture)
    {
        builder.addTexture("layer" + index, new Material(ITEMS_ATLAS, texture));
    }

    public static Identifier getTextureId(EquipmentType type, Identifier patternId)
    {
        String typeName = type.getSerializedName();

        return redirectedId(patternId.getNamespace(),
                "trims/items/" + typeName + "/" + typeName + "_" + patternId.getPath() + "_trim");
    }

    public static void addColorPalette(Map<String, Identifier> permutations, Identifier materialId)
    {
        permutations.put(materialId.toDebugFileName(), materialId.withPrefix(PALETTES_DIRECTORY));
    }

    public static Vector3fc expand(Vector3fc vertex, int layerIndex, boolean invert)
    {
        float amount = layerIndex * EXPAND_AMOUNT;

        if (amount > 0)
        {
            return new Vector3f(
                    add(vertex.x(), amount, invert),
                    add(vertex.y(), amount, invert),
                    add(vertex.z(), amount, invert)
            );
        }

        return vertex;
    }

    private static float add(float value, float amount, boolean invert)
    {
        return invert ? value - amount : value + amount;
    }
}
