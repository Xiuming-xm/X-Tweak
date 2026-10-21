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

/**
 * 农场自动化的<b>纯数据表与判定规则</b>（需求 #16）。
 *
 * <h2>数据表的来源</h2>
 *
 * <p>2026-10-16 对一份 1.21.11 客户端构建包做 {@code javap} 核对过。
 * 所有清单都是<b>硬编码在 {@code mode/*.java} 的静态字段里</b>（不是数据标签），
 * 所以这里逐条落成 {@code Set.of(...)}，一条不多一条不少；差异只在注释里写明。</p>
 *
 *
 * <h2>为什么数据表放在 {@code feature/} 而不是 {@code mixin/}</h2>
 *
 * <p>本工程 {@code ink.xiuming.xtweak.mixin} 包<b>只能放 mixin</b> —— 普通类放进去会
 * {@code IllegalClassLoadError} → 资源重载失败 → 崩（2026-10-16 实际踩过）。
 * 本类是纯静态数据 + 纯函数，落在 {@code feature/} 包。</p>
 *
 * <p><b>纯客户端</b>：本类只读注册表 / 方块状态，不发任何包、不引用服务端类。</p>
 */
public final class FarmFeedTables
{
    // ==================================================================
    // 一、种子表（物品 → 该物品种出来的方块）
    // ==================================================================

    /** 种子反查表。键是<b>手上要拿的物品</b>，值是要种的方块。 */
    private static final Map<Item, Block> SEED_BLOCKS = buildSeedBlocks();

    /**
     * 「这个方块该用哪种种子补种」的反查表（{@link #SEED_BLOCKS} 的逆向）。
     *
     * <p>用途：收割之后要<b>把同一种作物种回原位</b>，不能拿快捷栏里随便一种种子乱撒
     * （否则收完胡萝卜的地里会冒出小麦）。见 {@code FarmAutomationController.harvestRound}。</p>
     *
     * <p>只收录「收割清单里那几种作物」的反向映射：{@code WHEAT→WHEAT_SEEDS}、
     * {@code CARROTS→CARROT}、{@code POTATOES→POTATO}、{@code BEETROOTS→BEETROOT_SEEDS}、
     * {@code NETHER_WART→NETHER_WART}、{@code SUGAR_CANE→SUGAR_CANE}、
     * {@code SWEET_BERRY_BUSH→SWEET_BERRIES}。</p>
     */
    private static final Map<Block, Item> BLOCK_SEEDS = buildBlockSeeds();

    // ==================================================================
    // 二、喂食表（物品 → 会吃它的动物类）
    // ==================================================================

    /** 可繁殖动物白名单（26 个动物类）。 */
    private static final Map<Item, List<Class<? extends Animal>>> FEED_MAP = buildFeedMap();

    // ==================================================================
    // 三、除草 / 除花
    // ==================================================================

    /**
     * 收割清单的 7 项
     * （{@code Set.of(WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART, SUGAR_CANE, SWEET_BERRY_BUSH)}）。
     *
     * <p><b>刻意不再多收</b>：<b>不</b>收西瓜 / 南瓜（它只在催熟表里）、<b>不</b>收可可、
     * <b>不</b>收仙人掌 / 海带 / 竹子 / 甘蔗以外的柱状作物。
     * 早先的实现多收了可可与仙人掌，现在按用户实际在用的这一份对应。</p>
     */
    private static final Set<Block> HARVEST_CROPS = Set.of(
            Blocks.WHEAT,
            Blocks.CARROTS,
            Blocks.POTATOES,
            Blocks.BEETROOTS,
            Blocks.NETHER_WART,
            Blocks.SUGAR_CANE,
            Blocks.SWEET_BERRY_BUSH);

