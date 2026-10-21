package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.opt.ForceJoinGuard;

/**
 * <b>强制进入服务器</b>（软依赖/以字符串指定靶子）：跳过 Fabric 注册表同步。
 *
 * <p>靶子：{@code net.fabricmc.fabric.impl.client.registry.sync.ClientRegistrySyncHandler.apply(...)}
 * —— Fabric API 的内部类，不能用编译期符号引用，所以用 {@code targets} 字符串 + {@code remap = false}；
 * 类不在时由 {@code OptMixinPlugin} 直接不应用本 mixin。</p>
 *
 * <p>原版（Fabric）在这里把服务端注册表映射到本地，缺失注册项时抛
 * {@code RemapException} 并拒绝进入。开关打开时取消该方法，客户端继续进服。
 * 开关关闭时什么都不做，与原版一致。</p>
 */
@Mixin(targets = "net.fabricmc.fabric.impl.client.registry.sync.ClientRegistrySyncHandler", remap = false)
public abstract class ForceJoinMixin
{
    @Inject(method = "apply", at = @At("HEAD"), cancellable = true)
    private static void xtweak$skipRegistrySync(CallbackInfo ci)
    {
        if (ForceJoinGuard.isEnabled())
        {
            ci.cancel();
        }
    }
}
