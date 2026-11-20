package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.RidingBarsKeeper;
import net.minecraft.client.gui.Gui;

@Mixin(Gui.class)
public abstract class RidingBarsVehicleHealthMixin
{
    @Shadow
    private net.minecraft.world.entity.LivingEntity getPlayerVehicleWithHealth()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    @Shadow
    private int getVehicleMaxHearts(net.minecraft.world.entity.LivingEntity vehicle)
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    @ModifyVariable(method = "renderVehicleHealth(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At("STORE"), ordinal = 2)
    private int xtweak$ridingBarsLiftVehicleHearts(int baseY)
    {
        if (RidingBarsKeeper.useReservedFoodRow(this.xtweak$vehicleHasHearts()) == false)
        {
            return baseY;
        }

        boolean hasAir = this.xtweak$playerConsumingAir();

        return baseY - (hasAir ? 20 : 10);
    }

    private boolean xtweak$playerConsumingAir()
    {
        var player = net.minecraft.client.Minecraft.getInstance().player;

        return player != null && player.getAirSupply() < player.getMaxAirSupply();
    }

    private boolean xtweak$vehicleHasHearts()
    {
        net.minecraft.world.entity.LivingEntity vehicle = this.getPlayerVehicleWithHealth();

        return vehicle != null && this.getVehicleMaxHearts(vehicle) != 0;
    }
}
