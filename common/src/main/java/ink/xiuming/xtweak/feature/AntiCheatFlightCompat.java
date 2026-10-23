package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * <b>客户端飞行的「反作弊兼容」子项</b>。
 *
 * <h2>要解决的踢人机制（2026-10-23 实测确认）</h2>
 *
 * <p>服务端 {@code ServerGamePacketListenerImpl} 有一段"浮空检测"：客户端连续
 * <b>80 tick（4 秒）</b>没有产生<b>向下至少 0.03125 格</b>的位移，就判定为"未授权飞行"，
 * 断开原因写作 <b>「此服务器未启用飞行」</b>（"Flying is not enabled on this server"）。
 * 所以只要周期性产生一点<b>真实的下落</b>，计数就会重置 —— 这就是本功能要做的事。</p>
 *
 * <h2>为什么必须是「直接改坐标」</h2>
 *
 * <p>本方法由 {@code LocalFlightPlayerMixin} 挂在 {@code LocalPlayer.tick()} 的 <b>TAIL</b>。
 * 如果在这里改 {@code deltaMovement}，<b>下一 tick</b> 的飞行逻辑（{@code aiStep}）会重新
 * 计算 Y 速度并把它覆盖成 0 —— 等于一次都没掉（这是 2026-10-23 第一版失效的原因）。
 * 所以这里直接 {@code setPos(y - distance)}：位置真的变了，原版每 tick 的位置包
 * 自然会把这段下落报给服务端。</p>
 *
 * <h2>参数边界</h2>
 *
 * <ul>
 *   <li>间隔默认 40 tick（判定窗口 80 tick，留一半余量；调小更安全）；</li>
 *   <li>距离默认 0.05 格，<b>硬上限 0.08</b>（超过 0.08 原版会直接解除飞行）；
 *       同时必须 ≥ 0.03125（否则服务端认为"没在掉"，检查的正是这个阈值）；</li>
 *   <li>「回补下落」默认关：开了之后在下个间隔内每次 {@code +distance/(interval-1)} 慢慢爬回；</li>
 *   <li>只在<b>真的在飞</b>（{@code abilities.flying}）+ 腾空 + 没按跳跃键时动作。</li>
 * </ul>
 */
public final class AntiCheatFlightCompat
{
    /** 服务端"浮空检测"的垂直位移阈值（javap 实测常量 -0.03125）。 */
    private static final double SERVER_FALL_THRESHOLD = 0.03125D;

    /** 每个 tick 计数器（下沉节拍）。 */
    private static int fallCounter;

    /** 回补剩余 tick。 */
    private static int restoreTicks;

    /** 一次性诊断日志：第一次真正进入本方法时打印当时的状态。 */
    private static boolean loggedEnter;

    /** 一次性诊断日志：第一次真的下沉。 */
    private static boolean loggedFall;

    private AntiCheatFlightCompat()
    {
    }

    /** 是否启用（父项开 + 子项开）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIENT_FLIGHT.getBooleanValue()
                && PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_COMPAT.getBooleanValue();
    }

    /** 每个客户端 tick 调用（由 {@code LocalFlightState.onClientTick()} 转发）。 */
    public static void onClientTick(Minecraft minecraft, LocalPlayer player)
    {
        if (minecraft == null || player == null || player.getAbilities() == null)
        {
            return;
        }

        if (loggedEnter == false)
        {
            loggedEnter = true;
            XtweakLog.info("反作弊兼容", "进入", "开关=" + isEnabled()
                    + " flying=" + player.getAbilities().flying
                    + " mayfly=" + player.getAbilities().mayfly
                    + " onGround=" + player.onGround()
                    + " y=" + String.format("%.2f", player.getY()));
        }

        if (isEnabled() == false || player.getAbilities().flying == false || player.onGround())
        {
            fallCounter = 0;
            restoreTicks = 0;
            return;
        }

        // 按跳跃键时原版自己在上升，别叠加我们的位移。
        if (minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown())
        {
            return;
        }

        int interval = Math.max(5, PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_INTERVAL.getIntegerValue());

        // 下限压到服务端判定阈值之上（0.03125），上限压到原版"解除飞行"阈值之下（0.08）。
        double distance = Math.min(0.08D, Math.max(SERVER_FALL_THRESHOLD + 0.005D,
                PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_DISTANCE.getDoubleValue()));

        boolean restore = PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_RESTORE.getBooleanValue();

        if (++fallCounter >= interval)
        {
            fallCounter = 0;
            player.setPos(player.getX(), player.getY() - distance, player.getZ());
            restoreTicks = restore ? Math.max(0, interval - 1) : 0;

            if (loggedFall == false)
            {
                loggedFall = true;
                XtweakLog.info("反作弊兼容", "生效", "首次下沉 " + String.format("%.3f", distance)
                        + " 格（间隔 " + interval + " tick）→ y=" + String.format("%.2f", player.getY()));
            }

            return;
        }

        if (restoreTicks > 0)
        {
            restoreTicks--;
            double step = distance / Math.max(1, interval - 1);
            player.setPos(player.getX(), player.getY() + step, player.getZ());
        }
    }
}