package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * <b>客户端飞行的「反作弊兼容」子项</b>（2026-10-23 新增）。
 *
 * <h2>它要解决什么</h2>
 *
 * <p>「客户端飞行」是只在本地把 {@code abilities.flying} 立起来；服务端不认。
 * 原版服务端对飞行有两条硬校验（javap 实测常量）：</p>
 *
 * <ul>
 *   <li>连续 {@code flying} 超过 <b>6400 tick</b> ⇒ 才会真正被踢（所以"不换位置"要很久才炸）；</li>
 *   <li>更早触发的是<b>移动校验</b>：一次上报的位移里竖直方向过小/与重力不符，
 *       会被 {@code moved wrongly} / 回拉打断 —— 悬停不动是最容易被盯上的形态。</li>
 * </ul>
 *
 * <p>所以这里只做一件事：<b>每 N tick 让重力带一帧下沉</b>，让原版每 tick 的位置包
 * 带上一点真实的竖直位移（服务端看到的是"在缓慢下降"，而不是"悬停"）。</p>
 *
 * <h2>参数与边界</h2>
 *
 * <ul>
 *   <li>{@code 下落间隔} 默认 <b>40 tick</b>（服务端飞行上限是 6400 tick，这里差两个数量级）；</li>
 *   <li>{@code 下落距离} 默认 <b>0.05 格</b>，<b>上限硬压 0.08</b> —— 超过 0.08 原版会直接
 *       {@code stopFlying}（这个阈值在 {@code Abilities} 的判定里）；</li>
 *   <li>{@code 回补下落} 默认关：开了之后在下个间隔内用 {@code deltaY} 慢慢加回去
 *       （会有轻微上下浮动，用户口径已经接受）；</li>
 *   <li><b>绝不发自定义包</b>：只改本地 {@code deltaMovement}，由原版自己的位置包带出去；</li>
 *   <li>只在「真的在飞 + 不在跳跃 + 不在落地」时动作，关掉开关时一行不改。</li>
 * </ul>
 */
public final class AntiCheatFlightCompat
{
    /** 每个 tick 计数器（下沉节拍）。 */
    private static int fallCounter;

    /** 回补剩余 tick。 */

    /** 生效日志只打一次。 */
    private static boolean loggedActive;
    private static int restoreTicks;

    private AntiCheatFlightCompat()
    {
    }

    /** 是否启用（父项开 + 子项开）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CLIENT_FLIGHT.getBooleanValue()
                && PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_COMPAT.getBooleanValue();
    }

    /** 每个客户端 tick 调用（由 {@link LocalFlightState#onClientTick()} 转发）。 */
    public static void onClientTick(Minecraft minecraft, LocalPlayer player)
    {
        if (minecraft == null || player == null || minecraft.level == null
                || player.getAbilities() == null
                || player.getAbilities().flying == false
                || player.onGround()
                )
        {
            fallCounter = 0;
            restoreTicks = 0;
            return;
        }

        if (isEnabled() == false)
        {
            fallCounter = 0;
            restoreTicks = 0;
            return;
        }

        int interval = Math.max(5, PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_INTERVAL.getIntegerValue());
        // 上限硬压 0.08：超过它原版会直接解除飞行。
        double distance = Math.min(0.08D,
                Math.max(0.01D, PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_DISTANCE.getDoubleValue()));
        boolean restore = PersonalConfig.LocalFlight.Flight.ANTI_CHEAT_RESTORE.getBooleanValue();

        // 按跳跃键时原版自己在上升，别叠加我们的位移。
        if (minecraft.options != null && minecraft.options.keyJump != null
                && minecraft.options.keyJump.isDown())
        {
            return;
        }

        Vec3 delta = player.getDeltaMovement();

        if (++fallCounter >= interval)
        {
            fallCounter = 0;
            player.setDeltaMovement(delta.x, -distance, delta.z);
            restoreTicks = restore ? Math.max(0, interval - 1) : 0;
            return;
        }

        if (restoreTicks > 0)
        {
            restoreTicks--;
            double step = distance / Math.max(1, interval - 1);
            player.setDeltaMovement(delta.x, delta.y + step, delta.z);
        }
    }
}