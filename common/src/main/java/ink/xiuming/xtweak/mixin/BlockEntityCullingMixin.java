package ink.xiuming.xtweak.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.BlockEntityCulling;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.LevelRenderState;

/**
 * 方块实体渲染优化（⑦a）—— 在 <b>抽帧</b> 阶段把「不该渲染」的方块实体挡掉。
 *
 * <h2>1. 靶子（javap -p -c，1.21.11 官方映射，见 {@code _dsh_batch3/javap/}）</h2>
 *
 * <pre>
 * private void extractVisibleEntities(Camera, Frustum, DeltaTracker, LevelRenderState)   // 唯一命中
 * private void extractVisibleBlockEntities(Camera, float, LevelRenderState)             // 唯一命中
 * </pre>
 *
 * <p>调用顺序（{@code addMainPass} 的 lambda 里，偏移 197 与 219）：
 * {@code extractVisibleEntities} → {@code extractVisibleBlockEntities}，
 * 两者用同一个 {@code Frustum}（{@code prepareCullFrustum} 的产物）。</p>
 *
 * <p>{@code extractVisibleBlockEntities} 里 {@code java/util/List.add} 一共出现
 * <b>2 次</b>：偏移 278（区块段那一段循环）与偏移 368（全局渲染那一段循环）。
 * 本 mixin 的 {@code @Redirect} 只钉 <b>ordinal = 0</b>，即<b>只影响第一段</b>；
 * 第二段原样不动（见 {@link BlockEntityCulling} 的已知限制）。</p>
 *
 * <h2>2. 为什么是 {@code @Redirect} 而不是 {@code @Inject}</h2>
 *
 * <p>需要的是「这一条 {@code add} 不生效」，而不是「方法前后做点事」。
 * {@code @Redirect} 能拿到 {@code List} 与 {@code BlockEntityRenderState} 两个实参，
 * 原样转发或不转发都由我们决定，是这里最贴合语义的注入器。</p>
 *
 * <p>{@code target} 写的是 <b>JDK</b> 类 {@code java/util/List}，
 * 不含 {@code net/minecraft}、因此不会触发硬规则第 2 条的「双 L」问题；
 * {@code @At} 里也没有任何 Mojang 名。</p>
 *
 * <h2>3. 关闭时等价</h2>
 *
 * <p>{@link BlockEntityCulling#shouldCull} 第一行读开关，关闭时恒返回 false，
 * 于是 {@code @Redirect} 原样执行 {@code list.add(state)} 并返回它的返回值
 * （调用方那条 {@code pop} 丢弃返回值）。不写字段、不改列表、不改顺序。</p>
 *
 * <h2>4. 新增 mixin 的注册</h2>
 *
 * <p>本类在 {@code fabric/src/main/resources/xtweak-common.mixins.json} 的
 * {@code client} 数组末尾注册。{@code LevelRenderer} 上原有
 * {@code OutlineMergeMixin} / {@code SleepThreatBoxMixin} 两个 mixin，
 * 各自只服务一个功能；本功能独立成文件，避免把方块实体裁剪塞进「轮廓合并」或
 * 「睡眠怪物方框」的 mixin 里。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class BlockEntityCullingMixin
{
    /**
     * 记下当帧的视锥与相机位置（{@link BlockEntityCulling#captureFrustum}）。
     *
     * <p>放在 {@code extractVisibleEntities} 的 HEAD：这是本帧唯一一处能拿到
     * {@code prepareCullFrustum} 产物的公开注入点，而它<b>先于</b>
     * {@code extractVisibleBlockEntities} 执行。开关关闭时该调用第一行就返回。</p>
     */
    @Inject(method = "extractVisibleEntities", at = @At("HEAD"))
    private void xtweak$captureCullFrustum(Camera camera, Frustum frustum, DeltaTracker deltaTracker,
                                          LevelRenderState levelRenderState, CallbackInfo ci)
    {
        BlockEntityCulling.captureFrustum(camera, frustum);
    }

    /**
     * 把 {@code LevelRenderState.blockEntityRenderStates.add(state)} 换成一个带裁剪判断的版本。
     *
     * <p>返回 {@code false} 时这条 {@code add} 不生效 —— 该方块实体本帧<b>没有渲染状态</b>，
     * 后面的 {@code submitBlockEntities} 自然也不会提交它。</p>
     *
     * <p><b>⚠ 签名必须用擦除后的 {@code Object}，不能写 {@code BlockEntityRenderState}</b>：
     * {@code @Redirect} 的回调形参必须与目标调用的<b>描述符等价</b>，而
     * {@code List.add(Object)} 的字节码描述符是 {@code (Ljava/lang/Object;)Z}
     * （泛型在字节码里被擦除）。写成 {@code BlockEntityRenderState} 会在 APPLY 阶段报
     * "has an invalid signature ... expected java.lang.Object" 并<b>启动崩溃</b>
     * （2026-10-17 实际踩过）。方法体内部再自行 cast。</p>
     */
    @Redirect(
            method = "extractVisibleBlockEntities",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
    private boolean xtweak$cullBlockEntity(List<BlockEntityRenderState> states, Object state)
    {
        if (state instanceof BlockEntityRenderState beState && BlockEntityCulling.shouldCull(beState))
        {
            return false;
        }

        return states.add((BlockEntityRenderState) state);
    }
}
