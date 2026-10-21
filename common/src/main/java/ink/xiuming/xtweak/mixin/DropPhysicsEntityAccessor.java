package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 「掉落物形式 → 物理掉落物」用到的访问器：
 * 读 {@code Entity} 的 {@code stuckSpeedMultiplier}，用于「卡在蛛网 / 蜂蜜里时翻滚变慢」。
 *
 * <pre>
 * &#64;Mixin(Entity.class)
 * public interface EntityAccessor {
 *     &#64;Accessor("stuckSpeedMultiplier")
 *     Vec3 getStuckSpeedMultiplier();
 * }
 * </pre>
 *
 * <h2>注入点核对（1.21.11 官方映射 jar，javap -p）</h2>
 * <pre>
 * // net.minecraft.world.entity.Entity
 * protected net.minecraft.world.phys.Vec3 stuckSpeedMultiplier;
 * </pre>
 * <p>是 {@code protected} 字段、名字没变（Mojang 名 {@code stuckSpeedMultiplier}）。
 * {@code protected} 跨包读不到，所以用 {@code @Accessor} 生成器取。
 * 显式写上 {@code @Accessor("stuckSpeedMultiplier")}（不依赖「方法名去 get 再首字母小写」
 * 的隐式匹配），避免方法名带 {@code xtweak$} 前缀时匹配失败。</p>
 *
 * <h2>为什么带 {@code xtweak$} 前缀</h2>
 * <p>本工程 {@code @Accessor} 生成的成员统一带 {@code xtweak$} 前缀
 * （例如 {@code StackedBarsGuiAccessor}），{@code @Accessor} 的 {@code value}
 * 显式指定了字段名，所以前缀不会影响匹配，反而能在字节码里一眼认出是本 mod 加的。</p>
 *
 * <h2>为什么必须补上它</h2>
 * <p>上一版自研方案把这一条<b>丢掉了</b>（理由写在注释里：「为了不给本项目增加注入面」），
 * 于是蛛网 / 蜂蜜里掉落物照样飞快翻滚，手感不对。本工程已有 5 个 accessor mixin，
 * 再多一个 {@code @Accessor} 的类型风险极低（不涉及 {@code @At}、不涉及重映射字符串）。</p>
 */
@Mixin(Entity.class)
public interface DropPhysicsEntityAccessor
{
    /** @return 实体自身的「被卡住时的速度乘数」（蛛网 {@code Vec3(0.25,0.05,0.25)}、蜂蜜类似） */
    @Accessor("stuckSpeedMultiplier")
    Vec3 xtweak$getStuckSpeedMultiplier();
}
