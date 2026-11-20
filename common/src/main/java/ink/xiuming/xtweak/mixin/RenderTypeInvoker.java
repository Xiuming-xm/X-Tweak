package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

@Mixin(RenderType.class)
public interface RenderTypeInvoker
{
    @Invoker("create")
    static RenderType xtweak$create(String name, RenderSetup setup)
    {
        throw new AssertionError("X-Tweak: RenderTypeInvoker 没有被 mixin 处理");
    }
}
