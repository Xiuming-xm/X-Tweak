package ink.xiuming.xtweak.mixin;

import java.io.File;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import net.minecraft.client.Options;
import net.minecraft.nbt.CompoundTag;

import ink.xiuming.xtweak.feature.OptionsKeepUnknown;

@Mixin(Options.class)
public class KeepUnknownOptionsMixin
{
    @Shadow
    private File optionsFile;

    @Inject(method = "load()V", at = @At("TAIL"))
    private void optionsKeepUnknown$captureLoadedData(CallbackInfo ci)
    {
        CompoundTag loaded = new CompoundTag();

        try
        {
            for (String line : java.nio.file.Files.readAllLines(this.optionsFile.toPath(),
                    java.nio.charset.StandardCharsets.UTF_8))
            {
                int split = line.indexOf(':');

                if (split > 0)
                {
                    loaded.putString(line.substring(0, split), line.substring(split + 1));
                }
            }
        }
        catch (Exception e)
        {
            return;
        }

        OptionsKeepUnknown.onLoad(this.optionsFile, loaded);
    }

    @Inject(method = "save()V", at = @At("RETURN"))
    private void optionsKeepUnknown$writePending(CallbackInfo ci)
    {
        OptionsKeepUnknown.onSave(this.optionsFile);
    }
}
