package ink.xiuming.xtweak.mixin.opt;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.opt.MiniHudOptimization;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import fi.dy.masa.minihud.event.RenderHandler;

@Mixin(value = RenderHandler.class, remap = false, priority = 1500)
public abstract class MiniHudRenderHandlerMixin
{
    @Shadow
    @Final
    private List<String> lines;

    @Unique
    private List<String> xtweak$lineBuffer;

    private List<String> xtweak$lineBuffer()
    {
        List<String> buffer = this.xtweak$lineBuffer;

        if (buffer == null)
        {
            buffer = new ObjectArrayList<>(32);
            this.xtweak$lineBuffer = buffer;
        }

        return buffer;
    }

    @ModifyReceiver(
            method = "updateLines",
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 1),
            remap = false)
    private List<String> xtweak$redirectAdd(List<String> original, Object element)
    {
        return MiniHudOptimization.isEnabled() ? this.xtweak$lineBuffer() : original;
    }

    @ModifyReceiver(
            method = "updateLines",
            at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V", ordinal = 1),
            remap = false)
    private List<String> xtweak$redirectClear(List<String> original)
    {
        return MiniHudOptimization.isEnabled() ? this.xtweak$lineBuffer() : original;
    }

    @WrapOperation(
            method = "onRenderGameOverlayPostAdvanced",
            at = @At(value = "INVOKE",
                    target = "Lfi/dy/masa/minihud/event/RenderHandler;updateLines()V"),
            remap = false)
    private void xtweak$asyncUpdateLines(RenderHandler instance, Operation<Void> original)
    {
        if (!MiniHudOptimization.isEnabled())
        {
            original.call(instance);
            return;
        }

        if (!MiniHudOptimization.tryStart())
        {
            return;
        }

        final List<String> buffer = this.xtweak$lineBuffer();

        MiniHudOptimization.submit(() ->
        {
            try
            {
                original.call(instance);
            }
            catch (Throwable throwable)
            {
                ink.xiuming.xtweak.feature.XtweakLog.warn("MiniHUD 掉帧优化", "后台重建 HUD 行",
                        "重建失败，本帧沿用上一帧内容", throwable);
            }
            finally
            {
                Minecraft minecraft = Minecraft.getInstance();

                if (minecraft == null)
                {
                    MiniHudOptimization.finish();
                    return;
                }

                minecraft.execute(() ->
                {
                    try
                    {
                        MiniHudOptimization.copyInto(this.lines, buffer);
                    }
                    finally
                    {
                        MiniHudOptimization.finish();
                    }
                });
            }
        });
    }

}
