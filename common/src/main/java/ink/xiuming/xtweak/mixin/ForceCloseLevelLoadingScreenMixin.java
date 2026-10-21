package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;

/**
 * 隐藏<b>世界加载界面</b>（「加载地形中」/ {@code LevelLoadingScreen}）
 * （较早版本
 * 的 {@code mixin/关卡加载界面相关实现.java}）。
 *
 * <h2>目标类型确认（血泪教训 #1）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-3e23b60c67-1.21.11-loom.mappings...jar&gt; \
 *     net.minecraft.client.gui.screens.LevelLoadingScreen
 *
 * public class net.minecraft.client.gui.screens.LevelLoadingScreen
 *         extends net.minecraft.client.gui.screens.Screen          &lt;-- <b>是 class，不是 interface</b>
 *   private net.minecraft.client.multiplayer.LevelLoadTracker loadTracker;
 *   private net.minecraft.client.gui.screens.LevelLoadingScreen$Reason reason;
 *   public void render(net.minecraft.client.gui.GuiGraphics, int, int, float);
 *   public void renderBackground(net.minecraft.client.gui.GuiGraphics, int, int, float);
 *   public void onClose();
 * </pre>
 *
 * <p>三个目标方法都是 {@code public} 非 final，本 mixin 写成 {@code abstract class}，类型匹配。</p>
 *
 * <h2>这个界面什么时候出现，为什么能「强制关掉」</h2>
 *
 * <p>1.21.11 里它是 {@code Screen} 子类，构造参数是
 * {@code (LevelLoadTracker, LevelLoadingScreen.Reason)}。它<b>不是</b>靠轮询关卡数据决定
 * 何时消失，而是自己被 {@code Minecraft.setScreen(...)} 换掉；换掉的条件在
 * {@code LevelLoadTracker} 里（含 {@code LEVEL_LOAD_CLOSE_DELAY_MS} 与
 * {@code CLIENT_WAIT_TIMEOUT_MS}）。</p>
 *
 * <p>本 mixin <b>不提前结束任何加载</b>，只是在「已经不是首次进入世界」时让这个界面
 * <b>什么都不画</b>（{@code render} 与 {@code renderBackground} 都 cancel），
 * 界面的生命周期、{@code tick}、数据加载全部照原样继续跑。</p>
 *
 * <h2>注入点表</h2>
 *
 *
 * <p>注入 1 / 2 必须<b>同时</b>做。{@code javap} 实测
 * {@code LevelLoadingScreen.renderBackground} 会先按字段 {@code reason} 分派：</p>
 *
 * <pre>
 * public void renderBackground(GuiGraphics, int, int, float):
 *     0: aload_0
 *     1: getfield  #59   // Field reason:Lnet/minecraft/client/gui/screens/LevelLoadingScreen$Reason;
 *     4: invokevirtual #258 // Method LevelLoadingScreen$Reason.ordinal:()I
 *     7: tableswitch   { // 0 to 2
 *                  0: 52      // -&gt; 泥土/石头那一档
 *                  1: 76      // -&gt; 另一档
 *                  2: 32      // -&gt; renderPanorama(GuiGraphics, float)  &lt;-- 全景图背景
 *            default: 148
 *         }
 * </pre>
 *
 * <p>也就是说背景不归 {@code render} 管，只 cancel {@code render} 的话
 * 会剩下这一层原版背景（甚至一张全景图），结果就是「内容没了但背景还在」的半吊子效果。</p>
 *
 * <h2>安全性：这一条是本功能自己标注为有风险的选项</h2>
 *
 * <p>把它做出来之前必须写清楚的风险是：</p>
 *
 * <pre>
 * 网络慢、或世界切换后服务端还在慢慢加载区块时，
 * 你会短暂地（纯视觉上）看到自己脚下没有区块，像是掉出了世界。
 * </pre>
 *
 * <p>原因：原版<b>故意</b>让这个界面盖住「区块还没到」的空窗期。界面一没，
 * 你会先看到自己脚下没有区块 —— 纯客户端视觉现象，服务端位置与碰撞判定不受影响，
 * 但看上去像在坠落。因此本实现把这一条做成<b>默认关闭</b>的子开关
 * （{@code skipLoadingScreenWorldSwitch}），并且在
 * {@code initialJoin == false} 时才生效（首次进入世界一律保留原版界面）。</p>
 *
 * <p>本 mixin 注册在 {@code fabric/src/main/resources/xtweak-common.mixins.json} 的 {@code client}
 * 数组里，专用服务端不会加载。</p>
 */
@Mixin(LevelLoadingScreen.class)
public abstract class ForceCloseLevelLoadingScreenMixin
{
    /**
     * 注入点 1：隐藏界面主体。
     *
     * <p>{@code HEAD} + {@code cancellable} 直接短路整个 {@code render}。
     * 开关关闭或处于首次进入世界时直接放行。</p>
     */
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void xtweak$hideWorldLoadingScreen(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldHideWorldLoadingScreen()
                && SkipLoadingScreenManager.isInitialJoin() == false)
        {
            ci.cancel();
        }
    }

    /**
     * 注入点 2：隐藏界面背景。
     *
     * <p>必须连背景一起 cancel，否则会剩下原版的深色/泥土底，看起来像卡住了。</p>
     */
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void xtweak$hideWorldLoadingScreenBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (SkipLoadingScreenManager.shouldHideWorldLoadingScreen()
                && SkipLoadingScreenManager.isInitialJoin() == false)
        {
            ci.cancel();
        }
    }

    /**
     * 注入点 3：界面关闭时记下「已经进过一次世界」。
     *
     * <p>只有总开关打开时才写，关掉功能后不留副作用。</p>
     */
    @Inject(method = "onClose", at = @At("HEAD"))
    private void xtweak$markNotInitialJoin(CallbackInfo ci)
    {
        SkipLoadingScreenManager.onLevelLoadingScreenClosed();
    }
}
