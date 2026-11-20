package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.LivingEntityJumpInvoker;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 滑墙 —— 空中贴住竖直墙面时吸住并允许沿墙面水平移动（不向上爬）。
 * 水平速度按“格/秒”配置，并用平滑曲线逼近目标速度。
 * 可选的滑墙跳跃：垂直起跳，并可额外朝墙外方向给一个水平冲量（两面墙之间往返）。
 */
public final class WallSlide
{
    private static final double WALL_PROBE = 0.08D;

    /** 已经贴住墙之后允许的保持距离，避免视角/输入造成一帧脱离。 */
    private static final double WALL_STICK_PROBE = 0.30D;

    private static final double SIDE_JUMP_SPEED = 0.45D;

    private static final double TICKS_PER_SECOND = 20.0D;

    /** 速度平滑的时间常数（tick）；约 5 tick 走完大部分差值。 */
    private static final double SMOOTH_RESPONSE_TICKS = 5.0D;

    private static boolean active;

    private static Direction wallNormal;

    private static boolean lastJumpDown;

    private static boolean appliedNoGravity;

    private static double wallY;

    private static boolean justWallJumped;

    private static Direction jumpedFromWall;

    private static boolean transitionActive;

    private static double transitionStartSpeed;

    private static double transitionTargetSpeed;

    private static int transitionTicks;

    private static Vec3 transitionDirection;

    private static boolean wallJumpedThisTick;

    private static boolean jumpProtection;

    private static double wallJumpX;

    private static double wallJumpZ;

    private WallSlide()
    {
    }

    public static void onClientTick(Minecraft minecraft)
    {
        if (XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue() == false
                || PersonalConfig.SpecialMovement.WALL_SLIDE.getBooleanValue() == false)
        {
            reset(minecraft.player);
            return;
        }

        // 全类型攀爬会把所有方块都当成可攀爬方块，与滑墙的墙面检测直接冲突。
        if (PersonalConfig.ExtraClimbable.ALL_TYPES.getBooleanValue())
        {
            PersonalConfig.ExtraClimbable.ALL_TYPES.setBooleanValue(false);
            ConfigLiveUpdate.markPassiveChanged();
            XtweakLog.info("特殊移动", "滑墙冲突", "开启滑墙时已自动关闭全类型攀爬");
        }
    }

    /** travel 之前调用；返回 true 表示本 tick 由滑墙接管移动。 */
    public static boolean preTravel(LocalPlayer player)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final boolean jumpDown = minecraft.options != null && minecraft.options.keyJump.isDown();

        if (XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue() == false
                || PersonalConfig.SpecialMovement.WALL_SLIDE.getBooleanValue() == false
                || player == null
                || player.onGround()
                || isNearGround(player)
                || player.isInWater()
                || player.isInLava()
                || player.getAbilities().flying
                || player.isFallFlying()
                || player.isPassenger()
                || player.isSpectator()
                || player.isShiftKeyDown())
        {
            reset(player);
            lastJumpDown = jumpDown;
            return false;
        }

        Direction wall = findWall(player);

        // 已经吸附时，用更宽的探测保持住；避免一帧输入/视角变化就掉下去。
        if (wall == null && active && wallNormal != null && wallNear(player, wallNormal))
        {
            wall = wallNormal;
        }

        if (wall == null)
        {
            detach(player);
            lastJumpDown = jumpDown;
            return false;
        }

        // 滑墙跳之后，只有在还没离开起跳墙且仍在上升时才暂时不重新吸附。
        if (justWallJumped)
        {
            if (player.getDeltaMovement().y <= 0.02D || wall != jumpedFromWall)
            {
                justWallJumped = false;
                jumpedFromWall = null;
            }
            else
            {
                active = false;
                wallNormal = null;
                releaseGravity(player);
                lastJumpDown = jumpDown;
                return false;
            }
        }

        if (active == false)
        {
            spawnWallFx(player, wall);
        }

        jumpProtection = false;
        active = true;
        wallNormal = wall;
        wallY = player.getY();

        if (player.isNoGravity() == false)
        {
            player.setNoGravity(true);
            appliedNoGravity = true;
        }

        // 空格键：始终起跳；开关只决定是侧跳还是原地垂直跳。
        if (jumpDown && lastJumpDown == false)
        {
            wallJump(player);
            lastJumpDown = true;
            return true;
        }

