package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.EyeOfEnder;

/**
 * 末影之眼定位要塞（需求 #18）—— <b>采集、解算、播报</b>的总调度。
 *
 * <h2>它怎么拿到「眼睛飞向哪」</h2>
 * <p>全部走客户端，<b>一个网络包都不发</b>：</p>
 * <ol>
 *   <li>每个客户端 tick 扫一遍 {@code ClientLevel.entitiesForRendering()}，
 *       挑出 {@code EyeOfEnder}（javap 实测 1.21.11 官方映射里就叫
 *       {@code net.minecraft.world.entity.projectile.EyeOfEnder}）；</li>
 *   <li>每个实体每 tick 记一条<b>位置</b>采样 {@code (x, z)} —— 位置是服务端同步过来的公开信息，
 *       并且客户端每一 tick 自己也用 {@code pos += deltaMovement} 推进它；</li>
 *   <li>眼睛消失（服务端 {@code life > 80} 后 {@code discard()}，客户端随之卸载）
 *       时把整条轨迹交给 {@link EyeStrongholdSolver#fitRay} 拟合成一条<b>射线</b>。</li>
 * </ol>
 *
 * <p><b>为什么只用位置、不用速度（本轮修正）</b>：末影之眼飞到 12 格外的信号点后就基本停住，
 * 之后几十 tick的速度模长趋近于 0；而客户端拿到的速度是 {@code LpVec3} 定点值，分辨率是
 * <b>相对三分量最大绝对值</b>的，于是停住之后水平分量的角度误差被放大。离线实测：
 * 「逐样本归一化速度平均」的中位方向误差约 <b>0.31°</b>，而只取移动段做位置 PCA 约
 * <b>0.005°</b> —— 相差 60 倍。位置不受那个相对量化影响，所以本实现以位置为准。</p>
 *
 * <p><b>玩家移动会不会影响已记录的射线</b>：不会。方向由服务端在生成那一刻写进实体
 * （{@code signalTo} 把目标点定好），客户端 {@code EyeOfEnder.tick} 只做直线位移、
 * 不按玩家朝向重算；本实现也从不读玩家视角。所以玩家一边跑一边扔、扔完就走，
 * 都不改变这只眼睛的方向。</p>
 *
 * <h2>为什么不需要注入 {@code EntityRemoveEvent}</h2>
 * <p>每 tick 的扫描已经天然给出了「本 tick 见过哪些眼睛」这个集合：
 * 上一 tick 见过、这一 tick 没了，就是它消失了。判定逻辑等价于一次
 * 集合差集（见 {@link #onClientTick} 的 {@code seen} 表），因此本功能
 * <b>不需要</b>再注入实体卸载回调，注入面只有 2 个
 * （客户端 tick、HUD 绘制），见 {@code EyeStrongholdTickMixin} /
 * {@code EyeStrongholdHudMixin}。</p>
 *
 * <h2>交付的三种模式</h2>
 * <p>{@link ConfigEnums.EyeStrongholdMode} 的三个档（单眼 / 双眼 / 三眼）直接决定
 * {@link EyeStrongholdSolver#solveForMode} 走哪一条分支：
 * 0 = 一条射线 + 环带先验、1 = 选出的两条射线最小二乘、2 = 选出的三条射线最小二乘 ——
 * 射线不够时该模式<b>就是没有解</b>（HUD / 聊天栏会如实说「还差射线」），
 * 而<b>不会</b>退回别的模式。数学全在 {@link EyeStrongholdSolver} 里，
 * 额外的「三个模式相互比对」是<b>另一条</b>可选的校验路径
 * （{@link PersonalConfig.EyeStrongholdFinder#CROSS_CHECK}，只产出偏差那一行）。</p>
 *
 * <p>⚠️ 修复前的链路（用户实测「切模式无效、始终单眼」）：解算器永远先跑
 * {@code crossCheck}（三个模式一起算），显示层再用「相互校验」开关把三个模式
 * 全画出来，于是 {@code eyeStrongholdMode} 这个值时至多只影响标题文字；
 * 再加上 {@code eyeStrongholdResetAfterSolve}（用户开着）在每次解算后清空射线，
 * 射线数永远停在 1，双眼 / 三眼<b>在数学上就不可能出解</b>。</p>
 *
 * <h2>纯客户端 &amp; 关闭时的行为</h2>
 * <p>总开关关闭时 {@link #onClientTick} 直接返回，<b>连实体扫描都不做</b>；
 * 已经攒下的射线会在下一次打开时接着用（不主动清理，避免「关一下就丢历史」）。
 * 不做任何世界写入、不发包、不注册服务端内容。</p>
 */
public final class EyeStrongholdTracker
{
    /** 功能标识 —— 与总开关配置名一致，{@code FeatureGuard} 用它做故障隔离与界面标黄。 */
    public static final String FEATURE_ID = "eyeStrongholdFinder";

    /**
     * 最多保留多少条历史射线。
     *
     * <p>离线实测（用户 2026-10-18 的真实投掷点位）：只保留最近 12 条时，
     * 要塞在 1800 格以外全部解不出；把窗口放到全部投掷（29 条）后，
     * 同一批数据在 1239~2857 格都稳定出解。原因是眼睛每次只飞约 12 格，
     * 单条射线的信息量小，需要更多次投掷才能凑出足够的<b>横向基线</b>。</p>
     *
     * <p>解算端的组合枚举上界与这个数无关（见 {@code EyeStrongholdSolver.selectBest}：
     * 先方向去重再封顶到固定条数），所以放大窗口不会让每 tick 的开销增长。</p>
     */
    public static final int MAX_RAYS = 32;

