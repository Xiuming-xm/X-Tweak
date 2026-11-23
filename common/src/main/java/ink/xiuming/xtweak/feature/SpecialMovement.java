package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.LivingEntityJumpInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;





public final class SpecialMovement
{
    private static final int DASH_DURATION = 4;

    private static boolean dashActive;
    private static int dashTicks;
    private static int dashCooldown;
    private static int dashCharges;
    private static Vec3 dashDirection = Vec3.ZERO;
    private static boolean lastDashDown;
    private static Vec3 preTravelVelocity;
    private static boolean lastJumpDown;
    private static boolean wasGroundedLastTick = true;
    private static int airJumps;

    private SpecialMovement()
    {
    }

    public static boolean isEnabled(LocalPlayer player)
    {
        return player != null && XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue();
    }

    public static void onClientTick(Minecraft minecraft)
    {
        WallSlide.onClientTick(minecraft);

        final LocalPlayer player = minecraft.player;

        if (isEnabled(player) == false)
        {
            reset();
            return;
        }

        if (player.isInWater() || player.isInLava() || player.getAbilities().flying || player.isFallFlying())
        {
            dashActive = false;
            dashTicks = 0;
            dashCooldown = 0;
            dashDirection = Vec3.ZERO;
            dashCharges = PersonalConfig.SpecialMovement.DASH_CHARGES.getIntegerValue();
            lastDashDown = false;
            lastJumpDown = minecraft.options.keyJump.isDown();
            airJumps = 0;
            return;
        }

        if (player.onGround())
        {
            airJumps = 0;
        }

        handleMultiJump(minecraft, player);

        if (player.onGround())
        {
            dashCharges = Math.max(dashCharges, PersonalConfig.SpecialMovement.DASH_CHARGES.getIntegerValue());
        }

        if (dashCooldown > 0)
        {
            dashCooldown--;
        }

        if (dashActive)
        {
            dashTicks--;

            if (dashTicks <= 0)
            {
                dashActive = false;
            }
            else
            {
                applyDashVelocity(player);
            }
        }

        if (PersonalConfig.SpecialMovement.DASH.getBooleanValue())
        {
            final boolean dashDown = PersonalConfig.SpecialMovement.DASH_HOTKEY.getKeybind().isKeybindHeld();

            if (dashDown && !lastDashDown && canDash(player))
            {
                tryDash(player);
            }

            lastDashDown = dashDown;
        }
        else
        {
            lastDashDown = false;
        }
    }

    private static boolean canDash(LocalPlayer player)
    {
        return dashCooldown == 0 && dashActive == false
                && (PersonalConfig.SpecialMovement.DASH_INFINITE.getBooleanValue() || dashCharges > 0);
    }

    private static void tryDash(LocalPlayer player)
    {
        final Vec3 direction = dashDirection(player.getViewVector(1.0F));
        final double speed = PersonalConfig.SpecialMovement.DASH_SPEED.getDoubleValue();

        player.setDeltaMovement(direction.scale(speed));
        dashDirection = direction;
        dashActive = true;
        dashTicks = DASH_DURATION;
        dashCooldown = PersonalConfig.SpecialMovement.DASH_COOLDOWN.getIntegerValue();

        if (PersonalConfig.SpecialMovement.DASH_INFINITE.getBooleanValue() == false)
        {
            dashCharges--;
        }

        player.resetFallDistance();
    }

    private static void applyDashVelocity(LocalPlayer player)
    {
        final Vec3 current = player.getDeltaMovement();
        final double speed = PersonalConfig.SpecialMovement.DASH_SPEED.getDoubleValue();
        final double blend = 0.8D;
        final double newX = current.x * (1.0D - blend) + dashDirection.x * speed * blend;
        final double newZ = current.z * (1.0D - blend) + dashDirection.z * speed * blend;
        final double newY = dashDirection.y != 0.0D
                ? current.y * 0.5D + dashDirection.y * speed * 0.5D
                : current.y;

        player.setDeltaMovement(newX, newY, newZ);
    }

