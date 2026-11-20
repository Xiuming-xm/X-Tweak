package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.gui.widgets.WidgetContainer;

/** 读取配置行内部控件，算出"重置按钮右边缘"，用于区分选项行与右侧空白。 */
@Mixin(value = WidgetContainer.class, remap = false)
public interface WidgetContainerAccessor
{
    @Accessor("subWidgets")
    List<WidgetBase> xtweak$subWidgets();
}