    /**
     * 可撒骨粉的 7 项。
     *
     * <p>注意它<b>只</b>给这 7 种撒骨粉：甘蔗不在里面（骨粉对甘蔗本来也无效）、
     * 可可 / 瓶子草 / 火把花也不在里面（早先的实现漏列过，现在按这一份）。</p>
     *
     * <p><b>下界疣刻意不在里面</b>：1.21.11 原版的 {@code NetherWartBlock} 没有实现
     * {@code BonemealableBlock}，骨粉对它本来也无效。下界疣改由
     * {@link #isBlazePowderTarget(BlockState)}（烈焰粉通道）单独处理，是否启用由
     * {@code FarmCropRunner.BONEMEAL_NETHER_WART} 决定 —— 所以「骨粉轮次」永远不会选到它。</p>
     */
    private static final Set<Block> BONEMEAL_BLOCKS = Set.of(
            Blocks.WHEAT,
            Blocks.CARROTS,
            Blocks.POTATOES,
            Blocks.BEETROOTS,
            Blocks.PUMPKIN_STEM,
            Blocks.MELON_STEM,
            Blocks.SWEET_BERRY_BUSH);

    // ==================================================================
    // 三、除草 / 除花
    // ==================================================================

    /**
     * 除草清单的 30 项（含把花也放进去这件事）。
     *
     * <p><b>与旧版数据表的差别很大</b>，别按老印象改：</p>
     * <ul>
     *   <li><b>含</b>：草 / 蕨 / 枯叶 / 大蕨 / 长草，蘑菇（红 / 棕），
     *       以及 1.21.x 新增的 {@code BUSH} / {@code SHORT_DRY_GRASS} / {@code TALL_DRY_GRASS}；</li>
     *   <li><b>含花</b>（所以「除花」开关的语义是「<b>跳过</b>花」）：
     *       蒲公英 / 虞美人 / 兰花 / 绒球葱 / 蓝花美耳草 / 四种郁金香 / 雏菊 / 矢车菊 /
     *       铃兰 / 凋灵玫瑰 / 向日葵 / 丁香 / 玫瑰丛 / 牡丹 /
     *       {@code PITCHER_PLANT} / {@code WILDFLOWERS} / {@code PINK_PETALS}；</li>
     * </ul>
     */
    private static final Set<Block> WEED_BLOCKS = Set.of(
            // ---- 3 种草/蕨族（含 1.21.5+ 的枯草丛）----
            Blocks.SHORT_GRASS,
            Blocks.FERN,
            Blocks.DEAD_BUSH,
            Blocks.BUSH,
            Blocks.SHORT_DRY_GRASS,
            Blocks.TALL_DRY_GRASS,
            Blocks.TALL_GRASS,
            Blocks.LARGE_FERN,
            // ---- 蘑菇（老版本遗留，一直带着）----
            Blocks.BROWN_MUSHROOM,
            Blocks.RED_MUSHROOM,
            // ---- 花（要不要除由「除花」开关决定）----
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
            // ---- 1.20+ 的新花 / 花丛 ----
            Blocks.PITCHER_PLANT,
            Blocks.WILDFLOWERS,
            Blocks.PINK_PETALS);

    /**
     * 「花」的判定 —— 判据是
     * {@code block instanceof FlowerBlock || block instanceof FlowerbedBlock || block == PINK_PETALS}。
     *
     * <p>本工程为了名单可核对、并且要和 {@link #WEED_BLOCKS} 里那 17 种花对上，
     * 直接用<b>显式名单</b>而不是 {@code BlockTags.FLOWERS}
     * （那个标签在 1.21.11 里还包含 {@code flowering_azalea} / {@code flowering_azalea_leaves} /
     * {@code mangrove_propagule} 这类「带花但是植物本体」的方块，勾「除花」时把它们一起铲掉会毁掉玩家的景观）。
     * 名单 = {@link #WEED_BLOCKS} 里那 17 种花 + 花瓣/花丛，再补 1.21.5 的眼眸花与仙人掌花
     * （属于本工程的小幅补齐，只影响「除花」这一个开关的覆盖面）。</p>
     */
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

    // ==================================================================
    // 构造
    // ==================================================================

