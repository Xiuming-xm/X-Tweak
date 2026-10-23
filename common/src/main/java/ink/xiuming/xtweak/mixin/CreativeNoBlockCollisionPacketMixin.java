package ink.xiuming.xtweak.mixin;

import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.feature.noclip.CreativeNoBlockCollision;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;

/**
 * 「创造模式无方块碰撞」的<b>位置纠正注入点</b>：在客户端处理
 * {@code ClientboundPlayerPositionPacket} 时，把「会把我从方块里弹回方块外」的那一次
 * 位置写入跳过（需求 5，纯客户端；mixin 侧只有一行转调）。
 *
 * <h2>1. 为什么需要它（javap 实测的服务端行为）</h2>
 *
 * <p>{@code ServerGamePacketListenerImpl.handleMovePlayer}
 * （intermediary {@code class_3244.method_12063}）在同一 tick 里做了两件事：</p>
 *
 * <pre>
 *  660-689: player.move(MoverType.PLAYER, new Vec3(dx,dy,dz))   // 服务端自己按碰撞位移
 *  855:     if (player.noPhysics) goto 975                     // 服务端玩家的 noPhysics（我们改不到）
 *  893-910: isEntityCollidingWithAnythingNew(level, player, 位移前的箱子, 包里的 x/y/z)
 *  913-971: teleport(d11,d13,d15, yRot, xRot)                   // 拉回服务端那份坐标
 *  975-988: player.absSnapTo(包里的 x/y/z, yRot, xRot)           // 检查通过才照单全收
 * </pre>
 *
 * <p>{@code isEntityCollidingWithAnythingNew}（{@code method_20630}）<b>没有游戏模式豁免</b>：
 * 只要上报坐标让玩家撞上一个「移动前没碰到的方块」，服务端就 {@code teleport} 到它自己那份坐标
 * （偏移 248-273 存下来的 {@code d11/d13/d15}），并发出位置包。创造模式豁免的只有
 * 「moved wrongly」的距离判定（偏移 808 的 {@code !isCreative()}）和「floating too long」
 * 踢出（偏移 1000-1087 里的 {@code !abilities.mayfly}）。</p>
 *
 * <p>所以纯客户端想让穿墙真正可见，就必须让这一次「拉回墙外」的位置写入不生效 ——
 * 这就是本类做的事。</p>
 *
 * <h2>2. 靶子确认（javap -p -c，intermediary）</h2>
 *
 * <pre>
 * public void method_11157(net.minecraft.class_2708);          // = handleMovePlayer，只有 1 个
 *   12-19: LocalPlayer player = this.minecraft.player;
 *   20-40: if (!player.isPassenger()) { setValuesFromPositionPacket(change, relatives, player, false); }
 *   41-56: this.connection.send(new ServerboundAcceptTeleportationPacket(packet.id()));
 *   59-92: this.connection.send(new ServerboundMovePlayerPacket.PosRot(player 当前坐标...));
 *  ...
 *   37: invokestatic method_64897:(Lnet/minecraft/class_10182;Ljava/util/Set;Lnet/minecraft/class_1297;Z)Z
 * </pre>
 *
 * <ul>
 *   <li>{@code class_2708} = {@code ClientboundPlayerPositionPacket}；
 *       {@code method_64897} = {@code ClientPacketListener.setValuesFromPositionPacket}，
 *       在 {@code handleMovePlayer} 里<b>只出现 1 次</b>（全类共 3 处调用，另两处在
 *       {@code handleTeleportEntity} 里；{@code method=} 已经把范围限定在本方法内）。</li>
 *   <li>{@code class_634} 的类声明是 {@code public class class_634 extends ...} ——
 *       <b>class</b>，所以本 mixin 写成 {@code abstract class}。</li>
 * </ul>
 *
 * <h2>3. 为什么用 {@code @WrapOperation} 而不是 {@code @Redirect} 或
 * {@code @Inject(cancellable)}</h2>
 *
 * <ul>
 *   <li>我们要「有时原样调用、有时跳过」，{@code @WrapOperation} 的回调里可以直接
 *       {@code original.call(...)}，语义最直白；</li>
 *   <li>{@code @WrapOperation} 与别的模组在同一处调用上是<b>可叠加</b>的
 *       （{@code @Redirect} 会把同一条指令锁死，别人再打就抢不到）；</li>
 *   <li>{@code @Inject} ＋ {@code ci.cancel()} 会把方法后面那两条发包也一起砍掉
 *       （{@code ServerboundAcceptTeleportationPacket} 回执与位置重报），
 *       那才是真的会留下「服务端一直挂着一个 teleport」的隐患。本类只跳过<b>坐标写入</b>，
 *       回执与重报<b>照原版发</b>，而且重报发的是我们保住的坐标 —— 协议层看不出异常。</li>
 * </ul>
 *
 * <p>本类的注入点与本工程其它 mixin 不重叠（{@code ClientPacketListener} 上的
 * {@code ClientPacketListenerMixin} / {@code ClientPacketListenerContainerFillMixin}
 * 各自打别的方法）。</p>
 *
 * <h2>4. 回调签名（按擦除后的描述符写）</h2>
 *
 * <pre>
 * 目标调用：invokestatic method_64897(class_10182, java/util/Set, class_1297, Z)Z
 * 回调签名：static boolean(PositionMoveRotation, Set&lt;Relative&gt;, Entity, boolean,
 *                         Operation&lt;Boolean&gt;)
 * </pre>
 *
 * <p>目标方法是 {@code private static}，所以回调也 <b>static</b>；
 * 返回值是基本类型 {@code boolean}，对应的 {@code Operation} 泛型用装箱后的
 * {@link Boolean}（MixinExtras 的约定），回调本身返回 {@code boolean}。</p>
 *
 * <h2>5. 关闭开关时的等价性</h2>
 *
 * <p>开关关着（或不在创造 / 没在飞行 / 此刻没卡在方块里 / 是相对坐标纠正）时，
 * {@link CreativeNoBlockCollision#shouldRefusePositionCorrection} 返回 {@code false}，
 * 回调走 {@code original.call(change, relatives, entity, interpolate)} —— 原调用、
 * 原参数、原返回值，与原版逐字一致。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class CreativeNoBlockCollisionPacketMixin
{
    /**
     * 包住 {@code handleMovePlayer} 里那一次位置写入。
     *
     * <p>返回 {@code false} 表示「这一次不写」。原版对这个返回值是
     * {@code pop} 掉的（偏移 40），所以返回值的语义只由调用方使用 ——
     * 我们返回 {@code false} 与「原方法什么都不做」等价。</p>
     */
    @WrapOperation(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
            at = @At(value = "INVOKE",
                    target = "method_64897(Lnet/minecraft/class_10182;Ljava/util/Set;Lnet/minecraft/class_1297;Z)Z",
                    remap = false))
    private static boolean xtweak$creativeNoBlockCorrection(PositionMoveRotation change, Set<Relative> relatives,
            Entity entity, boolean interpolate, Operation<Boolean> original)
    {
        if (CreativeNoBlockCollision.shouldRefusePositionCorrection(entity, change, relatives))
        {
            // 丢掉这一次坐标写入：客户端留在方块里。回执与位置重报照原版发（见类注释第 3 节）
            return false;
        }

        return original.call(change, relatives, entity, interpolate);
    }
}
