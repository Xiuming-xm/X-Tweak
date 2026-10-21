package ink.xiuming.xtweak.feature.piston;

import java.util.List;

import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import ink.xiuming.xtweak.gui.list.ListConfigBase;
import ink.xiuming.xtweak.gui.list.ListEntryKind;

/**
 * 「活塞强制破坏」两个功能（手动 / 自动）<b>共用</b>的配置项。
 *
 * <h2>为什么单独放一个类</h2>
 *
 * <p>破坏白名单与节流目标是手动单格与自动批量的共同前提，两边必须共用同一份——
 * 也就是<b>同一个配置对象</b>。白名单本身是「列表控件」（可搜索、逐条增删、带图标），
 * 而同一个列表对象在一个页面里出现两次会一起展开、子行画两遍，所以界面上只在
 * 自动功能那一组显示它的标题行，手动页不再重复显示；功能侧两边仍然读同一个对象。</p>
 *
 * <p>如果把这些对象定义在其中一个功能类里，另一个功能类引用它时就会形成
 * 「配置类之间互相初始化」的静态初始化依赖；本工程对 clinit 循环是零容忍的，
 * 所以把它们单独放在这里：两个功能类都只依赖本类，本类不依赖任何功能类，
 * 依赖方向始终是单向的。</p>
 *
 * <h2>为什么没有「挖掘策略」了</h2>
 *
 * <p>实机验证后固定走「自动节流」（用玩家最快的镐 + 门控最后一次调用），不再暴露
 * 强制空手 / 实验开关 / 跳过断信号这些选择项；唯一保留的调参项是节流目标。</p>
 */
public final class PbSharedConfig
{
    /** 「秒破判定刻数」默认值（{@link #TORCH_MAX_MINE_TICKS} 的缺省与钳制基准）。 */
    public static final int DEFAULT_INSTANT_MINE_TICKS = 8;

    /** 清理加速阈值默认百分比（{@link #CLEANUP_PROGRESS_THRESHOLD} 的缺省）。 */
    public static final int DEFAULT_CLEANUP_THRESHOLD = 70;

    /** 正戏提前收尾阈值默认百分比（{@link #MINE_PROGRESS_THRESHOLD} 的缺省）。 */
    public static final int DEFAULT_MINE_THRESHOLD = 70;
    /**
     * 可破方块的白名单（列表配置，默认三项）。
     *
     * <p>判断的是「目标方块本身」：id 在这个列表里才允许用活塞强制破坏。
     * 界面上展开成一条条方块（图标 + 名字），可搜索、逐条增删；不再手写逗号分隔串。
     * 落盘仍是<b>单个逗号分隔字符串</b>（旧版就是这个格式），所以升级 / 回退都不丢配置。
     * 不存在的 id 会被忽略并记一条一次性日志，不会让功能失效。</p>
     */
    public static final ListConfigBase WHITELIST = new ListConfigBase(
            "pistonForceBreakWhitelist",
            "白名单 —— 可破方块的 id 列表[默认：基岩、末地传送门框架、强化深板岩]；手动与自动共用同一份",
            ListEntryKind.BLOCK, ListConfigBase.ValueFormat.COMMA_STRING,
            List.of("minecraft:bedrock", "minecraft:end_portal_frame", "minecraft:reinforced_deepslate"))
            .apply("xtweak.config");

    /**
     * 节流的目标完成 tick 数（默认 4，范围 2~10）。
     *
     * <p>数值越大，破坏完成得越晚、与服务端时间轴的余量越大，但也越慢；默认 4 是
     * 「比原版 destroyDelay 的 5 tick 略早一点、又留出服务端估算余量」的折中。</p>
     */
    public static final ConfigInteger THROTTLE_TICKS = new ConfigInteger(
            "pistonForceBreakThrottleTicks", 2, 2, 10,
            "节流目标[游戏刻] —— 慢镐完成前额外等待的安全余量[默认 2，范围 2~10；快镐不受影响]")
            .apply("xtweak.config");

    /** 激励源：拉杆（需要点击通电）/ 红石火把（放下即亮，断电走裸包）。 */
    public static final ConfigOptionList SIGNAL_SOURCE = new ConfigOptionList(
            "pistonForceBreakSignalSource", PbSignalSource.LEVER,
            "激励源 —— 拉杆[默认] / 红石火把[放下即亮；必须能秒破活塞，否则拒绝执行]")
            .apply("xtweak.config");

    /**
     * 「快速路径参考刻数」—— 最好的镐挖掉活塞需要几刻以内时，红石火把模式走快速路径。
     *
     * <p>默认 {@value #DEFAULT_INSTANT_MINE_TICKS} tick（范围 2~20）。<b>2026-10-20 起它不再是准入/拒绝条件</b>：
     * 依据 Fabric-Bedrock-Miner 的源码级分析，无头活塞的最后一击只要求「断信号 / 挖活塞 / 放新活塞」
     * 同 tick，镐速只决定走快速路径还是节流路径。超过这个刻数也照样执行（慢镐走节流）。</p>
     */
    public static final ConfigInteger TORCH_MAX_MINE_TICKS = new ConfigInteger(
            "pistonForceBreakTorchMaxMineTicks", DEFAULT_INSTANT_MINE_TICKS, 2, 20,
            "快速路径参考刻数 —— 最好的镐挖掉活塞在这么多刻以内时走快速路径；超过也仍可执行（慢镐走节流），"
                    + "不再作为拒绝条件[默认 8，范围 2~20；效率 V 约 2 tick]")
            .apply("xtweak.config");

