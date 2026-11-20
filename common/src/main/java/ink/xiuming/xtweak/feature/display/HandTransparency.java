package ink.xiuming.xtweak.feature.display;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.FeatureGuard;

public final class HandTransparency
{
    private static final String FEATURE_ID = "handTransparency";

    private static final float HIDDEN_THRESHOLD = 0.004F;

    private static boolean thirdPersonLocalPlayer;

    private static HumanoidArm thirdPersonMainArm = HumanoidArm.RIGHT;

    private HandTransparency()
    {
    }

    public static boolean isEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.HAND_TRANSPARENCY.getBooleanValue();
    }

    public static void beginThirdPerson(boolean localPlayer, HumanoidArm mainArm)
    {
        thirdPersonLocalPlayer = localPlayer;
        thirdPersonMainArm = mainArm == null ? HumanoidArm.RIGHT : mainArm;
    }

    public static void endThirdPerson()
    {
        thirdPersonLocalPlayer = false;
    }

    public static float alphaFor(ItemDisplayContext context)
    {
        if (isEnabled() == false || context == null)
        {
            return 1.0F;
        }

        Boolean mainHand = resolveHand(context);

        if (mainHand == null)
        {
            return 1.0F;
        }

        return FeatureGuard.call(FEATURE_ID, "计算手持物品不透明度",
                () -> mainHand ? percentOf(PersonalConfig.HandTransparency.MAIN_HAND.getIntegerValue())
                        : percentOf(PersonalConfig.HandTransparency.OFF_HAND.getIntegerValue()),
                1.0F);
    }

    private static Boolean resolveHand(ItemDisplayContext context)
    {
        boolean firstPerson = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        boolean thirdPerson = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;

        if (firstPerson == false && thirdPerson == false)
        {
            return null;
        }

        if (thirdPerson && thirdPersonLocalPlayer == false)
        {
            return null;
        }

        HumanoidArm arm = switch (context)
        {
            case FIRST_PERSON_LEFT_HAND, THIRD_PERSON_LEFT_HAND -> HumanoidArm.LEFT;
            default -> HumanoidArm.RIGHT;
        };

        HumanoidArm mainArm = thirdPerson ? thirdPersonMainArm : localMainArm();

        return arm == mainArm;
    }

    private static HumanoidArm localMainArm()
    {
        Minecraft minecraft = Minecraft.getInstance();

        return minecraft.player == null ? HumanoidArm.RIGHT : minecraft.player.getMainArm();
    }

    private static float percentOf(int percent)
    {
        return Math.max(0, Math.min(100, percent)) / 100.0F;
    }

    public static boolean isFullyHidden(float alpha)
    {
        return alpha < HIDDEN_THRESHOLD;
    }


    private static float submitAlpha = 1.0F;

    private static int submitTintSlot = -1;

    public static void enterSubmit(ItemDisplayContext context)
    {
        submitAlpha = alphaFor(context);
        submitTintSlot = -1;
    }

    public static void exitSubmit()
    {
        submitAlpha = 1.0F;
        submitTintSlot = -1;
    }

    public static int[] prepareTints(int[] tintLayers)
    {
        float alpha = submitAlpha;

        if (alpha >= 1.0F || isFullyHidden(alpha))
        {
            return tintLayers;
        }

        int originalLength = tintLayers == null ? 0 : tintLayers.length;
        int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        int[] result = new int[originalLength + 1];

        for (int i = 0; i < originalLength; i++)
        {
            int color = tintLayers[i];
            int originalAlpha = (color >>> 24) & 0xFF;

            result[i] = ((originalAlpha * alphaByte / 0xFF) << 24) | (color & 0xFFFFFF);
        }

        result[originalLength] = (alphaByte << 24) | 0xFFFFFF;
        submitTintSlot = originalLength;

        return result;
    }

    public static List<BakedQuad> prepareQuads(List<BakedQuad> quads)
    {
        float alpha = submitAlpha;

        if (alpha >= 1.0F || quads == null || quads.isEmpty())
        {
            return quads;
        }

        if (isFullyHidden(alpha))
        {
            return List.of();
        }

        int slot = submitTintSlot;

        if (slot < 0)
        {
            return quads;
        }

        List<BakedQuad> result = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads)
        {
            result.add(quad.isTinted() ? quad : withTintIndex(quad, slot));
        }

        return result;
    }

    public static RenderType prepareRenderType(RenderType renderType)
    {
        if (submitAlpha >= 1.0F)
        {
            return renderType;
        }

        return translucentRenderType(renderType);
    }

    private static BakedQuad withTintIndex(BakedQuad quad, int tintIndex)
    {
        return new BakedQuad(
                quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                tintIndex,
                quad.direction(), quad.sprite(), quad.shade(), quad.lightEmission());
    }

    public static RenderType translucentRenderType(RenderType original)
    {
        if (original == null)
        {
            return null;
        }

        if (original == Sheets.translucentItemSheet() || original == Sheets.translucentBlockItemSheet())
        {
            return original;
        }

        if (original == Sheets.cutoutBlockSheet() || original == Sheets.solidBlockSheet())
        {
            return Sheets.translucentBlockItemSheet();
        }

        return original;
    }


    private static final Map<Identifier, RenderType> SPECIAL_TRANSLUCENT_CACHE = new ConcurrentHashMap<>();

    public static Object prepareSpecialModelRenderType(Object original, Object atlasLocation)
    {
        if (submitAlpha >= 1.0F)
        {
            return original;
        }

        if (!(original instanceof RenderType current) || !(atlasLocation instanceof Identifier identifier))
        {
            return original;
        }

        if (hasBlending(current))
        {
            return current;
        }

        return SPECIAL_TRANSLUCENT_CACHE.computeIfAbsent(identifier, id -> RenderTypes.entityTranslucent(id));
    }

    private static boolean hasBlending(RenderType renderType)
    {
        try
        {
            return renderType.pipeline().getBlendFunction().isPresent();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static int applySubmitTint(int tintColor)
    {
        float alpha = submitAlpha;

        if (alpha >= 1.0F)
        {
            return tintColor;
        }

        int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));

        return (alphaByte << 24) | (tintColor & 0xFFFFFF);
    }
}
