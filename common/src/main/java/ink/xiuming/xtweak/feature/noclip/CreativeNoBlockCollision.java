package ink.xiuming.xtweak.feature.noclip;

import java.util.Set;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 创造模式无方块碰撞（需求 5）—— <b>让本地玩家像旁观者一样穿过方块</b>。
 *
 * <h2>1. 原版真正的「无碰撞开关」是 {@code Entity.noPhysics}</h2>
 *
 * <p>javap 实测 {@code Entity.move}（intermediary {@code class_1297.method_5784}）
 * 的<b>第一条指令</b>就是读它：</p>
 *
 * <pre>
 * method_5784(MoverType, Vec3):
 *    0: aload_0
 *    1: getfield  field_5960:Z          // Entity.noPhysics（public 字段）
 *    4: ifeq      59                    // 为假才走下面 59 起的碰撞求解
 *    7-35: setPos(getX()+dx, getY()+dy, getZ()+dz)   // 直接位移，一个方块都不查
 *   38-55: 四个碰撞标志全部写 false
 *   58: return
 * </pre>
 *
 * <p>旁观者能穿墙就是靠这个：{@code Player.tick()}（{@code class_1657.method_5773}）
 * 的头两条指令是 {@code noPhysics = isSpectator()}
 * （偏移 0-5：{@code invokevirtual method_7325} / {@code putfield field_5960}）。
 * 所以本功能的做法不是「把碰撞表换空」，而是<b>把本地玩家按旁观者那一套处理</b>，
 * 让原版自己的无碰撞通路生效。</p>
 *
 * <h2>2. 只把碰撞表换空为什么无效（两个独立原因，缺一不可）</h2>
 *
 * <h3>2.1 客户端侧：原版每 tick 会把卡在方块里的玩家推出去</h3>
 *
 * <p>{@code LocalPlayer.aiStep()}（{@code class_746.method_6007}）偏移 205-337 是：</p>
 *
 * <pre>
 *  205: getfield field_5960:Z          // if (this.noPhysics) 跳过整段
 *  209: ifne     340
 *  212-337: 对脚印四个角各调一次 moveTowardsClosestSpace(x±w*0.35, z±w*0.35)
 * </pre>
 *
 * <p>而 {@code moveTowardsClosestSpace}（{@code method_30673}）用
 * {@code suffocatesAt(BlockPos)}（{@code method_30674}，读方块状态与碰撞形状）判断
 * 「这个角是不是卡在会让人窒息的方块里」，是的话就把玩家挪向最近的一个空位。
 * 这条链路<b>不经过</b> {@code Entity.collectColliders}，所以只替换
 * {@code Level.getBlockCollisions} 的写法在客户端就会被原版推回去 ——
 * 玩家看到的就是「穿不进去 / 一直被挤出来」。</p>
 *
 * <h3>2.2 服务端侧：原版服务端会自己跑碰撞，并把玩家拉回它那份坐标</h3>
 *
 * <p>javap 实测 {@code ServerGamePacketListenerImpl.handleMovePlayer}
 * （{@code class_3244.method_12063}，本机 1.21.11 intermediary）：</p>
 *
 * <pre>
 *  248-273: d11/d13/d15 = 服务端自己此刻的 x/y/z（位移前的坐标）
 *  660-689: player.move(MoverType.PLAYER, new Vec3(dx,dy,dz))   ← 服务端自己做碰撞
 *  772-841: 「moved wrongly」判定里有一条 !isCreative()（偏移 808）→ 创造豁免距离校验
 * 1000-1087: clientIsFloating 的赋值条件含 !abilities.mayfly → 创造必有 mayfly，
 *            永不触发「floating too long」踢出
 *  855:     if (player.noPhysics) goto 975     ← 唯一能跳过后半段的门
 *  893-910: isEntityCollidingWithAnythingNew(level, player, 位移前的箱子, 包里的 x/y/z)
 *            —— 没有任何游戏模式豁免
 *  913-971: teleport(d11, d13, d15, yRot, xRot)  → 发位置包把玩家拉回服务端那份坐标
 *  975-988: player.absSnapTo(包里的 x/y/z, yRot, xRot)   ← 检查都通过时才「照单全收」
 * </pre>
 *
 * <p>{@code isEntityCollidingWithAnythingNew}（{@code method_20630}）的实现是：
 * 把「位移前的箱子」搬到上报坐标，取那里的全部方块碰撞形状，只要有一个形状
 * <b>与位移前的箱子不重叠</b>（{@code Shapes.joinIsNotEmpty} 为假）就返回 true。
 * 也就是说：<b>只要上报的位置让我们撞上一个「移动前没碰到的方块」，服务端就把我们拉回去</b>。
 * 这就是实机上「功能无效」的直接原因 —— 本地就算进去了，服务端同一 tick 也会把我们弹回墙外。</p>
 *
 * <p>真正的门只有 {@code noPhysics}：服务端玩家的 {@code noPhysics} 为真时，
 * 偏移 855 直接跳到偏移 975 的 {@code absSnapTo(上报坐标)}，前面那段碰撞与校验全部不做。
 * 而 {@code noPhysics} 由服务端自己的 {@code Player.tick()} 按 {@code isSpectator()} 写 ——
 * 纯客户端改不到它。</p>
 *
 * <h2>3. 本实现分三件事</h2>
 *
 * <ol>
 *   <li><b>本地开无碰撞</b>（{@link #tickLocalPlayer}）：每 tick 在
 *       {@code LocalPlayer.aiStep} 的 HEAD 把 {@code noPhysics} 置真、并把
 *       {@code onGround} 置假（与旁观者一致；否则「着地就自动关掉创造飞行」那条分支
 *       会在残留的 {@code onGround=true} 上触发）。</li>
 *   <li><b>不采纳「把你弹回方块外」的位置纠正</b>（{@link #shouldRefusePositionCorrection}）：
 *       只在「功能生效 + 我们现在确实卡在方块里 + 这次纠正的目标在方块外 + 是绝对坐标纠正」
 *       四条同时成立时，才把服务端的位置包丢掉 —— 也就是让上面那段
 *       {@code teleport(d11,d13,d15)} 不生效。风险见第 7 节。</li>
 *   <li><b>渲染侧按旁观者处理</b>（{@link #shouldUseSpectatorCamera}）：javap 实测
 *       {@code LevelRenderer.cullTerrain}（{@code class_761.method_74752}）偏移 256-287 是
 *       「{@code smartCull} 取值后，若调用方说自己是旁观者、且相机所在方块
 *       {@code canOcclude()}，就把 smartCull 关掉」。相机卡在实心方块里而 smartCull 还开着，
 *       整片世界会被当成被遮挡 → 黑屏。所以这个标志要跟着一起给。</li>
 * </ol>
 *
 * <h2>4. 生效条件：创造 + 正在飞行（与常见的服务端同类功能同一判定）</h2>
 *
 * <p>本工程把条件定成 {@code isCreative() && getAbilities().flying}：</p>
 *
 * <ul>
 *   <li>不飞行时关掉方块碰撞 = 脚下没有任何支撑，玩家会一路穿过地面掉进虚空。
 *       要求「正在飞行」之后，这个功能在结构上不可能把人摔下去；</li>
 *   <li>客户端的条件与服务端那类实现的条件一致时，两端对「此刻该不该无碰撞」的判断相同，
 *       不会出现一端在穿墙、另一端按原版碰撞纠正的半吊子状态。</li>
 * </ul>
 *
 * <p>另外 {@code isCreative()} 读的是 {@code gameMode() == GameType.CREATIVE}
 * （javap：{@code Player.isCreative()} 偏移 0-4 调 {@code gameMode()} 再比
 * {@code GameType.CREATIVE}），也就是<b>服务端宣告给客户端的那个游戏模式</b>，
 * 不是本地可以改写的 {@code Abilities.instabuild}。</p>
 *
 * <h2>5. 与别的模组同类功能的共存（幂等，不做检测）</h2>
 *
 * <p>本功能的写入<b>只会把状态推向「旁观者」这一侧，从不反向写回原版值</b>：
 * {@code noPhysics} 只置 true、渲染标志只做 {@code 原值 || 我们的判定}。
 * 注入点也刻意避开同类实现常用的那几处
 * （{@code Player.tick} / {@code Player.aiStep} / {@code Player.updatePlayerPose} /
 * {@code LevelRenderer.renderLevel} 里对 {@code isSpectator()} 的 {@code @Redirect}）：
 * 本工程打的是 {@code LocalPlayer.aiStep} 的 HEAD（{@code @Inject}）、
 * {@code ClientPacketListener} 里那一次 {@code setValuesFromPositionPacket} 调用
 * （{@code @WrapOperation}）、以及 {@code LevelRenderer.renderLevel} 里
 * {@code cullTerrain} 调用的<b>实参</b>（{@code @ModifyArg}，改的是另一条指令）。
 * 因此两个模组同时装着也不会重复注入、不会互相覆盖；谁先谁后结果一样。</p>
 *
 * <p><b>为什么不做「检测到同类规则开启就跳过」</b>：那条规则的值在服务端，
 * 客户端（尤其是连远程服务器时）读到的永远是本机另一份配置，检测只会给出错误答案；
 * 而幂等设计已经不需要它。</p>
 *
 * <h2>6. 关闭开关时的等价性</h2>
 *
 * <p>开关关着时：{@link #tickLocalPlayer} 第一行直接返回（<b>一个字段都不写</b>，
 * {@code Player.tick()} 刚写进去的原版 {@code noPhysics} 原样生效）；
 * {@link #shouldRefusePositionCorrection} 恒 false（位置包照原版处理）；
 * {@link #shouldUseSpectatorCamera} 恒 false（渲染标志保持原值）。
 * 三处注入点都是「读一下开关就走」，与原版逐字一致。</p>
 *
 * <h2>7. 诚实交底（未实机验证 / 已知风险）</h2>
 *
 * <ul>
 *   <li><b>本工程没有 dev client</b>，离线的构建 + 注入审计只能证明「能启动、注入点命中」，
 *       不能证明游戏内行为。</li>
 *   <li><b>服务端接不接受，取决于服务端</b>。同类服务端功能（把创造玩家按旁观者处理）
 *       打开时，服务端 {@code noPhysics} 也为真 → 它直接 {@code absSnapTo} 我们的坐标，
 *       两端一致、交互正常；<b>纯原版服务端</b> 则会一直发位置纠正，本功能会一直拒绝它 ——
 *       代价是客户端坐标与服务端坐标长期不一致：服务端眼里的位置停在墙外，
 *       所以「挖方块 / 攻击 / 开箱」这类由服务端按距离校验的动作，会以服务端那份位置为准。</li>
 *   <li>拒绝位置纠正时，服务端会持续记录「移动不符」类日志，带反作弊的服务端可能据此判定异常
 *       —— <b>风险由玩家自行承担</b>（所以默认关闭）。</li>
 *   <li>不飞行时本功能不生效（见第 4 节），这是刻意的设计而不是缺陷。</li>
 * </ul>
 *
 * <p><b>纯逻辑类，无任何注入面</b>：放在 {@code feature/} 包（不是 {@code mixin/}），
 * 三个 mixin 各自只做一行转调。</p>
 */
public final class CreativeNoBlockCollision
{
    /** 日志里显示的功能名。 */
    private static final String FEATURE = "创造无方块碰撞";

    /** 功能标识 = 配置名（{@link FeatureGuard} 的界面标黄就是按这个名字查的）。 */
    private static final String FEATURE_ID = "creativeNoBlockCollision";

    private CreativeNoBlockCollision()
    {
    }

    /** 总开关（默认 {@code false}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CREATIVE_NO_BLOCK_COLLISION.getBooleanValue();
    }

    // ==================================================================
    // 一、本地无碰撞（每 tick，由 CreativeNoBlockCollisionMixin 转调）
    // ==================================================================

    /**
     * 每 tick 的维护入口 —— 由
     * {@link ink.xiuming.xtweak.mixin.CreativeNoBlockCollisionMixin} 在
     * {@code LocalPlayer.aiStep()} 的 HEAD 转调（mixin 侧只有一行）。
     *
     * <p>为什么选 {@code aiStep} 的 HEAD：{@code Player.tick()} 在<b>它自己的开头</b>
     * 会把 {@code noPhysics} 覆写成 {@code isSpectator()}，而本 tick 的移动
     * （{@code aiStep → travel → move}）发生在那之后。只有写在 {@code aiStep} 入口，
     * 才能既盖过原版那次覆写、又赶在本 tick 的移动之前。</p>
     *
     * <p>关掉功能时第一行就返回：不动任何字段，原版刚写进去的值原样生效。</p>
     */
    public static void tickLocalPlayer(LocalPlayer player)
    {
        // 第一行：最廉价的两道门（纯读配置 + 读静态字段）
        if (isEnabled() == false || player == null || player != localPlayer())
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "开启本地无碰撞", () -> applyNoclip(player));
    }

    /** 真正写状态的一步（只有确认要生效时才走到这里）。 */
    private static void applyNoclip(LocalPlayer player)
    {
        if (shouldClip(player) == false)
        {
            return;
        }

        // 原版自己的无碰撞开关：Entity.move 第一条指令就读它（见类注释第 1 节）。
        // 它是 public 字段，直接写即可，不需要 @Shadow。
        player.noPhysics = true;

        // 与旁观者一致地「不在地上」。不这么做的话，残留的 onGround=true 会让
        // LocalPlayer.aiStep 里「着地就自动关掉创造飞行」那条分支把飞行关掉，
        // 而飞行一关，本功能的条件也不成立（第 4 节）。
        player.setOnGround(false);

        // 首次真正生效时留一条 INFO（挂在「状态变化」通道上，不随调试开关消失）
        XtweakLog.onStateChange("creativeNoBlockCollision.engaged", FEATURE, "生效状态", Boolean.TRUE,
                "已把本地玩家按旁观者处理（noPhysics=true）：方块不再阻挡移动"
                        + "（纯客户端；服务端是否接受取决于服务端，见位置纠正那条日志）");
    }

    // ==================================================================
    // 二、位置纠正（由 CreativeNoBlockCollisionPacketMixin 转调）
    // ==================================================================

    /**
     * 「这次服务端位置纠正要不要丢掉」——
     * 由 {@link ink.xiuming.xtweak.mixin.CreativeNoBlockCollisionPacketMixin} 在
     * {@code ClientPacketListener.handleMovePlayer} 的那一次
     * {@code setValuesFromPositionPacket(...)} 调用上转调（{@code @WrapOperation}）。
     *
     * <p>只拒绝四种条件同时成立的那种纠正：</p>
     * <ol>
     *   <li>功能生效（开关 + 本地玩家 + 创造 + 飞行）；</li>
     *   <li>我们<b>现在确实卡在方块里</b>（当前碰撞箱与方块碰撞形状相交）—— 没在穿墙时一概不拦，
     *       这样服务器正常的传送不受影响；</li>
     *   <li>这次纠正<b>会把我们放到方块外</b> —— 这恰好就是服务端
     *       {@code isEntityCollidingWithAnythingNew} 判定后那次
     *       {@code teleport(d11,d13,d15)}（拉回墙外）的特征；</li>
     *   <li>是<b>绝对坐标</b>纠正（{@code relatives} 为空）。相对位移类纠正不动它，
     *       避免影响击退 / 载具这类正常同步。</li>
     * </ol>
     *
     * <p>不满足就返回 {@code false}（= 不改动原调用），一切照原版。</p>
     *
     * @param entity    这次纠正要作用到的实体（原版在这里传的就是本地玩家）
     * @param change    包里的目标状态（位置 / 速度 / 朝向）
     * @param relatives 包里声明为「相对量」的分量集合
     */
    public static boolean shouldRefusePositionCorrection(Entity entity, PositionMoveRotation change, Set<Relative> relatives)
    {
        return FeatureGuard.call(FEATURE_ID, "判定是否拒绝位置纠正",
                () -> computeRefuseCorrection(entity, change, relatives),
                Boolean.FALSE);
    }

    private static boolean computeRefuseCorrection(Entity entity, PositionMoveRotation change, Set<Relative> relatives)
    {
        LocalPlayer player = localPlayer();

        // 只认「作用到本地玩家本人」的那次纠正
        if (player == null || entity != player || shouldClip(player) == false)
        {
            return false;
        }

        // 只处理绝对坐标的纠正（拉回就是这一种：服务端发的是 teleport(x,y,z, yaw,pitch)）
        if (relatives != null && relatives.isEmpty() == false)
        {
            return false;
        }

        if (change == null || change.position() == null || player.level() == null)
        {
            return false;
        }

        AABB currentBox = player.getBoundingBox();

        // 条件②：此刻确实卡在方块里（没在穿墙 → 这是正常的服务器传送，不拦）
        if (intersectsBlocks(player, currentBox) == false)
        {
            return false;
        }

        // 条件③：纠正的目标位置在方块外 → 它就是在把我们弹回墙外
        Vec3 target = change.position();
        AABB targetBox = currentBox.move(target.x - player.getX(), target.y - player.getY(), target.z - player.getZ());

        if (intersectsBlocks(player, targetBox))
        {
            return false;
        }

        XtweakLog.onStateChange("creativeNoBlockCollision.correctionRefused", FEATURE, "位置纠正", Boolean.TRUE,
                "已拒绝一次服务端位置纠正（它会把玩家从方块里弹回方块外）"
                        + "；客户端留在原地，服务端那份坐标会与客户端不一致"
                        + "（原版服务端会持续纠正；带反作弊的服务端可能判定异常）");

        return true;
    }

    // ==================================================================
    // 三、渲染（由 CreativeNoBlockCollisionRenderMixin 转调）
    // ==================================================================

    /**
     * 渲染侧：这一刻要不要让 {@code LevelRenderer} 把我们当旁观者
     * （相机卡在实心方块里时关掉 smartCull，否则整片世界被当成遮挡 → 黑屏）。
     *
     * <p>由 {@link ink.xiuming.xtweak.mixin.CreativeNoBlockCollisionRenderMixin}
     * 以 {@code @ModifyArg} 的形式 OR 到原值上（只做 {@code 原值 || 本判定}，从不撤销别人的决定）。</p>
     */
    public static boolean shouldUseSpectatorCamera()
    {
        return isEnabled() && shouldClip(localPlayer());
    }

    // ==================================================================
    // 内部
    // ==================================================================

    /** 这一刻要不要把 {@code player} 按旁观者处理（开关 + 本地玩家 + 创造 + 飞行）。 */
    private static boolean shouldClip(LocalPlayer player)
    {
        if (isEnabled() == false || player == null || player != localPlayer())
        {
            return false;
        }

        // 只在客户端世界动手（本地玩家本来就是客户端实体，这一条是廉价保险）
        if (player.level() == null || player.level().isClientSide() == false)
        {
            return false;
        }

        // 旁观者本来就能穿墙：不接管，避免和原版那一套互相干扰
        if (player.isSpectator())
        {
            return false;
        }

        if (player.isCreative() == false)
        {
            return false;
        }

        // 只在飞行时生效（理由见类注释第 4 节：不飞行时关掉碰撞 = 掉进虚空）
        return player.getAbilities().flying;
    }

    /** 当前这个客户端世界的本地玩家；没进世界时返回 {@code null}。 */
    private static LocalPlayer localPlayer()
    {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.player;
    }

    /** 这个碰撞箱此刻是不是和方块碰撞形状相交（=「卡在方块里」）。 */
    private static boolean intersectsBlocks(LocalPlayer player, AABB box)
    {
        return player.level().getBlockCollisions(player, box).iterator().hasNext();
    }
}
