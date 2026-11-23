package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.gui.widgets.WidgetContainer;


@Mixin(value = WidgetContainer.class, remap = false)
public interface WidgetContainerAccessor
{
    @Accessor("subWidgets")
    List<WidgetBase> xtweak$subWidgets();
}
