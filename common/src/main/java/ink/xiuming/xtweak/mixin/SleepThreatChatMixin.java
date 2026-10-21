package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;

/**
 * 「高亮影响你睡觉的怪物」的<b>瞬时触发点</b>（需求 #1 改版）。
 *
 * <p>靶子是「玩家右键床但没能睡成」这件事<b>在客户端唯一可观察的信号</b>：
 * 服务端 {@code BedBlock.useWithoutItem} 里 {@code Player.startSleepInBed(...)}
 * 返回 {@code Either.left(NOT_SAFE)} 之后，{@code Either.ifLeft(...)} 会调
 * {@code Player.displayClientMessage(problem.message(), true)}，而
 * {@code Player$BedSleepingProblem.NOT_SAFE} 的文本就是
 * {@code Component.translatable("block.minecraft.bed.not_safe")}。
 * 这条消息经 {@code ClientboundSystemChatPacket} 到客户端，
 * 最终落到 {@code Minecraft.getChatListener().handleSystemMessage(Component, boolean)}。</p>
 *
 * <h2>为什么不是别的候选（javap 实测，1.21.11 官方映射）</h2>
 *
 * <ul>
 *   
 *   <li><b>{@code LocalPlayer.startSleepInBed} 的返回值在客户端永远拿不到</b>：
 *       {@code BedBlock.useWithoutItem} 的前三条指令就是
 *       {@code Level.isClientSide() → ifeq 11 → getstatic InteractionResult.SUCCESS_SERVER → areturn}
 *       —— 客户端<b>直接早退</b>，压根不会走到 {@code Player.startSleepInBed}。
 *       那段判定只发生在服务端（而且真判定在 {@code ServerPlayer} 的覆写里，
 *       客户端连 {@code ServerLevel} 都没有）。</li>
 *   <li>聊天消息这条路<b>不依赖语言</b>（{@code SleepMonsterHighlight.onChatMessage}
 *       读的是 {@code TranslatableContents.getKey()}，不是渲染后的字符串）、
 *       <b>不依赖服务端类型</b>（只要服务端走原版那条 {@code BedBlock} 路径）。</li>
 * </ul>
 *
 * <h2>靶子确认</h2>
 *
 * <ul>
 *   <li>{@code net.minecraft.client.multiplayer.chat.ChatListener} 的类声明是
 *       {@code public class ...} —— <b>class</b>（不是 interface），所以本 mixin 写成
 *       {@code abstract class}。</li>
 *   <li>{@code javap -p} 里名为 {@code handleSystemMessage} 的方法<b>只有 1 个</b>：
 *       {@code public void handleSystemMessage(net.minecraft.network.chat.Component, boolean);}
 *       —— {@code defaultRequire: 1} 下唯一命中，<b>不需要 ordinal</b>。
 *       这里仍然把<b>完整描述符</b>写进 {@code method} 里（本项目硬约束 2 的要求），
 *       免得以后原版加重载时匹配到别的方法。</li>
 *   <li>靶子方法是 {@code void}，所以回调收 {@code CallbackInfo}（硬约束 2）。</li>
 *   <li>注入类型只写 {@code @At("HEAD")} —— <b>没有任何
 *       {@code target = "Lnet/minecraft/..."}</b>（硬约束 4）。</li>
 *   <li>{@code handleSystemMessage} 由 {@code ClientPacketListener.handleSystemChat:12-30}
 *       在客户端主线程上调用（那之前有
 *       {@code PacketUtils.ensureRunningOnSameThread}），所以回调里读
 *       {@code Minecraft.level / player} 是线程安全的。</li>
 * </ul>
 *
 * <p>判定与扫描逻辑在 {@link SleepMonsterHighlight#onChatMessage(Component)}（{@code feature/} 包）。</p>
 */
@Mixin(ChatListener.class)
public abstract class SleepThreatChatMixin
{
    @Inject(
            method = "handleSystemMessage(Lnet/minecraft/network/chat/Component;Z)V",
            at = @At("HEAD"))
    private void xtweak$sleepMonsterChatTrigger(Component message, boolean overlay, CallbackInfo ci)
    {
        SleepMonsterHighlight.onChatMessage(message);
    }
}