    /** 失败重试次数（默认 3，范围 0~10；只作用于批量，手动触发不自动重试）。 */
    public static final ConfigInteger MAX_RETRIES = new ConfigInteger(
            "pistonForceBreakMaxRetries", 3, 0, 10,
            "失败重试次数 —— 某格破坏失败后重新排队再试的次数，超过就跳过[默认 3，范围 0~10；手动触发不重试]")
            .apply("xtweak.config");

    /** 加速模式：用白名单里的方块当拉杆附着物，清理先破支撑让拉杆自动掉落。 */
    public static final ConfigBoolean FAST_SUPPORT = new ConfigBoolean(
            "pistonForceBreakFastSupport", false,
            "加速模式 —— 用「附着方块白名单」里的方块当拉杆支撑，清理先破支撑让拉杆自动掉落[默认关]")
            .apply("xtweak.config");

    /** 加速模式的附着方块白名单（按顺序挑玩家有货且当前工具能秒破的）。 */
    public static final ListConfigBase SUPPORT_BLOCKS = new ListConfigBase(
            "pistonForceBreakSupportBlocks",
            "附着方块白名单 —— 加速模式下按顺序挑第一个「背包有货且当前最好工具能秒破」的方块当拉杆支撑[默认粘液块]",
            ListEntryKind.BLOCK, ListConfigBase.ValueFormat.JSON_ARRAY,
            List.of("minecraft:slime_block"))
            .apply("xtweak.config");

    /**
     * 挖掘加速开关（默认开；同时作用于「第一次破坏活塞」与「清理自己放的方块」）。
     *
     * <p>关掉 = 完全回到原版行为（进度条挖满 100% 才发出 STOP），用于排查问题。</p>
     */
    public static final ConfigBoolean CLEANUP_ACCELERATION = new ConfigBoolean(
            "pistonForceBreakCleanupAcceleration", true,
            "挖掘加速 —— 破坏活塞与清理自己放的方块时，进度到「挖掘加速阈值」就提前收尾，不等进度条挖满"
                    + "[默认开；关掉 = 完全原版行为]")
            .apply("xtweak.config");

    /**
     * <b>挖掘加速阈值</b>（百分比，默认 70，范围 70~100）—— 破坏活塞与清理共用这一个值。
     *
     * <h2>为什么下限是 70</h2>
     *
     * <p>服务端 {@code ServerPlayerGameMode} 的 STOP 判定里有一个<b>硬编码的 {@code 0.7f}</b>
     * （javap 实测：{@code ldc_w #392 // float 0.7f} → {@code fcmpl} → {@code iflt}）。
     * 低于 70 时客户端会「以为挖完了」而服务端直接拒绝 ⇒ 方块还在、进度条却清零（假成功，
     * 比慢更糟）。所以 70 是硬下限，不是偏好。</p>
     *
     * <h2>为什么快镐与慢镐都该早点收尾</h2>
     *
     * <p>这条规则是<b>服务端</b>的，与客户端用什么工具无关 —— 效率镐挖活塞每刻 0.2~0.76
     * （3~5 刻就满），空手每刻 0.022（45 刻才满）。既然服务端 70% 就认，两者都没必要挖满。
     * 2026-10-20 之前的实现只在快镐路径上做了提前收尾，慢镐仍被一条
     * {@code 服务端理论进度 >= 1.15} 的旧闸挡住 ⇒ 用户看到「慢镐还是挖满才破」。</p>
     */
    public static final ConfigInteger MINE_PROGRESS_THRESHOLD = new ConfigInteger(
            "pistonForceBreakMineProgressThreshold", 70, 70, 100,
            "挖掘加速阈值[%%] —— 破坏活塞与清理自己放的方块时，客户端进度到这个百分比就发 STOP 收尾，"
                    + "不等进度条挖满[默认 70，范围 70~100；不能低于 70，因为服务端 STOP 门槛硬编码就是 70%]")
            .apply("xtweak.config");

    /** 破块高亮开关（默认开；纯客户端渲染，不参与功能逻辑）。 */
    public static final ConfigBoolean HIGHLIGHT = new ConfigBoolean(
            "pistonForceBreakHighlight", true,
            "破块高亮 —— 在世界里框出正在处理的基岩：青色=正常，橙色=已够不着需要靠近[默认开]")
            .apply("xtweak.config");

    /** 节流目标 tick 数（钳到配置区间内）。 */
    public static int throttleTicks()
    {
        return Math.max(2, Math.min(10, THROTTLE_TICKS.getIntegerValue()));
    }

    /**
     * <b>挖掘加速阈值</b>（0~1）—— 破坏活塞与清理共用这一个值。
     *
     * <p>把百分比配置转成原版 {@code destroyProgress} 能直接比的大小；<b>硬钳到 0.70~1.0</b>，
     * 因为服务端 STOP 门槛就是 0.7：低于它只会「客户端以为挖完、服务端拒绝」。</p>
     */
    public static float mineProgressThreshold()
    {
        // 开关关掉 ⇒ 返回 1.0 = 完全原版行为（必须挖满）。
        if (CLEANUP_ACCELERATION.getBooleanValue() == false)
        {
            return 1.0F;
        }

        int percent;

        try
        {
            percent = Math.max(70, Math.min(100, MINE_PROGRESS_THRESHOLD.getIntegerValue()));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            percent = DEFAULT_MINE_THRESHOLD;
        }

        return percent / 100.0F;
    }

    /** {@link #mineProgressThreshold()} 的别名（清理阶段沿用旧名，语义已是同一个值）。 */
    public static float cleanupProgressThreshold()
    {
        return mineProgressThreshold();
    }

    /** 服务端接受 STOP 的硬门槛（{@code ServerPlayerGameMode} 字节码里的 {@code 0.7f}）。 */
    public static final float SERVER_STOP_THRESHOLD = 0.7F;

    private PbSharedConfig()
    {
    }
}