    private static Map<Item, Block> buildSeedBlocks()
    {
        Map<Item, Block> map = new LinkedHashMap<>();

        // 与 PlantMode.REFILLABLE_PLANT_ITEMS 对应（WHEAT_SEEDS / CARROT / POTATO /
        // BEETROOT_SEEDS / PUMPKIN_SEEDS / MELON_SEEDS / NETHER_WART / SUGAR_CANE /
        // BAMBOO / COCOA_BEANS / SWEET_BERRIES）。它没有的 4 项（矮草 / 绯红菌 / 诡异菌 / 海带）
        // 本工程也不再列 —— 它们的放置条件本来就与耕地无关，列着只会每刻白扫一遍。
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

        // **不**放 COCOA_BEANS：可可要种在丛林木的<b>侧面</b>，而 plantRound 是「右键目标格下面那一格」，
        // 拿可可豆当普通种子会让它在丛林木旁边空挥一次。可可由本工程单独的
        // 丛林木分支是自己的独立一刻处理。

        // 用 LinkedHashMap 包一层（Map.copyOf 不保证迭代顺序，而 seedItems() 想按表的顺序给）
        return java.util.Collections.unmodifiableMap(map);
    }

    /**
     * 构建「方块 → 该用什么种子补种」的反查表。
     *
     * <p>只覆盖收割清单里那 7 种作物，其中 5 种需要「种子」物品、
     * 甘蔗与甜浆果丛用的是自身物品（{@code SUGAR_CANE} / {@code SWEET_BERRIES}）——
     * 这两种本来就是「拿什么种什么」，所以一并反查即可。</p>
     */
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

