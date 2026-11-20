package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.gui.ConfigScreenBackgrounds;

/** 让插件注册的配置界面背景（粒子网络等）也覆盖其他 Malilib 配置页。 */
@Mixin(value = GuiBase.class, remap = false)
public abstract class ConfigBackgroundMixin
{
    @Inject(method = "drawScreenBackground", at = @At("TAIL"), require = 0)
    private void xtweak$renderPluginBackground(GuiContext context, int mouseX, int mouseY, CallbackInfo ci)
    {
        if (((Object) this) instanceof GuiConfigsBase == false
                || ((Object) this) instanceof ink.xiuming.xtweak.gui.XTweakConfigGui)
        {
            return;
        }

        ConfigScreenBackgrounds.render(context, (net.minecraft.client.gui.screens.Screen) (Object) this,
                mouseX, mouseY, 0.0F);
    }
}