    /**
     * 一条眼睛轨迹最多采多少 tick 就强制收尾。
     *
     * <p>服务端 {@code life} 超过 80 就销毁，所以 80 之后必然消失；
     * 这里取 100 只是防御「客户端因为某种原因一直没卸载这个实体」
     * （例如断线重连时残留），避免静默累积。</p>
     */
    private static final int MAX_SAMPLE_TICKS = 100;

    /** 判定三模式「互相自洽」的最大两两偏差（格）。 */
    private static final double CONSISTENCY_TOLERANCE = 64.0;

    /** 正在飞行中的眼睛轨迹，键 = 实体 id。 */
    private static final Map<Integer, Track> ACTIVE = new HashMap<>();

    /** 已经解算出来的射线，按投掷先后排列（{@link LinkedHashMap} 保证顺序，键 = 实体 id 去重）。 */
    private static final Map<Integer, EyeStrongholdSolver.Ray> RAYS = new LinkedHashMap<>();

    /** 最近一次「相互校验」的结果（只有 {@code eyeStrongholdCrossCheck} 打开时才有值）—— HUD 用它画偏差行。 */
    private static volatile EyeStrongholdSolver.CrossCheck latestCheck;

    /**
     * 最近一次解算里<b>当前模式自己</b>的那个解（本轮修复 ④ 新增）——
     * 也就是 HUD / 聊天栏 / 方向箭头真正显示的那一个。
     *
     * <p>可能为 {@code null}：当前模式需要的射线数还没凑够、或射线近平行、
     * 或单眼那条射线前方不经过任何环带。此时展示层会如实说「需要几条射线」。</p>
     */
    private static volatile EyeStrongholdSolver.Solved latestSolved;

    /** 最近一次解算用的模式（显示层据此挑语言键，并让「切模式」立刻可见）。 */
    private static volatile ConfigEnums.EyeStrongholdMode latestMode = ConfigEnums.EyeStrongholdMode.DOUBLE;

    /** 最近一次解算时的<b>有效</b>射线数（展示层用它算「还差几条」）。 */
    private static volatile int latestRayCount;

    /**
     * 最近一次解算的<b>失败原因</b>（成功时为 {@code null}）。
     *
     * <p>展示层据此给出不同提示：射线不够 → 继续扔；几何太简并 → 横向走开再扔；
     * 方向不可信 → 再扔一颗通常就能恢复。</p>
     */
    private static volatile EyeStrongholdSolver.Failure latestFailure;

    /** 最近一次解算结果对应的投掷点（HUD 里显示距离用）。 */
    private static volatile double latestPlayerX = Double.NaN;
    private static volatile double latestPlayerZ = Double.NaN;

    /** 已经打过一次「开始采集」的 DEBUG 没有（每局只打一条，方便排错）。 */
    private static boolean loggedFirstCapture;

    /**
     * 最近一次「轨迹被丢弃」的时间戳（{@link System#currentTimeMillis()}）。
     *
     * <p>用来区分 {@link EyeStrongholdSolver.Failure#DIRECTION_UNRELIABLE}：
     * 方向拟合失败的投掷<b>不会</b>进 {@code RAYS}，所以解算端看不到它，
     * 只能在采集端记录。判定方式见 {@link #latestFailureSnapshot()}。</p>
     */
    private static volatile long lastDiscardedAt;

    /** 「刚有轨迹被丢弃」的时间窗（毫秒），见 {@link #latestFailureSnapshot()}。 */
    private static final long DIRECTION_DISCARD_WINDOW_MS = 6000L;

    private EyeStrongholdTracker()
    {
    }

    // ==================================================================
    // 一、配置读取
    // ==================================================================

    /** 总开关 —— {@code xtweak.config.eyeStrongholdFinder}（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.EYE_STRONGHOLD_FINDER.getBooleanValue();
    }

    /**
     * 当前模式 —— <b>「配置 → 实际算法分支」这条链的入口</b>（本轮修复 ④ 的第一环）。
     *
     * <p>两级读取，都是显式的，便于核对：</p>
     * <ol>
     *   <li>先读 malilib 的 {@code ConfigOptionList} 对象值
     *       （{@code getOptionListValue()}，类型必须就是 {@link ConfigEnums.EyeStrongholdMode}）；</li>
     *   <li>万一拿不到（配置还没加载 / 值被写坏 / 类型不对），再用
     *       {@code getStringValue()} 按 {@code stringValue}（小写下划线）自己映射一遍 ——
     *       malilib 的 {@code ConfigOptionList} 存盘写的正是这个字符串
     *       （{@code ConfigOptionList.getAsJsonElement()} → {@code getStringValue()}），
     *       所以这条兜底与存盘格式是同一个口径。</li>
     * </ol>
     *
     * <p>两条都失败才退回默认 {@link ConfigEnums.EyeStrongholdMode#DOUBLE}（与配置项默认值一致），
     * 并且<b>不会</b>再静默地把模式吃掉 —— 展示层每帧都会把 {@code mode().getDisplayName()}
     * 画到 HUD 标题里（{@code 末影之眼定位 | 射线 N | 模式}），所以「读到哪个模式」是肉眼可查的。</p>
     */
    public static ConfigEnums.EyeStrongholdMode mode()
    {
        try
        {
            Object value = PersonalConfig.EyeStrongholdFinder.MODE.getOptionListValue();

            if (value instanceof ConfigEnums.EyeStrongholdMode selected)
            {
                return selected;
            }
        }
        catch (RuntimeException e)
        {
            // 配置还没加载好 / 值坏了：走下面的字符串兜底
        }

        try
        {
            String stored = PersonalConfig.EyeStrongholdFinder.MODE.getStringValue();

            for (ConfigEnums.EyeStrongholdMode candidate : ConfigEnums.EyeStrongholdMode.values())
            {
                if (candidate.getStringValue().equalsIgnoreCase(stored))
                {
                    return candidate;
                }
            }
        }
        catch (RuntimeException ignored)
        {
        }

        return ConfigEnums.EyeStrongholdMode.DOUBLE;
    }

