package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.server.packs.repository.PackCompatibility;

/**
 * 禁用资源包兼容性检查。
 *
 * <h2>原版到底在哪儿因为 pack_format 不匹配而拦人</h2>
 *
 * <p>1.21.11 的判断只有<b>一处源头</b>：枚举
 * {@code net.minecraft.server.packs.repository.PackCompatibility}。
 * 打包时 {@code Pack.Metadata} 会用
 * {@code PackCompatibility.forVersion(InclusiveRange<PackFormat>, PackFormat)} 算出四档之一
 * （{@code TOO_OLD} / {@code TOO_NEW} / {@code UNKNOWN} / {@code COMPATIBLE}），
 * 而「是不是不兼容」最终全部收敛到 {@code isCompatible()} 这一个方法：
 * 字节码就是 <b>{@code return this == COMPATIBLE;}</b>（其它三档都返回 false）。
 * 因此把它的返回值钉成 {@code true}，原版的「不兼容」状态在客户端就整体消失了。</p>
 *
 * <h2>注入点（全部用 1.21.11 官方映射 jar 的 {@code javap -p -c} 核对过）</h2>
 *
 * <pre>
 * javap -p -c -cp &lt;minecraft-merged-3e23b60c67-1.21.11-loom.mappings...jar&gt; \
 *     net.minecraft.server.packs.repository.PackCompatibility
 *
 * public final class net.minecraft.server.packs.repository.PackCompatibility
 *         extends java.lang.Enum&lt;PackCompatibility&gt; {        // ← 类是 final，但是枚举，Mixin 仍可注入
 *   public static final PackCompatibility TOO_OLD;
 *   public static final PackCompatibility TOO_NEW;
 *   public static final PackCompatibility UNKNOWN;              // 1.21.11 新增的第 4 档
 *   public static final PackCompatibility COMPATIBLE;
 *
 *   public boolean isCompatible();                              // ← 目标方法，描述符 ()Z
 *     Code:
 *        0: aload_0
 *        1: getstatic     // Field COMPATIBLE:Lnet/minecraft/server/packs/repository/PackCompatibility;
 *        4: if_acmpne     11
 *        7: iconst_1
 *        8: goto          12
 *       11: iconst_0
 *       12: ireturn
 * }
 * </pre>
 *
 * <table border="1">
 *   <caption>注入点</caption>
 *   <tr><th>项目</th><th>值</th></tr>
 *   <tr><td>目标类（官方映射）</td>
 *       <td>{@code net.minecraft.server.packs.repository.PackCompatibility}</td></tr>
 *   <tr><td>目标类（intermediary）</td>
 *       <td>{@code net.minecraft.class_3281}（查 ：
 *       {@code c bai net/minecraft/class_3281 net/minecraft/server/packs/repository/PackCompatibility}）</td></tr>
 *   <tr><td>目标方法</td><td>{@code public boolean isCompatible()}，描述符 {@code ()Z}，非 static、非 private</td></tr>
 *   <tr><td>目标方法（intermediary）</td><td>{@code method_14437}</td></tr>
 *   <tr><td>注入类型</td><td>{@code @Inject(at = @At("HEAD"), cancellable = true)} + {@code setReturnValue(true)}</td></tr>
 *   <tr><td>remap</td><td>需要。{@code method = "isCompatible"} 由 Loom 的 Mixin AP 在编译期重映射成
 *       {@code method_14437}；{@code @Mixin(PackCompatibility.class)} 的类引用同样重映射成
 *       {@code net.minecraft.class_3281}</td></tr>
 * </table>
 *
 * <h2>为什么用 {@code @Inject} 而不是 {@code @ModifyReturnValue}</h2>
 *
 * <p>在 {@code isCompatible} 的返回值上无条件改写是最直接的做法：</p>
 *
 * <pre>
 *    8: &#64;Mixin(PackCompatibility.class)
 *    9: public class MixinResourcePackCompatibility {
 *   10:     &#64;ModifyReturnValue(method = "isCompatible", at = &#64;At("RETURN"))
 *   11:     private boolean alwaysCompatible(boolean ori) {
 *   12:         return true;
 *   13:     }
 *   14: }
 * </pre>
 *
 * <p>1.18.2 时代的方法所在类叫
 * {@code net.minecraft.resource.ResourcePackCompatibility}（现已迁到
 * {@code net.minecraft.server.packs.repository.PackCompatibility}），
 * 方法与描述符 {@code isCompatible()Z} 相同。</p>
 *
 * <p><b>前提更正（2026-10-20）</b>：MixinExtras 在本工程<b>可用</b>
 * （{@code compileOnly mixinextras-fabric:0.5.5}，运行期由 Fabric Loader 内置，
 * 工程里已有 9 个 mixin 在用）。这里仍然用纯 Mixin 的
 * {@code @Inject(HEAD, cancellable)} 是<b>权衡后的选择</b>，不是依赖限制：
 * 原版 {@code isCompatible()} 方法体没有副作用（只有一次引用比较），
 * 在 HEAD 直接 {@code return true} 比 {@code @ModifyReturnValue} 更轻，
 * 也不必等方法体跑完。若将来该方法体长出副作用，再换成
 * {@code @ModifyReturnValue} 才是对的。</p>
 *
 * <h2>作用范围：只动界面/资源包选择，不碰服务端行为</h2>
 *
 * <p>用 {@code javap -p -c} 扫过整个 1.21.11 合并 jar，除了枚举自身，只有 5 个类引用
 * {@code PackCompatibility}，而真正调用 {@code isCompatible()} 的只有 3 处，全部是客户端展示逻辑：</p>
 *
 * <pre>
 * 1) net.minecraft.client.gui.screens.packs.TransferableSelectionList$PackEntry
 *      renderContent(GuiGraphics,int,int,boolean,float)
 *          :13  invokevirtual PackCompatibility.isCompatible:()Z
 *          → 是否把这一行资源包画成「不兼容」的红色底；本 mixin 生效后不再变红
 *      （选择按钮 active 判定）:308 invokevirtual PackCompatibility.isCompatible:()Z
 *          → 不兼容的包默认点不动（要先去点「确认」）；本 mixin 生效后可直接启用
 *      （点击时的二次确认）:337/:36 invokevirtual ... getConfirmation:()Lnet/minecraft/network/chat/Component;
 *          → 原本会弹「你知道自己在干什么吗」的 ConfirmScreen；因为 isCompatible() 为 true，
 *            这个分支根本进不去，所以本 mixin 不需要额外拦截 getConfirmation()
 *
 * 2) net.minecraft.client.Options
 *      updateResourcePacks(PackRepository)        :84  invokevirtual PackCompatibility.isCompatible:()Z
 *      loadSelectedResourcePacks(PackRepository)  :103/:150 invokevirtual PackCompatibility.isCompatible:()Z
 *          → 只用来往 Options.incompatibleResourcePacks 这个 List&lt;String&gt; 里塞名字（都是客户端选项文件里的记录）
 *
 * 3) net.minecraft.server.packs.repository.PackRepository.method_59808(displayPackList)
 *          :8 invokevirtual PackCompatibility.isCompatible:()Z
 *          → 只用于拼日志/错误串时的 "(incompatible)" 后缀，纯字符串格式化
 * </pre>
 *
 * <p>真正决定「这个包会不会被加载、会不会发给服务端」的两条路径都<b>没有</b>查兼容性
 * （同样是 javap 核对的结果）：</p>
 *
 * <pre>
 * PackRepository.setSelected(Collection) → rebuildSelected(Collection)   // 无 isCompatible 调用
 * PackRepository.openAllSelected()                                      // 无 isCompatible 调用
 * </pre>
 *
 * <p>换句话说：原版本来也不「禁止」启用不兼容的资源包，它只是先弹一个确认框、并把这一行标红。
 * 本 mixin 去掉的正是这两件事，<b>不会</b>让任何本来加载失败的包加载成功，
 * 也不发送任何额外的网络包、不改服务端任何逻辑。</p>
 *
 * <p>另外本 mixin 注册在 {@code fabric/src/main/resources/xtweak-common.mixins.json} 的
 * {@code client} 数组里，因此在专用服务端上这个类根本不会被加载/转换，双重保证「纯客户端」。</p>
 */
@Mixin(PackCompatibility.class)
public abstract class PackCompatSkipMixin
{
    /**
     * 把「是否兼容」钉成 true。
     *
     * <p>1.21.11 的 {@code isCompatible()} 描述符是 {@code ()Z}，只有一个同名重载，
     * 所以 {@code method = "isCompatible"} 不会歧义。开启配置时直接
     * {@code setReturnValue(true)} 并把原方法体整个短路掉。</p>
     */
    @Inject(method = "isCompatible", at = @At("HEAD"), cancellable = true)
    private void xtweak$skipPackCompatCheck(CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.NO_PACK_COMPAT_CHECK.getBooleanValue())
        {
            cir.setReturnValue(true);
        }
    }
}
