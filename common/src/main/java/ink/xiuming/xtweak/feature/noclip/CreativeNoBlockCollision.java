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

public final class CreativeNoBlockCollision
{
    private static final String FEATURE = "创造无方块碰撞";

    private static final String FEATURE_ID = "creativeNoBlockCollision";

    private CreativeNoBlockCollision()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CREATIVE_NO_BLOCK_COLLISION.getBooleanValue();
    }


    public static void tickLocalPlayer(LocalPlayer player)
    {
        if (isEnabled() == false || player == null || player != localPlayer())
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "开启本地无碰撞", () -> applyNoclip(player));
    }

    private static void applyNoclip(LocalPlayer player)
    {
        if (shouldClip(player) == false)
        {
            return;
        }

        player.noPhysics = true;

        player.setOnGround(false);

        XtweakLog.onStateChange("creativeNoBlockCollision.engaged", FEATURE, "生效状态", Boolean.TRUE,
                "已把本地玩家按旁观者处理（noPhysics=true）：方块不再阻挡移动"
                        + "（纯客户端；服务端是否接受取决于服务端，见位置纠正那条日志）");
    }


    public static boolean shouldRefusePositionCorrection(Entity entity, PositionMoveRotation change, Set<Relative> relatives)
    {
        return FeatureGuard.call(FEATURE_ID, "判定是否拒绝位置纠正",
                () -> computeRefuseCorrection(entity, change, relatives),
                Boolean.FALSE);
    }

    private static boolean computeRefuseCorrection(Entity entity, PositionMoveRotation change, Set<Relative> relatives)
    {
        LocalPlayer player = localPlayer();

        if (player == null || entity != player || shouldClip(player) == false)
        {
            return false;
        }

        if (relatives != null && relatives.isEmpty() == false)
        {
            return false;
        }

        if (change == null || change.position() == null || player.level() == null)
        {
            return false;
        }

        AABB currentBox = player.getBoundingBox();

        if (intersectsBlocks(player, currentBox) == false)
        {
            return false;
        }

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


    public static boolean shouldUseSpectatorCamera()
    {
        return isEnabled() && shouldClip(localPlayer());
    }


    private static boolean shouldClip(LocalPlayer player)
    {
        if (isEnabled() == false || player == null || player != localPlayer())
        {
            return false;
        }

        if (player.level() == null || player.level().isClientSide() == false)
        {
            return false;
        }

        if (player.isSpectator())
        {
            return false;
        }

        if (player.isCreative() == false)
        {
            return false;
        }

        return player.getAbilities().flying;
    }

    private static LocalPlayer localPlayer()
    {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.player;
    }

    private static boolean intersectsBlocks(LocalPlayer player, AABB box)
    {
        return player.level().getBlockCollisions(player, box).iterator().hasNext();
    }
}
