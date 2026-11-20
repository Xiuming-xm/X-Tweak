package ink.xiuming.xtweak.mixin.compat;

import fi.dy.masa.malilib.gui.GuiBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 投影保存界面里把「按住 Shift 覆盖」变成默认行为，其它界面的 Shift 语义不变。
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
