package ink.xiuming.xtweak.feature;

import java.util.EnumMap;
import java.util.Map;

import ink.xiuming.xtweak.config.PersonalConfig;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

public final class HeartSprites
{
    public enum Kind
    {
        CONTAINER,
        NORMAL,
        POISIONED,
        WITHERED,
        ABSORBING,
        FROZEN
    }

    private static final Map<Kind, Identifier[]> SPRITES = new EnumMap<>(Kind.class);

    static
    {
        SPRITES.put(Kind.CONTAINER, new Identifier[] {
                id("hud/heart/container"),
                id("hud/heart/container_blinking"),
                id("hud/heart/container_hardcore"),
                id("hud/heart/container_hardcore_blinking")
        });
        SPRITES.put(Kind.NORMAL, normal("full", "half"));
        SPRITES.put(Kind.POISIONED, normal("poisoned_full", "poisoned_half"));
        SPRITES.put(Kind.WITHERED, normal("withered_full", "withered_half"));
        SPRITES.put(Kind.ABSORBING, normal("absorbing_full", "absorbing_half"));
        SPRITES.put(Kind.FROZEN, normal("frozen_full", "frozen_half"));
    }

    private HeartSprites()
    {
    }

    public static Identifier get(Kind kind, boolean hardcore, boolean half, boolean blinking)
    {
        Identifier[] sprites = SPRITES.get(kind);

        if (kind == Kind.CONTAINER)
        {
            return sprites[(hardcore ? 2 : 0) + (blinking ? 1 : 0)];
        }

        return sprites[(hardcore ? 4 : 0) + (half ? 2 : 0) + (blinking ? 1 : 0)];
    }

    public static Kind forPlayer(Player player, boolean absorbing)
    {
        boolean withered = player.hasEffect(MobEffects.WITHER);

        if (absorbing)
        {
            return withered ? Kind.WITHERED : Kind.ABSORBING;
        }

        if (player.hasEffect(MobEffects.POISON))
        {
            return Kind.POISIONED;
        }

        if (withered)
        {
            return Kind.WITHERED;
        }

        if (player.isFullyFrozen())
        {
            return Kind.FROZEN;
        }

        return Kind.NORMAL;
    }

    private static Identifier[] normal(String fullName, String halfName)
    {
        Identifier full = id("hud/heart/" + fullName);
        Identifier fullBlinking = id("hud/heart/" + fullName + "_blinking");
        Identifier half = id("hud/heart/" + halfName);
        Identifier halfBlinking = id("hud/heart/" + halfName + "_blinking");
        Identifier hardcoreFull = id("hud/heart/hardcore_" + fullName);
        Identifier hardcoreFullBlinking = id("hud/heart/hardcore_" + fullName + "_blinking");
        Identifier hardcoreHalf = id("hud/heart/hardcore_" + halfName);
        Identifier hardcoreHalfBlinking = id("hud/heart/hardcore_" + halfName + "_blinking");

        return new Identifier[] {
                full, fullBlinking, half, halfBlinking,
                hardcoreFull, hardcoreFullBlinking, hardcoreHalf, hardcoreHalfBlinking
        };
    }

    private static Identifier id(String path)
    {
        return Identifier.withDefaultNamespace(path);
    }
}
