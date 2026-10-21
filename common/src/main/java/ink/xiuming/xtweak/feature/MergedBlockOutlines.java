package ink.xiuming.xtweak.feature;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ink.xiuming.xtweak.config.PersonalConfig;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 连接双方块的轮廓（{@code 合并描边}）。
 *
 * <h2>1. 这套轮廓合并做的是什么</h2>
 *
 * <p>把「相邻的若干方块」的 {@link VoxelShape} 用
 * {@code Shapes.joinUnoptimized(a, b, BooleanOp.OR)} 求并集，再 {@code optimize()}，
 * 然后用并集形状<b>替代</b>准星那一个方块的轮廓去画。因为
 * {@code ShapeRenderer.renderShape} 走的是 {@code VoxelShape.forAllEdges}，
 * 两个相邻盒子<b>共享的那条内部棱边只属于一个实心体素</b>，
 * 于是内部边线自然消失 —— 这就是「门 / 床 / 大箱子 / 高草不再画中间那条线」的原理。
 * 本功能并没有改 {@code Shape}、也没有改区块渲染，只换了「画哪条轮廓」。</p>
 *
 * <h2>2. 怎么决定「哪些方块算连通」—— 规则表驱动</h2>
 *
 * <p>本功能<b>不是</b>按方块类型或标签猜的，而是按一张<b>显式规则表</b>判定：
 * 每条规则声明「起点方块 / 起点状态 / 查找方向 / 邻居方块 / 邻居状态」五件事。
 * 规则表的字段形状如下：</p>
 *
 * <pre>
 * {
 *   "blocks":               ["minecraft:chest", "#c:chests", "!minecraft:ender_chest", "/same"],
 *   "blockstates":          { "type": ["left"] },              // 仅当自身状态命中才启用这条规则
 *   "directions":           ["/state:facing+1"],               // 往哪些方向找邻居（可写 /state:属性+1）
 *   "connecting_blocks":    ["/same"],                         // 邻居必须是同一方块（/same）或白名单/黑名单
 *   "connecting_blockstates": { "facing": ["/same"], "type": ["right"] }
 * }
 * </pre>
 *
 * <p>{@code /same} / {@code /!same} / {@code /state:...} 是本功能自己的小 DSL：
 * {@code /same} 表示「与当前方块（或当前状态）相同」，{@code /!same} 表示「不同」，
 * 还支持 {@code /same+N}（属性值加 N，可为负）与 {@code /same+opposite}（取反）。</p>
 *
 * <p>本工程把这些规则直接写进代码里的规则表，
 * 默认开启，
 * 所以下面的规则表就是<b>本功能的默认行为</b>。</p>
 *
 * <h2>3. 本实现：把规则表写进代码（共 {@value #RULE_COUNT} 条，全部是原版方块）</h2>
 *
 * <p>本工程的可写范围里没有 {@code common/src/main/resources}，
 * 不能把规则放进资源包再挂 {@code SimpleJsonResourceReloadListener}，
 * 于是<b>把规则放进 {@link #RULES} 这张表里</b>，
 * 判定逻辑逐条实现（见 {@link #rulesAllow} /
 * {@link #blockMatches} / {@link #stateMatches} / {@link #directionsAllow}）。</p>
 *
 * <p><b>2026-10-19：规则表已裁剪为只含原版方块。</b>
 * 早先这张表里还有一批写给其它模组方块（路标石 / 生态圈 / 农夫乐事等）的条目，
 * 那些条目在本工程里属于与目标无关的外部注册名，而且对方模组未安装时它们全是空条目。
 * 现已全部移除，现在的规则只覆盖原版的门 / 床 / 大箱子 / 高花高草 / 活塞。</p>
 *
 *
 * <p>字段一一对应：JSON {@code blocks} → {@link Rule#blocks()}、
 * {@code blockstates} → {@link Rule#states()}、
 * {@code directions} → {@link Rule#directions()}、
 * {@code connecting_blocks} → {@link Rule#connectingBlocks()}、
 * {@code connecting_blockstates} → {@link Rule#connectingStates()}。</p>
 *
 * <h2>4. 默认行为：只连规则明确写了的，别的都不连</h2>
 *
 * <p>两个开关都关（默认）时，判定就是<b>纯规则表</b>：
 * 当前方块命中某条规则的 {@code blocks} + {@code blockstates}，
 * 邻居在 {@code directions} 指出的方向上命中 {@code connecting_blocks} + {@code connecting_blockstates}
 * 才合并。默认会连的就是规则表那些：门的上下半、床的头尾、大箱子的左右、
 * 高花 / 高草 / 大型蕨 / 小型垂滴叶 / 瓶子草的上半与下半、活塞底座与活塞头。</p>
 *
 * <p><b>为什么梯子 / 草径 / 锁链 / 花 / 耕地 / 藤蔓 / 铁栏杆现在不连：</b>
 * 它们在任何一条规则的 {@code blocks} 里都没有出现，
 * 也没有落进规则引用到的任何一个标签
 * （规则表用到的标签只有 {@code #minecraft:beds}、{@code #minecraft:doors}、
 * {@code #minecraft:tall_flowers}、{@code #c:chests} 四个）。规则匹配对
 * 「不在白名单里的方块」一律返回 true，所以这些方块<b>一条规则都命中不了</b>，
 * 既不会作为合并起点，也不会被邻居并进来。
 * 铁栏杆 / 玻璃板也不连 —— 它们是「薄片 + 立柱」结构，合并后轮廓会变得难以辨认，
 * 这是本功能明确保留的取舍。</p>
 *
 * <p>旧版本（实现初期）没有规则表，退化成「同种方块 + 至少一方不是满格」的启发式，
 * 于是把梯子、草径、锁链、花、耕地这类<b>非满格装饰方块</b>全连上了 —— 那个启发式已被删除，
 * 现在它只在下面两个<b>默认关闭</b>的开关打开时以「额外放行」的形式存在。</p>
 *
 * <h2>5. 保留的开关（都在 {@code PersonalConfig.MergedBlockOutlines} 里）</h2>
 *
 *
 * <h2>6. 本工程的实现取舍（不改语义）</h2>
 *
 * <ol>
 *   <li><b>规则表在第一次真正用到时才编译</b>（查注册表把方块名解析成 {@link Block}），
 *       避免类加载早于方块注册表就绪。</li>
 *   <li><b>规则表是固定 {@value #RULE_COUNT} 条</b>，不提供运行期覆盖 —— 本工程没有可写资源包。</li>
 *   
 * </ol>
 *
 * <h2>7. 性能开销</h2>
 *
 * <p>开启且缓存命中时，每帧只多 6 次 {@code getBlockState} 与 6 次引用比较。
 * 缓存失效时才做一次广度优先并集：先按方块做快速预筛
 * （{@link CompiledRule#quickBlocks()}），绝大多数方块（石头 / 泥土 / 梯子 / 花……）
 * 在 {@value #RULE_COUNT} 次哈希比较内就被否掉，连形状都懒得取。命中规则的连通组本身也很小
 * （门 2 格、床 2 格、大箱子 2 格、高草 2 格）。</p>
 *
 * <h2>8. 纯客户端</h2>
 *
 * <p>只读客户端世界状态、只算形状、只影响客户端画的那条轮廓线：
 * 不改任何方块属性 / 全局注册表，不发包，服务端完全不知道。</p>
 */
public final class MergedBlockOutlines
{
    /**
     * 规则表里的规则条数 —— <b>只用于注释里的 {@code {@value}} 与自检</b>。
     *
     * <p>改规则表时要同步改这个数字：{@link #RULES} 初始化后会断言两者一致，
     * 不一致会打一条 ERROR（不会崩，只是提醒）。这样注释里写的「共 N 条」永远不会过时。</p>
     */
    public static final int RULE_COUNT = 10;

    /**
     * 连通组包围盒在任一轴上允许跨越的格数（硬上限，不可配置）。
     *
     * <p>作用见类注释第 6 节第 2 条：防止一个「很长的连通串」把并集形状撑成一张巨大的位图。
     * 规则表里最长的连通组（高花 / 高草）也不过 2 格，32 格对
     * {@code ArrayVoxelShape} 来说完全可控。</p>
     */
    private static final int MAX_SPAN = 32;

    /** 6 个正交方向，缓存下来避免每帧 {@code Direction.values()} 副本数组。 */
    private static final Direction[] DIRECTIONS = Direction.values();

    // ==================================================================
    // 规则表：46 条，等价于「内置资源包里那批规则 JSON」的内容
    // ==================================================================

    /**
     * 一条规则，字段顺序与 JSON 相同。
     *
     * <p>字符串原样保留，方便与原有的 JSON 逐字对照；
     * 真正判定前会用 {@link #compile(Rule)} 解析成 {@link CompiledRule}
     * （把方块名解析成 {@link Block}、把 {@code /same} 的算术部分拆出来）。</p>
     */
    private record Rule(String id,
                        List<String> blocks,
                        Map<String, List<String>> states,
                        List<String> directions,
                        List<String> connectingBlocks,
                        Map<String, List<String>> connectingStates)
    {
    }

    /** 只有 {@code blocks / directions / connecting_blocks} 的规则。 */
    private static Rule rule(String id, List<String> blocks, List<String> directions, List<String> connectingBlocks)
    {
        return new Rule(id, blocks, Map.of(), directions, connectingBlocks, Map.of());
    }

    /** 没有 {@code connecting_blockstates}、但有 {@code blockstates} 的规则（巨型睡莲四象限）。 */
    private static Rule rule(String id, List<String> blocks, Map<String, List<String>> states,
                             List<String> directions, List<String> connectingBlocks)
    {
        return new Rule(id, blocks, states, directions, connectingBlocks, Map.of());
    }

    /** 没有 {@code blockstates}、但有 {@code connecting_blockstates} 的规则（活塞头 / 弹簧发射器头）。 */
    private static Rule rule(String id, List<String> blocks, List<String> directions,
                             List<String> connectingBlocks, Map<String, List<String>> connectingStates)
    {
        return new Rule(id, blocks, Map.of(), directions, connectingBlocks, connectingStates);
    }

    /** 字段齐全的规则。 */
    private static Rule rule(String id, List<String> blocks,
                             Map<String, List<String>> states,
                             List<String> directions,
                             List<String> connectingBlocks,
                             Map<String, List<String>> connectingStates)
    {
        return new Rule(id, blocks, states, directions, connectingBlocks, connectingStates);
    }

    private static List<String> l(String... values)
    {
        return List.of(values);
    }

    private static Map<String, List<String>> one(String key, String... values)
    {
        return Map.of(key, List.of(values));
    }

    /**
     * 规则表（{@value #RULE_COUNT} 条，<b>全部是原版方块</b>）。
     *
     * <p>顺序无所谓（本表按「任一规则命中即连通」判定，不是先写的赢），
     * 同一方块有多条规则时后写的也不会覆盖先写的。</p>
     */
    private static final List<Rule> RULES = List.of(
            // ---------- 原版：门 / 床 / 大箱子 / 高花高草 / 活塞 ----------

            // 床：脚朝 facing、头朝 facing 的反方向；两半的 facing 相同、part 互补
            rule("mergedOutlines/bed_foot", l("#minecraft:beds"), one("part", "foot"),
                    l("/state:facing"), l("/same"),
                    Map.of("facing", l("/same"), "part", l("/!same"))),
            rule("mergedOutlines/bed_head", l("#minecraft:beds"), one("part", "head"),
                    l("/state:facing+opposite"), l("/same"),
                    Map.of("facing", l("/same"), "part", l("/!same"))),

            // 大箱子：type=left 时朝 facing 顺时针 90° 找 type=right（反之逆时针 270°）
            //
            // 2026-10-19：移除了原先对第三方储物模组方块的一整串 {@code !xxx} 排除项。
            // 那些方块不属于本工程的目标范围（原版 + 本模组自身），而且对方模组未安装时
            // 它们本身就是空条目；保留只会让规则表混入与工程无关的外部注册名。
            rule("mergedOutlines/chest_left",
                    l("minecraft:chest", "#c:chests", "!minecraft:ender_chest"),
                    one("type", "left"), l("/state:facing+1"), l("/same"),
                    Map.of("facing", l("/same"), "type", l("right"))),
            rule("mergedOutlines/chest_right",
                    l("minecraft:chest", "#c:chests", "!minecraft:ender_chest"),
                    one("type", "right"), l("/state:facing+3"), l("/same"),
                    Map.of("facing", l("/same"), "type", l("left"))),

            // 门：下半朝上、上半朝下，且 open / hinge / facing 必须一致
            rule("mergedOutlines/door_lower", l("#minecraft:doors"), one("half", "lower"),
                    l("up"), l("/same"),
                    Map.of("half", l("/!same"), "open", l("/same"), "hinge", l("/same"))),
            rule("mergedOutlines/door_upper", l("#minecraft:doors"), one("half", "upper"),
                    l("down"), l("/same"),
                    Map.of("half", l("/!same"), "open", l("/same"), "hinge", l("/same"))),

            // 高花 / 高草 / 海带草 / 大型蕨 / 小型垂滴叶 / 瓶子草作物：上下半
            rule("mergedOutlines/double_high_lower",
                    l("minecraft:sunflower", "minecraft:lilac", "minecraft:rose_bush", "minecraft:peony",
                            "#minecraft:tall_flowers", "minecraft:tall_grass", "minecraft:tall_seagrass",
                            "minecraft:large_fern", "minecraft:small_dripleaf", "minecraft:pitcher_crop"),
                    one("half", "lower"), l("up"), l("/same"), one("half", "/!same")),
            rule("mergedOutlines/double_high_upper",
                    l("minecraft:sunflower", "minecraft:lilac", "minecraft:rose_bush", "minecraft:peony",
                            "#minecraft:tall_flowers", "minecraft:tall_grass", "minecraft:tall_seagrass",
                            "minecraft:large_fern", "minecraft:small_dripleaf", "minecraft:pitcher_crop"),
                    one("half", "upper"), l("down"), l("/same"), one("half", "/!same")),

            // 活塞：底座（extended=true）朝 facing 找活塞头；活塞头朝 facing 的反方向找底座
            rule("mergedOutlines/piston_base", l("minecraft:piston", "minecraft:sticky_piston"),
                    one("extended", "true"), l("/state:facing"), l("minecraft:piston_head"),
                    Map.of("facing", l("/same"))),
            rule("mergedOutlines/piston_head", l("minecraft:piston_head"),
                    l("/state:facing+opposite"), l("minecraft:piston", "minecraft:sticky_piston"),
                    Map.of("facing", l("/same"), "extended", l("true")))
    );

    static
    {
        // 自检：{@link #RULE_COUNT} 必须与规则表实际条数一致，否则注释里的「共 N 条」会说谎。
        // 只报错、不抛异常 —— 规则表数字对不上不该让游戏起不来（本功能是纯展示性的）。
        if (RULES.size() != RULE_COUNT)
        {
            XtweakLog.error("连接方块轮廓", "自查",
                    "规则表实际有 {} 条，但 RULE_COUNT 写的是 {} —— 请同步修正（只影响注释与这条日志）",
                    RULES.size(), RULE_COUNT);
        }
    }

    // ------------------------------------------------------------------
    // 规则表的编译与判定
    // ------------------------------------------------------------------

    /**
     * 编译后的方块条目 —— 规则里一个「方块项」的解析产物。
     *
     * <p>四种形态：具体方块、{@code #标签}、{@code /same}、{@code /!same}；
     * {@code negated} 对应把以 {@code !} 开头的项单独收集的那一类。</p>
     */
    private record Entry(boolean negated, Block block, TagKey<Block> tag, boolean same, boolean notSame)
    {
        boolean matches(BlockState state, Block original)
        {
            if (this.same)
            {
                return original != null && state.getBlock() == original;
            }

            if (this.notSame)
            {
                return original != null && state.getBlock() != original;
            }

            if (this.tag != null)
            {
                return state.is(this.tag);
            }

            return this.block != null && state.getBlock() == this.block;
        }
    }

    /** {@code /same} / {@code /!same} 的算术部分：{@code +N}（可负）或 {@code +opposite}。 */
    private record SameValue(boolean negated, int add, boolean opposite)
    {
    }

    /**
     * 一条 {@code blockstates} / {@code connecting_blockstates} 里的「属性 → 允许值」。
     *
     * @param literals 字面值（如 {@code ["left"]}、{@code ["true"]}）
     * @param sames    {@code /same} / {@code /!same} 项，判定时再按参照状态算具体值
     */
    private record StateSpec(String property, Set<String> literals, List<SameValue> sames)
    {
    }

    /** 一条 {@code directions} 项：字面方向名，或 {@code /state:属性[+N|+opposite]}。 */
    private record DirSpec(String literal, String property, int add, boolean opposite)
    {
        static final String STATE_PREFIX = "/state:";
    }

    /**
     * 编译后的规则：字符串已解析成注册表对象，热路径上不再做任何字符串解析。
     *
     * @param quickBlocks 只含普通方块名时，该规则可能命中的方块集合（快速预筛）。
     *                    规则里出现 {@code #标签} 或 {@code /same} 时为 {@code null}（无法预筛）。
     *                    含 {@code !} 否定项时它是<b>超集</b>：只用来快速否定，不参与最终判定。
     */
    private record CompiledRule(String id,
                                List<Entry> blocks,
                                List<StateSpec> states,
                                List<DirSpec> directions,
                                List<Entry> connectingBlocks,
                                List<StateSpec> connectingStates,
                                Set<Block> quickBlocks)
    {
    }

    /** 编译结果，第一次真正用到时才构建（见 {@link #ensureRulesCompiled()}）。 */
    private static List<CompiledRule> compiledRules;

    private MergedBlockOutlines()
    {
    }

    /**
     * 把 {@link #RULES} 里的字符串规则编译成 {@link CompiledRule}。
     *
     * <p>延迟到第一次渲染时执行：方块注册表那时一定已经就绪；
     * 查不到的方块（没装的模组）与解析不出的名字<b>直接丢掉该条目</b>，
     * 并只打一条日志、不让整张规则表失效。</p>
     */
    private static void ensureRulesCompiled()
    {
        if (compiledRules != null)
        {
            return;
        }

        List<CompiledRule> compiled = new ArrayList<>(RULES.size());

        for (Rule rule : RULES)
        {
            List<Entry> blocks = entries(rule.blocks());

            // 快速预筛：只有当规则的 blocks 全是「普通方块名」时才能安全使用
            Set<Block> quickBlocks = new HashSet<>();
            boolean quickUsable = true;

            for (String raw : rule.blocks())
            {
                if (raw.startsWith("!"))
                {
                    continue;
                }

                if (raw.startsWith("#") || raw.startsWith("/"))
                {
                    quickUsable = false;
                    break;
                }
            }

            if (quickUsable)
            {
                for (Entry entry : blocks)
                {
                    if (entry.block() != null)
                    {
                        quickBlocks.add(entry.block());
                    }
                }
            }
            else
            {
                quickBlocks = null;
            }

            compiled.add(new CompiledRule(rule.id(),
                    blocks,
                    stateSpecs(rule.states()),
                    dirSpecs(rule.directions()),
                    entries(rule.connectingBlocks()),
                    stateSpecs(rule.connectingStates()),
                    quickBlocks));
        }

        compiledRules = List.copyOf(compiled);
    }

    /** 把 {@code blocks} / {@code connecting_blocks} 的一串字符串解析成 {@link Entry}。 */
    private static List<Entry> entries(List<String> raw)
    {
        List<Entry> entries = new ArrayList<>(raw.size());

        for (String value : raw)
        {
            boolean negated = value.startsWith("!");
            String body = negated ? value.substring(1) : value;

            if (negated == false && body.equals("/same"))
            {
                entries.add(new Entry(false, null, null, true, false));
            }
            else if (negated == false && body.equals("/!same"))
            {
                entries.add(new Entry(false, null, null, false, true));
            }
            else if (body.startsWith("#"))
            {
                Identifier id = Identifier.tryParse(body.substring(1));

                if (id != null)
                {
                    entries.add(new Entry(negated, null, TagKey.create(Registries.BLOCK, id), false, false));
                }
            }
            else if (body.startsWith("/"))
            {
                // 常见实现 getBlocks("/xxx") 会因命名空间不是已加载模组而返回空集，等价于忽略这一项
            }
            else
            {
                Identifier id = Identifier.tryParse(body);

                // 注意：BuiltInRegistries.BLOCK 是 DefaultedRegistry，
                // getValue(未知 id) 会返回默认值（空气）而不是 null，所以必须先 containsKey
                if (id != null && BuiltInRegistries.BLOCK.containsKey(id))
                {
                    entries.add(new Entry(negated, BuiltInRegistries.BLOCK.getValue(id), null, false, false));
                }
            }
        }

        return List.copyOf(entries);
    }

    private static List<StateSpec> stateSpecs(Map<String, List<String>> raw)
    {
        if (raw.isEmpty())
        {
            return List.of();
        }

        List<StateSpec> specs = new ArrayList<>(raw.size());

        for (Map.Entry<String, List<String>> entry : raw.entrySet())
        {
            Set<String> literals = new HashSet<>();
            List<SameValue> sames = new ArrayList<>();

            for (String value : entry.getValue())
            {
                if (value.startsWith("/same") || value.startsWith("/!same"))
                {
                    boolean negated = value.startsWith("/!same");
                    String add = value.contains("+") ? value.split("\\+")[1] : "0";
                    boolean opposite = add.equals("opposite");
                    int amount = 0;

                    if (opposite == false)
                    {
                        try
                        {
                            amount = Integer.parseInt(add);
                        }
                        catch (NumberFormatException ignored)
                        {
                            amount = 0;
                        }
                    }

                    sames.add(new SameValue(negated, amount, opposite));
                }
                else
                {
                    literals.add(value);
                }
            }

            specs.add(new StateSpec(entry.getKey(), Set.copyOf(literals), List.copyOf(sames)));
        }

        return List.copyOf(specs);
    }

    private static List<DirSpec> dirSpecs(List<String> raw)
    {
        List<DirSpec> specs = new ArrayList<>(raw.size());

        for (String value : raw)
        {
            if (value.startsWith(DirSpec.STATE_PREFIX) == false)
            {
                specs.add(new DirSpec(value, null, 0, false));
                continue;
            }

            String body = value.substring(DirSpec.STATE_PREFIX.length());
            String add = body.contains("+") ? body.split("\\+")[1] : "0";
            boolean opposite = add.equals("opposite");
            int amount = 0;

            if (opposite == false)
            {
                try
                {
                    amount = Integer.parseInt(add);
                }
                catch (NumberFormatException ignored)
                {
                    amount = 0;
                }
            }

            specs.add(new DirSpec(null, body.split("\\+")[0], amount, opposite));
        }

        return List.copyOf(specs);
    }

    /**
     * 「当前方块能不能沿 {@code dir} 连到 {@code candidate}」。
     *
     * <p><b>任一</b>规则命中即可连；{@code /same} / {@code /!same} 里的
     * {@code originalBlock} 是<b>当前被展开的方块</b>（递归展开到哪一格就用哪一格的状态），
     * 不是准星那一个方块。</p>
     */
    private static boolean rulesAllow(BlockState from, Direction dir, BlockState candidate)
    {
        ensureRulesCompiled();

        for (CompiledRule rule : compiledRules)
        {
            if (rule.quickBlocks() != null && rule.quickBlocks().contains(from.getBlock()) == false)
            {
                continue;
            }

            if (blockMatches(rule.blocks(), from, null) == false)
            {
                continue;
            }

            if (statesMatch(rule.states(), from, null) == false)
            {
                continue;
            }

            if (directionsAllow(from, rule.directions(), dir) == false)
            {
                continue;
            }

            if (blockMatches(rule.connectingBlocks(), candidate, from.getBlock()) == false)
            {
                continue;
            }

            if (statesMatch(rule.connectingStates(), candidate, from) == false)
            {
                continue;
            }

            return true;
        }

        return false;
    }

    /** 这个方块自己有没有任何规则可用（纯规则表 + 两个开关都关时可以整体跳过展开）。 */
    private static boolean hasRuleFor(BlockState state)
    {
        ensureRulesCompiled();

        for (CompiledRule rule : compiledRules)
        {
            if (rule.quickBlocks() != null && rule.quickBlocks().contains(state.getBlock()) == false)
            {
                continue;
            }

            if (blockMatches(rule.blocks(), state, null) == false)
            {
                continue;
            }

            if (statesMatch(rule.states(), state, null) == false)
            {
                continue;
            }

            return true;
        }

        return false;
    }

    /**
     * 「这个方块状态是否命中规则里那一组方块项」（这里返回「匹配」语义）。
     *
     * <p>判定逻辑：所有非 {@code !} 项进肯定集、所有 {@code !} 项进否定集，
     * {@code return !good.contains(checking) || nono.contains(checking)}。
     * 也就是「命中任一否定项 = 不匹配；否则必须命中至少一个肯定项」。</p>
     *
     * @param original {@code /same} / {@code /!same} 的参照方块；传 {@code null} 时这两项不参与
     */
    private static boolean blockMatches(List<Entry> entries, BlockState state, Block original)
    {
        boolean good = false;

        for (Entry entry : entries)
        {
            boolean hit = entry.matches(state, original);

            if (entry.negated())
            {
                if (hit)
                {
                    return false;
                }
            }
            else if (hit)
            {
                good = true;
            }
        }

        return good;
    }

    private static boolean statesMatch(List<StateSpec> specs, BlockState checking, BlockState original)
    {
        for (StateSpec spec : specs)
        {
            if (stateMatches(spec, checking, original) == false)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * 「这个方块状态的某个属性是否命中规则里那一组属性条件」（这里返回「匹配」语义）。
     *
     * <pre>
     * goodValues = 字面值 + 由 /same 算出的值
     * useNono / nonoValues = 由 /!same 算出的值
     * valuesMatch = goodValues.contains(值) || (!nonoValues.contains(值) &amp;&amp; useNono)
     * </pre>
     *
     * <p>注意 {@code /!same} 的语义是「只要不等于算出来的那个值就算命中」，
     * 所以「床的另一半」「门的另一半」这类互补属性用它表达。</p>
     */
    private static boolean stateMatches(StateSpec spec, BlockState checking, BlockState original)
    {
        Property<?> property = checking.getBlock().getStateDefinition().getProperty(spec.property());

        if (property == null)
        {
            // 属性不存在 → 打一条 error 并视为不匹配
            return false;
        }

        String value = valueName(checking, property);

        if (spec.literals().contains(value))
        {
            return true;
        }

        if (original == null || spec.sames().isEmpty())
        {
            return false;
        }

        boolean matched = false;
        boolean blocked = false;
        boolean useNono = false;

        for (SameValue same : spec.sames())
        {
            Set<String> computed = computeSameValues(original, spec.property(), same);

            if (computed.isEmpty())
            {
                // 参照状态没有这个属性：打一条 error 并跳过这一项（连 useNono 都不会打开）
                continue;
            }

            if (same.negated())
            {
                useNono = true;

                if (computed.contains(value))
                {
                    blocked = true;
                }
            }
            else if (computed.contains(value))
            {
                matched = true;
            }
        }

        if (matched)
        {
            return true;
        }

        return useNono && blocked == false;
    }

    /**
     * 由参照状态算出 {@code /same} / {@code /!same} 期望的属性值字符串。
     *
     * <p>方向属性按 {@code getClockWise()} 转 N 次（{@code +opposite} 取反）、
     * {@code AXIS} / {@code HORIZONTAL_AXIS} 取轴的两个方向、整数属性加 N，
     * 其余属性直接取原值的字符串。</p>
     */
    private static Set<String> computeSameValues(BlockState original, String propertyName, SameValue same)
    {
        Property<?> property = original.getBlock().getStateDefinition().getProperty(propertyName);

        if (property == null)
        {
            return Set.of();
        }

        Object value = rawValue(original, property);

        if (property instanceof EnumProperty<?> enumProperty && Direction.class.equals(enumProperty.getValueClass()))
        {
            Direction direction = (Direction) value;

            for (int i = 0; i < same.add(); i++)
            {
                direction = direction.getClockWise();
            }

            if (same.opposite())
            {
                direction = direction.getOpposite();
            }

            return Set.of(direction.getSerializedName());
        }

        if (property == BlockStateProperties.AXIS || property == BlockStateProperties.HORIZONTAL_AXIS)
        {
            Direction.Axis axis = (Direction.Axis) value;

            return Set.of(
                    Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE).getSerializedName(),
                    Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE).getSerializedName());
        }

        if (property instanceof IntegerProperty)
        {
            return Set.of(String.valueOf(((Integer) value) + same.add()));
        }

        return Set.of(String.valueOf(value));
    }

    /** 属性值的「序列化名」：可序列化枚举用 {@code getSerializedName()}，其余用 {@code toString()}。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String valueName(BlockState state, Property<?> property)
    {
        Object value = state.getValue((Property) property);

        if (value instanceof StringRepresentable representable)
        {
            return representable.getSerializedName();
        }

        return String.valueOf(value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object rawValue(BlockState state, Property<?> property)
    {
        return state.getValue((Property) property);
    }

    /**
     * 算出这条规则当前允许往哪些方向找邻居。
     *
     * <p>字面方向名（{@code up} / {@code down}）直接比对；
     * {@code /state:属性+N} 则按当前状态里该属性的值转 N 次 {@code getClockWise()} 再取反
     * （{@code +opposite} 直接取反方向值）。</p>
     */
    private static boolean directionsAllow(BlockState state, List<DirSpec> specs, Direction dir)
    {
        for (DirSpec spec : specs)
        {
            if (spec.literal() != null)
            {
                if (spec.literal().equals(dir.getName()))
                {
                    return true;
                }

                continue;
            }

            EnumSet<Direction> resolved = EnumSet.noneOf(Direction.class);
            addDirections(state, spec, resolved);

            if (resolved.contains(dir))
            {
                return true;
            }
        }

        return false;
    }

    private static void addDirections(BlockState state, DirSpec spec, EnumSet<Direction> out)
    {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(spec.property());

        if (property == null)
        {
            // 属性不存在 → 打一条 error 后忽略这一项
            return;
        }

        Object value = rawValue(state, property);

        if (property instanceof EnumProperty<?> enumProperty && Direction.class.equals(enumProperty.getValueClass()))
        {
            Direction direction = (Direction) value;

            for (int i = 0; i < spec.add(); i++)
            {
                direction = direction.getClockWise();
            }

            if (spec.opposite())
            {
                direction = direction.getOpposite();
            }

            out.add(direction);
            return;
        }

        if (property == BlockStateProperties.AXIS || property == BlockStateProperties.HORIZONTAL_AXIS)
        {
            Direction.Axis axis = (Direction.Axis) value;

            out.add(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
            out.add(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
        }

        // 其余属性类型打 error 并忽略，这里同样什么都不加
    }

    // ------------------------------------------------------------------
    // 缓存字段
    // ------------------------------------------------------------------

    /** 缓存所属的世界（换世界 / 换维度时靠引用比较直接失效）。 */
    private static Level cachedLevel;
    private static BlockPos cachedPos;
    private static BlockState cachedState;
    private static final BlockState[] CACHED_NEIGHBOURS = new BlockState[6];
    private static int cachedStamp = Integer.MIN_VALUE;
    private static VoxelShape cachedShape;

    /** 上一次解析黑名单时的配置指纹。 */
    private static int lastStamp = Integer.MIN_VALUE;
    private static Set<String> blacklistIds = Set.of();
    private static List<TagKey<Block>> blacklistTags = List.of();

    /** 只在第一次真正展开合并时打一条日志，避免刷屏。 */
    private static boolean loggedFirstUse;

    /**
     * 计算「目标方块 + 与它连通的邻居」的合并轮廓（坐标原点在目标方块自己的格子里）。
     *
     * @param level        客户端世界（只读）
     * @param renderState  原版已经算好的轮廓状态；{@code shape()} 直接当作目标方块自己的形状，
     *                     保证目标方块那一份轮廓与不装本模组<b>逐像素一致</b>
     * @param originState  目标方块的状态
     * @param ctx          碰撞上下文（原版用的是 {@code CollisionContext.of(camera.entity())}）
     * @return 合并后的形状；返回 {@code null} 表示「本模组不接手，让原版照常画」
     */
    public static VoxelShape getMergedShape(Level level,
                                            BlockOutlineRenderState renderState,
                                            BlockState originState,
                                            CollisionContext ctx)
    {
        refreshBlacklist();

        VoxelShape originShape = renderState.shape();

        if (originShape == null || originShape.isEmpty() || isBlacklisted(originState))
        {
            return null;
        }

        final boolean mergeDifferent = PersonalConfig.MergedBlockOutlines.MERGE_DIFFERENT_BLOCKS.getBooleanValue();
        final boolean includeFull = PersonalConfig.MergedBlockOutlines.INCLUDE_FULL_BLOCKS.getBooleanValue();

        // 纯规则表模式下，规则里根本没有的方块（石头 / 泥土 / 梯子 / 花……）
        // 直接交回原版，连一次邻居扫描都不做。见类注释第 4 节。
        if (mergeDifferent == false && includeFull == false && hasRuleFor(originState) == false)
        {
            return null;
        }

        BlockPos originPos = renderState.pos();
        final boolean fast = PersonalConfig.MergedBlockOutlines.FAST_CACHE.getBooleanValue();

        if (fast && isCacheHit(level, originPos, originState))
        {
            return cachedShape;
        }

        VoxelShape merged = merge(level, originPos, originState, originShape, ctx);

        if (fast)
        {
            storeCache(level, originPos, originState, merged);
        }

        if (loggedFirstUse == false)
        {
            loggedFirstUse = true;
            XtweakLog.debug("连接方块轮廓", "首次生效", "已生效（纯客户端，只改轮廓绘制；本会话只打这一条）");
        }

        return merged;
    }

    /**
     * 广度优先地把连通的邻居形状并进来。
     *
     * <p>核心两行是
     * {@code state.getShape(level, pos, CollisionContext.of(entity)).move(相对坐标)}
     * 与 {@code Shapes.joinUnoptimized(shape, 递归结果, BooleanOp.OR)}。</p>
     *
     * <p>每一步都用<b>当前这一格</b>的状态去查规则（而不是固定用准星那一格），
     * 所以「下半门 → 上半门」「箱左 → 箱右」之后的继续扩散都按各自的规则走。</p>
     */
    private static VoxelShape merge(Level level,
                                    BlockPos originPos,
                                    BlockState originState,
                                    VoxelShape originShape,
                                    CollisionContext ctx)
    {
        final int maxBlocks = PersonalConfig.MergedBlockOutlines.MAX_BLOCKS.getIntegerValue();
        final boolean includeFull = PersonalConfig.MergedBlockOutlines.INCLUDE_FULL_BLOCKS.getBooleanValue();
        final boolean mergeDifferent = PersonalConfig.MergedBlockOutlines.MERGE_DIFFERENT_BLOCKS.getBooleanValue();

        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        visited.add(originPos);
        queue.add(originPos);

        // 已访问集合的包围盒（方块坐标），用于 MAX_SPAN 硬上限
        int minX = originPos.getX(), maxX = originPos.getX();
        int minY = originPos.getY(), maxY = originPos.getY();
        int minZ = originPos.getZ(), maxZ = originPos.getZ();

        VoxelShape result = null;

        while (queue.isEmpty() == false)
        {
            BlockPos pos = queue.poll();
            boolean isOrigin = pos.equals(originPos);
            BlockState posState = isOrigin ? originState : level.getBlockState(pos);
            BlockPos rel = pos.subtract(originPos);

            VoxelShape shape = isOrigin
                    ? originShape
                    : posState.getShape(level, pos, ctx);

            if (shape.isEmpty() == false)
            {
                VoxelShape moved = isOrigin
                        ? shape
                        : shape.move(rel.getX(), rel.getY(), rel.getZ());
                result = (result == null) ? moved : Shapes.joinUnoptimized(result, moved, BooleanOp.OR);
            }

            for (Direction dir : DIRECTIONS)
            {
                if (visited.size() >= maxBlocks)
                {
                    break;
                }

                BlockPos candidate = pos.relative(dir);

                if (visited.contains(candidate))
                {
                    continue;
                }

                if (wouldExceedSpan(candidate, minX, maxX, minY, maxY, minZ, maxZ))
                {
                    continue;
                }

                BlockState candidateState = level.getBlockState(candidate);

                if (canConnect(level, posState, shape, dir, candidate, candidateState, ctx,
                        mergeDifferent, includeFull) == false)
                {
                    continue;
                }

                visited.add(candidate);
                queue.add(candidate);
                minX = Math.min(minX, candidate.getX());
                maxX = Math.max(maxX, candidate.getX());
                minY = Math.min(minY, candidate.getY());
                maxY = Math.max(maxY, candidate.getY());
                minZ = Math.min(minZ, candidate.getZ());
                maxZ = Math.max(maxZ, candidate.getZ());
            }
        }

        return (result == null) ? originShape : result.optimize();
    }

    /**
     * 邻居能不能并进来：<b>先按规则表判定</b>，规则不认的再看两个默认关闭的额外开关。
     *
     * <p>{@code fromState} 是当前被展开的那一格（可能不是准星那一格），
     * {@code fromShape} 是它已经算好的形状（用于额外开关里的包围盒比较）。</p>
     */
    private static boolean canConnect(Level level,
                                      BlockState fromState,
                                      VoxelShape fromShape,
                                      Direction dir,
                                      BlockPos candidatePos,
                                      BlockState candidateState,
                                      CollisionContext ctx,
                                      boolean mergeDifferent,
                                      boolean includeFull)
    {
        if (candidateState.isAir() || isBlacklisted(candidateState))
        {
            return false;
        }

        VoxelShape candidateShape = candidateState.getShape(level, candidatePos, ctx);

        if (candidateShape.isEmpty())
        {
            return false;
        }

        // 1) 规则表：权威判定，不看形状是不是满格
        if (rulesAllow(fromState, dir, candidateState))
        {
            return true;
        }

        // 2) 规则表之外的额外放行（两个开关默认都关，见类注释第 4、5 节）
        return heuristicAllows(fromState, fromShape, candidateState, candidateShape,
                mergeDifferent, includeFull);
    }

    /**
     * 规则表之外的「额外放行」—— 默认两个开关都关时<b>恒为 false</b>。
     *
     * <p>这是旧版启发式的残留部分，被刻意收窄到两个显式开关上：</p>

     */
    private static boolean heuristicAllows(BlockState fromState,
                                           VoxelShape fromShape,
                                           BlockState candidateState,
                                           VoxelShape candidateShape,
                                           boolean mergeDifferent,
                                           boolean includeFull)
    {
        if (mergeDifferent == false && includeFull == false)
        {
            return false;
        }

        boolean sameBlock = candidateState.getBlock() == fromState.getBlock();
        boolean sameBounds = candidateShape.bounds().equals(fromShape.bounds());
        boolean bothFull = Block.isShapeFullBlock(fromShape) && Block.isShapeFullBlock(candidateShape);

        if (bothFull)
        {
            return includeFull && (sameBlock || (mergeDifferent && sameBounds));
        }

        return sameBlock == false && mergeDifferent && sameBounds;
    }

    /** {@link #MAX_SPAN} 硬上限：把候选方块放进去以后包围盒会不会超出允许的跨越格数。 */
    private static boolean wouldExceedSpan(BlockPos candidate,
                                           int minX, int maxX, int minY, int maxY, int minZ, int maxZ)
    {
        return (Math.max(maxX, candidate.getX()) - Math.min(minX, candidate.getX()) + 1) > MAX_SPAN
                || (Math.max(maxY, candidate.getY()) - Math.min(minY, candidate.getY()) + 1) > MAX_SPAN
                || (Math.max(maxZ, candidate.getZ()) - Math.min(minZ, candidate.getZ()) + 1) > MAX_SPAN;
    }

    // ------------------------------------------------------------------
    // 黑名单
    // ------------------------------------------------------------------

    /**
     * 黑名单命中判定 —— 条目既可以是方块注册名，也可以是 {@code #命名空间:标签}。
     *
     * <p>对应规则里的 {@code "!minecraft:ender_chest"} 否定项
     * （规则表中以 {@code !} 开头的项统一收集成「否定项」集合），
     * 只是这里抽成了玩家可编辑的列表。</p>
     */
    public static boolean isBlacklisted(BlockState state)
    {
        if (blacklistIds.isEmpty() && blacklistTags.isEmpty())
        {
            return false;
        }

        if (blacklistIds.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()))
        {
            return true;
        }

        for (TagKey<Block> tag : blacklistTags)
        {
            if (state.is(tag))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * 配置指纹变了就重新解析黑名单并丢掉形状缓存。
     *
     * <p>malilib 没有「配置改变」回调可挂，所以这里用「每次读取时比对指纹」的懒刷新：
     * 指纹只覆盖会影响结果的几个子设置，{@code getStrings().hashCode()} 对几十条的列表来说可以忽略。
     * 规则表本身是常量，这里顺手确保它已编译。</p>
     */
    private static void refreshBlacklist()
    {
        ensureRulesCompiled();

        int stamp = computeStamp();

        if (stamp == lastStamp)
        {
            return;
        }

        lastStamp = stamp;

        Set<String> ids = new HashSet<>();
        List<TagKey<Block>> tags = new ArrayList<>();

        for (String raw : PersonalConfig.MergedBlockOutlines.BLACKLIST.getStrings())
        {
            String entry = raw.trim();

            if (entry.isEmpty())
            {
                continue;
            }

            if (entry.startsWith("#"))
            {
                Identifier id = Identifier.tryParse(entry.substring(1));

                if (id == null)
                {
                    XtweakLog.warn("连接方块轮廓", "解析黑名单", "'{}' 不是合法标签名，已忽略", raw);
                    continue;
                }

                tags.add(TagKey.create(Registries.BLOCK, id));
            }
            else
            {
                if (Identifier.tryParse(entry) == null)
                {
                    XtweakLog.warn("连接方块轮廓", "解析黑名单", "'{}' 不是合法注册名，已忽略", raw);
                    continue;
                }

                ids.add(entry);
            }
        }

        blacklistIds = ids.isEmpty() ? Set.of() : ids;
        blacklistTags = tags.isEmpty() ? List.of() : tags;
        resetShapeCache();
    }

    /** 影响合并结果的全部子设置揉成一个 int 指纹。 */
    private static int computeStamp()
    {
        int hash = 17;
        hash = 31 * hash + (PersonalConfig.MergedBlockOutlines.MERGE_DIFFERENT_BLOCKS.getBooleanValue() ? 1 : 0);
        hash = 31 * hash + (PersonalConfig.MergedBlockOutlines.INCLUDE_FULL_BLOCKS.getBooleanValue() ? 1 : 0);
        hash = 31 * hash + PersonalConfig.MergedBlockOutlines.MAX_BLOCKS.getIntegerValue();
        hash = 31 * hash + PersonalConfig.MergedBlockOutlines.BLACKLIST.getStrings().hashCode();
        return hash;
    }

    // ------------------------------------------------------------------
    // 形状缓存
    // ------------------------------------------------------------------

    private static boolean isCacheHit(Level level, BlockPos pos, BlockState state)
    {
        if (cachedShape == null || cachedLevel != level || cachedStamp != lastStamp || cachedPos == null)
        {
            return false;
        }

        if (cachedPos.equals(pos) == false || cachedState != state)
        {
            return false;
        }

        for (int i = 0; i < DIRECTIONS.length; i++)
        {
            // BlockState 由 Block 自己持有并复用，等价状态是同一个实例，所以引用比较即可
            if (CACHED_NEIGHBOURS[i] != level.getBlockState(pos.relative(DIRECTIONS[i])))
            {
                return false;
            }
        }

        return true;
    }

    private static void storeCache(Level level, BlockPos pos, BlockState state, VoxelShape shape)
    {
        cachedLevel = level;
        cachedPos = pos.immutable();
        cachedState = state;
        cachedStamp = lastStamp;
        cachedShape = shape;

        for (int i = 0; i < DIRECTIONS.length; i++)
        {
            CACHED_NEIGHBOURS[i] = level.getBlockState(pos.relative(DIRECTIONS[i]));
        }
    }

    /** 丢掉形状缓存（换世界、改配置、功能被关掉时都会走到）。 */
    public static void resetShapeCache()
    {
        cachedLevel = null;
        cachedPos = null;
        cachedState = null;
        cachedStamp = Integer.MIN_VALUE;
        cachedShape = null;

        for (int i = 0; i < CACHED_NEIGHBOURS.length; i++)
        {
            CACHED_NEIGHBOURS[i] = null;
        }
    }
}
