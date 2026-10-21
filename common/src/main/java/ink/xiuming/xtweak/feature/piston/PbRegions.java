package ink.xiuming.xtweak.feature.piston;

import java.util.function.Predicate;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * 选区求解 —— 把「当前模式下玩家选的区域」变成一个可以逐格询问的谓词。
 *
 * <h2>为什么分成「求解」和「过滤」两层</h2>
 *
 * <p>区域来源差别很大：角点是两个世界坐标，MiniHUD 是若干形状，Litematica 是木棍圈出来的
 * 区域选区（Area Selection）；但下游（批量队列）只关心一件事 —— <b>这一格在不在区域里</b>。
 * 所以这里统一产出 {@link Region}（一个带说明文字的 {@link Predicate}），
 * 坐标过滤、白名单判定、破方块核心都不用知道区域是从哪来的。</p>
 *
 * <h2>四种来源的现状</h2>
 *
 * <ul>
 *   <li><b>角点模式：</b>两角点归一成 min/max，谁大谁小都能用（含相等，即单格或单层选区）。</li>
 *   <li><b>MiniHUD 形状：</b>由 {@code PbMiniHudRegionReader} 读取
 *       （方盒 / 球 / 圆柱，名字带 PB 标记的参与合成；形状自己的层限制也会生效）。</li>
 *   <li><b>Litematica 选区：</b>由 {@code PbLitematicaRegionReader} 读取
 *       （木棍圈出来的区域选区 AreaSelection 的各个盒子取并集，再按世界方块白名单过滤）。</li>
 * </ul>
 *
 * <h2>可选模组的隔离（没装也不能崩）</h2>
 *
 * <p>两个读取器都 {@code import} 了可选模组的类，所以本类<b>绝不直接引用它们</b>：
 * 只用 {@code PbRegionReaders.MINIHUD_READER_CLASS} / {@code LITEMATICA_READER_CLASS}
 * 这两个<b>类名字符串</b>，先由 {@link PbCompat} 用 Fabric Loader 的模组表 + 类存在性
 * 两道探测确认「在场」，再用 {@link PbRegionReaders#load(String)} 反射加载与实例化，
 * 最后以 {@link PbRegionSource} 接口使用。没装模组时读取器类一个都不会被加载，
 * 因此不会出现 {@code NoClassDefFoundError}，也不影响任何其它功能。</p>
 *
 * <h2>「没有可用选区」vs「有选区但空」</h2>
 *
 * <ul>
 *   <li><b>没有可用选区</b>（没装模组 / 读取器加载失败）⇒ 返回 {@code null}，
 *       由上游给「未安装 / 不可用」提示；</li>
 *   <li><b>有选区但读出来是空</b>（没选中 MiniHUD 形状 / 投影选区为空 / 选区里有盒子没设好角 /
 *       选区太大被拒绝）⇒ 返回一个<b>谓词恒 false 的空区域</b>（{@link #emptyRegion(String)}），
 *       同时把原因写进 WARN 与动作栏。这样上游拿到的是「区域存在但没有目标」，
 *       并且能识别出这是空区域（{@link Region#isEmptyRegion()}），把这段精确原因
 *       直接作为拒绝原因返回 —— 玩家在动作栏看到的是具体原因，
 *       而不是误导性的「集成未接入」或通用文案。</li>
 * </ul>
 *
 * <p>手动单格是<b>独立功能</b>（{@code manualPistonForceBreak}），不走这里；它的入口
 * 直接读准星方块。</p>
 */
public final class PbRegions
{
    /** 同一条提示两条之间至少间隔这么多毫秒（批量过程中每次目标求值都会走这里，必须限流）。 */
    private static final long PROMPT_INTERVAL_MS = 1500L;

    private static long lastPromptAt;
    private static String lastPromptMessage;

    /**
     * 区域：一个「这一格算不算在内」的谓词 + 一段给人看的说明 + 包围盒。
     *
     * <p>批量队列需要知道「从哪里扫到哪里」，所以除了谓词还带 min/max 两个角点。
     * 谓词本身仍然是最终裁判（例如 MiniHUD 的多形状叠加、投影里只有部分格子是白名单方块，
     * 包围盒只是外层范围，真正算不算要看谓词）。</p>
     */
    public static final class Region
    {
        private final String label;
        private final Predicate<BlockPos> predicate;
        private final BlockPos min;
        private final BlockPos max;
        private final boolean empty;

        private Region(String label, Predicate<BlockPos> predicate, BlockPos min, BlockPos max, boolean empty)
        {
            this.label = label;
            this.predicate = predicate;
            this.min = min;
            this.max = max;
            this.empty = empty;
        }

        /** 这一格是否在区域内（{@code pos == null} 一律算否，调用方不用再判空）。 */
        public boolean contains(BlockPos pos)
        {
            return pos != null && this.predicate.test(pos);
        }

        /** 说明文字（日志 / HUD / 拒绝原因用），例如 {@code 角点 (0,0,0)..(15,255,15)}。 */
        public String label()
        {
            return this.label;
        }

        /**
         * 这个区域是不是「求解失败后占位用的空区域」（{@link PbRegions#emptyRegion(String)}）。
         *
         * <p>空区域的 {@link #label()} 是<b>给玩家看的精确失败原因</b>（没选中形状 / 投影选区为空 /
         * 选区里有盒子没设好角 / 选区太大 …）。批量队列的「选区里没有白名单方块」是通用文案，
         * 对空区域会盖掉精确原因，所以要能区分出来、把 label 直接透传。</p>
         *
         * <p>与「正常区域但这次没找到目标」区分：后者 label 是选区说明，不是失败原因，
         * 仍应走通用文案。</p>
         */
        boolean isEmptyRegion()
        {
            return this.empty;
        }

        /** 包围盒最小角（含）。 */
        public BlockPos min()
        {
            return this.min;
        }

        /** 包围盒最大角（含）。 */
        public BlockPos max()
        {
            return this.max;
        }

        /**
         * 包围盒体积（格数，含端点）。
         *
         * <p>用 double 中转并在超出 long 范围时钳到 {@link Long#MAX_VALUE}：
         * 角点范围允许 ±30 000 000，三轴相乘会溢出 long，直接乘会得到负数／错误值，
         * 让「体积上限」的判断失效。</p>
         */
        public long volume()
        {
            double dx = (double) this.max.getX() - this.min.getX() + 1.0D;
            double dy = (double) this.max.getY() - this.min.getY() + 1.0D;
            double dz = (double) this.max.getZ() - this.min.getZ() + 1.0D;
            double volume = dx * dy * dz;

            return volume >= (double) Long.MAX_VALUE ? Long.MAX_VALUE : (long) volume;
        }
    }

    private PbRegions()
    {
    }

    /**
     * 按模式求当前区域。
     *
     * @return 区域；{@code null} = 该模式本轮没有可用区域
     *         （只可能是「没装对应模组」或「读取器加载失败」，上游会据此给提示）
     */
    public static Region forMode(PbMode mode)
    {
        if (mode == null)
        {
            return null;
        }

        return switch (mode)
        {
            case CORNER -> PistonForceBreak.isCornerSelectionSet()
                    ? fromCorners(
                    PersonalConfig.PistonForceBreak.CORNER_1X.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_1Y.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_1Z.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_2X.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_2Y.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_2Z.getIntegerValue())
                    : emptyRegion("角点选区已清空，请重新设置两个角点");
                case LITEMATICA -> fromLitematica();
        };
    }

    /**
     * 由两个角点构造区域（两个角点谁大谁小都行，内部先归一成 min/max）。
     *
     * <p>边界<b>含端点</b>：角点坐标就是方块坐标本身，所以
     * {@code 角点1 == 角点2} 时区域恰好是那一格。</p>
     */
    public static Region fromCorners(int ax, int ay, int az, int bx, int by, int bz)
    {
        int minX = Math.min(ax, bx);
        int maxX = Math.max(ax, bx);
        int minY = Math.min(ay, by);
        int maxY = Math.max(ay, by);
        int minZ = Math.min(az, bz);
        int maxZ = Math.max(az, bz);

        String label = "角点 (" + minX + "," + minY + "," + minZ
                + ")..(" + maxX + "," + maxY + "," + maxZ + ")";

        return createRegion(label, pos ->
                pos.getX() >= minX && pos.getX() <= maxX
                        && pos.getY() >= minY && pos.getY() <= maxY
                        && pos.getZ() >= minZ && pos.getZ() <= maxZ,
                new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
    }

    /**
     * Litematica 当前选区（木棍圈出来的区域）。
     *
     * <p>读的是 Litematica 的<b>区域选区</b>（{@code AreaSelection}，木棍 = 选区工具），
     * 各盒子取并集；读取细节与「为什么不做缓存」写在 {@code PbLitematicaRegionReader} 的类注释里。</p>
     *
     * @return 区域；{@code null} = 未安装 Litematica / 读取器加载失败
     */
    public static Region fromLitematica()
    {
        if (PbCompat.hasLitematica() == false)
        {
            prompt("未安装投影（Litematica）：投影选区模式不可用（请改用角点模式，或安装 Litematica 后重试）");

            return null;
        }

        return readOptional(PbRegionReaders.LITEMATICA_READER_CLASS,
                "投影选区读取器加载失败（可能是 Litematica 版本与编译时不一致）");
    }

    /**
     * 加载可选读取器并取一次区域。
     *
     * <p>读取器可能因为对方版本变化而抛 {@code NoSuchMethodError} 之类的
     * {@link LinkageError}，也可能抛任何运行时异常 —— 全部兜成「不可用 + 提示」，
     * 绝不让它冒到批量队列 / 游戏主循环。</p>
     */
    private static Region readOptional(String readerClassName, String loadFailureReason)
    {
        PbRegionSource source = PbRegionReaders.load(readerClassName);

        if (source == null)
        {
            prompt(loadFailureReason);

            return null;
        }

        Region region;

        try
        {
            region = source.read();
        }
        catch (Throwable throwable)
        {
            prompt("读取选区时出错（" + throwable.getClass().getSimpleName() + "）："
                    + String.valueOf(throwable.getMessage()));

            return null;
        }

        if (region != null)
        {
            return region;
        }

        String reason = source.reason();

        if (reason == null || reason.isBlank())
        {
            reason = "当前没有可用选区";
        }

        prompt(reason);

        return emptyRegion(reason);
    }

    /**
     * 空区域：谓词恒 false，包围盒退化成一格（{@code volume()} = 1），{@link Region#isEmptyRegion()} 为 true。
     *
     * <p>为什么不用 {@code null} 表达「有选区但是空的」：上游对 {@code null} 的解释是
     * 「这个模式不可用」，会给出「读取器加载失败 / 未安装」之类的提示；而这里的真实情况是
     * 「模式可用，只是选不出目标」。空区域带着精确原因进到上游，上游发现它是空区域后
     * 直接把这段原因当拒绝原因返回（见 {@code PbQueue.start}），玩家在动作栏看到的就是
     * 「没选中形状 / 投影选区为空 / 选区太大」这类具体原因，而不是通用文案。</p>
     */
    static Region emptyRegion(String label)
    {
        BlockPos at = BlockPos.ZERO;
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.player != null)
        {
            at = minecraft.player.blockPosition();
        }

        return new Region(label, pos -> false, at, at, true);
    }

    /** 读取器用的区域构造入口（读取器与本类同包）。 */
    static Region createRegion(String label, Predicate<BlockPos> predicate, BlockPos min, BlockPos max)
    {
        return new Region(label, predicate, min, max, false);
    }

    /**
     * 失败可见：一条 WARN + 一条动作栏。
     *
     * <p>批量过程中每个目标都会求一次区域，所以同一条消息做了限流（{@value #PROMPT_INTERVAL_MS} 毫秒），
     * 既保证「第一次失败一定看得见」，又不会把聊天栏 / 日志刷爆。
     * 动作栏文字用 {@link Component#literal} 直接给中文，不新增语言键（语言文件当前由别的任务维护）。</p>
     */
    private static void prompt(String message)
    {
        if (message == null || message.isBlank())
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (message.equals(lastPromptMessage) && now - lastPromptAt < PROMPT_INTERVAL_MS)
        {
            return;
        }

        lastPromptAt = now;
        lastPromptMessage = message;

        XtweakLog.warn("活塞强制破坏", "选区", message);

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.player != null)
        {
            minecraft.player.displayClientMessage(Component.literal("活塞强制破坏：" + message), true);
        }
    }
}
