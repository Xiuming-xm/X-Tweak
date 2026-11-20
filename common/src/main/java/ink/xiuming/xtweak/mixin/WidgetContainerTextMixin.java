package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetContainer;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import ink.xiuming.xtweak.options.CrossModEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** 有模组自己重写 addConfigOption 手工建标签（如投影容器填充机），这里统一替换名字文本。 */
@Mixin(value = WidgetContainer.class, remap = false)
public abstract class WidgetContainerTextMixin
{
    @ModifyVariable(method = "addLabel(IIIII[Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true)
    private String[] xtweak$labelText(String[] lines)
    {
        if (lines == null || lines.length != 1 || ((Object) this) instanceof WidgetConfigOption == false)
        {
            return lines;
        }

        WidgetConfigOption row = (WidgetConfigOption) (Object) this;

        if (row.getEntry() == null || row.getEntry().getConfig() == null)
        {
            return lines;
        }

        Screen screen = Minecraft.getInstance().screen;

        if (screen == null || screen instanceof XTweakConfigGui || CrossModEdit.enabled() == false)
        {
            return lines;
        }

        IConfigBase config = row.getEntry().getConfig();
        String page = CrossModEdit.pageOf(screen);

        if (lines[0].equals(config.getConfigGuiDisplayName()) == false)
        {
            return lines;
        }

        String text = CrossModEdit.displayText(page, config);
        return text.equals(lines[0]) ? lines : new String[]{text};
    }
}
