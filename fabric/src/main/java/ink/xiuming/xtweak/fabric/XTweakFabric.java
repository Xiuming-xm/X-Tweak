package ink.xiuming.xtweak.fabric;

import net.fabricmc.api.ClientModInitializer;
import ink.xiuming.xtweak.XTweak;

/**
 * Fabric 客户端入口。
 *
 * <p>X-Tweak 是纯客户端模组，因此只声明 {@code client} 入口点。
 * 配置处理器必须在 {@code Minecraft} 实例构造之前注册
 * （malilib 在 {@code Minecraft} 构造函数末尾调用 {@code ConfigManager.loadAllConfigs()}），
 * 而 Fabric 的 client 入口点早于此，所以在 {@link #onInitializeClient()} 里注册即可。</p>
 *
 * <p>注意：本类<b>不引用 Fabric API</b>（工程只把 fabric-api 列为 recommends），
 * 所以选项/功能里需要 Fabric API 事件的地方一律用 malilib 的 tick 回调替代
 * （见 {@code feature/opt/OptRuntimeTicker}）。</p>
 */
public class XTweakFabric implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        // 注册配置处理器（配置文件的读写）
        XTweak.init();

        // 注册热键提供者 + 打开配置界面的按键回调
        XTweak.initClient();

        // 修复类：OpenGL 错误日志去重（把过滤器挂到 log4j2 root；挂载失败只记一条 WARN）
        ink.xiuming.xtweak.feature.fix.GlErrorLogFilterInstaller.install();
    
        // 多版本移植（阶段 1）：启动时输出本版本的能力表汇总（不可用时给出原因）。
        ink.xiuming.xtweak.compat.CompatMatrix.logSummary();

        // 前置条件（模组/版本）系统：为带条件的开关接入「不满足则禁用 + 强制关」。
        ink.xiuming.xtweak.requirements.FeatureRequirements.install();
}
}
