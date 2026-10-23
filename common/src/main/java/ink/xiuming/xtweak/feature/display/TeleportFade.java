package ink.xiuming.xtweak.feature.display;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

/**
 * <b>传送淡入淡出</b>（显示类）—— 传送时：<b>相机先停在原地 → 画面淡入变暗 → 再把人移过去 → 淡出</b>。
 *
 * <h2>2026-10-23 关键修复：扣住的包被自己又扣了一次</h2>
 *
 * <p>上一版放行时直接调 {@code connection.handleMovePlayer(packet)}，
 * 而这个方法<b>会再次进入本工程的 {@code TeleportFadePacketMixin}</b> ——
 * 于是同一个包又被扣住，永远放不出去。实机表现完全对得上：</p>
 *
 * <ul>
 *   <li>位置永远停在旧的 ⇒ <b>一直往下掉</b>（客户端不认服务端位置）；</li>
 *   <li>每 tick 重试放行、每次都再被扣 ⇒ <b>屏幕一直闪</b>（反复淡入）；</li>
 *   <li>服务端不停下发纠正包，每个都重启淡入 ⇒ 越闪越厉害；</li>
 *   <li>关掉开关才放行 ⇒ <b>只有关功能才会真的被传送</b>。</li>
 * </ul>
 *
 * <p>修法是三处：</p>
 *
 * <ol>
 *   <li><b>重入保护</b>：{@link #applying} 为 true 时 {@link #holdTeleport} 直接返回 false ——
 *       我们自己回放的包一律不再扣；</li>
 *   <li><b>不拦「刚进世界」的位置包</b>：{@code tickCount} 小于 {@link #MIN_TICKS_IN_WORLD}
 *       时不扣（登录 / 重生 / 传送门首帧），否则进服会被硬生生拖慢；</li>
 *   <li><b>关功能立刻冲掉手里的包</b>：{@link #onClientTick} 发现开关关了就把 pending
 *       放行，绝不把包留在手里（上一版就是这么卡死的）。</li>
 * </ol>
 *
 * <p>另外加了两道防「闪暴」：</p>
 *
 * <ul>
 *   <li>{@link #MAX_HOLD_MS} 硬上限：扣住超过这个时间无条件放行；</li>
 *   <li>{@link #MIN_REHOLD_GAP_MS}：上一次放行后的短时间内再来包<b>直接不扣</b>
 *       —— 服务端连发纠正时不会把画面刷成频闪。</li>
 * </ul>
 *
 * <h2>时序</h2>
 *
 * <pre>
 * 收到位置包（且已进世界 &gt; MIN_TICKS_IN_WORLD）
 *   ├─ ① 扣住：相机停在原地，脚下还是旧区块
 *   ├─ ② 淡入 fadeInMs：画面慢慢暗下去
 *   ├─ ③ 全黑那一刻把包交给原版（{@code applying} 置位期间不再被扣）
 *   ├─ ④ 遮罩持续 holdMs
 *   └─ ⑤ 淡出 fadeMs：新地方慢慢亮起来
 * </pre>
 *
 * <p><b>出问题时的逃生门</b>：把「淡入时长」设成 0 = 完全不扣包（只保留淡出），
 * 也就是退回最保守的行为。</p>
 */
public final class TeleportFade
{
    /** 扣包硬上限：超过一律立刻放行（防「人永远停在原地」）。 */
    private static final long MAX_HOLD_MS = 1200L;

    /** 两次放行之间的最小间隔：这段时间内的新包不扣，直接交给原版（防频闪）。 */
    private static final long MIN_REHOLD_GAP_MS = 1000L;

    /** 刚进世界的前多少个 tick 不拦（登录 / 重生 / 传送门首帧）。 */
    private static final int MIN_TICKS_IN_WORLD = 60;

    /**
     * <b>刚进世界的宽限期（毫秒）</b>：世界出现后的这段时间里一律不淡入。
     *
     * <p>2026-10-23 实机反馈「刚进游戏就被遮罩盖住」—— 进服/进世界时服务端会下发
     * 位置包，单靠 {@code tickCount} 不够稳（重生 / 跨维度时 {@code tickCount} 可能已经不小）。
     * 所以再按「世界出现后经过多久」兜一道。</p>
     */
    private static final long JOIN_GRACE_MS = 2000L;

    /**
     * 上/下载具的宽限窗口（毫秒）—— 这段时间内收到位置包一律不扣。
     *
     * <p>服务端在玩家上/下马时会补发 {@code ClientboundPlayerPositionPacket}，
     * 那不是传送；旧实现一律扣包，表现成"骑个马也淡入淡出"。</p>
     */
    private static final long VEHICLE_GRACE_MS = 1500L;

