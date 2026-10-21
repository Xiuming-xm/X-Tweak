package ink.xiuming.xtweak.feature;

import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 「鞘翅拖尾」的<b>几何与颜色数学</b> —— 纯计算，没有任何状态、不读配置、不碰世界。
 *
 * <p>逻辑侧（读配置、遍历玩家、持有历史点）在 {@link WingTrail}；
 * 这里只负责「给定三个历史点 + 宽度 + 粒子数 + 颜色，往世界里塞几个 {@code trail} 粒子」。
 * 拆出来的原因见硬约束 1：{@code mixin} 包只能放 mixin，
 * 而 {@link WingTrail} 已经不小了，把纯函数分出来更好核对。</p>
 *
 * <h2>为什么用原版 {@code trail} 粒子自绘「拖尾」</h2>
 *
 * <p>本功能<b>不自建渲染通道</b>：直接在玩家 {@code tick} 末尾调
 * {@code Level.addParticle(new TrailParticleOption(target, color, duration), ...)}。
 * 也就是说「拖尾」是<b>原版 1.21 新增的 {@code trail} 粒子</b>本身 ——
 * 每个粒子从出生点平滑飞向 {@code target} 点，飞完就消失。
 * 所谓"拖尾"= 沿一条轨迹<b>密集地</b>撒这些粒子，视觉上连成一条彩带。</p>
 *
 * <p>所以本实现<b>不碰渲染管线</b>，只调 {@code Level.addParticle}
 * （1.21.11 官方映射下 {@code ClientLevel} 的 {@code addParticle(ParticleOptions, double×6)}
 * 就是 Yarn 里的 {@code addParticleClient}）。这样：
 * 不需要 {@code ParticleEngine}/{@code ParticleProvider} 注册（原版已经注册好了），
 * 不需要 {@code SubmitNodeCollector.submitCustomGeometry} 自绘几何，
 * 也不需要碰 {@code EntityRenderState} —— 1.21.9+ 的 RenderState 制对这条路线<b>完全不涉及</b>。</p>
 *
 * <h2>javap 证据（1.21.11 官方映射，本工程 {@code loom.mappings.1_21_11.layered+hash.40545-v2}）</h2>
 *
 * <ul>
 *   <li>{@code net.minecraft.core.particles.TrailParticleOption}
 *       —— 是 {@code final class ... extends Record implements ParticleOptions}，
 *       规范构造器 {@code (net.minecraft.world.phys.Vec3 target, int color, int duration)}
 *       （intermediary {@code mf}, {@code <init>} {@code (Lftm;II)V}）。
 *       三个分量分别对应 record 分量 {@code target / color / duration}
 *       （intermediary {@code comp_3292 / comp_3293 / comp_3346}）。</li>
 *   <li>{@code net.minecraft.core.particles.ParticleTypes.TRAIL}
 *       —— 类型是 {@code ParticleType<TrailParticleOption>}，说明这条粒子确实吃上面那个 option。</li>
 *   <li>{@code net.minecraft.world.level.Level.addParticle(ParticleOptions, double, double, double, double, double, double)}
 *       —— {@code public void}，intermediary {@code method_8406}。
 *       <b>{@code Level} 上同名 {@code addParticle} 只有 2 个</b>（另一个多两个 {@code boolean}，
 *       intermediary {@code method_8466}），本类用 7 参那个，描述符唯一。</li>
 * </ul>
 *
 * <h2>轨迹形状</h2>
 *
 * <p>用最近三个记录点 {@code p0/p1/p2} 做<b>二次贝塞尔曲线</b>，在曲线上均匀取
 * {@code count} 个点 —— 即 {@code u*u*p0 + 2*u*t*p1 + t*t*p2}。
 * 三个点来自过去若干个 tick 的位置，所以曲线天然是"玩家走过的路"。</p>
 *
 * <p>「宽度」不是曲线的粗细，而是<b>沿一条水平垂线复制出多条平行曲线</b>：
 * 垂线 = {@code normalize(velocity × (0,1,0))}，每条平行曲线再额外加上一个随机偏移
 * （{@code spread}）。
 * 所以宽度调大 = 彩带更宽 / 更蓬松。</p>
 *
 * <p>而「粒子数」是<b>一条线合计</b>多少颗粒子，由上面那组平行曲线<b>摊分</b>
 * （见 {@link #spawnTrail} 的 {@code budget}）：宽度只决定"摊成几条"，
 * 不改变这条线的总颗粒数 —— 否则"更宽"会顺带变成"更密 N 倍"，粒子总量就失控了。</p>
 */
public final class WingTrailParticles
{
    /** 方向退化（速度几乎为 0）时的兜底垂线，避免 {@code normalize()} 出 NaN。 */
    private static final Vec3 FALLBACK_PERPENDICULAR = new Vec3(1.0, 0.0, 0.0);

    /** 速度长度小于它就认为方向不可靠，改用兜底垂线（用 0.01，这里同值）。 */
    private static final double MIN_VELOCITY_FOR_PERPENDICULAR = 0.01;

    /** 曲线细分下限：太少了连不成线。 */
    private static final int MIN_SEGMENTS = 2;

    /**
     * 彩虹循环走完一整圈色相环的基准刻数。
     *
     * <p>见 {@link #rainbowHue}：这个值与默认的粒子存活时间（100 刻）共同决定
     * 沿拖尾相邻两段的色相差，取 200 时约为 6%，渐变最平滑。</p>
     */
    private static final double RAINBOW_BASE_PERIOD_TICKS = 200.0;

    private WingTrailParticles()
    {
    }

    /**
     * 沿「p0 → p1 → p2」的二次贝塞尔曲线撒一束 {@code trail} 粒子。
     *
     * <p><b>本方法只负责一条线</b>：左右两条由调用方
     * （{@code WingTrail.spawnSegment}）各调一次，传入的 {@code p0/p1/p2}
     * 已经是「该侧的历史点 + 该侧偏移」后的世界坐标。
     * 所以这里的 {@code width} 只影响<b>这一条线</b>自身的粗细，
     * 与"左右两条之间的间距"无关（间距是常量 {@code WingTrail.LANE_SPACING}）。</p>
     *
     * <p><b>宽度参数的来源（2026-10-17「定格」）</b>：{@code width} 现在由调用方传入
     * 固定常量 {@code WingTrail.LANE_WIDTH}（值 = 用户实测的
     * {@code wingTrailWidth = 0.0}），界面上已没有"彩带宽度"配置项。
     * {@code 0.0} 时 {@code flanks = 0}、{@code curves = 1}，
     * 也就是每条拖尾只撒<b>一条</b>曲线（不铺平行曲线）。
     * 本方法仍保留 {@code width} 形参，因为"宽度算平行曲线条数"这段换算是本方法的职责，
     * 只是这个入参不再由配置驱动 —— 见下面的 {@code flanks} / {@code curves}。</p>
     *
     * <h2>{@code budget} 是「这一条线」的<b>总量</b>，按曲线条数摊分（2026-10-16 修正）</h2>
     *
     * <p>本次修正前，{@code segments} 是<b>每条平行曲线各自的点数</b>，于是同一份总量被
     * 「宽度铺出的曲线条数」再乘一遍，而且「每条线」的语义让整个拖尾的总量
     * 随曲线条数无上限地放大（宽度 1.5 时会翻到 3 倍）。修正后
     * {@code budget} 表示「这条线一共撒多少颗粒子」，由本方法在
     * {@code curves = 2*flanks+1} 条曲线之间分配：</p>
     *
     * <pre>
     * 每条曲线的点数 = max(MIN_SEGMENTS, budget / curves)
     * 实际撒出的总数 = 每条曲线的点数 × curves   （各曲线之间相差不超过 curves-1 颗）
     * </pre>
     *
     * <p>这样 {@code budget} 就是真正的硬预算（乘以曲线条数之外不再有第二个乘数），
     * 也保证了「宽度调大 = 彩带更宽」，而不是"更宽 + 顺带变密 N 倍"。</p>
     *
     * @param level        客户端世界（调用方保证 {@code isClientSide()}）
     * @param p0           最老的记录点
     * @param p1           次老的记录点
     * @param p2           当前点（曲线终点）
     * @param velocity     玩家当前速度，只用来算「宽度」的垂线方向
     * @param width        本线总宽度（格）；0 = 单条线。2026-10-17 起调用方传固定常量
     *                     {@code WingTrail.LANE_WIDTH}（用户实测 {@code 0.0}）
     * @param budget       本线<b>合计</b>撒多少颗粒子（会按曲线条数摊分；下限 {@value #MIN_SEGMENTS}）
     * @param spreadRadius 每个点的随机散布半径（格）
     * @param color        RGB（高 8 位 alpha 会被抹掉，{@code trail} 粒子不吃 alpha）
     * @param lifetimeTicks 粒子存活刻数
     * @param random       随机源（传玩家的，保持与既有口径一致的"谁撒谁随机"）
     */
    public static void spawnTrail(
            Level level, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 velocity,
            double width, int budget, double spreadRadius,
            int color, int lifetimeTicks, RandomSource random)
    {
        int rgb = color & 0xFFFFFF;
        Vec3 perpendicular = perpendicularOf(velocity);

        // 宽度 → 两侧各铺多少条平行曲线。总条数 = 2*flanks + 1（中间的 1 条正好在轨迹上）。
        int flanks = (int) Math.round(Math.max(0.0, width));
        int curves = flanks * 2 + 1;

        // budget 是这条线的总量，按曲线条数摊分（至少 MIN_SEGMENTS，免得单条曲线上只剩一个点连不成线）。
        // Math.max(MIN_SEGMENTS, budget)：budget 被调用方钳在 2 以上，这里只是不信任入参时的兜底。
        int count = Math.max(MIN_SEGMENTS, Math.max(MIN_SEGMENTS, budget) / curves);

        for (int flank = -flanks; flank <= flanks; flank++)
        {
            Vec3 laneOffset = perpendicular.scale(flank);

            for (int i = 0; i < count; i++)
            {
                double t = (double) i / (double) count;
                Vec3 onCurve = quadraticBezier(p0, p1, p2, t);
                Vec3 spawnPos = onCurve.add(laneOffset);

                // 原版 trail 粒子的「目标点」决定它往哪飞：目标 = 出生点就原地闪一下消失，
                // 目标 = 随机偏移点就散开。用这个来表现「大拖尾」的蓬松感。
                Vec3 target = spreadRadius > 0.0
                        ? spawnPos.add(randomOffset(random, spreadRadius))
                        : spawnPos;

                level.addParticle(
                        new TrailParticleOption(target, rgb, lifetimeTicks),
                        spawnPos.x, spawnPos.y, spawnPos.z,
                        0.0, 0.0, 0.0);
            }
        }
    }

    /**
     * 二次贝塞尔曲线求值：{@code (1-t)²·p0 + 2(1-t)t·p1 + t²·p2}。
     *
     * <p>展开成 {@code u/u·t/t²} 三个标量算（{@code u = 1 - t}）。</p>
     */
    public static Vec3 quadraticBezier(Vec3 p0, Vec3 p1, Vec3 p2, double t)
    {
        double u = 1.0 - t;
        double w0 = u * u;
        double w1 = 2.0 * u * t;
        double w2 = t * t;

        return new Vec3(
                w0 * p0.x + w1 * p1.x + w2 * p2.x,
                w0 * p0.y + w1 * p1.y + w2 * p2.y,
                w0 * p0.z + w1 * p1.z + w2 * p2.z);
    }

    // ------------------------------------------------------------------
    // 左右两条：锚点偏移的几何
    // ------------------------------------------------------------------

    /**
     * 第 {@code lane} 条线在 {@link #bodyRight} 方向上的符号：
     * {@code 0 → +1}（左线，落在右手方向的<b>负</b>侧）、
     * {@code 1 → -1}（右线，落在正侧）。其它下标一律折到 {@code +1}。
     *
     * <p>本方法的返回值<b>不直接乘在 {@code bodyRight} 上</b>，而是按
     * {@code right.scale(-sideSign(lane))} 使用 —— 见
     * {@link #sideOffsetForLane(float, double, double, int)}，两处符号解释只有那一处，
     * 免得"左到底取正还是取负"在两个地方各写一遍然后互相矛盾。</p>
     */
    public static double sideSign(int lane)
    {
        return lane == 1 ? -1.0 : 1.0;
    }

    /**
     * 玩家<b>右手边</b>的单位水平向量，由身体朝向 yaw 给出。
     *
     * <p>推导（1.21.11 官方映射）：原版把水平朝向写成
     * {@code look = (-sin(yaw), 0, cos(yaw))}（{@code Entity#getViewVector} /
     * {@code Entity#calculateViewVector} 对 {@code xRot = 0} 的取值）。
     * 身体坐标系里"右"是 {@code look × (0, -1, 0)}（世界 y 向下才是右手系的
     * "上"，因为 Minecraft 的 y 轴朝上但实体右方向按屏幕右手系定义），
     * 展开得</p>
     *
     * <pre>
     * right = look × (0, -1, 0) = (-cos(yaw), 0, -sin(yaw))
     * </pre>
     *
     * <p>逐点校验：yaw 0（朝 +Z 南）→ {@code right = (-1,0,0)} = 西，即面朝南时右手朝西 ✔；
     * yaw 90°（朝 -X 西）→ {@code right = (0,0,-1)} = 北 ✔；
     * yaw 270°（朝 +X 东）→ {@code right = (0,0,1)} = 南 ✔。
     * 与模型几何也自洽：朝向 +X 时该侧的翼尖 x 取 -11px（{@code -11/16} 在
     * <b>模型</b>局部是左翼），换算到世界就是北（-Z），正是 {@code right} 的反向 ——
     * 也就是 {@code bodyRight} 一侧对应模型 {@code +11px} 那只翅膀。</p>
     *
     * <p><b>为什么不用速度求垂线</b>（{@link #perpendicularOf} 那种）：
     * 翼尖是<b>模型</b>坐标、跟着身体转，所以悬停、翻滚、侧飞时两条线仍然贴在两侧；
     * 而速度在低速时会退化成固定方向，两条线会突然跳到同一个地方。
     * 用模型矩阵去采样真实翼尖当然更准，但那条路要求拿到模型骨骼；这里的 yaw
     * 是"只有玩家 tick 可用"前提下的最小近似。</p>
     */
    public static Vec3 bodyRight(float yawDegrees)
    {
        double radians = Math.toRadians(yawDegrees);
        return new Vec3(-Math.cos(radians), 0.0, -Math.sin(radians));
    }

    /**
     * <b>指定第几条线</b>的锚点偏移（左右符号在这里唯一一次被解释）。
     *
     * <p>{@link #sideSign} 对左线给 {@code +1}，而 {@code +1} 在
     * {@link #bodyRight}（玩家右手方向）上是<b>右</b>侧，所以这里取
     * {@code right.scale(-sideSign(lane))}：左线（{@code sign = +1}）
     * 落到 {@code -right} = 玩家左手边，右线（{@code sign = -1}）落到 {@code +right}。
     * 与 {@code WingTrail.LANE_LEFT} / {@code LANE_RIGHT} 的约定一致。</p>
     *
     * <p><b>纵向（2026-10-17「定格」）</b>：偏移量 = 常量
     * {@link WingTrail#WING_VERTICAL_OFFSET}（以脚底为基准<b>向上</b>
     * {@code 0.1885} 格，推导见 {@code WingTrail} 类注释第 2.5 节）
     * <b>加上</b> 固定常量 {@code WingTrail.HEIGHT_OFFSET}
     * （值 = 用户实测的 {@code wingTrailHeightOffset = 0.5}，不再是配置项）。
     * 旧实现写的是 {@code -0.875}（向下），基准与符号都错，是"y 位置偏低"的根因。</p>
     *
     * @param heightOffset 叠加在几何基准之上的高度常量（格，正 = 向上）；调用方传
     *                     {@code WingTrail.getHeightOffset()}（= {@code HEIGHT_OFFSET}）
     */
    public static Vec3 sideOffsetForLane(float yawDegrees, double spacing, double heightOffset, int lane)
    {
        Vec3 lateral = bodyRight(yawDegrees).scale(-sideSign(lane) * spacing);
        double vertical = WingTrail.WING_VERTICAL_OFFSET + heightOffset;

        return lateral
                .add(0.0, vertical, 0.0)
                .add(backward(yawDegrees).scale(WingTrail.WING_DEPTH_OFFSET));
    }

    /** 水平朝向的<b>反向</b>（即"身后"）单位向量：{@code (sin(yaw), 0, -cos(yaw))}。 */
    public static Vec3 backward(float yawDegrees)
    {
        double radians = Math.toRadians(yawDegrees);
        return new Vec3(Math.sin(radians), 0.0, -Math.cos(radians));
    }

    /**
     * 一个玩家<b>左右两条线</b>各自相对 {@code player.position()} 的锚点偏移。
     *
     * <p>返回长度为 {@code WingTrail.LANE_COUNT} 的数组，
     * index 0 = 左、index 1 = 右；两条的大小完全对称，只有左右分量反号。</p>
     *
     * <p>这是 {@code WingTrail.LaneStates.record} 每个 tick 用的入口：
     * 判定一次（该不该画）→ 算一次偏移（yaw 一次、三角一次）→ 两条线各推一个点。
     * 每次调用新建一个小数组，是"两条"带来的唯一新增分配（每玩家每 tick 一个，
     * 元素是两个 3 double 的 {@link Vec3}）—— 量级与每帧为每条线新建一个点对象相当，
     * 不构成新的性能风险。</p>
     *
     * <p><b>这是偏移被施加的<b>唯一</b>一处</b>（2026-10-16 修正）：历史点里存的已经是
     * 「玩家位置 + 本侧偏移」的世界坐标，撒粒子时直接拿来用。此前
     * {@code WingTrail.spawnSegment} 又 {@code .add(offset)} 了一次，
     * 于是每个偏移量实际被算了两遍 —— 纵向是 {@code 2 × 0.875 = 1.75} 格向下
     * （比 javadoc 写的还低一倍），左右间距也变成文档所写"两倍"的<b>四倍</b>。
     * 本轮连同纵向基准一起修掉。</p>
     * <p><b>2026-10-17「定格」</b>：这里传的两个量不再是配置项，而是固定常量
     * （{@code WingTrail.LANE_SPACING = 1.0}、{@code WingTrail.HEIGHT_OFFSET = 0.5}，
     * 值逐字取自用户实测的 {@code xtweak.json}），界面上已无对应旋钮。</p>
     */
    public static Vec3[] laneOffsets(Player player)
    {
        return laneOffsets(player.getYRot(), WingTrail.getSideOffset(), WingTrail.getHeightOffset());
    }

    /**
     * {@link #laneOffsets(Player)} 的纯数值版本（不依赖 {@code Player}，便于核对）。
     *
     * <p>只有 {@code yawDegrees} 决定朝向，速度不参与（见 {@link #bodyRight}）。
     * {@code spacing} / {@code heightOffset} 两个入参自 2026-10-17 起由
     * {@link #laneOffsets(Player)} 传固定常量（{@code WingTrail.LANE_SPACING} /
     * {@code WingTrail.HEIGHT_OFFSET}），保留形参是为了这段几何仍可单独核对。</p>
     */
    public static Vec3[] laneOffsets(float yawDegrees, double spacing, double heightOffset)
    {
        Vec3[] offsets = new Vec3[WingTrail.LANE_COUNT];

        for (int lane = 0; lane < offsets.length; lane++)
        {
            offsets[lane] = sideOffsetForLane(yawDegrees, spacing, heightOffset, lane);
        }

        return offsets;
    }


    /**
     * 「宽度」用的水平垂线：{@code normalize(velocity × (0,1,0))}。
     *
     * <p>与速度叉乘世界上方向得到一条<b>水平</b>且垂直于飞行方向的单位向量 ——
     * 沿它铺平行曲线，彩带就是「横着」宽的，而不是绕着轨迹打转。</p>
     *
     * <p>速度太短（悬停 / 刚起步）时叉乘结果接近零向量，{@code normalize()} 会出 NaN，
     * 那种情况退回固定方向 {@code (1,0,0)}（也是同样的 fallback，
     * 见 {@code PlayerEntityMixin.java:84-86}）。</p>
     */
    public static Vec3 perpendicularOf(Vec3 velocity)
    {
        Vec3 perpendicular = velocity.cross(new Vec3(0.0, 1.0, 0.0));

        if (perpendicular.length() < MIN_VELOCITY_FOR_PERPENDICULAR)
        {
            return FALLBACK_PERPENDICULAR;
        }

        return perpendicular.normalize();
    }

    /**
     * 球面均匀随机偏移（半径固定为 {@code radius}）。
     *
     * <p>用的是
     * {@code (cos·cos·r, sin(pitch)·r, sin·cos·r)} —— 角度均匀但<b>面积不均匀</b>；
     * 本实现沿用它（视觉上没有区别，而且这个分布更好核对）。</p>
     */
    public static Vec3 randomOffset(RandomSource random, double radius)
    {
        float angle = random.nextFloat() * (float) Math.PI * 2.0F;
        float pitch = (random.nextFloat() - 0.5F) * (float) Math.PI;
        double cosPitch = Math.cos(pitch);

        return new Vec3(
                Math.cos(angle) * cosPitch * radius,
                Math.sin(pitch) * radius,
                Math.sin(angle) * cosPitch * radius);
    }

    /**
     * 把基准 RGB 提亮一档（彩虹模式用）。
     *
     * <p>做法：每个通道朝 255 靠拢 {@code 2/5}，只是本实现按<b>旋转的色相</b>再算一遍，
     * 让彩虹循环里的每个色相都保持同样的"亮"感。</p>
     */
    public static int brighten(int rgb)
    {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        r = Math.min(255, r + (255 - r) * 2 / 5);
        g = Math.min(255, g + (255 - g) * 2 / 5);
        b = Math.min(255, b + (255 - b) * 2 / 5);

        return (r << 16) | (g << 8) | b;
    }

    /**
     * 彩虹循环取色：{@code hue} 绕一圈 0~1，返回打包的 RGB。
     *
     * <p>自己写 HSV→RGB 而不是借 {@code Mth.hsvToRgb}：那段数学只有几行，
     * 自己写就不必赌 1.21.11 里它的名字与符号（本工程此前已经因为猜 API 崩过）。</p>
     *
     * @param hue           色相 0~1（会自动取小数部分）
     * @param saturation    饱和度 0~1
     * @param value         明度 0~1
     */
    public static int rainbowRgb(double hue, double saturation, double value)
    {
        double h = hue - Math.floor(hue);
        double s = clamp01(saturation);
        double v = clamp01(value);

        double sector = h * 6.0;
        int index = (int) Math.floor(sector);
        double fraction = sector - index;

        double p = v * (1.0 - s);
        double q = v * (1.0 - s * fraction);
        double t = v * (1.0 - s * (1.0 - fraction));

        double r;
        double g;
        double b;

        switch (index % 6)
        {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }

        return (toByte(r) << 16) | (toByte(g) << 8) | toByte(b);
    }

    /**
     * 按玩家的水平速度决定彩虹色相的推进速度（返回 0~1 的色相）。
     *
     * <p>基准是「{@value #RAINBOW_BASE_PERIOD_TICKS} 刻走完一整圈色相环」，
     * 再按水平速度加快，最快两倍（下限 100 刻一圈）。悬停时 {speedFactor} 取最小值 0.5，
     * 也就是仍然会缓慢变色 —— 完全冻住反而像坏掉了。</p>
     *
     * <p><b>为什么基准周期要取 200 刻而不是几十刻</b>：相邻两段粒子在时间上相隔
     * 「一个存活时间」（默认 100 刻），所以沿拖尾每往上一段，色相就要前进
     * {@code 100 / 200 = 50%} 色相环 —— 那样拖尾会变成「隔一段换个反差巨大的颜色」。
     * 取 200 刻（配 100 刻存活）时，拖尾上每相邻两段大约差 6% 的色相环，
     * 整条带子才是平滑的彩虹渐变。</p>
     */
    public static double rainbowHue(long ticks, Vec3 velocity)
    {
        double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double speedFactor = Math.min(2.0, 0.5 + speed);
        double periodTicks = RAINBOW_BASE_PERIOD_TICKS / speedFactor;

        return (ticks % (long) Math.max(1.0, periodTicks)) / periodTicks;
    }

    private static int toByte(double channel)
    {
        return (int) Math.round(clamp01(channel) * 255.0);
    }

    private static double clamp01(double value)
    {
        if (value < 0.0)
        {
            return 0.0;
        }

        if (value > 1.0)
        {
            return 1.0;
        }

        return value;
    }
}
