package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.EyeStrongholdTracker;
import net.minecraft.client.Minecraft;

/**
 * 末影之眼定位要塞 —— <b>客户端 tick 采集钩子</b>（需求 #18）。
 *
 * <h2>为什么单独开一个 mixin，而不是复用 {@code MinecraftTickMixin}</h2>
 * <p>工程的 {@code MinecraftTickMixin} 已经在 {@code Minecraft.tick()} 的 TAIL 上
 * 挂了「收割自动换种子」的补种刻（见该文件注释）。本功能是<b>另外一个功能</b>，
 * 按本工程「一个功能一套注入、互不影响」的约定单独成类：
 * <b>Mixin 允许同一个方法被多个 mixin 类各自注入</b>（注入是按
 * {@code (owner mixin, 目标方法, 注入点, 回调)} 独立登记、按优先级排序执行的），
 * 两者互不干扰，也不存在「谁覆盖谁」。</p>
 *
 * <h2>注入点为什么用 TAIL 而不是 {@code target=}</h2>
 * <p>{@code Minecraft.tick()} 是 <b>无参 void</b>（javap 实测
 * {@code public void tick();}），签名唯一、不存在重载歧义，
 * 所以 {@code method = "tick"} 在 {@code defaultRequire: 1} 下不会撞多候选。
 * {@code @At("TAIL")} 只锚定「方法出口」，<b>不需要写任何
 * {@code target = "Lnet/minecraft/..."} 字符串</b> ——
 * 那种写法会被 Loom 二次重映射成 {@code LLnet/minecraft/...} 导致启动即崩
 * （本工程踩过）。</p>
 *
 * <h2>遍历实体为什么安全</h2>
 * <p>在 TAIL 上，原版这一 tick 的实体更新已经全部跑完，
 * 我们只是<b>读</b> {@code entitiesForRendering()} 与实体的
 * {@code getX()/getZ()/getDeltaMovement()}，不改任何状态、不发包。</p>
 *
 * <p>客户端专用：登记在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 专用服务端不会加载本类，也不会有任何引用原版客户端类的问题。</p>
 */
@Mixin(Minecraft.class)
public abstract class EyeStrongholdTickMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$eyeStrongholdTick(CallbackInfo ci)
    {
        EyeStrongholdTracker.onClientTick();
    }
}
