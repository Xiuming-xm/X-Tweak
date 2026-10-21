package ink.xiuming.xtweak.feature.debug;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * <b>「高亮测试」的状态机</b>（调试分类）—— 右键方块加入 / 取消高亮。
 *
 * <h2>它到底在测什么</h2>
 *
 * <p>本模组有四类世界内高亮（范围填充选区、容器填充、活塞破坏、睡眠怪物方框），
 * 它们共用同一套底座：{@code LevelRenderer.submitEntities} 的出口拿
 * {@code SubmitNodeCollector} 提交自定义几何，管线走原版 {@code LINES} /
 * {@code DEBUG_FILLED_BOX}。这套底座有两个「只在特定环境下才露头」的坑：</p>
 *
 * <ul>
 *   <li><b>光影</b>：Iris 开着光影包时会按自己的覆盖列表重定向管线，
 *       没被覆盖的管线会 {@code Missing program}，几何整片消失；</li>
 *   <li><b>深度测试</b>：高亮默认参与深度测试，被地形挡住就看不见 ——
 *       有些「高亮不见了」其实是画出来了、只是被墙挡住了。</li>
 * </ul>
 *
 * <p>于是这个功能把「一个方块 + 两种深度策略 + 两种几何」摆到玩家面前：
 * 开关一拨就能看出问题出在<b>管线</b>还是<b>深度</b>。它<b>不改变任何游戏行为</b>，
 * 只往客户端内存里记坐标，所以归「调试」分类。</p>
 *
 * <h2>状态存在哪</h2>
 *
 * <p>{@code Map<维度, LinkedHashSet<BlockPos>>}：</p>
 * <ul>
 *   <li><b>按维度分开</b> —— 同一个 (x,y,z) 在主世界和下界是两个不同的位置，
 *       合在一起会画出「幽灵高亮」；换维度时也天然不会串。</li>
 *   <li><b>LinkedHashSet</b> —— 去重（同一格右键两次就是「取消」，不需要额外判重），
 *       且保持插入顺序（渲染顺序稳定，闪烁更少）。</li>
 *   <li><b>只存不可变 BlockPos</b> —— {@code BlockPos.immutable()} 之后不会因为
 *       复用 MutableBlockPos 而被改掉。</li>
 * </ul>
 *
 * <p>全部是<b>客户端内存</b>：不写存档、不发包、不碰服务端，退出游戏就没了。</p>
 *
 * <h2>为什么右键不拦截</h2>
 *
 * <p>记录动作挂在 {@code MultiPlayerGameMode#useItemOn} 的 HEAD，但<b>不 cancel</b>：
 * 右键箱子照样开箱、右键地面照样放方块。理由是这个功能是「观察器」而不是「工具模式」——
 * 一旦拦截，玩家开着它就没法正常玩了，而开着它排查渲染问题恰恰需要正常操作世界。</p>
 */
public final class BlockHighlightTest
{
    private static final String LOG_TAG = "高亮测试";

    /**
     * 单个维度最多记多少格。
     *
     * <p>右键是手工一个个点的，正常使用很难过百；这个上限只是防止
     * 「连点 + 忘关」把集合撑爆（每格一次 AABB + 一次提交，几千格会明显掉帧）。</p>
     */
    private static final int MAX_TARGETS_PER_DIMENSION = 4096;

    private static final Map<ResourceKey<Level>, LinkedHashSet<BlockPos>> TARGETS = new LinkedHashMap<>();

    private BlockHighlightTest()
    {
    }

    /** 父开关（{@code blockHighlightTest}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BLOCK_HIGHLIGHT_TEST.getBooleanValue();
    }

    /** 由 {@code XTweakConfigs.Features} 的静态块调用：挂「一键清空」热键。 */
    public static void installHotkeyCallbacks()
    {
        PersonalConfig.BlockHighlightTest.CLEAR_ALL.getKeybind().setCallback((action, key) ->
        {
            int removed = clearAll();
            XtweakLog.info(LOG_TAG, "清空", "已清掉 {} 个高亮方块", removed);
            return true;
        });
    }

    /**
     * 右键方块：有则取消、无则加入。
     *
     * <p>由 {@code MultiPlayerGameModeMixin} 在 {@code useItemOn} 的 HEAD 调用；
     * 开关关着时第一行就返回，不分配任何对象。</p>
     *
     * @return {@code true} 表示这一格现在是「已高亮」状态
     */
    public static boolean toggle(ResourceKey<Level> dimension, BlockPos pos)
    {
        if (isEnabled() == false || dimension == null || pos == null)
        {
            return false;
        }

        LinkedHashSet<BlockPos> targets = TARGETS.computeIfAbsent(dimension, key -> new LinkedHashSet<>());
        BlockPos immutable = pos.immutable();

        // remove 成功 = 本来就在列表里 → 本次是「取消」
        if (targets.remove(immutable))
        {
            return false;
        }

        // 超出上限时挤掉最早的一格（LinkedHashSet 的迭代顺序 = 插入顺序）
        while (targets.size() >= MAX_TARGETS_PER_DIMENSION)
        {
            targets.remove(targets.iterator().next());
        }

        targets.add(immutable);
        return true;
    }

    /** 当前维度的高亮坐标（只读视图；没有记录时返回空集合，调用方不必判空）。 */
    public static Set<BlockPos> targetsOf(ResourceKey<Level> dimension)
    {
        LinkedHashSet<BlockPos> targets = TARGETS.get(dimension);

        return targets == null ? Set.of() : targets;
    }

    /** 清空全部维度，返回清掉的格数。 */
    public static int clearAll()
    {
        int removed = 0;

        for (LinkedHashSet<BlockPos> targets : TARGETS.values())
        {
            removed += targets.size();
        }

        TARGETS.clear();
        return removed;
    }
}
