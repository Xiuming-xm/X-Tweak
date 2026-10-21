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

/**
 * 阻止破坏未成熟的作物（需求 #20）—— 纯客户端。
 *
 * <h2>1. 本实现的判定</h2>
 *
 * <p>目标版本是 <b>MC 1.21.11 + Java 21 + Mojang 官方映射</b>。
 * 判定要点：</p>
 *
 * <pre>
 * 若方块是 CropBlock：读 getAge() / getMaxAge()
 *      age &lt; maxAge ⇒ 拦掉这次破坏（未成熟）
 * 若方块是 NetherWartBlock：读 NetherWartBlock.AGE（它没有 getMaxAge()，用静态常量）
 *      age &lt; NetherWartBlock.MAX_AGE ⇒ 拦掉
 * 若方块是 StemBlock：永远拦（StemBlock 结出果实后会变成 AttachedStemBlock）
 * </pre>
 *
 * <p>拦截完全靠「在破坏入口返回失败 / 直接取消」这一条路。X-Tweak 的 common 子项目没有
 * Architectury，于是本实现把「拦在别人之前」这件事换成纯 Mixin
 * （见 {@link ink.xiuming.xtweak.mixin.CropBreakGuardMixin}）：
 * 在 {@code MultiPlayerGameMode} 的两个破坏入口的 HEAD 直接取消，
 * <b>不发 {@code ServerboundPlayerActionPacket}</b>，等价于返回 FAIL。</p>
 *
 * <h2>2. 1.21.11 里「未成熟」怎么判定（javap 逐个确认，全部是 class）</h2>
 *
 * <p>目标 jar：{@code .gradle\loom-cache\minecraftMaven\net\minecraft\minecraft-merged-3e23b60c67\
 * 1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\...jar}，
 * 命令 {@code javap -p -classpath <jar> net.minecraft.world.level.block.<X>}。</p>
 *
 * <ul>
 *   <li>{@link CropBlock}（{@code public class ... extends VegetationBlock}）——
 *       有 {@code public int getAge(BlockState)} / {@code public int getMaxAge()} /
 *       {@code public final boolean isMaxAge(BlockState)} 与 {@code public static final int MAX_AGE}。
 *       1.21.11 的 {@code Blocks} 里属于这一支的是小麦 / 胡萝卜 / 马铃薯 / 甜菜，
 *       <b>外加 {@code TorchflowerCropBlock}（{@code extends CropBlock}）</b>，
 *       所以用 {@code instanceof CropBlock} 一次全覆盖，不需要单列火把花。</li>
 *   
 *   <li>{@link NetherWartBlock}（{@code extends VegetationBlock}）—— 下界疣。
 *       javap 同样只有 {@code MAX_AGE} 与 {@code AGE}，没有 getter。</li>
 *   
 *   
 *   <li>{@link SweetBerryBushBlock}（{@code extends VegetationBlock}）—— 甜浆果丛。
 *       有 {@code MAX_AGE} 与 {@code AGE}。它严格说不是「作物」而是可多次采摘的灌木，
 *       但 age 0（刚种下）破坏只掉 1 个甜浆果、age 1 起才慢慢有产出，语义与「未成熟」一致，
 *       一并纳入（这也是「以 1.21.11 实际存在的类型为准」的取舍：所有原版带 {@code AGE} 的种植类方块都在表内）。</li>
 * </ul>
 *
 * <p><b>明确不纳入</b>：{@link AttachedStemBlock}（南瓜 / 西瓜茎结果后的形态，
 * javap 实测它<b>没有</b> {@code AGE}，只有 {@code FACING} 与三个 {@code ResourceKey}，
 * 破坏它就是普通破坏，没有「未成熟」这一说）；{@code BushBlock}/{@code VegetationBlock}
 * 这类没有 {@code AGE} 的父类（否则会误伤树苗 / 草丛 / 干草块这类玩家经常主动清理的方块）；
 * 也不要按「有没有 {@code AGE} 属性」做通用判定 —— 那样会把海龟蛋、海鞘、试验刷怪笼等
 * 一起卷进来，超出本需求的范围。</p>
 *
 * <h2>3. 拦截点（为什么是这两个方法）</h2>
 *
 * <p>{@code javap -p -c net.minecraft.client.multiplayer.MultiPlayerGameMode} 实测：</p>
 *
 * <pre>
 * public boolean startDestroyBlock(BlockPos, Direction);
 *     // 112: startPrediction(level, predict)   ← 这里发出 START_DESTROY_BLOCK
 *     // 139-151: 非创造模式且 isDestroying 且 sameDestroyTarget ⇒ 直接 return true（不重发）
 *     // 154-209: 中止旧目标（ABORT_DESTROY_BLOCK）后继续走 212 的 startPrediction
 *     // 46-59:  创造模式（Abilities.instabuild）分支 —— 同样是 startPrediction，一碰就碎
 * public boolean continueDestroyBlock(BlockPos, Direction);
 *     // 23-36: 创造模式分支：置 destroyDelay=5 后 startPrediction 并 return true（连点即碎）
 *     // 133-138: sameDestroyTarget(pos) 为假 ⇒ 转到 403 调 startDestroyBlock(pos, dir)
 *     // 167-311: 普通进度累加、播放打击音、进度满时 startPrediction（STOP_DESTROY_BLOCK）
 * </pre>
 *
 * <p>也就是说：<b>这两个方法就是「客户端破坏方块」的全部入口</b>
 * （{@code Minecraft.startAttack()} 调 {@code startDestroyBlock}、
 * {@code Minecraft.continueAttack(boolean)} 调 {@code continueDestroyBlock}，
 * 两个调用点都在同一个类里各出现 1 次，javap {@code Minecraft.txt:3825} 与 {@code :3972}）。
 * 在它们的 HEAD 取消掉，就同时封住了：</p>
 *
 * <ol>
 *   <li>生存模式下第一次按下左键（{@code startDestroyBlock}）；</li>
 *   <li>按住不放时每 tick 的挖掘推进与最终破坏（{@code continueDestroyBlock}）；</li>
 *   <li><b>创造模式的一碰就碎</b>（两条 {@code instabuild} 分支都在被取消的方法体里，
 *       取消后连 {@code level.setBlock} 的客户端预测都不会发生）。</li>
 * </ol>
 *
 * <p>返回 {@code true} 是刻意的：{@code Minecraft.continueAttack} 的字节码是
 * 「{@code continueDestroyBlock} 返回 true 才调 {@code ClientLevel.addBreakingBlockEffect}
 * 与 {@code player.swing(MAIN_HAND)}」（{@code Minecraft.txt:119-140}）。
 * 返回 false 会让「原版没做任何事」，于是同一个 tick 里还有别的路径可能再摸一次这个方块；
 * 返回 true 相当于「已处理，别人不用管」，是最干净的取消语义。</p>
 *
 * <h2>4. 服务端影响（诚实说明）</h2>
 *
 * <p><b>这个功能只是「客户端根本不发包」</b>：被拦下时不会有
 * {@code ServerboundPlayerActionPacket(START_DESTROY_BLOCK/STOP_DESTROY_BLOCK)} 离开本机，
 * 所以服务端<b>看不到</b>这次破坏，也就谈不上「服务端拒绝」——它压根不知道你想破坏。
 * 客户端本地同样不会改方块（{@code MultiPlayerGameMode} 不自己改方块，
 * 生存模式要等服务端回 {@code ClientboundBlockUpdatePacket}，
 * 创造模式那两个 {@code instabuild} 分支也是走 {@code startPrediction} 发包请求）。
 * 因此<b>两边状态一致，不会出现幽灵方块或回弹</b>。</p>
 *
 * <p>反过来说也成立：如果一个服务端插件 / 反作弊允许「客户端发包但服务端拒绝」，
 * 本功能处在更前面的一层，与它没有交互。唯一的实际影响是
 * <b>别的模组如果也注入 {@code startDestroyBlock}/{@code continueDestroyBlock} 的 HEAD</b>
 * （例如自动收割类），会看到本功能先取消 —— 这是预期行为（玩家显式打开了这个开关）。</p>
 *
 * <h2>5. 边界情况</h2>
 *
 * <ul>
 *   
 *   <li><b>成熟 / 非作物方块完全不受影响</b>：{@link #isImmatureCrop} 先做 {@code instanceof} 再做 age 比较，
 *       任何一条不成立都返回 false ⇒ 两个 mixin 原样放行，行为与不装本模组逐字节一致。</li>
 *   
 *   <li><b>创造模式</b>：一起拦（见上面第 3 节的第 3 条）。想「创造模式随便拆」的玩家
 *       可以潜行绕过，或者临时关掉总开关。</li>
 *   <li><b>客户端玩家 / 世界为空</b>：{@link #shouldBlock} 直接返回 false（放行），
 *       不会因为还没进世界就 NPE。</li>
 *   <li><b>提示信息</b>：默认关；打开后走<b>动作栏</b>
 *       （{@code LocalPlayer.displayClientMessage(Component, boolean)} 的第二个参数
 *       {@code true} = {@code overlay}），并且做了 tick 节流
 *       （{@link #MESSAGE_COOLDOWN_TICKS}），按住左键不会刷屏。
 *       节流用「两次提示之间的 tick 差」，{@code Minecraft.getInstance().player.tickCount}
 *       在客户端玩家为空时不会被读到（前面已经判过 null）。</li>
 *   
 * </ul>
 *
 * <h2>6. 纯客户端 / 注册位置</h2>
 *
 * <p>本类是 {@code feature/} 包下的<b>普通工具类</b>（不是 mixin），
 * 与 {@code mixin/} 包的 mixin 严格分开（硬约束第 1 条）：
 * {@code ink.xiuming.xtweak.mixin} 包里只有 {@link ink.xiuming.xtweak.mixin.CropBreakGuardMixin}
 * 那一个真正的 mixin 类，本类放在 {@code feature/} 下，不会被 Mixin 的类加载器接管。
 * 只读客户端世界与客户端玩家自己的状态，不发包、不改方块、不改注册表。</p>
 */
