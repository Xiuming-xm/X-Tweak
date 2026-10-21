package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.Entity;

/**
 * 「鞘翅弹跳」专用的 {@code Entity} 访问器（2026-10-17 新增）——
 * 把 {@code Entity.setSharedFlag(int, boolean)} 打开成 public，用来在落地弹起后
 * <b>重新把共享标志 7（滑翔）置回 true</b>。
 *
 * <h2>1. 为什么不能直接 @Shadow</h2>
 *
 * <p>上一轮在 {@code ElytraBounceMixin}（靶子 {@code LivingEntity}）里写过
 * {@code @Shadow protected abstract void setSharedFlag(int, boolean);}，运行期直接崩：</p>
 *
 * <pre>
 * InvalidMixinException: @Shadow method setSharedFlag in ...ElytraBounceMixin
 *     was not located in the target class net.minecraft.world.entity.LivingEntity
 * </pre>
 *
 * <p><b>根因</b>：{@code @Shadow} 只认「<b>声明在靶类自己身上</b>」的成员；这个方法声明在父类
 * {@code Entity} 上（javap 实测 {@code protected void setSharedFlag(int, boolean);} 属于
 * {@code net.minecraft.world.entity.Entity}）。本工程无 refmap，跨类 {@code @Shadow}
 * 也不会被 remap 改写，所以它既找不到方法、又不会重试父类 —— 启动即崩。
 * 需要父类成员的<b>正确姿势</b>就是用 {@code @Invoker} / {@code @Accessor} 接口 mixin
 * 打在<b>声明它的那个类</b>上（与 {@code StackedBarsGuiAccessor} 同一写法）。</p>
 *
 * <h2>2. 为什么一个普通抽象方法都不能有</h2>
 *
 * <p>本接口的靶子 {@code Entity} 是 <b>class</b>。Mixin 只有在「接口 mixin 的成员全部是
 * accessor 家族注解」时才把它判成 {@code SubType.Accessor}（允许 class 靶子）；
 * 一旦掺进普通抽象方法就退化成 {@code SubType.Interface}，而它的 {@code validateTarget}
 * 要求靶子必须是 interface ⇒ 启动即崩
 * （{@code InvalidMixinException: @Mixin target type mismatch ... is not an interface}）。
 * 新增成员时务必带 {@code @Invoker} / {@code @Accessor}。</p>
 *
 * <h2>3. javap 证据（1.21.11 官方映射）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged …jar&gt; net.minecraft.world.entity.Entity
 *   → public class net.minecraft.world.entity.Entity {
 *       protected boolean getSharedFlag(int);
 *       protected void setSharedFlag(int, boolean);      // ← 本访问器打开的就是它
 * </pre>
 *
 * <p>字节码（{@code javap -p -c}）里它是 {@code entityData.set(DATA_SHARED_FLAGS_ID, …)}，
 * 纯本地同步数据写入，不发包 —— 所以只影响客户端本地实体的滑翔标志，
 * 服务端该要靠服务端自己算（见 {@code feature.ElytraBounce} 第 4 节的诚实交代）。</p>
 *
 * <h2>4. @Invoker 的字符串会被 remap 就地改写</h2>
 *
 * <p>{@code "setSharedFlag"} 在 {@code :fabric:remapJar} 时会被改写成 intermediary 名
 * （与 {@code StackedBarsGuiAccessor} 的 {@code "renderFood"} / {@code "renderAirBubbles"}
 * 同一机制），所以产物里不会有 Mojang 名残留。</p>
 */
@Mixin(Entity.class)
public interface ElytraBounceEntityAccessor
{
    /**
     * 打开 {@code Entity.setSharedFlag(int, boolean)}。
     *
     * @param flag  标志位下标（鞘翅滑翔是 <b>7</b>）
     * @param value 要写入的布尔值
     */
    @Invoker("setSharedFlag")
    void xtweak$setSharedFlag(int flag, boolean value);
}
