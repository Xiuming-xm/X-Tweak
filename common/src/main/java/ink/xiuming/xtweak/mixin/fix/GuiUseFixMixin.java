package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.fix.GuiUseFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * <b>「GUI 持续使用修复」的靶点</b>：{@code Minecraft.setScreen(Screen)}。
 *
 * <ul>
 *   <li><b>HEAD</b>：若新界面属于白名单（容器界面/暂停菜单），先把使用键
 *       {@code clickCount} 清零 —— 防的是"开背包与起手使用物品同帧入队"（MC-306119）；</li>
 *   <li><b>TAIL</b>：界面已经切过去之后，若玩家还在 {@code isUsingItem()}，
 *       调 {@code releaseUsingItem()} 真正结束使用（MC-306119 的后半段、MC-306147 的暂停场景）。</li>
 * </ul>
 *
 * <p>为什么注入 {@code setScreen} 而不是去改 {@code ToggleKeyMapping.release()}：
 * 后者是"按键释放"的通用路径，改它会影响所有键与所有界面（任务书也点名
 * {@code KeyMapping.releaseAll()} 会把移动键一起松开的坑）。{@code setScreen} 才是
 * "界面打开"这个事件本身，配合窄白名单语义最干净。</p>
 *
 * <p>与现有注入的关系：{@code KeybindRepeatFixKeybindsMixin} / {@code HoldToDropFixMixin}
 * 打在 {@code handleKeybinds} 上、{@code TeleportFadePacketMixin} 打在
 * {@code ClientPacketListener} 上，本类打在 {@code Minecraft.setScreen}，互不重叠。</p>
 */
@Mixin(Minecraft.class)
public abstract class GuiUseFixMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void xtweak$guiUseFixHead(Screen screen, CallbackInfo ci)
    {
        if (GuiUseFix.shouldClearQueuedUse() && GuiUseFix.isAffectedScreen(screen))
        {
            GuiUseFix.clearQueuedUse((Minecraft) (Object) this);
        }
    }

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void xtweak$guiUseFixReturn(Screen screen, CallbackInfo ci)
    {
        if (GuiUseFix.shouldReleaseUsing() && GuiUseFix.isAffectedScreen(screen))
        {
            GuiUseFix.releaseUsing((Minecraft) (Object) this);
        }
    }
}