package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import fi.dy.masa.malilib.gui.GuiBase;
import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 把"界面渲染"纳入常见崩溃拦截：任何 malilib 界面（Litematica 投影列表、配置界面…）
 * 在绘制时抛异常都可以被吞掉并只报一次，而不是直接把游戏崩到桌面。
 *
 * <p>只在用户打开「常见崩溃拦截」且错误不是 {@link CrashGuard} 认定的致命错误时生效。</p>
 */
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
