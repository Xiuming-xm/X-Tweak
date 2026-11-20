package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import ink.xiuming.xtweak.options.CrossModEdit;
import ink.xiuming.xtweak.util.MouseButtons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** 每帧轮询鼠标，给其他 Malilib 配置页做和原生一致的拖动排序预览。 */
@Mixin(Screen.class)
public abstract class CrossModRenderMixin
{
    @Unique
    private boolean xtweak$hotkeyWasDown;

    @Unique
    private boolean xtweak$rightWasDown;

    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("TAIL"), require = 0)
    private void xtweak$pollCrossModDrag(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci)
    {
        if (((Object) this) instanceof GuiConfigsBase == false
                || ((Object) this) instanceof ink.xiuming.xtweak.gui.XTweakConfigGui
                || CrossModEdit.enabled() == false)
        {
            return;
        }

        // 对方页面可能吞掉热键事件，这里直接轮询编辑模式热键的 GLFW 按键边沿。
        long window = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
        boolean down = false;

        for (int key : ink.xiuming.xtweak.config.XTweakConfigs.Features.EDIT_MODE.getKeybind().getKeys())
        {
            if (org.lwjgl.glfw.GLFW.glfwGetKey(window, key) == org.lwjgl.glfw.GLFW.GLFW_PRESS)
            {
                down = true;
                break;
            }
        }

        if (down && this.xtweak$hotkeyWasDown == false)
        {
            if (CrossModEdit.toggle(this))
            {
                ink.xiuming.xtweak.gui.ICrossModList list = CrossModEdit.currentList(this);

                if (list != null)
                {
                    list.xtweak$refresh();
                }
                else
                {
                    ((GuiConfigsBase) (Object) this).initGui();
                }
            }
        }

        this.xtweak$hotkeyWasDown = down;

        // 右键统一在这里按帧处理：既能覆盖对方页面吞点击的情况，
        // 也能按"是否正好在某一行上"区分选项菜单与空白菜单。
        boolean rightDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(window,
                org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;

        if (rightDown && this.xtweak$rightWasDown == false)
        {
            this.xtweak$handleRightClick(mouseX, mouseY);
        }

        this.xtweak$rightWasDown = rightDown;

        CrossModEdit.pollDrag(this, CrossModEdit.currentList(this), mouseX, mouseY, MouseButtons.isLeftDown());

        if (CrossModEdit.isActiveFor(this) || CrossModEdit.isContextOpen())
        {
            drawEditOverlay(graphics, mouseX, mouseY);
        }
    }

    @Unique
    private void xtweak$handleRightClick(int mouseX, int mouseY)
    {
        net.minecraft.client.gui.screens.Screen screen = (net.minecraft.client.gui.screens.Screen) (Object) this;

        if (CrossModEdit.isContextOpen())
        {
            CrossModEdit.closeContext();
            return;
        }

        ink.xiuming.xtweak.gui.ICrossModList list = CrossModEdit.currentList(this);
        boolean onRow = list != null && list.xtweak$isOnRow(mouseX, mouseY);

        if (CrossModEdit.isActiveFor(this))
        {
            if (onRow)
            {
                var config = list.xtweak$configAt(mouseY);

                if (config != null)
                {
                    CrossModEdit.openContext(screen, config, mouseX, mouseY);
                }
            }
            else
            {
                CrossModEdit.openExitContext(screen, mouseX, mouseY);
            }
        }
        else if (onRow == false)
        {
            CrossModEdit.openEnterEditContext(screen, mouseX, mouseY);
        }
    }

    @Unique
    private void drawEditOverlay(GuiGraphics graphics, int mouseX, int mouseY)
    {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        int screenW = ((net.minecraft.client.gui.screens.Screen) (Object) this).width;
        int screenH = ((net.minecraft.client.gui.screens.Screen) (Object) this).height;
        boolean active = CrossModEdit.isActiveFor(this);

        if (active)
        {
        int y = screenH - 24;

        String hint = fi.dy.masa.malilib.util.StringUtils.getTranslatedOrFallback("xtweak.gui.move.hint",
                "编辑模式：拖动选项调整顺序，右键选项改名与 Tooltip；ESC 取消且不保存");
        graphics.drawString(mc.font, hint, 10, y + 7, 0xFFFFD6BA, false);

        int saveX = screenW - 20 - 84 - 6 - 64;
        int cancelX = screenW - 20 - 64;
        String save = fi.dy.masa.malilib.util.StringUtils.getTranslatedOrFallback("xtweak.gui.move.save",
                "保存位置");
        String cancel = fi.dy.masa.malilib.util.StringUtils.getTranslatedOrFallback("xtweak.gui.move.cancel",
                "取消");
        graphics.fill(saveX, y, saveX + 84, y + 20, 0xFF2F6E2F);
        graphics.fill(saveX + 1, y + 1, saveX + 83, y + 19, 0xFF3E9E3E);
        graphics.drawString(mc.font, save, saveX + 8, y + 6, 0xFFFFFFFF, false);
        graphics.fill(cancelX, y, cancelX + 64, y + 20, 0xFF8C3C3C);
        graphics.fill(cancelX + 1, y + 1, cancelX + 63, y + 19, 0xFFB05050);
        graphics.drawString(mc.font, cancel, cancelX + 10, y + 6, 0xFFFFFFFF, false);

        fi.dy.masa.malilib.config.IConfigBase ghost = CrossModEdit.dragSource();

        if (ghost != null)
        {
            int ghostY = Math.max(4, Math.min(mouseY - 10, screenH - 20));
            graphics.fill(8, ghostY, screenW - 8, ghostY + 20, 0xAA3A6EA5);
            graphics.drawString(mc.font, ghost.getConfigGuiDisplayName(), 16, ghostY + 6, 0xFFFFFFFF, false);
        }

        }

        var entries = CrossModEdit.contextEntries();

        if (CrossModEdit.isContextOpen() && entries.isEmpty() == false)
        {
            int menuW = 128;

            for (var entry : entries)
            {
                menuW = Math.max(menuW, mc.font.width(entry.label()) + 18);
            }

            int menuH = entries.size() * 16 + 2;
            int mx = Math.max(4, Math.min(CrossModEdit.contextX(), screenW - menuW - 4));
            int my = Math.max(4, Math.min(CrossModEdit.contextY(), screenH - menuH - 4));
            CrossModEdit.setContextBounds(mx, my, menuW, menuH);
            graphics.fill(mx - 1, my - 1, mx + menuW + 1, my + menuH + 1, 0xCC000000);
            graphics.fill(mx, my, mx + menuW, my + menuH, 0xB0202020);

            for (int i = 0; i < entries.size(); i++)
            {
                int rowY = my + 1 + i * 16;
                boolean hover = mouseX >= mx && mouseX < mx + menuW && mouseY >= rowY && mouseY < rowY + 16;

                if (hover)
                {
                    graphics.fill(mx + 1, rowY, mx + menuW - 1, rowY + 16, 0xCC3A6EA5);
                }

                graphics.drawString(mc.font, entries.get(i).label(), mx + 8, rowY + 4, 0xFFFFFFFF, false);
            }
        }
    }
}