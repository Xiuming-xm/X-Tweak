package ink.xiuming.xtweak.feature.debug;

import java.lang.reflect.Method;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.fabricmc.loader.api.FabricLoader;

public final class LanServux
{
    private static final String FEATURE_ID = "lanServux";
    private static final String LOG_TAG = "局域网Servux";
    private static final String MOD_ID = "servux";

    private static final String INIT_HANDLER_CLASS = "fi.dy.masa.servux.event.ServerInitHandler";

    private static final String DATA_PROVIDER_MANAGER_CLASS =
            "fi.dy.masa.servux.dataproviders.DataProviderManager";

    private static boolean loggedActive;

    private LanServux()
    {
    }

    public static boolean isEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.LAN_SERVUX.getBooleanValue();
    }

    public static void onIntegratedServerInit()
    {
        if (isEnabled() == false)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "补做 Servux 初始化", LanServux::bridge);
    }

    private static void bridge()
    {
        if (FabricLoader.getInstance().isModLoaded(MOD_ID) == false)
        {
            XtweakLog.once("lanServux.missing", LOG_TAG, "初始化",
                    "未检测到 Servux（mod id: servux），本功能不做任何事；"
                            + "需要局域网结构同步时请先安装 Servux");
            return;
        }

        try
        {
            ClassLoader loader = LanServux.class.getClassLoader();

            Class<?> handlerClass = Class.forName(INIT_HANDLER_CLASS, true, loader);
            Object dispatcher = handlerClass.getMethod("getInstance").invoke(null);

            if (dispatcher == null)
            {
                XtweakLog.once("lanServux.noInstance", LOG_TAG, "初始化",
                        "Servux 的 ServerInitHandler 实例为空，跳过本次桥接");
                return;
            }

            handlerClass.getMethod("onServerInit").invoke(dispatcher);

            Class<?> managerClass = Class.forName(DATA_PROVIDER_MANAGER_CLASS, true, loader);
            Object manager = managerClass.getField("INSTANCE").get(null);
            Method readFromConfig = managerClass.getMethod("readFromConfig");
            readFromConfig.invoke(manager);

            if (loggedActive == false)
            {
                loggedActive = true;
                XtweakLog.info(LOG_TAG, "生效",
                        "已在集成服务端上补做 Servux 初始化并启用数据提供器，"
                                + "局域网客户端可以请求结构数据（配置文件：{}）",
                        describeConfigFile(managerClass, manager));
            }
        }
        catch (ClassNotFoundException | NoSuchMethodException | NoSuchFieldException e)
        {
            XtweakLog.once("lanServux.incompatible", LOG_TAG, "初始化",
                    "检测到 Servux，但找不到预期的初始化入口：{}；可能是 Servux 版本不匹配",
                    XtweakLog.sanitize(String.valueOf(e)));
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "初始化",
                    "调用 Servux 初始化时抛异常：{}",
                    XtweakLog.sanitize(String.valueOf(throwable)));
        }
    }

    private static String describeConfigFile(Class<?> managerClass, Object manager)
    {
        try
        {
            return String.valueOf(managerClass.getMethod("getConfigFile").invoke(manager));
        }
        catch (Throwable ignored)
        {
            return "(未知)";
        }
    }
}
