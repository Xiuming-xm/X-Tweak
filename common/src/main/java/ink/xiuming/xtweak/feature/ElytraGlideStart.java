package ink.xiuming.xtweak.feature;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;

/**
 * <b>「进入滑翔」的唯一出口</b>（2026-10-17 新增）——
 * 让「自动切换鞘翅」「滑翔期周期切甲」「鞘翅弹跳」共用同一套两步，避免各写一份、各自漏发包。
 *
 * <h2>1. 为什么是两步，缺一不可</h2>
 *
 * <p>javap 实测（1.21.11 官方映射）客户端进入滑翔的<b>唯一</b>路径在
 * {@code LocalPlayer.aiStep()}（{@code method_6007}）偏移 670：</p>
 *
 * <pre>
 * 662: onClimbable()          // 若为真跳过
 * 669: tryToStartFallFlying() // method_23668：本地预测
 * 673: ifeq 694               // 失败就不发包
 * 676: new ServerboundPlayerCommandPacket(this, START_FALL_FLYING)
 * 691: connection.send(...)   // ★ 全客户端唯一发这个包的地方
 * 696: wasFallFlying = isFallFlying()
 * </pre>
 *
 * <p>也就是说原版是「{@code tryToStartFallFlying()}（本地预测）+ 发
 * {@code START_FALL_FLYING} 包（告诉服务端）」两步缺一不可：</p>
 *
 * <ul>
 *   <li>{@code tryToStartFallFlying()}（{@code method_23668}）：
 *       {@code !isFallFlying() && canGlide() && !isInWater()}
 *       ⇒ {@code startFallFlying()}（{@code method_23669}）
 *       ⇒ {@code setSharedFlag(7, true)}，<b>只改客户端本地</b>的共享标志位；</li>
 *   <li>包：服务端只有收到它才会把玩家切进滑翔。</li>
 * </ul>
 *
 * <p><b>只做第一步是不够的</b>：本地标志位（{@code SynchedEntityData} 的 flag 7）是
 * 服务端 → 客户端的同步数据，下一帧服务端的值就会把本地预测覆盖掉 ——
 * 「鞘翅弹跳弹起后没有继续滑翔」的根因就是某一版只用 {@code @Invoker} 调了
 * {@code setSharedFlag(7, true)}、一个包都没发。</p>
 *
 * <h2>2. 与其它鞘翅功能的关系</h2>
 *
 * <ul>
 *   <li>{@code ElytraAutoSwitchSimple}：在「换上鞘翅之后」的窗口里逐 tick 重试调它 ——
 *       换装包要一 tick 服务端才确认，当刻 {@code canGlide()} 还是 false；</li>
 *   <li>{@code ElytraDurabilityCycle}：在「鞘翅已确认回到胸甲槽」之后调它，把切甲中断的滑翔接回来；</li>
 *   <li>{@link ElytraBounce}：鞘翅弹跳弹起后调它（先当刻试一次，失败就在下一 tick 的
 *       {@code Minecraft.tick()} TAIL 重试）。</li>
 * </ul>
 *
 * <p><b>纯客户端</b>：只调原版 {@code Player.tryToStartFallFlying()} 与原版包，不含任何自定义包。</p>
 *
 * <p>⚠️ <b>2026-10-23 删除了 {@code forceNotifyServer()}</b>：它是为
 * {@code ElytraKeepGlidingMixin} 服务的「跳过本地预测、硬发包」旁路，而那个 mixin
 * 每 tick 主动写标志 + 补发包，正是「滑翔/站立来回切（扑腾）」的根源，已被
 * {@code ElytraForceGlideMixin}（只改物理分支的读侧、不发包）取代。
 * 旁路失去唯一调用者，一并删除，避免以后有人误用这条会和
 * 服务端 {@code setSharedFlag(7,false)} 打架的路径。</p>
 */
public final class ElytraGlideStart
{
    private ElytraGlideStart()
    {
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
