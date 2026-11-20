package ink.xiuming.xtweak.fabric;

import net.fabricmc.api.ClientModInitializer;
import ink.xiuming.xtweak.XTweak;

public class XTweakFabric implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        XTweak.init();

        XTweak.initClient();

        // 插件回调统一入口：common 模块不能依赖 Fabric API 事件，所以在 fabric 侧注册一次。
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> ink.xiuming.xtweak.plugin.PluginManager.INSTANCE.onClientTick(client));

        ink.xiuming.xtweak.feature.ThreadTweaks.onClientInit();

        ink.xiuming.xtweak.feature.fix.GlErrorLogFilterInstaller.install();
    
        ink.xiuming.xtweak.compat.CompatMatrix.logSummary();

        ink.xiuming.xtweak.requirements.FeatureRequirements.install();

        try
        {
            new first.iteminstancing.ItemInstancing().onInitializeClient();
            // 立即同步一次，避免首帧实例化模块仍用默认 enabled=true 接管掉落物。
            ink.xiuming.xtweak.fabric.compat.ItemInstancingBridge.onClientTick();
        }
        catch (Throwable throwable)
        {
            ink.xiuming.xtweak.feature.XtweakLog.warn("物品实例化", "初始化物品实例化", "初始化失败，本次会话跳过: {}", throwable.toString());
        }

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> ink.xiuming.xtweak.fabric.compat.ItemInstancingBridge.onClientTick());

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> ink.xiuming.xtweak.feature.SpecialMovement.onClientTick(client));

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> ink.xiuming.xtweak.feature.PerformanceStats.onClientTick());

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> ink.xiuming.xtweak.feature.debug.MixinSelfCheck.clientTick(client));

        try
        {
            ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview.init();
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                    client -> ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview.onStopping());
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                    client -> ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview.onClientTick());
        }
        catch (Throwable throwable)
        {
            ink.xiuming.xtweak.feature.XtweakLog.warn("投影预览", "注册", "注册失败，本次会话跳过: {}", throwable.toString());
        }

        // 冲突模组：存在 EntityCulling / 留白 时，遮挡剔除强制关闭（即使配置里已经启用）。
        if (ink.xiuming.xtweak.options.ModRequirements.areAnyLoaded("entityculling", "liubai"))
        {
            ink.xiuming.xtweak.config.PersonalConfig.EntityRenderOptimization.OCCLUSION.setBooleanValue(false);
            ink.xiuming.xtweak.feature.XtweakLog.info("兼容", "遮挡剔除冲突",
                    "检测到 {}，实体遮挡剔除已自动禁用",
                    ink.xiuming.xtweak.options.ModRequirements.getLoadedMods("entityculling", "liubai"));
        }
}
}