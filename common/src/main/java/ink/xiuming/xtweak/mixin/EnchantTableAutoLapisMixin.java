package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.EnchantTableAutoLapis;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;

/**
 * 「附魔台自动补青金石」—— 界面钩子。
 *
 * <h2>注入点：{@code EnchantmentScreen#containerTick()V}</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11：{@code EnchantmentScreen} 覆写了
 * {@code public void containerTick()}；父类 {@code AbstractContainerScreen#tick()}
 * 在「玩家还活着、没被移除」时<b>每 tick</b>调一次 {@code containerTick()}
 * （字节码里没有 {@code % 5} 之类的节流），所以这是最合适的时机：
 * 只有附魔台界面打开时才会走到，不需要自己判断当前 screen 是什么。</p>
 *
 * <p>用 {@code @Inject(TAIL)} 而不是 {@code HEAD}：原版的 {@code containerTick}
 * 是空方法（只有 {@code return}），两种写法等价；但 TAIL 能保证以后原版往里加东西时
 * 我们的点击发生在它之后（例如它先更新书页动画），不会被它覆盖掉刚发出去的点击。</p>
 *
 * <p>纯客户端交互：只发一次「Shift + 左键」的点击包，不改世界、不改容器内容。</p>
 */
@Mixin(EnchantmentScreen.class)
public abstract class EnchantTableAutoLapisMixin
{
    @Inject(method = "containerTick", at = @At("TAIL"))
    private void xtweak$autoLapis(CallbackInfo ci)
    {
        EnchantTableAutoLapis.onContainerTick(((EnchantmentScreen) (Object) this).getMenu());
    }
}
