package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.SimplexNoise;

/**
 * <b>相机微偏移</b>（2026-10-17 新增；同日 ② 重写为「旋转为主」）。
 *
 * <h2>1. 旧实现为什么「基本没效果」</h2>
 *
 * <p>上一版只做<b>位置</b>偏移：{@code |offset| = min(速度 × 0.15 × 强度, 0.08 格)}。
 * 0.08 格 ≈ 1.6 厘米（玩家高 1.8 格），在 60° 视角下相当于画面平移不到 2 像素，
 * 而位置偏移又完全不影响视线方向 —— 所以肉眼几乎看不出来，用户的判断是对的。</p>
 *
 * <h2>2. 另一种实现思路：纯视角旋转</h2>
 *
 * <p>它的主体是<b>视角旋转</b>，全部以「度」为单位写进 {@code eulerRot}，再由
 * {@code Camera} 上的注入把差量贴回相机的四元数：</p>
 *
 * <ul>
 *   <li>垂直速度 → 俯仰：{@code velocity.y × 2.5}，带 0.4 的死区
 *       （压掉粘液块抖动）与独立缓动；</li>
 *   <li>侧移 → 翻滚：{@code -forwardRelVel.x × 10.0} 度 / (格/刻)；</li>
 *   <li>转向 → 翻滚：每帧累计 {@code yawDelta × 0.0048}，钳到 ±1、
 *       经 easeInOutCubic 映射后 × 1.25×1.25 ≈ <b>±1.56 度</b>；</li>
 *   <li>噪声摇晃：两个 SimplexNoise 通道（强度 0.6 度、频率 0.16）。</li>
 * </ul>
 *
 * <p>这正是「看得见」的原因：疾跑 0.3 格/刻 × 7 ≈ <b>2.1 度</b>俯仰，转向再加 1.5 度翻滚，
 * 量级是旧位置偏移的几十倍。注意那条思路里 {@code addRotation(pitch, yaw)}
 * <b>只回贴了俯仰与偏航</b>，翻滚分量其实被丢掉了 ——
 * 本实现把翻滚真正应用上去（见第 3 节），这是本实现的<b>有意增强</b>。</p>
 *
 * <h2>3. 本实现（只有一条主链，四个旋钮）</h2>
 *
 * <ol>
 *   <li><b>速度先钳制</b>：三个轴的 {@code deltaMovement} 各钳到 ±速度上限
 *       （默认 0.35 格/刻 ≈ 7 m/s；走路 0.21、疾跑 0.28 都碰不到，只有鞘翅高速会被钳住）；</li>
 *   
 *         <li>垂直速度 → 俯仰（系数 ×0.35，带 0.05 格/刻死区，压掉台阶/粘液块抖动）；</li>
 *         <li>侧移速度 → 翻滚（系数 ×1.4）：向右平移 ⇒ 相机「往右压」；</li>
 *         <li>转向 → 翻滚：每帧偏航差量累计（{@code ×0.045}，钳到 ±1 后按
 *             「最大旋转偏移 ×0.45」缩放，并按 {@code e^{-6dt}} 自动回正）；</li>
 *       </ul></li>
 *   <li><b>缓动</b>：一阶低通 {@code v += (target - v) × (1 - e^{-k·dt})}，
 *       {@code k = 6}（俯仰）/ {@code 9}（翻滚）1 秒，帧率无关；
 *       再叠一个随速度淡入的 SimplexNoise 摇晃（0.35 度、0.35 Hz，站着不动时为 0）；</li>
 *   <li><b>角度再钳制</b>：俯仰与翻滚都夹到 {@code ±最大旋转偏移}（默认 2.5 度）⇒
 *       速度一旦超过上限，角度就<b>完全收敛为常数</b>，不会再随鞘翅速度线性放大；</li>
 *   <li><b>位置偏移（辅）</b>：水平速度反方向拖一点，{@code 0.05 格/(格/刻)}、
 *       硬上限 0.06 格 —— 只作「惯性」的补味，单独看不出，且不会把相机推进方块。</li>
 * </ol>
 *
 * <h2>4. 落点：{@code Camera.setup} 的 RETURN（javap 实测）</h2>
 *
 * <pre>
 * public void setup(Level, Entity, boolean thirdPerson, boolean inverseView, float partialTick);
 * protected void setRotation(float yRot, float xRot);     // ← 会重建四元数与三个基向量
 * protected void setPosition(Vec3);
 * public Quaternionf rotation();                          // ← 返回的是那个字段本体
 * </pre>
 *
 * <p>RETURN 时原版已经算完 {@code xRot/yRot/position/rotation/forwards/up/left}。
 * 俯仰走原版 {@code setRotation(yRot, xRot + pitch)}（完全复用原版数学，不自己拼四元数），
 * 然后再对 {@code rotation()} 做一次绕<b>本地 Z 轴</b>（视线轴）的 {@code rotateAxis}
 * 把翻滚贴上去，并用新四元数重算三个基向量
 * （{@code (Vector3f) forwardVector()).set(0,0,1).rotate(q)} …）——
 * 于是 {@code forwards/up/left} 与视矩阵始终一致，不会出现「看到的方向」和
 * 「射线打的方向」不一致。翻滚为 0 时这三行整体跳过。</p>
 *
 * <h2>5. 关闭时与原版等价</h2>
 *
 * <p>{@link #computeOffset} 在总开关关闭、当前视角档位未勾选、强度/上限/系数为 0 时
 * 返回 {@code false} 并把内部缓动状态清零；mixin 第一行就 return ——
 * 不调 {@code setPosition}、不调 {@code setRotation}、不碰四元数，相机状态与原版完全相同。</p>
 *
 * <h2>6. 已知限制</h2>
 *
 * <ul>
 *   <li>纯客户端：只改客户端相机，不写实体、不发包，服务端视角与命中判定不受影响；</li>
 *   <li>翻滚只作用于视矩阵与三个基向量，<b>不</b>改 {@code xRot/yRot}（那两个字段仍只含原版俯仰+本功能的俯仰偏移），
 *       所以第一人称准星仍指向原版方向（翻滚本来就不改变视线方向）；</li>
 *   <li>摇晃噪声在「站着不动」时为 0，但走动时始终存在：它是「有机感」的来源，
 *       嫌晃就把强度调到 0.3 以下（噪声幅度与强度线性相关）；</li>
 *   <li>切视角（F5）那一帧的偏航差量会被当成转向，代码里用 25 度/帧的门槛把它挡掉；</li>
 *   
 * </ul>
 */
