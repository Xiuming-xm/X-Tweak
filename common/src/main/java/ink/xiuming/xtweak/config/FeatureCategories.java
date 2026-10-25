package ink.xiuming.xtweak.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 一级功能的<b>分类表</b> —— 决定每个功能出现在配置界面的哪个页签里。
 *
 * <h2>为什么这里只存字符串 id，不存配置对象</h2>
 *
 * <p><b>本类存的是配置 id（如 {@code "clientHarvest"}），不是
 * {@code XTweakConfigs.Features.CLIENT_HARVEST} 那个对象。</b>这是一个必须守住的约束，
 * 原因是 Java 的静态初始化顺序：</p>
 *
 * <pre>
 * 若本类持有 Features 的静态字段引用：
 *   Features.&lt;clinit&gt; ──► FeatureCategories.&lt;clinit&gt; ──► 读 Features.CLIENT_HARVEST
 *        ▲                                                          │
 *        └──────────────── 触发 Features 的初始化 ◄──────────────────┘
 *
 * 结果：先从 FeatureCategories 进入时，Features 尚未初始化完，
 *      OPTIONS 仍是 null ⇒ ImmutableList.addAll(null) ⇒ NPE ⇒ 启动崩。
 * </pre>
 *
 * <p>改成字符串之后，本类的 {@code <clinit>} 只碰自己的常量，<b>不触发任何别的类初始化</b>，
 * 依赖方向变成单向（本类 → 无）。真正的对象由 {@link #optionsOf} 在<b>调用时</b>
 * 从 {@link XTweakConfigs.Features#OPTIONS} 过滤得到，那时配置表一定已经建好。</p>
 *
 * <h2>单一真相源</h2>
 *
 * <p>「有哪些一级功能」只有 {@code Features.OPTIONS} 一处；本类只回答「它属于哪一类」。
 * 所以加新功能时：字段 → 加进 {@code OPTIONS} → 在下面某个分类里登记它的 id。
 * 漏了最后一步，{@link #validate()} 会在启动日志里报 ERROR（不会悄悄消失）。</p>
 *
 * <p>分类只影响<b>展示</b>：不改任何功能的运行时行为，也不改配置的读写格式，
 * 老配置文件读进来仍然原样生效。</p>
 */
public final class FeatureCategories
{
    /** 功能分类；声明顺序 = 配置界面页签顺序。 */
    public enum Category
    {
        /**
         * 通用 —— <b>不属于任何单个功能</b>，而是多个功能共用的外观与参数。
         *
         * <p>目前只有「高亮方式」：范围填充 / 容器填充 / 活塞破坏 / 睡眠怪物
         * 这几类高亮框的颜色、粗细、是否穿透渲染、是否渲染面，
         * 原本是各写各的常量（白框 / 蓝框 / 橙框），想改一次得改四处。
         * 收进「通用」后，玩家在一处就能统一调。</p>
         */
        /**
         * <b>全部</b>（2026-10-23 新增）—— 把所有一级功能按其它分类的原顺序排在一起，方便搜索；
         * 它不是真正的分类，不参与 validate() 的归属核对。声明在最前面 ⇒ 页签排第一个。
         */
        ALL,

        GENERAL,
        /** 轻自动化 —— 在某个时刻自动替玩家完成一次操作。 */
        AUTO,
        /** 移动 —— 改变玩家怎么走、怎么跳、怎么爬，以及方块/状态对移动的拖慢。 */
        MOVEMENT,
        /** 显示 —— 改屏幕上或世界里看得见的东西，只碰渲染。 */
        DISPLAY,
        /** 操作 —— 让一次具体的交互更顺手，不改变游戏规则。 */
        OPERATION,
        /** 修复 —— 修原版缺陷，或去掉挡路的一道确认。 */
        FIX,
        /** 持久化 —— 把某个状态记住，下次接着用。 */
        PERSISTENCE,
        /** 特殊 —— 原版没有、也不属于自动化的独立能力。 */
        SPECIAL,
        /** 安全 —— 防止别人借原版通道探测本机。 */
        SECURITY,
        /** 性能 —— 改变画多少/算多少，不改变画成什么样。 */
        PERFORMANCE,
        /** 调试 —— 只输出诊断信息，不改变游戏行为；用来观察/测量。 */
        DEBUG;

        /** 页签语言键后缀，例如 {@code xtweak.gui.tab.auto}。 */
        public String translationKey()
        {
            return "xtweak.gui.tab." + this.name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 热键分类语言键，例如 {@code xtweak.hotkeys.category.auto}。 */
        public String hotkeyCategoryKey()
        {
            return "xtweak.hotkeys.category." + this.name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 分类 → 该分类下的配置 id（顺序 = 该页签内的行顺序）。
     *
     * <p>用 {@link LinkedHashMap} 保持声明顺序。id 必须与
     * {@code XTweakConfigs.Features} 里 {@code new ConfigXxx("这个 id", ...)} 的第一个参数
     * 完全一致 —— {@link #validate()} 会逐个核对。</p>
     */
    private static final Map<Category, ImmutableList<String>> BY_CATEGORY = build();

    private FeatureCategories()
    {
    }

    private static Map<Category, ImmutableList<String>> build()
    {
        Map<Category, ImmutableList<String>> map = new LinkedHashMap<>();

        map.put(Category.GENERAL, ImmutableList.of(
                // 高亮方式：统一设置三类高亮框（框选白框 / 工作蓝框 / 错误橙框）的
                // 颜色、粗细、是否穿透渲染、是否渲染面
                "highlightStyle",
                // 从背包中取出物品：所有功能共用的「不在快捷栏时从主背包换出」总开关
                "searchBackpack",
                // 使用 YACL 风格界面：只改配置界面的页签外观与背景，不改功能行为
                "yaclStyleConfig"
        ));

        map.put(Category.AUTO, ImmutableList.of(
                // 客户端收割：右键成熟的作物直接收割并补种
                "clientHarvest",
                // 自动农夫：种植 + 骨粉催熟 + 收割
                "farmAutoFarmer",
                // 自动除草：清掉范围内的杂草 / 枯叶 / 花丛
                "farmAutoWeed",
                // 自动喂食：手上拿着喂食表里的食物时自动喂范围内的动物
                "farmAutoFeed",
                // 自动剪毛：手上拿着剪刀时自动给范围内的羊剪毛
                "farmAutoShear",
                // 自动钓鱼：自动收竿并重新抛竿
                "farmAutoFishing",
                // 附魔台自动补青金石：打开附魔台时把青金石槽补满
                "enchantTableAutoLapis",
                // 精确台阶破坏：拆掉瞄着的那一半，另一半自动补回
                "preciseSlabBreaking",
                // 无限鞘翅耐久：周期性换胸甲规避耐久消耗
                "elytraDurability",
                // 猪灵防仇恨：范围内自动换金装
                "piglinGoldArmor",
                // 鞘翅弹跳：擦地瞬间自动补一次速度脉冲并续滑翔
                "elytraBounce",
                // 手动活塞强制破坏：按热键对准星那一格做一次强制破坏（无选区 / 批量）
                "manualPistonForceBreak",
                // 自动活塞强制破坏：框选/选择区域后自动逐格强制破坏白名单方块
                "pistonForceBreak",
                // 容器填充：复制/粘贴白名单容器内容（先模拟、静默开箱、逐格修复）
                "containerFill",
                // 范围填充：两点框选，普通/马赛克批量填充
                "areaFill"
        ));

        map.put(Category.MOVEMENT, ImmutableList.of(
                "multiDirectional",
                "stepHeight",
                "extraClimbable",
                "climbAcceleration",
                "climbableNoSlowdown",
                "shallowSwimming",
                "freestyle",
                "moveRuleNoUsingItemSlowdown",
                "moveRuleNoSneakSlowdown",
                "moveRuleNoFluidPush",
                "moveRuleNoCobwebSlowdown",
                "moveRuleNoIceSlipperiness",
                "moveRuleNoSoulSandSlowdown",
                "moveRuleNoHoneySlowdown",
                "moveRuleNoSlimeSlowdown",
                "moveRuleNoJumpDelay",
                // 创造无方块碰撞（2026-10-23 从「特殊」移来：它改变的是玩家怎么移动，
                // 和上面这一串移动规则同类；纯客户端，依赖服务端不校验创造玩家位置）
                "creativeNoBlockCollision"
        ));

        map.put(Category.DISPLAY, ImmutableList.of(
                // 相机微偏移：按移动速度给相机加视角旋转/位置偏移（只影响观感）
                "cameraOffset",
                "entityEyeLine",
                // 实体数量显示：HUD 上按类型统计已加载区块里的实体
                "entityCountDisplay",
                "nightVisionFade",
                "centeredCrosshair",
                "dropStyle",
                "axolotlVariants",
                "preciseHearts",
                "mergedBlockOutlines",
                "shieldStance",
                "stackedBars",
                "armorDetailBars",
                "ridingBarsKeeper",
                "sleepMonsterHighlight",
                "armorSeeThrough",
                "wingTrail",
                // 禁用埋入方块覆盖层：被埋在方块里时不再糊一层方块贴图
                "embeddedBlockOverlay",
                // 传送淡入淡出：被传送时画面一黑再慢慢亮起
                "teleportFade",
                // 龙蛋瞬移高亮：右键龙蛋后框出落点并报坐标
                "dragonEggTeleportHighlight"
        ));

        map.put(Category.OPERATION, ImmutableList.of(
                "breakFree",
                "boatFreeView",
                "screenshotToClipboard",
                "fasterGuiScrolling",
                "cropBreakGuardBreaking",
                "signClickThrough",
                // 攻击不打断疾跑：挥刀后继续保持疾跑（不改变攻击本身的结算）
                "attackCanSprint",
                // 生存全投影功能：生存模式下也能切换投影模组的全部 9 种工具模式
                //（软依赖 Litematica，未安装时不可开启）
                "survivalToolModes"
        ));

        map.put(Category.FIX, ImmutableList.of(
                "noCommandConfirm",
                "buttonFix",
                "skipPackCompatCheck",
                // GUI持续使用修复：开背包/暂停不再残留物品使用状态（MC-306119/306147）
                "guiUseFix",
                // 近距离实体优先交互：贴脸时优先点实体而不是背后的方块
                "spearInteractionFix",
                // 双击无法放回修复：修 MC-306262（双击收集同类物品后短时间内无法放回）
                "doubleClickRestoreFix",
                // 按键绑定连点修复：攻击/交互键绑到键盘后长按不再高频点击
                "keybindRepeatFix",
                // 长按丢弃修复：按住丢弃键连续丢时，按别的键不会中断
                //（原版靠系统按键重复驱动，窗口系统只重复最近按下的键）
                "holdToDropFix",
                // OpenGL 错误日志去重：修 MC-148346（同一条 OpenGL 调试日志刷屏）
                "glErrorLogFilter",
                // 切石机空点击音效修复：修 MC-149032（点空白配方格也响选择音效）
                "stonecutterClickSoundFix",
                // 书页上限翻页音效修复：修 MC-166792（第 100 页仍显示右箭头并响翻页音效）
                "bookPageLimitSoundFix",
                // TNT 点燃音效修复：修 MC-207916（打火石/火焰弹点 TNT 没有使用音效）
                "tntIgniteSoundFix"
        ));

        map.put(Category.PERSISTENCE, ImmutableList.of(
                "modListScrollMemory",
                "optionsKeepUnknown",
                "inventorySearchMemory",
                "malilibScrollMemory",
                "configFavorites"
        ));

        map.put(Category.SPECIAL, ImmutableList.of(
                // 无冷却弩：MC-299193 切槽跳过 use_cooldown / MC-306408 提前松手
                "crossbowNoCooldown",
                "eyeStrongholdFinder",
                "noFallDamage",
                "localFlight",
                "unlockedCamera",
                "forceCrit",
                // 阈值挖掘：客户端进度到阈值就提前发 STOP（原版要挖满 100%）。
                // 这是改写「挖掘完成判定」的独立能力，不替玩家做任何决策，所以归「特殊」。
                "thresholdMining",
                // ↓ 2026-10-21 从「性能」挪来：这四项都是「改变与服务器的连接行为」，
                //   本质是改网络语义而不是省帧数，放在「性能」页签里名不副实。
                // 禁用连接超时：服务端一时没响应时不再因读超时断开连接
                "disableConnectionTimeout",
                // 禁用数据包踢出：无法解码的数据包只丢弃、不让整条连接断开
                "disablePacketKick",
                // 强制进入服务器：跳过 Fabric 注册表同步
                "forceJoinServer",
                // 禁用网络协议错误：单个数据包处理失败时只记录日志、不触发断开
                "disableNetworkProtocolError",
                // 举盾交互不冲突：绕开客户端「使用物品时吞掉左键」的输入门槛，
                // 攻击/冲刺包与原版一模一样。性质上属于「解除原版限制」，所以归「特殊」
                "shieldInteractionFix"
        ));

        map.put(Category.DEBUG, ImmutableList.of(
                // 显示挖掘耗时：挖完一个方块后在动作栏报出本次耗时
                "showMiningTime",
                // 高亮测试：右键方块加入高亮，用来肉眼验证渲染管线/深度测试
                "blockHighlightTest",
                // 日志等级：控制输出多详细的日志（WARN/ERROR 永远输出）
                "logLevel",
                // 显示示例页签：配置界面各种控件类型的演示页（默认隐藏）
                "showExampleTab",
                // 显示测试项目：把尚未完成、已知有问题的功能显示出来（默认隐藏）；
                // 打开后这些功能名显示为蓝色
                "showTestProjects",
                "storageLoadAccel",
                // 强制关闭加载屏幕：跳过启动画面淡入/进度条，并允许加载中提前交互
                "skipLoadingScreen"
        ));

        map.put(Category.SECURITY, ImmutableList.of(
                "blockExploitProbe",
                // 实体体积崩溃防护：MC-305468 超大 Size/scale 可远程崩客户端
                "entityScaleGuard",
                // 常见崩溃拦截：渲染失败时跳过该对象、游戏继续（防止被异常数据远程崩掉）
                "crashGuard"
        ));

        map.put(Category.PERFORMANCE, ImmutableList.of(
                "entityStacking",
                "blockEntityCulling",
                "textureOptimization",
                // 展示框渲染优化：跳过地图/物品的每帧模型解析与提交
                "itemFrameOptimization",
                // MiniHUD 掉帧优化：HUD 行重建挪到后台线程（软依赖）
                "optMiniHud",
                // 多线程投影加载：Litematica 数据加载挪到后台线程（软依赖，默认关）
                "asyncLitematicaLoad",
                // Iris 调试管线兼容：修复 DEBUG_FILLED_BOX 在光影下缺失 program
                "irisDebugPipelineFix"
        ));

        // 「全部」：按分类枚举顺序拼接（排除自身），顺序 = 其它分类的原顺序。

         java.util.List<String> allIds = new java.util.ArrayList<>();


         for (Category category : Category.values())

         {

             if (category == Category.ALL)

             {

                 continue;

             }


             ImmutableList<String> ids = map.get(category);


             if (ids != null)

             {

                 allIds.addAll(ids);

             }

         }


         map.put(Category.ALL, ImmutableList.copyOf(allIds));


         return map;
    }

    /** 某个分类下的配置 id（只读）。 */
    public static ImmutableList<String> idsOf(Category category)
    {
        return BY_CATEGORY.getOrDefault(category, ImmutableList.of());
    }

    /** 全部分类，按页签顺序。 */
    public static ImmutableList<Category> allCategories()
    {
        return ImmutableList.copyOf(BY_CATEGORY.keySet());
    }

    /**
     * 从完整配置表里挑出某个分类的项，<b>保持配置表原有的相对顺序</b>。
     *
     * <p>注意「保持原顺序」这一点：分类表里的 id 顺序只用于「哪些 id 属于这一类」，
     * 真正的显示顺序跟着 {@code Features.OPTIONS} 走。这样排序规则只有一处，
     * 不会出现「分类表里的顺序」和「OPTIONS 里的顺序」互相矛盾。</p>
     *
     * @param category 目标分类
     * @param all      完整配置表（通常是 {@code XTweakConfigs.Features.OPTIONS}）
     * @return 该分类的配置项；不会为 null
     */
    public static List<IConfigBase> optionsOf(Category category, List<? extends IConfigBase> all)
    {
        ImmutableList<String> ids = idsOf(category);
        List<IConfigBase> out = new ArrayList<>(ids.size());

        if (all == null)
        {
            return out;
        }

        for (IConfigBase config : all)
        {
            if (config != null && ids.contains(config.getName()))
            {
                out.add(config);
            }
        }

        return out;
    }

    /**
     * 自查：{@code Features.OPTIONS} 里的每一项<b>恰好</b>属于一个分类，
     * 且分类表里没有写错的 id。
     *
     * <p>三类问题都会报 ERROR（只报错、不抛异常 —— 分类表有问题不该让游戏起不来）：</p>
     * <ul>
     *   <li><b>漏登记</b>：功能不在任何分类里 ⇒ 它在界面上会消失；</li>
     *   <li><b>重复登记</b>：同一个 id 出现在两个分类里 ⇒ 它会被显示两遍；</li>
     *   <li><b>id 打错</b>：分类表里的 id 在配置表里找不到 ⇒ 那一行永远不会出现。</li>
     * </ul>
     *
     * <p><b>调用时机很重要</b>：必须在 {@code Features} 初始化完成之后调用
     * （配置读取阶段即可），否则读到的是半成品。</p>
     */
    public static void validate()
    {
        List<? extends IConfigBase> all = XTweakConfigs.Features.OPTIONS;
        Map<String, Integer> seen = new LinkedHashMap<>();
        List<String> unknown = new ArrayList<>();

        for (Category category : allCategories())
{
// 「全部」是聚合页，条目与其它分类重复，跳过归属/重复核对。
if (category == Category.ALL)
{
    continue;
}

for (String id : idsOf(category))
            {
                seen.merge(id, 1, Integer::sum);

                if (findById(all, id) == null)
                {
                    unknown.add(category.name() + ":" + id);
                }
            }
        }

        for (String id : unknown)
        {
            XtweakLog.error("配置分类", "自查",
                    "分类表里的 id [{}] 在功能表里找不到（拼错了？），该项不会出现在界面上", id);
        }

        for (Map.Entry<String, Integer> e : seen.entrySet())
        {
            if (e.getValue() > 1)
            {
                XtweakLog.error("配置分类", "自查",
                        "功能 [{}] 被登记进 {} 个分类，它会在界面上显示 {} 遍",
                        e.getKey(), e.getValue(), e.getValue());
            }
        }

        for (IConfigBase config : all)
        {
            if (config != null && seen.containsKey(config.getName()) == false)
            {
                XtweakLog.error("配置分类", "自查",
                        "功能 [{}] 没有登记进任何分类，它不会出现在配置界面上", config.getName());
            }
        }
    }

    private static IConfigBase findById(List<? extends IConfigBase> all, String id)
    {
        for (IConfigBase config : all)
        {
            if (config != null && id.equals(config.getName()))
            {
                return config;
            }
        }

        return null;
    }
}
