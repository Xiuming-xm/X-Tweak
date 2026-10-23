package ink.xiuming.xtweak.feature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;

/**
 * <b>「重新进入滑翔」的唯一出口</b>（2026-10-17 新增）——
 * 让「自动切换鞘翅」与「鞘翅弹跳」共用同一套三步，避免各写一份、各自漏发包。
 *
 * <h2>1. 为什么必须是三步</h2>
 *
 * <p>javap 实测（1.21.11 官方映射）客户端进入滑翔的<b>唯一</b>路径在
 * {@code LocalPlayer.aiStep()}：</p>
 *
 * <pre>
 * if (input.keyPresses.jump() &amp;&amp; !flag &amp;&amp; !flag2 &amp;&amp; !onClimbable()
 *         &amp;&amp; this.tryToStartFallFlying()) {
 *     this.connection.send(new ServerboundPlayerCommandPacket(this,
 *             ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
 * }
 * </pre>
 *
 * <p>也就是说原版是「{@code tryToStartFallFlying()}（本地预测）+ 发
 * {@code START_FALL_FLYING} 包（告诉服务端）」两步缺一不可：</p>
 *
 * <ul>
 *   <li>{@code tryToStartFallFlying()}：{@code !isFallFlying() &amp;&amp; canGlide() &amp;&amp; !isInWater()}
 *       ⇒ {@code startFallFlying()} ⇒ {@code setSharedFlag(7, true)}，<b>只改客户端本地</b>的
 *       共享标志位；</li>
 *   
 * </ul>
 *
 * <p><b>只做第一步是不够的</b>：本地标志位（{@code SynchedEntityData} 的 flag 7）是
 * 服务端 → 客户端的同步数据，下一帧服务端的值就会把本地预测覆盖掉 ——
 * 「鞘翅弹跳弹起后没有继续滑翔」的根因就是上一版只用 {@code @Invoker} 调了
 * {@code setSharedFlag(7, true)}、一个包都没发。</p>
 *
 * <h2>2. 与 {@link ElytraAutoSwitch} / {@link ElytraBounce} 的关系</h2>
 *
 * <p>自动切换鞘翅在「换上鞘翅那一枪」后调它；鞘翅弹跳在「弹起后」调它（先当刻试一次，
 * 失败就在下一 tick 的 {@code Minecraft.tick()} TAIL 重试，见
 * {@link ElytraBounce#onClientTick()}）。两处逻辑相同，所以抽到这一个类里。</p>
 *
 * <p><b>纯客户端</b>：只调原版 {@code Player.tryToStartFallFlying()} 与原版包，不含任何自定义包。</p>
 */
public final class ElytraGlideStart
{
    private ElytraGlideStart()
    {
    }

    /**
     * <b>只发 {@code START_FALL_FLYING} 包</b>，不做本地预测（{@code tryToStartFallFlying}）。
     *
     * <h2>为什么需要它</h2>
     *
     * <p>{@link #start} 的第一句是「已经 {@code isFallFlying()} 就直接返回 false」——
     * 而 {@code ElytraKeepGlidingMixin} 会在切甲窗口内把本地滑翔<b>强制顶成 true</b>，
     * 于是 {@code start()} 永远提前返回、<b>永远不发包</b>，服务端根本不知道玩家想滑翔
     * ⇒ 用户实测的「刚起飞一直扑腾、烟花用不出去」。</p>
     *
     * <p>本方法跳过那段提前返回，直接向服务端声明「我要滑翔」。
     * 本地状态已由 mixin 维持，不需要再调 {@code tryToStartFallFlying()}。</p>
     */
    public static boolean forceNotifyServer(LocalPlayer player)
    {
        if (player == null || player.connection == null)
        {
            return false;
        }

        try
        {
            player.connection.send(new ServerboundPlayerCommandPacket(player,
                    ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));

            return true;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    /**
     * 尝试「现在就把滑翔接上」：{@code tryToStartFallFlying()} 成功之后才发
     * {@code START_FALL_FLYING} 包。
     *
     * <p>已经在滑翔（{@code isFallFlying() == true}）时<b>不发包</b>并返回 {@code false} ——
     * 那种情况说明本地已经是滑翔状态，没有「重新进入」这回事；调用方要区分
     * 「本来就在滑翔」与「刚刚接上」，请自己先看 {@code player.isFallFlying()}。</p>
     *
     * @return {@code true} 只在「这一次真的 tryToStartFallFlying() 成功并发出包」时
     */
    public static boolean start(LocalPlayer player)
    {
        if (player == null || player.connection == null)
        {
            return false;
        }

        // 已经在滑翔：本地标志位已经是 true，服务端那边也是（或正在同步），不需要再发。
        if (player.isFallFlying())
        {
            return false;
        }

        if (player.tryToStartFallFlying() == false)
        {
            return false;
        }

        player.connection.send(new ServerboundPlayerCommandPacket(player,
                ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));

        return true;
    }
}
