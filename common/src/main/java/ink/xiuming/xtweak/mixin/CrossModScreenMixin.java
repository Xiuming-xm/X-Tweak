package ink.xiuming.xtweak.mixin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import ink.xiuming.xtweak.gui.CrossModRenameScreen;
import ink.xiuming.xtweak.gui.ICrossModList;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import ink.xiuming.xtweak.options.CrossModEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;

/** 其他 Malilib 配置页面的跨模组编辑：排序/隐藏/右键改名。 */
@Mixin(value = GuiConfigsBase.class, remap = false)
public abstract class CrossModScreenMixin
        extends GuiListBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption, WidgetListConfigOptions>
{
    protected CrossModScreenMixin(int listX, int listY)
    {
        super(listX, listY);
    }

    @Inject(method = "onMouseClicked", at = @At("HEAD"), require = 0, cancellable = true)
    private void xtweak$crossModMouseClicked(MouseButtonEvent event, boolean doubleClick,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (((Object) this) instanceof XTweakConfigGui)
        {
            return;
        }

        net.minecraft.client.gui.screens.Screen screen = (net.minecraft.client.gui.screens.Screen) (Object) this;
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        ICrossModList list = this.xtweak$list();
        boolean editing = CrossModEdit.isActiveFor(this);

        // 右键覆盖菜单打开时，左右键都先归它处理；
        // 否则点击菜单项会被列表当成"按住某一行开始拖动"。
        if (CrossModEdit.isContextOpen())
        {
            if (event.button() == 1)
            {
                // 右键的打开/关闭由每帧轮询统一处理，这里只吃掉事件防止落到列表上。
                cir.setReturnValue(true);
                return;
            }

            if (CrossModEdit.isInsideContext(mouseX, mouseY))
            {
                CrossModEdit.runContext(mouseX, mouseY);
            }
            else
            {
                CrossModEdit.closeContext();
            }

            cir.setReturnValue(true);
            return;
        }

        if (editing == false)
        {
            return;
        }

        if (event.button() == 1)
        {
            // 右键菜单的开/关由每帧轮询处理（区分选项行与空白区域）。
            cir.setReturnValue(true);
            return;
        }

        if (event.button() != 0)
        {
            return;
        }

        // 底部 保存位置 / 取消 按钮（位置与 X-Tweak 原生一致）
        int barY = screen.height - 24;

        if (mouseY >= barY && mouseY < barY + 20)
        {
            int saveX = screen.width - 20 - 84 - 6 - 64;
            int cancelX = screen.width - 20 - 64;

            if (mouseX >= saveX && mouseX < saveX + 84)
            {
                CrossModEdit.confirmSession();

                if (list != null)
                {
                    list.xtweak$refresh();
                }

                cir.setReturnValue(true);
                return;
            }

            if (mouseX >= cancelX && mouseX < cancelX + 64)
            {
                CrossModEdit.cancelSession();

                if (list != null)
                {
                    list.xtweak$refresh();
                }

                cir.setReturnValue(true);
                return;
            }
        }

        if (list != null)
        {
            IConfigBase config = list.xtweak$configAt(mouseY);

            if (config != null)
            {
                CrossModEdit.beginDrag(config);
            }
        }

        // 编辑模式下屏蔽其它一切控件交互（页签、开关、按钮、滑条等）。
        cir.setReturnValue(true);
    }

    @Inject(method = "onKeyTyped", at = @At("HEAD"), require = 0, cancellable = true)
    private void xtweak$crossModKey(net.minecraft.client.input.KeyEvent event,
            CallbackInfoReturnable<Boolean> cir)
    {
        if (CrossModEdit.isContextOpen() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE)
        {
            CrossModEdit.closeContext();
            cir.setReturnValue(true);
            return;
        }

        if (CrossModEdit.isEditing() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE)
        {
            CrossModEdit.cancelSession();
            CrossModEdit.closeContext();

            if (this.xtweak$list() != null)
            {
                this.xtweak$list().xtweak$refresh();
            }

            cir.setReturnValue(true);
        }
    }

    @Unique
    private ICrossModList xtweak$list()
    {
        WidgetListConfigOptions list = this.getListWidget();
        return list instanceof ICrossModList cross ? cross : null;
    }
}
