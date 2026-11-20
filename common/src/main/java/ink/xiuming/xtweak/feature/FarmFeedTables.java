package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.KelpPlantBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class FarmFeedTables
{

    private static final Map<Item, Block> SEED_BLOCKS = buildSeedBlocks();

    private static final Map<Block, Item> BLOCK_SEEDS = buildBlockSeeds();


    private static final Map<Item, List<Class<? extends Animal>>> FEED_MAP = buildFeedMap();


    private static final Set<Block> HARVEST_CROPS = Set.of(
            Blocks.WHEAT,
            Blocks.CARROTS,
            Blocks.POTATOES,
            Blocks.BEETROOTS,
            Blocks.NETHER_WART,
            Blocks.SUGAR_CANE,
            Blocks.SWEET_BERRY_BUSH);

    private static final Set<Block> BONEMEAL_BLOCKS = Set.of(
            Blocks.WHEAT,
            Blocks.CARROTS,
            Blocks.POTATOES,
            Blocks.BEETROOTS,
            Blocks.PUMPKIN_STEM,
            Blocks.MELON_STEM,
            Blocks.SWEET_BERRY_BUSH);


    private static final Set<Block> WEED_BLOCKS = Set.of(
            Blocks.SHORT_GRASS,
            Blocks.FERN,
            Blocks.DEAD_BUSH,
            Blocks.BUSH,
            Blocks.SHORT_DRY_GRASS,
            Blocks.TALL_DRY_GRASS,
            Blocks.TALL_GRASS,
            Blocks.LARGE_FERN,
            Blocks.BROWN_MUSHROOM,
            Blocks.RED_MUSHROOM,
            Blocks.DANDELION,
            Blocks.POPPY,
            Blocks.BLUE_ORCHID,
            Blocks.ALLIUM,
            Blocks.AZURE_BLUET,
            Blocks.RED_TULIP,
            Blocks.ORANGE_TULIP,
            Blocks.WHITE_TULIP,
            Blocks.PINK_TULIP,
            Blocks.OXEYE_DAISY,
            Blocks.CORNFLOWER,
            Blocks.WITHER_ROSE,
            Blocks.LILY_OF_THE_VALLEY,
            Blocks.SUNFLOWER,
            Blocks.LILAC,
            Blocks.ROSE_BUSH,
            Blocks.PEONY,
            Blocks.PITCHER_PLANT,
            Blocks.WILDFLOWERS,
            Blocks.PINK_PETALS);

    private static final Set<Block> FLOWER_BLOCKS = Set.of(
            Blocks.DANDELION,
            Blocks.POPPY,
            Blocks.BLUE_ORCHID,
            Blocks.ALLIUM,
            Blocks.AZURE_BLUET,
            Blocks.RED_TULIP,
            Blocks.ORANGE_TULIP,
            Blocks.WHITE_TULIP,
            Blocks.PINK_TULIP,
            Blocks.OXEYE_DAISY,
            Blocks.CORNFLOWER,
            Blocks.LILY_OF_THE_VALLEY,
            Blocks.WITHER_ROSE,
            Blocks.SUNFLOWER,
            Blocks.LILAC,
            Blocks.ROSE_BUSH,
            Blocks.PEONY,
            Blocks.TORCHFLOWER,
            Blocks.PITCHER_PLANT,
            Blocks.PINK_PETALS,
            Blocks.WILDFLOWERS,
            Blocks.OPEN_EYEBLOSSOM,
            Blocks.CLOSED_EYEBLOSSOM,
            Blocks.CACTUS_FLOWER);

    private FarmFeedTables()
    {
    }


    private static Map<Item, Block> buildSeedBlocks()
    {
        Map<Item, Block> map = new LinkedHashMap<>();

        map.put(Items.SWEET_BERRIES, Blocks.SWEET_BERRY_BUSH);
        map.put(Items.WHEAT_SEEDS, Blocks.WHEAT);
        map.put(Items.POTATO, Blocks.POTATOES);
        map.put(Items.CARROT, Blocks.CARROTS);
        map.put(Items.BEETROOT_SEEDS, Blocks.BEETROOTS);
        map.put(Items.NETHER_WART, Blocks.NETHER_WART);
        map.put(Items.MELON_SEEDS, Blocks.MELON_STEM);
        map.put(Items.PUMPKIN_SEEDS, Blocks.PUMPKIN_STEM);
        map.put(Items.SUGAR_CANE, Blocks.SUGAR_CANE);
        map.put(Items.BAMBOO, Blocks.BAMBOO);


        return java.util.Collections.unmodifiableMap(map);
    }

    private static Map<Block, Item> buildBlockSeeds()
    {
        Map<Block, Item> map = new LinkedHashMap<>();

        map.put(Blocks.WHEAT, Items.WHEAT_SEEDS);
        map.put(Blocks.CARROTS, Items.CARROT);
        map.put(Blocks.POTATOES, Items.POTATO);
        map.put(Blocks.BEETROOTS, Items.BEETROOT_SEEDS);
        map.put(Blocks.NETHER_WART, Items.NETHER_WART);
        map.put(Blocks.SUGAR_CANE, Items.SUGAR_CANE);
        map.put(Blocks.SWEET_BERRY_BUSH, Items.SWEET_BERRIES);

        return java.util.Collections.unmodifiableMap(map);
    }

    private static Map<Item, List<Class<? extends Animal>>> buildFeedMap()
    {
        Map<Item, List<Class<? extends Animal>>> map = new LinkedHashMap<>();

        put(map, Items.WHEAT, Cow.class, Sheep.class, MushroomCow.class, Goat.class,
                Horse.class, Llama.class, TraderLlama.class);
        put(map, Items.CARROT, Pig.class, Rabbit.class, Horse.class);
        put(map, Items.POTATO, Pig.class);
        put(map, Items.BEETROOT, Pig.class);
        put(map, Items.WHEAT_SEEDS, Chicken.class, Parrot.class);
        put(map, Items.PUMPKIN_SEEDS, Chicken.class, Parrot.class);
        put(map, Items.MELON_SEEDS, Chicken.class, Parrot.class);
        put(map, Items.BEETROOT_SEEDS, Chicken.class, Parrot.class);
        put(map, Items.GOLDEN_CARROT, Horse.class, Rabbit.class);
        put(map, Items.GOLDEN_APPLE, Horse.class);
        put(map, Items.ENCHANTED_GOLDEN_APPLE, Horse.class);
        put(map, Items.HAY_BLOCK, Horse.class, Donkey.class, Llama.class, TraderLlama.class);
        put(map, Items.SUGAR, Horse.class);
        put(map, Items.APPLE, Horse.class);
        put(map, Items.CACTUS, Camel.class);
        put(map, Items.TORCHFLOWER_SEEDS, Sniffer.class, Parrot.class);
        put(map, Items.SPIDER_EYE, Armadillo.class);
        put(map, Items.SLIME_BALL, Frog.class);
        put(map, Items.SEAGRASS, Turtle.class);
        put(map, Items.COD, Cat.class, Ocelot.class, Wolf.class);
        put(map, Items.SALMON, Cat.class, Ocelot.class, Wolf.class);
        put(map, Items.COOKED_COD, Wolf.class);
        put(map, Items.COOKED_SALMON, Wolf.class);
        put(map, Items.TROPICAL_FISH, Wolf.class);
        put(map, Items.PUFFERFISH, Wolf.class);
        put(map, Items.RABBIT_STEW, Wolf.class);
        put(map, Items.BEEF, Wolf.class);
        put(map, Items.COOKED_BEEF, Wolf.class);
        put(map, Items.CHICKEN, Wolf.class);
        put(map, Items.COOKED_CHICKEN, Wolf.class);
        put(map, Items.PORKCHOP, Wolf.class);
        put(map, Items.COOKED_PORKCHOP, Wolf.class);
        put(map, Items.MUTTON, Wolf.class);
        put(map, Items.COOKED_MUTTON, Wolf.class);
        put(map, Items.RABBIT, Wolf.class);
        put(map, Items.COOKED_RABBIT, Wolf.class);
        put(map, Items.ROTTEN_FLESH, Wolf.class);
        put(map, Items.DANDELION, Rabbit.class);
        put(map, Items.BAMBOO, Panda.class);
        put(map, Items.SWEET_BERRIES, Fox.class);
        put(map, Items.GLOW_BERRIES, Fox.class);
        put(map, Items.TROPICAL_FISH_BUCKET, Axolotl.class);
        put(map, Items.PITCHER_POD, Sniffer.class, Parrot.class);
        put(map, Items.CRIMSON_FUNGUS, Hoglin.class);
        put(map, Items.WARPED_FUNGUS, Strider.class);

        for (Item flower : flowerItems())
        {
            put(map, flower, Bee.class);
        }

        Map<Item, List<Class<? extends Animal>>> frozen = new LinkedHashMap<>();

        for (Map.Entry<Item, List<Class<? extends Animal>>> entry : map.entrySet())
        {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        return java.util.Collections.unmodifiableMap(frozen);
    }

    private static List<Item> flowerItems()
    {
        List<Item> flowers = new ArrayList<>();

        try
        {
            for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.FLOWERS))
            {
                Item item = holder.value();

                if (item != Items.AIR)
                {
                    flowers.add(item);
                }
            }
        }
        catch (RuntimeException e)
        {
            return List.of();
        }

        return flowers;
    }

    @SafeVarargs
    private static void put(Map<Item, List<Class<? extends Animal>>> map, Item item,
            Class<? extends Animal>... types)
    {
        List<Class<? extends Animal>> list = map.computeIfAbsent(item, key -> new ArrayList<>());

        for (Class<? extends Animal> type : types)
        {
            if (list.contains(type) == false)
            {
                list.add(type);
            }
        }
    }


    public static boolean isSeed(ItemStack stack)
    {
        return stack.isEmpty() == false && SEED_BLOCKS.containsKey(stack.getItem());
    }

    public static Block seedBlock(ItemStack stack)
    {
        return stack.isEmpty() ? null : SEED_BLOCKS.get(stack.getItem());
    }

    public static Item seedForCrop(Block cropBlock)
    {
        return cropBlock == null ? null : BLOCK_SEEDS.get(cropBlock);
    }

    public static List<Item> seedItems()
    {
        return List.copyOf(SEED_BLOCKS.keySet());
    }

    public static boolean isFeedItem(ItemStack stack)
    {
        return stack.isEmpty() == false && FEED_MAP.containsKey(stack.getItem());
    }

    public static List<Class<? extends Animal>> feedTargets(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return List.of();
        }

        return FEED_MAP.getOrDefault(stack.getItem(), List.of());
    }

    public static List<Item> feedItems()
    {
        return FEED_ITEMS;
    }

    private static final List<Item> FEED_ITEMS = List.copyOf(FEED_MAP.keySet());

    public static boolean canBreed(Animal animal)
    {
        return animal.isBaby() == false;
    }

    public static boolean isInLove(Animal animal)
    {
        return animal.isInLove();
    }

    public static boolean isShearable(Sheep sheep)
    {
        return sheep.readyForShearing();
    }

    public static boolean isBoneMeal(ItemStack stack)
    {
        return stack.isEmpty() == false && stack.getItem() == Items.BONE_MEAL;
    }

    public static boolean isFishingRod(ItemStack stack)
    {
        return stack.isEmpty() == false && stack.getItem() == Items.FISHING_ROD;
    }

    public static boolean isShears(ItemStack stack)
    {
        return stack.isEmpty() == false && stack.getItem() == Items.SHEARS;
    }

    public static boolean isCocoa(ItemStack stack)
    {
        return stack.isEmpty() == false && stack.getItem() == Items.COCOA_BEANS;
    }

    public static boolean isWeed(BlockState state)
    {
        return WEED_BLOCKS.contains(state.getBlock());
    }

    public static boolean isFlower(BlockState state)
    {
        return FLOWER_BLOCKS.contains(state.getBlock());
    }


    public static boolean isMature(Level level, BlockPos pos, BlockState state)
    {
        Block block = state.getBlock();

        if (HARVEST_CROPS.contains(block) == false)
        {
            return false;
        }

        if (block instanceof NetherWartBlock)
        {
            return state.getValue(NetherWartBlock.AGE) >= 3;
        }

        if (block instanceof SweetBerryBushBlock)
        {
            return state.getValue(SweetBerryBushBlock.AGE) >= 3;
        }

        if (block instanceof CropBlock crop)
        {
            return crop.isMaxAge(state);
        }

        if (block instanceof SugarCaneBlock)
        {
            return level.getBlockState(pos.above()).getBlock() == Blocks.SUGAR_CANE;
        }

        return false;
    }

    public static BlockPos harvestTarget(Level level, BlockPos pos, BlockState state)
    {
        if (state.getBlock() instanceof SugarCaneBlock)
        {
            BlockPos above = pos.above();

            return level.getBlockState(above).getBlock() == Blocks.SUGAR_CANE ? above : null;
        }

        return pos;
    }

    private static boolean sameColumn(Block reference, Block other)
    {
        if (reference instanceof KelpBlock || reference instanceof KelpPlantBlock)
        {
            return other instanceof KelpBlock || other instanceof KelpPlantBlock;
        }

        return reference.getClass() == other.getClass();
    }

    public static boolean isUseHarvest(BlockState state)
    {
        return state.getBlock() instanceof SweetBerryBushBlock;
    }

    public static boolean isRipenable(Level level, BlockPos pos, BlockState state)
    {
        Block block = state.getBlock();

        if (BONEMEAL_BLOCKS.contains(block) == false)
        {
            return false;
        }

        boolean notFullyGrown;

        if (block instanceof SweetBerryBushBlock)
        {
            notFullyGrown = state.getValue(SweetBerryBushBlock.AGE) < 7;
        }
        else if (block instanceof StemBlock)
        {
            notFullyGrown = state.getValue(StemBlock.AGE) < 7;
        }
        else if (block instanceof CropBlock crop)
        {
            notFullyGrown = crop.isMaxAge(state) == false;
        }
        else
        {
            return false;
        }

        if (notFullyGrown == false)
        {
            return false;
        }

        if ((block instanceof BonemealableBlock) == false)
        {
            return false;
        }

        BonemealableBlock bonemeal = (BonemealableBlock) block;

        try
        {
            if (bonemeal.getType() == BonemealableBlock.Type.NEIGHBOR_SPREADER)
            {
                return false;
            }

            return bonemeal.isValidBonemealTarget(level, pos, state);
        }
        catch (RuntimeException e)
        {
            return false;
        }
    }

    public static boolean isBlazePowderTarget(BlockState state)
    {
        return state.getBlock() == Blocks.NETHER_WART
                && state.getValue(NetherWartBlock.AGE) < 3;
    }

    public static boolean canPlantAt(Level level, BlockPos pos, BlockState plantState)
    {
        BlockState current = level.getBlockState(pos);

        if (current.isAir())
        {
            return plantState.canSurvive(level, pos);
        }

        if (plantState.getBlock() instanceof KelpBlock && current.getBlock() == Blocks.WATER)
        {
            return plantState.canSurvive(level, pos);
        }

        return false;
    }
}