public final class CameraOffset
{
    /** 功能标识 —— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "cameraOffset";

    private static final double DEG_TO_RAD = Math.PI / 180.0D;

    /** 垂直速度 → 俯仰的相对系数（本实现取 0.35；量级参考 2.5 / 7.0 ≈ 0.36）。 */
    private static final double VERTICAL_PITCH_RATIO = 0.35D;

    /** 侧移速度 → 翻滚的相对系数（量级参考 10.0 / 7.0 ≈ 1.43）。 */
    private static final double STRAFE_ROLL_RATIO = 1.4D;

    /** 转向翻滚：每 1 度偏航差量累计多少（钳到 ±1 之后即「满舵」）。 */
    private static final double ROLL_PER_TURN_DEGREE = 0.045D;

    /** 转向翻滚最多占「最大旋转偏移」的比例（量级参考 ≈1.56 度 / 2.5 度 ≈ 0.62，这里更保守）。 */
    private static final double TURN_ROLL_MAX_RATIO = 0.45D;

    /** 转向翻滚的自动回正速率（1/秒）。 */
    private static final double TURN_ROLL_DECAY = 6.0D;

    /** 垂直速度死区（格/刻）—— 小于它就不参与俯仰，压掉台阶与粘液块抖动。 */
    private static final double VERTICAL_DEADZONE = 0.05D;

    /** 相机摇晃：满速时的幅度（度）与频率（Hz）。 */
    private static final double SWAY_AMPLITUDE = 0.35D;
    private static final double SWAY_FREQUENCY = 0.35D;

    /** 位置偏移：每 1 格/刻水平速度滞后多少格，以及硬上限（格）。 */
    private static final double POSITION_LAG_PER_SPEED = 0.05D;
    private static final double POSITION_LAG_MAX = 0.06D;

    /** 缓动速率（1/秒）：俯仰 / 翻滚。 */
    private static final double PITCH_SMOOTHING = 6.0D;
    private static final double ROLL_SMOOTHING = 9.0D;

    /** 单帧偏航变化超过这个度数（F5 / 传送）就不参与转向翻滚。 */
    private static final double MAX_TURN_STEP = 25.0D;

    /** 缓动后的俯仰 / 翻滚（度）。 */
    private static double smoothedPitch;
    private static double smoothedRoll;

    /** 转向翻滚的累计量（-1~1）。 */
    private static double turnRoll;

    /** 上一帧的相机偏航（度）。 */
    private static float lastYaw;
    private static boolean hasYaw;

    /** 连续"没动"的帧数（用累计位移判断，比单帧速度可靠）。 */
    private static int idleFrames;

    /** 上一次记录的位置与朝向。 */
    private static double lastX, lastY, lastZ;
    private static boolean hasLastPos;
    private static float lastYawForIdle;