    /**
     * 可繁殖动物白名单的 <b>25 个动物类</b>。
     *
     * <p>原版那张表是 {@code Map<Class<? extends Entity>, Set<Item>>}（按<b>实体类精确匹配</b>），
     * 本工程为了「按手上的食物反查能喂谁」而把方向转成 {@code Item → 类列表}
     * （用 {@link #put} 做反向索引，一个物品可以对应多个类，例如小麦同时喂牛 / 绵羊 / 蘑菇牛 / 山羊）。</p>
     *
     * <p><b>容易看漏的几行</b>（标签内容是从 1.21.11 服务端的
     * {@code data/minecraft/tags/item/*_food.json} 实测出来的，不是猜的）：</p>
     * <ul>
     *   <li>{@code PANDA} 的食物是 <b>{@code BAMBOO}</b>（{@code ItemTags.PANDA_FOOD} 里只有竹子）；</li>
     *   <li>{@code LLAMA} 与 {@code TRADER_LLAMA} 的输入都是 <b>{@code HAY_BLOCK}</b>
     *       （羊驼真正的繁殖食物是干草块），{@code DONKEY} 也是 <b>{@code HAY_BLOCK}</b>；
     *       它们的 {@code LLAMA_FOOD} 里还有小麦，所以小麦也映射到了这两类；</li>
     *   <li>{@code BEE} 的食物是 <b>{@code ItemTags.FLOWERS} 整包</b>
     *       （{@code getFlowerItems()} 在静态块里遍历 {@code BuiltInRegistries.ITEM} 挑出带
     *       {@code minecraft:flowers} 标签的物品）—— 本工程同样在静态初始化时算一遍；</li>
     *   <li>{@code HORSE} 的 {@code HORSE_FOOD} 有 8 种：小麦 / 胡萝卜 / 金胡萝卜 / 金苹果 /
     *       附魔金苹果 / 干草块 / 糖 / 苹果；</li>
     *   <li>{@code RABBIT} 的 {@code RABBIT_FOOD} 是胡萝卜 / 金胡萝卜 / 蒲公英；</li>
     *   <li>{@code PARROT} 的 {@code PARROT_FOOD} 是 4 种作物种子 + 火把花种子 / 瓶子草荚；
     *       {@code WOLF_FOOD} 还包含鱼与兔肉煲；</li>
     *   <li>{@code OCELOT} 与 {@code CAT} 都吃 {@code COD} / {@code SALMON}（两行都写了）；</li>
     *   
     * </ul>
     *
     * <p><b>它与旧版数据表的差别</b>：
     * 猫 / 豹猫吃鱼、狼吃生肉、马有多种食物、骆驼吃仙人掌、嗅探兽吃火把花种子、
     * 犰狳吃蜘蛛眼、蝾螈吃热带鱼桶、驴 / 羊驼 / 商驼吃干草块 —— 这些都有，
     * 而旧版只有 12 组（小麦 / 胡萝卜 / 马铃薯 / 甜菜根 / 种子 / 腐肉 /
     * 蒲公英 / 海草 / 海带 / 甜浆果 / 鳕鱼 / 鲑鱼 / 花 / 菌）。
     * 本工程早先用的是旧版那一份，现在整表换成这份。</p>
     *
     * <p><b>没有列入</b>的（确实没写，本工程也不补）：骡 / 骷髅马 / 僵尸马
     * （它只有 {@code DonkeyEntity} / {@code LlamaEntity} / {@code TraderLlamaEntity} 三个类）、
     * 悦灵 / 村民 / 铁傀儡这类不可繁殖的，以及蜜蜂以外的环境生物。
     * 未列入 ⇒ 自动喂食对它们<b>什么都不做</b>。</p>
     */
    private static Map<Item, List<Class<? extends Animal>>> buildFeedMap()
    {
        Map<Item, List<Class<? extends Animal>>> map = new LinkedHashMap<>();

        //  Animals 静态块的顺序，沿用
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
        // ---- 2026-10-19 审计修正：熊猫吃的是竹子，不是海带 ----
        //
        // 原版 {@code Panda.isFood} 读的是数据标签 {@code ItemTags.PANDA_FOOD}，
        // 1.21.11 服务端数据里该标签<b>只有</b> minecraft:bamboo
        // （直接读 server.jar 内嵌的 data/minecraft/tags/item/panda_food.json 确认）。
        // 这里原本写的是 KELP（海带）—— 那是把「javap 看字节码」的方法用在了
        // 「数据标签内容」上得出的错误结论：标签内容在数据包里，字节码里看不出来。
        // 后果是自动喂食永远喂不了熊猫（acceptsFeed 的 isFood 复核会挡掉海带）。
        put(map, Items.BAMBOO, Panda.class);
        put(map, Items.SWEET_BERRIES, Fox.class);
        put(map, Items.GLOW_BERRIES, Fox.class);
        put(map, Items.TROPICAL_FISH_BUCKET, Axolotl.class);
        put(map, Items.PITCHER_POD, Sniffer.class, Parrot.class);
        put(map, Items.CRIMSON_FUNGUS, Hoglin.class);
        put(map, Items.WARPED_FUNGUS, Strider.class);

        // 蜜蜂：把 ItemTags.FLOWERS 整包都算进喂食表
        for (Item flower : flowerItems())
        {
            put(map, flower, Bee.class);
        }

        Map<Item, List<Class<? extends Animal>>> frozen = new LinkedHashMap<>();

        for (Map.Entry<Item, List<Class<? extends Animal>>> entry : map.entrySet())
        {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        // ---- 2026-10-19 审计修正：保序 ----
        //
        // 不能再用 {@code Map.copyOf}：它返回的是哈希表实现，迭代顺序不保证；
        // 而 {@link #feedItems()} 的<b>顺序就是喂食时的候选优先级</b>
        // （快捷栏里有多种食物时先取哪一种）。顺序随机会让「附近只有牛、快捷栏里
        // 小麦和种子都有」这种场景偶尔先取到种子，于是这一刻什么都不喂。
        // 用 {@code Collections.unmodifiableMap} 包住 LinkedHashMap 即可既只读又保序。
        return java.util.Collections.unmodifiableMap(frozen);
    }

    /**
     * 原版 {@code ItemTags.FLOWERS} 里的所有物品
     * （遍历物品注册表，挑出带该标签的）。
     *
     * <p>用标签而不是写死名单：标签内容会跟着数据包变，写死就会与现成环境里该对不上。
     * javap 实测 1.21.11 的 {@code Registry} 上是 {@code getTagOrEmpty(TagKey)}（返回
     * {@code Iterable<Holder<T>>}），没有旧的 {@code getTag(...)}。
     * 整段包在 try/catch 里 —— 标签 / 数据包出问题时宁可「蜜蜂喂不了」，
     * 也不能让 {@link #FEED_MAP} 的静态初始化炸掉（那会连带把整个 feature 类标成故障）。</p>
     */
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

    // ==================================================================
    // 四、查询接口
    // ==================================================================

    /** 手上这个物品是不是「种子」。 */
    public static boolean isSeed(ItemStack stack)
    {
        return stack.isEmpty() == false && SEED_BLOCKS.containsKey(stack.getItem());
    }

    /** 手上这个物品种出来的方块；不是种子返回 {@code null}。 */
    public static Block seedBlock(ItemStack stack)
    {
        return stack.isEmpty() ? null : SEED_BLOCKS.get(stack.getItem());
    }

    /**
     * 「这一株成熟作物收完之后，应该用哪种种子种回去」。
     *
     * <p>这是「收割后补种回原作物」的关键查询：收割那一刻就记下这块地的作物类型，
     * 收完立刻用<b>对应的</b>种子补种，而不是拿快捷栏里第一种能种的种子乱撒。</p>
     *
     * @param cropBlock 收割前那块地上的作物方块（如 {@code Blocks.CARROTS}）
     * @return 应该拿在手上的种子物品；没有对应项返回 {@code null}（例如甘蔗 / 甜浆果丛
     *         不需要「种子」这种东西，它们靠自身物品回种）
     */
    public static Item seedForCrop(Block cropBlock)
    {
        return cropBlock == null ? null : BLOCK_SEEDS.get(cropBlock);
    }

    /** 快捷栏里所有「种子」物品，按快捷栏顺序（用于「手上不是种子时去快捷栏找一粒」）。 */
    public static List<Item> seedItems()
    {
        return List.copyOf(SEED_BLOCKS.keySet());
    }

    /** 这个物品有没有对应的喂食表项（ {@code 喂食模式} 里 {@code BREEDABLE_WHITELIST} 反查）。 */
    public static boolean isFeedItem(ItemStack stack)
    {
        return stack.isEmpty() == false && FEED_MAP.containsKey(stack.getItem());
    }

    /** 该物品能喂的动物类列表；没有返回空列表。 */
    public static List<Class<? extends Animal>> feedTargets(ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return List.of();
        }

        return FEED_MAP.getOrDefault(stack.getItem(), List.of());
    }

