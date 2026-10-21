package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.FarmAutomationController;
import net.minecraft.client.Minecraft;

/**
 * 常见的客户端 tick 钩子（需求 #16）。
 *
 * <h2>为什么需要这个注入点</h2>
 *
 * <p>常见的四类模式（农夫 / 除草 / 喂食 / 钓鱼）都是「每个客户端 tick 扫一次、
 * 该动手就动手」的模型。本工程不把 Fabric API 当依赖
 * （{@code 元数据} 里只写了 recommends），所以不能用
 * {@code ClientTickEvents.END_CLIENT_TICK}；而 malilib 的
 * {@code TickHandler} 又需要在某个初始化时机注册，本功能的写入范围里没有合适的
 * 初始化钩子（{@code XTweak.java} / {@code XTweakConfigHandler} 都不可改）。
 * 直接注入原版 {@code Minecraft.tick()} 是最省事也最稳的做法
 * —— 与已有的 {@code MinecraftTickMixin}（客户端收割的补种第二刻）用的是同一个方法。</p>
 *
 * <h2>javap 证据（1.21.11 官方映射）</h2>
 *
 * <pre>
 * javap -p -classpath &lt;minecraft-merged-1.21.11-...-v2.jar&gt; net.minecraft.client.Minecraft
 *   public void tick();                 ← 目标，全类里 "tick" 这个名字只有这一个无参方法
 *   private void runTick(boolean);      ← 名字不同，不会撞候选
 * </pre>
 *
 * <p><b>为什么用 {@code @At("TAIL")} 而不是 {@code @At(target=...)}</b>：</p>
 * <ol>
 *   <li>{@code TAIL} 没有 target 字符串，天然不会踩到「Loom 把
 *       {@code Lnet/minecraft/<Mojang名>} 重映射成 {@code LLnet/minecraft/...} → 启动崩」那个坑
 *       （本工程实际踩过）。</li>
 *   <li>{@code Minecraft.tick()} 里只有一处 {@code return}（方法末尾），
 *       所以 {@code TAIL} 的候选数 = 1，在 {@code defaultRequire: 1} 下不会
 *       「撞多候选」而启动崩。</li>
 *   <li>放在 {@code TAIL} 是因为这一刻要等玩家 tick、
 *       {@code MultiPlayerGameMode.tick()}（里面有 {@code ensureHasSentCarriedItem}）
 *       都跑完之后再动手 —— 这样「换选中槽 → 立刻动作」的包序才是稳的。</li>
 * </ol>
 *
 * <p><b>目标 {@code Minecraft} 是 class（不是 interface）</b>，所以本 mixin 也写成 class
 * （本工程硬约束：目标是 interface 时 mixin 必须写成 interface）。</p>
 *
 * <p><b>纯客户端</b>：{@code Minecraft} 本身只在客户端存在，服务端不会加载这个 mixin 类；
 * 注入体只调用 {@link FarmAutomationController#onClientTick()}，里面所有动作都是原版客户端 API。</p>
 */
@Mixin(Minecraft.class)
public abstract class FarmAutomationTickMixin
{
    @Inject(method = "tick", at = @At("TAIL"))
    private void xtweak$farmAutomationTick(CallbackInfo ci)
    {
        FarmAutomationController.onClientTick();
    }
}
