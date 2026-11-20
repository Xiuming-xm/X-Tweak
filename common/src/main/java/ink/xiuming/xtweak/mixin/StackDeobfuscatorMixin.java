package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.feature.debug.StackDeobfuscator;
import net.minecraft.CrashReport;

@Mixin(CrashReport.class)
public abstract class StackDeobfuscatorMixin
{
    @ModifyReturnValue(
            method = "getFriendlyReport(Lnet/minecraft/ReportType;Ljava/util/List;)Ljava/lang/String;",
            at = @At("RETURN"))
    private String xtweak$deobfuscateCrashReport(String original)
    {
        try
        {
            return StackDeobfuscator.deobfuscate(original);
        }
        catch (Throwable ignored)
        {
            return original;
        }
    }
}
