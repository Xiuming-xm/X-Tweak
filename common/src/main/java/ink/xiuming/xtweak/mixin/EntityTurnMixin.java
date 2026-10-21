package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.AutoFlipControls;
import ink.xiuming.xtweak.feature.UnlockedCamera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * 禁用相机旋转限制 —— 把 {@code Entity} 里两处俯仰夹取（±90°）放宽到
 * {@link UnlockedCamera#pitchLimit()}（2026-10-17 新增）。
 *
 * <h2>1. 为什么是这两个方法（javap 证据见 {@link UnlockedCamera} 类注释）</h2>
 *
 * <ul>
 *   <li>{@code Entity.setXRot(float)}：原版 {@code this.xRot = Math.clamp(xRot % 360.0F,
 *       -90.0F, 90.0F)} —— 第一处夹取；</li>
 *   <li>{@code Entity.turn(double, double)}：先 {@code setXRot(getXRot() + xRotDelta * 0.15F)}，
 *       再对 {@code xRot} 与 {@code xRotO} 各 {@code Mth.clamp(..., -90.0F, 90.0F)} ——
 *       鼠标视角走的正是这条（{@code MouseHandler.turnPlayer → LocalPlayer.turn → Entity.turn}），
 *       所以只改 {@code setXRot} 会被这里再夹回去。</li>
 * </ul>
 *
 * <h2>2. 只对本地玩家生效</h2>
 *
 * <p>两个 handler 都先判 {@code this instanceof LocalPlayer}。别的实体（其它玩家 / 生物 /
 * 盔甲架）的俯仰仍按原版 ±90 处理，避免把服务端同步来的角度也放开后在渲染上出现
 * 谁都没预期过的姿态。</p>
 *
 * <h2>3. 关闭时与原版等价</h2>
 *
 * <p>开关关掉时两个 handler 都<b>第一行就 return</b>：不 cancel、不写字段、不调任何方法，
 * 原方法体一个字节都不变。</p>
 *
 * <h2>4. @At 只用 HEAD</h2>
 *
 * <p>不写任何 {@code target=}，因此不存在「Mojang 名被 Loom 二次加前缀成
 * {@code LLnet/minecraft/...}」的风险（硬规则第 2 条）。</p>
 *
 * <h2>5. 自动翻转操作的转向补偿（2026-10-17 新增，同一注入点内）</h2>
 *
 * <p>{@code turn} 的 handler 里，鼠标 yaw 增量先过一道
 * {@link AutoFlipControls#adjustYawDelta}：滑翔中且俯仰已翻过 ±90°（{@code cos(pitch) < 0}）时
 * 取反，让画面颠倒时左右转向不再反直觉；其余情况原样返回（增量不变）。
 * 该补偿只在「禁用相机旋转限制」把 pitch 放宽过 90° 后才可能触发，
 * 因为原版 ±90 夹取范围内 {@code cos(pitch)} 永远 ≥ 0。</p>
 */
@Mixin(Entity.class)
public abstract class EntityTurnMixin
{
    /** 原版私有字段（{@code setXRot} 的写入目标）。 */
    @Shadow
    private float xRot;

    /** 上一 tick 的俯仰值（公开字段，插值基准）。 */
    @Shadow
    public float xRotO;

    /** 上一 tick 的偏航值（公开字段，插值基准）。 */
    @Shadow
    public float yRotO;

    @Shadow
    public abstract float getXRot();

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract void setXRot(float xRot);

    @Shadow
    public abstract void setYRot(float yRot);

    @Shadow
    public abstract Entity getVehicle();

    /**
     * 重写鼠标转向：{@code Entity.turn(double yRotDelta, double xRotDelta)}。
     *
     * <p>逻辑与原版对应，只把两处 ±90 换成动态上限：</p>
     * <ol>
     *   <li>{@code setXRot(getXRot() + pitchDelta)}（本类的 {@code setXRot} 注入会放宽夹取）；</li>
     *   <li>{@code setYRot(getYRot() + yawDelta)}；</li>
     *   <li>{@code xRotO += pitchDelta} 并按上限夹取；{@code yRotO += yawDelta}（原版不夹）；</li>
     *   <li>骑乘时 {@code vehicle.onPassengerTurned(this)}。</li>
     * </ol>
     */
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void xtweak$unlockPitchOnTurn(double yRotDelta, double xRotDelta, CallbackInfo ci)
    {
        if (((Object) this) instanceof LocalPlayer == false || UnlockedCamera.isEnabled() == false)
        {
            return;
        }

        ci.cancel();

        LocalPlayer localPlayer = (LocalPlayer) (Object) this;
        float pitchDelta = (float) xRotDelta * 0.15F;
        // 自动翻转操作：滑翔中且上下颠倒时把鼠标 yaw 增量取反（其余情况原样返回）
        float yawDelta = (float) AutoFlipControls.adjustYawDelta(localPlayer, yRotDelta) * 0.15F;
        float limit = UnlockedCamera.pitchLimit();

        this.setXRot(Mth.clamp(this.getXRot() + pitchDelta, -limit, limit));
        this.setYRot(this.getYRot() + yawDelta);

        this.xRotO = Mth.clamp(this.xRotO + pitchDelta, -limit, limit);
        this.yRotO += yawDelta;

        Entity vehicle = this.getVehicle();

        if (vehicle != null)
        {
            vehicle.onPassengerTurned((Entity) (Object) this);
        }
    }

    /**
     * 放宽 {@code Entity.setXRot(float)} 的夹取。
     *
     * <p>非有限值不接管：原版会先打 {@code logAndPauseIfInIde} 再 return，
     * 那种情况应该让原版自己报出来，而不是被我们静默写成某个数。</p>
     */
    @Inject(method = "setXRot", at = @At("HEAD"), cancellable = true)
    private void xtweak$unlockPitchOnSet(float xRot, CallbackInfo ci)
    {
        if (((Object) this) instanceof LocalPlayer == false || UnlockedCamera.isEnabled() == false)
        {
            return;
        }

        if (Float.isFinite(xRot) == false)
        {
            return;
        }

        this.xRot = UnlockedCamera.clampPitch(xRot);
        ci.cancel();
    }
}
