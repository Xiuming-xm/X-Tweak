package ink.xiuming.xtweak.feature;

import org.joml.SimplexNoise;
import org.joml.Vector2d;
import org.joml.Vector3d;

public final class CameraOffset
{

    private static long prevNanos;
    private static double deltaTime;
    private static double accumulatedTime;

    public static void updateTime()
    {
        long now = System.nanoTime();

        if (prevNanos <= 0L)
        {
            prevNanos = now - 1L;
        }

        deltaTime = Math.min(0.1D, (now - prevNanos) / 1_000_000_000.0D);
        prevNanos = now;
        accumulatedTime += deltaTime;
    }


    static double clamp(double v, double min, double max)
    {
        return v < min ? min : (v > max ? max : v);
    }

    static double clamp01(double v)
    {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    static double lerp(double a, double b, double t)
    {
        return a + (b - a) * clamp01(t);
    }

    static double dampStep(double smoothing, double dt)
    {
        return 1.0D - Math.pow(Math.max(0.0D, Math.min(1.0D, smoothing))
                * Math.max(0.0D, Math.min(1.0D, smoothing)), dt);
    }

    static double damp(double src, double dst, double smoothing, double dt)
    {
        return lerp(src, dst, dampStep(smoothing, dt));
    }

    static double stepTowards(double current, double target, double step)
    {
        if (current < target)
        {
            return Math.min(current + step, target);
        }

        return current > target ? Math.max(current - step, target) : current;
    }

    static double unwrapStep(double d)
    {
        d = d % 360.0D;

        if (d <= -180.0D)
        {
            d += 360.0D;
        }
        else if (d > 180.0D)
        {
            d -= 360.0D;
        }

        return d;
    }

    static double wrapDiff(double d)
    {
        return unwrapStep(d);
    }


    public static final class Context
    {
        public double strafingRollFactor = 10.0D;
        public double forwardVelocityPitchFactor = 7.0D;
        public double verticalVelocityPitchFactor = 2.5D;
        public double horizontalVelocitySmoothingFactor = 1.0D;
        public double verticalVelocitySmoothingFactor = 1.0D;
        public double cameraSmoothing;

        void set(Context other)
        {
            this.strafingRollFactor = other.strafingRollFactor;
            this.forwardVelocityPitchFactor = other.forwardVelocityPitchFactor;
            this.verticalVelocityPitchFactor = other.verticalVelocityPitchFactor;
            this.horizontalVelocitySmoothingFactor = other.horizontalVelocitySmoothingFactor;
            this.verticalVelocitySmoothingFactor = other.verticalVelocitySmoothingFactor;
            this.cameraSmoothing = other.cameraSmoothing;
        }

        void lerpTo(Context from, Context to, double step)
        {
            this.strafingRollFactor = lerp(from.strafingRollFactor, to.strafingRollFactor, step);
            this.forwardVelocityPitchFactor = lerp(from.forwardVelocityPitchFactor,
                    to.forwardVelocityPitchFactor, step);
            this.verticalVelocityPitchFactor = lerp(from.verticalVelocityPitchFactor,
                    to.verticalVelocityPitchFactor, step);
            this.horizontalVelocitySmoothingFactor = lerp(from.horizontalVelocitySmoothingFactor,
                    to.horizontalVelocitySmoothingFactor, step);
            this.verticalVelocitySmoothingFactor = lerp(from.verticalVelocitySmoothingFactor,
                    to.verticalVelocitySmoothingFactor, step);
            this.cameraSmoothing = lerp(from.cameraSmoothing, to.cameraSmoothing, step);
        }
    }

    private static final Context WALKING = new Context();
    private static final Context SPRINTING = new Context();
    private static final Context SWIMMING = new Context();
    private static final Context FLYING = new Context();
    private static final Context MOUNTS = new Context();
    private static final Context VEHICLES = new Context();

    static
    {
        SPRINTING.strafingRollFactor = 12.5D;
        SPRINTING.forwardVelocityPitchFactor = 9.5D;

        FLYING.strafingRollFactor *= -1.0D;

        SWIMMING.strafingRollFactor *= -3.0D;
        SWIMMING.forwardVelocityPitchFactor *= 3.0D;
        SWIMMING.verticalVelocityPitchFactor *= 3.0D;

        MOUNTS.strafingRollFactor *= 2.0D;
        MOUNTS.forwardVelocityPitchFactor *= 0.5D;

        VEHICLES.strafingRollFactor *= 0.5D;
        VEHICLES.forwardVelocityPitchFactor *= 0.5D;
        VEHICLES.verticalVelocityPitchFactor *= 2.0D;

        SPRINTING.cameraSmoothing = 0.6D;
        SWIMMING.cameraSmoothing = 1.5D;
        FLYING.cameraSmoothing = 1.0D;
        MOUNTS.cameraSmoothing = 1.0D;
        VEHICLES.cameraSmoothing = 0.0D;
    }


    private static final double CONTEXT_TRANSITION_SMOOTHING = 0.1D;

    private static double strength()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.STRENGTH.getDoubleValue();
    }

