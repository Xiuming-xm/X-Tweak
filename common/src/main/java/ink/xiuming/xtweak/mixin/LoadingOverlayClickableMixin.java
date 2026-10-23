package ink.xiuming.xtweak.mixin;

import java.util.Optional;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ClickableLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;

/**
 * <b>「加载时可交互」的摘遮罩点</b>：{@code LoadingOverlay.tick} 的 HEAD。
 *
 * <h2>靶子（javap 实测，1.21.11）</h2>
 *
 * <pre>
 * public class net.minecraft.client.gui.screens.LoadingOverlay extends Overlay
 *   private final Minecraft field_18217;                                  ← minecraft
 *   private final ReloadInstance field_17767;                             ← reload
 *   private final Consumer&lt;Optional&lt;Throwable&gt;&gt; field_18218;            ← onFinish
 *   public void tick()                                                    ← method_74217（来自 Overlay）
 * </pre>
 *
 * <h2>为什么在 tick 的 HEAD</h2>
 *
 * <p>原版 {@code tick()} 里就是「推进进度 + 完成后调用 {@code onFinish}」。
 * 我们在它<b>第一次跑之前</b>把遮罩摘掉，然后由 {@link ClickableLoading} 接手
 * 「等重载完成 → 调用同一个 {@code onFinish}」—— 否则那个 consumer 永远不会被调用，
 * 新的资源管理器/模型/图集会永远不生效（贴图全空）。</p>
 *
 * <p>摘掉之后主界面立刻可交互；玩家可以先进服务器，方块贴图等重载完成再出现，
 * 期间靠「常见崩溃拦截」兜底（没加载完就不渲染，不崩）。</p>
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayClickableMixin
{
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private ReloadInstance reload;

    @Shadow
    @Final
    private Consumer<Optional<Throwable>> onFinish;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void xtweak$detachForClickableLoading(CallbackInfo ci)
    {
        if (ClickableLoading.isEnabled() == false)
        {
            return;
        }

        if (ClickableLoading.begin(this.reload, this.onFinish) == false)
        {
            return;
        }

        // 摘掉遮罩：主界面立即可点，资源在后台继续重载（完成后由 ClickableLoading 收尾）。
        this.minecraft.setOverlay(null);
    }
}