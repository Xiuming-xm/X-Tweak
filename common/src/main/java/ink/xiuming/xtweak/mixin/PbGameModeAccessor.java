package ink.xiuming.xtweak.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 「活塞强制破坏」读取客户端挖掘状态的只读入口。
 *
 * <p>字段名/类型来自 1.21.11 官方映射的 javap 实测：</p>
 * <pre>
 * private net.minecraft.core.BlockPos destroyBlockPos;
 * private net.minecraft.world.item.ItemStack destroyingItem;
 * private float destroyProgress;
 * private int destroyDelay;
 * private boolean isDestroying;
 * </pre>
 *
 * <p><b>为什么用 accessor 而不是反射</b>：字段是私有的，但访问频率是每 tick；
 * accessor 在启动期一次性生成，运行期就是普通方法调用，不会像反射那样在热路径上
 * 有查找/反射开销，也不会因为字段名写错而静默失败（写错会在类加载时直接报错）。</p>
 *
 * <p>读写分离：读用于状态观察；唯一的写入口是清理阶段的提前收尾（把进度写成 1.0），
 * MINE 阶段仍只读、绝不修改原版进度。</p>
 */
@Mixin(MultiPlayerGameMode.class)
public interface PbGameModeAccessor
{
    /** 当前累积的客户端挖掘进度（0~1）。 */
    @Accessor("destroyProgress")
    float getDestroyProgress();

    /** 写客户端挖掘进度（清理阶段提前收尾用；MINE 阶段绝不调用）。 */
    @Accessor("destroyProgress")
    void setDestroyProgress(float value);

    /** 客户端是否处于「正在破坏方块」状态。 */
    @Accessor("isDestroying")
    boolean isDestroyingBlock();

    /** 当前正在破坏的方块坐标（可能为 null）。 */
    @Accessor("destroyBlockPos")
    BlockPos getDestroyBlockPos();

    /** 开始挖掘时记录的手持物品（用于确认「服务端认为我在用什么挖」）。 */
    @Accessor("destroyingItem")
    ItemStack getDestroyingItem();

    /** 原版的启动延迟（开始挖掘后的前几次调用只递减它，不加进度）。 */
    @Accessor("destroyDelay")
    int getDestroyDelay();

    /** 清空原版启动延迟（只用于清理阶段；服务端不检查这个纯客户端节流）。 */
    @Accessor("destroyDelay")
    void setDestroyDelay(int value);
}
