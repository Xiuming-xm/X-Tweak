package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.seedcrack.SeedCrackObservations;

import net.minecraft.network.protocol.game.ClientboundLoginPacket;

/**
 * <b>采集服务端下发的种子值</b> —— 登录包里的 {@code CommonPlayerSpawnInfo.seed()}。
 *
 * <h2>为什么这个值重要</h2>
 *
 * <p>1.19+ 起，服务器在登录 / 重生包里下发一个「种子值」给客户端，
 * 客户端拿它来同步群系噪声。这个值<b>可能是原种子、也可能是它的哈希</b>
 * （需求文档明确要求实测校准、不要直接抄别人的实现）。</p>
 *
 * <p>一旦拿到它，就有了「2^16 次 SHA-256 就能验完」的<b>终审 oracle</b>：
 * 任何 48 位候选，只要高 16 位猜对，就一定被这个值认出来。
 * 这是把 48 位补成 64 位的唯一可靠途径（除非能跑群系前向模拟）。</p>
 *
 * <h2>为什么注入在「包自己的 handle」上</h2>
 *
 * <p>{@code ClientboundLoginPacket} 是 record，字段有公开访问器
 * {@code commonPlayerSpawnInfo()}（javap 实测）。注入在它自己的
 * {@code handle(...)} 入口，比去猜 {@code ClientPacketListener} 里的
 * 方法名稳得多 —— 方法名猜错会直接导致<b>启动即崩</b>
 * （2026-10-21 踩过这个坑，见 HANDOVER 与 AtAudit 的 CRASH-METHOD 判定）。</p>
 */
@Mixin(ClientboundLoginPacket.class)
public abstract class ClientboundLoginPacketMixin
{
    @Inject(method = "handle", at = @At("HEAD"))
    private void xtweak$captureServerSeed(net.minecraft.network.protocol.game.ClientGamePacketListener listener,
            CallbackInfo ci)
    {
        try
        {
            long seed = ((ClientboundLoginPacket) (Object) this).commonPlayerSpawnInfo().seed();

            SeedCrackObservations.setServerSeed(seed, "登录包",
                    ink.xiuming.xtweak.feature.seedcrack.SeedCrackServer.currentKey());
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 采集失败不影响游戏
        }
    }
}
