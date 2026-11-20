package ink.xiuming.xtweak.feature.seedmap;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import ink.xiuming.xtweak.api.PluginContext;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 种子地图插件入口（Fabric 模组通道，id = {@code xtweak_seedmap}）。
 *
 * <p>原主模组的 {@code MinecraftTickMixin} 里有两行种子地图调用，拆分后由这里注册的 tick 回调复刻：
 * 世界不可用时清历史，否则驱动 {@link SeedMapFeature#onClientTick(Minecraft)}。
 * 主开关 {@code seedMap} 在这里通过 {@link PluginContext#registerFeatureOption} 注册进配置界面
 * （联动分类），配置名保持不变，旧 {@code xtweak.json} 的值继续生效。</p>
 *
 * <p>拆分前主模组用 {@code FeatureRequirements} 登记过 seedMap 的前置条件（Xaero 世界地图 + 两条可用性检查），
 * 插件化后这段说明靠 {@link PluginContext#declareConditions} 重新声明，否则 Tooltip 里就只剩正文、没有「条件：」区块。</p>
 */
public final class SeedMapPlugin implements XtweakPlugin
{
    public static final String PLUGIN_ID = "xtweak_seedmap";

    /**
     * 插件是否处于启用状态。
     *
     * <p>覆盖层 / 命令都通过 Fabric API 事件挂在游戏里，事件监听器一旦注册就无法注销，
     * 所以所有入口都必须自己读这个标志，禁用时立刻让路。</p>
     */
    private static volatile boolean active;

    /** 事件监听器只能注册一次（热重载会重新 onLoad，用静态标志兜底）。 */
    private static volatile boolean listenersRegistered;

    /** 已经挂过 afterRender 的界面（用弱引用，关掉的界面自动释放）。 */
    private static final Set<Screen> ATTACHED_SCREENS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /** 热加载时地图界面可能已经开着；AFTER_INIT 不会再触发，留到主线程 tick 里补挂。 */
    private static volatile boolean pendingCurrentScreenAttach;

    public static boolean isActive()
    {
        return active;
    }

    @Override
    public void onLoad(PluginContext context) throws Exception
    {
        context.registerFeatureOption(FeatureCategories.Category.LINKAGE, SeedMapConfigs.SEED_MAP);

        // 条件区块：复刻拆分前 FeatureRequirements.registerSeedMap() 的显示
        // （前置模组任意一个 + 「需求系统版本」「原生库」两条检查；方法引用是懒执行的，只有画 Tooltip 时才求值）
        context.declareConditions(SeedMapConfigs.SEED_MAP)
                .requireAnyOf(SeedMapFeature.REQUIRED_MOD_ID)
                .addCheck("需求系统版本", "Windows x64", NativeSeedMap::isSupportedPlatform)
                .addCheck("原生库", "可用", NativeSeedMap::available);

        context.registerClientTick(SeedMapPlugin::onClientTick);
        registerListeners();

        // 热重载时 listenersRegistered 已为 true、registerListeners 会提前返回；
        // 这里单独置位，保证"地图界面已经开着"时也能在下一个 tick 补挂。
        pendingCurrentScreenAttach = true;

        if (NativeSeedMap.isSupportedPlatform() == false)
        {
            context.warn("原生库只带 Windows x64，种子地图在该平台上不会绘制");
        }
        else if (SeedMapFeature.hasRequiredMod() == false)
        {
            context.warn("未安装 Xaero's World Map（{}），种子地图不会绘制", SeedMapFeature.REQUIRED_MOD_ID);
        }

        // 注册全部成功后才算启用：抛异常时加载失败，标志保持 false，事件回调不会做事。
        active = true;
    }

    @Override
    public void onEnable()
    {
        active = true;
    }

    private static void onClientTick(Minecraft minecraft)
    {
        if (active == false)
        {
            return;
        }

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            SeedMapLocate.onWorldUnavailable();

            return;
        }

        if (pendingCurrentScreenAttach)
        {
            pendingCurrentScreenAttach = false;

            if (minecraft.screen != null && isXaeroMapScreen(minecraft.screen.getClass())
                    && attachOverlayEvents(minecraft.screen))
            {
                XtweakLog.info(SeedMapFeature.LOG_TAG, "叠加层", "插件加载时地图界面已打开，已给当前界面补挂覆盖层事件");
            }
        }

        // 原来靠 mixin 在命令树包到达时挂补全；现在改为进世界后补挂一次（失败只影响补全，不影响命令执行）。
        SeedMapCommand.ensureSuggestions(minecraft);
        SeedMapFeature.onClientTick(minecraft);
    }

    /** 覆盖层：Xaero 地图每帧渲染完之后叠一层种子推算结果（不用 mixin）。 */
    private static void registerListeners()
    {
        if (listenersRegistered)
        {
            return;
        }

        listenersRegistered = true;

        try
        {
            // 每个界面初始化时决定要不要在它渲染完之后叠覆盖层（Xaero 地图界面才会注册）。
            ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) ->
            {
                if (screen != null && isXaeroMapScreen(screen.getClass()))
                {
                    attachOverlayEvents(screen);
                }
            });
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "覆盖层", "注册屏幕渲染事件失败（不影响命令与推算）：{}",
                    throwable.toString());
        }

        // 热加载时 Xaero 地图界面可能已经开着：该界面不会再触发 AFTER_INIT，
        // 不能在这里直接碰 Minecraft.screen（本方法可能跑在目录监视线程），留到主线程 tick 补挂。
        pendingCurrentScreenAttach = true;

        try
        {
            ClientSendMessageEvents.ALLOW_COMMAND.register(SeedMapPlugin::allowCommand);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "命令", "注册发送命令事件失败（/xt sml 命令不可用）：{}",
                    throwable.toString());
        }
    }

    /** 给一个 Xaero 地图界面挂 afterRender；同一个界面只挂一次，返回是否新挂上。 */
    private static boolean attachOverlayEvents(Screen screen)
    {
        if (screen == null || isXaeroMapScreen(screen.getClass()) == false)
        {
            return false;
        }

        if (ATTACHED_SCREENS.contains(screen))
        {
            return false;
        }

        try
        {
            ScreenEvents.afterRender(screen).register(
                    (renderedScreen, graphics, mouseX, mouseY, tickDelta) ->
                            onScreenAfterRender(renderedScreen, graphics, mouseX, mouseY));
            ATTACHED_SCREENS.add(screen);
            return true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "覆盖层", "给界面 {} 挂渲染事件失败：{}",
                    screen.getClass().getName(), throwable.toString());
            return false;
        }
    }

    private static void onScreenAfterRender(Screen screen, GuiGraphics graphics, int mouseX, int mouseY)
    {
        if (active == false || screen == null || graphics == null)
        {
            return;
        }

        if (isXaeroMapScreen(screen.getClass()) == false)
        {
            return;
        }

        XaeroMapAccess.View view = XaeroMapAccess.view(screen);

        if (view == null)
        {
            return;
        }

        if (XtweakLog.isFirstTime("seedMap.overlay"))
        {
            XtweakLog.info(SeedMapFeature.LOG_TAG, "叠加层",
                    "已挂到 Xaero 地图（camera {},{} / scale {} / screenScale {} ⇒ 每方块 {} GUI 像素）",
                    view.cameraX(), view.cameraZ(), view.scale(), view.screenScale(), view.guiScalePerBlock());
        }

        SeedMapOverlay.render(graphics, mouseX, mouseY, view);
    }

    private static boolean isXaeroMapScreen(Class<?> type)
    {
        Class<?> current = type;
        int guard = 0;

        while (current != null && guard++ < 16)
        {
            if ("xaero.map.gui.GuiMap".equals(current.getName()))
            {
                return true;
            }

            current = current.getSuperclass();
        }

        return false;
    }

    private static boolean allowCommand(String command)
    {
        if (active == false || command == null)
        {
            return true;
        }

        try
        {
            return SeedMapCommand.intercept(command) == false;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(SeedMapFeature.LOG_TAG, "命令", "处理 /xt sml 时出错（命令按原样发送）：{}",
                    throwable.toString());

            return true;
        }
    }

    @Override
    public void onDisable()
    {
        active = false;

        // 复位所有“禁用后还看得见 / 还在算”的状态：
        // 搜索历史、覆盖层上一帧的群系矩形缓存、引擎缓存与主线程原生句柄。
        SeedMapLocate.reset();
        SeedMapOverlay.reset();
        SeedMapEngine.get().release();
    }

    @Override
    public void onUnload()
    {
        // 卸载和禁用走同一套清理：类还驻留在内存里，但不能再有任何行为。
        onDisable();
    }
}
