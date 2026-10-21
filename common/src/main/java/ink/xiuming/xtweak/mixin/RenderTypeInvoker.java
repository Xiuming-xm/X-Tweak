package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * {@code RenderType.create(String, RenderSetup)} 的调用器 —— <b>只给「高亮测试」用</b>。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>1.21.11 的 {@code RenderType} 是 {@code final}、构造私有，唯一入口是</p>
 * <pre>
 * // javap -p net.minecraft.client.renderer.rendertype.RenderType
 * static ijs a(java.lang.String, ijr);        // ← 包私有：create(String, RenderSetup)
 * </pre>
 * <p>它是<b>包私有</b>（javap 输出里没有 {@code public}），本模组在自己的包里调不到。
 * 而「高亮测试」必须自建两个 {@code RenderType}：</p>
 *
 * <ul>
 *   <li>原版的 {@code RenderTypes.lines()} / {@code debugFilledBox()} 都是
 *       <b>参与深度测试</b>的常量，改不了；</li>
 *   <li>「穿透渲染」要的是 {@code DepthTestFunction.NO_DEPTH_TEST}，
 *       只能拿一条现成的无深度 {@code RenderPipeline} 重新包一个 {@code RenderType}。</li>
 * </ul>
 *
 * <h2>为什么用 {@code @Invoker} 而不是自己写反射</h2>
 *
 * <p>{@code @Invoker} 由 Mixin 在<b>加载期</b>把方法体改写成对目标方法的直接调用，
 * 运行期没有反射查找、没有访问检查开销；目标方法改名或签名变化时会在类加载阶段
 * 直接报错（而不是等到某次渲染才静默失败）。工程里既有的 {@code DropLayerAccessor}
 * 走的是同一套机制（{@code @Accessor} 版本）。</p>
 *
 * <p>注意：接口里的静态方法体是<b>占位</b>，Mixin 会整段替换掉，永远执行不到。</p>
 */
@Mixin(RenderType.class)
public interface RenderTypeInvoker
{
    @Invoker("create")
    static RenderType xtweak$create(String name, RenderSetup setup)
    {
        throw new AssertionError("X-Tweak: RenderTypeInvoker 没有被 mixin 处理");
    }
}
