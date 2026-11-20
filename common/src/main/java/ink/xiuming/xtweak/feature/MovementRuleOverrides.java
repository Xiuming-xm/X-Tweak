package ink.xiuming.xtweak.feature;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class MovementRuleOverrides
{
    private static final Set<Block> ICE_FAMILY = Set.of(
            Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.FROSTED_ICE);

    private static final float NORMAL_FRICTION = 0.6F;

    private static final Set<String> LOGGED_ONCE = ConcurrentHashMap.newKeySet();

    private MovementRuleOverrides()
    {
    }

    public static boolean isLocalPlayer(Entity entity)
    {
        return entity instanceof LocalPlayer;
    }

    public static boolean isLocalPlayerOrIntegratedServerSelf(Entity entity)
    {
        if (entity == null)
        {
            return false;
        }

        if (entity instanceof LocalPlayer)
        {
            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer local = minecraft == null ? null : minecraft.player;

        return local != null && entity.getUUID().equals(local.getUUID());
    }

    public static void logFirstApply(String key, String message)
    {
        if (LOGGED_ONCE.add(key))
        {
            FeatureGuard.run(key, "首次生效自证",
                    () -> XtweakLog.info("移动规则", key, message));
        }
    }


    public static boolean keepCrawlingSlowdownOnly(LivingEntity self)
    {
        return self.isVisuallyCrawling();
    }


    public static float overrideGroundFriction(LivingEntity self, float friction)
    {
        boolean ice = XTweakConfigs.Features.MOVE_RULE_NO_ICE_SLIPPERINESS.getBooleanValue();
        boolean slime = XTweakConfigs.Features.MOVE_RULE_NO_SLIME_SLOWDOWN.getBooleanValue();

        if ((ice || slime) == false || isLocalPlayer(self) == false || self.onGround() == false)
        {
            return friction;
        }

        Block below = self.level().getBlockState(self.getBlockPosBelowThatAffectsMyMovement()).getBlock();

        if (ice && ICE_FAMILY.contains(below))
        {
            logFirstApply("moveRuleNoIceSlipperiness",
                    "X-Tweak: 禁用冰块打滑已生效 —— 把冰家族的摩擦系数换成普通地面 0.6（只对本机玩家本次移动）");
            return NORMAL_FRICTION;
        }

        if (slime && below instanceof SlimeBlock)
        {
            logFirstApply("moveRuleNoSlimeSlowdown",
                    "X-Tweak: 禁用粘液块减速已生效 —— 把粘液块的 0.8 摩擦系数换成普通地面 0.6（只对本机玩家本次移动）");
            return NORMAL_FRICTION;
        }

        return friction;
    }


    public static float overrideSpeedFactor(Entity self, float original)
    {
        if (original >= 1.0F || isLocalPlayer(self) == false)
        {
            return original;
        }

        Block responsible = responsibleSpeedFactorBlock(self);

        if (responsible instanceof SoulSandBlock && XTweakConfigs.Features.MOVE_RULE_NO_SOUL_SAND_SLOWDOWN.getBooleanValue())
        {
            logFirstApply("moveRuleNoSoulSandSlowdown",
                    "X-Tweak: 禁用灵魂沙减速已生效 —— 灵魂沙的 speedFactor 0.4 在本机玩家身上按 1.0 处理");
            return 1.0F;
        }

        if (responsible instanceof HoneyBlock && XTweakConfigs.Features.MOVE_RULE_NO_HONEY_SLOWDOWN.getBooleanValue())
        {
            logFirstApply("moveRuleNoHoneySlowdown",
                    "X-Tweak: 禁用蜂蜜块减速已生效 —— 蜂蜜块的 speedFactor 0.4 在本机玩家身上按 1.0 处理");
            return 1.0F;
        }

        return original;
    }

    public static float overrideJumpFactor(Entity self, float original)
    {
        if (original >= 1.0F || isLocalPlayer(self) == false)
        {
            return original;
        }

        if (responsibleJumpFactorBlock(self) instanceof HoneyBlock
                && XTweakConfigs.Features.MOVE_RULE_NO_HONEY_SLOWDOWN.getBooleanValue())
        {
            logFirstApply("moveRuleNoHoneySlowdownJump",
                    "X-Tweak: 禁用蜂蜜块减速已生效 —— 蜂蜜块的 jumpFactor 0.5 在本机玩家身上按 1.0 处理");
            return 1.0F;
        }

        return original;
    }

    private static Block responsibleSpeedFactorBlock(Entity self)
    {
        Level level = self.level();
        BlockState at = level.getBlockState(self.blockPosition());
        Block atBlock = at.getBlock();

        if (at.is(Blocks.WATER) || at.is(Blocks.BUBBLE_COLUMN))
        {
            return atBlock;
        }

        if (atBlock.getSpeedFactor() == 1.0F)
        {
            return level.getBlockState(self.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        }

        return atBlock;
    }

    private static Block responsibleJumpFactorBlock(Entity self)
    {
        Level level = self.level();
        Block atBlock = level.getBlockState(self.blockPosition()).getBlock();

        if (atBlock.getJumpFactor() == 1.0F)
        {
            return level.getBlockState(self.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        }

        return atBlock;
    }


    public static int clearedJumpDelay()
    {
        return 0;
    }


    public static void applySuppressedBounce(Entity entity)
    {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D));
        logFirstApply("moveRuleNoSlimeBounce",
                "X-Tweak: 禁用粘液块弹跳已生效 —— 按原版「抑制弹跳」分支处理：不调用 bounceUp，"
                        + "并把竖直速度清零（与潜行落在粘液块上一致）");
    }
}
