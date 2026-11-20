package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class CropBreakGuard
{
    private static final int MESSAGE_COOLDOWN_TICKS = 20;

    private static final String MESSAGE_KEY = "xtweak.message.immatureCrop";

    private static int lastMessageTick = Integer.MIN_VALUE;

    private static final String FEATURE_ID = "cropBreakGuardBreaking";

    private CropBreakGuard()
    {
    }


    public static boolean isImmatureCrop(BlockState state)
    {
        Block block = state.getBlock();

        if (block instanceof CropBlock crop)
        {
            return crop.getAge(state) < crop.getMaxAge();
        }

        if (block instanceof NetherWartBlock)
        {
            return ageOf(state, NetherWartBlock.AGE, NetherWartBlock.MAX_AGE);
        }

        if (block instanceof CocoaBlock)
        {
            return ageOf(state, CocoaBlock.AGE, CocoaBlock.MAX_AGE);
        }

        if (block instanceof StemBlock)
        {
            return ageOf(state, StemBlock.AGE, StemBlock.MAX_AGE);
        }

        if (block instanceof PitcherCropBlock)
        {
            return ageOf(state, PitcherCropBlock.AGE, PitcherCropBlock.MAX_AGE);
        }

        if (block instanceof SweetBerryBushBlock)
        {
            return ageOf(state, SweetBerryBushBlock.AGE, SweetBerryBushBlock.MAX_AGE);
        }

        return false;
    }

    private static boolean ageOf(BlockState state, IntegerProperty property, int maxAge)
    {
        try
        {
            int age = state.getValueOrElse(property, maxAge);

            return age < maxAge;
        }
        catch (RuntimeException ignored)
        {
            return false;
        }
    }


    public static boolean shouldBlock(BlockState state)
    {
        if (SelfActionGuard.isOwned())
        {
            return false;
        }

        if (XTweakConfigs.Features.BLOCK_IMMATURE_CROP_BREAKING.getBooleanValue() == false)
        {
            return false;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null)
        {
            return false;
        }

        if (PersonalConfig.CropBreakGuard.SNEAK_BYPASS.getBooleanValue() && player.isCrouching())
        {
            return false;
        }

        boolean immature = FeatureGuard.call(FEATURE_ID, "判定未成熟作物",
                () -> isImmatureCrop(state), Boolean.FALSE);

        return immature;
    }

    public static void onBlocked(BlockPos pos)
    {
        FeatureGuard.run(FEATURE_ID, "拦截未成熟作物的破坏", () ->
        {
            logFirstApply();
            showMessageIfEnabled();
        });
    }


    private static void showMessageIfEnabled()
    {
        if (PersonalConfig.CropBreakGuard.MESSAGE.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            return;
        }

        int now = player.tickCount;

        if (lastMessageTick != Integer.MIN_VALUE && now - lastMessageTick < MESSAGE_COOLDOWN_TICKS)
        {
            return;
        }

        lastMessageTick = now;
        player.displayClientMessage(Component.translatable(MESSAGE_KEY), true);
    }

    private static void logFirstApply()
    {
        XtweakLog.once(FEATURE_ID + ".firstBlock", FEATURE_ID, "拦截破坏",
                "已阻止一次未成熟作物的破坏（客户端不发 ServerboundPlayerActionPacket）");
    }
}
