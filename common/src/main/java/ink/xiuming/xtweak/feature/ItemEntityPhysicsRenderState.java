package ink.xiuming.xtweak.feature;

import net.minecraft.world.entity.item.ItemEntity;

public interface ItemEntityPhysicsRenderState
{
    boolean isBlock();

    float getXRot();

    float getYRot();

    boolean hasAdditionalOffset();

    boolean isPhysicsApplied();

    void extractPhysic(ItemEntity item);

    void resetPhysic();
}
