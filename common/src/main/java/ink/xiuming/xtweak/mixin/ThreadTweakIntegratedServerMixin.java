package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ThreadTweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.Services;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelStorageSource;

@Mixin(IntegratedServer.class)
public abstract class ThreadTweakIntegratedServerMixin
{
    @Inject(method = "<init>", at = @At("TAIL"))
    private void xtweak$serverThreadPriority(Thread serverThread, Minecraft minecraft,
            LevelStorageSource.LevelStorageAccess storage, PackRepository packRepository,
            WorldStem worldStem, Services services, LevelLoadListener loadListener, CallbackInfo ci)
    {
        ThreadTweaks.applyServerThreadPriority(serverThread);
    }
}
