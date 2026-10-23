package ink.xiuming.xtweak.feature.opt;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.fabricmc.loader.api.FabricLoader;

/**
 * <b>X-Tweak 软依赖 mixin 配置的准入插件</b>。
 *
 * <p>{@code xtweak-compat.mixins.json} 里放的是「靶子是别的模组」的 mixin
 * （MiniHUD / Litematica / Fabric API）。这些模组没装时，mixin 配置如果照常应用，
 * 会因为找不到目标类而让整个配置报错，严重时启动失败。</p>
 *
 * <p>本插件按 mixin 类名逐条判断：</p>
 * <ul>
 *   <li>{@code MiniHudRenderHandlerMixin}：只在装了 {@code minihud} 且目标类存在时应用；</li>
 *   <li>{@code LitematicaAsyncLoadMixin}：只在装了 {@code litematica} 且目标类存在时应用；</li>
 *   <li>{@code ForceJoinMixin}：只在目标类（Fabric API 的注册表同步处理器）存在时应用；</li>
 *   <li>其它（本配置里没有）：一律应用。</li>
 * </ul>
 *
 * <p><b>两道判断</b>（与工程既有的 {@code PbCompat} 同一思路）：
 * 先看 Fabric 模组表（不加载对方类），再看目标类是否真的存在于当前类加载器里。
 * 后者用 {@code Class.forName(..., false, ...)}：只加载不初始化，不会替对方跑静态初始化。</p>
 */
public final class OptMixinPlugin implements IMixinConfigPlugin
{
    private static final String MINIHUD_MIXIN = "MiniHudRenderHandlerMixin";
    private static final String LITEMATICA_MIXIN = "LitematicaAsyncLoadMixin";
    /** 生存全投影功能：靶子是 Litematica 的 ToolMode（只在装了 Litematica 时应用）。 */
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

        // 所有 Litematica 软依赖 mixin 统一处理：**只判「模组已加载」**。
        // 之前对部分类还用 `classExists` 去 Class.forName 探测目标类，而 mixin 应用早期
        // 探测一个尚未加载的第三方类并不可靠，一旦返回 false 整个 mixin 会被**静默跳过**
        // （实机「功能无效」很可能就是这一步）。config 本身是 required=false，
        // 万一目标类真不在，也只会报错而不会让游戏崩。
        if (simpleName.startsWith("Litematica"))
        {
            return isLoaded("litematica");
        }

        if (FORCE_JOIN_MIXIN.equals(simpleName))
        {
            // Fabric API 的内部类，随 Fabric API 版本变化；类不在就不应用（功能自动不可用）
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

    /**
     * @param targetClassName 目标类名（运行时可能是 intermediary 名，直接交给 Class.forName）
     * @param fallbackName    声明的 Mojang 名，作为第二道探测
     */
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
