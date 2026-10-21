package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;

import ink.xiuming.xtweak.feature.fix.RenderCrashGuard;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * <b>顶点缓冲刷新失败时的拦截点</b>（2026-10-21）。
 *
 * <h2>注入点为什么是这里</h2>
 *
 * <p>1.21.11 的刷新链路（javap 实测 {@code MultiBufferSource$BufferSource}）：</p>
 * <pre>
 * endBatch()                                  ← 一帧结束时统一刷新
 *   └─ endBatch(RenderType)                   ← 从 startedBuilders 里取出缓冲
 *        └─ endBatch(RenderType, BufferBuilder)  ← 私有
 *             └─ BufferBuilder.build()        ← ★ 异常在这里抛出
 * </pre>
 *
 * <p>{@code BufferBuilder.build()} 内部逐个顶点调 {@code endVertex()}，
 * 而 {@code endVertex()} 会在「这个顶点还缺元素」时抛
 * {@code IllegalStateException: Missing elements in vertex: ...}。</p>
 *
 * <h2>为什么「catch 住当作这一层没画」是安全的</h2>
 *
 * <p>{@code endBatch(RenderType)} 的第一件事就是
 * {@code startedBuilders.remove(type)} —— <b>在 {@code build()} 之前</b>。
 * 所以出错的缓冲已经被从表里摘掉了，下一帧 {@code getBuffer} 会新建一个干净的。
 * 不会留下「半成品状态」，也不会每帧累积坏数据。</p>
 *
 * <p>而原版在 {@code build()} 抛异常之后的路径本来就是「这一层没有 MeshData ⇒ 不画」。
 * 我们把异常吃掉、返回 {@code null}，与原版的失败路径<b>完全等价</b>。</p>
 *
 * <h2>为什么要单独记一条管线</h2>
 *
 * <p>{@code endBatch(RenderType, BufferBuilder)} 是私有方法，
 * {@code @Redirect} 的回调拿不到 {@code RenderType} 参数 ——
 * 所以在方法 HEAD 先把它存进一个 {@link Unique} 字段，供重定向回调读取。</p>
 */
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class MultiBufferSourceMixin
{
    /** 当前正在刷新的管线（由 {@link #xtweak$captureFlushType} 写入）。 */
    @Unique
    private RenderType xtweak$flushType;

    /**
     * 在私有方法入口记住「这次刷的是哪条管线」。
     *
     * <p>注意目标方法是 <b>private</b>：Mixin 能定位到它，但 {@code @Redirect} 的回调
     * 只能拿到被重定向的那个调用的参数（这里是 {@code BufferBuilder}），
     * 拿不到外层方法的 {@code RenderType}，所以必须先存一下。</p>
     */
    @Inject(
            method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
            at = @At("HEAD"))
    private void xtweak$captureFlushType(RenderType type, BufferBuilder builder, CallbackInfo ci)
    {
        this.xtweak$flushType = type;
    }

    /**
     * 包住 {@code BufferBuilder.build()}：刷新失败时不让它把游戏带走。
     *
     * <p>开关关着时 {@link RenderCrashGuard#onFlushFailure} 返回 {@code false}，
     * 这里原样抛出 ⇒ 行为与原版完全一致（游戏照原版崩）。</p>
     *
     * <h2>⚠ {@code @At(value=)} 只能写 {@code INVOKE}，不能写 {@code INVOKEVIRTUAL}</h2>
     *
     * <p>2026-10-21 踩过的坑：第一版这里写的是
     * {@code @At(value = "INVOKEVIRTUAL", target = "...")}，
     * 结果<b>游戏启动即崩</b>：</p>
     * <pre>
     * InvalidInjectionException: INVOKEVIRTUAL is not a valid injection point specifier
     *   at MixinProcessor.applyMixins
     *   at KnotClassDelegate.getPostMixinClassByteArray
     * </pre>
     *
     * <p>Mixin 的 {@code @At} 位置选择器里<b>没有</b> {@code INVOKEVIRTUAL} 这一项。
     * 合法的是：{@code HEAD} / {@code RETURN} / {@code TAIL} / {@code INVOKE} /
     * {@code FIELD} / {@code NEW} / {@code LOAD} / {@code STORE} / {@code CONSTANT} /
     * {@code JUMP} / {@code MATCH}。
     * 要匹配一次方法调用，唯一正确的是 {@code INVOKE}（它会同时匹配
     * INVOKEVIRTUAL / INVOKESTATIC / INVOKEINTERFACE / INVOKESPECIAL）。</p>
     *
     * <p><b>为什么静态审计没拦住</b>：审计器只校验「能不能解析出目标方法」和
     * 「{@code @At} 命中几条指令」，把 {@code INVOKEVIRTUAL} 当成了一个位置选择器，
     * 于是判成 {@code OK position selector}。这是审计器的盲区，
     * 已在 {@code AtAudit.java} 里补上「{@code @At} 取值必须是合法 specifier」这一项。</p>
     */
    @Redirect(
            method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;build()Lcom/mojang/blaze3d/vertex/MeshData;"))
    private MeshData xtweak$guardBuild(BufferBuilder builder)
    {
        try
        {
            return builder.build();
        }
        catch (RuntimeException | Error throwable)
        {
            if (!RenderCrashGuard.onFlushFailure(this.xtweak$flushType, throwable))
            {
                throw throwable;
            }

            // 返回 null = 这一层没有 MeshData = 不画（与原版失败路径等价）
            return null;
        }
    }
}