    /**
     * 喂食表里的所有食物物品（<b>按表内顺序</b>）。
     *
     * <p>这里返回的顺序<b>是有意义的</b>：快捷栏里有多种食物时，喂食模式按这个顺序
     * 决定先取哪一种。所以 {@code buildFeedMap()} 必须返回保序的只读 Map
     * （{@code Map.copyOf} 是哈希实现，顺序不确定，曾导致「手里有小麦和种子、
     * 附近只有牛」时偶尔先取到种子、这一刻什么都不喂）。</p>
     *
     * <p>{@code FEED_MAP} 在静态初始化之后就不可变，所以这里直接返回它该不可变视图
     * （不每次复制）—— 喂食模式每刻都会调它，且 {@code getEntitiesOfClass} 的谓词里
     * 也会走 {@code feedTargets}，复制会白白产生垃圾。</p>
     */
    public static List<Item> feedItems()
    {
        return FEED_ITEMS;
    }

    /** {@link #FEED_MAP} 的键视图（保序、只读；静态常量，避免每刻复制）。 */
    private static final List<Item> FEED_ITEMS = List.copyOf(FEED_MAP.keySet());

    /**
     *  {@code 喂食模式.canBreed}：<b>只看它是不是幼年</b>
     * （{@code entity instanceof AnimalEntity animal ? !animal.isBaby() : false}）。
     *
     * <p>与「只喂能繁殖」（{@link #isInLove}）是两个独立的闸门，两者都对应。</p>
     */
    public static boolean canBreed(Animal animal)
    {
        return animal.isBaby() == false;
    }