    /** 末影珍珠投掷的最大距离（格）—— 超过这个距离更像 /tp 而不是珍珠。 */
    private static final double ENDER_PEARL_MAX_BLOCKS = 64.0D;

    /**
     * 小于这个距离（格，三轴各自）的位置变化视为「小位移」，不当传送。
     *
     * <p>真正的传送（末影珍珠 / 传送门 / {@code /tp}）几乎总是跨很远；
     * 上下马 / 载具同步通常只差几格。宁可少淡一次，也不给正常骑乘加特效。</p>
     */
    private static final double SMALL_TELEPORT_BLOCKS = 8.0D;

    /** 上一帧看到的载具实体（用于检测上/下载具）。 */
    private static Object lastVehicle;

    /** 载具最后一次变化的时刻。 */
    private static long lastVehicleChangeAt;

    /** 上一帧载具是否为 null（避免把「一开始就没骑」当成一次变化）。 */
    private static boolean lastVehicleWereNull = true;

    /** 世界出现的时刻（0 = 当前不在世界）。 */
    private static long worldSince;

    /** 淡入触发日志已打了多少次（前几次记日志，之后静默）。 */
    private static int fadeLogs;

    /** 阶段。 */
    private enum Phase
    {
        /** 没有进行中的过渡。 */
        NONE,
        /** 淡入：相机停在原地，包扣着。 */
        FADE_IN,
        /** 已经移过去，遮罩全盖着。 */
        HOLD,
        /** 淡出：新地方慢慢亮起来。 */
        FADE_OUT
    }

    private static Phase phase = Phase.NONE;

    /** 当前阶段的开始时间（{@link System#currentTimeMillis()}）。 */
    private static long phaseStart;

    /** 被扣住、还没交给原版处理的位置包。 */
    private static ClientboundPlayerPositionPacket pending;

    /** 扣住时刻（硬上限用）。 */
    private static long pendingSince;

    /** 上一次放行的时刻（防频闪用）。 */
    private static long lastAppliedAt;

    /**
     * <b>重入保护</b>：为 true 时说明「这个位置包是我们自己回放给原版的」，
     * {@link #holdTeleport} 必须放行 —— 否则包会被自己再扣一次，永远出不去。
     */
    private static boolean applying;

    private TeleportFade()
    {
    }

    /** 开关是否打开（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.TELEPORT_FADE.getBooleanValue();
    }

    // ------------------------------------------------------------------
    // 阶段参数
    // ------------------------------------------------------------------

    private static long fadeInMs()
    {
        return Math.max(0L, PersonalConfig.TeleportFade.FADE_IN_MS.getIntegerValue());
    }

    private static long holdMs()
    {
        return Math.max(0L, PersonalConfig.TeleportFade.HOLD_MS.getIntegerValue());
    }

    private static long fadeOutMs()
    {
        return Math.max(50L, PersonalConfig.TeleportFade.FADE_MS.getIntegerValue());
    }

    // ------------------------------------------------------------------
    // 扣包 → 放行
    // ------------------------------------------------------------------

    /**
     * 收到传送包时调用。
     *
     * @return {@code true} = 这个包我们先扣下（调用方要 {@code ci.cancel()} 掉原处理），
     *         {@code false} = 照原版立刻处理
     */
    public static boolean holdTeleport(ClientboundPlayerPositionPacket packet)
    {
        // ① 重入保护：我们自己回放的包，一律放行。（上一版缺这一条 ⇒ 包永远出不去）
        if (applying)
        {
            return false;
        }

        if (isEnabled() == false || packet == null)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        // 不在世界里：不拦。
        if (minecraft == null || minecraft.level == null || minecraft.player == null)
        {
            return false;
        }

        // ② 刚进世界（登录 / 重生）：不拦，否则进服会被拖慢。
        if (minecraft.player.tickCount < MIN_TICKS_IN_WORLD)
        {
            return false;
        }

        // 刚进世界的宽限期：这段时间里服务端下发的包一律不扣（进服 / 重生 / 跨维度）。
        if (worldSince == 0L || System.currentTimeMillis() - worldSince < JOIN_GRACE_MS)
        {
            return false;
        }

        // ②-b <b>只对「传送」生效：上下载具 / 载具同步 / 末影珍珠（默认）都不触发</b>。
        //
        // 用户口径（2026-10-23）：
        //   · 默认<b>只有 /tp 类传送</b>触发淡入淡出；
        //   · 子项「末影珍珠也生效」打开后，末影珍珠的传送才包含进来；
        //   · 其余（上下载具、载具位置同步、小位移）一律不触发。
        //
        // 判据（任一命中就不扣）：
        //   · 玩家刚骑上/刚下来（载具实体引用在短窗口内变过）；
        //   · 这个包要移动的距离很小（< 8 格）且玩家没骑载具 ——
        //     /tp 与传送门几乎总是跨很远，而载具同步 / 上下马只差几格。
        if (justChangedVehicle())
        {
            return false;
        }

        if (isSmallMove(minecraft, packet))
        {
            return false;
        }

        // 末影珍珠：默认不触发。判定依据是"玩家身上有正在飞的末影珍珠"不可靠，
        // 所以改用更直接的信号 —— 位移中等（8~64 格）且玩家刚扔过珍珠。
        // 为保持简单与可预期，这里用「末影珍珠子项关 + 位移不算大」的组合排除。
        if (PersonalConfig.TeleportFade.ENDER_PEARL.getBooleanValue() == false
                && isEnderPearlLikeMove(minecraft, packet))
        {
            return false;
        }

        // 淡入时长为 0 ⇒ 不扣包，只做淡出（逃生门）。
        long fadeIn = fadeInMs();

        if (fadeIn <= 0L)
        {
            if (phase == Phase.NONE)
            {
                phase = holdMs() > 0L ? Phase.HOLD : Phase.FADE_OUT;
                phaseStart = System.currentTimeMillis();
            }

            return false;
        }

        // ③ 防频闪：刚放行过一个包，短时间内的新包不扣。
        if (lastAppliedAt != 0L && System.currentTimeMillis() - lastAppliedAt < MIN_REHOLD_GAP_MS)
        {
            return false;
        }

        // 已经在淡入中又来包：换成最新的那个（服务端一次传送可能连发几个）。
        if (pending == null)
        {
            pendingSince = System.currentTimeMillis();
        }

        pending = packet;
        phase = Phase.FADE_IN;
        phaseStart = System.currentTimeMillis();

        if (fadeLogs < 3)
        {
            fadeLogs++;
            ink.xiuming.xtweak.feature.XtweakLog.info("传送淡入淡出", "开始",
                    "扣住位置包，准备淡入 {}ms（第 {} 次，仅前 3 次会记日志）", fadeIn, fadeLogs);
        }

        return true;
    }

