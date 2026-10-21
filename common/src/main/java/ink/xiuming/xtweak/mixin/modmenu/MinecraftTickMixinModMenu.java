package ink.xiuming.xtweak.mixin.modmenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ModListScrollMemoryFeature;
import net.minecraft.client.Minecraft;

/**
 * 模组列表记忆 —— 客户端 tick 钩子，用于把「脏了但还没落盘」的记忆状态刷进配置文件。
 *
 * <p><b>核对基准</b>：{@code net.minecraft.client.Minecraft#tick()V}（原版方法，1.21.11 存在）。</p>
 *
 * <p><b>remap 规则</b>：整个类 {@code remap = true}（默认）—— {@code tick} 是原版方法，
 * 构建后会变成 {@code method_xxxxx}。</p>
 *
 * <p><b>为什么单独开一个 mixin 而不是复用已有的
 * {@code ink.xiuming.xtweak.mixin.MinecraftTickMixin}</b>：那支在
 * {@code xtweak-common.mixins.json} 里，{@code required = true}，属于「没装 ModMenu 也要加载」
 * 的公共基础；本钩子只在装了 ModMenu 时才有意义，放进
 * {@code xtweak-modmenu.mixins.json}（{@code required = false}）更贴合「ModMenu 是可选依赖」
 * 的约束。</p>
 *
 * <p>对照：{@code 模组列表记忆.onClientShutdown}
 * （{@code common/.../模组列表记忆.java:53-57}）只在退出时存一次；
 * X-Tweak 这边改成「改动后限频（2s）+ 离开模组列表立即刷」，所以需要一个 tick 钩子。</p>
 */
@Mixin(Minecraft.class)
public abstract class MinecraftTickMixinModMenu
{
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void xtweak$modListScrollMemoryTick(CallbackInfo ci)
    {
        ModListScrollMemoryFeature.onClientTick();
    }
}
