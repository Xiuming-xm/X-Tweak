package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * <b>「常见崩溃拦截」的方块实体渲染隔离</b>。
 *
 * <h2>靶子（javap 实测 1.21.11）</h2>
 *
 * <pre>
 * BlockEntityRenderDispatcher.tryExtractRenderState   // class_824.method_74348
 *   &lt;E extends BlockEntity, S extends BlockEntityRenderState&gt;
 *   S tryExtractRenderState(E blockEntity, float partialTick,
 *                           ModelFeatureRenderer.CrumblingOverlay crumblingOverlay)
 * </pre>
 *
 * <p>这是方块实体渲染状态的抽取入口，<b>每个可见方块实体每帧都走一遍</b>。
 * 箱子的锁、告示牌文字、刷怪笼的旋转模型……任何一处在这里抛异常都会中断整帧 ⇒ 崩溃。</p>
 *
 * <h2>为什么这里能拦、世界逻辑不能拦</h2>
 *
 * <p>渲染是<b>幂等、可重试、无副作用</b>的：这帧不画，下一帧再试，世界状态一点没变，
 * 所以跳过是安全的。而世界逻辑（方块更新、实体 tick、网络包）一旦吞掉异常，就会出现
 * 「客户端以为这样、服务端以为那样」的不同步 —— 比崩溃更难排查。
 * 所以本功能<b>只拦渲染层</b>。</p>
 *
 * <h2>降级语义</h2>
 *
 * <p>原版这个方法本来就可能返回 null（没有对应渲染器 / 该方块实体不渲染），
 * 表示「这帧跳过它」。我们沿用它：抽取失败 ⇒ 返回 null ⇒ 跳过该方块实体，下一帧重试。</p>
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class CrashGuardBlockEntityRenderMixin
{
    /**
     * 包住方块实体渲染状态抽取；失败且可安全跳过时返回 null。
     *
     * @param blockEntity       正在渲染的方块实体
     * @param partialTick       帧插值
     * @param crumblingOverlay  破坏进度覆盖层（可为 null）
     * @param original          原方法
     */
    @WrapMethod(method = "tryExtractRenderState")
    private BlockEntityRenderState xtweak$guardBlockEntityExtract(BlockEntity blockEntity, float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay, Operation<BlockEntityRenderState> original)
    {
        try
        {
            return original.call(blockEntity, partialTick, crumblingOverlay);
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("方块实体渲染", blockEntity, error))
            {
                // null = 这帧跳过该方块实体，原版照常继续。
                return null;
            }

            throw error;
        }
    }
}