    /** 当前模式需要几条有效射线（单眼 1 / 双眼 2 / 三眼 3）—— 与解算器的门限同一个数。 */
    public static int requiredRays()
    {
        return EyeStrongholdSolver.requiredRays(mode().ordinal());
    }

    /** 最近一次解算时的有效射线数（HUD 显示「还差几条」用）。 */
    public static int validRayCount()
    {
        return latestRayCount;
    }

    /**
     * 最近一次解算里<b>当前模式</b>的解；没有（射线不够 / 近平行 / 环带没命中）时为 {@code null}。
     *
     * <p>HUD 的方向箭头与距离都以它为准 —— 也就是「你选的模式说了算」。</p>
     */
    public static EyeStrongholdSolver.Solved latestSolution()
    {
        return latestSolved;
    }

    /** 最近一次「相互校验」的结果（{@code eyeStrongholdCrossCheck} 关着时为 {@code null}）。 */
    public static EyeStrongholdSolver.CrossCheck latestResult()
    {
        return latestCheck;
    }

    /** 已采集的射线数。 */
    public static int rayCount()
    {
        return RAYS.size();
    }

    // ==================================================================
    // 二、采集（由 EyeStrongholdTickMixin 每 tick 调用）
    // ==================================================================

    /**
     * 客户端 tick 入口。
     *
     * <p>被 {@code Minecraft.tick()} 的 {@code @At("TAIL")} 调用。
     * <b>整个方法体都被 {@link FeatureGuard#run} 包住</b>：本功能第一次执行时
     * 万一抛异常（例如某个映射名对不上），只会打一条 ERROR 并把本功能标记为故障，
     * 之后永久跳过，<b>不会</b>让整局游戏崩掉（本工程已经因为这类问题崩过数次）。</p>
     */
    public static void onClientTick()
    {
        if (isEnabled() == false)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "每 tick 采集末影之眼轨迹", EyeStrongholdTracker::tickInternal);
    }

    private static void tickInternal()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null || minecraft.player == null)
        {
            // 退出世界 / 主菜单：把飞行中的轨迹丢掉，但保留已解算的射线
            ACTIVE.clear();
            return;
        }

        Map<Integer, Boolean> seen = new HashMap<>();
        double playerX = minecraft.player.getX();
        double playerZ = minecraft.player.getZ();

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity instanceof EyeOfEnder eye)
            {
                seen.put(eye.getId(), Boolean.TRUE);
                sample(eye, playerX, playerZ);
            }
        }

        if (ACTIVE.isEmpty())
        {
            return;
        }

        // 集合差集：上一 tick 见过、这一 tick 没了的眼睛 = 它消失了 → 收尾
        List<Integer> finished = new ArrayList<>();

        for (Map.Entry<Integer, Track> entry : ACTIVE.entrySet())
        {
            if (seen.containsKey(entry.getKey()) == false)
            {
                finished.add(entry.getKey());
            }
        }

        for (Integer id : finished)
        {
            Track track = ACTIVE.remove(id);

            if (track != null)
            {
                finish(id, track);
            }
        }

        // 第二重老化保护：正常情况下上面那段差集就够了，但如果某只眼睛一直「在」
        // 却早就停止接受采样（{@link Track#sample} 超过 MAX_SAMPLE_TICKS 后一直返回 false），
        // 它就会永远挂在 ACTIVE 里 —— 这里用一个独立的 tick 计数把它强制收尾，
        // 保证 ACTIVE 的形状是「有界」的（最多 = 同时在飞的眼镜数量）。
        if (ACTIVE.isEmpty() == false)
        {
            List<Integer> stale = new ArrayList<>();

            for (Map.Entry<Integer, Track> entry : ACTIVE.entrySet())
            {
                if (entry.getValue().expired())
                {
                    stale.add(entry.getKey());
                }
            }

            for (Integer id : stale)
            {
                Track track = ACTIVE.remove(id);

                if (track != null)
                {
                    finish(id, track);
                }
            }
        }
    }

    /**
     * 给一只正在飞的眼睛记一条采样。
     *
     * <p>原点（投掷点）在<b>这条轨迹刚建立的那一刻</b>就写入 —— 不再等第二个采样点。
     * 原因：客户端第一次能看到这个实体是在收到生成包之后，那时眼睛已经开始飞了，
     * 所以「投掷点」只能取「首次可见那一刻的玩家坐标」；越早取越贴近真实投掷位置
     * （离线实测：眼睛第一刻只走 0.03 格，等到第二刻才取会引入额外的系统性基线偏差）。</p>
     */
    private static void sample(EyeOfEnder eye, double playerX, double playerZ)
    {
        Track track = ACTIVE.computeIfAbsent(eye.getId(), id -> new Track());

        // 轨迹新建那一刻就记原点：此时玩家还在投掷姿势附近，坐标最接近真实投掷点
        if (track.hasOrigin == false)
        {
            track.setOrigin(playerX, playerZ);
        }

        if (track.sample(eye.getX(), eye.getZ()))
        {
            if (loggedFirstCapture == false)
            {
                loggedFirstCapture = true;
                XtweakLog.once(FEATURE_ID + ".firstCapture", FEATURE_ID, "采集末影之眼轨迹",
                        "已开始记录末影之眼轨迹（客户端只读实体坐标与速度，不发任何网络包）");
            }
        }
    }

    /** 一只眼睛消失 —— 拟合成射线、入列、然后播报。 */
    private static void finish(int entityId, Track track)
    {
        EyeStrongholdSolver.Ray ray = track.toRay();

        if (ray == null || ray.isValid() == false)
        {
            // 这一次投掷的方向没拟合出来：记下来，展示层据此能说「方向不可信」
            // （比笼统的「再扔几颗」更准确 —— 它确实是一条数据也没进库）
            lastDiscardedAt = System.currentTimeMillis();
            XtweakLog.debug(FEATURE_ID, "轨迹收尾",
                    "本次投掷的轨迹不足以拟合方向（采样 {} tick），已忽略", track.count);
            return;
        }

        // 同一次投掷的死亡掉落物（surviveAfterDeath）不参与，只记射线
        RAYS.put(entityId, ray);

        while (RAYS.size() > MAX_RAYS)
        {
            Iterator<Integer> iterator = RAYS.keySet().iterator();

            if (iterator.hasNext())
            {
                iterator.next();
                iterator.remove();
            }
        }

        solveAndReport(false);
    }

    // ==================================================================
    // 三、解算与播报
    // ==================================================================

    /**
     * 用当前所有射线解算并播报。
     *
     * @param manual 是否是玩家手动触发的（手动时会无视「每投掷一次播报」的静默）
     */
    public static void solveAndReport(boolean manual)
    {
        FeatureGuard.run(FEATURE_ID, "解算要塞坐标并播报", () -> solveInternal(manual));
    }

    private static void solveInternal(boolean manual)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        List<EyeStrongholdSolver.Ray> rays = new ArrayList<>(RAYS.values());
        ConfigEnums.EyeStrongholdMode selected = mode();

        if (rays.isEmpty())
        {
            latestSolved = null;
            latestMode = selected;
            latestRayCount = 0;

            if (manual && player != null)
            {
                player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.noData")
                        .withStyle(ChatFormatting.YELLOW), false);
            }

            return;
        }

        double playerX = (player != null) ? player.getX() : 0.0;
        double playerZ = (player != null) ? player.getZ() : 0.0;

        // ---- ① 当前模式自己的分支（MODE 在这里真正决定算法分支） ----
        // 用 Outcome 版本：除了「有没有解」，还把「为什么没解」一起带出来，
        // 展示层据此给出不同提示（射线不够 / 需要横向走开 / 方向不可信）
        EyeStrongholdSolver.Outcome outcome =
                EyeStrongholdSolver.solveForModeOutcome(selected.ordinal(), rays, playerX, playerZ);
        EyeStrongholdSolver.Solved solved = outcome.solved();

        // ---- ② 相互校验（可选）：同一批射线上独立地跑三个模式，只产出「偏差」这一条信息，
        //         不再顶替 / 淹没「当前模式自己的解」 ----
        EyeStrongholdSolver.CrossCheck check = crossCheckEnabled()
                ? EyeStrongholdSolver.crossCheck(rays, playerX, playerZ, CONSISTENCY_TOLERANCE)
                : null;

        latestSolved = solved;
        latestMode = selected;
        latestCheck = check;
        latestFailure = outcome.failure();
        latestRayCount = EyeStrongholdSolver.validRays(rays).size();
        latestPlayerX = playerX;
        latestPlayerZ = playerZ;

        if (player != null && (manual || PersonalConfig.EyeStrongholdFinder.CHAT.getBooleanValue()
                || PersonalConfig.EyeStrongholdFinder.ACTION_BAR.getBooleanValue()))
        {
            message(player, selected, solved, check);
        }

        // 解算后清空历史（默认关）：进了要塞想找下一个目标时打开。
        // ⚠️ 本轮修复：只有「当前模式真的出解」时才清空 —— 否则开了这一项之后，
        //    射线永远停在 1 条（用户日志里每条都是「第 1 条射线」），
        //    双眼 / 三眼需要 2 / 3 条射线 ⇒ 那两个模式<b>永远解不出来</b>。
        if (solved != null && PersonalConfig.EyeStrongholdFinder.RESET_AFTER_SOLVE.getBooleanValue())
        {
            RAYS.clear();
        }
    }

    /**
     * 当前配置下，「相互校验」是否生效。
     *
     * <p>打开时额外把「三个模式之间的最大偏差」也报出来（聊天栏 + HUD 各一行）；
     * 关闭时只报 {@link #mode()} 选中的那一个模式自己的解。</p>
     *
     * <p>⚠️ 它<b>不再</b>影响「显示哪个模式的解」——那是 {@link #mode()} 的职责
     * （上一版这里是 {@code showAll}，于是切模式对输出完全没有影响）。</p>
     */
    private static boolean crossCheckEnabled()
    {
        return PersonalConfig.EyeStrongholdFinder.CROSS_CHECK.getBooleanValue();
    }

    /**
     * 把「当前模式自己的解」+（可选的）相互校验结果发给玩家。
     *
     * <p>全部走 {@code Component.translatable} + 语言文件，中英文都齐；
     * 坐标用 {@code %s} 占位符填，方便玩家点聊天栏复制（这里不注册点击事件，
     * 保持与工程其它功能一致的朴素风格）。</p>
     *
     * <p>本轮的语义变化（用户实测「切模式无效」的修复）：</p>
     * <ul>
     *   <li>报的<b>就是</b> {@code selected} 那一个模式的解 —— 切模式立刻改变输出；</li>
     *   <li>该模式解不出来时，如实说<b>为什么</b>（{@code needMore} / {@code baselineTooSmall} /
     *       {@code directionUnreliable}），而<b>不会</b>退回去报单眼；</li>
     *   <li>「相互校验」打开时额外报一行偏差（{@code crossCheckOk} / {@code crossCheckWarn}），
     *       不再把三个模式的坐标都刷出来。</li>
     * </ul>
     *
     * <p><b>为什么必须区分「为什么没解」</b>：视觉上「射线不够」和「几何太简并」看起来一样，
     * 但对玩家的动作要求完全相反 —— 前者要「继续扔」，后者「继续扔没用、必须横向走开」。
     * 修复前两种情况都报同一句「从不同位置再扔几颗」，玩家会一直在原地补投，
     * 射线越攒越多却永远解不出（离线实测：沿视线方向走、横向基线只有约 33 格时，
     * 第一环的射线夹角只有 0.02°~0.2°，会被简并判据全部拒绝）。</p>
     */
    private static void message(LocalPlayer player, ConfigEnums.EyeStrongholdMode selected,
            EyeStrongholdSolver.Solved solved, EyeStrongholdSolver.CrossCheck check)
    {
        boolean actionBar = PersonalConfig.EyeStrongholdFinder.ACTION_BAR.getBooleanValue()
                && PersonalConfig.EyeStrongholdFinder.CHAT.getBooleanValue() == false;
        int rays = rayCount();

        // 逐行发：malilib / 原版的 displayClientMessage 一次一条
        player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.header", rays,
                selected.getDisplayName()).withStyle(ChatFormatting.AQUA), actionBar);

        if (solved == null)
        {
            // 按真实原因分别提示：玩家据此知道下一步该做什么
            player.displayClientMessage(Component.translatable(failureKey()).withStyle(ChatFormatting.GRAY),
                    actionBar);

            if (latestFailureSnapshot() == EyeStrongholdSolver.Failure.BASELINE_TOO_SMALL)
            {
                // 给一个可执行的横向距离建议（垂直于眼睛方向走多远）
                player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.lateralHint",
                        suggestedLateralDistance()).withStyle(ChatFormatting.YELLOW), actionBar);
            }
        }
        else if (selected == ConfigEnums.EyeStrongholdMode.SINGLE)
        {
            player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.single",
                    coord(solved.x()), coord(solved.z()), solved.ringNumber(),
                    radius(solved.errorRadius()), percent(solved.ringMembership()))
                    .withStyle(ChatFormatting.YELLOW), actionBar);

            // 只有一条射线：如实说明「单眼只能给方向 + 环带区间」
            player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.singleOnly")
                    .withStyle(ChatFormatting.GRAY), actionBar);
        }
        else
        {
            player.displayClientMessage(Component.translatable(
                    selected == ConfigEnums.EyeStrongholdMode.TRIPLE
                            ? "xtweak.message.eyeStronghold.triple"
                            : "xtweak.message.eyeStronghold.pair",
                    coord(solved.x()), coord(solved.z()), radius(solved.rmsError()), radius(solved.errorRadius()))
                    .withStyle(ChatFormatting.GREEN), actionBar);

            player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.best",
                    coord(solved.x()), coord(solved.z()), radius(solved.errorRadius()))
                    .withStyle(ChatFormatting.GOLD), actionBar);

            if (solved.errorRadius() <= 16.0)
            {
                player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.exact",
                        coord(solved.x()), coord(solved.z())).withStyle(ChatFormatting.LIGHT_PURPLE), actionBar);
            }
        }

        // ---- 相互校验（可选）：只在真的算出了两个以上模式的解时显示偏差 ----
        // 它是一条「附加」信息，不改变上面那一段「当前模式自己的解」。
        if (check != null && check.solvedCount() >= 2 && check.maxSpread() >= 0.0)
        {
            ChatFormatting color = check.consistent() ? ChatFormatting.GREEN : ChatFormatting.RED;
            player.displayClientMessage(Component.translatable(
                    check.consistent() ? "xtweak.message.eyeStronghold.crossCheckOk"
                            : "xtweak.message.eyeStronghold.crossCheckWarn",
                    radius(check.maxSpread())).withStyle(color), actionBar);
        }
    }

    /**
     * 当前该报给玩家的失败原因。
     *
     * <p>解算端给的 {@code Failure} 覆盖两种情形：射线不够、几何太简并。
     * 第三种情形 {@link EyeStrongholdSolver.Failure#DIRECTION_UNRELIABLE} 只能在这里补 ——
     * 因为「方向拟合失败」的投掷<b>根本不会进</b> {@code RAYS}，解算端看不到它，
     * 只会看到「射线比预期少」。所以当解算端说「射线不够」、而刚刚确实有轨迹被丢弃时，
     * 真实原因就是方向不可信。</p>
     *
     * <p>时间窗取 {@value #DIRECTION_DISCARD_WINDOW_MS} 毫秒：一次投掷的眼睛飞行约 4 秒，
     * 窗口取大一点才能覆盖「刚扔完一颗就来看结果」这个最常见的交互节奏。</p>
     */
    private static EyeStrongholdSolver.Failure latestFailureSnapshot()
    {
        EyeStrongholdSolver.Failure failure = latestFailure;

        if (failure == EyeStrongholdSolver.Failure.NEED_RAYS
                && System.currentTimeMillis() - lastDiscardedAt <= DIRECTION_DISCARD_WINDOW_MS)
        {
            return EyeStrongholdSolver.Failure.DIRECTION_UNRELIABLE;
        }

        return failure;
    }

    /**
     * 失败原因对应的语言键。
     *
     * <p>没有具体原因（理论上不会发生，落在这里说明解算与展示不同步）时退回原有的
     * {@code needMore}，保证界面上永远有一句可读的话，不会出现空行。</p>
     */
    private static String failureKey()
    {
        EyeStrongholdSolver.Failure failure = latestFailureSnapshot();

        if (failure == null)
        {
            return "xtweak.message.eyeStronghold.needMore";
        }

        return "xtweak.message.eyeStronghold." + failure.keySuffix();
    }

    /**
     * 「需要横向走多远」的建议值（格），只在 {@code baselineTooSmall} 时使用。
     *
     * <p>依据：两射线交会的误差 ≈ {@code 方向误差 × 距离² / 横向基线}，
     * 所以横向基线越大误差越小。离线实测（方向误差约 0.005°、距离 1239~2857 格）
     * 垂直横移 200 格后中位误差即进入 1~3 格，而沿视线走只有 33 格基线时误差 7~18 格。
     * 因此给一个「能明显改善」的整数建议：按当前射线数不足时的经验值取 64 格，
     * 并向上取整到 16 的倍数，方便玩家照着走。</p>
     */
    private static long suggestedLateralDistance()
    {
        // 距离越远、需要越宽；这里用最近一次解算时的射线跨度做保守估计
        double estimate = 64.0;

        for (EyeStrongholdSolver.Ray ray : RAYS.values())
        {
            // 取最长的一条射线跨度作为距离尺度（实际要塞距离远大于它）
            estimate = Math.max(estimate, ray.span() * 4.0);
        }

        long rounded = (long) Math.ceil(estimate / 16.0) * 16L;

        return Math.max(64L, rounded);
    }

    /** 清空历史（配置界面 / 手动重置用）。 */
    public static void reset()
    {
        ACTIVE.clear();
        RAYS.clear();
        latestCheck = null;
        latestSolved = null;
        latestFailure = null;
        latestRayCount = 0;
        latestPlayerX = Double.NaN;
        latestPlayerZ = Double.NaN;
    }

    // ==================================================================
    // 四、给 HUD 用的只读视图
    // ==================================================================

    /**
     * HUD 一行文本。
     *
     * @param text  已经本地化好的文本
     * @param color 颜色（ARGB）
     */
    public record HudLine(String text, int color)
    {
    }

    /**
     * 组装 HUD 要画的所有行。没有结果时返回空列表（HUD 就什么都不画）。
     *
     * <p>坐标全部显示到整数格 —— 原版要塞定位的实用精度就是这个量级，
     * 给小数位只会让玩家误以为有亚格精度。</p>
     *
     * <p><b>本轮的语义（修复 ④）</b>：面板第一行永远是
     * {@code 末影之眼定位 | 射线 N | 模式}（{@link #mode()} 的显示名），
     * 然后画<b>当前模式自己</b>的那一行 —— 单眼 / 双眼 / 三眼分别对应
     * {@code xtweak.hud.eyeStronghold.single / .pair / .triple}。
     * 当前模式解不出来时画 {@code needMore}（如实说「还差射线」），
     * <b>不再</b>退回显示单眼。相互校验打开、且真的有两个以上模式的解时，
     * 额外补一行偏差（{@code spread}）。</p>
     */
    public static List<HudLine> hudLines()
    {
        EyeStrongholdSolver.Solved solved = latestSolved;
        EyeStrongholdSolver.CrossCheck check = latestCheck;

        if (isEnabled() == false || (solved == null && check == null))
        {
            return List.of();
        }

        List<HudLine> lines = new ArrayList<>(8);
        int aqua = 0xFF55FFFF;
        int yellow = 0xFFFFFF55;
        int green = 0xFF55FF55;
        int red = 0xFFFF5555;
        int gray = 0xFFAAAAAA;
        ConfigEnums.EyeStrongholdMode selected = mode();

        lines.add(new HudLine(text("xtweak.hud.eyeStronghold.title", rayCount(), selected.getDisplayName()), aqua));

        // 方向指示（可选）：相对当前视角的方位 + 距离，直接并进标题下一行，
        // 这样面板行数不随开关变化（HUD 渲染器的行高计算不必感知本开关）。
        if (PersonalConfig.EyeStrongholdFinder.DIRECTION_ARROW.getBooleanValue())
        {
            Direction direction = directionToSolution();

            if (direction != null)
            {
                lines.add(new HudLine(text("xtweak.hud.eyeStronghold.direction", direction.arrow(),
                        coord(Math.abs(direction.relativeDegrees())),
                        direction.relativeDegrees() >= 0.0 ? "R" : "L",
                        radius(direction.distance())), aqua));
            }
        }

        // ---- 当前模式自己的那一行（模式在这里真正决定显示内容） ----
        if (solved == null)
        {
            // 与聊天栏一致：按真实原因分三种，而不是笼统的「再扔几颗」
            lines.add(new HudLine(text(hudFailureKey()), gray));

            if (latestFailureSnapshot() == EyeStrongholdSolver.Failure.BASELINE_TOO_SMALL)
            {
                lines.add(new HudLine(text("xtweak.hud.eyeStronghold.lateralHint",
                        suggestedLateralDistance()), yellow));
            }
        }
        else if (selected == ConfigEnums.EyeStrongholdMode.SINGLE)
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.single", coord(solved.x()), coord(solved.z()),
                    solved.ringNumber(), radius(solved.errorRadius())), yellow));
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.singleOnly"), gray));
        }
        else if (selected == ConfigEnums.EyeStrongholdMode.TRIPLE)
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.triple", coord(solved.x()), coord(solved.z()),
                    radius(solved.errorRadius())), green));
        }
        else
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.pair", coord(solved.x()), coord(solved.z()),
                    radius(solved.errorRadius())), green));
        }

        // ---- 相互校验（可选）：附加一行偏差，不顶替上面那一行 ----
        if (check != null && check.solvedCount() >= 2 && check.maxSpread() >= 0.0)
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.spread", radius(check.maxSpread())),
                    check.consistent() ? green : red));
        }

        return lines;
    }

    /**
     * HUD 失败原因对应的语言键（与聊天栏同一套三态，互相对得上）。
     *
     * <p>单眼模式没有「几何简并」这个概念（它不靠交会），所以单眼失败一律报
     * {@code needRays}；双眼 / 三眼才可能因为基线不足而失败。</p>
     */
    private static String hudFailureKey()
    {
        EyeStrongholdSolver.Failure failure = latestFailureSnapshot();

        if (failure == null || mode() == ConfigEnums.EyeStrongholdMode.SINGLE)
        {
            return "xtweak.hud.eyeStronghold.needMore";
        }

        return "xtweak.hud.eyeStronghold." + failure.keySuffix();
    }

    /** 玩家到最近一次解算结果的距离（格）；没有解时返回 -1。 */
    public static double distanceToSolution()
    {
        EyeStrongholdSolver.Solved solved = latestSolved;

        if (solved == null || Double.isFinite(latestPlayerX) == false)
        {
            return -1.0;
        }

        return Math.hypot(solved.x() - latestPlayerX, solved.z() - latestPlayerZ);
    }

    /**
     * 当前最优解：三眼 &gt; 双眼 &gt; 单眼。
     *
     * <p>优先级按「用了几个独立约束」排 —— 三眼用了 3 条射线，是最抗噪的；
     * 单眼本质上是先验驱动的估计，精度最差。</p>
     */
    public static EyeStrongholdSolver.Solved bestSolution(EyeStrongholdSolver.CrossCheck check)
    {
        if (check == null)
        {
            return null;
        }

        if (check.triple() != null) return check.triple();
        if (check.pair() != null) return check.pair();
        return check.single();
    }

    /** 方向指示：目标相对玩家当前视角的方位（角度 + 八向箭头）与距离。 */
    public record Direction(String arrow, double relativeDegrees, double distance)
    {
    }

    /**
     * 计算「要塞相对玩家当前朝向」的方位，供 HUD 画方向指示。
     *
     * <p>角度约定与原版一致：{@code yaw=0} 朝 +Z，{@code yaw=90} 朝 −X；
     * 返回的相对角 {@code -180..180}（正 = 要塞在你的<b>右</b>手边）。</p>
     *
     * @return 方位；没有解或没有玩家时返回 {@code null}
     */
    public static Direction directionToSolution()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            return null;
        }

        // 方向以「当前模式自己的解」为准（切模式 ⇒ 箭头跟着换目标）
        EyeStrongholdSolver.Solved best = latestSolved;

        if (best == null)
        {
            return null;
        }

        double dx = best.x() - player.getX();
        double dz = best.z() - player.getZ();
        double distance = Math.hypot(dx, dz);

        if (distance < 1.0E-3)
        {
            return new Direction("•", 0.0, 0.0);
        }

        // 玩家朝向（原版 yaw：0 = +Z，90 = -X，逆时针为正）
        double yaw = player.getYRot();
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = normalizeDegrees(targetYaw - yaw);

        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        int index = (int) Math.floor(((relative + 22.5 + 360.0) % 360.0) / 45.0) % 8;

        return new Direction(arrows[index], relative, distance);
    }

    /** 把角度规整到 {@code -180..180}。 */
    private static double normalizeDegrees(double degrees)
    {
        double value = degrees % 360.0;

        if (value > 180.0) value -= 360.0;
        if (value < -180.0) value += 360.0;

        return value;
    }

    // ==================================================================
    // 五、小工具
    // ==================================================================

    /** 本地化 + 占位符。 */
    private static String text(String key, Object... args)
    {
        return Component.translatable(key, args).getString();
    }

    /** 坐标取整成字符串（负数也好看）。 */
    private static String coord(double value)
    {
        return Long.toString(Math.round(value));
    }

    /** 距离 / 误差保留一位小数。 */
    private static String radius(double value)
    {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    /** 0..1 → 百分比整数。 */
    private static String percent(double value)
    {
        return Long.toString(Math.round(value * 100.0));
    }

    private static long round(double value)
    {
        return Math.round(value);
    }

    /**
     * 一只飞行中的眼睛的采样缓冲。
     *
     * <p>只记<b>位置</b>序列：方向由「还在移动的那几刻」的位置做 PCA 得到
     * （见 {@link #toRay()} 的说明 —— 位置比网络同步的速度更干净）。</p>
     */
    private static final class Track
    {
        private double[] xs = new double[128];
        private double[] zs = new double[128];
        private int count;
        private int ticks;

        /**
         * 本次投掷的<b>真实原点</b> —— 眼睛第一次出现那一 tick 的玩家坐标。
         *
         * <p>⚠️ 修复 ①（用户实测「都有对应条数射线还是不行，不出结果」）：原先原点取
         * 「第一个采样点」= 眼睛实体坐标，它相对投掷者有一个 ±0.5 格的<b>随机生成偏移</b>
         * （原版 {@code EyeOfEnder} 在 {@code player.getEyePosition()} 上加
         * {@code random.nextDouble()*0.5}）。从 1500 格外看，0.5 格 ≈ 0.02°，
         * 单看不大；但两条射线的交会点会被这个偏移整体平移，而且它同时给每条射线
         * 引入了一段固定基线误差。<b>投掷点是玩家坐标</b>，用它才是物理上正确的原点。</p>
         */
        private double originX;
        private double originZ;
        private boolean hasOrigin;

        /**
         * 是否已经「寿终」—— 采够了 {@link #MAX_SAMPLE_TICKS} tick，之后不会再接受采样。
         *
         * <p>给 {@code tickInternal} 的第二重老化保护用：正常路径上眼睛实体一消失
         * 就会被收尾，但万一它一直留在 {@code entitiesForRendering()} 里
         * （例如网络异常导致实体迟迟不卸载），这个标记能保证 ACTIVE 表不会无限期挂住一条轨迹。</p>
         */
        boolean expired()
        {
            return this.ticks >= MAX_SAMPLE_TICKS;
        }

        /**
         * 记下这条轨迹的<b>投掷点</b>（首次可见那一刻的玩家坐标）。
         *
         * <p>由 {@code sample} 在轨迹刚建立时调用；之后不再改动 —— 眼睛飞出去以后
         * 玩家再怎么移动都与这条射线无关（眼睛的方向由生成那一刻的服务端目标点决定，
         * 客户端每 tick 只做 {@code pos += deltaMovement}）。</p>
         */
        void setOrigin(double playerX, double playerZ)
        {
            if (this.hasOrigin || Double.isFinite(playerX) == false || Double.isFinite(playerZ) == false)
            {
                return;
            }

            this.originX = playerX;
            this.originZ = playerZ;
            this.hasOrigin = true;
        }

        /** @return 本条采样是否被接受（超过 {@link #MAX_SAMPLE_TICKS} 后不再接受） */
        boolean sample(double x, double z)
        {
            if (this.ticks >= MAX_SAMPLE_TICKS)
            {
                return false;
            }

            this.ticks++;

            if (Double.isFinite(x) == false || Double.isFinite(z) == false)
            {
                return false;
            }

            this.ensure(count + 1);
            this.xs[this.count] = x;
            this.zs[this.count] = z;
            this.count++;
            return true;
        }

        private void ensure(int capacity)
        {
            if (capacity <= this.xs.length)
            {
                return;
            }

            int next = Math.max(capacity, this.xs.length * 2);
            this.xs = java.util.Arrays.copyOf(this.xs, next);
            this.zs = java.util.Arrays.copyOf(this.zs, next);
        }

        /**
         * 压成一条射线。
         *
         * <h2>方向为什么用「位置 PCA」而不是「速度平均」（本轮修正）</h2>
         * <p>末影之眼飞约 12 格就停在信号点附近，之后几十 tick里速度模长趋近于 0。
         * 客户端拿到的速度是网络同步的 {@code LpVec3} 定点值，它的分辨率是
         * <b>相对「三分量最大绝对值」</b>的 —— 眼睛停住后竖直分量仍在正负之间收敛，
         * 于是水平两分量的角度误差被放大。离线实测（忠实复现客户端同步语义）：
         * 对同一批采样做「逐样本归一化后平均」，中位方向误差 <b>0.31°</b>；
         * 而只取「还在移动」的采样做位置 PCA，中位方向误差 <b>约 0.005°</b> ——
         * 相差 60 倍。故本实现改用位置 PCA：位置不受那个「相对最大分量」的量化影响。</p>
         *
         * <h2>做法</h2>
         * <ol>
         *   <li>丢掉「相邻采样位移小于 {@link EyeStrongholdSolver#MIN_STEP} 格」的采样 ——
         *       这些点代表眼睛已经停住（或网络同步重复），对方向没有信息量，留着只会把
         *       PCA 主方向往「停住的那个位置」拉；</li>
         *   <li>对保留下来的位置做 PCA（{@link EyeStrongholdSolver#fitRay}）；</li>
         *   <li>用「首个保留采样 → 末个保留采样」的行进方向定向（PCA 特征向量的符号不定），
         *       并复用 {@link EyeStrongholdSolver#isUsableDirection} 做退化拒绝。</li>
         * </ol>
         *
         * <p>原点优先用「投掷点的玩家坐标」；万一没取到，退回首采样点。</p>
         */
        EyeStrongholdSolver.Ray toRay()
        {
            if (this.count < 2)
            {
                return null;
            }

            // ---- ① 只保留「眼睛确实在移动」的采样 ----
            double[] movedX = new double[this.count];
            double[] movedZ = new double[this.count];
            int moved = 0;

            for (int i = 0; i < this.count; i++)
            {
                if (i > 0)
                {
                    double step = Math.hypot(this.xs[i] - this.xs[i - 1], this.zs[i] - this.zs[i - 1]);

                    if (step < EyeStrongholdSolver.MIN_STEP)
                    {
                        continue; // 停住 / 重复同步：不参与方向拟合
                    }
                }

                movedX[moved] = this.xs[i];
                movedZ[moved] = this.zs[i];
                moved++;
            }

            // 移动采样不足（正常投掷不会发生）⇒ 退回全部采样，让下面的退化判据去拒绝
            if (moved < 2)
            {
                movedX = java.util.Arrays.copyOf(this.xs, this.count);
                movedZ = java.util.Arrays.copyOf(this.zs, this.count);
                moved = this.count;
            }

            double[] px = java.util.Arrays.copyOf(movedX, moved);
            double[] pz = java.util.Arrays.copyOf(movedZ, moved);
            EyeStrongholdSolver.Ray fitted = EyeStrongholdSolver.fitRay(px, pz);

            if (fitted == null)
            {
                XtweakLog.debug(FEATURE_ID, "轨迹收尾",
                        "本次投掷的轨迹不足以拟合方向（采样 {} tick，可用 {} 点），已忽略",
                        this.count, moved);
                return null;
            }

            double dirX = fitted.dirX();
            double dirZ = fitted.dirZ();

            // ---- ② 与「移动段的首 → 末」定向 ----
            double travelX = px[moved - 1] - px[0];
            double travelZ = pz[moved - 1] - pz[0];
            double span = Math.hypot(travelX, travelZ);

            if (dirX * travelX + dirZ * travelZ < 0.0)
            {
                dirX = -dirX;
                dirZ = -dirZ;
            }

            // ---- ③ 退化拒绝：方向必须能解释「眼睛实际往哪飞」 ----
            if (span > 0.5
                    && EyeStrongholdSolver.isUsableDirection(dirX, dirZ, travelX, travelZ) == false)
            {
                XtweakLog.debug(FEATURE_ID, "轨迹收尾",
                        "方向 ({}, {}) 与实际行进 ({}, {}) 不一致，已忽略",
                        round(dirX), round(dirZ), round(travelX), round(travelZ));
                return null;
            }

            // 原点优先用「投掷点的玩家坐标」，拿不到时退回首采样点
            double ox = this.hasOrigin ? this.originX : this.xs[0];
            double oz = this.hasOrigin ? this.originZ : this.zs[0];
            return new EyeStrongholdSolver.Ray(ox, oz, dirX, dirZ, this.count, span);
        }
    }
}
