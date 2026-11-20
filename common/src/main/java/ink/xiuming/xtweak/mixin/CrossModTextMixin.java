package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.interfaces.IConfigInfoProvider;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.render.GuiContext;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import ink.xiuming.xtweak.options.CrossModEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 其他 Malilib 页面：绘制时套用跨模组改名 / Tooltip，不修改对方配置对象。 */
@Mixin(value = WidgetConfigOption.class, remap = false)
public abstract class CrossModTextMixin
{
    @Redirect(method = "addConfigOption",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/config/IConfigBase;getConfigGuiDisplayName()Ljava/lang/String;"),
            require = 0)
    private String xtweak$displayName(IConfigBase config)
    {
        String page = xtweak$page();

        return page == null ? config.getConfigGuiDisplayName() : CrossModEdit.displayText(page, config);
    }

    @Redirect(method = "addConfigOption",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/gui/interfaces/IConfigInfoProvider;getHoverInfo(Lfi/dy/masa/malilib/config/IConfigBase;)Ljava/lang/String;"),
            require = 0)
    private String xtweak$hoverInfo(IConfigInfoProvider provider, IConfigBase config)
    {
        String page = xtweak$page();

        if (page != null)
        {
            String custom = CrossModEdit.tooltipText(page, config);

            if (custom != null)
            {
                return custom;
            }
        }

        return provider.getHoverInfo(config);
    }

    @Redirect(method = "addConfigOption",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/gui/interfaces/IConfigInfoProvider;getHoverComponent(Lfi/dy/masa/malilib/config/IConfigBase;)Lnet/minecraft/class_2561;"),
            require = 0)
    private Component xtweak$hoverComponent(IConfigInfoProvider provider, IConfigBase config)
    {
        String page = xtweak$page();

        if (page != null && CrossModEdit.tooltipText(page, config) != null)
        {
            return null;
        }

        return provider.getHoverComponent(config);
    }

    @Redirect(method = "addConfigOption",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/config/IConfigBase;getComment()Ljava/lang/String;"),
            require = 0)
    private String xtweak$comment(IConfigBase config)
    {
        String page = xtweak$page();

        if (page != null)
        {
            String custom = CrossModEdit.tooltipText(page, config);

            if (custom != null)
            {
                return custom;
            }
        }

        return config.getComment();
    }

    @Redirect(method = "addConfigOption",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/malilib/config/IConfigBase;getCommentComponent()Lnet/minecraft/class_2561;"),
            require = 0)
    private Component xtweak$commentComponent(IConfigBase config)
    {
        String page = xtweak$page();

        if (page != null && CrossModEdit.tooltipText(page, config) != null)
        {
            return null;
        }

        return config.getCommentComponent();
    }

    /** 自己重写 addConfigOption 的行也会走这里加 Tooltip 文本。 */
    @ModifyVariable(method = "addConfigComment(IIIILjava/lang/String;)V", at = @At("HEAD"), argsOnly = true)
    private String xtweak$commentText(String comment)
    {
        String page = xtweak$page();

        if (page == null)
        {
            return comment;
        }

        fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper entry =
                ((WidgetConfigOption) (Object) this).getEntry();

        if (entry == null || entry.getConfig() == null)
        {
            return comment;
        }

        String custom = CrossModEdit.tooltipText(page, entry.getConfig());
        return custom == null ? comment : custom;
    }

    /** 拖动中的源行隐藏（原生逻辑），只留下鼠标处的蓝色 ghost 行。 */
    @Inject(method = "render", at = @At("HEAD"), require = 0, cancellable = true)
    private void xtweak$hideDragSource(GuiContext context, int mouseX, int mouseY, boolean selected,
            CallbackInfo ci)
    {
        fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper entry =
                ((WidgetConfigOption) (Object) this).getEntry();

        if (entry != null && CrossModEdit.isDragSource(entry.getConfig()))
        {
            ci.cancel();
        }
    }

    private static String xtweak$page()
    {
        Screen screen = Minecraft.getInstance().screen;

        if (screen == null || screen instanceof XTweakConfigGui)
        {
            return null;
        }

        return CrossModEdit.enabled() ? CrossModEdit.pageOf(screen) : null;
    }
}