    private static Vec3 dashDirection(Vec3 look)
    {
        double y = Mth.clamp(look.y, -0.7D, 0.7D);
        final double horizontalLength = Math.max(1.0E-4D, Math.sqrt(look.x * look.x + look.z * look.z));
        final double scale = Math.sqrt(Math.max(0.0D, 1.0D - y * y));
        final double x = look.x / horizontalLength * scale;
        final double z = look.z / horizontalLength * scale;

        return new Vec3(x, y, z).normalize();
    }

    
    public static void preTravel(LocalPlayer player)
    {
        if (isEnabled(player) == false || player.isInWater() || player.isInLava()
                || player.getAbilities().flying || player.isFallFlying())
        {
            preTravelVelocity = null;
            return;
        }

        preTravelVelocity = player.getDeltaMovement();

        if (WallSlide.preTravel(player))
        {
            return;
        }

        if (WallSlide.isProtectingJump())
        {
            return;
        }

        if (PersonalConfig.SpecialMovement.AIR_CONTROL.getBooleanValue() && player.onGround() == false && dashActive == false)
        {
            applyAirAcceleration(player);
        }
    }

    private static void applyAirAcceleration(LocalPlayer player)
    {
        final Vec2 move = player.input.getMoveVector();

        if (move.lengthSquared() < 1.0E-4F)
        {
            return;
        }

        final double yaw = Math.toRadians(player.getYRot());
        double wishX = -Math.sin(yaw) * move.y + Math.cos(yaw) * move.x;
        double wishZ = Math.cos(yaw) * move.y + Math.sin(yaw) * move.x;
        final double wishLength = Math.sqrt(wishX * wishX + wishZ * wishZ);

        if (wishLength < 0.01D)
        {
            return;
        }

        wishX /= wishLength;
        wishZ /= wishLength;

        final Vec3 velocity = player.getDeltaMovement();
        final double currentWishSpeed = velocity.x * wishX + velocity.z * wishZ;
        final double addSpeed = PersonalConfig.SpecialMovement.AIR_WISH_SPEED.getDoubleValue() - currentWishSpeed;

        if (addSpeed <= 0.0D)
        {
            return;
        }

        double accelerate = Math.min(PersonalConfig.SpecialMovement.AIR_ACCELERATE.getDoubleValue(), addSpeed);
        final double currentSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);

        if (currentSpeed > 1.0D)
        {
            accelerate *= 0.7D;
        }

        double newX = velocity.x + accelerate * wishX;
        double newZ = velocity.z + accelerate * wishZ;
        final double hardCap = PersonalConfig.SpecialMovement.HARD_CAP.getDoubleValue();
        final double newSpeed = Math.sqrt(newX * newX + newZ * newZ);

        if (newSpeed > hardCap)
        {
            final double scale = hardCap / newSpeed;
            newX *= scale;
            newZ *= scale;
        }