public final class CropBreakGuard
{
    /**
     * 提示节流：两次动作栏提示之间至少要间隔这么多 <b>tick</b>（20 tick = 1 秒）。
     *
     * <p>按住左键不放时 {@code continueDestroyBlock} 每 tick 都会被调一次，
     * 不节流会把动作栏刷成走马灯，所以这里按「上一次提示时的 {@code player.tickCount}」做间隔判定。</p>
     */
    private static final int MESSAGE_COOLDOWN_TICKS = 20;

    /**
     * 动作栏提示的语言键。
     *
     * <p>写死在代码里而不是做成第四个配置项：本需求只要求「提示默认关」，
     * 文案本身没有可调空间。中英两份见
     * {@code assets/xtweak/lang/zh_cn.json} 与 {@code en_us.json}。</p>
     */
    private static final String MESSAGE_KEY = "xtweak.message.immatureCrop";

    /** 上一次播报「破坏被拦下」时的客户端 tick（-1 = 还没播报过）。 */
    private static int lastMessageTick = Integer.MIN_VALUE;

    /** 只播报一次「本功能生效过」：日志走 {@link FeatureGuard} 的同一套首次执行记录。 */
    private static final String FEATURE_ID = "cropBreakGuardBreaking";

    private CropBreakGuard()
    {
    }

