package ink.xiuming.xtweak.mixin.compat;

import fi.dy.masa.malilib.gui.GuiBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(GuiBase.class)
public class MalilibShiftOverwriteMixin
{
    @Inject(method = "isShiftDown", at = @At("HEAD"), cancellable = true)
    private static void xtweak$defaultOverwrite(CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.LITEMATICA_PLUS_GROUP.getBooleanValue() == false
                || XTweakConfigs.Features.LITEMATICA_DEFAULT_OVERWRITE.getBooleanValue() == false)
        {
            return;
        }

        Screen screen = Minecraft.getInstance().screen;

        if (screen != null && screen.getClass().getName().startsWith("fi.dy.masa.litematica.gui.GuiSchematicSave"))
        {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