    /** 动物是不是已经在恋爱中（本工程的 {@code farmAutoFeedBreedableOnly} 用它避开浪费食物）。 */
    public static boolean isInLove(Animal animal)
    {
        return animal.isInLove();
    }

    /**
     *  {@code 喂食模式} 的剪羊毛分支：{@code entity instanceof SheepEntity && sheep.isShearable()}。
     *
     * <p>javap 实测 1.21.11：{@code Sheep} 在 {@code net.minecraft.world.entity.animal.sheep.Sheep}
     * （不再在 {@code animal} 包下），它 implements {@code Shearable}，
     * 对外可用的是 <b>{@code readyForShearing()}</b> —— 那个 {@code isShearable()} 是
     * {@code protected} 的。语义与一致：羊毛长出来了才剪。</p>
     */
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

    /** 是不是本功能定义的「杂草」。 */
    public static boolean isWeed(BlockState state)
    {
        return WEED_BLOCKS.contains(state.getBlock());
    }

    /** 是不是「花」—— 只有用户在子设置里勾了「除花」才会被清掉。 */
    public static boolean isFlower(BlockState state)
    {
        return FLOWER_BLOCKS.contains(state.getBlock());
    }

    // ==================================================================
    // 五、成熟判定
    // ==================================================================

    /**
     * 这一格是不是「会去收的成熟作物」。
     *
     * <p>门槛是 {@link #HARVEST_CROPS} —— <b>先过白名单再看熟没熟</b>。
     * 所以西瓜 / 南瓜 / 可可 / 仙人掌 / 海带即使熟了也不会被本功能收。</p>
     *
     * <p>熟度分支：</p>
     * <ul>
     *   <li>{@code NETHER_WART}：{@code AGE >= 3}；</li>
     *   <li>{@code CropBlock}（小麦 / 胡萝卜 / 马铃薯 / 甜菜）：{@code isMaxAge}；</li>
     * </ul>
     */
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

    /**
     * 该收这一格柱状作物的<b>哪一格</b>。
     *
     * <p>打开一个 2 格高的甘蔗时收的是<b>上面那一格</b>
     * （{@code pos.up()}），3 格高时它的 {@code iterateOutwards} 会先命中中间那格、
     * 于是收的也是上面那一格 —— 表现就是「一次砍掉顶端一节」。
     * 本工程把这件事显式化：成熟判在 {@code pos}，动手打在 {@code pos.above()}。</p>
     *
     * <p>返回 {@code null} 表示「这一格没有可打的目标」（例如甘蔗柱顶那一格自己）。</p>
     */
    public static BlockPos harvestTarget(Level level, BlockPos pos, BlockState state)
    {
        if (state.getBlock() instanceof SugarCaneBlock)
        {
            BlockPos above = pos.above();

            return level.getBlockState(above).getBlock() == Blocks.SUGAR_CANE ? above : null;
        }

        return pos;
    }

    /** 两格是不是同一根柱子的同一种方块（海带的 head/plant 视为同一种）。 */
    private static boolean sameColumn(Block reference, Block other)
    {
        if (reference instanceof KelpBlock || reference instanceof KelpPlantBlock)
        {
            return other instanceof KelpBlock || other instanceof KelpPlantBlock;
        }

        return reference.getClass() == other.getClass();
    }

    /**
     * 这一格成熟的作物要用<b>右键</b>收（而不是左键破坏）。
     *
     * <p>对 {@code SWEET_BERRY_BUSH} 单独走了 {@code interactBlock}：
     * 甜浆果丛右键采摘只会把 {@code AGE} 打回 1，<b>不会摧毁灌木</b>，
     * 左键打会连灌木一起铲掉。本工程沿用这个特例。</p>
     */
    public static boolean isUseHarvest(BlockState state)
    {
        return state.getBlock() instanceof SweetBerryBushBlock;
    }