    // ==================================================================
    // 一、判定
    // ==================================================================

    /**
     * 这个方块状态是不是「未成熟的作物」。
     *
     * <p>被两个 mixin 注入点共用，<b>只判定方块本身</b>，不看配置、不看玩家
     * （配置与潜行绕过在 {@link #shouldBlock} 里判）—— 这样别的地方想复用这个判定
     * （例如以后想做「收割前先提醒」）可以直接调它。</p>
     *
     * @param state 要判定的方块状态（调用方保证非 null）
     * @return true = 未成熟，应当阻止破坏
     */
    public static boolean isImmatureCrop(BlockState state)
    {
        Block block = state.getBlock();

        // ---- 作物：小麦 / 胡萝卜 / 马铃薯 / 甜菜 / 火把花（TorchflowerCropBlock extends CropBlock）----
        // 用 CropBlock 自己的 getAge/getMaxAge，而不是硬编码 MAX_AGE：
        // 子类（如火把花）会把 getAgeProperty() 换成别的区间，硬编码会误判。
        if (block instanceof CropBlock crop)
        {
            return crop.getAge(state) < crop.getMaxAge();
        }

        // ---- 下界疣：javap 实测没有 getAge/getMaxAge，读静态 AGE 属性 + MAX_AGE 常量 ----
        if (block instanceof NetherWartBlock)
        {
            return ageOf(state, NetherWartBlock.AGE, NetherWartBlock.MAX_AGE);
        }

        // ---- 可可豆 ----
        if (block instanceof CocoaBlock)
        {
            return ageOf(state, CocoaBlock.AGE, CocoaBlock.MAX_AGE);
        }

        // ---- 南瓜 / 西瓜茎：同样只有静态 AGE 与 MAX_AGE ----
        if (block instanceof StemBlock)
        {
            return ageOf(state, StemBlock.AGE, StemBlock.MAX_AGE);
        }

        // ---- 瓶子草：成熟判定是 private（不可调），只做保守的 age < MAX_AGE ----
        if (block instanceof PitcherCropBlock)
        {
            return ageOf(state, PitcherCropBlock.AGE, PitcherCropBlock.MAX_AGE);
        }

        // ---- 甜浆果丛 ----
        if (block instanceof SweetBerryBushBlock)
        {
            return ageOf(state, SweetBerryBushBlock.AGE, SweetBerryBushBlock.MAX_AGE);
        }

        // 不是上面任何一支 ⇒ 非作物，放行
        return false;
    }

