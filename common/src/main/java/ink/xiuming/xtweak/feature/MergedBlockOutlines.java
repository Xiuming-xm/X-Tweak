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

public final class MergedBlockOutlines
{
    public static final int RULE_COUNT = 10;

    private static final int MAX_SPAN = 32;

    private static final Direction[] DIRECTIONS = Direction.values();


    private record Rule(String id,
                        List<String> blocks,
                        Map<String, List<String>> states,
                        List<String> directions,
                        List<String> connectingBlocks,
                        Map<String, List<String>> connectingStates)
    {
    }

    private static Rule rule(String id, List<String> blocks, List<String> directions, List<String> connectingBlocks)
    {
        return new Rule(id, blocks, Map.of(), directions, connectingBlocks, Map.of());
    }

    private static Rule rule(String id, List<String> blocks, Map<String, List<String>> states,
                             List<String> directions, List<String> connectingBlocks)
    {
        return new Rule(id, blocks, states, directions, connectingBlocks, Map.of());
    }

    private static Rule rule(String id, List<String> blocks, List<String> directions,
                             List<String> connectingBlocks, Map<String, List<String>> connectingStates)
    {
        return new Rule(id, blocks, Map.of(), directions, connectingBlocks, connectingStates);
    }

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

    private static final List<Rule> RULES = List.of(

            rule("mergedOutlines/bed_foot", l("#minecraft:beds"), one("part", "foot"),
                    l("/state:facing"), l("/same"),
                    Map.of("facing", l("/same"), "part", l("/!same"))),
            rule("mergedOutlines/bed_head", l("#minecraft:beds"), one("part", "head"),
                    l("/state:facing+opposite"), l("/same"),
                    Map.of("facing", l("/same"), "part", l("/!same"))),

            rule("mergedOutlines/chest_left",
                    l("minecraft:chest", "#c:chests", "!minecraft:ender_chest"),
                    one("type", "left"), l("/state:facing+1"), l("/same"),
                    Map.of("facing", l("/same"), "type", l("right"))),
            rule("mergedOutlines/chest_right",
                    l("minecraft:chest", "#c:chests", "!minecraft:ender_chest"),
                    one("type", "right"), l("/state:facing+3"), l("/same"),
                    Map.of("facing", l("/same"), "type", l("left"))),

            rule("mergedOutlines/door_lower", l("#minecraft:doors"), one("half", "lower"),
                    l("up"), l("/same"),
                    Map.of("half", l("/!same"), "open", l("/same"), "hinge", l("/same"))),
            rule("mergedOutlines/door_upper", l("#minecraft:doors"), one("half", "upper"),
                    l("down"), l("/same"),
                    Map.of("half", l("/!same"), "open", l("/same"), "hinge", l("/same"))),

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

            rule("mergedOutlines/piston_base", l("minecraft:piston", "minecraft:sticky_piston"),
                    one("extended", "true"), l("/state:facing"), l("minecraft:piston_head"),
                    Map.of("facing", l("/same"))),
            rule("mergedOutlines/piston_head", l("minecraft:piston_head"),
                    l("/state:facing+opposite"), l("minecraft:piston", "minecraft:sticky_piston"),
                    Map.of("facing", l("/same"), "extended", l("true")))
    );

    static
    {
        if (RULES.size() != RULE_COUNT)
        {
            XtweakLog.error("连接方块轮廓", "自查",
                    "规则表实际有 {} 条，但 RULE_COUNT 写的是 {} —— 请同步修正（只影响注释与这条日志）",
                    RULES.size(), RULE_COUNT);
        }
    }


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

    private record SameValue(boolean negated, int add, boolean opposite)
    {
    }

    private record StateSpec(String property, Set<String> literals, List<SameValue> sames)
    {
    }

    private record DirSpec(String literal, String property, int add, boolean opposite)
    {
        static final String STATE_PREFIX = "/state:";
    }

    private record CompiledRule(String id,
                                List<Entry> blocks,
                                List<StateSpec> states,
                                List<DirSpec> directions,
                                List<Entry> connectingBlocks,
                                List<StateSpec> connectingStates,
                                Set<Block> quickBlocks)
    {
    }

    private static List<CompiledRule> compiledRules;

    private MergedBlockOutlines()
    {
    }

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
            }
            else
            {
                Identifier id = Identifier.tryParse(body);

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

    private static boolean stateMatches(StateSpec spec, BlockState checking, BlockState original)
    {
        Property<?> property = checking.getBlock().getStateDefinition().getProperty(spec.property());

        if (property == null)
        {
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

    }


    private static Level cachedLevel;
    private static BlockPos cachedPos;
    private static BlockState cachedState;
    private static final BlockState[] CACHED_NEIGHBOURS = new BlockState[6];
    private static int cachedStamp = Integer.MIN_VALUE;
    private static VoxelShape cachedShape;

    private static int lastStamp = Integer.MIN_VALUE;
    private static Set<String> blacklistIds = Set.of();
    private static List<TagKey<Block>> blacklistTags = List.of();

    private static boolean loggedFirstUse;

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

        if (rulesAllow(fromState, dir, candidateState))
        {
            return true;
        }

        return heuristicAllows(fromState, fromShape, candidateState, candidateShape,
                mergeDifferent, includeFull);
    }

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

    private static boolean wouldExceedSpan(BlockPos candidate,
                                           int minX, int maxX, int minY, int maxY, int minZ, int maxZ)
    {
        return (Math.max(maxX, candidate.getX()) - Math.min(minX, candidate.getX()) + 1) > MAX_SPAN
                || (Math.max(maxY, candidate.getY()) - Math.min(minY, candidate.getY()) + 1) > MAX_SPAN
                || (Math.max(maxZ, candidate.getZ()) - Math.min(minZ, candidate.getZ()) + 1) > MAX_SPAN;
    }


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

    private static int computeStamp()
    {
        int hash = 17;
        hash = 31 * hash + (PersonalConfig.MergedBlockOutlines.MERGE_DIFFERENT_BLOCKS.getBooleanValue() ? 1 : 0);
        hash = 31 * hash + (PersonalConfig.MergedBlockOutlines.INCLUDE_FULL_BLOCKS.getBooleanValue() ? 1 : 0);
        hash = 31 * hash + PersonalConfig.MergedBlockOutlines.MAX_BLOCKS.getIntegerValue();
        hash = 31 * hash + PersonalConfig.MergedBlockOutlines.BLACKLIST.getStrings().hashCode();
        return hash;
    }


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
