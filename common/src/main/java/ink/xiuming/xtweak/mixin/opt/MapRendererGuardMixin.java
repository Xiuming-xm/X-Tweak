package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.opt.ItemFrameOptimization;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.MapRenderState;

/**
 * <b>地图渲染的空状态守卫</b> —— 「展示框渲染优化」的<b>崩溃修复</b>（2026-10-20）。
 *
 * <h2>为什么必须在 {@code MapRenderer.draw} 上加这道守卫</h2>
 *
 * <p>用户主世界崩溃（两份 crash-report，10:50:43 与 10:51:26）：</p>
 *
 * <pre>
 * java.lang.NullPointerException: Cannot invoke "XXIdentifierHash.getOrComputeHash()" because "id" is null
 *   at gpu_booster.api.ext.ExtensionsAPI.hashOf
 *   at gpu_booster.client.rendering.RenderTypesCache.make
 *   at net.minecraft.client.render.RenderLayers.handler$...$gpu_booster$cachedText
 *   at net.minecraft.client.render.RenderLayers.text
 *   at net.minecraft.client.render.MapRenderer.draw(MapRenderer.java:37)
 *   at net.minecraft.client.render.entity.ItemFrameEntityRenderer.handler$...$moreculling$optimizedRender
 * </pre>
 *
 * <h2>根因链（每一步都有字节码依据）</h2>
 *
 * <ol>
 *   <li>本模组的展示框优化在 {@code maps_only}（默认值）下<b>跳过</b>
 *       {@code MapRenderer.extractRenderState} —— 这一步本来负责填充
 *       {@code MapRenderState.field_53638}（地图纹理 id，类型 {@code Identifier}，<b>可为 null</b>）；</li>
 *   <li>{@code MapRenderer.draw} 第一件事就是读它：
 *       <pre>
 * 0: aload_3
 * 3: getfield  field_53638:Lnet/minecraft/class_2960;   // ← 可能是 null
 * 6: invokestatic RenderLayers.method_76022:(Lclass_2960;)Lclass_1921;
 *       </pre></li>
 *   <li>原版调用路径是 {@code ItemFrameRenderer.submit → MapRenderer.render}，
 *       而我们在 {@code submit} 上已经守住了（跳过渲染）⇒ 原版路径没问题；</li>
 *   <li><b>但 {@code moreculling} 在 {@code ItemFrameEntityRenderer.render} 里直接调
 *       {@code MapRenderer.draw}</b>（见崩溃栈倒数第二行
 *       {@code handler$llf000$moreculling$optimizedRender}）—— <b>绕过了我们守的那条路</b>；</li>
 *   <li>于是 {@code RenderLayers.text(null)} ⇒ {@code gpu_booster} 拿 null 做 hash ⇒ NPE ⇒ 崩游戏。</li>
 * </ol>
 *
 * <h2>修法：在 draw 的 HEAD 检查纹理 id</h2>
 *
 * <p>纹理 id 为 null 时<b>本来就没有内容可画</b>（说明抽取被跳过了），直接返回是正确语义，
 * 不是"吞异常"。这条守卫：</p>
 * <ul>
 *   <li>覆盖 <b>任何</b>调用方 —— moreculling、其它模组、原版未来新增路径；</li>
 *   <li>不改变正常情况：只要纹理 id 非空就原样放行，渲染结果与原版一致；</li>
 *   <li>与开关无关（即使展示框优化关掉，这条守卫也永远不会触发，因为那时抽取一定会填好纹理）。</li>
 * </ul>
 *
 * <h2>可复现证据（经验库 mix-06：第三方结论必须落盘）</h2>
 *
 * <pre>
 * 崩溃报告路径（相对实例根目录）：
 *   crash-reports/crash-2026-10-20_10.50.43-client.txt
 *   crash-reports/crash-2026-10-20_10.51.26-client.txt
 *
 * 涉及第三方 jar（SHA256 前缀用于核对版本）：
 *   MoreCulling  [1.21.11][Optimization] 更多剔除MoreCulling.jar
 *                340975 字节 / SHA256 45E5E32CD33D3866
 *   GPU Tape     [1.21.11][Optimization] GPU加速器GPUTape.jar
 *                406068 字节 / SHA256 1890C00588E6D315
 *
 * 关键栈帧（自下而上，即调用方向）：
 *   ItemFrameEntityRenderer.handler$llf000$moreculling$optimizedRender   ← MoreCulling 注入
 *   MapRenderer.draw(MapRenderer.java:37)                               ← 原版
 *   RenderLayers.handler$iog000$gpu_booster$cachedText                  ← GPU Tape 注入
 *   RenderTypesCache.make → ExtensionsAPI.hashOf(null)                  ← NPE 抛出点
 *
 * 结论一句话：
 *   MoreCulling 在 render() 里直接调 MapRenderer.draw，绕过了本模组在 submit 上的跳过守卫
 *   ⇒ 它拿到的 MapRenderState.texture 是 null（我们跳过了 extractRenderState）
 *   ⇒ GPU Tape 对 null 做 hash ⇒ NPE ⇒ 崩游戏。
 * </pre>
 */