    private static double turnFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.TURN.getDoubleValue() * strength();
    }

    private static double swayFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.SWAY.getDoubleValue() * strength();
    }

    private static final double TURNING_ROLL_ACCUMULATION = 1.0D;
    private static final double TURNING_ROLL_SMOOTHING = 1.0D;
    private static final double CAMERA_SWAY_INTENSITY = 0.60D;
    private static final double CAMERA_SWAY_FREQUENCY = 0.16D;
    private static final double CAMERA_SWAY_FADE_IN_DELAY = 0.15D;
    private static final double CAMERA_SWAY_FADE_IN_LENGTH = 5.0D;
    private static final double CAMERA_SWAY_FADE_OUT_LENGTH = 0.75D;

    private static double pitchFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.PITCH.getDoubleValue() * strength();
    }

    private static double rollFactor()
    {
        return ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.ROLL.getDoubleValue() * strength();
    }

    private static final double BASE_VERTICAL_PITCH_SMOOTHING = 0.00004D;
    private static final double VERTICAL_PITCH_THRESHOLD = 0.4D;
    private static final double BASE_FORWARD_PITCH_SMOOTHING = 0.008D;
    private static final double BASE_TURNING_ROLL_ACCUMULATION = 0.0048D;
    private static final double BASE_TURNING_ROLL_INTENSITY = 1.25D;
    private static final double BASE_TURNING_ROLL_SMOOTHING = 0.0825D;
    private static final double BASE_STRAFING_ROLL_SMOOTHING = 0.008D;
    private static final double CAMERASWAY_FADING_SMOOTHNESS = 3.0D;
    private static final double BASE_MOUSE_SMOOTHING = 16.0D;
    private static final double MOUSE_SMOOTHING_THRESHOLD = 0.001D;


    private static final Context ctxCfg = new Context();

    private static final Vector3d prevCameraEulerRot = new Vector3d();
    private static final Vector3d prevEntityVelocity = new Vector3d();

    private static double lastActionTime;
    private static int prevPerspective = -1;

    private static final double[] offset = new double[6];

    private static double prevVerticalVelocityPitchOffset;
    private static double prevForwardVelocityPitchOffset;
    private static double turningRollTargetOffset;
    private static double prevStrafingRollOffset;

    private static double cameraSwayFactor;
    private static double cameraSwayFactorTarget;

    private static boolean msInit;
    private static double prevYawNorm;
    private static double prevPitchNorm;
    private static double contYaw;
    private static double contPitch;
    private static double smYaw;
    private static double smPitch;

    private static boolean initialized;

    private CameraOffset()
    {
    }

    public static void reset()
    {
        prevVerticalVelocityPitchOffset = 0.0D;
        prevForwardVelocityPitchOffset = 0.0D;
        turningRollTargetOffset = 0.0D;
        prevStrafingRollOffset = 0.0D;
        cameraSwayFactor = 0.0D;
        cameraSwayFactorTarget = 0.0D;
        msInit = false;
        initialized = false;
        prevPerspective = -1;
        prevCameraEulerRot.set(0.0D, 0.0D, 0.0D);
        prevEntityVelocity.set(0.0D, 0.0D, 0.0D);

        for (int i = 0; i < offset.length; i++)
        {
            offset[i] = 0.0D;
        }
    }

    public static boolean onCameraUpdate(double velX, double velY, double velZ,
            double cameraYaw, double cameraPitch, int perspective,
            boolean firstPersonOk, boolean thirdPersonOk)
    {
        updateTime();

        Ctx ctx = detectContext(velX, velY, velZ);
        Context target = switch (ctx)
        {
            case SPRINTING -> SPRINTING;
            case SWIMMING -> SWIMMING;
            case FLYING -> FLYING;
            case MOUNTS -> MOUNTS;
            case VEHICLES -> VEHICLES;
            default -> WALKING;
        };

        if (initialized == false)
        {
            ctxCfg.set(target);
            initialized = true;
        }
        else
        {
            double smoothing = CONTEXT_TRANSITION_SMOOTHING > 0.0D
                    ? dampStep(CONTEXT_TRANSITION_SMOOTHING, deltaTime) : 1.0D;

            ctxCfg.lerpTo(ctxCfg, target, dampStep(1.0D - smoothing, deltaTime));
        }

        for (int i = 0; i < 6; i++)
        {
            offset[i] = 0.0D;
        }

        boolean firstPerson = perspective == 0;

        if ((firstPerson == false && thirdPersonOk == false)
                || (firstPerson && firstPersonOk == false))
        {
            return false;
        }

        if (perspective != prevPerspective)
        {
            msInit = false;
            prevPerspective = perspective;
        }

        if (prevEntityVelocity.x != velX || prevEntityVelocity.y != velY
                || prevEntityVelocity.z != velZ
                || prevCameraEulerRot.y != cameraYaw || prevCameraEulerRot.x != cameraPitch)
        {
            lastActionTime = accumulatedTime;
        }

        cameraSmoothingOffset(cameraYaw, cameraPitch);
        noiseOffset();

        verticalVelocityPitchOffset(velX, velY, velZ, cameraYaw);
        forwardVelocityPitchOffset(velX, velY, velZ, cameraYaw);

        turningRollOffset(cameraYaw, perspective);
        strafingRollOffset(velX, velY, velZ, cameraYaw);

        prevEntityVelocity.set(velX, velY, velZ);
        prevCameraEulerRot.set(cameraPitch, cameraYaw, 0.0D);

        return true;
    }

    private static void addRot(double pitch, double yaw, double roll)
    {
        offset[3] += pitch;
        offset[4] += yaw;
        offset[5] += roll;
    }

    private static void addPos(Vector3d v)
    {
        offset[0] += v.x;
        offset[1] += v.y;
        offset[2] += v.z;
    }

    public static double[] offset()
    {
        return offset;
    }


    private enum Ctx
    {
        WALKING, SPRINTING, SWIMMING, FLYING, MOUNTS, VEHICLES
    }

    private static Ctx detectContext(double velX, double velY, double velZ)
    {
        var minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return Ctx.WALKING;
        }

        var player = minecraft.player;

        if (player.getVehicle() != null)
        {
            return player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity
                    ? Ctx.MOUNTS : Ctx.VEHICLES;
        }

        if (player.isSwimming())
        {
            return Ctx.SWIMMING;
        }

        if (player.getAbilities() != null && player.getAbilities().flying)
        {
            return Ctx.FLYING;
        }

        if (player.isFallFlying())
        {
            return Ctx.FLYING;
        }

        if (player.isSprinting())
        {
            return Ctx.SPRINTING;
        }

        return Ctx.WALKING;
    }

    private static Vector3d forwardRelativeVelocity(double velX, double velY, double velZ,
            double cameraYaw)
    {
        Vector2d rotated = rotate(new Vector2d(velX, velZ), 360.0D - cameraYaw);

        return new Vector3d(rotated.x, velY, rotated.y);
    }

    private static Vector2d rotate(Vector2d vec, double degrees)
    {
        double radians = Math.toRadians(degrees);
        double sin = Math.sin(radians);
        double cos = Math.cos(radians);

        return new Vector2d((cos * vec.x) - (sin * vec.y), (sin * vec.x) + (cos * vec.y));
    }


    private static void cameraSmoothingOffset(double yawNow, double pitchNow)
    {
        double configured = ink.xiuming.xtweak.config.PersonalConfig.CameraOffset.SMOOTHING.getDoubleValue();
        double cameraSmoothingValue = Math.max(0.0D, configured);

        if (msInit == false)
        {
            prevYawNorm = yawNow;
            prevPitchNorm = pitchNow;
            contYaw = yawNow;
            contPitch = pitchNow;
            smYaw = yawNow;
            smPitch = pitchNow;
            msInit = true;

            return;
        }

        double stepYaw = unwrapStep(yawNow - prevYawNorm);
        double stepPitch = unwrapStep(pitchNow - prevPitchNorm);
        prevYawNorm = yawNow;
        prevPitchNorm = pitchNow;

        contYaw += stepYaw;
        contPitch += stepPitch;

        if (cameraSmoothingValue <= MOUSE_SMOOTHING_THRESHOLD)
        {
            smYaw = contYaw;
            smPitch = contPitch;

            return;
        }

        double k = BASE_MOUSE_SMOOTHING / cameraSmoothingValue;
        double step = 1.0D - Math.exp(-k * Math.max(0.0D, deltaTime));

        smYaw += (contYaw - smYaw) * step;
        smPitch += (contPitch - smPitch) * step;

        addRot(wrapDiff(smPitch - pitchNow), wrapDiff(smYaw - yawNow), 0.0D);
    }

    private static void noiseOffset()
    {
        double time = accumulatedTime;
        float noiseX = (float) (time * CAMERA_SWAY_FREQUENCY);

        if (time - lastActionTime < CAMERA_SWAY_FADE_IN_DELAY)
        {
            cameraSwayFactorTarget = 0.0D;
        }
        else if (cameraSwayFactor == cameraSwayFactorTarget)
        {
            cameraSwayFactorTarget = 1.0D;
        }

        double fadeLength = cameraSwayFactorTarget > 0.0D
                ? CAMERA_SWAY_FADE_IN_LENGTH : CAMERA_SWAY_FADE_OUT_LENGTH;
        double fadeStep = fadeLength > 0.0D ? deltaTime / fadeLength : 1.0D;
        cameraSwayFactor = stepTowards(cameraSwayFactor, cameraSwayFactorTarget, fadeStep);

        double scaled = CAMERA_SWAY_INTENSITY * swayFactor() * Math.pow(cameraSwayFactor, CAMERASWAY_FADING_SMOOTHNESS);

        addRot(SimplexNoise.noise(noiseX, 420.0F) * scaled,
                SimplexNoise.noise(noiseX, 1337.0F) * scaled,
                0.0D);
    }

    private static void verticalVelocityPitchOffset(double velX, double velY, double velZ,
            double cameraYaw)
    {
        double multiplier = ctxCfg.verticalVelocityPitchFactor;
        double smoothing = BASE_VERTICAL_PITCH_SMOOTHING * ctxCfg.verticalVelocitySmoothingFactor;

        double target = velY * multiplier * pitchFactor();

        if (Math.abs(target) < VERTICAL_PITCH_THRESHOLD)
        {
            target = 0.0D;
        }

        double current = damp(prevVerticalVelocityPitchOffset, target, smoothing, deltaTime);
        addRot(current, 0.0D, 0.0D);
        prevVerticalVelocityPitchOffset = current;
    }

    private static void forwardVelocityPitchOffset(double velX, double velY, double velZ,
            double cameraYaw)
    {
        double multiplier = ctxCfg.forwardVelocityPitchFactor;
        double smoothing = BASE_FORWARD_PITCH_SMOOTHING * ctxCfg.horizontalVelocitySmoothingFactor;

        double target = forwardRelativeVelocity(velX, velY, velZ, cameraYaw).z * multiplier * pitchFactor();
        double current = damp(prevForwardVelocityPitchOffset, target, smoothing, deltaTime);
        addRot(current, 0.0D, 0.0D);
        prevForwardVelocityPitchOffset = current;
    }

    private static void strafingRollOffset(double velX, double velY, double velZ, double cameraYaw)
    {
        double multiplier = ctxCfg.strafingRollFactor;
        double smoothing = BASE_STRAFING_ROLL_SMOOTHING * ctxCfg.horizontalVelocitySmoothingFactor;

        double target = -forwardRelativeVelocity(velX, velY, velZ, cameraYaw).x * multiplier * rollFactor();
        double current = damp(prevStrafingRollOffset, target, smoothing, deltaTime);
        addRot(0.0D, 0.0D, current);
        prevStrafingRollOffset = current;
    }

    private static void turningRollOffset(double cameraYaw, int perspective)
    {
        double decaySmoothing = BASE_TURNING_ROLL_SMOOTHING * TURNING_ROLL_SMOOTHING;
        double intensity = BASE_TURNING_ROLL_INTENSITY * 1.25D * turnFactor();
        double accumulation = BASE_TURNING_ROLL_ACCUMULATION * TURNING_ROLL_ACCUMULATION;
        double yawDelta = prevCameraEulerRot.y - cameraYaw;

        if (perspective != prevPerspective)
        {
            yawDelta = 0.0D;
        }

        turningRollTargetOffset = damp(turningRollTargetOffset, 0.0D, decaySmoothing, deltaTime);
        turningRollTargetOffset = clamp(turningRollTargetOffset + yawDelta * accumulation, -1.0D, 1.0D);

        double roll = clamp01(turningEasing(Math.abs(turningRollTargetOffset)))
                * intensity * Math.signum(turningRollTargetOffset);

        addRot(0.0D, 0.0D, roll);
    }

    private static double turningEasing(double x)
    {
        return x < 0.5D ? (4.0D * x * x * x) : (1.0D - Math.pow(-2.0D * x + 2.0D, 3.0D) / 2.0D);
    }
}