    /**
     * 这一格是不是可以「用骨粉催熟」的作物。
     *
     * <p><b>白名单有 7 种</b>：小麦 / 胡萝卜 / 马铃薯 / 甜菜 / 西瓜藤 / 南瓜藤 / 甜浆果丛。
     * 甘蔗不在里面（骨粉对甘蔗无效），可可 / 瓶子草 / 火把花也不在里面
     * （旧版数据表也没收这么细，本工程早先列了它们，现在按删掉）。</p>
     *
     * <p>熟度阈值：</p>
     * <ul>
     *   <li>{@code StemBlock}（西瓜 / 南瓜藤）：{@code AGE < 7}；</li>
     *   <li>{@code CropBlock}：{@code !isMaxAge}。</li>
     * </ul>
     *
     * <p>另外仍然保留两道<b>本工程独有的</b>护栏（只可能减少动作，不会增加）：
     * {@code isValidBonemealTarget} 与 {@code getType() != NEIGHBOR_SPREADER} ——
     * 保证「客户端认为能催熟的，服务端也一定认」，不会白发一个必然无效的包。</p>
     *
     * <p><b>下界疣不在这里</b>：原版骨粉对它无效（{@code NetherWartBlock} 不是
     * {@code BonemealableBlock}），所以它走 {@link #isBlazePowderTarget(BlockState)}
     * 的烈焰粉通道；本方法对下界疣恒返回 {@code false}。</p>
     */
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
            // 单个方块的判定炸了不能连累整轮扫描
            return false;
        }
    }

    /**
     * 这一格是不是「烈焰粉催熟下界疣」的目标：<b>下界疣且 {@code AGE < 3}</b>。
     *
     * <p>为什么单独一条通道：1.21.11 原版的 {@code NetherWartBlock} 没有实现
     * {@code BonemealableBlock}，骨粉对它无效；烈焰粉催熟是由服务端（或相应的农场模组 /
     * 数据包）实现的约定，客户端能做的只是「拿着烈焰粉右键未成熟的下界疣」。
     * 所以这里只做<b>方块类型 + 熟度</b>判定，不套 {@link #isRipenable} 的
     * {@code BonemealableBlock} 护栏（那会把它永远挡掉）。</p>
     *
     * <p>是否真的启用由 {@code FarmCropRunner.BONEMEAL_NETHER_WART} 决定，
     * 默认关 —— 关闭时下界疣既不会被骨粉轮次选中（{@link #isRipenable} 恒 false），
     * 也不会走这条通道。</p>
     */
    public static boolean isBlazePowderTarget(BlockState state)
    {
        return state.getBlock() == Blocks.NETHER_WART
                && state.getValue(NetherWartBlock.AGE) < 3;
    }

    /**
     * 这一格现在能不能把 {@code seedBlock} 种下去。
     *
     * <p>把它拆成 {@code canPaint}（目标格是空气，种海带时是水）+
     * {@code canPlantOn}（{@code Block.getDefaultState().canPlaceAt(w, p)}）。
     * 本实现合并成一个方法，并把 {@code canPlaceAt} 换成 1.21.11 的
     * {@code BlockState.canSurvive(LevelReader, BlockPos)}（javap 实测存在且是 public）
     * —— 它就是原版放置物品时用的判定，所以客户端判定成立 ⇒ 服务端也会接受。</p>
     */
    public static boolean canPlantAt(Level level, BlockPos pos, BlockState plantState)
    {
        BlockState current = level.getBlockState(pos);

        if (current.isAir())
        {
            return plantState.canSurvive(level, pos);
        }

        // 海带是种在水里的（要单独判一次水面）
        if (plantState.getBlock() instanceof KelpBlock && current.getBlock() == Blocks.WATER)
        {
            return plantState.canSurvive(level, pos);
        }

        return false;
    }
}
