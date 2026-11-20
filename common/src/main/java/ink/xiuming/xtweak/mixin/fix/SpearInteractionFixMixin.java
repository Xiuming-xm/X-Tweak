package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.compat.MixinTargets;
import ink.xiuming.xtweak.feature.fix.SpearInteractionFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;

@Mixin(LocalPlayer.class)
public abstract class SpearInteractionFixMixin
{
    @org.spongepowered.asm.mixin.Unique
    private static boolean loggedActive;

    @WrapMethod(method = MixinTargets.SPEAR_PICK_METHOD, remap = false, require = 0)
    private HitResult xtweak$spearInteractionFix(float partialTick, Entity entity, Operation<HitResult> original)
    {
        HitResult hit = original.call(partialTick, entity);

        if (SpearInteractionFix.isEnabled() == false)
        {
            return hit;
        }

        if (loggedActive == false)
        {
            loggedActive = true;
            ink.xiuming.xtweak.feature.XtweakLog.info("长矛交互修复", "生效",
                    "已接管准星拾取（只在原版没选中实体时才用普通拾取重算）");
        }

        if (hit != null && hit.getType() == HitResult.Type.ENTITY)
        {
            return hit;
        }

        try
        {
            Player self = (Player) (Object) this;

            HitResult normal = LocalPlayerPickInvoker.xtweak$normalPick(entity,
                    self.blockInteractionRange(), self.entityInteractionRange(), partialTick);

            if (normal != null && normal.getType() == HitResult.Type.ENTITY)
            {
                return normal;
            }
        }
        catch (Throwable ignored)
        {
        }

        return hit;
    }
}