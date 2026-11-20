package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class ElytraBounce
{
    public static final String FEATURE_ID = "elytraBounce";

    private static final int COOLDOWN_TICKS = 5;

    private static final int REGLIDE_RETRY_TICKS = 20;

    private static final int LAVA_RADIUS = 2;

    private static final double VOID_MARGIN = 4.0D;

    private static int lastBounceTick = -1;

    private static int reglideTicks;

    private static int reglideArmedTick = -1;

    private static boolean reglideSent;

    private ElytraBounce()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ELYTRA_BOUNCE.getBooleanValue();
    }

    public static boolean onFallFlyingTravelReturn(LocalPlayer player, double preSpeed)
    {
        if (isEnabled() == false || player == null)
        {
            return false;
        }

        if (player.level().isClientSide() == false)
        {
            return false;
        }

        if (player.onGround() == false)
        {
            return false;
        }

        if (PersonalConfig.ElytraBounce.ONLY_WHILE_GLIDING.getBooleanValue() && player.isFallFlying() == false)
        {
            return false;
        }

        if (PersonalConfig.ElytraBounce.STOP_WHEN_SNEAKING.getBooleanValue() && player.isShiftKeyDown())
        {
            return false;
        }

        double minSpeed = PersonalConfig.ElytraBounce.MIN_SPEED.getDoubleValue();

        if (preSpeed < minSpeed)
        {
            return false;
        }

        if (player.tickCount - lastBounceTick < COOLDOWN_TICKS)
        {
            return false;
        }

        if (isNearLavaOrVoid(player))
        {
            return false;
        }

        Vec3 delta = player.getDeltaMovement();
        Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);

        if (flat.lengthSqr() < 1.0E-6D)
        {
            Vec3 look = player.getLookAngle();
            flat = new Vec3(look.x, 0.0D, look.z);
        }

        if (flat.lengthSqr() > 1.0E-6D)
        {
            flat = flat.normalize();
        }

        double strength = PersonalConfig.ElytraBounce.STRENGTH.getDoubleValue();
        double forward = Math.min(preSpeed, 1.0D) * 0.25D + 0.05D;

        player.setDeltaMovement(
                delta.x * 0.5D + flat.x * forward,
                strength,
                delta.z * 0.5D + flat.z * forward
        );

        if (PersonalConfig.ElytraBounce.NO_FALL_DAMAGE.getBooleanValue())
        {
            player.resetFallDistance();
        }

        lastBounceTick = player.tickCount;

        boolean sent = ElytraGlideStart.start(player);
        reglideTicks = sent ? 0 : REGLIDE_RETRY_TICKS;
        reglideArmedTick = player.tickCount;
        reglideSent = sent;

        return true;
    }

    public static void onClientTick()
    {
        if (reglideTicks <= 0)
        {
            return;
        }

        if (isEnabled() == false)
        {
            reglideTicks = 0;

            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            reglideTicks = 0;

            return;
        }

        if (player.tickCount <= reglideArmedTick)
        {
            if (player.tickCount < reglideArmedTick)
            {
                reglideTicks = 0;
            }

            return;
        }

        if (player.isFallFlying())
        {
            if (reglideSent)
            {
                reglideTicks = 0;

                return;
            }

            --reglideTicks;

            return;
        }

        if (reglideSent)
        {
            if (--reglideTicks <= 0)
            {
                giveUpReglide("已发 START_FALL_FLYING，但 " + REGLIDE_RETRY_TICKS
                        + " 刻内本地仍未回到滑翔状态（服务端可能拒绝了：它那边认为你仍在地上 / 没有可用的鞘翅）");
            }

            return;
        }

        if (player.onGround())
        {
            if (--reglideTicks <= 0)
            {
                giveUpReglide("弹起后 " + REGLIDE_RETRY_TICKS + " 刻仍在地面（脉冲没把人抬起来 / 已落地）");
            }

            return;
        }

        if (ElytraGlideStart.start(player))
        {
            reglideSent = true;

            XtweakLog.debug("鞘翅弹跳", "续滑翔",
                    "弹起后第 {} 刻重进滑翔成功（已发 START_FALL_FLYING）",
                    player.tickCount - reglideArmedTick);

            return;
        }

        if (--reglideTicks <= 0)
        {
            giveUpReglide("弹起后离地，但 " + REGLIDE_RETRY_TICKS + " 刻内都没能重新进入滑翔");
        }
    }

    private static void giveUpReglide(String reason)
    {
        reglideTicks = 0;

        XtweakLog.once("elytraBounce.reglideFailed", "鞘翅弹跳", "续滑翔",
                "{}：tryToStartFallFlying() 一直没成功（服务端可能仍认为你在地上 / 身上没有可用鞘翅）。"
                        + "本次弹跳不会假装成功；如果还在空中，按一下跳跃键即可重新滑翔",
                reason);
    }

    private static boolean isNearLavaOrVoid(LocalPlayer player)
    {
        Level level = player.level();

        if (player.getY() < level.getMinY() + VOID_MARGIN)
        {
            return true;
        }

        BlockPos center = player.blockPosition();

        for (int dx = -LAVA_RADIUS; dx <= LAVA_RADIUS; dx++)
        {
            for (int dy = -2; dy <= 1; dy++)
            {
                for (int dz = -LAVA_RADIUS; dz <= LAVA_RADIUS; dz++)
                {
                    if (level.getBlockState(center.offset(dx, dy, dz)).is(Blocks.LAVA))
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }
}
