package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 客户端飞行 / 落地无伤 —— <b>共享状态层</b>（需求 #19）。
 *
 * <h2>为什么「跨维度 / 重进游戏后飞行就失效」（本实现的根因结论）</h2>
 *
 * <p>一种常见做法是把
 * <b>「我想飞」这件事只记在一个弱引用上</b>：</p>
 *
 * <pre>
 * private static WeakReference&lt;LocalPlayer&gt; flightPlayer = new WeakReference&lt;&gt;(null);
 *
 * static boolean isClientFlying(LocalPlayer player) {
 *     return player != null
 *         &amp;&amp; flightPlayer.get() == player          // ← 身份相等，唯一的依据
 *         &amp;&amp; player.getAbilities().mayfly;
 * }
 * </pre>
 *
 * <p>于是换维度 / 重生 / 重进世界时——客户端会构造一个<b>全新的 {@code LocalPlayer} 与
 * 全新的 {@code ClientLevel}</b>（旧实例连同它的 {@code Abilities} 一起被丢掉）——发生三件事：</p>
 *
 * <ol>
 *   
 *   <li>服务端在进入新维度时重发 {@code ClientboundPlayerAbilitiesPacket}，
 *       {@code ClientPacketListener.handlePlayerAbilities} 把新玩家的
 *       {@code abilities.mayfly} <b>写回 false</b>（javap 实测：偏移 53-61 唯一一次
 *       {@code putfield Abilities.mayfly:Z}），而新玩家对象的 {@code Abilities}
 *       本来就是刚构造的默认值；</li>
 *   
 * </ol>
 *
 * <p><b>一句话根因</b>：把「想要飞行」这个用户意图<b>编码成了对某个对象实例的强身份绑定
 * （弱引用 + {@code ==}）</b>，而 {@code LocalPlayer} 恰恰是 Minecraft 里
 * 换维度 / 重生 / 重连时会被<b>整体替换</b>的对象；同时缺少「时机钩子」去把意图重新施加到新实例上。
 * 两者叠加的结果就是：状态没有被清零（意图还在用户脑子里），但也没有被重建（代码里已经没有它了）。</p>
 *
 * <h2>本实现怎么从一开始就不犯这个错</h2>
 *
 * <ol>
 *   <li><b>意图与实例解耦</b>：{@link #desiredMayfly} 只是一个 {@code boolean}
 *       ——「用户希望飞」，它不持有任何玩家引用，所以换维度不可能把它弄丢；</li>
 *   <li><b>显式识别「实例换了」</b>：{@link #onClientTick()} 每 tick 比较
 *       {@code Minecraft.player} 与上次施加过的实例，不同就重建
 *       （{@link #resetForNewContext()}），这就是<b>换维度 / 重生 / 重连的统一入口</b>；</li>
 *   <li><b>显式时机钩子</b>：{@code Minecraft.setLevel(ClientLevel)} 的 TAIL
 *       （换维度 / 重生 / 上线都会走到这里）与 {@code LocalPlayer.respawn()} 的 TAIL
 *       都调用 {@link #onLevelOrPlayerChanged()}，不必等下一 tick；</li>
 *   <li><b>意图每 tick 重新施加</b>：只要「用户想飞 + 世界已加载 + 没暂停」，
 *       就把 mayfly 重新写回当前玩家；</li>
 *   <li><b>克制地尊重服务端</b>：服务端明确把 mayfly 收回时，我们不会永远硬顶
 *       （见 {@link #handleServerAbilities(boolean)} 的「回声抑制 + 撤销窗口」），
 *       避免出现「本地一直飞、服务端每 tick 把你拉回原地」的拉扯。</li>
 * </ol>
 *
 * <p><b>纯客户端</b>：只写本地 {@code LocalPlayer.getAbilities()} 与
 * {@code LocalPlayer} 自己的速度 / 落地状态，不改任何服务端数据。</p>
 */
public final class LocalFlightState
{
    // ------------------------------------------------------------------
    // 时机钩子里用的常量
    // ------------------------------------------------------------------

    /**
     * 服务端能力包「回声抑制」窗口（ tick）。
     *
     * <p>我们自己把 mayfly 改成 true 之后，下一个 tick 就会调
     * {@code LocalPlayer.onUpdateAbilities()} 发 {@code ServerboundPlayerAbilitiesPacket}，
     * 某些服务端会立刻回一个 mayfly=false 的能力包。这不是「拒绝」，只是回声，
     * 因此在这个窗口内收到的 mayfly=false 不当作撤销。</p>
     */
    private static final int ABILITY_ECHO_WINDOW = 20;

    /** 用 {@link #player} 的身份变化识别「换维度 / 重生 / 重连」的哨兵值 */
    private static LocalPlayer lastSeenPlayer;

    /** 用户是否希望「客户端飞行」处于开启状态（<b>不持有任何玩家引用</b>，这就是修 bug 的关键） */
    private static boolean desiredMayfly;

    /** 最近一次由我们改写 mayfly 的 tick（用于回声抑制，见 {@link #ABILITY_ECHO_WINDOW}） */
    private static int lastAbilityEditTick = -1000;

    /** 是否已经为当前这次「开启」代发过一次能力包（避免每 tick 刷包） */
    private static boolean abilityPacketScheduled;

    /** 上一次 mayfly 的实际值（0/1/2 编码：0=未知/未开，1=已开，2=已取消），用于状态变化时打一条日志 */
    private static int lastAppliedState;

    /** 上一次看到的「客户端飞行」总开关值，用来发现用户拨动开关（GUI 勾选或热键） */
    private static boolean lastConfigEnabled;
    private LocalFlightState()
    {
    }

    // ------------------------------------------------------------------
    // 时机钩子（由 mixin 调用）
    // ------------------------------------------------------------------

    /**
     * 「关卡 / 玩家实例换了」的统一入口 —— 由
     * {@code Minecraft.setLevel(ClientLevel)} 的 TAIL 调用（换维度 / 重生 / 上线 / 换服务器）。
     *
     * <p>这里<b>只</b>清掉「实例身份」这一类缓存，<b>绝不</b>清 {@link #desiredMayfly}：
     * 用户的意图必须跨维度活下来，这正是「只记一个弱引用」那种做法丢掉的那一半。</p>
     */
    public static void onLevelOrPlayerChanged()
    {
        LocalPlayer player = currentPlayer();

        if (player == lastSeenPlayer)
        {
            return;
        }

        resetForNewContext(player);
    }

    /**
     * 每 tick 的维护入口 —— 由 {@code LocalPlayer.tick()} 的 TAIL 调用。
     *
     * <p>做三件事，顺序有意为之：</p>
     * <ol>
     *   <li>识别实例变化（等价于换维度 / 重生 / 重连）并重建；</li>
     *   <li>把用户的飞行意图重新施加到<b>当前</b>这个玩家实例上；</li>
     *   <li>驱动「落地无伤」的落地补包（见 {@link LocalNoFall}）。</li>
     * </ol>
     */
    public static void onClientTick()
    {
        LocalPlayer player = currentPlayer();
        Minecraft mc = Minecraft.getInstance();

        // 反作弊兼容：每 tick 的「周期性轻微下沉」（子项默认关，开关关着时这里立即返回）
        AntiCheatFlightCompat.onClientTick(mc, player);

        if (player == null)
        {
            // 退出世界 / 掉线：玩家实例消失，清掉实例级状态（意图留着，回到世界就还给你）
            if (lastSeenPlayer != null)
            {
                resetForNewContext(null);
            }

            return;
        }

        if (player != lastSeenPlayer)
        {
            // 换维度 / 重生 / 重连：新的 LocalPlayer + 新的 ClientLevel
            resetForNewContext(player);
            XtweakLog.onStateChange("localFlight.context", FEATURE, "重建状态",
                    System.identityHashCode(player),
                    "检测到玩家实例更换（换维度 / 重生 / 重进世界）—— 已重建客户端飞行状态，用户飞行意图保留");
        }

        // 用户拨动总开关（GUI 勾选或热键都走 malilib 的 ConfigBoolean）时要立刻生效
        syncUserToggle();

        // 恢复「用户想飞」的意图（服务端没有明确收回时）
        if (desiredMayfly && mc.level != null && mc.isPaused() == false
                && shouldForceFly(player))
        {
            applyMayfly(player, true);
        }

        // 落地无伤：把「已经落地」这一刻留给 sendPosition 之后的补包用
        LocalNoFall.onClientTick(player);
    }

    /**
     * 服务端下发了 {@code ClientboundPlayerAbilitiesPacket} 之后调用。
     *
     * @param serverMayfly 服务端这次声明的 {@code canFly} 值
     * @return true 表示「我们接受了服务端的收回，请把 {@link #desiredMayfly} 关掉」
     */
    public static boolean handleServerAbilities(boolean serverMayfly)
    {
        LocalPlayer player = currentPlayer();

        if (serverMayfly)
        {
            // 服务端允许飞：如果用户意图本来就是飞，我们什么都不用做；
            // 若此时玩家实例换了，实例身份也顺便对应一下
            lastSeenPlayer = player;
            return false;
        }

        if (desiredMayfly == false)
        {
            return false;
        }

        int tick = player == null ? 0 : player.tickCount;
        boolean freshPlayer = player != lastSeenPlayer;
        boolean recentEdit = freshPlayer == false && tick - lastAbilityEditTick <= ABILITY_ECHO_WINDOW;

        if (freshPlayer || recentEdit)
        {
            // 新实例的默认能力值 / 我们自己刚改过造成的回声：都不是「服务端拒绝」
            XtweakLog.debug(FEATURE, "能力包", "收到 mayfly=false，判为回声（freshPlayer={}，距上次改写 {} tick），不撤销意图",
                    freshPlayer, tick - lastAbilityEditTick);
            return false;
        }

        // 离上次改写已经很久了 ⇒ 这是服务端真的收回了飞行权限
        if (PersonalConfig.LocalFlight.Flight.REVOKE_ON_SERVER_FALSE.getBooleanValue())
        {
                return true;
        }

        XtweakLog.debug(FEATURE, "能力包", "服务端收回飞行权限，但子设置要求不跟随（继续按客户端意图飞行）");
        return false;
    }

    /**
     * 读取用户拨动总开关的结果（每 tick 只在值变化时动手）。
     *
     * <p>为什么用「轮询配置值」而不是「给开关挂回调」：本工程的
     * {@code XTweakConfigs.Features.CLIENT_FLIGHT} 是 malilib 的
     * {@code ConfigBooleanHotkeyedWithSettings}，它的勾选框与热键<b>两条路都只是改
     * {@code getBooleanValue()}</b>（热键由 malilib 的 {@code ConfigHotkey} 直接翻转该值），
     * 而写入范围里不允许改 {@code XTweak.java} / {@code XTweakKeybindProvider} 去挂回调。
     * 每 tick 比较一次「上一次看到的开关值」，就同时覆盖了这两条路，
     * 而且顺带处理了「配置文件被外部改写」这种情况。</p>
     */
    private static void syncUserToggle()
    {
        boolean configEnabled = isEnabled();

        if (configEnabled == lastConfigEnabled)
        {
            return;
        }

        lastConfigEnabled = configEnabled;
        setDesiredMayfly(configEnabled);
    }

    /** 用户切换了「客户端飞行」总开关（由 {@link #syncUserToggle()} 调用）。 */
    public static void setDesiredMayfly(boolean value)
    {
        desiredMayfly = value;
        abilityPacketScheduled = false;
        lastAppliedState = 0;

        LocalPlayer player = currentPlayer();

        if (player == null)
        {
            return;
        }

        if (value == false)
        {
            // 关闭时必须把 flying 一起关掉，否则原版会继续按飞行物理走
            player.getAbilities().flying = false;
        }

        applyMayfly(player, value);
        lastSeenPlayer = player;
    }

    /** @return 用户是否希望飞（与当前有没有玩家实例无关） */
    public static boolean isDesiredMayfly()
    {
        return desiredMayfly;
    }

    /** @return 本功能是否应当介入（总开关 + 当前确实在游戏里） */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIENT_FLIGHT.getBooleanValue();
    }

    // ------------------------------------------------------------------
    // 内部：状态重建与施加
    // ------------------------------------------------------------------

    /** 实例更换时重建「实例级」状态 —— <b>不清除用户意图</b>。 */
    private static void resetForNewContext(LocalPlayer player)
    {
        lastSeenPlayer = player;
        abilityPacketScheduled = false;
        lastAbilityEditTick = -1000;
        lastAppliedState = 0;
    }

    /**
     * 是否应该把 mayfly 强推成 true。
     *
     * <p>创造 / 旁观模式、以及正在骑乘时都不需要（也不应该）介入：</p>
     * <ul>
     *   <li>创造模式原版本来就有飞行，我们改了反而会被服务端的能力包来回覆盖；</li>
     *   <li>旁观模式的飞行是另一套（{@code Spectator} 直接穿墙），改 mayfly 没有意义；</li>
     *   <li>骑乘时移动由载具接管。</li>
     * </ul>
     */
    private static boolean shouldForceFly(LocalPlayer player)
    {
        if (player.isCreative() || player.isSpectator() || player.isPassenger())
        {
            return false;
        }

        return player.isAlive();
    }

    /**
     * 把 mayfly 写成目标值，并在第一次改写后请 {@code LocalPlayer.onUpdateAbilities()}
     * 代发一次 {@code ServerboundPlayerAbilitiesPacket}（与既有口径一致，也让服务端知道我们的意图）。
     */
    private static void applyMayfly(LocalPlayer player, boolean value)
    {
        var abilities = player.getAbilities();

        if (abilities.mayfly == value)
        {
            return;
        }

        abilities.mayfly = value;
        lastAbilityEditTick = player.tickCount;

        if (lastAppliedState != (value ? 1 : 2))
        {
            lastAppliedState = value ? 1 : 2;
            XtweakLog.onStateChange("localFlight.mayfly", FEATURE, "施加飞行",
                    lastAppliedState,
                    "客户端飞行已{}（mayfly={}）", value ? "开启" : "关闭", value);
        }

        if (value && abilityPacketScheduled == false)
        {
            abilityPacketScheduled = true;
            player.onUpdateAbilities();
        }
    }

    private static LocalPlayer currentPlayer()
    {
        try
        {
            return Minecraft.getInstance().player;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    /** 日志里显示的功能名 */
    private static final String FEATURE = "客户端飞行";
}
