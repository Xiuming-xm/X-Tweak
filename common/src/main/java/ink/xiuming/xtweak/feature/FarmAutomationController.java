package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.FishingHookAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class FarmAutomationController
{
    public static final String FEATURE_ID = "farmAuto";

    private static final double BLOCK_REACH_PADDING = 1.0D;

    private static final double ENTITY_REACH_PADDING = 3.0D;

    public static final int RANGE_MAX = 30;

    public static final int ACTIONS_PER_TICK_MAX = 20;

    private static final int FISHING_MIN_GAP_TICKS = 4;

    private static final Set<net.minecraft.world.item.Item> HARVEST_TOOLS = Set.of(
            Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE,
            Items.GOLDEN_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE,
            Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE,
            Items.GOLDEN_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE,
            Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.IRON_SHOVEL,
            Items.GOLDEN_SHOVEL, Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL,
            Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE,
            Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);

    private static final int MODE_FARMER = 0;
    private static final int MODE_WEED = 1;
    private static final int MODE_FEED = 2;
    private static final int MODE_FISHING = 3;
    private static final int MODE_SHEAR = 4;
    private static final int[] ROUND_COUNTERS = new int[5];

    private static final int LEDGER_OWNER_NONE = 0;
    private static final int LEDGER_OWNER_PLANT = 1;
    private static final int LEDGER_OWNER_COCOA = 2;
    private static final int LEDGER_OWNER_FEED = 3;
    private static final int LEDGER_OWNER_SHEAR = 4;

    private static final int LEDGER_OWNER_BONEMEAL = 6;
    private static final int LEDGER_OWNER_BLAZE = 7;

    private static int currentMode = MODE_FARMER;

    private static final int PERSISTENT_CHECK_INTERVAL_TICKS = 200;

    private static final int OPEN_WATER_RETRY_TICKS = 100;

    private static long fishRecastAt;
    private static Item lastSeed;
    private static boolean abortRestOfTick;

    private static boolean replantRanThisTick;

    private static boolean warnedNoRod;
    private static boolean warnedFishingFilter;
    private static boolean warnedFishingFluid;
    private static boolean warnedOpenWater;
    private static Boolean lastOpenWater;
    private static boolean warnedBitingAccessor;
    private static final String ONCE_KEY_BITING_ACCESSOR = "farmAuto.fishingBitingAccessor";


    private static long bobberSpawnTime;
    private static double prevHookY = Double.NaN;
    private static double baselineY = Double.NaN;
    private static long fishBitesAt;


    private static int reelInLeft;
    private static long reelInNextAt;
    private static long persistentCheckAt;
    private static long turnUntil;
    private static float savedYaw;
    private static float savedPitch;
    private static boolean turnActive;
    private static int fishCaught;
    private static long lastBiteAt;


    private static final Map<UUID, Long> FEED_COOLDOWN_UNTIL = new HashMap<>();

    private FarmAutomationController()
    {
    }


    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        MultiPlayerGameMode gameMode = minecraft == null ? null : minecraft.gameMode;

        FarmHotbarSupply.beginTick();

        try
        {
            if (canRun(minecraft, player, gameMode))
            {
                runRound(player, gameMode);
            }
            else
            {
                resetRuntimeState();

                FarmHotbarSupply.releaseImmediately(player, gameMode);
            }
        }
        finally
        {
            FarmHotbarSupply.endTick(player, gameMode);
        }
    }

    private static boolean canRun(Minecraft minecraft, LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        if (minecraft == null || player == null || gameMode == null || minecraft.level == null)
        {
            return false;
        }

        if (anyFeatureOn() == false)
        {
            return false;
        }

        if (minecraft.screen != null
                && (player.containerMenu != player.inventoryMenu
                        || player.containerMenu.getCarried().isEmpty() == false))
        {
            return false;
        }

        if (player.isAlive() == false || player.isSpectator())
        {
            return false;
        }

        return true;
    }

    private static boolean anyFeatureOn()
    {
        return XTweakConfigs.Features.AUTO_HARVEST_FARMER.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_WEED.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_FEED.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_SHEAR.getBooleanValue()
                || XTweakConfigs.Features.AUTO_HARVEST_FISHING.getBooleanValue();
    }

    private static boolean modeOn(int mode)
    {
        switch (mode)
        {
            case MODE_FARMER:
                return XTweakConfigs.Features.AUTO_HARVEST_FARMER.getBooleanValue();
            case MODE_WEED:
                return XTweakConfigs.Features.AUTO_HARVEST_WEED.getBooleanValue();
            case MODE_FEED:
                return XTweakConfigs.Features.AUTO_HARVEST_FEED.getBooleanValue();
            case MODE_SHEAR:
                return XTweakConfigs.Features.AUTO_HARVEST_SHEAR.getBooleanValue();
            case MODE_FISHING:
                return XTweakConfigs.Features.AUTO_HARVEST_FISHING.getBooleanValue();
            default:
                return false;
        }
    }

    private static void resetRuntimeState()
    {
        for (int i = 0; i < ROUND_COUNTERS.length; ++i)
        {
            ROUND_COUNTERS[i] = 0;
        }

        fishRecastAt = 0L;
        resetFishingState();
        FEED_COOLDOWN_UNTIL.clear();
        abortRestOfTick = false;
    }

    private static void resetFishingState()
    {
        bobberSpawnTime = 0L;
        prevHookY = Double.NaN;
        baselineY = Double.NaN;
        fishBitesAt = 0L;
        reelInLeft = 0;
        reelInNextAt = 0L;
        persistentCheckAt = 0L;
        cancelTurn();
    }

    private static void cancelTurn()
    {
        if (turnActive == false)
        {
            return;
        }

        turnActive = false;
        turnUntil = 0L;

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player != null)
        {
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
    }


    private static void runRound(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        clampRanges();

        abortRestOfTick = false;

        if (modeOn(MODE_FISHING) && speedGate(MODE_FISHING, PersonalConfig.FarmFishingRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_FISHING);
            fishingRound(player, gameMode, budget(PersonalConfig.FarmFishingRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_FEED) && speedGate(MODE_FEED, PersonalConfig.FarmFeedRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_FEED);
            feedRound(player, gameMode, budget(PersonalConfig.FarmFeedRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_SHEAR) && speedGate(MODE_SHEAR, PersonalConfig.FarmShearRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_SHEAR);
            shearRound(player, gameMode, budget(PersonalConfig.FarmShearRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_WEED) && speedGate(MODE_WEED, PersonalConfig.FarmWeedRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_WEED);
            weedRound(player, gameMode, budget(PersonalConfig.FarmWeedRunner.ACTIONS_PER_TICK));

            if (abortRestOfTick)
            {
                return;
            }
        }

        if (modeOn(MODE_FARMER) && speedGate(MODE_FARMER, PersonalConfig.FarmCropRunner.TICKS_PER_ACTION))
        {
            beginMode(MODE_FARMER);
            farmerRound(player, gameMode, perTick(PersonalConfig.FarmCropRunner.ACTIONS_PER_TICK));
        }
    }

    private static boolean speedGate(int mode, fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        int interval = Mth.clamp(config.getIntegerValue(), 1, 20);

        ROUND_COUNTERS[mode]++;

        if (ROUND_COUNTERS[mode] < interval)
        {
            return false;
        }

        ROUND_COUNTERS[mode] = 0;

        return true;
    }

    private static void beginMode(int mode)
    {
        currentMode = mode;
        FarmHotbarSupply.setAllowBackpack(searchBackpack());

        FarmHotbarSupply.setAllowedHotbarSlots(allowedBackpackSlots());
        FarmHotbarSupply.setPreferOffhand(preferOffhand());
        FarmHotbarSupply.setRestoreOffhand(restoreOffhand());
    }

    private static java.util.Set<Integer> allowedBackpackSlots()
    {
        if (currentMode != MODE_FARMER)
        {
            return java.util.Set.of();
        }

        return FarmHotbarSupply.parseHotbarSlots(
                PersonalConfig.FarmCropRunner.BACKPACK_SLOT_WHITELIST.getStringValue());
    }

    private static boolean preferOffhand()
    {
        switch (currentMode)
        {
            case MODE_FARMER:
                return PersonalConfig.FarmCropRunner.usesOffHand();
            case MODE_FEED:
                return PersonalConfig.FarmFeedRunner.usesOffHand();
            case MODE_SHEAR:
                return PersonalConfig.FarmShearRunner.usesOffHand();
            case MODE_FISHING:
            case MODE_WEED:
            default:
                return false;
        }
    }

    private static boolean restoreOffhand()
    {
        switch (currentMode)
        {
            case MODE_FARMER:
                return PersonalConfig.FarmCropRunner.RESTORE_OFFHAND.getBooleanValue();
            case MODE_FEED:
                return PersonalConfig.FarmFeedRunner.RESTORE_OFFHAND.getBooleanValue();
            case MODE_SHEAR:
                return PersonalConfig.FarmShearRunner.RESTORE_OFFHAND.getBooleanValue();
            case MODE_FISHING:
            case MODE_WEED:
            default:
                return true;
        }
    }

    private static boolean searchBackpack()
    {
        return ink.xiuming.xtweak.feature.SupplySettings.backpackEnabled();
    }

    private static Budget budget(fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        return new Budget(perTick(config));
    }

    private static int perTick(fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        return Mth.clamp(config.getIntegerValue(), 1, ACTIONS_PER_TICK_MAX);
    }

    private static void farmerRound(LocalPlayer player, MultiPlayerGameMode gameMode, int perTick)
    {
        Budget budget = new Budget(perTick);

        replantRanThisTick = false;

        harvestRound(player, gameMode, budget);

        if (abortRestOfTick)
        {
            return;
        }

        if (PersonalConfig.FarmCropRunner.REPLANT.getBooleanValue())
        {
            plantRound(player, gameMode, budget);

            boolean replantPending = abortRestOfTick;

            if (replantPending == false)
            {
                cocoaRound(player, gameMode, budget);

                if (abortRestOfTick)
                {
                    return;
                }
            }
            else
            {
                abortRestOfTick = false;
            }
        }

        if (PersonalConfig.FarmCropRunner.BONEMEAL.getBooleanValue())
        {
            bonemealRound(player, gameMode, budget);
            blazePowderRound(player, gameMode, budget);
        }
    }


    private static void harvestRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);
        boolean replantAfterHarvest = PersonalConfig.FarmCropRunner.REPLANT.getBooleanValue();

        for (BlockPos pos : scan(player, radius))
        {
            BlockState state = player.level().getBlockState(pos);

            if (FarmFeedTables.isMature(player.level(), pos, state) == false)
            {
                continue;
            }

            BlockPos target = FarmFeedTables.harvestTarget(player.level(), pos, state);

            if (target == null)
            {
                continue;
            }

            if (isWithinBlockReach(player, target) == false)
            {
                continue;
            }

            if (budget.isEmpty())
            {
                return;
            }

            if (FarmFeedTables.isUseHarvest(state))
            {
                boolean needEmptyHand = FarmHotbarSupply.useOffhandMode() == false;

                if (needEmptyHand)
                {
                    int handResult = FarmHotbarSupply.acquire(player, gameMode, Items.AIR);

                    if (handResult == FarmHotbarSupply.RESULT_MISSING)
                    {
                        continue;
                    }
                }

                try
                {
                    if (budget.take() == false)
                    {
                        return;
                    }

                    BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
                    gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
                }
                finally
                {
                    if (needEmptyHand)
                    {
                        FarmHotbarSupply.release(player, gameMode);
                    }
                }
            }
            else
            {
                switchToFortuneTool(player);

                if (budget.take() == false)
                {
                    return;
                }

                gameMode.startDestroyBlock(target, Direction.UP);
            }

            if (replantAfterHarvest)
            {
                replantSameCrop(player, gameMode, target, state, budget);
            }

            if (budget.isEmpty())
            {
                return;
            }
        }
    }

    private static void replantSameCrop(LocalPlayer player, MultiPlayerGameMode gameMode,
            BlockPos harvestedPos, BlockState harvestedState, Budget budget)
    {
        Item seed = FarmFeedTables.seedForCrop(harvestedState.getBlock());

        if (seed == null)
        {
            return;
        }

        if (isItemReachable(player, seed) == false)
        {
            return;
        }

        if (budget.isEmpty())
        {
            return;
        }

        // 没有可补种的位置/不在交互距离内时，不要先取种子（否则会在范围外也开盒取一组）。
        Block preBlockType = FarmFeedTables.seedBlock(new ItemStack(seed));

        if (preBlockType == null)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);

            return;
        }

        BlockState preState = preBlockType.defaultBlockState();
        BlockPos preSoil = harvestedPos.below();

        if (FarmFeedTables.canPlantAt(player.level(), harvestedPos, preState) == false
                || isWithinBlockReach(player, preSoil) == false)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);

            return;
        }

        int swap = acquireForAutoSwitch(player, gameMode, seed, LEDGER_OWNER_PLANT);

        if (swap == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (swap == FarmHotbarSupply.RESULT_MISSING)
        {
            return;
        }

        replantRanThisTick = true;

        try
        {
            Block seedBlockType = FarmFeedTables.seedBlock(new ItemStack(seed));

            if (seedBlockType == null)
            {
                return;
            }

            BlockState plantState = seedBlockType.defaultBlockState();

            BlockPos soil = harvestedPos.below();

            if (FarmFeedTables.canPlantAt(player.level(), harvestedPos, plantState) == false)
            {
                return;
            }

            if (isWithinBlockReach(player, soil) == false)
            {
                return;
            }

            budget.take();

            BlockHitResult hit = new BlockHitResult(
                    new Vec3(harvestedPos.getX() + 0.5D, harvestedPos.getY(), harvestedPos.getZ() + 0.5D),
                    Direction.UP, soil, false);

            gameMode.useItemOn(player, handForAction(player, seed), hit);
            lastSeed = seed;
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    private static void switchToFortuneTool(LocalPlayer player)
    {
        if (PersonalConfig.FarmCropRunner.AUTO_SWITCH_HOTBAR.getBooleanValue() == false)
        {
            return;
        }

        ItemStack held = player.getMainHandItem();

        if (held.isEmpty() == false && HARVEST_TOOLS.contains(held.getItem()))
        {
            return;
        }

        int slot = findFortuneToolSlot(player);

        if (slot >= 0)
        {
            FarmHotbarSupply.selectSlotNow(player, slot);
        }
    }

    private static int findFortuneToolSlot(LocalPlayer player)
    {
        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (stack.isEmpty() || HARVEST_TOOLS.contains(stack.getItem()) == false)
            {
                continue;
            }

            if (stack.isEnchanted())
            {
                return i;
            }
        }

        return -1;
    }


    private static void plantRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        if (budget.isEmpty())
        {
            return;
        }

        Item seedItem = chooseSeedItem(player);

        if (seedItem == null)
        {
            XtweakLog.once("farmAuto.noSeed", FEATURE_ID, "补种",
                    "主手 / 副手 / 快捷栏里都没有可种的种子，本功能的「补种」不会做任何事"
                            + "（如需从主背包自动换出，请打开「通用」分类的「从背包中取出物品」总开关）");

            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);

            return;
        }

        net.minecraft.world.level.block.Block seedBlock =
                FarmFeedTables.seedBlock(new ItemStack(seedItem));

        if (seedBlock == null)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);

            return;
        }

        BlockState plantState = seedBlock.defaultBlockState();
        Level level = player.level();
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);

        List<BlockPos> positions = scan(player, radius);
        boolean hasTarget = false;

        for (BlockPos pos : positions)
        {
            if (FarmFeedTables.canPlantAt(level, pos, plantState) == false)
            {
                continue;
            }

            if (level.getBlockState(pos.below()).getBlock() == Blocks.KELP_PLANT)
            {
                continue;
            }

            if (isWithinBlockReach(player, pos.below()) == false)
            {
                continue;
            }

            hasTarget = true;
            break;
        }

        if (hasTarget == false)
        {
            if (replantRanThisTick == false)
            {
                FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);
            }

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, seedItem, LEDGER_OWNER_PLANT);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            if (replantRanThisTick == false)
            {
                FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_PLANT);
            }

            return;
        }

        budget.capToHeldCount(FarmHotbarSupply.heldCount(player, seedItem));

        try
        {
            for (BlockPos pos : positions)
            {
                if (FarmFeedTables.canPlantAt(level, pos, plantState) == false)
                {
                    continue;
                }

                BlockPos below = pos.below();

                if (level.getBlockState(below).getBlock() == Blocks.KELP_PLANT)
                {
                    continue;
                }

                if (isWithinBlockReach(player, below) == false)
                {
                    continue;
                }

                if (budget.take() == false)
                {
                    return;
                }

                BlockHitResult hit = new BlockHitResult(
                        new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D),
                        Direction.UP, below, false);

                gameMode.useItemOn(player, handForAction(player, seedItem), hit);
                lastSeed = seedItem;

                if (FarmHotbarSupply.stillHolding(player, seedItem) == false)
                {
                    return;
                }

                if (budget.isEmpty())
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    private static Item chooseSeedItem(LocalPlayer player)
    {
        ItemStack offhand = player.getOffhandItem();

        if (FarmFeedTables.isSeed(offhand))
        {
            return offhand.getItem();
        }

        ItemStack held = player.getMainHandItem();

        if (FarmFeedTables.isSeed(held))
        {
            return held.getItem();
        }

        if (lastSeed != null && isInHotbar(player, lastSeed))
        {
            return lastSeed;
        }

        for (int i = 0; i < 9; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (FarmFeedTables.isSeed(stack))
            {
                return stack.getItem();
            }
        }

        if (searchBackpack())
        {
            for (int i = 9; i < 36; ++i)
            {
                ItemStack stack = player.getInventory().getItem(i);

                if (FarmFeedTables.isSeed(stack))
                {
                    return stack.getItem();
                }
            }
        }

        // 种子可能只在潜影盒里；先按内容挑一个，后面的 acquire 会负责打开潜影盒取物
        ItemStack fromShulker = ink.xiuming.xtweak.feature.ShulkerExtraction
                .findAvailable(FarmFeedTables::isSeed);

        if (fromShulker.isEmpty() == false)
        {
            return fromShulker.getItem();
        }

        return null;
    }

    private static boolean isInHotbar(LocalPlayer player, Item item)
    {
        for (int i = 0; i < 9; ++i)
        {
            if (player.getInventory().getItem(i).is(item))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isInMainInventory(LocalPlayer player, Item item)
    {
        for (int i = 9; i < 36; ++i)
        {
            if (player.getInventory().getItem(i).is(item))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isItemReachable(LocalPlayer player, Item item)
    {
        if (player.getMainHandItem().is(item)
                || player.getOffhandItem().is(item)
                || isInHotbar(player, item))
        {
            return true;
        }

        if (searchBackpack() && isInMainInventory(player, item))
        {
            return true;
        }

        return ink.xiuming.xtweak.feature.ShulkerExtraction
                .findAvailable(stack -> stack.is(item)).isEmpty() == false;
    }


    private static boolean hasCocoaTarget(LocalPlayer player, Level level, int radius)
    {
        int centerX = Mth.floor(player.getX());
        int centerY = Mth.floor(player.getY() + 0.2D);
        int centerZ = Mth.floor(player.getZ());

        for (int dy = 0; dy <= 7; ++dy)
        {
            for (int dz = -radius; dz <= radius; ++dz)
            {
                for (int dx = -radius; dx <= radius; ++dx)
                {
                    BlockPos logPos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);

                    if (isWithinSphere(player, logPos, radius) == false)
                    {
                        continue;
                    }

                    if (level.getBlockState(logPos).getBlock() != Blocks.JUNGLE_LOG)
                    {
                        continue;
                    }

                    for (Direction face : HORIZONTAL_DIRECTIONS)
                    {
                        BlockPos cocoaPos = logPos.relative(face);
                        BlockState cocoa = Blocks.COCOA.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.CocoaBlock.FACING, face);

                        if (cocoa.canSurvive(level, cocoaPos) && isWithinBlockReach(player, logPos))
                        {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    private static void cocoaRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        if (budget.isEmpty())
        {
            return;
        }

        if (isItemReachable(player, Items.COCOA_BEANS) == false)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_COCOA);

            return;
        }

        Level level = player.level();
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);

        if (hasCocoaTarget(player, level, radius) == false)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_COCOA);

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, Items.COCOA_BEANS, LEDGER_OWNER_COCOA);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_COCOA);

            return;
        }

        try
        {
            int centerX = Mth.floor(player.getX());
            int centerY = Mth.floor(player.getY() + 0.2D);
            int centerZ = Mth.floor(player.getZ());

            for (int dy = 0; dy <= 7; ++dy)
            {
                for (int dz = -radius; dz <= radius; ++dz)
                {
                    for (int dx = -radius; dx <= radius; ++dx)
                    {
                        BlockPos logPos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);

                        if (isWithinSphere(player, logPos, radius) == false)
                        {
                            continue;
                        }

                        if (level.getBlockState(logPos).getBlock() != Blocks.JUNGLE_LOG)
                        {
                            continue;
                        }

                        for (int f = 0; f < HORIZONTAL_DIRECTIONS.length; ++f)
                        {
                            Direction face = HORIZONTAL_DIRECTIONS[f];
                            BlockPos cocoaPos = logPos.relative(face);
                            BlockState cocoa = Blocks.COCOA.defaultBlockState()
                                    .setValue(net.minecraft.world.level.block.CocoaBlock.FACING, face);

                            if (cocoa.canSurvive(level, cocoaPos) == false)
                            {
                                continue;
                            }

                            if (isWithinBlockReach(player, logPos) == false)
                            {
                                continue;
                            }

                            if (budget.take() == false)
                            {
                                return;
                            }

                            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(logPos), face, logPos, false);

                            gameMode.useItemOn(player, handForAction(player, Items.COCOA_BEANS), hit);

                            if (budget.isEmpty())
                            {
                                return;
                            }
                        }
                    }
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }


    private static void bonemealRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        fertilizeRound(player, gameMode, budget, LEDGER_OWNER_BONEMEAL, Items.BONE_MEAL,
                (pos, state) -> FarmFeedTables.isRipenable(player.level(), pos, state));
    }

    private static void blazePowderRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        if (PersonalConfig.FarmCropRunner.BONEMEAL_NETHER_WART.getBooleanValue() == false)
        {
            XtweakLog.once("farmAuto.bonemealNetherWartOff", FEATURE_ID, "烈焰粉催熟",
                    "「烈焰粉催熟下界疣」未开启（farmAutoBonemealNetherWart=false）—— 下界疣不参与催熟");

            return;
        }

        fertilizeRound(player, gameMode, budget, LEDGER_OWNER_BLAZE, Items.BLAZE_POWDER,
                (pos, state) -> FarmFeedTables.isBlazePowderTarget(state));
    }

    private static void fertilizeRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget,
            int ledgerOwner, Item material, java.util.function.BiPredicate<BlockPos, BlockState> isTarget)
    {
        if (budget.isEmpty())
        {
            return;
        }

        Level level = player.level();
        int radius = range(MODE_FARMER, PersonalConfig.FarmCropRunner.RANGE_FARMER);

        List<BlockPos> positions = scan(player, radius);
        boolean hasTarget = false;

        for (BlockPos pos : positions)
        {
            if (isTarget.test(pos, level.getBlockState(pos)) && isWithinBlockReach(player, pos))
            {
                hasTarget = true;
                break;
            }
        }

        if (hasTarget == false)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, ledgerOwner);

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, material, ledgerOwner);

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, ledgerOwner);

            return;
        }

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        budget.capToHeldCount(FarmHotbarSupply.heldCount(player, material));

        try
        {
            for (BlockPos pos : positions)
            {
                if (isTarget.test(pos, level.getBlockState(pos)) == false)
                {
                    continue;
                }

                if (isWithinBlockReach(player, pos) == false)
                {
                    continue;
                }

                if (budget.take() == false)
                {
                    return;
                }

                BlockHitResult hit = new BlockHitResult(
                        new Vec3(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D),
                        Direction.UP, pos, false);

                gameMode.useItemOn(player, handForAction(player, material), hit);

                if (FarmHotbarSupply.stillHolding(player, material) == false)
                {
                    return;
                }

                if (budget.isEmpty())
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }


    private static void weedRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        boolean removeFlowers = PersonalConfig.FarmWeedRunner.WEED_FLOWERS.getBooleanValue();
        Level level = player.level();
        int radius = range(MODE_WEED, PersonalConfig.FarmWeedRunner.RANGE_WEED);

        for (BlockPos pos : scan(player, radius))
        {
            BlockState state = level.getBlockState(pos);

            if (FarmFeedTables.isWeed(state) == false)
            {
                continue;
            }

            if (removeFlowers == false && FarmFeedTables.isFlower(state))
            {
                continue;
            }

            if (isWithinBlockReach(player, pos) == false)
            {
                continue;
            }

            if (budget.take() == false)
            {
                return;
            }

            gameMode.startDestroyBlock(pos, Direction.UP);

            if (budget.isEmpty())
            {
                return;
            }
        }
    }


    private static void feedRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        ClientLevel level = player.level() instanceof ClientLevel clientLevel ? clientLevel : null;

        if (level == null)
        {
            return;
        }

        int radius = range(MODE_FEED, PersonalConfig.FarmFeedRunner.RANGE_FEED);
        boolean breedableOnly = PersonalConfig.FarmFeedRunner.FEED_BREEDABLE_ONLY.getBooleanValue();

        AABB box = new AABB(
                player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);

        List<Animal> candidates = level.getEntitiesOfClass(Animal.class, box,
                animal -> feedCandidate(animal, player, breedableOnly));

        if (candidates.isEmpty())
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_FEED);

            return;
        }

        Item foodItem = chooseFeedItem(player, candidates);

        if (foodItem == null)
        {
            XtweakLog.once("farmAuto.noFeed", FEATURE_ID, "喂食",
                    "附近有可喂的动物，但手上 / 快捷栏 / 主背包里没有它们爱吃的食物"
                            + "（关着「自动切换快捷栏」时只认两只手已经拿着的；"
                            + "如需从主背包自动换出，请打开「通用」分类的「从背包中取出物品」总开关）");

            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_FEED);

            return;
        }

        int result = acquireForAutoSwitch(player, gameMode, foodItem, LEDGER_OWNER_FEED);

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_FEED);

            return;
        }

        try
        {
            ItemStack feed = player.getOffhandItem().is(foodItem)
                    ? player.getOffhandItem()
                    : player.getMainHandItem();

            List<Class<? extends Animal>> targets = FarmFeedTables.feedTargets(feed);

            if (feed.isEmpty() || targets.isEmpty())
            {
                return;
            }

            budget.capToHeldCount(FarmHotbarSupply.heldCount(player, foodItem));

            for (Class<? extends Animal> type : targets)
            {
                if (feedAnimals(level, player, type, feed, radius, breedableOnly, gameMode, budget) == false)
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    private static Item chooseFeedItem(LocalPlayer player, List<Animal> candidates)
    {
        ItemStack offhand = player.getOffhandItem();

        if (FarmFeedTables.isFeedItem(offhand) && canFeedAny(candidates, offhand))
        {
            return offhand.getItem();
        }

        ItemStack held = player.getMainHandItem();

        if (FarmFeedTables.isFeedItem(held) && canFeedAny(candidates, held))
        {
            return held.getItem();
        }

        if (autoSwitchHotbar() == false)
        {
            return null;
        }

        for (Item item : FarmFeedTables.feedItems())
        {
            if (isInHotbar(player, item) && canFeedAny(candidates, item))
            {
                return item;
            }
        }

        if (searchBackpack())
        {
            for (Item item : FarmFeedTables.feedItems())
            {
                if (isInMainInventory(player, item) && canFeedAny(candidates, item))
                {
                    return item;
                }
            }
        }

        // 食物可能只在潜影盒里；一次扫描同时判断“是不是这些动物爱吃的”
        ItemStack fromShulker = ink.xiuming.xtweak.feature.ShulkerExtraction.findAvailable(
                stack -> FarmFeedTables.isFeedItem(stack) && canFeedAny(candidates, stack));

        if (fromShulker.isEmpty() == false)
        {
            return fromShulker.getItem();
        }

        return null;
    }

    private static boolean canFeedAny(List<Animal> candidates, ItemStack stack)
    {
        for (Animal animal : candidates)
        {
            try
            {
                if (animal.isFood(stack))
                {
                    return true;
                }
            }
            catch (RuntimeException e)
            {
            }
        }

        return false;
    }

    private static boolean canFeedAny(List<Animal> candidates, Item item)
    {
        return item == null || item == Items.AIR ? false : canFeedAny(candidates, new ItemStack(item));
    }

    private static int countInHands(LocalPlayer player, Item item)
    {
        int total = 0;
        ItemStack main = player.getMainHandItem();

        if (main.is(item))
        {
            total += main.getCount();
        }

        ItemStack off = player.getOffhandItem();

        if (off.is(item))
        {
            total += off.getCount();
        }

        return total;
    }


    private static void shearRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        ClientLevel level = player.level() instanceof ClientLevel clientLevel ? clientLevel : null;

        if (level == null)
        {
            return;
        }

        int radius = range(MODE_SHEAR, PersonalConfig.FarmShearRunner.RANGE_SHEAR);
        AABB box = new AABB(
                player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);

        List<Sheep> found = level.getEntitiesOfClass(Sheep.class, box,
                sheep -> sheep.isAlive() && FarmFeedTables.isShearable(sheep)
                        && player.isWithinEntityInteractionRange(sheep, ENTITY_REACH_PADDING));

        if (found.isEmpty())
        {
            FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_SHEAR);

            return;
        }

        found.sort(Comparator.comparingDouble(sheep -> sheep.distanceToSqr(player)));

        boolean needAcquire = shearsHand(player) == null;

        if (needAcquire)
        {
            int result = acquireForAutoSwitch(player, gameMode, Items.SHEARS, LEDGER_OWNER_SHEAR);

            if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
            {
                abortRestOfTick = true;

                return;
            }

            if (result == FarmHotbarSupply.RESULT_MISSING)
            {
                XtweakLog.once("farmAuto.noShears", FEATURE_ID, "剪毛",
                        "快捷栏里没有剪刀，本功能的「自动剪毛」不会做任何事");

                FarmHotbarSupply.releaseNoTarget(player, gameMode, LEDGER_OWNER_SHEAR);

                return;
            }
        }

        try
        {
            InteractionHand hand = shearsHand(player);

            if (hand == null)
            {
                return;
            }

            for (Sheep sheep : found)
            {
                if (budget.take() == false)
                {
                    return;
                }

                gameMode.interact(player, sheep, hand);

                if (budget.isEmpty())
                {
                    return;
                }
            }
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    private static InteractionHand handForAction(LocalPlayer player, net.minecraft.world.item.Item wanted)
    {
        if (player == null)
        {
            return InteractionHand.MAIN_HAND;
        }

        ItemStack offhand = player.getOffhandItem();

        if (wanted != null && offhand.is(wanted))
        {
            return InteractionHand.OFF_HAND;
        }

        if (FarmHotbarSupply.useOffhandMode() == false)
        {
            return InteractionHand.MAIN_HAND;
        }

        if (offhand.isEmpty())
        {
            return InteractionHand.MAIN_HAND;
        }

        if (wanted != null)
        {
            return InteractionHand.MAIN_HAND;
        }

        return InteractionHand.OFF_HAND;
    }

    private static InteractionHand shearsHand(LocalPlayer player)
    {
        if (player == null)
        {
            return null;
        }

        if (FarmHotbarSupply.useOffhandMode() && FarmFeedTables.isShears(player.getOffhandItem()))
        {
            return InteractionHand.OFF_HAND;
        }

        if (FarmFeedTables.isShears(player.getMainHandItem()))
        {
            return InteractionHand.MAIN_HAND;
        }

        if (FarmFeedTables.isShears(player.getOffhandItem()))
        {
            return InteractionHand.OFF_HAND;
        }

        return null;
    }

    private static InteractionHand rodHand(LocalPlayer player)
    {
        if (player == null)
        {
            return null;
        }

        if (FarmFeedTables.isFishingRod(player.getMainHandItem()))
        {
            return InteractionHand.MAIN_HAND;
        }

        if (FarmFeedTables.isFishingRod(player.getOffhandItem()))
        {
            return InteractionHand.OFF_HAND;
        }

        return null;
    }

    private static String itemId(ItemStack stack)
    {
        return stack == null || stack.isEmpty() ? "air" : stack.getItem().toString();
    }

    private static <T extends Animal> boolean feedAnimals(ClientLevel level, LocalPlayer player, Class<T> type,
            ItemStack feed, int radius, boolean breedableOnly, MultiPlayerGameMode gameMode, Budget budget)
    {
        Item food = feed.getItem();

        AABB box = new AABB(
                player.getX() - radius, player.getY() - radius, player.getZ() - radius,
                player.getX() + radius, player.getY() + radius, player.getZ() + radius);

        List<T> found = level.getEntitiesOfClass(type, box,
                animal -> acceptsFeed(animal, player, feed, breedableOnly));

        found.sort(Comparator.comparingDouble(animal -> animal.distanceToSqr(player)));

        for (T animal : found)
        {
            if (player.isCreative() == false && countInHands(player, food) <= 0)
            {
                return false;
            }

            if (budget.take() == false)
            {
                return false;
            }

            int before = countInHands(player, food);
            gameMode.interact(player, animal, handForAction(player, food));

            boolean fed = player.isCreative() || countInHands(player, food) < before;

            if (fed)
            {
                markFed(animal);
            }

            if (budget.isEmpty())
            {
                return false;
            }
        }

        return true;
    }

    private static <T extends Animal> boolean acceptsFeed(T animal, LocalPlayer player, ItemStack feed,
            boolean breedableOnly)
    {
        if (feedCandidate(animal, player, breedableOnly) == false)
        {
            return false;
        }

        try
        {
            return animal.isFood(feed);
        }
        catch (RuntimeException e)
        {
            return false;
        }
    }

    private static boolean feedCandidate(Animal animal, LocalPlayer player, boolean breedableOnly)
    {
        if (animal.isRemoved() || animal.isAlive() == false)
        {
            return false;
        }

        if (FarmFeedTables.canBreed(animal) == false)
        {
            return false;
        }

        if (player.isWithinEntityInteractionRange(animal, ENTITY_REACH_PADDING) == false)
        {
            return false;
        }

        if (feedOnCooldown(animal))
        {
            return false;
        }

        if (breedableOnly && FarmFeedTables.isInLove(animal))
        {
            return false;
        }

        return true;
    }

    private static boolean feedOnCooldown(Entity animal)
    {
        UUID id = animal.getUUID();
        Long until = FEED_COOLDOWN_UNTIL.get(id);

        if (until == null)
        {
            return false;
        }

        if (FarmHotbarSupply.ticks() >= until)
        {
            FEED_COOLDOWN_UNTIL.remove(id);

            return false;
        }

        return true;
    }

    private static void markFed(Entity animal)
    {
        int seconds = Mth.clamp(PersonalConfig.FarmFeedRunner.FEED_COOLDOWN.getIntegerValue(), 1, 60);

        if (FEED_COOLDOWN_UNTIL.size() > 64)
        {
            long now = FarmHotbarSupply.ticks();
            FEED_COOLDOWN_UNTIL.entrySet().removeIf(entry -> now >= entry.getValue());
        }

        FEED_COOLDOWN_UNTIL.put(animal.getUUID(), FarmHotbarSupply.ticks() + seconds * 20L);
    }


    private static void fishingRound(LocalPlayer player, MultiPlayerGameMode gameMode, Budget budget)
    {
        if (fishingEnvAllowed(player) == false)
        {
            resetFishingState();

            return;
        }

        long now = FarmHotbarSupply.ticks();

        if (turnActive && now >= turnUntil)
        {
            cancelTurn();
        }

        if (rodHand(player) == null)
        {
            int fetched = autoSwitchHotbar()
                    ? acquireForAutoSwitch(player, gameMode, stack -> FarmFeedTables.isFishingRod(stack))
                    : FarmHotbarSupply.RESULT_MISSING;

            if (fetched == FarmHotbarSupply.RESULT_PENDING_SWAP)
            {
                abortRestOfTick = true;

                return;
            }

            if (rodHand(player) == null)
            {
                XtweakLog.once("autoharvest.noRod", FEATURE_ID, "钓鱼",
                        "主手（{}）与副手（{}）都不是鱼竿，快捷栏里也没有换得出来的鱼竿 —— "
                                + "本刻不抛竿（不会再出现「空手一直抛」）；"
                                + "想让它自动换手，请打开「自动切换快捷栏」",
                        itemId(player.getMainHandItem()), itemId(player.getOffhandItem()));
                warnedNoRod = true;
                resetFishingState();

                return;
            }
        }

        boolean durableOnly = PersonalConfig.FarmFishingRunner.KEEP_ROD_ALIVE.getBooleanValue()
                || PersonalConfig.FarmFishingRunner.MULTI_ROD.getBooleanValue();

        int result = acquireForAutoSwitch(player, gameMode,
                stack -> FarmFeedTables.isFishingRod(stack)
                        && (durableOnly == false || stack.getMaxDamage() - stack.getDamageValue() > 1));

        if (result == FarmHotbarSupply.RESULT_PENDING_SWAP)
        {
            abortRestOfTick = true;

            return;
        }

        if (result == FarmHotbarSupply.RESULT_MISSING)
        {
            if (warnedNoRod == false)
            {
                warnedNoRod = true;
                XtweakLog.debug(FEATURE_ID, "钓鱼",
                        "快捷栏里没有（还能用的）鱼竿，本功能的「自动钓鱼」不会做任何事");
            }

            resetFishingState();

            return;
        }

        if (warnedNoRod)
        {
            warnedNoRod = false;
            XtweakLog.once("autoharvest.rodBack", FEATURE_ID, "钓鱼",
                    "手上又有鱼竿了（主手 {} / 副手 {}），自动钓鱼恢复抛竿",
                    itemId(player.getMainHandItem()), itemId(player.getOffhandItem()));
        }

        try
        {
            if (reelInLeft > 0)
            {
                if (now >= reelInNextAt && budget.take())
                {
                    useRod(player, gameMode);
                    reelInLeft--;
                    reelInNextAt = now;

                    if (reelInLeft <= 0)
                    {
                        afterReel(now);
                    }
                }

                return;
            }

            FishingHook hook = player.fishing;

            if (fishBitesAt != 0L)
            {
                if (now >= fishBitesAt + fishingReelInDelay())
                {
                    beginReel(player, gameMode, hook, budget, now);
                }

                return;
            }

            if (hook == null || hook.isRemoved())
            {
                if (now >= fishRecastAt && budget.take())
                {
                    useRod(player, gameMode);
                    fishRecastAt = now + FISHING_MIN_GAP_TICKS;
                }

                clearBobberState();

                return;
            }

            if (PersonalConfig.FarmFishingRunner.PERSISTENT_MODE.getBooleanValue() && now >= persistentCheckAt)
            {
                persistentCheckAt = now + PERSISTENT_CHECK_INTERVAL_TICKS;

                if (isFishingFluid(player, hook.blockPosition()) == false)
                {
                    useRod(player, gameMode);
                    fishRecastAt = now + FISHING_MIN_GAP_TICKS;
                    clearBobberState();

                    return;
                }
            }

            if (PersonalConfig.FarmFishingRunner.OPEN_WATER_ONLY.getBooleanValue()
                    && isOpenWater(player, hook) == false)
            {
                if (warnedOpenWater == false)
                {
                    warnedOpenWater = true;
                    XtweakLog.debug(FEATURE_ID, "钓鱼",
                            "「只在开阔水域」已打开，但浮标附近不是开阔水域 —— 已收竿并把下一次抛竿推迟 {} 刻。"
                                    + "岸边 / 有睡莲 / 有水草的位置都可能被判成不开放",
                            OPEN_WATER_RETRY_TICKS);
                }

                useRod(player, gameMode);
                fishRecastAt = now + OPEN_WATER_RETRY_TICKS;
                clearBobberState();

                return;
            }

            boolean entityMode = fishingDetectionMode() == ConfigEnums.FarmFishingDetection.ENTITY;

            if (entityMode)
            {
                boolean biting = bitingAccessorAvailable() && isFishBitingByEntity(hook);

                if (biting)
                {
                    fishBitesAt = now;
                    lastBiteAt = now;

                    if (fishingReelInDelay() <= 0)
                    {
                        beginReel(player, gameMode, hook, budget, now);
                    }

                    return;
                }

                if (bitingAccessorAvailable())
                {
                    return;
                }
            }

            if (bobberSpawnTime == 0L)
            {
                bobberSpawnTime = now;
                prevHookY = hook.getY();
            }

            if (now >= bobberSpawnTime + fishingStableDelay())
            {
                if (Double.isNaN(baselineY))
                {
                    baselineY = hook.getY();
                }

                if (isFishBitingByMotion(hook, baselineY))
                {
                    fishBitesAt = now;
                    lastBiteAt = now;

                    if (fishingReelInDelay() <= 0)
                    {
                        beginReel(player, gameMode, hook, budget, now);
                    }
                }
            }
            else if (Double.isNaN(baselineY) || hook.getY() < baselineY)
            {
                if (Double.isNaN(prevHookY) || hook.getY() < prevHookY)
                {
                    baselineY = hook.getY();
                }
            }

            prevHookY = hook.getY();
        }
        finally
        {
            FarmHotbarSupply.release(player, gameMode);
        }
    }

    private static void useRod(LocalPlayer player, MultiPlayerGameMode gameMode)
    {
        InteractionHand hand = rodHand(player);

        if (hand == null)
        {
            return;
        }

        if (PersonalConfig.FarmFishingRunner.ARM_SWING.getBooleanValue())
        {
            player.swing(hand, true);
        }

        gameMode.useItem(player, hand);
    }

    private static void beginReel(LocalPlayer player, MultiPlayerGameMode gameMode, FishingHook hook,
            Budget budget, long now)
    {
        int count = Mth.clamp(PersonalConfig.FarmFishingRunner.REEL_IN_COUNT.getIntegerValue(), 1, 5);
        int done = 0;

        while (done < count && budget.take())
        {
            useRod(player, gameMode);
            done++;
        }

        if (done <= 0)
        {
            return;
        }

        if (hook != null && PersonalConfig.FarmFishingRunner.OPEN_WATER_DETECT.getBooleanValue())
        {
            notifyOpenWater(player, hook);
        }

        armTurn(player, hook, now);

        fishBitesAt = 0L;
        reelInLeft = count - done;
        reelInNextAt = now;
        fishCaught++;
        notifyFishing(player, "自动钓鱼：已钓到 " + fishCaught + " 条（连续收竿还剩 " + reelInLeft + " 次）");

        if (reelInLeft <= 0)
        {
            afterReel(now);
        }
    }

    private static void afterReel(long now)
    {
        fishRecastAt = now + Math.max(FISHING_MIN_GAP_TICKS, recastDelayTicks());
    }

    private static void clearBobberState()
    {
        bobberSpawnTime = 0L;
        prevHookY = Double.NaN;
        baselineY = Double.NaN;
    }

    private static int fishingReelInDelay()
    {
        return Mth.clamp(PersonalConfig.FarmFishingRunner.REEL_IN_DELAY.getIntegerValue(), 0, 100);
    }

    private static int fishingStableDelay()
    {
        return Mth.clamp(PersonalConfig.FarmFishingRunner.STABLE_DELAY.getIntegerValue(), 0, 100);
    }

    private static int recastDelayTicks()
    {
        int base = Mth.clamp(PersonalConfig.FarmFishingRunner.CAST_DELAY.getIntegerValue(), 0, 100);
        int percent = Mth.clamp(PersonalConfig.FarmFishingRunner.RECAST_RANDOM_PERCENT.getIntegerValue(), 0, 100);

        if (percent <= 0 || base <= 0)
        {
            return base;
        }

        double ratio = percent * 0.01D;
        double offset = (Math.random() * 2.0D - 1.0D) * ratio;

        return Math.max(0, (int) Math.round(base * (1.0D + offset)));
    }


    private static boolean fishingEnvAllowed(LocalPlayer player)
    {
        Level level = player.level();

        ConfigEnums.FarmFishingDimension dimension =
                (ConfigEnums.FarmFishingDimension) PersonalConfig.FarmFishingRunner.DIMENSION.getOptionListValue();

        boolean dimensionOk;

        if (dimension == ConfigEnums.FarmFishingDimension.OVERWORLD)
        {
            dimensionOk = level.dimension().equals(Level.OVERWORLD);
        }
        else if (dimension == ConfigEnums.FarmFishingDimension.NETHER)
        {
            dimensionOk = level.dimension().equals(Level.NETHER);
        }
        else if (dimension == ConfigEnums.FarmFishingDimension.END)
        {
            dimensionOk = level.dimension().equals(Level.END);
        }
        else
        {
            dimensionOk = true;
        }

        ConfigEnums.FarmFishingWeather weather =
                (ConfigEnums.FarmFishingWeather) PersonalConfig.FarmFishingRunner.WEATHER.getOptionListValue();

        boolean weatherOk;

        if (weather == ConfigEnums.FarmFishingWeather.THUNDER)
        {
            weatherOk = level.isThundering();
        }
        else if (weather == ConfigEnums.FarmFishingWeather.RAIN)
        {
            weatherOk = level.isRaining();
        }
        else
        {
            weatherOk = true;
        }

        boolean ok = dimensionOk && weatherOk;

        if (ok == false && warnedFishingFilter == false)
        {
            warnedFishingFilter = true;
            XtweakLog.debug(FEATURE_ID, "钓鱼",
                    "「只在特定天气 / 维度钓鱼」的条件当前不满足（维度 {}，下雨 {}，雷雨 {}），自动钓鱼已停止抛竿",
                    level.dimension().identifier(), level.isRaining(), level.isThundering());
        }

        return ok;
    }


    private static final String DEFAULT_FISHING_FLUID = "minecraft:water";

    private static boolean isFishingFluid(LocalPlayer player, BlockPos pos)
    {
        FluidState state = player.level().getFluidState(pos);
        Fluid fluid = state.getType();
        Fluid source = fluid instanceof FlowingFluid ? ((FlowingFluid) fluid).getSource() : fluid;

        String want = PersonalConfig.FarmFishingRunner.FLUID.getStringValue();

        if (want == null || want.equals(DEFAULT_FISHING_FLUID))
        {
            return source == Fluids.WATER;
        }

        Identifier id = Identifier.tryParse(want);

        if (id == null)
        {
            if (warnedFishingFluid == false)
            {
                warnedFishingFluid = true;
                XtweakLog.debug(FEATURE_ID, "钓鱼",
                        "「钓鱼流体」填的不是合法 ID（{}），已退回 {}", want, DEFAULT_FISHING_FLUID);
            }

            return source == Fluids.WATER;
        }

        return BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.WATER) == source;
    }

    private static boolean isOpenWater(LocalPlayer player, FishingHook hook)
    {
        BlockPos center = hook.blockPosition();
        int r = range(MODE_FISHING, PersonalConfig.FarmFishingRunner.RANGE_FISHING);

        for (int dy = -2; dy <= 2; ++dy)
        {
            if (isOpenWaterLayer(player, center, r, dy) == false)
            {
                return false;
            }
        }

        return true;
    }

    private static boolean isOpenWaterLayer(LocalPlayer player, BlockPos center, int r, int dy)
    {
        return openWaterLayerAll(player, center, r, dy, true)
                || openWaterLayerAll(player, center, r, dy, false);
    }

    private static boolean openWaterLayerAll(LocalPlayer player, BlockPos center, int r, int dy, boolean fluid)
    {
        for (int dx = -r; dx <= r; ++dx)
        {
            for (int dz = -r; dz <= r; ++dz)
            {
                BlockPos pos = center.offset(dx, dy, dz);

                if (fluid)
                {
                    if (isFishingFluid(player, pos) == false)
                    {
                        return false;
                    }
                }
                else
                {
                    BlockState state = player.level().getBlockState(pos);

                    if (state.isAir() == false && state.getBlock() != Blocks.LILY_PAD)
                    {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    private static void notifyOpenWater(LocalPlayer player, FishingHook hook)
    {
        boolean open = isOpenWater(player, hook);

        if (lastOpenWater != null && lastOpenWater.booleanValue() == open)
        {
            return;
        }

        lastOpenWater = Boolean.valueOf(open);
        notifyFishing(player, open
                ? "自动钓鱼：当前是开阔水域（能钓到宝藏战利品）"
                : "自动钓鱼：当前不是开阔水域（钓得到鱼，但钓不到宝藏战利品）");
    }

    private static void notifyFishing(LocalPlayer player, String text)
    {
        ConfigEnums.FarmFishingNotify mode =
                (ConfigEnums.FarmFishingNotify) PersonalConfig.FarmFishingRunner.NOTIFY.getOptionListValue();

        if (mode == null || mode == ConfigEnums.FarmFishingNotify.OFF)
        {
            return;
        }

        boolean actionBar = mode == ConfigEnums.FarmFishingNotify.ACTIONBAR;

        player.displayClientMessage(Component.literal(text), actionBar);
    }

    private static void armTurn(LocalPlayer player, FishingHook hook, long now)
    {
        if (hook == null
                || turnActive
                || PersonalConfig.FarmFishingRunner.AUTO_TURN_VIEW.getBooleanValue() == false)
        {
            return;
        }

        float maxAngle = (float) Mth.clamp(
                PersonalConfig.FarmFishingRunner.TURN_ANGLE.getIntegerValue(), 0, 180);
        int duration = Mth.clamp(PersonalConfig.FarmFishingRunner.TURN_DURATION.getIntegerValue(), 0, 200);

        savedYaw = player.getYRot();
        savedPitch = player.getXRot();

        double dx = hook.getX() - player.getX();
        double dy = hook.getY() - player.getEyeY();
        double dz = hook.getZ() - player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(Mth.atan2(dy, horizontal) * (180.0D / Math.PI)));

        player.setYRot(savedYaw + Mth.clamp(Mth.wrapDegrees(targetYaw - savedYaw), -maxAngle, maxAngle));
        player.setXRot(Mth.clamp(savedPitch + Mth.wrapDegrees(targetPitch - savedPitch), -90.0F, 90.0F));

        turnActive = true;
        turnUntil = duration <= 0 ? Long.MAX_VALUE : now + duration;
    }

    private static ConfigEnums.FarmFishingDetection fishingDetectionMode()
    {
        Object value = PersonalConfig.FarmFishingRunner.DETECTION_MODE.getOptionListValue();

        return value instanceof ConfigEnums.FarmFishingDetection
                ? (ConfigEnums.FarmFishingDetection) value
                : ConfigEnums.FarmFishingDetection.ENTITY;
    }

    private static boolean bitingAccessorAvailable()
    {
        try
        {
            return FishingHookAccessor.class.isAssignableFrom(FishingHook.class);
        }
        catch (LinkageError e)
        {
            return false;
        }
    }

    private static boolean isFishBitingByEntity(FishingHook hook)
    {
        if (hook == null || hook.isRemoved())
        {
            return false;
        }

        try
        {
            return ((FishingHookAccessor) hook).xtweak$isBiting();
        }
        catch (ClassCastException | LinkageError e)
        {
            warnBitingAccessorOnce(hook, e);

            return false;
        }
    }

    private static void warnBitingAccessorOnce(FishingHook hook, Throwable cause)
    {
        if (warnedBitingAccessor)
        {
            return;
        }

        warnedBitingAccessor = true;

        XtweakLog.once(ONCE_KEY_BITING_ACCESSOR, FEATURE_ID, "钓鱼",
                "咬钩判定方式选了「实体检测」，但浮标的同步咬钩状态读不到（{}），本次会话起自动按"
                        + "「位置下沉检测」处理；如果想彻底避免这条降级路径，可以把这一项切回「位置下沉检测」。"
                        + "原因归因：{}",
                hook == null ? "浮标为空" : hook.getClass().getName(),
                XtweakLog.blameOf(cause));
    }

    private static boolean isFishBitingByMotion(FishingHook hook, double baselineY)
    {
        if (hook == null || hook.isRemoved() || Double.isNaN(baselineY))
        {
            return false;
        }

        double horizontal = Mth.clamp(
                PersonalConfig.FarmFishingRunner.HORIZONTAL_THRESHOLD.getDoubleValue(), 0.0D, 1.0D);
        double depth = Mth.clamp(
                PersonalConfig.FarmFishingRunner.DEPTH_THRESHOLD.getDoubleValue(), 0.0D, 1.0D);

        double dx = hook.getX() - hook.xOld;
        double dz = hook.getZ() - hook.zOld;
        boolean horizontalStill = Math.abs(dx) < horizontal && Math.abs(dz) < horizontal;

        return horizontalStill && (baselineY - hook.getY()) > depth;
    }


    private static void clampRanges()
    {
        clampOne(PersonalConfig.FarmCropRunner.RANGE_FARMER);
        clampOne(PersonalConfig.FarmWeedRunner.RANGE_WEED);
        clampOne(PersonalConfig.FarmFeedRunner.RANGE_FEED);
        clampOne(PersonalConfig.FarmShearRunner.RANGE_SHEAR);
        clampOne(PersonalConfig.FarmFishingRunner.RANGE_FISHING);
    }

    private static void clampOne(fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        if (config.getIntegerValue() > RANGE_MAX)
        {
            config.setIntegerValue(RANGE_MAX);
        }
        else if (config.getIntegerValue() < 0)
        {
            config.setIntegerValue(0);
        }
    }

    private static int range(int mode, fi.dy.masa.malilib.config.options.ConfigInteger config)
    {
        return Mth.clamp(config.getIntegerValue(), 0, RANGE_MAX);
    }

    public static int currentRangeCap()
    {
        return RANGE_MAX;
    }


    private static final Direction[] HORIZONTAL_DIRECTIONS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private static List<BlockPos> scan(LocalPlayer player, int radius)
    {
        int centerX = Mth.floor(player.getX());
        int centerY = Mth.floor(player.getY());
        int centerZ = Mth.floor(player.getZ());
        int shell = Math.max(0, radius);

        List<ScanHit> hits = SCAN_HITS;
        hits.clear();

        double radiusSqr = (double) radius * (double) radius;
        Vec3 playerPos = player.position();

        for (int dy = -shell; dy <= shell; ++dy)
        {
            for (int dz = -shell; dz <= shell; ++dz)
            {
                for (int dx = -shell; dx <= shell; ++dx)
                {
                    BlockPos pos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);
                    double distSqr;

                    if (radius <= 0)
                    {
                        if (pos.equals(BlockPos.containing(playerPos)) == false)
                        {
                            continue;
                        }

                        distSqr = 0.0D;
                    }
                    else
                    {
                        distSqr = playerPos.distanceToSqr(
                                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

                        if (distSqr >= radiusSqr)
                        {
                            continue;
                        }
                    }

                    hits.add(new ScanHit(pos, distSqr));
                }
            }
        }

        hits.sort(SCAN_ORDER);

        List<BlockPos> out = SCAN_BUFFER;
        out.clear();

        for (ScanHit hit : hits)
        {
            out.add(hit.pos());
        }

        return out;
    }

    private static final List<ScanHit> SCAN_HITS = new ArrayList<>();

    private static final List<BlockPos> SCAN_BUFFER = new ArrayList<>();

    private static final Comparator<ScanHit> SCAN_ORDER =
            Comparator.comparingDouble(ScanHit::distSqr);

    private record ScanHit(BlockPos pos, double distSqr)
    {
    }

    private static boolean isWithinSphere(LocalPlayer player, BlockPos pos, int radius)
    {
        if (radius <= 0)
        {
            return pos.equals(BlockPos.containing(player.position()));
        }

        Vec3 center = pos.getCenter();

        return player.position().distanceToSqr(center) < (double) radius * (double) radius;
    }


    private static boolean autoSwitchHotbar()
    {
        switch (currentMode)
        {
            case MODE_FARMER:
                return PersonalConfig.FarmCropRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_FEED:
                return PersonalConfig.FarmFeedRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_SHEAR:
                return PersonalConfig.FarmShearRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_FISHING:
                return PersonalConfig.FarmFishingRunner.AUTO_SWITCH_HOTBAR.getBooleanValue();
            case MODE_WEED:
            default:
                return true;
        }
    }

    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode, Item item)
    {
        if (autoSwitchHotbar() == false)
        {
            return player.getInventory().getSelectedItem().is(item) || player.getOffhandItem().is(item)
                    ? FarmHotbarSupply.RESULT_HELD
                    : FarmHotbarSupply.RESULT_MISSING;
        }

        return FarmHotbarSupply.acquire(player, gameMode, item);
    }

    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode,
            Item item, int ledgerOwner)
    {
        FarmHotbarSupply.setAcquireOwner(ledgerOwner);

        try
        {
            return acquireForAutoSwitch(player, gameMode, item);
        }
        finally
        {
            FarmHotbarSupply.setAcquireOwner(LEDGER_OWNER_NONE);
        }
    }

    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode,
            java.util.function.Predicate<ItemStack> matcher)
    {
        if (autoSwitchHotbar() == false)
        {
            return matcher.test(player.getInventory().getSelectedItem()) || matcher.test(player.getOffhandItem())
                    ? FarmHotbarSupply.RESULT_HELD
                    : FarmHotbarSupply.RESULT_MISSING;
        }

        return FarmHotbarSupply.acquireHotbar(player, gameMode, matcher);
    }

    private static int acquireForAutoSwitch(LocalPlayer player, MultiPlayerGameMode gameMode, List<Item> items)
    {
        if (autoSwitchHotbar() == false)
        {
            ItemStack selected = player.getInventory().getSelectedItem();
            ItemStack offhand = player.getOffhandItem();

            for (Item item : items)
            {
                if (item != null && item != Items.AIR && (selected.is(item) || offhand.is(item)))
                {
                    return FarmHotbarSupply.RESULT_HELD;
                }
            }

            return FarmHotbarSupply.RESULT_MISSING;
        }

        return FarmHotbarSupply.acquireAnyHotbar(player, gameMode, items);
    }

    private static boolean isWithinBlockReach(LocalPlayer player, BlockPos pos)
    {
        try
        {
            return player.isWithinBlockInteractionRange(pos, BLOCK_REACH_PADDING);
        }
        catch (RuntimeException e)
        {
            return false;
        }
    }

    private static final class Budget
    {
        private int left;

        private Budget(int count)
        {
            this.left = Math.max(1, Math.min(count, ACTIONS_PER_TICK_MAX));
        }

        private void capToHeldCount(int held)
        {
            if (held > 0 && this.left > held)
            {
                this.left = held;
            }
        }

        private boolean take()
        {
            if (this.left <= 0)
            {
                return false;
            }

            this.left--;

            return true;
        }

        private boolean isEmpty()
        {
            return this.left <= 0;
        }
    }
}
