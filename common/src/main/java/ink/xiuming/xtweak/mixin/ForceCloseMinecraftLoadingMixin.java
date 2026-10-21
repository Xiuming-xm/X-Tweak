package ink.xiuming.xtweak.mixin;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SkipLoadingReconfigBridgeScreen;
import ink.xiuming.xtweak.feature.SkipLoadingScreenManager;
import ink.xiuming.xtweak.feature.SkipLoadingTitleBridgeScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * 在 {@code Minecraft.setScreen} 入口替换两个「实现细节界面」，并维护截图缓存的抓取/释放时机
 * （较早版本
 * 的 {@code mixin/MinecraftMixin.java}）。
 *
 * <h2>目标类型确认（血泪教训 #1）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-3e23b60c67-1.21.11-loom.mappings...jar&gt; net.minecraft.client.Minecraft
 *
 * public class net.minecraft.client.Minecraft
 *         extends net.minecraft.util.thread.ReentrantBlockableEventLoop&lt;java.lang.Runnable&gt;
 *         implements com.mojang.blaze3d.platform.WindowEventHandler      &lt;-- <b>是 class，不是 interface</b>
 *   public void setScreen(net.minecraft.client.gui.screens.Screen);
 *   public void clearClientLevel(net.minecraft.client.gui.screens.Screen);
 *   public void disconnect(net.minecraft.client.gui.screens.Screen, boolean);
 *   public void disconnect(net.minecraft.client.gui.screens.Screen, boolean, boolean);
 *   public net.minecraft.client.multiplayer.ClientPacketListener getConnection();
 * </pre>
 *
 * <p>注意 {@code disconnect} 有<b>两个重载</b>，所以注入 3 必须写完整描述符
 * {@code disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V}
 * —— 只写 {@code "disconnect"} 会因为歧义而报错。</p>
 *
 * <h2>注入点表</h2>
 *
 *
 * <h2>为什么 {@code ServerReconfigScreen} 用 {@code ClientPacketListener.getConnection()} 是安全的</h2>
 *
 * <p>{@code javap} 核对：{@code ClientCommonPacketListenerImpl} 里
 * {@code protected final Connection connection;} 是 {@code protected}，
 * 但子类 {@code ClientPacketListener} 上有一个<b>公开</b>的
 * {@code public net.minecraft.network.Connection getConnection()}
 * （{@code ClientPacketListener} 自身声明的）。所以混入 {@code Minecraft} 后
 * {@code this.getConnection().getConnection()} 全程走公开 API，<b>不需要 access widener</b>。</p>
 *
 * <p>另外，只有在 {@code screen instanceof ServerReconfigScreen} 时才会去调它，
 * 而那个时刻 {@code Minecraft.getConnection()} 必然是当前这个连接，
 * 不会 NPE。</p>
 *
 * <h2>关闭开关时的行为</h2>
 *
 * <p>注入 1 直接返回原 {@code screen}，注入 2 先查
 * {@link SkipLoadingScreenManager#isFrameCaptureEnabled()} 再抓帧
 * （关开关时连截图都不抓，一点开销都不留），注入 3 无条件调用
 * {@link SkipLoadingScreenManager#onDisconnect()}，而后者内部
 * 的复位与释放都是幂等且无害的。</p>
 */
@Mixin(Minecraft.class)
public abstract class ForceCloseMinecraftLoadingMixin
{
    /** 原版 {@code public ClientPacketListener getConnection();} */
    @Shadow
    @Nullable
    public abstract ClientPacketListener getConnection();

    /**
     * 注入点 1：把两个「实现细节界面」换成桥接界面。
     *
     * <p>做法是把两个「实现细节界面」在 {@code setScreen} 的参数上替换掉：</p>
     *
     * <pre>
     * &#64;ModifyVariable(at = &#64;At("HEAD"), method = "setScreen", ordinal = 0, argsOnly = true)
     * public Screen setScreen(final Screen screen) {
     *     if (screen instanceof ServerReconfigScreen) {
     *         return new ReconfigBridgeScreen(this.getConnection().getConnection());
     *     } else if (screen instanceof TitleScreen) {
     *         return new TitleBridgeScreen();
     *     }
     *     return screen;
     * }
     * </pre>
     *
     * <p>本实现只在前面补开关判断。注意 {@code @ModifyVariable} 是
     * <b>普通 Mixin</b> 的能力（不是 MixinExtras），所以本工程 common 子项目没有
     * MixinExtras 也能用。</p>
     */
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen xtweak$replaceLoadingScreens(Screen screen)
    {
        if (SkipLoadingScreenManager.shouldHideReconfigScreen()
                && screen instanceof ServerReconfigScreen)
        {
            ClientPacketListener listener = this.getConnection();

            if (listener != null)
            {
                return new SkipLoadingReconfigBridgeScreen(listener.getConnection());
            }

            // 拿不到连接就保持原版界面，绝不因为拿不到连接而崩
            return screen;
        }

        if (SkipLoadingScreenManager.shouldHideTitleScreenFade()
                && screen instanceof TitleScreen)
        {
            return new SkipLoadingTitleBridgeScreen();
        }

        return screen;
    }

    /**
     * 注入点 2：离开当前关卡前抓一帧，供重配置桥接界面当背景。
     *
     * <p>在离开当前关卡前抓一帧，供重配置桥接界面当背景。</p>
     */
    @Inject(method = "clearClientLevel", at = @At("HEAD"))
    private void xtweak$captureFrameOnLevelClear(Screen screen, CallbackInfo ci)
    {
        SkipLoadingScreenManager.captureLastFrame();
    }

    /**
     * 注入点 3：断开连接时复位状态并释放截图纹理。
     *
     * <p>必须用完整描述符 —— {@code Minecraft} 上 {@code disconnect} 有两个重载。</p>
     */
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void xtweak$resetOnDisconnect(Screen screen, boolean saving, boolean showProgress, CallbackInfo ci)
    {
        SkipLoadingScreenManager.onDisconnect();
    }
}