        player.setDeltaMovement(newX, velocity.y, newZ);
    }

    
    public static void postTravel(LocalPlayer player)
    {
        final Vec3 pre = preTravelVelocity;
        preTravelVelocity = null;

        if (pre == null || isEnabled(player) == false)
        {
            return;
        }

        if (WallSlide.isProtectingJump())
        {
            return;
        }

        Vec3 post = player.getDeltaMovement();
        final double preSpeed = horizontalSpeed(pre);
        double postSpeed = horizontalSpeed(post);

        
        
        if (player.horizontalCollision)
        {
            final double speed = horizontalSpeed(post);

            if (speed > 0.05D)
            {
                final double damp = 0.5D;
                player.setDeltaMovement(post.x * damp, post.y, post.z * damp);
            }

            return;
        }

        
        
        if (PersonalConfig.SpecialMovement.BUNNY_HOP.getBooleanValue())
        {
            dampLateral(player);
            post = player.getDeltaMovement();
            postSpeed = horizontalSpeed(post);
        }

        
        final boolean holdingJump = net.minecraft.client.Minecraft.getInstance().options.keyJump.isDown();
        final boolean canRestore = PersonalConfig.SpecialMovement.BUNNY_HOP.getBooleanValue()
                && (player.onGround() == false || holdingJump);

        if (canRestore && preSpeed > 0.1D && postSpeed > 1.0E-3D)
        {
            final double softCap = PersonalConfig.SpecialMovement.SOFT_CAP.getDoubleValue();
            final double hardCap = PersonalConfig.SpecialMovement.HARD_CAP.getDoubleValue();
            final double target;

            if (postSpeed >= preSpeed)
            {
                target = Math.min(postSpeed, hardCap);
            }
            else
            {
                final double lost = preSpeed - postSpeed;

                if (preSpeed <= softCap)
                {
                    target = Math.min(postSpeed + lost * 0.95D, softCap);
                }
                else
                {
                    target = Math.min(postSpeed + lost * 0.97D, hardCap);
                }
            }

            final Vec3 velocity = player.getDeltaMovement();
            final double current = horizontalSpeed(velocity);

            if (target > 0.36D && current > 1.0E-3D)
            {
                final Vec3 wish = PersonalConfig.SpecialMovement.HARD_TURN.getBooleanValue()
                        ? wishDirection(player)
                        : null;

                if (wish != null)
                {
                    
                    player.setDeltaMovement(wish.x * target, velocity.y, wish.z * target);
                }
                else if (Math.abs(target - current) > 1.0E-3D)
                {
                    final double scale = target / current;
                    player.setDeltaMovement(velocity.x * scale, velocity.y, velocity.z * scale);
                }
            }
        }

        final Vec3 velocity = player.getDeltaMovement();
        final double speed = horizontalSpeed(velocity);
        final double hardCap = PersonalConfig.SpecialMovement.HARD_CAP.getDoubleValue();

        if (speed > hardCap)
        {
            final double scale = hardCap / speed;
            player.setDeltaMovement(velocity.x * scale, velocity.y, velocity.z * scale);
        }
    }

    
    private static void handleMultiJump(Minecraft minecraft, LocalPlayer player)
    {
        final boolean jumpDown = minecraft.options.keyJump.isDown();
        final boolean pressed = jumpDown && lastJumpDown == false;
        lastJumpDown = jumpDown;
        final boolean airborne = player.onGround() == false;
        final boolean wasAirborneLastTick = wasGroundedLastTick == false;
        wasGroundedLastTick = player.onGround();

        if (PersonalConfig.SpecialMovement.MULTI_JUMP.getBooleanValue() == false || pressed == false)
        {
            return;
        }

        if (airborne == false || wasAirborneLastTick == false || player.isInWater() || player.isInLava()
                || player.getAbilities().flying || player.isFallFlying() || dashActive)
        {
            
            return;
        }

        if (PersonalConfig.SpecialMovement.JUMP_INFINITE.getBooleanValue() == false
                && airJumps >= PersonalConfig.SpecialMovement.JUMP_COUNT.getIntegerValue())
        {
            return;
        }

        airJumps++;
        final Vec3 velocity = player.getDeltaMovement();
        final double power = ((LivingEntityJumpInvoker) player).xtweak$getJumpPower()
                * PersonalConfig.SpecialMovement.JUMP_POWER.getDoubleValue();
        player.setDeltaMovement(velocity.x, power, velocity.z);
        player.resetFallDistance();
    }

    
    private static Vec3 wishDirection(LocalPlayer player)
    {
        final Vec2 move = player.input.getMoveVector();

        if (move.lengthSquared() < 1.0E-4F)
        {
            return null;
        }

        final double yaw = Math.toRadians(player.getYRot());
        double wishX = -Math.sin(yaw) * move.y + Math.cos(yaw) * move.x;
        double wishZ = Math.cos(yaw) * move.y + Math.sin(yaw) * move.x;
        final double wishLength = Math.sqrt(wishX * wishX + wishZ * wishZ);

        if (wishLength < 0.01D)
        {
            return null;
        }

        return new Vec3(wishX / wishLength, 0.0D, wishZ / wishLength);
    }

    
    private static void dampLateral(LocalPlayer player)
    {
        final Vec3 wish = wishDirection(player);

        if (wish == null)
        {
            return;
        }

        final Vec3 velocity = player.getDeltaMovement();
        final double along = velocity.x * wish.x + velocity.z * wish.z;
        final double perpX = velocity.x - along * wish.x;
        final double perpZ = velocity.z - along * wish.z;

        if (perpX * perpX + perpZ * perpZ < 4.0E-4D)
        {
            return;
        }

        player.setDeltaMovement(along * wish.x + perpX * 0.9D, velocity.y, along * wish.z + perpZ * 0.9D);
    }

    private static double horizontalSpeed(Vec3 velocity)
    {
        return Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
    }

    private static void reset()
    {
        dashActive = false;
        dashTicks = 0;
        dashCooldown = 0;
        dashCharges = PersonalConfig.SpecialMovement.DASH_CHARGES.getIntegerValue();
        dashDirection = Vec3.ZERO;
        lastDashDown = false;
        lastJumpDown = false;
        wasGroundedLastTick = true;
        airJumps = 0;
        preTravelVelocity = null;
    }
}
