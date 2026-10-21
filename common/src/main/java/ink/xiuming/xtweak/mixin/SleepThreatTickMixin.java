package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.Minecraft;

/**
 * 「高亮影响你睡觉的怪物」的<b>每 tick 记账</b>注入点（需求 #1 改版后已不再是「扫描」）。
 *
 * <h2>这里为什么还留着一个 tick 钩子（需求原话是「不要持续扫描」）</h2>
 *
 * <p>要区分两件事：</p>
 * <ul>
 *   <li><b>持续扫描</b>（旧版，已删除）：每 tick 重新
 *       {@code getEntitiesOfClass(Monster.class, AABB)} 重算名单 —— 名单会跟着怪物
 *       走动实时变化，高亮在「这次能睡成」的时候也亮着。这正是用户点名的「持续高亮」。</li>
 *   <li><b>每 tick 记账</b>（现在这个）：只做两件 O(1) 的事 ——
 *       ① {@code Minecraft.level} 实例换了（换世界 / 退世界）就丢掉旧名单，
 *       ② 快照到期就清空名单。{@link SleepMonsterHighlight#onClientTick()} 里
 *       <b>一行实体查询都没有</b>，名单只可能由
 *       {@link SleepMonsterHighlight#onChatMessage(net.minecraft.network.chat.Component)}
 *       在「睡不着」那条消息到达时写一次。</li>
 * </ul>
 *
 * <p>留着它的理由：高亮必须在时长用完时<b>自动熄灭</b>，而不能等下一次渲染自己发现
 * （渲染侧确实也会判到期，见 {@code isActive()}，所以它只是一层保险 / 记账），
 * 以及「换世界立刻丢掉上一局的实体强引用」这一条必须在 tick 上做，
 * 渲染侧看到的世界实例可能是新世界而名单还指向旧世界。</p>
 *
 * <h2>靶子确认（javap -p -c，1.21.11 官方映射）</h2>
 *
 * <p>{@code net.minecraft.client.Minecraft} 的类声明是
 * {@code public class ... extends ReentrantBlockableEventLoop&lt;Runnable&gt; implements WindowEventHandler}
 * —— 是 <b>class</b>（不是 interface），所以本 mixin 写成 {@code abstract class}。</p>
 *
 * <p>{@code javap -p -c net.minecraft.client.Minecraft} 里<b>名为 {@code tick} 的方法只有 1 个</b>：
 * {@code public void tick();}（无重载），所以在 {@code defaultRequire: 1} 下
 * {@code method = "tick"} 唯一命中，<b>不需要 ordinal</b>。</p>
 *
 * <p>注入类型只写 {@code @At("HEAD")} —— <b>没有任何 {@code @At(target = "Lnet/minecraft/...")} 字符串</b>，
 * 不会踩 Loom 把 {@code Lnet/minecraft/...} 重映射成 {@code LLnet/minecraft/...} 的坑。</p>
 *
 * <p>判定与渲染逻辑都在 {@link SleepMonsterHighlight}（{@code feature/} 包）。</p>
 */
@Mixin(Minecraft.class)
public abstract class SleepThreatTickMixin
{
    @Inject(method = "tick", at = @At("HEAD"))
    private void xtweak$sleepMonsterTick(CallbackInfo ci)
    {
        SleepMonsterHighlight.onClientTick();
    }
}
