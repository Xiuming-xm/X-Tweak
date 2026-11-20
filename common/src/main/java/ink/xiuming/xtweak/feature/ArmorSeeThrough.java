package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class ArmorSeeThrough
{
    private static final float VANILLA_ALPHA = 1.0f;

    public static final float ALPHA_CUTOUT_THRESHOLD = 0.1f;

    private static final int FULLY_OPAQUE_PERCENT = 100;

    public enum Piece
    {
        HEAD,
        CHEST,
        LEGS,
        FEET,
        ELYTRA,
        UNKNOWN
    }

    private static float currentAlpha = VANILLA_ALPHA;

    private static boolean currentIsLocal;

    private ArmorSeeThrough()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ARMOR_TRANSPARENCY.getBooleanValue();
    }

    public static void begin(EntityRenderState state, ItemStack stack,
            EquipmentClientInfo.LayerType layerType)
    {
        currentIsLocal = state != null && isLocalPlayer(state);

        if (!isEnabled())
        {
            currentAlpha = VANILLA_ALPHA;

            return;
        }

        currentAlpha = alphaFor(percentOf(currentIsLocal, pieceOf(stack, layerType)));
    }

    public static float currentAlpha()
    {
        return currentAlpha;
    }

    public static boolean isTranslucent()
    {
        return currentAlpha < VANILLA_ALPHA;
    }

    public static boolean isFullyHidden()
    {
        return currentAlpha < ALPHA_CUTOUT_THRESHOLD;
    }

    public static boolean needsTranslucentRenderType()
    {
        return isTranslucent() && !isFullyHidden();
    }

    public static int applyAlpha(int argb)
    {
        if (!isTranslucent())
        {
            return argb;
        }

        int alpha = Math.round(currentAlpha * 255.0f);

        if (alpha < 0)
        {
            alpha = 0;
        }
        else if (alpha > 255)
        {
            alpha = 255;
        }

        return (argb & 0x00FFFFFF) | (alpha << 24);
    }

    public static boolean isLocalPlayer(EntityRenderState state)
    {
        if (!(state instanceof AvatarRenderState avatar))
        {
            return false;
        }

        var player = Minecraft.getInstance().player;

        return player != null && avatar.id == player.getId();
    }

    public static Piece pieceOf(ItemStack stack, EquipmentClientInfo.LayerType layerType)
    {
        if (stack == null)
        {
            return Piece.UNKNOWN;
        }

        if (stack.has(DataComponents.GLIDER))
        {
            return Piece.ELYTRA;
        }

        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);

        if (equippable == null)
        {
            return layerType == EquipmentClientInfo.LayerType.WINGS ? Piece.ELYTRA : Piece.UNKNOWN;
        }

        EquipmentSlot slot = equippable.slot();

        if (slot == EquipmentSlot.HEAD)
        {
            return Piece.HEAD;
        }

        if (slot == EquipmentSlot.CHEST)
        {
            return Piece.CHEST;
        }

        if (slot == EquipmentSlot.LEGS)
        {
            return Piece.LEGS;
        }

        if (slot == EquipmentSlot.FEET)
        {
            return Piece.FEET;
        }

        return Piece.UNKNOWN;
    }

    private static int percentOf(boolean local, Piece piece)
    {
        if (PersonalConfig.ArmorSeeThrough.currentType() != ConfigEnums.ArmorSeeThroughType.PER_PIECE)
        {
            return local
                    ? PersonalConfig.ArmorSeeThrough.SELF.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS.getIntegerValue();
        }

        return switch (piece)
        {
            case HEAD -> local ? PersonalConfig.ArmorSeeThrough.SELF_HEAD.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_HEAD.getIntegerValue();
            case CHEST -> local ? PersonalConfig.ArmorSeeThrough.SELF_CHEST.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_CHEST.getIntegerValue();
            case LEGS -> local ? PersonalConfig.ArmorSeeThrough.SELF_LEGS.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_LEGS.getIntegerValue();
            case FEET -> local ? PersonalConfig.ArmorSeeThrough.SELF_FEET.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_FEET.getIntegerValue();
            case ELYTRA -> local ? PersonalConfig.ArmorSeeThrough.SELF_ELYTRA.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_ELYTRA.getIntegerValue();
            case UNKNOWN -> FULLY_OPAQUE_PERCENT;
        };
    }

    private static float alphaFor(int percent)
    {
        if (percent >= 100)
        {
            return VANILLA_ALPHA;
        }

        if (percent <= 0)
        {
            return 0.0f;
        }

        return percent / 100.0f;
    }
}
