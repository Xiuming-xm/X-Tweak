package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import fi.dy.masa.malilib.gui.GuiBase;
import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.gui.GuiGraphics;







@Mixin(GuiBase.class)
public abstract class CrashGuardGuiRenderMixin
{
    @WrapMethod(method = "render")
    private void xtweak$guardGuiRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
            Operation<Void> original)
    {
        try
        {
            original.call(graphics, mouseX, mouseY, partialTick);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("界面渲染", this.getClass().getSimpleName(), error))
            {
                return;
            }

            throw error;
        }
    }
}
