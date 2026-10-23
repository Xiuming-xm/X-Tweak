package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * 强制关闭加载屏幕 —— 功能运行时状态 + 上一帧画面缓存。
 *
 *
 * <h2>目标版本的选择依据</h2>
 *
 * <p>本功能要做的事在 1.21.11 上有明确的 API 边界：世界加载界面（{@code LevelLoadingScreen}）
 * 与重配置时的界面拦截面。较新的 Minecraft 版本把这一块改成了
 * {@code GuiGraphicsExtractor} / {@code extractRenderState} / {@code com.mojang.renderpearl.api.*}
 * 这套新 API —— 在 1.21.11 上<b>编译不过</b>，所以本实现固定按
 * <b>1.21.11 + Java 21 + Mojang 官方映射</b>这一套来写。</p>
 *
 * <h2>本实现做三类行为（对应 5 个 client mixin）</h2>
 *
 * <p>三类行为的入口：</p>
 * <ol>
 *   
 *   <li><b>世界加载界面（LevelLoadingScreen，「加载地形中」）</b> —— 首次进入世界时保留，
 *       之后（{@code initialJoin == false}）直接把 {@code render} / {@code renderBackground}
 *       整个 cancel 掉，视觉上等于「切换世界时不再有等待界面」。</li>
 *   
 *         
