package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ArmorDetailRenderer;
import ink.xiuming.xtweak.feature.StackedBarsRenderer;
import ink.xiuming.xtweak.feature.PreciseHeartRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

@Mixin(Gui.class)
public abstract class StackedBarsGuiMixin implements StackedBarsGuiAccessor
{
    @Shadow
    private Minecraft minecraft;


    @Unique
    private static int xtweak$tickCount;
    @Unique
    private static int xtweak$lastHealth;
    @Unique
    private static int xtweak$displayHealth;
    @Unique
    private static long xtweak$lastHealthTime;
    @Unique
    private static long xtweak$healthBlinkTime;

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$stackedBarsTick(CallbackInfo ci)
    {
        xtweak$tickCount++;
        StackedBarsRenderer.advanceTick();
        ArmorDetailRenderer.tick(Minecraft.getInstance().player, StackedBarsRenderer.ticks());
    }

    @Inject(method = "renderPlayerHealth(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void xtweak$stackedBarsHealth(GuiGraphics guiGraphics, CallbackInfo ci)
    {
        if (StackedBarsRenderer.shouldYield())
        {
            StackedBarsRenderer.renderArmorOnly(guiGraphics, this.xtweak$getCameraPlayer());
            return;
        }

        Player player = this.xtweak$getCameraPlayer();

        if (player == null)
        {
            return;
        }

        int currentHealth = Mth.ceil(player.getHealth());
        boolean blink = xtweak$healthBlinkTime > (long) xtweak$tickCount
                && (xtweak$healthBlinkTime - (long) xtweak$tickCount) / 3L % 2L == 1L;
        long millis = Util.getMillis();

        if (currentHealth < xtweak$lastHealth && player.invulnerableTime > 0)
        {
            xtweak$lastHealthTime = millis;
            xtweak$healthBlinkTime = xtweak$tickCount + 20;
        }
        else if (currentHealth > xtweak$lastHealth && player.invulnerableTime > 0)
        {
            xtweak$lastHealthTime = millis;
            xtweak$healthBlinkTime = xtweak$tickCount + 10;
        }

        if (millis - xtweak$lastHealthTime > 1000L)
        {
            xtweak$displayHealth = currentHealth;
            xtweak$lastHealthTime = millis;
        }

        xtweak$lastHealth = currentHealth;

        RandomSource random = RandomSource.create((long) xtweak$tickCount * 312871L);

        float maxHealth = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH),
                (float) Math.max(xtweak$displayHealth, currentHealth));
        int absorption = Mth.ceil(player.getAbsorptionAmount());
        int heartOffsetByRegen = -1;

        if (player.hasEffect(MobEffects.REGENERATION))
        {
            heartOffsetByRegen = xtweak$tickCount % Mth.ceil(Math.min(20.0F, maxHealth) + 5.0F);
        }

        int vehicleHearts = this.xtweak$getVehicleMaxHearts(player);

        PreciseHeartRenderer.endPass();
        StackedBarsRenderer.renderHealthBar((StackedBarsGuiAccessor) this, guiGraphics, player,
                maxHealth, absorption, xtweak$displayHealth, heartOffsetByRegen, blink, vehicleHearts, random);

        ci.cancel();
    }

    @Inject(method = "renderArmor(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIII)V",
            at = @At("HEAD"), cancellable = true)
    private static void xtweak$stackedBarsArmor(GuiGraphics guiGraphics, Player player, int healthY,
            int rows, int rowSpacing, int leftX, CallbackInfo ci)
    {
        if (StackedBarsRenderer.shouldSkipVanillaArmor())
        {
            ci.cancel();
        }
    }


    @Unique
    private Player xtweak$getCameraPlayer()
    {
        if (this.minecraft != null && this.minecraft.getCameraEntity() instanceof Player player)
        {
            return player;
        }

        return null;
    }

    @Unique
    private int xtweak$getVehicleMaxHearts(Player player)
    {
        if (player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity vehicle
                && vehicle.showVehicleHealth())
        {
            return Math.min((int) ((vehicle.getMaxHealth() + 0.5F) / 2.0F), 30);
        }

        return 0;
    }
}
