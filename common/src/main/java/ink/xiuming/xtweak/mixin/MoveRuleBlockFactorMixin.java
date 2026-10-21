package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import ink.xiuming.xtweak.feature.MovementRuleOverrides;
import net.minecraft.world.entity.Entity;

/**
 * 禁用灵魂沙减速 / 禁用蜂蜜块减速（方块速度与起跳系数那一半）——
 * 该规则的 {@code soulSandBlockSlowDownDisabled}、{@code honeyBlockSlowDownDisabled}。
 *
 * <h2>目标类型</h2>
 *
 * <p>{@code javap -p} 核对 1.21.11 官方映射 jar：
 * {@code public abstract class net.minecraft.world.entity.Entity} —— <b>是 class</b>。</p>
 *
 * <h2>实现怎么做的</h2>
 *
 * <p>本工程的目标版本是 1.21.11 + Java 21 + Mojang 官方映射。
 * 另一种做法是在 {@code Block} 类上放三个
 * {@code @ModifyReturnValue(method = "getFriction" / "getSpeedFactor" / "getJumpFactor")}，
 * 命中目标方块时返回 {@code Blocks.TNT} 的对应值。<b>那是方块级全局改写</b>：
 * {@code Block} 是单例，改了以后所有实体（含集成服务端上的生物）都会看到，
 * 只能靠一个「当前线程正在跑本地玩家 tick」的 ThreadLocal 收窄。</p>
 *
 * <h2>本实现覆盖的三个方法（1.21.11 官方映射名）</h2>
 *
 * <table border="1">
 *   <tr><th>方法</th><th>official / intermediary</th></tr>
 *   <tr><td>{@code Block#getFriction()F}</td><td>{@code g} / {@code method_9499}</td></tr>
 *   <tr><td>{@code Block#getSpeedFactor()F}</td><td>{@code i} / {@code method_23349}</td></tr>
 *   <tr><td>{@code Block#getJumpFactor()F}</td><td>{@code j} / {@code method_23350}</td></tr>
 * </table>
 *
 * <h2>1.21.11 实测数值（javap -c Blocks 的注册语句核对）</h2>
 *
 * <pre>
 * soul_sand          : Properties.of().mapColor(...).instrument(...).strength(0.5f)
 *                      .speedFactor(0.4f).sound(...).isValidSpawn(...)...   // 没有 jumpFactor
 * honey_block        : Properties.of().mapColor(...).speedFactor(0.4f).jumpFactor(0.5f)
 *                      .noOcclusion().sound(SoundType.HONEY_BLOCK)
 * slime_block        : Properties.of().mapColor(...).friction(0.8f).sound(...).noOcclusion()  // 没有 speed/jumpFactor
 * tnt                : Properties.of().mapColor(...).instabreak().sound(...).ignitedByLava()   // 三项全是默认值
 * </pre>
 *
 * <p>结论：</p>
 * <ul>
 *   
 *   <li>蜂蜜块有 {@code speedFactor(0.4f)} + {@code jumpFactor(0.5f)}，两条都要；</li>
 *   <li>{@code TNT} 的摩擦系数就是默认 0.6、速度与起跳系数就是默认 1.0，
 *       所以「钉成 TNT 的值」= 0.6f / 1.0f / 1.0f（本实现直接把速度与起跳钉成 1.0f）。</li>
 * </ul>
 *
 * <h2>本实现改在哪里 —— 只改「本地玩家这一次」</h2>
 *
 * <p>不动 {@code Block} 的全局字段，改成 {@code Entity} 自己的两个窄 getter 的 RETURN 回调：</p>
 * <ul>
 *   <li>{@code protected float getBlockSpeedFactor()}（javap 实测：只在 {@code Entity} 与
 *       {@code LivingEntity} 里声明；{@code LivingEntity} 的覆写是
 *       {@code Mth.lerp(getAttributeValue(MOVEMENT_EFFICIENCY), super.getBlockSpeedFactor(), 1.0F)}，
 *       所以本 mixin 改 {@code Entity} 的那一层就够了）；</li>
 *   <li>{@code protected float getBlockJumpFactor()}（只在 {@code Entity} 里声明）。</li>
 * </ul>
 *
 * <p>这两个方法各自把唯一一次的 {@code Block#getSpeedFactor()} / {@code Block#getJumpFactor()}
 * 调用结果读出来，判定「到底是哪一块方块在减速」后直接钉成 1.0F。
 * {@code @Inject} 是回调类注入器，与「在 {@code Block} 类上做全局改写」那一路
 * 处在完全不同的目标类与方法上，<b>既不会冲突也不会互相抵消</b>。</p>
 *
 * <p>纯客户端：{@code Entity#getBlockSpeedFactor} / {@code getBlockJumpFactor} 也会被
 * 集成服务端的 {@code ServerPlayer}、客户端的 {@code RemotePlayer} 调用，
 * 因此这里必须有 {@code instanceof LocalPlayer} 守卫（判定在
 * {@link MovementRuleOverrides#overrideSpeedFactor} 里）。</p>
 */
@Mixin(Entity.class)
public abstract class MoveRuleBlockFactorMixin
{
    /**
     * 灵魂沙 / 蜂蜜块的 {@code speedFactor} 对本机玩家按 1.0 处理。
     *
     * <p>RETURN 注入点：{@code Entity#getBlockSpeedFactor()} 有 2 个 {@code freturn}
     * （javap 偏移 41 与 70），{@code @Inject(at = @At("RETURN"))} 会在两处都挂回调，
     * 属于同一个注入点定义，不需要 ordinal。</p>
     */
    @ModifyReturnValue(method = "getBlockSpeedFactor", at = @At("RETURN"))
    private float xtweak$moveRuleNoBlockSpeedFactor(float original)
    {
        Entity self = (Entity) (Object) this;
        float replaced = MovementRuleOverrides.overrideSpeedFactor(self, original);

        return replaced != original ? replaced : original;
    }

    /**
     * 蜂蜜块的 {@code jumpFactor} 对本机玩家按 1.0 处理。
     *
     * <p>RETURN 注入点：{@code Entity#getBlockJumpFactor()} 只有 1 个 {@code freturn}（偏移 48）。</p>
     */
    @ModifyReturnValue(method = "getBlockJumpFactor", at = @At("RETURN"))
    private float xtweak$moveRuleNoBlockJumpFactor(float original)
    {
        Entity self = (Entity) (Object) this;
        float replaced = MovementRuleOverrides.overrideJumpFactor(self, original);

        return replaced != original ? replaced : original;
    }
}
