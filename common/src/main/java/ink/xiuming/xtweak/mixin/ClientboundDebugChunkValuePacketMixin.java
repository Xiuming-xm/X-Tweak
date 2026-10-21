package ink.xiuming.xtweak.mixin;

import java.util.List;
import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.seedcrack.SeedCrackObservations;

import net.minecraft.network.protocol.game.ClientboundDebugChunkValuePacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.util.debug.DebugStructureInfo;
import net.minecraft.util.debug.DebugSubscription;
import net.minecraft.util.debug.DebugSubscriptions;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * <b>采集结构位置观测</b> —— 调试订阅的「结构」通道。
 *
 * <h2>通道是什么</h2>
 *
 * <p>1.21.9+ 的 {@code DebugSubscriptions.STRUCTURES}：客户端主动发
 * {@code ServerboundDebugSubscriptionRequestPacket} 订阅后，服务端会把每个区块的
 * {@code StructureStart.boundingBox} 与全部 piece 的包围盒下发下来
 * （{@code ClientboundDebugChunkValuePacket}）。</p>
 *
 * <p>服务端<b>不做权限校验</b>（{@code ServerPlayNetworkHandler} 直接接受），
 * 所以这是一个「免权限的精确结构位置源」—— 结构破解的原料就靠它。</p>
 *
 * <h2>采集到的信息</h2>
 *
 * <p>每条观测 = 结构的<b>起始区块</b>（{@code floorDiv(minX, 16)}）+ <b>尺寸</b>
 * （包围盒跨了几个区块）。</p>
 *
 * <p><b>已知的不精确处</b>：包围盒的最小角是<b>模板原点</b>，而结构是放在
 * 「区域格 × spacing + 格内偏移」那个区块上的，模板原点通常落在同一区块内，
 * 但多区块结构（村庄 / 古代城市 / 试炼室）不一定。对求解器来说这只会导致
 * 「算不出解」，不会产生假解（求解器要求多个观测同时自洽）。</p>
 *
 * <h2>注入点</h2>
 *
 * <p>注入在包自己的 {@code handle(...)} 入口 —— record 的访问器
 * {@code update()} / {@code chunkPos()} 是公开的（javap 实测），
 * 不需要去猜 {@code ClientPacketListener} 的方法名。</p>
 */
@Mixin(ClientboundDebugChunkValuePacket.class)
public abstract class ClientboundDebugChunkValuePacketMixin
{
    @Inject(method = "handle", at = @At("HEAD"))
    private void xtweak$captureStructures(ClientGamePacketListener listener, CallbackInfo ci)
    {
        try
        {
            // 采集开关：关掉结构采集时直接不记（省内存、少写盘）
            if (ink.xiuming.xtweak.config.PersonalConfig.SeedCrack.COLLECT_STRUCTURES
                    .getBooleanValue() == false)
            {
                return;
            }

            ClientboundDebugChunkValuePacket self = (ClientboundDebugChunkValuePacket) (Object) this;
            DebugSubscription.Update<?> update = self.update();

            if (update == null || update.subscription() != DebugSubscriptions.STRUCTURES)
            {
                return;
            }

            Optional<?> value = update.value();

            if (value.isEmpty() || value.get() == null)
            {
                return;
            }

            if (value.get() instanceof List<?> list)
            {
                for (Object element : list)
                {
                    if (element instanceof DebugStructureInfo info)
                    {
                        BoundingBox box = info.boundingBox();

                        if (box == null)
                        {
                            continue;
                        }

                        int sizeX = (box.maxX() - box.minX() + 16) / 16;
                        int sizeZ = (box.maxZ() - box.minZ() + 16) / 16;

                        // 2026-10-22 关键修正：**用「起始片」定位放置区块**。
                        //
                        // 整体包围盒是所有 piece 的并集 —— 村庄 / 古代城市这类会往四周长，
                        // 它的最小角可能偏出放置区块好几格 ⇒ 用它当约束必然解不出来。
                        // 而 DebugStructureInfo.Piece 带 isStart() 标志，
                        // 起始片就在服务器真正放置结构的那一格 ⇒ 精确。
                        BoundingBox startBox = null;

                        for (Object piece : info.pieces())
                        {
                            if (piece instanceof DebugStructureInfo.Piece p
                                    && p.isStart()
                                    && p.boundingBox() != null)
                            {
                                startBox = p.boundingBox();
                                break;
                            }
                        }

                        if (startBox != null)
                        {
                            SeedCrackObservations.addStructure(
                                    Math.floorDiv(startBox.minX(), 16),
                                    Math.floorDiv(startBox.minZ(), 16),
                                    sizeX, sizeZ,
                                    startBox.maxX() - startBox.minX() + 1,
                                    startBox.maxY() - startBox.minY() + 1,
                                    startBox.maxZ() - startBox.minZ() + 1,
                                    true);
                        }
                        else
                        {
                            // 没有起始片（少数结构）⇒ 只能用整体包围盒，标记为「定位不精确」
                            SeedCrackObservations.addStructure(
                                    Math.floorDiv(box.minX(), 16),
                                    Math.floorDiv(box.minZ(), 16),
                                    sizeX, sizeZ,
                                    box.maxX() - box.minX() + 1,
                                    box.maxY() - box.minY() + 1,
                                    box.maxZ() - box.minZ() + 1,
                                    false);
                        }
                    }
                }
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 采集失败不影响游戏
        }
    }
}