    /**
     * 玩家是否<b>刚刚</b>上/下载具（两帧内载具实体变过）。
     *
     * <p>上/下载具时服务端会补一个位置包，但它不是传送 —— 用这一条把它排除掉。</p>
     */
    private static boolean justChangedVehicle()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return false;
        }

        Object vehicle = minecraft.player.getVehicle();
        long now = System.currentTimeMillis();

        if (vehicle != lastVehicle)
        {
            lastVehicle = vehicle;
            lastVehicleChangeAt = now;

            // 第一次记录（null -> null）不算变化。
            if (vehicle == null && lastVehicleWereNull)
            {
                return false;
            }

            lastVehicleWereNull = vehicle == null;

            return true;
        }

        lastVehicleWereNull = vehicle == null;

        // 载具没变，但刚刚变过（同一 tick 组内的后续包）也算。
        return lastVehicleChangeAt != 0L && now - lastVehicleChangeAt < VEHICLE_GRACE_MS;
    }

    /**
     * 这个位置包是不是「小位移」（上下马 / 载具同步那种），而不是真正的传送。
     *
     * <p>真正的传送（末影珍珠 / 传送门 / {@code /tp}）几乎总是跨很远；
     * 而上下马时的位置包通常只差几格。这里用 8 格作为分界，
     * <b>宁可少淡一次，也不要给正常骑乘加特效</b>。</p>
     */
    private static boolean isSmallMove(Minecraft minecraft, ClientboundPlayerPositionPacket packet)
    {
        try
        {
            var change = packet.change();
            double dx = Math.abs(change.position().x - minecraft.player.getX());
            double dy = Math.abs(change.position().y - minecraft.player.getY());
            double dz = Math.abs(change.position().z - minecraft.player.getZ());

            return dx < SMALL_TELEPORT_BLOCKS && dy < SMALL_TELEPORT_BLOCKS && dz < SMALL_TELEPORT_BLOCKS;
        }
        catch (Throwable ignored)
        {
            // 读不到就按"是传送"处理（保持原有行为）。
            return false;
        }
    }

    /**
     * 这个位置包像不像末影珍珠落地造成的传送。
     *
     * <p>末影珍珠的特征：<b>玩家身上没有载具</b>、位移<b>中等</b>（8~64 格，
     * 不是 {@code /tp} 那种跨几百格）、而且通常伴随一次摔落伤害 tick。</p>
     *
     * <p>用户口径：默认<b>不</b>让末影珍珠触发淡入淡出；只有子项
     * {@code teleportFadeEnderPearl} 打开时才包含进来。</p>
     */
    private static boolean isEnderPearlLikeMove(Minecraft minecraft, ClientboundPlayerPositionPacket packet)
    {
        try
        {
            if (minecraft.player.getVehicle() != null)
            {
                return false;
            }

            var change = packet.change();
            double dx = Math.abs(change.position().x - minecraft.player.getX());
            double dy = Math.abs(change.position().y - minecraft.player.getY());
            double dz = Math.abs(change.position().z - minecraft.player.getZ());
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

            // 末影珍珠的典型投掷距离：8 ~ 64 格。
            return distance >= SMALL_TELEPORT_BLOCKS && distance <= ENDER_PEARL_MAX_BLOCKS;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    /** 每个客户端 tick 推进阶段；由 tick mixin 调用。 */
    public static void onClientTick(Minecraft minecraft)
    {
        // ③ 功能被关掉：手里的包必须立刻放行，绝不能留着（上一版就是这么卡死的）。
        if (isEnabled() == false)
        {
            if (pending != null)
            {
                applyPending(minecraft);
            }

            phase = Phase.NONE;
            return;
        }

        long now = System.currentTimeMillis();

        // 记录「世界第一次出现的时刻」，给进服宽限期用。
        if (worldSince == 0L)
        {
            worldSince = now;
        }

        if (phase == Phase.NONE)
        {
            return;
        }
        long elapsed = now - phaseStart;

        // 硬上限：不管走到哪个阶段，扣太久一律放行。
        if (pending != null && now - pendingSince >= MAX_HOLD_MS)
        {
            applyPending(minecraft);
            return;
        }

        switch (phase)
        {
            case FADE_IN ->
            {
                if (elapsed >= fadeInMs())
                {
                    // 全黑那一刻才真正把人移过去。
                    applyPending(minecraft);
                }
            }
            case HOLD ->
            {
                if (elapsed >= holdMs())
                {
                    phase = Phase.FADE_OUT;
                    phaseStart = now;
                }
            }
            case FADE_OUT ->
            {
                if (elapsed >= fadeOutMs())
                {
                    phase = Phase.NONE;
                }
            }
            default ->
            {
            }
        }
    }

    /**
     * 把扣住的包交给原版自己的处理器（相机就在这一刻瞬移，而画面是全黑的）。
     *
     * <p>{@link #applying} 置位期间重入的 {@link #holdTeleport} 会直接放行 ——
     * 这是本类唯一正确的「自己调自己」的方式。</p>
     */
    private static void applyPending(Minecraft minecraft)
    {
        ClientboundPlayerPositionPacket packet = pending;
        pending = null;

        if (packet != null && minecraft != null && minecraft.getConnection() != null)
        {
            applying = true;

            try
            {
                // 原版自己的处理：写坐标 + 发接受传送回执 + 重报位置。
                // 只比平时晚了 fadeInMs，协议层看不出异常。
                minecraft.getConnection().handleMovePlayer(packet);
            }
            finally
            {
                applying = false;
            }
        }

        lastAppliedAt = System.currentTimeMillis();

        phase = holdMs() > 0L ? Phase.HOLD : Phase.FADE_OUT;
        phaseStart = System.currentTimeMillis();
    }

    /** 断开世界时清理：绝不让一个包跨世界留着。 */
    public static void onWorldUnavailable()
    {
        pending = null;
        applying = false;
        phase = Phase.NONE;
        worldSince = 0L;
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    /** 当前这层遮罩应该有多不透明（0 = 不画）。 */
    public static int currentAlpha()
    {
        if (isEnabled() == false)
        {
            return 0;
        }

        long elapsed = System.currentTimeMillis() - phaseStart;

        if (elapsed < 0L)
        {
            phase = Phase.NONE;
            return 0;
        }

        return switch (phase)
        {
            case FADE_IN -> (int) (255L * Math.min(elapsed, fadeInMs()) / Math.max(1L, fadeInMs()));
            case HOLD -> 255;
            case FADE_OUT -> (int) (255L * Math.max(0L, fadeOutMs() - elapsed) / fadeOutMs());
            case NONE -> 0;
        };
    }

    /** 由 mixin 注入在 {@code Gui.render} 的 TAIL 调用：整屏铺一层遮罩。 */
    public static void render(GuiGraphics graphics)
    {
        int alpha = currentAlpha();

        if (alpha <= 0 || graphics == null)
        {
            return;
        }

        int rgb = PersonalConfig.TeleportFade.COLOR.getIntegerValue() & 0x00FFFFFF;

        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (alpha << 24) | rgb);
    }
}