        lastJumpDown = jumpDown;
        stickToWall(player, wall);
        return true;
    }

    private static void spawnWallFx(LocalPlayer player, Direction wall)
    {
        if (PersonalConfig.SpecialMovement.WALL_FX.getBooleanValue() == false)
        {
            return;
        }

        final double x = player.getX() - wall.getStepX() * 0.35D;
        final double y = player.getY() + player.getBbHeight() * 0.5D;
        final double z = player.getZ() - wall.getStepZ() * 0.35D;

        for (int i = 0; i < 5; i++)
        {
            player.level().addParticle(ParticleTypes.CRIT,
                    x + (player.getRandom().nextDouble() - 0.5D) * 0.35D,
                    y + (player.getRandom().nextDouble() - 0.5D) * 0.45D,
                    z + (player.getRandom().nextDouble() - 0.5D) * 0.35D,
                    0.0D, 0.02D, 0.0D);
        }
    }

    private static void wallJump(LocalPlayer player)
    {
        releaseGravity(player);
        final Vec3 delta = player.getDeltaMovement();
        final double power = ((LivingEntityJumpInvoker) player).xtweak$getJumpPower();
        double x = delta.x;
        double z = delta.z;

        if (PersonalConfig.SpecialMovement.WALL_SLIDE_JUMP.getBooleanValue() && wallNormal != null)
        {
            final double nx = wallNormal.getStepX();
            final double nz = wallNormal.getStepZ();

            if (PersonalConfig.SpecialMovement.WALL_SIDE_JUMP_KEEP.getBooleanValue())
            {
                // 保留沿墙方向速度，再叠加向墙外的冲量；否则侧跳会把沿墙速度清空。
                final double normal = x * nx + z * nz;
                x = x - normal * nx - nx * SIDE_JUMP_SPEED;
                z = z - normal * nz - nz * SIDE_JUMP_SPEED;
            }
            else
            {
                x = -nx * SIDE_JUMP_SPEED;
                z = -nz * SIDE_JUMP_SPEED;
            }
        }
        else
        {
            // 关闭时原地垂直起跳，不带水平速度；到最高点后会重新吸附。
            x = 0.0D;
            z = 0.0D;
        }

        player.setDeltaMovement(x, power, z);
        player.resetFallDistance();
        wallJumpX = x;
        wallJumpZ = z;
        wallJumpedThisTick = true;
        jumpProtection = true;
        active = false;
        jumpedFromWall = wallNormal;
        wallNormal = null;
        justWallJumped = true;
        transitionActive = false;
        transitionDirection = null;
    }

    /** 把输入里的法向分量去掉，避免按 W 朝墙外时把玩家从墙上推走。 */
    public static Vec3 projectTravelInput(LocalPlayer player, Vec3 travelVector)
    {
        if (active == false || wallNormal == null || player == null || travelVector == null)
        {
            return travelVector;
        }

        final double nx = wallNormal.getStepX();
        final double nz = wallNormal.getStepZ();
        final double normal = travelVector.x * nx + travelVector.z * nz;

        return new Vec3(travelVector.x - normal * nx, travelVector.y, travelVector.z - normal * nz);
    }

    /** travel 之前先去掉朝墙/离墙的法向速度，只保留沿墙分量。 */
    private static void stickToWall(LocalPlayer player, Direction wall)
    {
        final Vec3 delta = player.getDeltaMovement();
        final double nx = wall.getStepX();
        final double nz = wall.getStepZ();
        final double normal = delta.x * nx + delta.z * nz;

        player.resetFallDistance();
        player.setDeltaMovement(delta.x - normal * nx, 0.0D, delta.z - normal * nz);
    }

    /** travel 之后按“格/秒”目标和平滑曲线修正沿墙水平速度。 */
    public static void postTravel(LocalPlayer player)
    {
        if (wallJumpedThisTick && player != null)
        {
            wallJumpedThisTick = false;
            final Vec3 jumpDelta = player.getDeltaMovement();
            player.setDeltaMovement(wallJumpX, jumpDelta.y, wallJumpZ);
            return;
        }

        if (active == false || wallNormal == null || player == null)
        {
            return;
        }

        final Vec3 delta = player.getDeltaMovement();
        final double nx = wallNormal.getStepX();
        final double nz = wallNormal.getStepZ();
        final double normal = delta.x * nx + delta.z * nz;
        double x = delta.x - normal * nx;
        double z = delta.z - normal * nz;

        final Vec3 wish = wishDirection(player);
        final boolean pressing = wish != null;
        Vec3 tangent = null;
        double target = 0.0D;

        if (wish != null)
        {
            final double wishInto = wish.x * nx + wish.z * nz;
            final double tx = wish.x - wishInto * nx;
            final double tz = wish.z - wishInto * nz;
            final double length = Math.sqrt(tx * tx + tz * tz);

            if (length > 1.0E-4D)
            {
                tangent = new Vec3(tx / length, 0.0D, tz / length);
                target = wallSpeed();
            }
        }

        // 视角垂直墙面时没有切向输入；如果仍在按方向键，就沿当前滑行方向继续，
        // 避免“视角越朝墙里越慢”。真正松开方向键时才减速。
        if (tangent == null)
        {
            final double length = Math.sqrt(x * x + z * z);

            if (length > 1.0E-4D)
            {
                tangent = new Vec3(x / length, 0.0D, z / length);
                target = pressing ? wallSpeed() : 0.0D;
            }
        }

        if (tangent == null)
        {
            x = 0.0D;
            z = 0.0D;
            transitionActive = false;
        }
        else
        {
            final double along = x * tangent.x + z * tangent.z;
            final boolean momentum = PersonalConfig.SpecialMovement.WALL_MOMENTUM.getBooleanValue();

            if (target == 0.0D && momentum == false)
            {
                x = 0.0D;
                z = 0.0D;
                transitionActive = false;
            }
            else
            {
                final boolean directionChanged = transitionDirection != null
                        && transitionDirection.dot(tangent) < 0.5D;
                final boolean targetChanged = Math.abs(target - transitionTargetSpeed) > 1.0E-6D;

                if (transitionActive == false || directionChanged || targetChanged)
                {
                    transitionStartSpeed = along;
                    transitionTargetSpeed = target;
                    transitionTicks = 0;
                    transitionDirection = tangent;
                    transitionActive = true;
                }

                transitionTicks++;

                final boolean accelerating = transitionTargetSpeed >= transitionStartSpeed;
                final double transitionSeconds = accelerating
                        ? PersonalConfig.SpecialMovement.WALL_ACCEL_TIME.getDoubleValue()
                        : PersonalConfig.SpecialMovement.WALL_DECEL_TIME.getDoubleValue();
                final double durationTicks = Math.max(1.0D, Math.min(100.0D,
                        transitionSeconds * TICKS_PER_SECOND));
                final double progress = Math.min(1.0D, transitionTicks / durationTicks);
                final double fraction = (accelerating
                        ? PersonalConfig.SpecialMovement.WALL_ACCEL_CURVE
                        : PersonalConfig.SpecialMovement.WALL_DECEL_CURVE).getCurve().evaluate(progress);
                final double next = transitionStartSpeed
                        + (transitionTargetSpeed - transitionStartSpeed) * fraction;

                x = tangent.x * next;
                z = tangent.z * next;
            }
        }

        player.setDeltaMovement(x, 0.0D, z);

        // 双保险：即使其它逻辑在 travel 中往 y/法向加了速度，也压回贴墙位置。
        if (player.getY() > wallY + 1.0E-4D)
        {
            player.setPos(player.getX(), wallY, player.getZ());
        }

        if (wallNear(player, wallNormal))
        {
            final double gap = contactGap(player, wallNormal);

            if (gap > 0.01D)
            {
                player.setPos(player.getX() + nx * gap, player.getY(), player.getZ() + nz * gap);
            }
        }
    }

    private static double contactGap(LocalPlayer player, Direction wall)
    {
        final AABB box = player.getBoundingBox();
        final double nx = wall.getStepX();
        final double nz = wall.getStepZ();
        double low = 0.0D;
        double high = 0.5D;

        for (int i = 0; i < 10; i++)
        {
            final double mid = (low + high) * 0.5D;
            final AABB probe = box.move(nx * mid, 0.0D, nz * mid);

            if (player.level().noCollision(player, probe) == false)
            {
                high = mid;
            }
            else
            {
                low = mid;
            }
        }

        return low;
    }

    public static boolean isActive()
    {
        return active;
    }

    /** 滑墙跳后的短暂保护：避免连跳硬变向把横向冲量改掉。 */
    public static boolean isProtectingJump()
    {
        return jumpProtection;
    }

    /** 滑墙开启且玩家在空中时，额外攀爬不要再把玩家往上送。 */
    public static boolean suppressesExtraClimb(LocalPlayer player)
    {
        return player != null
                && player.onGround() == false
                && XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue()
                && PersonalConfig.SpecialMovement.WALL_SLIDE.getBooleanValue();
    }

    private static Vec3 wishDirection(LocalPlayer player)
    {
        if (player.input == null)
        {
            return null;
        }

        final Vec2 move = player.input.getMoveVector();

        if (move.lengthSquared() < 1.0E-4F)
        {
            return null;
        }

        final double yaw = Math.toRadians(player.getYRot());
        double x = -Math.sin(yaw) * move.y + Math.cos(yaw) * move.x;
        double z = Math.cos(yaw) * move.y + Math.sin(yaw) * move.x;
        final double length = Math.sqrt(x * x + z * z);

        if (length < 0.01D)
        {
            return null;
        }

        return new Vec3(x / length, 0.0D, z / length);
    }

    private static Direction findWall(LocalPlayer player)
    {
        final AABB box = player.getBoundingBox();
        final Vec3 wish = wishDirection(player);
        Direction best = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (final Direction dir : Direction.Plane.HORIZONTAL)
        {
            final AABB probe = box.move(dir.getStepX() * WALL_PROBE, 0.0D, dir.getStepZ() * WALL_PROBE);

            if (player.level().noCollision(player, probe))
            {
                continue;
            }

            if (PersonalConfig.SpecialMovement.WALL_FACE_ONLY.getBooleanValue())
            {
                final BlockPos pos = BlockPos.containing(player.getX() + dir.getStepX() * 0.5D,
                        player.getY() + player.getBbHeight() * 0.5D,
                        player.getZ() + dir.getStepZ() * 0.5D);
                final BlockState state = player.level().getBlockState(pos);

                if (state.isFaceSturdy(player.level(), pos, dir.getOpposite()) == false)
                {
                    continue;
                }
            }

            final double score = wish == null
                    ? 0.0D
                    : wish.x * dir.getStepX() + wish.z * dir.getStepZ();

            if (score > bestScore)
            {
                bestScore = score;
                best = dir;
            }
        }

        return best;
    }

    private static boolean wallNear(LocalPlayer player, Direction wall)
    {
        final AABB box = player.getBoundingBox();
        final AABB probe = box.move(wall.getStepX() * WALL_STICK_PROBE, 0.0D, wall.getStepZ() * WALL_STICK_PROBE);
        return player.level().noCollision(player, probe) == false;
    }

    /** 20 格/秒 = 1 格/tick；滑墙的目标水平速度。 */
    private static double wallSpeed()
    {
        final double blocksPerSecond = Math.max(10.0D,
                Math.min(30.0D, PersonalConfig.SpecialMovement.WALL_SPEED.getDoubleValue()));
        return blocksPerSecond / TICKS_PER_SECOND;
    }

    /** 贴着地面走路时，即使 onGround 状态有延迟也不要进入滑墙。 */
    private static boolean isNearGround(LocalPlayer player)
    {
        final AABB box = player.getBoundingBox();
        return player.level().noCollision(player, box.move(0.0D, -0.12D, 0.0D)) == false;
    }

    private static void detach(LocalPlayer player)
    {
        active = false;
        wallNormal = null;
        justWallJumped = false;
        jumpedFromWall = null;
        transitionActive = false;
        transitionDirection = null;
        wallJumpedThisTick = false;
        releaseGravity(player);
    }

    private static void reset(LocalPlayer player)
    {
        jumpProtection = false;
        active = false;
        wallNormal = null;
        lastJumpDown = false;
        justWallJumped = false;
        jumpedFromWall = null;
        transitionActive = false;
        transitionDirection = null;
        wallJumpedThisTick = false;
        releaseGravity(player);
    }

    private static void releaseGravity(LocalPlayer player)
    {
        if (appliedNoGravity)
        {
            appliedNoGravity = false;

            if (player != null)
            {
                player.setNoGravity(false);
            }
        }
    }
}
