package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.WingTrail;
import net.minecraft.world.entity.player.Player;

/**
 * 「鞘翅拖尾」的注入点 —— 每个玩家每 tick 一次，驱动
 * {@link WingTrail#onPlayerTick(Player)}。
 *
 * <h2>靶子确认（javap -p / -p -c，1.21.11 官方映射）</h2>
 *
 * <ul>
 *   <li>{@code net.minecraft.world.entity.player.Player} 的声明是
 *       {@code public abstract class Player extends Avatar implements ContainerUser}
 *       —— 是 <b>class</b>（不是 interface），所以本 mixin 写成
 *       {@code abstract class}；因为类本身是 {@code abstract}，
 *       mixin 也必须是 {@code abstract class}（写成非 abstract 会
 *       在 APPLY 阶段因为无法实例化而失败）。</li>
 *
 *   <li>{@code javap -p net.minecraft.world.entity.player.Player} 里
 *       <b>名为 {@code tick} 的方法只有 1 个</b>：{@code public void tick();}。
 *       {@code Player} 自己没有覆写 {@code tick} 的其它重载，
 *       {@code rideTick()} / {@code tickRegeneration()} / {@code turtleHelmetTick()}
 *       是别的名字，不会被 {@code method = "tick"} 命中。
 *       所以 {@code defaultRequire: 1} 下唯一命中，<b>不需要 ordinal</b>。</li>
 *
 *   <li>{@code tick()} 继承自 {@code Entity}，javap {@code -c} 下
 *       {@code Entity} 里的实现是 {@code public void tick();}，
 *       描述符 {@code ()V}，intermediary {@code method_5773}。
 *       <b>本注解在 {@code method=} 里写完整描述符</b>
 *       （{@code "tick()V"}），让 mixin 注解处理器在编译期就能校验签名 ——
 *       踩过的坑：描述符写错要到启动的 APPLY 阶段才炸。</li>
 *
 *   <li>{@code tick()} 返回值是 <b>{@code void}</b>，所以回调参数用
 *       {@link CallbackInfo}。<b>绝不能</b>写成
 *       {@code CallbackInfoReturnable}（那是非 void 目标用的）——
 *       签名不匹配会在 APPLY 阶段抛 {@code InvalidInjectionException}。</li>
 *
 *   <li>注入类型只写 {@code @At("TAIL")} —— <b>没有任何
 *       {@code @At(target = "Lnet/minecraft/...")} 字符串</b>，
 *       不会踩 Loom 把 {@code Lnet/minecraft/...} 重映射成
 *       {@code LLnet/minecraft/...} 的坑。</li>
 * </ul>
 *
 * <h2>为什么注入 {@code Player} 而不是 {@code LocalPlayer}</h2>
 *
 * <p>本机玩家与远端玩家都在 {@code Player.tick()} 这条链上，而且只此一处：</p>
 *
 * <pre>
 * LocalPlayer.tick()          invokespecial AbstractClientPlayer.tick()   (javap 偏移 19)
 * AbstractClientPlayer.tick() invokespecial Player.tick()                 (javap 偏移 16)
 * </pre>
 *
 * <p>两级都是无参 {@code invokespecial}（javap 实测），所以钩在 {@code Player.tick()}
 * 的 {@code TAIL} 上，<b>一次注入覆盖视野内所有玩家</b> —— 这正是「所有玩家」那个
 * 子设置能成立的基础；远端玩家由客户端自己 tick（{@code ClientLevel.tickEntities}
 * 对已加载实体逐个 {@code tick()}）。</p>
 *
 * <p>{@code Player.tick()} 在<b>服务端也会被调用</b>，但
 * {@link WingTrail#onPlayerTick(Player)} 第一行就做 {@code isClientSide()} 守卫，
 * 所以服务端路径上这个功能等于不存在（不发包、不加粒子、不建状态）。</p>
 *
 * <p>逻辑全部在 {@link WingTrail}（{@code feature/} 包）与
 * {@link ink.xiuming.xtweak.feature.WingTrailParticles}；本类<b>只做转发</b>，
 * 一行判断都不写 —— 硬约束：{@code mixin} 包里只能放 mixin。</p>
 */
@Mixin(Player.class)
public abstract class WingTrailPlayerTickMixin
{
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$wingTrailTick(CallbackInfo ci)
    {
        WingTrail.onPlayerTick((Player) (Object) this);
    }
}
