package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 骑乘时也强制显示血量等数值。
 *
 * <h2>1. 选定实现</h2>
 *
 * <p>目标效果：<b>骑乘时让饥饿条与经验条可见</b>（原版骑乘时准星下方那条小条会被载具血量
 * 占满，看不到自己的饥饿 / 经验）。本工程的目标版本是 1.21.11 + Java 21 + Mojang 官方映射。
 * 本功能<b>不使用任何贴图</b>，所以不涉及素材分发问题。</p>
 *
 * <h2>2. 运行时到底改了什么（javap 结论，别照名字猜）</h2>
 *
 * <p>本功能的核心就是一处 {@code @ModifyVariable}：</p>
 * <pre>
 *   &#64;Mixin(Gui.class)
 *   abstract class GuiMixin {
 *       &#64;ModifyVariable(method = "nextContextualInfoState", at = &#64;At("STORE"), ordinal = 1)
 *       private boolean nextContextualInfoState(boolean pickJumpInfo) {
 *           if (本工程配置的 experienceBar) {
 *               return pickJumpInfo &amp;&amp; this.willPrioritizeJumpInfo();
 *           } else {
 *               return pickJumpInfo;
 *           }
 *       }
 *       &#64;Shadow private boolean willPrioritizeJumpInfo() { throw new RuntimeException(); }
 *   }
 * </pre>
 *
 * <p>上面那段只是<b>经验条</b>那一项。饥饿条是另一件事：1.21.11 的原版在
 * 「载具自己也显示血量」时会<b>整段跳过</b>玩家饥饿条（javap {@code Gui.renderPlayerHealth}
 * 偏移 372-412：{@code getVehicleMaxHearts(vehicle) != 0} 就直接跳到画氧气泡），
 * 那一行被载具心形占掉。所以本功能的饥饿条子项需要
 * ① 把载具心形整体上移一行（{@code RidingBarsVehicleHealthMixin}）、
 * ② 在原版没画的那一帧补画玩家饥饿条（{@code RidingBarsGuiMixin}，画在
 * {@code Gui.renderHotbarAndDecorations} 的 TAIL 上）。经验条仍由
 * {@code Gui.nextContextualInfoState()} 的 {@code @ModifyVariable} 负责，逻辑是：</p>
 *
 * <pre>
 * 屏蔽前（javap Gui.txt:4147 起）：
 *   if (hasWaypoints) {
 *       if (jumpableVehicle &amp;&amp; willPrioritizeJumpInfo()) return JUMPABLE_VEHICLE;   // 骑乘 + 要跳 → 跳跃条
 *       if (hasExperience &amp;&amp; willPrioritizeExperienceInfo()) return EXPERIENCE;    // 否则经验条
 *       return LOCATOR;                                                          // 否则寻路点条
 *   }
 *   if (jumpableVehicle) return JUMPABLE_VEHICLE;
 *   if (hasExperience)   return EXPERIENCE;
 *   return EMPTY;
 *
 * 屏蔽后（把第 3 个 istore 里的 `jumpableVehicle != null` 换成
 * `jumpableVehicle != null &amp;&amp; willPrioritizeJumpInfo()`）：
 *   只有「真的要跳」时才让跳跃条抢位，其余时候经验条 / 寻路点条照常显示。
 * </pre>
 *
 * <p>换句话讲：<b>骑在马上蓄力跳的时候依旧是跳跃条，但只要没在蓄力，
 * 经验条就照旧显示，不再被跳跃条整段时间顶掉。</b>饥饿条则是「载具显示血量时被原版让掉」，
 * 本功能把载具心形上移一行后在原位置补画 —— 两者互不影响，各由自己的子开关控制。</p>
 *
 * <h2>3. javap 证据（1.21.11 官方映射 jar，{@code javap -p -c}）</h2>
 *
 * <p>目标类是 {@code class} 而不是 interface（硬约束第 1 条）：</p>
 * <pre>
 * javap -p -cp &lt;minecraft-merged-...jar&gt; net.minecraft.client.gui.Gui
 *   → public class net.minecraft.client.gui.Gui { ... }
 * </pre>
 *
 * <p>注入目标：</p>
 * <pre>
 *
 *   private net.minecraft.client.gui.Gui$ContextualInfo nextContextualInfoState();
 * </pre>
 *
 * <p><b>为什么 {@code ordinal = 1}</b> —— 硬约束第 2 条要求「写之前数出现次数」。
 * 该方法的字节码里只有<b>两处</b> boolean 的 {@code ISTORE}（javap {@code Gui.txt} 偏移量）：</p>
 * <pre>
 * 偏移 16:  istore_1     ← 第 0 个 boolean 局部变量（hasWaypoints，来自 hasWaypoints()），ordinal = 0
 * 偏移 35:  istore_2     ← 第 1 个 boolean 局部变量（jumpableVehicle != null），ordinal = 1  ← 本注入点
 * </pre>
 * <p>偏移 46 的 {@code istore_3} 是 {@code hasExperience}，偏移 208 的 {@code istore 25}
 * 是循环体内的 {@code halfHeart}，两者都在本注元之后、且 ordinal 不同，不构成多候选。
 * 用的也是 {@code ordinal = 1}，与本工程 javap 复核结果一致。</p>
 *
 * <p>{@code @Shadow} 的 {@code willPrioritizeJumpInfo()} 在 javap 里是
 * {@code private boolean willPrioritizeJumpInfo();}（{@code Gui.txt:4122}），
 * 名字在 {@code Gui} 里只出现 1 次（另一处是 {@code nextContextualInfoState} 里的
 * {@code invokevirtual #1987}），所以 {@code @Shadow} 不会撞名。</p>
 *
 * <h2>4. 本实现与原版的关系</h2>
 *
 * <p>行为就是「骑乘时优先画蓄力跳信息」这一档，只是实现手段换成了
 * 用 {@code @At("STORE")} 直接改那个 boolean：
 * 本工程 {@code defaultRequire = 1} 且历史上因为「{@code @ModifyVariable} 撞多候选」
 * 崩过，所以这里改用 {@code @ModifyVariable} 的等价物 ——
 * 在 {@code nextContextualInfoState} 的 <b>HEAD</b> 上用 {@code @Inject} 不行
 * （那改不到局部变量），因此保留 {@code @ModifyVariable(ordinal = 1)} 但
 * <b>把出现次数在类注释里数清楚</b>（上面第 3 节），这是本工程允许的做法。</p>
 *
 * <p>饥饿条那一项<b>不是</b>空操作：原版 {@code renderPlayerHealth} 里
 * {@code if (getVehicleMaxHearts(vehicle) != 0) skip food}（javap {@code Gui.txt:386-412}）
 * 会在骑乘「有血量的载具」时整段跳过饥饿条。本实现的处理分两半，且共用同一个判定
 * {@link #useReservedFoodRow(boolean)}（要么同时发生、要么同时不发生）：</p>
 * <ul>
 *   <li>{@code RidingBarsVehicleHealthMixin} 把载具心形整体上移一行，让出
 *       {@code guiHeight - 39} 那一行；</li>
 *   <li>{@code RidingBarsGuiMixin} 在 {@code Gui.renderHotbarAndDecorations} 的 TAIL 上
 *       按原版坐标补画一次玩家饥饿条。</li>
 * </ul>
 *
 * <p><b>为什么补画不能挂在 {@code renderPlayerHealth} 的 TAIL 上</b>（2026-10-19 实测根因）：
 * 「堆叠显示血量/护甲」功能的 {@code StackedBarsGuiMixin} 会在
 * {@code renderPlayerHealth} 的 <b>HEAD</b> 上 {@code ci.cancel()} 整体接管 ——
 * HEAD 一取消，方法体直接退出，TAIL 注元一次都不会执行，补画于是完全消失。
 * {@code renderHotbarAndDecorations} 不会被任何注元取消，所以补画改挂在那里。</p>
 *
 * <h2>5. 与其它两个功能的兼容</h2>
 *
 * <p>本功能的三处注元与另外两个功能的关系：</p>
 * <ul>
 *   <li>{@code nextContextualInfoState}（经验条）—— 与那两个功能<b>没有共同注入点</b>；</li>
 *   <li>{@code renderVehicleHealth}（载具心形上移）—— 只在「骑乘 + 载具显示血量」时生效，
 *       堆叠功能不动这个方法；</li>
 *   <li>{@code renderHotbarAndDecorations} 的 TAIL（补画饥饿条）—— <b>特意选在堆叠功能的
 *       HEAD 取消之外</b>：堆叠功能接管 {@code renderPlayerHealth} 时，它自己只在
 *       {@code vehicleHearts == 0} 时画饥饿条，骑乘时两条路径都不会画，正好由我们补上；
 *       堆叠功能关着时原版路径同样会跳过，也由我们补上。所以补画永远只有一条，
 *       不会与堆叠渲染重复。</li>
 * </ul>
 *
 * <h2>6. 纯客户端</h2>
 *
 * <p>只改本机 HUD 的选条逻辑，不发包、不写实体、不改服务端任何逻辑
 * （它本来就只在客户端运行）。</p>
 */
public final class RidingBarsKeeper
{
    /** 日志里的功能名 */
    private static final String FEATURE = "骑乘数值条";

    private RidingBarsKeeper()
    {
    }

    /** @return 总开关（{@code ridingBars}，默认 false）是否打开 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.LEAVE_MY_BARS_ALONE.getBooleanValue();
    }

    /** @return 是否在「没在蓄力跳」时把经验条从小条里放出来。 */
    public static boolean experienceBar()
    {
        return isEnabled() && PersonalConfig.RidingBarsConfig.EXPERIENCE_BAR.getBooleanValue();
    }

    /**
     * @return 骑乘且载具自己也显示血量时，是否<b>额外</b>把玩家自己的饥饿条画出来
     *         （默认 {@code true}）。
     *
     * <p><b>为什么这一项不是空操作</b>：{@code javap -c -p net.minecraft.client.gui.Gui} 的
     * {@code renderPlayerHealth} 偏移 372-415 原文是</p>
     * <pre>
     * 372: getPlayerVehicleWithHealth()      → astore 17
     * 381: getVehicleMaxHearts(17)           → istore 18
     * 386: iload 18 / ifne 415   // 载具有血量 ⇒ 跳到 415，整段 renderFood 被跳过
     * 402: invokevirtual Gui.renderFood(...)
     * 412: iinc 15, -10
     * 415: ...
     * 426: invokevirtual Gui.renderAirBubbles(..., iload 18 (vehicleHearts), iload 15, iload 9)
     * </pre>
     * <p>载具只要自己也显示血量（马 / 驴 / 猪 / 炽足兽……），玩家的饥饿条就<b>不画</b>，
     * 那一行被原版让给载具心形。本项打开后由 {@code RidingBarsGuiMixin} 在
     * {@code Gui.renderHotbarAndDecorations} 的 <b>TAIL</b> 上补画一次饥饿条。
     * <b>不能</b>挂在 {@code renderPlayerHealth} 的 TAIL 上：「堆叠显示血量/护甲」功能
     * 会在那个方法的 HEAD 上 {@code ci.cancel()} 整体接管，TAIL 注元一次都不会执行，
     * 于是补画消失（2026-10-19 用户实测「骑乘时饥饿条不显示」的根因）。
     * 而 {@code renderHotbarAndDecorations} 没有任何注元取消，且已在同一帧里调用过
     * {@code renderVehicleHealth}（载具心形已上移一行），所以补画不会与它重叠。
     * 补画条件里现算「载具自身是否显示血量」，骑乘以外 / 创造旁观都不会多画一条。</p>
     */
    public static boolean foodLevel()
    {
        return isEnabled() && PersonalConfig.RidingBarsConfig.FOOD_LEVEL.getBooleanValue();
    }

    /**
     * 本功能此刻是否真的要占用「载具心形那一行」来画玩家自己的饥饿条 ——
     * <b>载具心形上移与饥饿条补画共用的唯一判定</b>。
     *
     * <h2>为什么需要一个单独的方法，而不是各处自己判</h2>
     *
     * <p>问题 A 的根因（javap 复核，用户实测）：载具心形画在
     * {@code Gui.renderVehicleHealth} 里，它的行基线是 {@code guiHeight - 39}
     * （{@code Gui.txt:3077-3187} 偏移 43-50 的 {@code iload 10 → bipush 39 → isub → istore 5}），
     * 与饥饿条（{@code renderFood} 的 {@code baseY = guiHeight - 39}，
     * 由 {@code renderPlayerHealth} 偏移 211-218 算出）<b>完全同格</b>：
     * 同 y、同 x 右端、同为 9×9 贴图 —— 所以补画饥饿条必须同时让载具心形上移一行，
     * 否则就是「两个图叠在一起」。</p>
     *
     * <p>让位与补画分散在两个 mixin 里（{@code RidingBarsVehicleHealthMixin}
     * 负责上移心形、{@code RidingBarsGuiMixin} 负责上移氧气泡与补画饥饿条），
     * 两条路径如果各自判一次，就可能出现「心形上移了但饥饿条没画」
     * 或者「饥饿条画了但心形还压在上面」的半开状态（后者就是重影）。
     * 所以判定只写在这里一处，几处都调它：<b>要么同时发生，要么同时不发生</b>。</p>
     *
     * <h2>判定的三项</h2>
     * <ol>
     *   
     *   
     *   <li>骑乘且载具自身血量非 0（{@code vehicle != null && getVehicleMaxHearts(vehicle) != 0}）
     *       —— 这正是原版跳过饥饿条的那道门（{@code renderPlayerHealth} 偏移 386 的
     *       {@code iload 18 / ifne 415}）。门为 false 时原版本来就会画饥饿条，
     *       我们既不能补画（会画出两条）、也不能让位。</li>
     * </ol>
     *
     * @param vehicleHasHearts 调用方（mixin，在 {@code Gui} 内部）算好的第 3 项判定：
     *                         是否骑着一个自身显示血量的载具
     * @return true 表示「这一帧的 {@code guiHeight - 39} 那一行归玩家饥饿条」
     */
    public static boolean useReservedFoodRow(boolean vehicleHasHearts)
    {
        return foodLevel() && vehicleHasHearts;
    }

    /**
     * 只在第一次真正生效时打一条日志（避免每帧刷屏）。
     *
     * <p>日志内容严格描述本功能<b>实际</b>改了什么 —— 原版有两处让位：
     * ① 准星下方的小条被跳跃条顶掉（{@code nextContextualInfoState} 里
     * {@code jumpableVehicle} 优先），② 骑乘「载具自身显示血量」时整段跳过玩家饥饿条
     * （{@code renderPlayerHealth} 偏移 386-412）。本功能分别把 ① 收窄成「真的要跳才让」
     * ② 在原位置补画饥饿条，并把载具心形与氧气泡整体上移一行腾出该行。</p>
     */
    public static void logOnce()
    {
        // 签名保持不变（mixin/RidingBarsGuiMixin 直接调用），
        // 内部统一走日志门面，日志级别为 DEBUG（挂在渲染路径上，默认不刷屏）
        FeatureGuard.run("ridingBarsKeeper", "首次生效自证", () ->
                XtweakLog.once("ridingBarsKeeper.firstApply", FEATURE, "首次生效",
                        "骑乘时也强制显示数值条已生效 —— ① 骑乘且未蓄力跳时经验条不再被跳跃条顶掉；"
                                + "② 载具自己也显示血量时（原版会整段跳过饥饿条）补画玩家自己的饥饿条，"
                                + "并把载具心形与氧气泡整体上移一行让出该行（纯客户端，只改 HUD 布局与选条逻辑）"));
    }
}
