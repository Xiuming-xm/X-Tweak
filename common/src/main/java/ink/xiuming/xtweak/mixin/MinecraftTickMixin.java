package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ElytraAutoSwitch;
import ink.xiuming.xtweak.feature.ElytraBounce;
import ink.xiuming.xtweak.feature.ElytraDurabilityBypass;
import ink.xiuming.xtweak.feature.ElytraDurabilitySnapshot;
import ink.xiuming.xtweak.feature.ElytraSwapState;
import ink.xiuming.xtweak.feature.HarvestAutoSeed;
import ink.xiuming.xtweak.feature.PiglinGoldArmor;
import ink.xiuming.xtweak.feature.SelfActionGuard;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin
{
    @Inject(method = "tick", at = @At("HEAD"))
    private void xtweak$crashTest(CallbackInfo ci)
    {
        ink.xiuming.xtweak.feature.debug.CrashTest.tick();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$harvestAutoSeedTick(CallbackInfo ci)
    {
        if (ink.xiuming.xtweak.DisclaimerGate.isAccepted() == false)
        {
            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft != null && minecraft.screen instanceof ink.xiuming.xtweak.gui.FirstRunDisclaimerScreen == false)
            {
                minecraft.setScreen(new ink.xiuming.xtweak.gui.FirstRunDisclaimerScreen(minecraft.screen));
            }
        }

        ink.xiuming.xtweak.feature.ClickableLoading.onClientTick();

        ink.xiuming.xtweak.feature.armortrim.ArmorTrimItemFix.onClientTick();

        SelfActionGuard.resetForTick();

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            ink.xiuming.xtweak.feature.fix.CrashGuard.onWorldUnavailable();

            ink.xiuming.xtweak.feature.fix.GeometrySources.clear();

            ink.xiuming.xtweak.feature.display.TeleportFade.onWorldUnavailable();

            ElytraSwapState.reset();

            ElytraAutoSwitch.reset();
            ElytraDurabilityBypass.reset();
            ElytraDurabilitySnapshot.reset();

            return;
        }

        ink.xiuming.xtweak.feature.InjectionSelfCheck.runOnce();

        HarvestAutoSeed.onClientTick();

        ElytraSwapState.onClientTick(XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue(), false);

        PiglinGoldArmor.onClientTick();
        ElytraBounce.onClientTick();

        ElytraDurabilityBypass.onClientTick();
        ElytraAutoSwitch.onClientTick();

        ink.xiuming.xtweak.feature.debug.MiningTimeDisplay.onClientTick();

        ink.xiuming.xtweak.feature.ThresholdMining.onClientTick();

        ink.xiuming.xtweak.feature.fix.CrashGuard.onClientTick();

        ink.xiuming.xtweak.feature.display.TeleportFade.onClientTick(minecraft);
    }
}
