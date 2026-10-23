package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.feature.fix.CrashGuard;
import ink.xiuming.xtweak.feature.fix.NoModelBakedModel;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.resources.model.ModelManager;

/**
 * <b>「常见崩溃拦截」的缺失模型隔离</b> —— 模型表还没建好时，别让区块构建线程炸掉游戏。
 *
 * <h2>它拦的是哪一次真实崩溃（2026-10-23 实测）</h2>
 *
 * <pre>
 * Sodium ChunkBuilderMeshingTask.execute
 *   → BlockModels.getModel
 *   → ModelManager.getMissingBlockStateModel()          // javap 实测：读 field_57008 后
 *   → this.missingModels.comp_3771()                    // 字段还是 null ⇒ NPE
 * </pre>
 *
 * <p>崩溃报告标题是 {@code Encountered exception while building chunk meshes}，
 * 栈上还有 {@code "this.missingModels" is null}。注意它在 <b>Sodium 的工作线程</b>上，
 * 所以不能只「跳过这一帧」——必须返回一个能用的模型。</p>
 *
 * <h2>靶子与降级</h2>
 *
 * <p>靶子是 {@code net.minecraft.client.resources.model.ModelManager#getMissingBlockStateModel()}
 * （intermediary {@code method_68046}，javap 实测方法体只有
 * {@code getfield field_57008; invokevirtual comp_3771; areturn} 三行）。</p>
 *
 * <p>拦下后返回 {@link NoModelBakedModel#INSTANCE}：一个不产出任何几何的模型
 * ⇒ <b>这个方块这一帧什么都不画</b>（用户口径：类似没加载出来一样），
 * 不进世界数据、不影响碰撞与服务端。</p>
 *
 * <p>开关关闭、或异常是 {@code VirtualMachineError} / {@code InterruptedException} 时原样抛出。</p>
 */
@Mixin(ModelManager.class)
public abstract class CrashGuardMissingModelMixin
{
    @WrapMethod(method = "getMissingBlockStateModel")
    private BlockStateModel xtweak$guardMissingModel(Operation<BlockStateModel> original)
    {
        try
        {
            return original.call();
        }
        catch (Throwable error)
        {
            if (CrashGuard.shouldCatch("缺失模型表", "getMissingBlockStateModel", error))
            {
                // 空模型：不画任何几何，等价于「这个方块还没加载出来」。
                return NoModelBakedModel.INSTANCE;
            }

            throw error;
        }
    }
}