</li>
 * </ol>
 *
 * <p>另有 {@code ClientPacketListenerMixin} / {@code MouseHandlerMixin} 两个辅助 mixin：
 * 前者在重复登录（跳过重配置的路径）前再抓一帧截图，后者修「重生后疾跑被打断」——
 * 因为 bridge screen 让鼠标重新抓取的时机变了。</p>
 *
 * <h2>配置项</h2>
 *
 * <p>本实现按 X-Tweak 的约定提供
 * {@code skipLoadingScreen} 总开关 + 三个子开关，见
 * {@link PersonalConfig.ForceCloseLoadingScreen}（全部默认关闭）。</p>
 *
 * <h2>关于「上一帧截图」</h2>
 *
 * <p>本类自己管这部分职责，
 * 并且<b>只在真的需要时才抓帧</b>：{@link #captureLastFrame()} 会先看
 * 总开关与「隐藏重配置界面」子开关，两个都开着才走
 * {@code Screenshot.takeScreenshot(RenderTarget, Consumer&lt;NativeImage&gt;)}。
 * 关掉开关时本功能<b>一个字节都不动</b>原版渲染管线。</p>
 *
 * <p>抓帧是异步的（{@code takeScreenshot}
 * 内部 {@code Util.ioPool().execute(...)}），所以抓帧到贴图注册之间有一帧左右的延迟；
 * 本实现接受这一帧延迟，不做额外同步。</p>
 */
public final class SkipLoadingScreenManager
{
    /**
     * 上一帧截图在本模组命名空间下注册的纹理 ID。
     *
     * <p>本模组用 {@code xtweak:captured_frame} 命名空间，
     * 避免与真的装了同类功能模组时撞名。</p>
     */
    private static final Identifier CAPTURED_FRAME_ID =
            Identifier.fromNamespaceAndPath("xtweak", "captured_frame");

    /**
     * 上一次是不是「首次进入世界」。
     *
     * <p>初始 {@code true}，
     * 在 {@link LevelLoadingScreen#onClose()} 里被置 false，在
     * {@code Minecraft.disconnect} 里复位为 {@code true}。
     * {@link LevelLoadingScreen} 的隐藏逻辑只看它：首次进服仍画原版加载界面，
     * 之后的世界切换才隐藏。</p>
     */
    private static boolean initialJoin = true;

    private SkipLoadingScreenManager()
    {
    }

    // ------------------------------------------------------------------
    // 开关查询：每个 mixin 只走这几个方法，便于集中加「总开关 && 子开关」判断
    // ------------------------------------------------------------------

    /**
     * 资源包加载界面（{@code LoadingOverlay}）是否要跳过<b>淡入动画</b>。
     *
     * <p><b>2026-10-23 修正</b>：本项现在<b>只</b>去掉原版那 0.5 秒的淡入动画。
     * 以前它还顺手把 {@code isReadyToFadeOut()} 强制成 true 并立刻 {@code setOverlay(null)}，
     * 那等于「不管资源重载跑完没跑完就把遮罩摘掉」—— 而遮罩正是加载期间挡输入的东西，
     * 结果就是「标题界面能点、材质还在加载、点进服务器直接崩」
     * （用户实测：卡在 1/3 + 进服崩溃，崩在 {@code EntityRenderManager} / {@code ParticleSpriteManager}
     * 的 null）。现在「加载完成才允许淡出」这个原版判据一律不动。</p>
     */
    public static boolean shouldSkipResourcePackOverlay()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.RESOURCE_PACK.getBooleanValue();
    }

    /**
     * 「静默加载条」是否打开（2026-10-23 新增）。
     *
     * <p>语义是<b>只是不画，不是没有</b>：遮罩对象照样留在 {@code Minecraft} 里、
     * 照样吃掉所有输入、后台照样继续加载，只是它<b>画出来的东西全部被我们吞掉</b>——
     * 于是玩家看到的是「主界面已经出来了」，而不是那个进度条。</p>
     *
     * <p><b>为什么不能直接 cancel {@code render}</b>：原版正是<b>在 render 里面</b>
     * 推进淡出计时并在结束时 {@code setOverlay(null)} 把自己摘掉的。整个 cancel 掉
     * 会让遮罩永远摘不掉（直接卡死在加载界面）。所以这里只包裹它内部的
     * <b>绘制调用</b>（{@code GuiGraphics.fill} 与私有的 {@code drawProgressBar}），
     * 状态机一行都不动。</p>
     */
    public static boolean shouldSilenceLoadingBar()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.SILENT_BAR.getBooleanValue();
    }

    // ------------------------------------------------------------------
    // 「遮罩正在渲染」标志（给 GuiGraphics 出口层兜底用）
    // ------------------------------------------------------------------

    /**
     * 标志的时效（毫秒）。
     *
     * <p>{@code LoadingOverlay.render} 抛异常时走不到 RETURN，标志就没人复位 ——
     * 靠这个时效让它自己失效，<b>绝不会把整个游戏界面永久吞掉</b>。</p>
     */
    private static final long OVERLAY_RENDER_TTL_MS = 250L;

    /** 0 = 没在渲染遮罩；否则是开始时间。 */
    private static long overlayRenderStartedAt;

    /** {@code LoadingOverlay.render} 进入时调用（HEAD）。 */
    public static void beginLoadingOverlayRender()
    {
        overlayRenderStartedAt = System.currentTimeMillis();
    }

    /** {@code LoadingOverlay.render} 返回时调用（RETURN）。 */
    public static void endLoadingOverlayRender()
    {
        overlayRenderStartedAt = 0L;
    }

    /**
     * 现在是不是「正在画加载遮罩」。
     *
     * <p>为 true 时，{@code GuiGraphics} 的 {@code fill} / {@code blit} 会被整个吞掉
     * —— 这样不管进度条是原版画的还是别的模组塞进同一个 render 里画的，都不会显示。</p>
     */
    public static boolean isSilencingOverlayDraw()
    {
        return overlayRenderStartedAt != 0L
                && System.currentTimeMillis() - overlayRenderStartedAt < OVERLAY_RENDER_TTL_MS
                && shouldSilenceLoadingBar();
    }

    /**
     * <b>「加载时可交互」</b>是否打开（2026-10-23 新增）。
     *
     * <p>语义：加载遮罩<b>提前摘掉</b>，主界面立刻可点、可以先进服务器，资源在后台继续重载；
     * 没加载完的那段时间靠本工程的「常见崩溃拦截」兜底（不渲染、不崩）。
     * 摘掉后由 {@code ClickableLoading} 接手原版的 {@code onFinish} 收尾，
     * 否则新资源永远不会生效。</p>
     */
    public static boolean shouldDetachLoadingOverlay()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.CLICKABLE.getBooleanValue();
    }

    /**
     * 世界切换加载界面（{@code LevelLoadingScreen}，「加载地形中」）是否要隐藏。
     *
     * <p>把 {@code render} / {@code renderBackground}
     * 两个入口整个 cancel。默认 {@code false}：这一条是有风险的选项 ——
     * 界面消失后你会在区块还没到时先看到（纯视觉的）掉落或穿墙，多人服务器网络慢时更明显。
     * 另外首次进入世界（{@link #isInitialJoin()}）无论如何都不隐藏。</p>
     */
    public static boolean shouldHideWorldLoadingScreen()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.WORLD_SWITCH.getBooleanValue();
    }

    /**
     * 重配置界面（{@code ServerReconfigScreen}）是否要替换成「贴上一帧截图」的桥接界面。
     *
     * <p>注入点是 {@code Minecraft.setScreen} 里
     * {@code screen instanceof ServerReconfigScreen} 那一支。
     * 注意被替换的桥接界面<b>仍然完整驱动 {@code Connection}</b>，
     * 所以不会卡死重配置阶段（{@code ReconfigBridgeScreen.tick()} 仍然照跑）。</p>
     */
    public static boolean shouldHideReconfigScreen()
    {
        return XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue()
                && PersonalConfig.ForceCloseLoadingScreen.RECONFIG.getBooleanValue();
    }

    /**
     * 回到标题界面时是否去掉原版那 1 秒淡入。
     *
     * <p>注入点是 {@code Minecraft.setScreen} 里
     * {@code screen instanceof TitleScreen} 那一支（替换成 {@code TitleBridgeScreen}）。
     * 没有单独的开关，直接跟随「隐藏重配置界面」——两者同属
     * {@code Minecraft.setScreen} 的同一个注入点，共用开关可以少一次分支，
     * 且两者都是「把实现细节界面 / 过渡动画藏掉」的同类行为。
     * 若玩家只想要资源包提速、连截图都不想让模组抓，可以只关 {@code RECONFIG}
     * 而保留 {@code RESOURCE_PACK}。</p>
     */
    public static boolean shouldHideTitleScreenFade()
    {
        return shouldHideReconfigScreen();
    }

    /**
     * 抓帧 / 桥接界面是否<b>总</b>体可用（供 mixin 里做「开关关了就别抓帧」的短路）。
     */
    public static boolean isFrameCaptureEnabled()
    {
        return shouldHideReconfigScreen();
    }

    // ------------------------------------------------------------------
    // initialJoin 状态
    // ------------------------------------------------------------------

    /**
     * 是否是首次进入世界的加载。
     *
     * <p>只有 {@link LevelLoadingScreen} 的隐藏逻辑读它。</p>
     */
    public static boolean isInitialJoin()
    {
        return initialJoin;
    }

    /**
     * 标记「已经进过一次世界了」，之后的世界切换才允许隐藏加载界面。
     *
     * <p>在 {@link LevelLoadingScreen#onClose()} 里无条件写一次，
     * 本实现只在总开关打开时才写 —— 关掉功能后状态保持原版语义，
     * 不会因为「曾经开过一次」而留下副作用。</p>
     */
    public static void onLevelLoadingScreenClosed()
    {
        if (XTweakConfigs.Features.FORCE_CLOSE_LOADING_SCREEN.getBooleanValue())
        {
            initialJoin = false;
        }
    }

    /**
     * 断开连接时复位状态并释放截图纹理。
     *
     * <p>本实现做两件事：{@code initialJoin = true;} 与 {@code clearCapturedTexture();}。</p>
     */
    public static void onDisconnect()
    {
        initialJoin = true;
        clearCapturedTexture();
    }

    // ------------------------------------------------------------------
    // 截图纹理管理
    // ------------------------------------------------------------------

    /**
     * 异步抓取主渲染目标的当前画面，注册成一张动态纹理，供桥接界面当背景贴。
     *
     * <p>等效写法（{@code 2.3.3} {@code CapturedFrame.java:19-26}）：</p>
     *
     * <pre>
     * public static void captureLastFrame() {
     *     // I'm fairly sure this isn't the best way to do this, but it's the only way I know how to do
     *     final Minecraft client = Minecraft.getInstance();
     *     Screenshot.takeScreenshot(client.getMainRenderTarget(), nativeImage -&gt; {
     *         client.getTextureManager().register(CapturedFrame.CAPTURED_FRAME_ID, new DynamicTexture(null, nativeImage));
     *     });
     * }
     * </pre>
     *
     * <p>{@code javap} 核对：1.21.11 的
     * {@code net.minecraft.client.Screenshot} 有
     * {@code public static void takeScreenshot(com.mojang.blaze3d.pipeline.RenderTarget, java.util.function.Consumer&lt;com.mojang.blaze3d.platform.NativeImage&gt;)}，
     * {@code net.minecraft.client.renderer.texture.DynamicTexture} 有
     * {@code public DynamicTexture(java.util.function.Supplier&lt;java.lang.String&gt;, com.mojang.blaze3d.platform.NativeImage)}
     * —— 传 {@code null} 走的是「不命名」的那条构造，与既有口径一致。</p>
     *
     * <p>本实现加了开关短路与 {@code try/catch}：抓帧纯属锦上添花，
     * 失败了（比如渲染目标还没就绪）也只应记一条日志，绝不能让玩家崩游戏。</p>
     */
    public static void captureLastFrame()
    {
        if (isFrameCaptureEnabled() == false)
        {
            return;
        }

        final Minecraft client = Minecraft.getInstance();

        try
        {
            Screenshot.takeScreenshot(client.getMainRenderTarget(), nativeImage ->
                    client.getTextureManager().register(CAPTURED_FRAME_ID, new DynamicTexture(null, nativeImage)));
        }
        catch (Exception e)
        {
            XtweakLog.warn("强制关闭加载屏幕", "抓取上一帧画面", "截图失败，重配置界面将回退为原版背景（功能其余部分照常）", e);
        }
    }

    /**
     * 释放截图纹理（断开连接时调用）。
     */
    public static void clearCapturedTexture()
    {
        try
        {
            Minecraft.getInstance().getTextureManager().release(CAPTURED_FRAME_ID);
        }
        catch (Exception e)
        {
            XtweakLog.warn("强制关闭加载屏幕", "释放截图纹理", "释放桥接界面用的截图纹理失败（断开连接时调用）", e);
        }
    }

    /**
     * 桥接界面要贴的纹理 ID。
     */
    public static Identifier getCapturedFrameId()
    {
        return CAPTURED_FRAME_ID;
    }
}
