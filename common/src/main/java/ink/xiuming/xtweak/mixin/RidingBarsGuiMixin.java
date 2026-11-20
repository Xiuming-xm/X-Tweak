package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.RidingBarsKeeper;
import net.minecraft.client.gui.Gui;

@Mixin(Gui.class)
public abstract class RidingBarsGuiMixin
{
    @Shadow
    private boolean willPrioritizeJumpInfo()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    @Shadow
    private net.minecraft.world.entity.player.Player getCameraPlayer()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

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

    @Shadow
    private void renderFood(net.minecraft.client.gui.GuiGraphics guiGraphics,
            net.minecraft.world.entity.player.Player player, int baseY, int rightX)
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    @ModifyVariable(method = "renderPlayerHealth(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderAirBubbles(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;III)V"),
            ordinal = 0)
    private int xtweak$ridingBarsLiftAirBubbles(int vehicleHearts)
    {
        return RidingBarsKeeper.useReservedFoodRow(vehicleHearts > 0) ? vehicleHearts + 10 : vehicleHearts;
    }

    @Inject(method = "renderHotbarAndDecorations(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("TAIL"))
    private void xtweak$ridingBarsRestoreFoodBar(net.minecraft.client.gui.GuiGraphics guiGraphics,
            net.minecraft.client.DeltaTracker deltaTracker, CallbackInfo ci)
    {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || minecraft.gameMode == null || minecraft.gameMode.canHurtPlayer() == false)
        {
            return;
        }

        net.minecraft.world.entity.player.Player player = this.getCameraPlayer();

        if (player == null)
        {
            return;
        }

        net.minecraft.world.entity.LivingEntity vehicle = this.getPlayerVehicleWithHealth();
        boolean vehicleHasHearts = vehicle != null && this.getVehicleMaxHearts(vehicle) != 0;

        if (RidingBarsKeeper.useReservedFoodRow(vehicleHasHearts) == false)
        {
            return;
        }

        int baseY = guiGraphics.guiHeight() - 39;
        int rightX = guiGraphics.guiWidth() / 2 + 91;

        this.renderFood(guiGraphics, player, baseY, rightX);
        RidingBarsKeeper.logOnce();
    }

    @ModifyVariable(method = "nextContextualInfoState", at = @At("STORE"), ordinal = 1)
    private boolean xtweak$ridingBarsKeepExperience(boolean pickJumpInfo)
    {
        if (RidingBarsKeeper.experienceBar() == false)
        {
            return pickJumpInfo;
        }

        if (pickJumpInfo)
        {
            RidingBarsKeeper.logOnce();
        }

        return pickJumpInfo && this.willPrioritizeJumpInfo();
    }
}
