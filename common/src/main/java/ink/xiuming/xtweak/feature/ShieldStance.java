package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import ink.xiuming.xtweak.config.XTweakConfigs;

import java.util.List;

public final class ShieldStance
{
    private ShieldStance()
    {
    }


    public static boolean isBlockArmActive(InteractionHand hand)
    {
        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || hand == null)
        {
            return false;
        }

        Player player = client.player;

        if (player.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS) == false)
        {
            return false;
        }

        return isUseKeyDown() || isAutoHoldActive();
    }

    public static boolean shouldHideShield(Player player)
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || player == null || player != client.player)
        {
            return false;
        }

        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false
                || PersonalConfigValue.hideShieldWithSword() == false)
        {
            return false;
        }

        return player.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS)
                && player.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD);
    }

    public static boolean shouldDisableShieldBlock(Player player)
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || player == null || player != client.player)
        {
            return false;
        }

        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false
                || PersonalConfigValue.disableShieldBlockWithSword() == false)
        {
            return false;
        }

        return player.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS)
                && player.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD);
    }

    public static boolean shouldUseUnblockedShieldModel(ItemStack stack, LivingEntity entity)
    {
        if (stack == null || stack.is(net.minecraft.world.item.Items.SHIELD) == false)
        {
            return false;
        }

        if (!(entity instanceof Player player))
        {
            return false;
        }

        return shouldDisableShieldBlock(player);
    }

    private static boolean isUseKeyDown()
    {
        Minecraft client = Minecraft.getInstance();

        return client != null && client.options != null && client.options.keyUse.isDown();
    }

    private static boolean isAutoHoldActive()
    {
        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false
                || PersonalConfigValue.autoHold() == false)
        {
            return false;
        }

        return hasOtherPlayerInRange(PersonalConfigValue.range());
    }

    public static boolean hasOtherPlayerInRange(double range)
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || client.level == null || range <= 0.0)
        {
            return false;
        }

        Player self = client.player;
        Vec3 pos = self.position();
        AABB area = new AABB(pos.x - range, pos.y - range, pos.z - range,
                pos.x + range, pos.y + range, pos.z + range);

        List<Entity> entities = client.level.getEntities(self, area,
                (entity) -> entity instanceof Player && entity.isSpectator() == false && entity.isAlive());

        for (Entity entity : entities)
        {
            if (self.distanceTo(entity) <= range)
            {
                return true;
            }
        }

        return false;
    }


    public static float offsetX()
    {
        return PersonalConfigValue.offsetX();
    }

    public static float offsetY()
    {
        return PersonalConfigValue.offsetY();
    }

    public static float offsetZ()
    {
        return PersonalConfigValue.offsetZ();
    }

    public static float animSpeed()
    {
        return PersonalConfigValue.animSpeed();
    }

    public static int armSide(HumanoidArm arm)
    {
        return arm == HumanoidArm.RIGHT ? 1 : -1;
    }


    public static void applyBlockArmStance(com.mojang.blaze3d.vertex.PoseStack poseStack, HumanoidArm arm,
            float swingProgress, int side, ArmTransform shadow)
    {
        poseStack.translate(offsetX() * side, offsetY(), offsetZ());
        shadow.apply(poseStack, arm, 0.0F);

        float blend = 1.0F - Mth.sin(Mth.sqrt(swingProgress) * (float) Math.PI);

        applyOldSwordStance(poseStack, side, swingProgress, blend, animSpeed());
    }

    private static void applyOldSwordStance(com.mojang.blaze3d.vertex.PoseStack poseStack, int side,
            float swingProgress, float blend, float speed)
    {
        float sqrt = Mth.sqrt(swingProgress);
        float scale = Mth.clamp(speed, 0.0F, 4.0F);

        poseStack.translate(side * (-0.139F * blend * scale), 0.06F * blend * scale, 0.20F * blend * scale);
        poseStack.translate(side * 0.430F, -0.190F, 0.520F);
        poseStack.translate(side * -0.141F, 0.08F, -0.72F);

        float f17 = Mth.sin(swingProgress * swingProgress * (float) Math.PI);
        float f22 = Mth.sin(sqrt * (float) Math.PI);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * (45.0F + f17 * -20.0F)));
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * f22 * -20.0F));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(f22 * -80.0F));
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * -45.0F));
        renderOldSwordStance(poseStack, side);
    }

    private static void renderOldSwordStance(com.mojang.blaze3d.vertex.PoseStack poseStack, int side)
    {
        poseStack.translate(-0.2F, 0.126F, 0.2F);
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-102.25F));
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * 15.0F));
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * 80.0F));
    }

    @FunctionalInterface
    public interface ArmTransform
    {
        void apply(com.mojang.blaze3d.vertex.PoseStack poseStack, HumanoidArm arm, float equippedProgress);
    }


    public static boolean pinMainHandHeight(net.minecraft.client.renderer.ItemInHandRenderer renderer,
            HeightAccess height)
    {
        if (XTweakConfigs.Features.PVP_BLOCKING.getBooleanValue() == false
                || isBlockArmActive(InteractionHand.MAIN_HAND) == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null)
        {
            return false;
        }

        ItemStack held = client.player.getMainHandItem();

        height.set(1.0F);

        if (ItemStack.matches(held, height.visibleItem()) == false)
        {
            height.setVisibleItem(held);
        }

        return true;
    }

    public interface HeightAccess
    {
        void set(float value);

        ItemStack visibleItem();

        void setVisibleItem(ItemStack stack);
    }

    public static boolean shouldOverrideAvatarArmPose(Avatar entity, HumanoidArm arm,
            net.minecraft.client.model.HumanoidModel.ArmPose current)
    {
        if (isBlockArmActive(InteractionHand.MAIN_HAND) == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.player == null || entity == null
                || entity.getId() != client.player.getId())
        {
            return false;
        }

        if (entity.getMainArm() != arm)
        {
            return false;
        }

        return current == net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY
                || current == net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
    }

    private static final class PersonalConfigValue
    {
        private static boolean autoHold()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.AUTO_HOLD.getBooleanValue();
        }

        private static boolean hideShieldWithSword()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.HIDE_SHIELD_WITH_SWORD.getBooleanValue();
        }

        private static boolean disableShieldBlockWithSword()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.DISABLE_SHIELD_BLOCK_WITH_SWORD
                    .getBooleanValue();
        }

        private static double range()
        {
            return ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.RANGE.getDoubleValue();
        }

        private static float offsetX()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.OFFSET_X.getDoubleValue();
        }

        private static float offsetY()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.OFFSET_Y.getDoubleValue();
        }

        private static float offsetZ()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.OFFSET_Z.getDoubleValue();
        }

        private static float animSpeed()
        {
            return (float) ink.xiuming.xtweak.config.PersonalConfig.ShieldStance.ANIM_SPEED.getDoubleValue();
        }
    }
}