@Mixin(MapRenderer.class)
public abstract class MapRendererGuardMixin
{
    /**
     * {@code MapRenderer.render(MapRenderState, PoseStack, SubmitNodeCollector, boolean, int)}
     * 的 HEAD 守卫：纹理 id 为空就直接返回。
     *
     * <h2>⚠ 2026-10-20 启动崩溃修复：这里以前错写成了 {@code draw}</h2>
     *
     * <p>上一版我按崩溃报告里的栈帧 {@code MapRenderer.draw(MapRenderer.java:37)} 写了
     * {@code method = "draw(...)"}，导致<b>游戏一启动就崩</b>：</p>
     *
     * <pre>
     * MixinApplyError: Mixin [xtweak-common.mixins.json:opt.MapRendererGuardMixin] FAILED during APPLY
     * InvalidInjectionException: @Inject annotation on xtweak$skipDrawWhenTextureMissing
     *   could not find any targets matching 'draw(...)' in net/minecraft/client/render/MapRenderer.
     * </pre>
     *
     * <p><b>根因</b>：{@code MapRenderer} 在 1.21.11 里<b>没有 {@code draw} 方法</b>。
     * 崩溃报告里的 {@code MapRenderer.draw} 是<b>崩溃报告的显示名</b>
     * （NotEnoughCrashes / 映射视图把 {@code method_1773} 渲染成了 {@code draw}），
     * 不是源码里的方法名。源码里它叫 {@code render}（intermediary {@code method_1773}）。</p>
     *
     * <p><b>教训（经验库 mix-05 / dbg-04）</b>：mixin 的 {@code method =} 必须用
     * <b>源码侧（官方/Mojang 映射）方法名</b>，且要先用 mappings 核对方法确实存在；
     * 不能从崩溃报告的栈帧里抄名字。</p>
     */
    @Inject(
            method = "render(Lnet/minecraft/client/renderer/state/MapRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ZI)V",
            at = @At("HEAD"),
            cancellable = true)
    private void xtweak$skipRenderWhenTextureMissing(MapRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, boolean bl, int light, CallbackInfo ci)
    {
        if (state == null)
        {
            ci.cancel();

            return;
        }

        // 纹理 id 为空 ⇒ 抽取阶段被跳过了（本模组的展示框优化），此时无可绘制内容。
        // 关键：这条要无条件生效，不只在「优化开着」时 —— 因为一旦状态为空，
        // 交给下游（RenderLayers / gpu_booster 等）就会 NPE。
        if (ItemFrameOptimization.stateTextureMissing(state))
        {
            ci.cancel();
        }
    }
}
