package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 鞘翅拖尾 <b>CONTOUR（三角带网格）</b>风格的<b>渲染数据侧</b>。
 *
 * <h2>职责划分（2026-10-17 C-2）</h2>
 *
 * <p>CONTOUR 不再撒原版 {@code trail} 粒子（那是 RIBBON / PUFF 两条路），
 * 改为「tick 侧记录 + 渲染侧提交」两段式：</p>
 *
 * <ul>
 *   <li><b>tick 侧</b>：{@link WingTrail#spawnSegment} 分流到这里，
 *       把左右两条线当前「三个历史点」的二次贝塞尔曲线细分成一小串线段<b>追加</b>进快照
 *       （{@link #record}，key 是实体 id）。只做记录，不碰渲染线程。</li>
 *   <li><b>渲染侧</b>：{@link WingTrailContourRenderMixin} 在
 *       {@code LevelRenderer.submitEntities} 的 TAIL 调 {@link #render}，
 *       把快照里每条线段按「切线 × 视线」展开成<b>三角带 quad</b>，
 *       走原版渲染管线提交（相机相对坐标 + 逐段淡出）。</li>
 * </ul>
 *
 * <h2>2026-10-17 D-1 修复：为什么之前「很短且非常粗」</h2>
 *
 * <p>用户实机反馈：CONTOUR 只有紧贴玩家的一小截、而且像一块粗板子。两处根因：</p>
 *
 * <ol>
 *   <li><b>短</b>：{@code record} 里原本是 {@code SNAPSHOTS.put(...)} —— <b>整份替换</b>。
 *       每份快照只装「本次记录」的 1 条贝塞尔（左 8 段 + 右 8 段），而这三个历史点只覆盖
 *       {@code HISTORY_SIZE = 3} 个采样 = <b>最老 2 刻</b> 的行程。
 *       于是无论滑翔多久，画面上永远只有最近 2 刻（约 1.6~3.0 格）的一小段，
 *       而且旧快照连「淡出」都来不及参与（段龄恒为 0~1 刻）。</li>
 *   <li><b>粗</b>：半宽常量是 {@code 0.25} 格 ⇒ 带宽 {@code 0.50} 格
 *       （16 px/格 下 <b>8 px</b>），是原版 {@code trail} 粒子贴图尺寸（javap
 *       {@code TrailParticle} 构造器把 {@code quadSize} 置为 {@code 0.26f}）的两倍左右，
 *       还是一整条完全不透明的实心带 —— 观感就是「一大块」。</li>
 * </ol>
 *
 * <p>修法：① 快照改成<b>按刻累积</b>的历史段队列，段龄超过
 * {@code wingTrailLifetime}（默认 100 刻）才淘汰，与粒子两档的存活时间同源；
 * ② 半宽降到 {@link #HALF_WIDTH} = {@code 0.06} 格（带宽 {@code 0.12} 格 ≈ 1.9 px），
 * 对应粒子带「细丝」的观感；③ 每段按<b>自己的段龄</b>线性淡出
 * （粒子是 alpha 恒 1 但寿命到期消失，这里用连续淡出代替，尾部不会突然断）。</p>
 *
 * <h2>计时用「世界游戏刻」而不是 {@code WingTrail.currentTick()}</h2>
 *
 * <p>{@code WingTrail.currentTick()} 的自增在 {@code onPlayerTick(Player)} 里，
 * 而那条注入点是 <b>每个玩家每 tick 一次</b>（{@code Player#tick()} TAIL）。
 * 一旦视野里有 N 个玩家，它一个客户端刻会涨 N 次。旧的「整份替换」写法下段龄恒为 0，
 * 这个偏差看不出来；改成累积历史之后它会把拖尾按 N 倍缩短。
 * 所以本类的段龄一律用 {@code Level#getGameTime()}（客户端每个 {@code level.tick()}
 * 只 +1，记录侧与渲染侧读同一个数）。</p>
 *
 * <h2>管线选择（为什么不 "register" 新管线）</h2>
 *
 * <p>用
 * {@code RenderPipelines.register + RenderSetup + RenderType.create} 自建
 * {@code WIREFRAME / ENTITY_EMISSIVE} 系管线。但那个 {@code register} 在
 * 1.21.11 mojmap 下是 {@code RenderPipelines} 的<b>包私有静态方法</b>
 * （javap 实测只有 {@code private static RenderPipeline register(...)}），
 * 模组代码无法从外部调用；且 {@code RenderPipeline.Builder} 的公开入口
 * {@code builder(Snippet...)} 只接受包私有 {@code Snippet}，同样够不到。</p>
 *
 * <p>因此这里改用<b>原版成品管线</b> {@code ENTITY_TRANSLUCENT_EMISSIVE}
 * （经 {@code RenderTypes.entityTranslucentEmissive(white)} 取用），
 * javap 实测它的关键状态与本需求对应：</p>
 *
 * <ul>
 *   <li>{@code withCull(false)} —— 丝带双面可见，不会从背面看消失；</li>
 *   <li>{@code withBlend(TRANSLUCENT)} + {@code withDepthWrite(false)} ——
 *       真正的半透明（alpha 淡入淡出），且不写深度、不互相 z-fighting；</li>
 *   
 *   <li>带 {@code ALPHA_CUTOUT 0.1}（alpha 低于 0.1 直接裁掉）与
 *       {@code PER_FACE_LIGHTING}（逐面光照）—— 前者让尾部淡出更干脆，
 *       后者给薄带子一点立体明暗，均可接受。</li>
 * </ul>
 *
 * <p>纹理用本模组资源里新增的 1×1 纯白 PNG（{@code assets/xtweak/textures/misc/white.png}），
 * 纯色由顶点颜色写入，与参考"纯色 + 发射管线"思路一致（只取思路，不抄代码）。</p>
 *
 * <h2>生命周期</h2>
 *
 * <p>快照按实体 id 存 {@code ConcurrentHashMap}；每条线段带自己的记录刻
 * （{@link Segment#spawnTick}）与颜色，段龄超过配置 {@code wingTrailLifetime}
 * 的在 {@link #record} 的队头裁剪里丢掉、在 {@link #render} 里也不再画。
 * {@code WingTrail.pruneState} 每 {@code 200} tick 会带着「已加载玩家 id 名单」
 * 调一次 {@link #prune}，所以玩家离线 / 切世界后快照不会残留；
 * 风格切走（不再是 CONTOUR）时 {@code WingTrail.spawnSegment} 会调
 * {@link #clearAll} 立刻清掉，不留一截幽灵丝带。</p>
 */
public final class WingTrailContour
{
    /** 1×1 纯白纹理（本模组资源，见类注释「管线选择」）。 */
    private static final Identifier WHITE_TEXTURE =
            Identifier.fromNamespaceAndPath("xtweak", "textures/misc/white.png");

    /** 每「记录段」内部细分成多少小段（二次贝塞尔切几刀）。 */
    private static final int SUBDIVISIONS_PER_SEGMENT = 8;

    /**
     * 丝带横向<b>半宽</b>（格）—— 2026-10-17 D-1 从 {@code 0.25} 收到 {@code 0.06}。
     *
     * <p>带宽 = {@code 2 × 0.06 = 0.12} 格；按 16 px/格 换算是 <b>1.9 px</b>。
     * 旧值 {@code 0.25} 给出 {@code 0.50} 格（<b>8 px</b>），比原版 {@code trail}
     * 粒子的贴图尺寸（{@code TrailParticle} 的 {@code quadSize = 0.26f}，javap）还宽，
     * 这才是用户说的「非常粗」。用户要的是「和粒子带相近的细丝带」，所以取
     * 粒子贴图不透明核心的量级（≈0.1~0.15 格），而不是贴图含光晕的整块尺寸。</p>
     *
     * <p><b>注意</b>：这个常量是 CONTOUR 自己的渲染半宽，与
     * {@code WingTrail.LANE_WIDTH}（粒子侧「平行曲线条数」的语义，值 0.0）
     * 和 {@code LANE_SPACING}（左右两条线离中线多远，值 1.0）<b>不是一回事</b>，
     * 那三个「定格」常量一个都没动。</p>
     */
    private static final double HALF_WIDTH = 0.06D;

    /** 近处淡入窗口（格）：相机到线段中点的距离小于它时，alpha 从 0 线性升到 1。 */
    private static final double FADE_IN_DISTANCE = 0.5D;

    /** 所有玩家的 CONTOUR 快照（key = 实体 id）。渲染线程只读、tick 线程写。 */
    private static final Map<Integer, Snapshot> SNAPSHOTS = new ConcurrentHashMap<>();

    private WingTrailContour()
    {
    }

    /**
     * tick 侧：把该玩家当前这一「记录段」的左右两条贝塞尔曲线转成线段，<b>追加</b>进快照。
     *
     * <p>调用点：{@code WingTrail.spawnSegment} 在风格为 CONTOUR 时。
     * 三条参数各是 {@code [最老点, 次老点, 最新点]}（世界坐标，已含 C-1
     * 翼尖采样或常量回退的偏移）。</p>
     *
     * <p><b>只记「新长出来的那一段」</b>：历史点只覆盖最近 2 刻，而记录间隔默认 1 刻，
     * 若每次都把整条贝塞尔存进去，相邻两段会重叠 1 刻的行程，半透明叠加会亮出一道道接缝。
     * 所以间隔 {@code <= 1} 时只取曲线 {@code t ∈ [0.5, 1]}（≈最近 1 刻），
     * 间隔 {@code >= 2} 时整条取（≈2 刻，正好等于间隔，仍连续无缝）。</p>
     *
     * @param left  {@code [p0, p1, p2]}，左线三个历史点
     * @param right {@code [p0, p1, p2]}，右线三个历史点
     */
    public static void record(Player player, int colorRgb, int lifetimeTicks, Vec3[] left, Vec3[] right)
    {
        if (player == null || left == null || right == null
                || left.length < 3 || right.length < 3)
        {
            return;
        }

        long now = player.level().getGameTime();
        int interval = WingTrail.getSegmentIntervalTicks();
        double fromT = interval <= 1 ? 0.5D : 0.0D;

        List<Segment> fresh = new ArrayList<>(SUBDIVISIONS_PER_SEGMENT * 2);
        addCurve(fresh, left[0], left[1], left[2], now, colorRgb, fromT);
        addCurve(fresh, right[0], right[1], right[2], now, colorRgb, fromT);

        if (fresh.isEmpty())
        {
            return;
        }

        Snapshot snapshot = SNAPSHOTS.computeIfAbsent(player.getId(), id -> new Snapshot());
        snapshot.lifetimeTicks = Math.max(1, lifetimeTicks);
        snapshot.lastRecordTick = now;
        snapshot.segments.addAll(fresh);

        // 队头是最老的段：整份历史只在「存活时间」内保留，与粒子两档一致。
        while (true)
        {
            Segment oldest = snapshot.segments.peekFirst();

            if (oldest == null || now - oldest.spawnTick < snapshot.lifetimeTicks)
            {
                break;
            }

            snapshot.segments.pollFirst();
        }
    }

    /**
     * 渲染侧：在 {@code LevelRenderer.submitEntities} 的出口把全部快照提交成三角带。
     *
     * <p>调用点：{@link WingTrailContourRenderMixin}。与
     * {@link SleepMonsterHighlight#submitBoxes} 同款通道 ——
     * {@code collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> ...)}，
     * 顶点用<b>相机相对坐标</b>（世界坐标减去 {@code cameraRenderState.pos}）。</p>
     *
     * <p>lambda 是延迟执行的，遍历的是 {@code ConcurrentLinkedDeque}（弱一致迭代器），
     * 与 tick 线程的追加/裁剪并发也不会抛 {@code ConcurrentModificationException}。</p>
     */
    public static void render(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (SNAPSHOTS.isEmpty() || levelRenderState == null
                || levelRenderState.cameraRenderState == null)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        long now = clientGameTime();

        if (now < 0L)
        {
            return;
        }

        collector.submitCustomGeometry(poseStack,
                RenderTypes.entityTranslucentEmissive(WHITE_TEXTURE),
                (pose, consumer) ->
                {
                    for (Snapshot snapshot : SNAPSHOTS.values())
                    {
                        int lifetime = snapshot.lifetimeTicks;

                        if (lifetime <= 0)
                        {
                            continue;
                        }

                        for (Segment segment : snapshot.segments)
                        {
                            int age = (int) (now - segment.spawnTick);

                            if (age < 0 || age >= lifetime)
                            {
                                continue;
                            }

                            // 逐段线性淡出：刚画出来的段 alpha = 1，到存活时间尽头降到 0。
                            double alpha = 1.0D - (double) age / (double) lifetime;

                            if (alpha <= 0.01D)
                            {
                                continue;
                            }

                            renderSegment(consumer, pose, segment, cameraPos, alpha);
                        }
                    }
                });
    }

    /**
     * 清掉全部快照（风格切走 / 功能关闭时立刻停止渲染）。
     *
     * <p>调用点：{@code WingTrail.spawnSegment} 在风格不是 CONTOUR 时。</p>
     */
    public static void clearAll()
    {
        SNAPSHOTS.clear();
    }

    /** 现在有没有任何快照（给 {@code WingTrail.spawnSegment} 省掉一次无意义 clear）。 */
    public static boolean hasSnapshots()
    {
        return SNAPSHOTS.isEmpty() == false;
    }

    /**
     * 清理离线玩家与超龄快照。
     *
     * <p>调用点：{@code WingTrail.pruneState}（每 200 tick 一次，
     * 与粒子逻辑侧的历史点清理同一个节奏）。时间基准与记录侧一致，
     * 由调用方把 {@code ClientLevel#getGameTime()} 传进来。</p>
     *
     * @param loadedPlayerIds 当前客户端世界里已加载的玩家 id
     * @param now             当前世界游戏刻
     */
    public static void prune(Collection<Integer> loadedPlayerIds, long now)
    {
        if (SNAPSHOTS.isEmpty())
        {
            return;
        }

        SNAPSHOTS.entrySet().removeIf(entry ->
        {
            Snapshot snapshot = entry.getValue();

            return loadedPlayerIds.contains(entry.getKey()) == false
                    || now - snapshot.lastRecordTick >= snapshot.lifetimeTicks;
        });
    }

    // ------------------------------------------------------------------
    // 内部：曲线细分 + quad 展开
    // ------------------------------------------------------------------

    /** 把一条二次贝塞尔曲线的 {@code [fromT, 1]} 段切成一小串线段。 */
    private static void addCurve(List<Segment> out, Vec3 p0, Vec3 p1, Vec3 p2,
                                 long spawnTick, int colorRgb, double fromT)
    {
        double clamped = Math.max(0.0D, Math.min(1.0D, fromT));
        int firstStep = (int) Math.round(clamped * SUBDIVISIONS_PER_SEGMENT);

        if (firstStep >= SUBDIVISIONS_PER_SEGMENT)
        {
            firstStep = SUBDIVISIONS_PER_SEGMENT - 1;
        }

        Vec3 prev = WingTrailParticles.quadraticBezier(p0, p1, p2,
                firstStep / (double) SUBDIVISIONS_PER_SEGMENT);

        for (int i = firstStep + 1; i <= SUBDIVISIONS_PER_SEGMENT; i++)
        {
            double t = i / (double) SUBDIVISIONS_PER_SEGMENT;
            Vec3 next = WingTrailParticles.quadraticBezier(p0, p1, p2, t);
            out.add(new Segment(prev, next, spawnTick, colorRgb));
            prev = next;
        }
    }

    /**
     * 把一条线段展开成一个三角带 quad 写进 consumer。
     *
     * <p>展开思路（只取参考思路，不抄代码）：对每条线段
     * {@code side = normalize(tangent × 视线方向)}，再以
     * {@code ±side × HALF_WIDTH} 铺出四顶点 quad（QUADS 模式恰好 4 个顶点）；
     * 法线取 {@code tangent × side} 用于原管线的逐面光照。</p>
     */
    private static void renderSegment(VertexConsumer consumer,
                                      PoseStack.Pose pose,
                                      Segment segment,
                                      Vec3 cameraPos,
                                      double baseAlpha)
    {
        Vec3 a = segment.a.subtract(cameraPos);
        Vec3 b = segment.b.subtract(cameraPos);
        Vec3 mid = a.add(b).scale(0.5D);

        // 近处淡入：离相机太近时丝带从 0 线性升到 1，避免怼脸时的一截粗线。
        double dist = mid.length();
        double fadeIn = 1.0D;

        if (dist < FADE_IN_DISTANCE)
        {
            fadeIn = dist <= 1.0E-5D ? 0.0D : dist / FADE_IN_DISTANCE;
        }

        double alpha = baseAlpha * fadeIn;

        if (alpha <= 0.01D)
        {
            return;
        }

        Vec3 tangent = segment.b.subtract(segment.a);
        double tangentLen = tangent.length();
        Vec3 dir = tangentLen > 1.0E-5D
                ? tangent.scale(1.0D / tangentLen)
                : new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 view = dist > 1.0E-5D ? mid.scale(1.0D / dist) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = sideVector(dir, view);

        Vec3 a1 = a.add(side);
        Vec3 a2 = a.subtract(side);
        Vec3 b1 = b.add(side);
        Vec3 b2 = b.subtract(side);

        // 面法线（tangent × side 已是单位向量：dir、side 相互垂直且均归一）。
        // dir.cross(side) 返回 mojmap Vec3，需先转到 joml Vector3f 再归一。
        Vec3 crossVec = dir.cross(side);
        Vector3f normal = new Vector3f((float) crossVec.x, (float) crossVec.y, (float) crossVec.z).normalize();
        int argb = (segment.colorRgb & 0xFFFFFF) | ((int) Math.round(alpha * 255.0D) << 24);

        emit(consumer, pose, a1, argb, normal);
        emit(consumer, pose, b1, argb, normal);
        emit(consumer, pose, b2, argb, normal);
        emit(consumer, pose, a2, argb, normal);
    }

    /**
     * 求丝带的横向铺开向量（单位向量 × {@link #HALF_WIDTH}）。
     *
     * <p>主路径 {@code tangent × view}；若丝带正好正对相机（叉乘退化），
     * 依次用 {@code world up} / {@code world forward} 兜底，保证永远有定义。</p>
     */
    private static Vec3 sideVector(Vec3 dir, Vec3 view)
    {
        Vec3 side = dir.cross(view);
        double len = side.length();

        if (len > 1.0E-5D)
        {
            return side.scale(HALF_WIDTH / len);
        }

        Vec3 fallback = dir.cross(new Vec3(0.0D, 1.0D, 0.0D));
        double fallbackLen = fallback.length();

        if (fallbackLen > 1.0E-5D)
        {
            return fallback.scale(HALF_WIDTH / fallbackLen);
        }

        return new Vec3(0.0D, 0.0D, HALF_WIDTH);
    }

    /** 写一个顶点（NEW_ENTITY 格式全字段显式设置，避免吃到接口默认值）。 */
    private static void emit(VertexConsumer consumer, PoseStack.Pose pose, Vec3 v, int argb, Vector3f normal)
    {
        consumer.addVertex(pose, (float) v.x, (float) v.y, (float) v.z)
                .setColor(argb)
                .setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, normal);
    }

    /** 客户端世界的当前游戏刻（渲染侧用）；还没进世界时返回 -1。 */
    private static long clientGameTime()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft == null ? null : minecraft.level;

        return level == null ? -1L : level.getGameTime();
    }

    /** 一条世界坐标线段（渲染时再减相机位置），带自己的记录刻与颜色。 */
    private static final class Segment
    {
        private final Vec3 a;
        private final Vec3 b;
        private final long spawnTick;
        private final int colorRgb;

        private Segment(Vec3 a, Vec3 b, long spawnTick, int colorRgb)
        {
            this.a = a;
            this.b = b;
            this.spawnTick = spawnTick;
            this.colorRgb = colorRgb;
        }
    }

    /** 一个玩家的<b>整段</b> CONTOUR 历史（按刻累积，不再每 tick 替换）。 */
    private static final class Snapshot
    {
        /** 线段队列：队头最老、队尾最新（tick 线程追加 / 渲染线程弱一致遍历）。 */
        private final Deque<Segment> segments = new ConcurrentLinkedDeque<>();

        /** 最近一次记录的时间；超过 lifetimeTicks 没再记录就被 {@link #prune} 收走。 */
        private volatile long lastRecordTick;

        /** 存活时长（ tick），来自配置 {@code wingTrailLifetime}。 */
        private volatile int lifetimeTicks = 100;
    }
}
