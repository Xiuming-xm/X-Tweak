package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import ink.xiuming.xtweak.feature.ItemEntityPhysicsRenderState;
import ink.xiuming.xtweak.feature.DropStyleManager;

import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;

@Mixin(ItemEntityRenderState.class)
public abstract class DropPhysicsStateMixin implements ItemEntityPhysicsRenderState
{
    @Unique
    private float xtweak$rotX;

    @Unique
    private float xtweak$rotY;

    @Unique
    private boolean xtweak$skipRendering;

    @Unique
    private boolean xtweak$additionalOffset;

    @Unique
    private boolean xtweak$isBlock;

    @Unique
    private boolean xtweak$physicsApplied;

    @Override
    public boolean isBlock()
    {
        return this.xtweak$isBlock;
    }

    @Override
    public float getXRot()
    {
        return this.xtweak$rotX;
    }

    @Override
    public float getYRot()
    {
        return this.xtweak$rotY;
    }

    @Override
    public boolean hasAdditionalOffset()
    {
        return this.xtweak$additionalOffset;
    }

    @Override
    public boolean isPhysicsApplied()
    {
        return this.xtweak$physicsApplied;
    }

    @Override
    public void extractPhysic(ItemEntity entity)
    {
        if (entity == null)
        {
            return;
        }

        ItemEntityRenderState state = (ItemEntityRenderState) (Object) this;

        this.xtweak$isBlock = isBlockLike(state);

        DropStyleManager.calculateRotation(entity, state);

        this.xtweak$additionalOffset = DropStyleManager.requiresAdditionalOffset(
                entity.level(), entity.blockPosition());

        this.xtweak$rotX = entity.getXRot();
        this.xtweak$rotY = entity.getYRot();
        this.xtweak$physicsApplied = true;
    }

    @Override
    public void resetPhysic()
    {
        this.xtweak$rotX = 0.0F;
        this.xtweak$rotY = 0.0F;
        this.xtweak$isBlock = false;
        this.xtweak$additionalOffset = false;
        this.xtweak$physicsApplied = false;
    }

    private static boolean isBlockLike(ItemEntityRenderState state)
    {
        if (state == null || state.item == null || state.item.isEmpty())
        {
            return false;
        }

        return state.item.usesBlockLight();
    }
}