    /**
     * 读一个 {@code IntegerProperty} 的当前 age 并与最大 age 比较。
     *
     * <p>用 {@code StateHolder.getValueOrElse(Property, T)}（javap 实测存在：
     * {@code public <T extends Comparable<T>> T getValueOrElse(Property<T>, T)}）
     * 而不是 {@code getValue}：属性不在状态的属性表里时 {@code getValue} 会抛
     * {@link IllegalArgumentException}，而 {@code getValueOrElse} 只会返回兜底值。
     * 原版正常构造出的状态一定含该属性，但数据包 / 其它模组替换过的
     * {@code BlockState}（尤其是带 {@code MapCodec} 的自定义方块）可能不含。</p>
     *
     * <p>外面再套一层 {@code try/catch}：本工程已经被「运行期异常冒到主循环」坑过多次
     * （见 {@link FeatureGuard} 的类注释），所以判定路径上宁可放行也不能抛。</p>
     *
     * @return true = age 小于 maxAge（未成熟）；属性缺失或异常时返回 false（放行）
     */
    private static boolean ageOf(BlockState state, IntegerProperty property, int maxAge)
    {
        try
        {
            int age = state.getValueOrElse(property, maxAge);

            return age < maxAge;
        }
        catch (RuntimeException ignored)
        {
            // 属性读取失败：当作「不是未成熟作物」放行，绝不因为判定失败而拦住玩家
            return false;
        }
    }

    // ==================================================================
    // 二、给 mixin 用的入口
    // ==================================================================

    /**
     * 是否应该拦下这次破坏（供两个 {@code @Inject} 调用）。
     *
     * <p>顺序：<b>先看本模组自主动作凭证，再看总开关，再看潜行绕过</b>，
     * 最后才做方块判定（避免配置关着时还去读方块状态）。</p>
     *
     * <p>故意做成「纯函数 + 一个副作用在 {@link #onBlocked}」两段式：
     * 判定失败（抛异常）时 {@link FeatureGuard#call} 会返回兜底值 false，
     * 于是这次破坏照常进行 —— 宁可不生效，也不能把玩家卡住。</p>
     *
     * @param state 客户端世界在 {@code pos} 处的方块状态
     * @return true = 取消这次破坏（mixin 会 {@code ci.cancel()} 且 {@code setReturnValue(true)}）
     */
    public static boolean shouldBlock(BlockState state)
    {
        // 本模组自己发起的破坏（例如活塞强制破坏要挖掉活塞）：凭证放行，绝不拦截。
        // 必须放在「功能开关」判断之前 —— 无论本功能开没开，都不该拦自家动作；
        // 否则会出现「关掉本功能活塞才能用」的怪现象。
        if (SelfActionGuard.isOwned())
        {
            return false;
        }

        if (XTweakConfigs.Features.BLOCK_IMMATURE_CROP_BREAKING.getBooleanValue() == false)
        {
            return false;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        // 还没进世界（主菜单 / 断开连接中）：一律放行
        if (player == null)
        {
            return false;
        }

        // 潜行绕过（默认开）：潜行时连判定都不做，与常见实现 HarvestX 的 isSneaking 分支同构
        if (PersonalConfig.CropBreakGuard.SNEAK_BYPASS.getBooleanValue() && player.isCrouching())
        {
            return false;
        }

        boolean immature = FeatureGuard.call(FEATURE_ID, "判定未成熟作物",
                () -> isImmatureCrop(state), Boolean.FALSE);

        return immature;
    }

    /** 缓存的是「这一次破坏被拦下」时要做的副作用，避免 mixin 里写两遍。 */
    public static void onBlocked(BlockPos pos)
    {
        FeatureGuard.run(FEATURE_ID, "拦截未成熟作物的破坏", () ->
        {
            logFirstApply();
            showMessageIfEnabled();
        });
    }

    // ==================================================================
    // 三、可选提示
    // ==================================================================

    /**
     * 按配置播报「未成熟」提示（默认关）。
     *
     * <p>走<b>动作栏</b>：{@code LocalPlayer.displayClientMessage(Component, boolean)}
     * 的第二个参数为 {@code true} 时是物品栏上方那一条 overlay 文字
     * （javap 实测 {@code LocalPlayer} 有 {@code public void displayClientMessage(Component, boolean)}），
     * 不进聊天记录、不刷屏。想做聊天栏的话把它改成 {@code false} 即可。</p>
     *
     * <p>{@link #MESSAGE_COOLDOWN_TICKS} 节流：按住左键时每 tick 都会走到这里，
     * 只按「玩家 tick 计数」的间隔播报（不新开计时器，也不依赖渲染帧）。</p>
     */
    private static void showMessageIfEnabled()
    {
        if (PersonalConfig.CropBreakGuard.MESSAGE.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        // shouldBlock 已经判过 null，但这里是被 FeatureGuard 包住后调用的，再判一次最稳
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

    /** 首次真正拦下破坏时打一条 DEBUG（与其它功能一样只打一次，方便排错）。 */
    private static void logFirstApply()
    {
        XtweakLog.once(FEATURE_ID + ".firstBlock", FEATURE_ID, "拦截破坏",
                "已阻止一次未成熟作物的破坏（客户端不发 ServerboundPlayerActionPacket）");
    }
}
