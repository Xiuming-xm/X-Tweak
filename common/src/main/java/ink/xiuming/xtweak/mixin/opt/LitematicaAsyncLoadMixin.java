package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;

import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import fi.dy.masa.litematica.data.DataManager;
import ink.xiuming.xtweak.feature.opt.LitematicaAsyncLoad;

/**
 * <b>多线程投影加载</b>（软依赖）：把 Litematica 的数据加载挪到后台线程。
 *
 * <h2>靶子（javap -p，Litematica 0.26.16）</h2>
 *
 * <pre>
 * public static void DataManager.load()              // 客户端启动/切维度时读放置数据
 * private void DataManager.fromJson(JsonObject)      // 反序列化本体
 * </pre>
 *
 * <h2>做法</h2>
 *
 * <ol>
 *   <li>{@code load()}：开关打开时提交到 {@link LitematicaAsyncLoad} 的后台线程；
 *       关闭时同步调用，与原版一致。</li>
 *   <li>{@code fromJson(...)}：加 {@code synchronized}，保证后台写与客户端线程读互斥。</li>
 * </ol>
 *
 * <p>默认关闭：Litematica 的数据结构并没有为跨线程设计，打开后如果遇到
 * 其它模组在加载期间读取数据导致的问题，关掉即可。</p>
 *
 * <p><b>软依赖</b>：本 mixin 只在装 Litematica 时由 {@code OptMixinPlugin} 放行。</p>
 */
@Mixin(value = DataManager.class, remap = false)
public abstract class LitematicaAsyncLoadMixin
{
    @WrapMethod(method = "load")
    private static void xtweak$asyncLoad(Operation<Void> original)
    {
        if (LitematicaAsyncLoad.isEnabled())
        {
            LitematicaAsyncLoad.loadAsync(original::call);
        }
        else
        {
            original.call();
        }
    }

    @WrapMethod(method = "fromJson")
    private void xtweak$synchronizedFromJson(JsonObject object, Operation<Void> original)
    {
        // 关闭时完全原版：不进入 synchronized、直接调用原方法（同步语义、无额外锁）
        if (!LitematicaAsyncLoad.isEnabled())
        {
            original.call(object);
            return;
        }

        synchronized (this)
        {
            original.call(object);
        }
    }
}
