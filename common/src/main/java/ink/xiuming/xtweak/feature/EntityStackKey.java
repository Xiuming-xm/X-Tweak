package ink.xiuming.xtweak.feature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public record EntityStackKey(Kind kind, Object payload)
{
    public enum Kind
    {
        ITEM,
        MOB
    }

    public static final class ItemPayload
    {
        private final ItemStack stack;

        private ItemPayload(ItemStack stack)
        {
            this.stack = stack;
        }

        @Override
        public boolean equals(Object object)
        {
            return object instanceof ItemPayload other
                    && ItemStack.isSameItemSameComponents(this.stack, other.stack);
        }

        @Override
        public int hashCode()
        {
            return this.stack.getItem().hashCode();
        }
    }

    public record MobPayload(EntityType<?> type, boolean baby, float width, float height)
    {
    }

    public record TypePayload(EntityType<?> type)
    {
    }

    public record AnyPayload(boolean baby)
    {
    }

    public static EntityStackKey forEntity(Entity entity, LocalPlayer player, boolean separateSizes,
            boolean itemsOnly, boolean ignoreType)
    {
        if (entity.isRemoved() || entity == player || entity instanceof Player
                || entity instanceof ArmorStand || entity instanceof Display
                || entity instanceof EnderDragon || entity instanceof WitherBoss)
        {
            return null;
        }

        if (entity instanceof ItemEntity itemEntity)
        {
            ItemStack stack = itemEntity.getItem();

            return stack.isEmpty() ? null : new EntityStackKey(Kind.ITEM, new ItemPayload(stack));
        }

        if (itemsOnly || !(entity instanceof LivingEntity living))
        {
            return null;
        }

        if (entity.hasCustomName())
        {
            return null;
        }

        if (ignoreType)
        {
            return new EntityStackKey(Kind.MOB, new AnyPayload(separateSizes && living.isBaby()));
        }

        EntityType<?> type = entity.getType();

        if (separateSizes)
        {
            var dimensions = living.getDimensions(Pose.STANDING);

            return new EntityStackKey(Kind.MOB,
                    new MobPayload(type, living.isBaby(), dimensions.width(), dimensions.height()));
        }

        return new EntityStackKey(Kind.MOB, new TypePayload(type));
    }
}
