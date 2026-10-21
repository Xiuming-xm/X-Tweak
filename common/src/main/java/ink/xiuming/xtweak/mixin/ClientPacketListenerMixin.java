package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ArmorSlotSwap;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;

/**
 * 命令无需确认（1.21.11 分支）。
 *
 * <pre>
 * &#64;Inject(method = "verifyCommand", at = &#64;At("RETURN"), cancellable = true)
 * private void xtweak$policyAdjust(String command, CallbackInfoReturnable&lt;Enum&lt;?&gt;&gt; cir) {
 *     var ret = cir.getReturnValue();
 *     if (!(ret instanceof Enum&lt;?&gt; e)) return;
 *
 *     String name = e.name();
 *     if ("SIGNATURE_REQUIRED".equals(name)) return;      // 保持安全：需要签名的命令不绕过
 *
 *     boolean bypass = switch (cfg.mode) {
 *         case OFF -&gt; true;
 *         case DANGEROUS_ONLY -&gt; !cfg.matchesAny(command, cfg.confirm);
 *         case SAFE_LIST_ONLY -&gt; cfg.matchesAny(command, cfg.bypass);
 *         default -&gt; false;
 *     };
 *
 *     String desired = bypass ? "NO_ISSUES" : "PERMISSIONS_REQUIRED";
 *     if (!name.equals(desired)) cir.setReturnValue(Enum.valueOf((Class) e.getDeclaringClass(), desired));
 * }
 * </pre>
 *
 * <p>X-Tweak 里简化成“开关开启就把确认里最严的那档降成 NO_ISSUES”，
 * 但 <b>同样保留 SIGNATURE_REQUIRED 不动</b>，避免绕过需要签名的命令校验。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin
{
    /**
     * ⚠️ <b>这里必须保持 {@code @Inject(RETURN)+setReturnValue}，不能迁 {@code @ModifyReturnValue}</b>：
     * {@code verifyCommand} 的返回类型是<b>包私有</b>的嵌套枚举
     * {@code ClientPacketListener.CommandCheckResult}（javap：{@code final class class_634$class_11503}，
     * 无 {@code public}），mixin 类在别的包里命名不到它。
     * {@code @ModifyReturnValue} 要求回调的形参与返回值是<b>精确类型</b>
     * （实测 2026-10-20 18:54 用 {@code Enum<?>} 启动即崩：
     * {@code Found unexpected return type java.lang.Enum, expected ...$CommandCheckResult}），
     * 而 Mixin 原生 {@code CallbackInfoReturnable<Enum<?>>} 的泛型校验是擦除后的，能正常工作。
     */
    @Inject(method = "verifyCommand", at = @At("RETURN"), cancellable = true)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void xtweak$noCommandConfirm(String command, CallbackInfoReturnable<Enum<?>> cir)
    {
        if (XTweakConfigs.Features.NO_COMMAND_CONFIRM.getBooleanValue() == false)
        {
            return;
        }

        Enum<?> result = cir.getReturnValue();

        if (result == null)
        {
            return;
        }

        String name = result.name();

        if ("SIGNATURE_REQUIRED".equals(name) || "NO_ISSUES".equals(name))
        {
            return;
        }

        cir.setReturnValue(Enum.valueOf((Class) result.getDeclaringClass(), "NO_ISSUES"));
    }

    // ==================================================================
    // D-5：换甲包层仪表（只读、只打日志，不取消任何包、不改任何状态）
    //
    // ArmorSlotSwap 每次点击后开一个 300ms 的观察窗口；这里把服务端回来的
    //   · ClientboundContainerSetContentPacket（整份重推 = 服务端 stateId 与包里的不同）
    //   · ClientboundContainerSetSlotPacket   （单槽增量 = 服务端的 doClick 结果）
    // 交给它打成 [包] 日志。只在窗口开启时工作，平时零开销。
    // ==================================================================

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void xtweak$probeContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci)
    {
        ArmorSlotSwap.onServerContentPacket(packet.containerId(), packet.stateId(), packet.items());
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void xtweak$probeContainerSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci)
    {
        ArmorSlotSwap.onServerSlotPacket(packet.getContainerId(), packet.getStateId(),
                packet.getSlot(), packet.getItem());
    }
}
