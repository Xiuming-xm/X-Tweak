package ink.xiuming.xtweak.feature.opt;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.fabricmc.loader.api.FabricLoader;

public final class OptMixinPlugin implements IMixinConfigPlugin
{
    private static final String MINIHUD_MIXIN = "MiniHudRenderHandlerMixin";
    private static final String LITEMATICA_MIXIN = "LitematicaAsyncLoadMixin";
    private static final String LITEMATICA_TOOL_MODE_MIXIN = "LitematicaSurvivalToolModeMixin";
    private static final String FORCE_JOIN_MIXIN = "ForceJoinMixin";

    @Override
    public void onLoad(String mixinPackage)
    {
    }

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName)
    {
        String simpleName = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);

        if (MINIHUD_MIXIN.equals(simpleName))
        {
            return isLoaded("minihud") && classExists(targetClassName, "fi.dy.masa.minihud.event.RenderHandler");
        }

        if (simpleName.startsWith("Litematica"))
        {
            return isLoaded("litematica");
        }

        if (FORCE_JOIN_MIXIN.equals(simpleName))
        {
            return classExists(targetClassName,
                    "net.fabricmc.fabric.impl.client.registry.sync.ClientRegistrySyncHandler");
        }

        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets)
    {
    }

    @Override
    public List<String> getMixins()
    {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo)
    {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo)
    {
    }

    private static boolean isLoaded(String modId)
    {
        try
        {
            return FabricLoader.getInstance().isModLoaded(modId);
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static boolean classExists(String targetClassName, String fallbackName)
    {
        ClassLoader loader = OptMixinPlugin.class.getClassLoader();

        if (probe(targetClassName, loader))
        {
            return true;
        }

        return probe(fallbackName, loader);
    }

    private static boolean probe(String className, ClassLoader loader)
    {
        try
        {
            Class.forName(className, false, loader);
            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}