    /** 平滑后的"活跃度"（0=待机/飞行，1=正常移动），避免开关式跳变造成抽搐。 */
    private static double activity;

    /** 上一帧的 {@code System.nanoTime()}（算 dt 用；0 = 还没采过）。 */
    private static long lastFrameNanos;

    /** 摇晃噪声的相位（随时间前进）。 */
    private static double swayPhase;

    private CameraOffset()
    {
    }

    /** 总开关（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CAMERA_OFFSET.getBooleanValue();
    }

    /**
     * 计算当前帧要叠加到相机上的偏移。
     *
     * @param entity      相机跟随的实体
     * @param thirdPerson {@code Camera.setup} 的第 3 个参数（true = 第三人称）
     * @param cameraYaw   原版已经算好的相机偏航（度），用来把速度分解成前后 / 左右
     * @param out         输出：{@code [0..2]} = 世界坐标位移（格），{@code [3]} = 俯仰（度），
     *                    {@code [4]} = 翻滚（度）
     * @return {@code false} = 这一帧不生效（开关关闭 / 视角档位未勾选 / 参数为 0 / 没有实体）
     */
    public static boolean computeOffset(Entity entity, boolean thirdPerson, float cameraYaw, double[] out)
    {
        if (isEnabled() == false || entity == null || out.length < 5)
        {
            reset();

            return false;
        }

        if (thirdPerson)
        {
            if (PersonalConfig.CameraOffset.THIRD_PERSON.getBooleanValue() == false)
            {
                reset();

                return false;
            }
        }
        else if (PersonalConfig.CameraOffset.FIRST_PERSON.getBooleanValue() == false)
        {
            reset();

            return false;
        }

                  // ① 飞行时按"待机"处理（软处理：让活跃度淡出，避免突然跳变）。
          boolean forcedIdle = entity instanceof net.minecraft.world.entity.player.Player player
                  && player.getAbilities() != null
                  && player.getAbilities().flying;

          // ② 待机判定（累计位移）：单帧速度有噪声（落地/摩擦），所以看最近几帧
          //    有没有真的移动或转视角；连续几帧几乎不动 ⇒ 活跃度淡出。
          //
          //    ⚠️ 视角用 <b>cameraYaw</b>（相机朝向）而不是 entity.getYRot()：
          //    站着不动转头时，身体朝向不变而相机在转 —— 用身体朝向会把"正在转头"
          //    误判成"待机"，activity 掉到 0 再被 reset 清零，
          //    表现就是用户报的「前半段正常、回正瞬间跳回」。
          double px = entity.getX();
          double py = entity.getY();
          double pz = entity.getZ();
          float yawNow = cameraYaw;

          if (hasLastPos)
          {
              double moved = Math.abs(px - lastX) + Math.abs(py - lastY) + Math.abs(pz - lastZ);
              double turned = Math.abs(Mth.wrapDegrees(yawNow - lastYawForIdle));

              idleFrames = (moved < 0.002D && turned < 0.05D) ? idleFrames + 1 : 0;
          }
          else
          {
              hasLastPos = true;
              idleFrames = 0;
          }

          lastX = px;
          lastY = py;
          lastZ = pz;
          lastYawForIdle = yawNow;

          boolean idle = forcedIdle || idleFrames >= 3;

          double target = idle ? 0.0D : 1.0D;
          double blend = Mth.clamp(frameDeltaSeconds() * 8.0D, 0.0D, 1.0D);
          activity += (target - activity) * blend;

          // ⚠️ 这里以前会 `reset()`（把 smoothedPitch / smoothedRoll 硬清零）。
          // 用户实测的后果就是「转头偏移前半段正常，回正时瞬间跳回」——
          // 因为 activity 一旦掉到阈值以下，偏移不是"淡出"而是"瞬间归零"。
          // 现在**不 reset**：让 activity 继续衰减、smoothed 值按自身平滑系数自然收敛到 0，
          // 全程连续，不存在跳变。activity 极小时输出本身已经不可见。

          double strength = PersonalConfig.CameraOffset.STRENGTH.getDoubleValue() * activity;
        double maxRotation = PersonalConfig.CameraOffset.MAX_ROTATION.getDoubleValue();
        double degreesPerSpeed = PersonalConfig.CameraOffset.DEGREES_PER_SPEED.getDoubleValue();
        double speedCap = PersonalConfig.CameraOffset.SPEED_CAP.getDoubleValue();

        if (strength <= 0.0D || maxRotation <= 0.0D || degreesPerSpeed <= 0.0D)
        {
            reset();

            return false;
        }

        double dt = frameDeltaSeconds();
        Vec3 delta = entity.getDeltaMovement();
        double cap = Math.max(0.01D, speedCap);

        // ① 速度先钳制：超过上限后输入不再增长（高速收敛的第一层）
        double vx = Mth.clamp(delta.x, -cap, cap);
        double vy = Mth.clamp(delta.y, -cap, cap);
        double vz = Mth.clamp(delta.z, -cap, cap);

        double yawRad = cameraYaw * DEG_TO_RAD;
        double sin = Math.sin(yawRad);
        double cos = Math.cos(yawRad);

        // 官方映射下 yaw=0 朝 +Z：前向 = (-sin, 0, cos)，右向 = (-cos, 0, -sin)
        double forward = -vx * sin + vz * cos;
        double right = -vx * cos - vz * sin;
        double vertical = Math.abs(vy) < VERTICAL_DEADZONE ? 0.0D : vy;

        double scale = degreesPerSpeed * strength;

        // ② 速度 → 角度
        double pitchTarget = (forward + vertical * VERTICAL_PITCH_RATIO) * scale;

        if (hasYaw)
        {
            double yawStep = Mth.wrapDegrees(cameraYaw - lastYaw);

            turnRoll = Math.abs(yawStep) <= MAX_TURN_STEP
                    ? Mth.clamp(turnRoll + yawStep * ROLL_PER_TURN_DEGREE, -1.0D, 1.0D)
                    : 0.0D;
        }

        lastYaw = cameraYaw;
        hasYaw = true;
        turnRoll *= Math.exp(-TURN_ROLL_DECAY * dt);

        double rollTarget = right * STRAFE_ROLL_RATIO * scale
                + turnRoll * maxRotation * TURN_ROLL_MAX_RATIO;

        // ③ 缓动（帧率无关的一阶低通）
        smoothedPitch += (pitchTarget - smoothedPitch) * smoothingFactor(PITCH_SMOOTHING, dt);
        smoothedRoll += (rollTarget - smoothedRoll) * smoothingFactor(ROLL_SMOOTHING, dt);

        // ④ 随速度淡入的摇晃（站着不动时为 0）
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double speedRatio = Mth.clamp(speed / cap, 0.0D, 1.0D);

        swayPhase += dt * SWAY_FREQUENCY * Math.PI * 2.0D;

        double sway = SimplexNoise.noise((float) swayPhase, 1337.0F) * SWAY_AMPLITUDE * strength * speedRatio;
        double swayRoll = SimplexNoise.noise((float) swayPhase, 6969.0F) * SWAY_AMPLITUDE * 0.6D * strength * speedRatio;

        // ⑤ 角度再钳制（高速收敛的第二层：到上限后就是常数）
        double pitch = Mth.clamp(smoothedPitch + sway, -maxRotation, maxRotation);
        double roll = Mth.clamp(smoothedRoll + swayRoll, -maxRotation, maxRotation);

        // ⑥ 位置偏移（辅）：沿水平速度反方向拖一点
        double horizontal = Math.sqrt(vx * vx + vz * vz);
        double magnitude = Math.min(horizontal * POSITION_LAG_PER_SPEED, POSITION_LAG_MAX);

        out[0] = horizontal > 1.0E-4D ? -(vx / horizontal) * magnitude : 0.0D;
        out[1] = Mth.clamp(-vy * POSITION_LAG_PER_SPEED * 0.5D, -POSITION_LAG_MAX, POSITION_LAG_MAX);
        out[2] = horizontal > 1.0E-4D ? -(vz / horizontal) * magnitude : 0.0D;
        out[3] = pitch;
        out[4] = roll;

        return true;
    }

    /** 重置缓动状态（功能关闭 / 视角档位未勾选时调用，保证下次开启从 0 缓入）。 */
    public static void reset()
    {
        smoothedPitch = 0.0D;
        smoothedRoll = 0.0D;
        turnRoll = 0.0D;
        lastYaw = 0.0F;
        hasYaw = false;
        lastFrameNanos = 0L;
        swayPhase = 0.0D;
    }

    /** 帧间隔（秒），首帧按 60 FPS 估计，并夹到 1~100 ms 之间。 */
    private static double frameDeltaSeconds()
    {
        long now = System.nanoTime();
        double dt = lastFrameNanos == 0L ? (1.0D / 60.0D) : (now - lastFrameNanos) / 1.0E9D;

        lastFrameNanos = now;

        return Mth.clamp(dt, 0.001D, 0.1D);
    }

    /** 一阶低通的单帧系数：{@code 1 - e^{-rate·dt}}（帧率无关）。 */
    private static double smoothingFactor(double ratePerSecond, double dt)
    {
        return 1.0D - Math.exp(-ratePerSecond * dt);
    }
}
