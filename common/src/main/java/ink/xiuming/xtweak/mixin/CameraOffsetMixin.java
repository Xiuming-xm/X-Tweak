package ink.xiuming.xtweak.mixin;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.CameraOffset;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 相机微偏移 —— 在 {@code Camera.setup} 的 <b>RETURN</b> 上叠加
 * {@link CameraOffset} 算出的「俯仰 + 翻滚 + 极小位置偏移」（旋转为主，2026-10-17 重写）。
 *
 * <h2>1. 为什么还是 setup 的 RETURN</h2>
 *
 * <p>javap 实测 1.21.11：
 * {@code public void setup(Level, Entity, boolean, boolean, float)}（第 3 个参数 = detached，
 * 即第三人称），RETURN 时原版已经依次写完
 * {@code setRotation(viewYRot, viewXRot)} → {@code setPosition(lerp(xo, x) …)} →
 * 第三人称再 {@code move(-getMaxZoom(...))}。此时再叠加自己的量，不会和原版互相覆盖。</p>
 *
 * <h2>2. 俯仰走原版 setRotation，翻滚贴四元数（javap 实测依据）</h2>
 *
 * <pre>
 * protected void setRotation(float yRot, float xRot);
 *     this.xRot = xRot; this.yRot = yRot;
 *     this.rotation.rotationYXZ(π - yRot*DEG2RAD, -xRot*DEG2RAD, 0);   // ← 重建，不累加
 *     forwards/up/left = (0,0,1)/(0,1,0)/(1,0,0) 各 rotate(rotation)
 * public Quaternionf rotation();      // 返回字段本体（可以就地改）
 * public Vector3fc forwardVector();   // 同上，返回的也是字段本体
 * </pre>
 *
 * <p>所以：俯仰调用原版 {@code setRotation(yRot, xRot + pitch)}（完全复用它的数学，
 * 顺带把三个基向量算成「含俯仰」的正确值）；翻滚没有 setter，只能对
 * {@code rotation()} 做一次绕<b>本地 Z 轴</b>（视线轴）的 {@code rotateAxis}，
 * 然后按同一手法用新四元数<b>重算三个基向量</b>
 * （{@code ((Vector3f) forwardVector()).set(0,0,1).rotate(q)} 这类）。
 * 于是「看到的方向」（视矩阵）与「射线打的方向」（{@code forwardVector()}）始终一致。</p>
 *
 * <p>不用 {@code @At(value="INVOKE", target="...getMaxZoom")} 那条：那需要写
 * {@code target=}（工程硬规则第 2 条的雷区），而且只覆盖第三人称；RETURN 两种视角都覆盖，
 * 视角档位交给 {@link CameraOffset} 的子开关判断。</p>
 *
 * <h2>3. 关闭时等价</h2>
 *
 * <p>{@link CameraOffset#computeOffset} 在总开关关闭（或当前视角档位未勾选、参数为 0）时返回
 * {@code false}，本 mixin <b>第一行就 return</b>：不调 {@code setPosition}、不调
 * {@code setRotation}、不碰四元数与三个基向量，相机状态与原版完全相同。</p>
 *
 * <h2>4. 线程</h2>
 *
 * <p>{@code Camera.setup} 只在客户端渲染线程调用；{@link CameraOffset} 的缓动状态
 * 全部是静态字段，也只被这条线程读写。</p>
 */
@Mixin(Camera.class)
public abstract class CameraOffsetMixin
{
    /** 复用同一块输出数组，避免每帧分配（渲染线程单线程访问）：位置 3 + 俯仰 + 翻滚。 */
    @Unique
    private final double[] xtweak$offset = new double[5];

    @Shadow
    public abstract Vec3 position();

    @Shadow
    public abstract float xRot();

    @Shadow
    public abstract float yRot();

    /** {@code rotation()} —— 返回的是 {@code private final Quaternionf rotation} 本体。 */
    @Shadow
    public abstract Quaternionf rotation();

    /*
     * ⚠ 这三个 getter 的原版返回类型是 {@code Vector3fc}（接口），不是 {@code Vector3f}。
     * @Shadow 的描述符必须与目标等价（否则 apply 阶段 "was not located" ⇒ 启动崩溃），
     * 所以这里照原样写 Vector3fc，用到时再强转回 Vector3f（运行时就是那个字段本体）。
     */
    @Shadow
    public abstract Vector3fc forwardVector();

    @Shadow
    public abstract Vector3fc upVector();

    @Shadow
    public abstract Vector3fc leftVector();

    /** {@code setRotation(float yRot, float xRot)} —— 第 1 个参数是偏航。 */
    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "setup", at = @At("RETURN"))
    private void xtweak$applyCameraOffset(Level level, Entity entity, boolean thirdPerson,
                                          boolean inverseView, float partialTick, CallbackInfo ci)
    {
        // 视角：0 = 第一人称，1 = 第三人称，2 = 第三人称反向（与原版 thirdPerson/inverseView 对应）
        int perspective = thirdPerson ? (inverseView ? 2 : 1) : 0;

        Vec3 velocity = entity.getDeltaMovement();

        double[] out = CameraOffset.offset();

        boolean ok = CameraOffset.onCameraUpdate(
                velocity.x, velocity.y, velocity.z,
                this.yRot(), this.xRot(), perspective,
                ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.FIRST_PERSON.getBooleanValue(),
                ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.THIRD_PERSON.getBooleanValue());

        if (ok == false)
        {
            return;
        }

        // 位置偏移（参考实现里 position 恒为 0，这里保留接口但当前不产生位移）
        double offsetX = out[0];
        double offsetY = out[1];
        double offsetZ = out[2];

        // 欧拉角偏移：pitch / yaw / roll
        double pitch = out[3];
        double yaw = out[4];
        double roll = out[5];

        if (offsetX != 0.0D || offsetY != 0.0D || offsetZ != 0.0D)
        {
            this.setPosition(this.position().add(offsetX, offsetY, offsetZ));
        }

        if (pitch != 0.0D || yaw != 0.0D)
        {
            this.setRotation(this.yRot() + (float) yaw, this.xRot() + (float) pitch);
        }

        if (roll != 0.0D)
        {
            Quaternionf quaternion = this.rotation();

            // 绕本地 Z 轴（视线轴）旋转 —— 只改「画面朝向」，不改变视线方向本身
            quaternion.rotateAxis((float) Math.toRadians(roll), 0.0F, 0.0F, 1.0F);

            // 基向量与四元数保持一致（这三个 getter 返回的都是字段本体）
            ((Vector3f) this.forwardVector()).set(0.0F, 0.0F, 1.0F).rotate(quaternion);
            ((Vector3f) this.upVector()).set(0.0F, 1.0F, 0.0F).rotate(quaternion);
            ((Vector3f) this.leftVector()).set(1.0F, 0.0F, 0.0F).rotate(quaternion);
        }
    }
}
