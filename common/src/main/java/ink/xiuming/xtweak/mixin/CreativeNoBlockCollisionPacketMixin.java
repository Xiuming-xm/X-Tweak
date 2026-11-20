package ink.xiuming.xtweak.mixin;

import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.noclip.CreativeNoBlockCollision;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;

@Mixin(ClientPacketListener.class)
public abstract class CreativeNoBlockCollisionPacketMixin
{
    @WrapOperation(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
            at = @At(value = "INVOKE",
                    target = "method_64897(Lnet/minecraft/class_10182;Ljava/util/Set;Lnet/minecraft/class_1297;Z)Z",
                    remap = false))
    private static boolean xtweak$creativeNoBlockCorrection(PositionMoveRotation change, Set<Relative> relatives,
            Entity entity, boolean interpolate, Operation<Boolean> original)
    {
        if (CreativeNoBlockCollision.shouldRefusePositionCorrection(entity, change, relatives))
        {
            return false;
        }

        return original.call(change, relatives, entity, interpolate);
    }
}
