package ink.xiuming.xtweak.feature;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 额外攀爬 —— 贴着方块时像爬梯子一样往上爬。
 *
 * <p>由 {@code LocalPlayerTickMixin} 在 {@code LocalPlayer.tick()} 的 TAIL 处驱动：此刻本 tick 的
 * {@code aiStep() → travel() → move()} 已经跑完，这里写下的 y 速度会被<b>下一 tick</b> 的
 * {@code travelInAir} 使用（先扣重力再乘 0.98 阻尼，然后 {@code move()}）。每 tick 三步：</p>
 *
 * <pre>
 * if (player.horizontalCollision == false) return;          // 贴墙判定
 * Vec3 delta = player.getDeltaMovement();
 * if (delta.y >= speed) return;                             // 不顶掉跳跃 / 上升气泡
 * player.setDeltaMovement(delta.x, speed, delta.z);         // x/z 原样保留，只顶 y
 * </pre>
 *
 * <p>javap 已核的官方映射名：{@code Entity.horizontalCollision} 是
 * {@code public boolean horizontalCollision}（{@code field_5976}）、
 * {@code getDeltaMovement()} = {@code method_18798}、
 * {@code setDeltaMovement(double,double,double)} = {@code method_18800}。</p>
 *
 * <p><b>两种判定模式</b>（见 {@code PersonalConfig.ExtraClimbable}）：默认只对 {@code BLOCKS}
 * 里列出的注册名生效；打开 {@code ALL_TYPES} 后任何挡得住玩家的方块都算，白名单整行不再参与判定；
 * {@code ALL_TYPES} 下的 {@code JUMP_TO_CLIMB} 再把“贴墙就自动爬”改成“贴墙按住跳跃键才爬”。</p>
 *
 * <p><b>贴墙判定为什么要自己采样</b>：{@code horizontalCollision} 只在 {@code Entity.move()}
 * 里被写成 {@code true}，它只说明“水平方向被挡了”，<b>不告诉你是被谁挡的</b>。
 * 所以这里对玩家碰撞箱做一次水平外扩采样：</p>
 * <ol>
 *   <li>取玩家 AABB 水平外扩 {@value #PROBE_INFLATE} 格（竖直方向不外扩，
 *       这样“脚下的地板顶面”只会与探针<b>相切</b>而不会被判成相交）；</li>
 *   <li>枚举这个盒覆盖到的方块坐标（站立玩家典型 2×2×2 = 8 次 {@code Level.getBlockState}，
 *       最差 3×3×2 = 18 次，全是调色板查表）；</li>
 *   <li>只对“注册名在白名单里”的方块再算一次碰撞箱，并与探针做严格 AABB 相交测试
 *       （{@code getCollisionShape} + {@code VoxelShape.bounds()}）。</li>
 * </ol>
 * <p>代价：只在 {@code horizontalCollision} 为真（真的贴着东西）时发生，且碰撞箱那一步被白名单
 * 短路，正常 tick 是 0 次；最坏情况每 tick 十几次查表和 0~几次形状查询，可以忽略。
 * 打开「全类型攀爬」后整个采样步骤都不执行（第三步恒真），代价比白名单模式更低。</p>
 *
 * <p><b>代价背后的两条设计取舍</b>：</p>
 * <ol>
 *   <li>要求方块有碰撞箱。藤蔓（{@code minecraft:vine}）、发光地衣这类<b>没有碰撞箱</b>的方块
 *       永远挡不住玩家，也就永远不会被 {@code horizontalCollision} 命中 —— 把它们写进白名单无效。
 *       本功能定位是“爬那些挡得住你、但原版不让你爬的东西”（铁链、末地烛、栅栏、铁栏杆……）。</li>
 *   <li>“竖直相连的栅栏类方块”按<b>方块类型</b>整列匹配：白名单比对的是
 *       {@code BuiltInRegistries.BLOCK.getKey(state.getBlock())}，即注册名（方块 ID），
 *       而不是方块状态。铁链的 {@code axis} 属性（竖直 / 东西 / 南北）共享同一个注册名，
 *       所以<b>一个 {@code minecraft:iron_chain} 就能覆盖整列竖直相连的铁链</b>；
 *       木栅栏、铁栏杆等同理（它们的连接形状都只是同一 ID 的不同 blockstate）。
 *       只有“靠不同方块 ID 拼出来的竖列”（例如铁链 + 灯笼、滴水石锥）才需要逐个填。</li>
 * </ol>
 *
 * <p><b>绝不改 {@code BlockTags.CLIMBABLE}</b>：那是数据包级别的东西，客户端改了服务端不认，
 * 还会让本地 {@code LivingEntity.onClimbable()} 与服务端理解不一致。这里只在本地 tick 里用白名单。</p>
 *
 * <p><b>1.21.11 起默认列表里的铁链叫 {@code minecraft:iron_chain}</b>：javap {@code Blocks} 的
 * {@code &lt;clinit&gt;} 里只有 {@code String iron_chain} / {@code String copper_chain}
 * （另有 {@code exposed_/weathered_/oxidized_copper_chain}），旧名 {@code minecraft:chain} 已不存在，
 * 所以默认值写 {@code iron_chain}（填错的名字会被忽略并在日志里提醒一次）。</p>
 *
 * <p><b>纯客户端</b>：只改本地 {@code deltaMovement}，不发包；服务端不模拟玩家物理，
 * 只做位置合法性校验，所以 0.2~0.3 格/tick 的贴墙上爬在容差内。</p>
 *
 * <p><b>「长按跳跃攀爬」为什么读物理按键状态</b>：这里 {@code KeyMapping.isDown()} 拿的是键盘/鼠标上那个键的真实状态，
 * 而原版的「自动跳跃」是在 {@code LocalPlayer.tick()} 中途调 {@code ClientInput.makeJump()}
 * <b>合成</b>一份 {@code keyPresses.jump = true} 的输入（只改输入对象，不碰物理按键）。
 * 因此自动跳跃不会让玩家爬墙：撞墙自动起跳那一下只给了一次原版 0.42 的上升，没有持续攀爬。</p>
 */
public final class ExtraClimbable
{
    /** 探针水平外扩距离（格）：玩家碰撞箱宽 0.6，外扩 0.1 足以跨到相邻方块。 */
    private static final double PROBE_INFLATE = 0.1D;

    private static final double EPSILON = 1.0E-4D;

    /** 硬上限（与配置 max 一致，防手工改大的 JSON）。 */
    private static final double MAX_CLIMB_SPEED = 0.5D;

    /** 复用的可变坐标，避免每 tick 分配（只在客户端线程用）。 */
    private static final BlockPos.MutableBlockPos MUTABLE_POS = new BlockPos.MutableBlockPos();

    /** 上一次解析白名单时的原始字符串列表，用于判断“列表变了没有”。 */
    private static List<String> cachedNames = ImmutableList.of();

    /** 解析结果缓存 —— 只有列表内容变化时才重新解析。 */
    private static Set<Block> cachedBlocks = ImmutableSet.of();

    private ExtraClimbable()
    {
    }

    /**
     * 每个客户端玩家 tick 调一次（由 {@code LocalPlayerTickMixin} 在 {@code LocalPlayer.tick()} 的
     * TAIL 处驱动）。这个位置与常见的 {@code TickEvent.Post} 等价：玩家 {@code aiStep()} 里的
     * {@code travel()->move()} 已经跑完，这里写下的 y 速度会被<b>下一 tick</b> 的
     * {@code travelInAir} 使用（先扣重力再乘 0.98 阻尼，然后 {@code move()}）。
     */
    public static void onClientTick()
    {
        if (XTweakConfigs.Features.EXTRA_CLIMBABLE.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null || canClimb(player) == false)
        {
            return;
        }

        // 第一步：只有贴墙才有意义
        if (player.horizontalCollision == false)
        {
            return;
        }

        double speed = Mth.clamp(PersonalConfig.ExtraClimbable.SPEED.getDoubleValue(), 0.0D, MAX_CLIMB_SPEED);
        Vec3 delta = player.getDeltaMovement();

        // 第二步：已经在上升（跳跃 / 上升气泡 / 鞘翅）就不要插手
        if (delta.y >= speed)
        {
            return;
        }

        boolean allTypes = PersonalConfig.ExtraClimbable.ALL_TYPES.getBooleanValue();

        // 第三步：挡着你的必须是可攀爬方块。全类型攀爬下这一步恒真
        // —— 贴墙本身就说明有方块挡着，不需要再采样。
        if (allTypes == false && hugsWhitelistedBlock(player) == false)
        {
            return;
        }

        // 第四步：全类型攀爬下才可能要求“主动按跳跃”。
        // 白名单模式下保持原有行为：贴墙走路就自动上升。
        if (allTypes && PersonalConfig.ExtraClimbable.JUMP_TO_CLIMB.getBooleanValue()
                && isJumpKeyDown(minecraft) == false)
        {
            return;
        }

        // 第五步：x/z 原样保留，只把 y 顶到设定值
        player.setDeltaMovement(delta.x, speed, delta.z);
    }

    /**
     * 跳跃键当前是否按着。
     *
     * <p>读原版按键状态 {@code KeyMapping.isDown()}（javap 已核：
     * {@code public boolean isDown()}，intermediary {@code method_1434}）。只<b>读</b>状态、
     * 不消费点击，所以不影响原版起跳：贴墙按住跳跃时，原版的 {@code jumpFromGround} 会先给出
     * 0.42 的起跳速度，上面第二步看到 {@code delta.y >= speed} 就直接让路，本功能不覆盖它；
     * 上升被重力吃掉以后（仍在按着跳跃键）才由本功能接手继续往上顶。</p>
     */
    private static boolean isJumpKeyDown(Minecraft minecraft)
    {
        return minecraft.options != null && minecraft.options.keyJump.isDown();
    }

    /**
     * 不该“贴墙上升”的几种状态。
     *
     * <p>注意最后一条：如果脚下/身上本来就是原版可攀爬方块（{@code onClimbable()} 为真），
     * 这条路径就交给「攀爬加速」去处理 —— 两条路径不写成一个 if，避免同一 tick 里互相覆盖。</p>
     */
    private static boolean canClimb(LocalPlayer player)
    {
        if (player.isSpectator() || player.getAbilities().flying || player.isFallFlying() || player.isPassenger())
        {
            return false;
        }

        return player.onClimbable() == false;
    }

    /**
     * 玩家周围有没有“挡得住他”的可攀爬方块。
     *
     * <p>只在白名单模式下调用；打开「全类型攀爬」后 {@code onClientTick} 整个跳过这一步
     * （贴墙本身就说明有方块挡着，任何方块都算数）。</p>
     *
     * <p>采样详见类 javadoc：探针 = 玩家 AABB 水平外扩 {@value #PROBE_INFLATE} 格（竖直不外扩），
     * 逐方块先比注册名（白名单短路），再比碰撞箱与探针是否严格相交。</p>
     */
    private static boolean hugsWhitelistedBlock(LocalPlayer player)
    {
        Set<Block> whitelist = whitelist();

        if (whitelist.isEmpty())
        {
            return false;
        }

        AABB probe = player.getBoundingBox().inflate(PROBE_INFLATE, 0.0D, PROBE_INFLATE);
        Level level = player.level();

        int minX = Mth.floor(probe.minX);
        int maxX = Mth.floor(probe.maxX);
        int minY = Mth.floor(probe.minY);
        int maxY = Mth.floor(probe.maxY);
        int minZ = Mth.floor(probe.minZ);
        int maxZ = Mth.floor(probe.maxZ);

        for (int y = minY; y <= maxY; y++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    BlockPos pos = MUTABLE_POS.set(x, y, z);
                    BlockState state = level.getBlockState(pos);

                    if (state.isAir() || whitelist.contains(state.getBlock()) == false)
                    {
                        continue;
                    }

                    if (touches(state, level, pos, probe))
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * 该方块的实际碰撞箱是否与探针严格相交。
     *
     * <p>“严格”很关键：玩家站在实心方块上时探针底面正好是该方块顶面，
     * 相切不算相交 —— 于是脚下的地板会被正确排除，只有真的在旁边挡住你的方块才算“贴着”。</p>
     */
    private static boolean touches(BlockState state, Level level, BlockPos pos, AABB probe)
    {
        VoxelShape shape = state.getCollisionShape(level, pos);

        if (shape.isEmpty())
        {
            // 没有碰撞箱的方块（藤蔓 / 发光地衣）挡不住玩家，也就不算“贴着”
            return false;
        }

        AABB box = shape.bounds();

        return probe.minX < box.maxX + pos.getX() && probe.maxX > box.minX + pos.getX()
                && probe.minY < box.maxY + pos.getY() && probe.maxY > box.minY + pos.getY()
                && probe.minZ < box.maxZ + pos.getZ() && probe.maxZ > box.minZ + pos.getZ();
    }

    /**
     * 解析并缓存白名单（{@code ConfigStringList} 里存注册名）。
     *
     * <p>用 {@code Registry.getKey(Block)} 的反面 —— {@code getOptional(Identifier)} 做注册名到方块的解析，
     * 这样列表里写的是与版本无关的注册名。1.21.11 官方映射里 {@code ResourceLocation} 已改名为
     * {@link Identifier}（javap：{@code net/minecraft/resources/Identifier.class}，
     * {@code Identifier.tryParse(String)}），不要沿用旧教程里的 {@code new ResourceLocation(...)}。</p>
     *
     * <p>只有列表内容和上次不同才重新解析，解析失败（不是合法注册名 / 该 ID 不存在）时
     * 打一条 warn 并跳过，不会每 tick 刷屏。</p>
     */
    private static Set<Block> whitelist()
    {
        List<String> names = PersonalConfig.ExtraClimbable.getEffectiveBlockList();

        if (names.equals(cachedNames))
        {
            return cachedBlocks;
        }

        ImmutableSet.Builder<Block> builder = ImmutableSet.builder();

        for (String raw : names)
        {
            String name = raw.trim();
            Identifier id = name.isEmpty() ? null : Identifier.tryParse(name);

            if (id == null)
            {
                XtweakLog.warn("额外攀爬", "解析方块白名单", "有一项不是合法注册名，已忽略: '{}'", raw);
                continue;
            }

            Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);

            if (block.isPresent())
            {
                builder.add(block.get());
            }
            else
            {
                // 例如把 1.21.11 之前的 minecraft:chain 填进来（现在叫 iron_chain）
                XtweakLog.warn("额外攀爬", "解析方块白名单", "'{}' 在当前版本不存在，已忽略", name);
            }
        }

        cachedNames = ImmutableList.copyOf(names);
        cachedBlocks = builder.build();

        return cachedBlocks;
    }
}
