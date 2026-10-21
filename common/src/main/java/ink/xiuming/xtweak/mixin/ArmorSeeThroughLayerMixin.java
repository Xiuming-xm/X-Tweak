package ink.xiuming.xtweak.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ArmorSeeThrough;

/**
 * 盔甲透明度（需求 #22）—— 注入层。
 *
 * <p>逻辑、对照与代价都在 {@link ArmorSeeThrough} 的类注释里；这里只记
 * <b>目标身份、注入点、候选数</b>与「为什么不用 MixinExtras」。</p>
 *
 * <h2>目标类身份（javap -p / -c，1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer {   // ← class，不是 interface
 *   private final EquipmentAssetManager equipmentAssets;
 *   private final Function&lt;LayerTextureKey, Identifier&gt; layerTextureLookup;
 *   private final Function&lt;TrimSpriteKey, TextureAtlasSprite&gt; trimSpriteLookup;
 *
 *   public &lt;S&gt; void renderLayers(EquipmentClientInfo$LayerType, ResourceKey, Model, S,
 *                                ItemStack, PoseStack, SubmitNodeCollector, int, int);            // 9 参，只做转发
 *   public &lt;S&gt; void renderLayers(EquipmentClientInfo$LayerType, ResourceKey, Model, S,
 *                                ItemStack, PoseStack, SubmitNodeCollector, int, Identifier, int, int);  // ← 目标，11 参
 * }
 * </pre>
 *
 * <p>9 参重载只是把 {@code null} / {@code 1} 补上再调 11 参的（javap 偏移 0-21），
 * 所以<b>只注入 11 参那一个</b>，所有调用方（{@code HumanoidArmorLayer.renderArmorPiece}
 * 走 9 参、{@code ElytraLayer} / 马铠走 11 参）都会经过它。</p>
 *
 * <p>泛型 {@code S} 在字节码里擦除成 {@code Ljava/lang/Object;}，
 * 所以 {@code method =} 描述符写 {@code Ljava/lang/Object;}，
 * 处理方法的形参也写 {@code Object}（不做 {@code <S>} 泛型方法，
 * 免得和 Mixin 的签名校验纠缠）。</p>
 *
 * <h2>为什么这里仍然用 {@code @Inject} / {@code @Redirect}，不改 MixinExtras 写法</h2>
 *
 * <p><b>前提更正（2026-10-20）</b>：本工程 common 子项目<b>有</b> MixinExtras
 * （{@code common/build.gradle} 的 {@code compileOnly "io.github.llamalad7:mixinextras-fabric:0.5.5"}，
 * 运行期由 Fabric Loader 内置），工程里已经有 9 个 mixin 文件在用
 * {@code @WrapMethod} / {@code @WrapOperation} / {@code @ModifyReturnValue}。</p>
 *
 * <p>但<b>结论不变，仍然保留现在的写法</b>：改造方向是
 * {@code @WrapOperation + @Local}（把「当前 render state」从静态字段改成局部量），
 * 而在 1.21.11 的 {@code EquipmentLayerRenderer.renderLayers} 局部变量表里，
 * 变量名是混淆后的 {@code arg} / {@code lv}（javap -p -l 实测），
 * 所以 {@code @Local(name = "stack")} <b>写不出来</b>，只能按 {@code type} 或 {@code index}；
 * 按 index 等于把「槽位号」硬编码，原版调整局部量顺序就错，<b>比静态字段更脆</b>。
 * 而 {@code renderLayers} 不重入、渲染都在渲染线程上发生，静态字段没有真实竞态。
 * 真出现多线程离屏渲染（例如某小地图模组）时再用 {@code @Local(type = ItemStack.class)}，
 * 不要为了「方案更漂亮」换掉一个已经验证可用的实现。</p>

 * <p>现状：{@code @Redirect} 的<b>处理方法无法声明额外局部量形参</b>（那是 {@code @Local} 的能力），
 * 所以「当前在渲染哪个 render state」只能靠 {@code @Inject} 在 HEAD 先存进
 * {@link ArmorSeeThrough#currentAlpha}，再由各 {@code @Redirect} 读。</p>
 *
 * <h2>注入点表（在 11 参 {@code renderLayers} 方法体内逐条数过）</h2>
 *
 * <table border="1">
 *   <caption>javap -c 偏移 ↔ 本文件</caption>
 *   <tr><th>#</th><th>javap 偏移</th><th>目标</th><th>方法体内出现次数</th><th>本文件写法</th></tr>
 *   <tr><td>1</td><td>{@code HEAD}</td><td>{@code renderLayers} 本身</td><td>—</td>
 *       <td>{@code @Inject(at = @At("HEAD"))} → 存 alpha</td></tr>
 *   <tr><td>2</td><td>{@code 153}</td>
 *       <td>{@code RenderTypes.armorCutoutNoCull(Identifier)}</td><td><b>1</b></td>
 *       <td>{@code @Redirect}，{@code ordinal = 0}</td></tr>
 *   <tr><td>3</td><td>{@code 167}</td>
 *       <td>{@code OrderedSubmitNodeCollector.submitModel(...)} —— 盔甲本体</td><td rowspan="3"><b>3</b></td>
 *       <td>{@code @Redirect}，{@code ordinal = 0}</td></tr>
 *   <tr><td>4</td><td>{@code 208}</td>
 *       <td>同上 —— 附魔光效那一层</td>
 *       <td>{@code @Redirect}，{@code ordinal = 1}</td></tr>
 *   <tr><td>5</td><td>{@code 313}</td>
 *       <td>同上 —— 盔甲纹饰（trim）那一层</td>
 *       <td>{@code @Redirect}，{@code ordinal = 2}</td></tr>
 * </table>
 *
 * <p>{@code RenderTypes.armorCutoutNoCull} 与 {@code submitModel} 这两个靶子在方法体内
 * 分别出现 1 次与 3 次，所以 {@code submitModel} 三条<b>必须写 ordinal</b>
 * （本工程 {@code defaultRequire: 1} 下多候选是踩过的坑，见 {@code DropPhysicsRotationMixin}
 * 的注释）。ordinal 的计数口径是「匹配该 {@code target} 的指令在方法体内的出现次序」，
 * 与 javap 偏移一一对应。1.21.11 的 {@code @WrapWithCondition} 用的是<b>同一套 ordinal</b>
 * （0/1/2），等于第二次独立校验。</p>
 *
 * <h2>「隐藏」在这张表里的位置</h2>
 *
 * <p>alpha &lt; 0.1（{@code ALPHA_CUTOUT} 阈值，对应滑块 0~9%）时，
 * 注入点 3 / 4 / 5 都<b>直接 return，不转发 {@code submitModel}</b>，
 * 并且注入点 2 <b>不再换成半透明 RenderType</b>（{@link ArmorSeeThrough#needsTranslucentRenderType()}
 * 此时为 false）。这就是「隐藏」：与
 * {@code if (percentage <= 0.1) return;} 同一处理，也是1.21.11
 * {@code hideBase/hideGlint/hideTrim} 那种「取消原版绘制」在本文件里的等价实现。
 * 与透明度<b>共用同一个滑块</b>（0 = 隐藏），不额外增加配置项。
 * 扩展成逐部位之后这一点不变：每个部位<b>自己那两档</b>（部位值 / 总档）里的 0 就是
 * 「那一个部位隐藏」，其余部位不受影响。</p>
 *
 * <h2>逐部位 × 自己 / 他人（需求 #4 的扩展）</h2>
 *
 * <p>本文件<b>没有</b>为「逐部位」增加任何注入点：部位在注入点 1（HEAD）里解析一次，
 * 算出的 alpha 存进 {@link ArmorSeeThrough#currentAlpha()}，
 * 下面三个 {@code submitModel} 的 {@code @Redirect} 读的都是<b>同一个</b>值
 * —— 也就是「这一层属于哪个部位，就用那个部位的透明度」。
 * 换 RenderType 那条 {@code @Redirect} 同样读它，所以「甲本体透明」与「纹饰 / 光效
 * 一起透明」天然一致，不会出现「本体半透明、纹饰仍然不透明」的裂开。</p>
 *
 * <p>部位信息不在本方法的参数里（javap 核实：11 个参数里没有 {@code EquipmentSlot}；
 * {@code EquipmentClientInfo$LayerType} 分不出头盔 / 胸甲 / 靴子），
 * 而是从第 5 个参数 {@code ItemStack} 的 {@code DataComponents.EQUIPPABLE} 取，
 * 鞘翅先用 {@code DataComponents.GLIDER} 分出来。完整 javap 证据在
 * {@link ArmorSeeThrough} 的类注释。因此本文件<b>只需要 {@code ItemStack} 形参</b>
 * （本来就有），不需要 MixinExtras 的 {@code @Local}，也不需要再挂第二个类。</p>
 *
 * <h2>为什么本体那一条要挂在 {@code armorCutoutNoCull} 上</h2>
 *
 * <p>要把 cutout 管线换成半透明管线，必须拿到<b>贴图 Identifier</b>
 * （{@code RenderTypes.armorTranslucent(texture)} 需要一个 id）。
 * 而 {@code submitModel} 那一条指令手上的只是已经造好的 {@code RenderType} 对象，
 * {@code RenderType} 不暴露贴图；{@code armorCutoutNoCull} 那一条手上正好是
 * {@code aload 19}（原版算出来的贴图，皮肤甲是玩家皮肤、普通甲是装备贴图），
 * 所以换 RenderType 的动作放在那里。颜色则在 {@code submitModel} 的 {@code color} 形参上改。</p>
 *
 * <h2>纹饰（trim）那一层为什么连 RenderType 一起换</h2>
 *
 * <p>原版 trim 的 RenderType 来自 {@code Sheets.armorTrimsSheet(boolean)}
 * （{@code ARMOR_TRIMS_SHEET_TYPE} / {@code ARMOR_TRIMS_DECAL_SHEET_TYPE}，
 * 两者都贴 {@code Sheets.ARMOR_TRIMS_SHEET} 这张图集），它的管线同样是 cutout（无混合），
 * 不换的话纹饰会保持不透明地浮在半透明的甲上。
 * 1.21.11 的 {@code RenderTypes} 里<b>没有 decal 版的半透明变体</b>
 * （只有 {@code armorCutoutNoCull} / {@code createArmorDecalCutoutNoCull} /
 * {@code armorTranslucent} / {@code armorEntityGlint} 四个），
 * 所以这里统一换成 {@code RenderTypes.armorTranslucent(Sheets.ARMOR_TRIMS_SHEET)}，
 * <b>代价是丢掉 decal 的 {@code EQUAL_DEPTH_TEST}</b> —— 要保留 decal 效果就得换
 * {@code createArmorDecalCutoutNoCull}，但那个没有半透明变体，
 * 所以这里只能直接换 {@code RenderTypes.armorTranslucent(Sheets.ARMOR_TRIMS_SHEET)}。</p>
 *
 * <h2>附魔光效那一层</h2>
 *
 * <p>{@code armorEntityGlint} 管线本身已经是 {@code GLINT_TRANSPARENCY}（带混合），
 * <b>不需要换 RenderType</b>；只是把顶点色 alpha 一起压低，让光效跟着甲一起淡。
 * 另外 alpha &lt; 0.1 时（{@code ALPHA_CUTOUT} 的死区）这里<b>直接跳过这次提交</b>，
 * 否则会看到一件看不见的甲上浮着一层光效。这是「甲本体都看不见了，光效也不该留下」的
 * 同一处理：光效层只在甲本体仍然可见（alpha &gt; 0）时才画。</p>
 *
 * <h2>关闭 / 100% / 隐藏时与原版一致</h2>
 *
 * <p>总开关关闭、或「本次部位值 + 对应总档」都是 100% 时，
 * {@link ArmorSeeThrough#currentAlpha()} 恒为 1.0：
 * {@code armorCutoutNoCull} 那条 {@code @Redirect} 原样调回
 * {@code RenderTypes.armorCutoutNoCull(texture)}，三条 {@code submitModel} 的
 * {@code @Redirect} 也都用<b>原参数</b>调回原方法（{@code applyAlpha} 在 1.0 时原样返回入参）。
 * 也就是说这条路径上 RenderType 对象与顶点色都和原版逐位相同，不存在「留了一点 alpha」的可能。</p>
 *
 * <p>「隐藏」（0~9%，{@link ArmorSeeThrough#isFullyHidden()}）时走的是另一条干净路径：
 * RenderType 保持原版 {@code armorCutoutNoCull}，三段 {@code submitModel} 一次都不调用 ——
 * 结果是<b>一个顶点都不提交</b>，比让管线丢弃片元更省，也不会留下 translucent 批次的痕迹。</p>
 *
 * <h2>关于「半透明后不受受伤红闪」这条代价（更正）</h2>
 *
 * <p>本文件早先的注释把 {@code NO_OVERLAY} 写成半透明管线的代价，这是<b>错的</b>。
 * {@code javap -c -p net.minecraft.client.renderer.RenderPipelines} 显示
 * {@code pipeline/armor_cutout_no_cull} 与 {@code pipeline/armor_translucent}
 * <b>都带</b> {@code NO_OVERLAY}（原版盔甲本来就不吃 hurt overlay），
 * 两者唯一差别是半透明那条多了 {@code withBlend(BlendFunction.TRANSLUCENT)}。
 * 因此换 RenderType 不影响受伤染色，真正的差异只有「cutout 批次 → translucent 批次」。</p>
 *
 * <h2>硬约束遵守情况</h2>
 *
 * <ul>
 *   
 *   <li>目标是 {@code class}（javap 第一行 {@code public class EquipmentLayerRenderer}），
 *       mixin 写成 {@code abstract class}。</li>
 *   <li>{@code @At} 的 {@code target} 只出现在 {@code @Redirect} 上，且是
 *       <b>Mojang 官方映射名</b>。产物核对：{@code :fabric:build} 出来的
 *       {@code xtweak-fabric.jar} 里，本 mixin 的 {@code method} 与两个 {@code target}
 *       都已经变成 intermediary ——
 *       {@code method_64078(...)}、{@code Lnet/minecraft/class_12249;method_75966(...)}、
 *       {@code Lnet/minecraft/class_11785;method_73490(...)}，
 *       全文件<b>没有</b> {@code LLnet/minecraft} 那种双 {@code L}。</li>
 *   <li><b>核对必须看最终产物，别拿 common 的产物下结论</b>：
 *       {@code common/build/classes/...} 与
 *       {@code common/build/libs/common-transformProductionFabric.jar} 里这些描述符
 *       <b>仍然是 Mojang 名</b> —— named → intermediary 的重映射发生在
 *       {@code :fabric:remapJar}（tiny-remapper 的 mixin 扩展），
 *       而 {@code :common:transformProductionFabric} 走的是 Architectury Transformer，
 *       不负责这一步。第一次核对时正是看错了这两处，才误以为「没重映射、启动必崩」。</li>
 *   <li>描述符一律写成注解里的<b>字面量拼接</b>（与 {@code GuiButtonStuckFixMixin} /
 *       {@code DropQuadFlattenMixin} 等工程内既有写法一致），不抽成
 *       {@code private static final String} 常量。这一次确实先用常量写过、产物也没被重映射，
 *       但同一时间还叠着一次「{@code common-transformProductionFabric.jar} 只剩 166 字节」
 *       的构建事故（本工程已知的锁文件问题），两件事无法完全分离。
 *       既然多打三遍字的代价远小于「整个功能静默失效」，这里就按字面量写。</li>
 *   <li>没有用任何 {@code @ModifyArg} 的 {@code index} 歧义（本文件不用 {@code @ModifyArg}，
 *       全是 {@code @Redirect} + 一个 {@code @Inject}）。</li>
 * </ul>
 */
@Mixin(EquipmentLayerRenderer.class)
public abstract class ArmorSeeThroughLayerMixin
{
    /**
     * 注入点 1 —— {@code HEAD}：把这一次 {@code renderLayers} 要用的 alpha 算出来存好。
     *
     * <p>{@code object} 是调用方传进来的 render state（{@code HumanoidArmorLayer} 传的是
     * 当前的 {@code HumanoidRenderState}，玩家就是 {@code AvatarRenderState}）。
     * 形参按 <b>擦除后的描述符</b>写（{@code Model} / {@code Object}），
     * 而不是 {@code Model<? super S>} / {@code S}。</p>
     *
     * <p><b>部位在这里一起解析</b>（需求要求「HEAD 里同时解析部位」），但部位<b>不是</b>从
     * 本方法的参数里来的 —— javap 已核实 1.21.11 的 {@code renderLayers}
     * <b>没有 {@code EquipmentSlot} 参数</b>（11 个参数只有
     * {@code EquipmentClientInfo$LayerType} 与 {@code ItemStack} 与装备有关，
     * 而 {@code LayerType} 里头盔 / 胸甲 / 靴子共用 {@code HUMANOID}），
     * 所以部位只能从 {@code stack} 的 {@code DataComponents.EQUIPPABLE} 取，
     * 鞘翅先用 {@code DataComponents.GLIDER} 从 {@code CHEST} 里分出来。
     * 完整 javap 证据链写在 {@link ArmorSeeThrough} 的类注释里。</p>
     *
     * <p>方法描述符写全（11 个参数），把 9 参那个重载排除掉：
     * 9 参版本少一个 {@code Identifier} 与一个 {@code int}，描述符不同，不会被选中。</p>
     *
     * <p><b>没有</b> RETURN 侧的「复位」注入：这个方法体内有<b>两个</b> {@code return}
     * （偏移 24 的「没有层就早退」和偏移 318 的结尾），只挂其中一个会造成状态错位，
     * 两个都挂又白白多两个会「找不到就启动崩」的注入点。
     * 而 HEAD 每次都会<b>绝对覆盖</b>这个字段（连「是不是本地玩家」也一起覆盖），
     * 读它的三条 {@code @Redirect} 又都只在这个方法体内部执行，
     * 所以不注入 RETURN 也不会漏出状态。</p>
     */
    @Inject(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At("HEAD"))
    private void xtweak$beginArmorSeeThrough(EquipmentClientInfo.LayerType layerType,
            ResourceKey<EquipmentAsset> assetKey, Model<?> model, Object object, ItemStack stack,
            PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier texture,
            int order, int outlineColor, CallbackInfo ci)
    {
        ArmorSeeThrough.begin(object instanceof EntityRenderState state ? state : null, stack,
                layerType);
    }

    /**
     * 注入点 2 —— 偏移 153：盔甲本体的 RenderType。
     *
     * <p>{@code RenderTypes.armorCutoutNoCull} 是 {@code static}，所以处理方法是
     * {@code static} 且<b>第一个形参就是唯一实参</b>（静态调用没有接收者）。</p>
     *
     * <p>{@code 100%} 时原样返回 {@code RenderTypes.armorCutoutNoCull(texture)} ——
     * 与不装本模组时同一个（{@code Util.memoize} 过的）RenderType 实例。</p>
     */
    @Redirect(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;"
                            + "armorCutoutNoCull(Lnet/minecraft/resources/Identifier;)"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private static RenderType xtweak$translucentArmorType(Identifier texture)
    {
        if (ArmorSeeThrough.needsTranslucentRenderType())
        {
            return RenderTypes.armorTranslucent(texture);
        }

        return RenderTypes.armorCutoutNoCull(texture);
    }

    /**
     * 注入点 3 —— 偏移 167：盔甲本体那一次 {@code submitModel}（ordinal 0）。
     *
     * <p>只改 {@code color}（第 7 个实参，不含接收者时 {@code index = 6}）的 alpha，
     * 其余实参原样转发。</p>
     *
     * <p>「隐藏」（alpha &lt; 0.1，也就是滑块 0~9%）时<b>直接不提交</b>：
     * 不产出顶点、不占 translucent 批次。这也是「隐藏」在本功能里的接法 ——
     * 透明度与隐藏共用同一个滑块（0 = 隐藏），不额外增加配置项。
     * 逐部位扩展后「滑块」是<b>该部位自己</b>的那一档：把「自己的靴子」拉到 0
     * 只会让靴子消失，其余部位照旧。</p>
     */
    @Redirect(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;"
                            + "Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
                            + "I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private static void xtweak$submitArmor(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        if (ArmorSeeThrough.isFullyHidden())
        {
            return;
        }

        xtweak$forwardSubmitModel(collector, model, object, poseStack, renderType, light, overlay,
                ArmorSeeThrough.applyAlpha(color), sprite, outlineColor, crumbling);
    }

    /**
     * 注入点 4 —— 偏移 208：附魔光效那一次 {@code submitModel}（ordinal 1）。
     *
     * <p>光效跟着甲一起淡；当 alpha 已经低到连甲本体都会被 {@code ALPHA_CUTOUT} 丢掉时，
     * <b>直接不提交</b>，免得出现「看不见的甲 + 一层光效」。</p>
     */
    @Redirect(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 1,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;"
                            + "Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
                            + "I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private static void xtweak$submitGlint(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        if (ArmorSeeThrough.isFullyHidden())
        {
            return;
        }

        xtweak$forwardSubmitModel(collector, model, object, poseStack, renderType, light, overlay,
                ArmorSeeThrough.applyAlpha(color), sprite, outlineColor, crumbling);
    }

    /**
     * 注入点 5 —— 偏移 313：盔甲纹饰（trim）那一次 {@code submitModel}（ordinal 2）。
     *
     * <p>既有 RenderType 也改颜色：原版这里颜色是常量 {@code iconst_m1}（{@code -1}），
     * 用 {@code @ModifyArg(index = 6)} 去改一条常量指令属于 Mixin 的边角行为，
     * 所以这里改用 {@code @Redirect}（能拿到全部实参，也能顺手换 RenderType）。</p>
     *
     * <p>RenderType 统一换成 {@code RenderTypes.armorTranslucent(Sheets.ARMOR_TRIMS_SHEET)}：
     * 原版那个是 {@code Sheets.armorTrimsSheet(decal)} 造的，贴的也是同一张
     * {@code Sheets.ARMOR_TRIMS_SHEET} 图集，所以纹饰贴图不会错位，
     * 只是丢掉 decal 的 {@code EQUAL_DEPTH_TEST}（半透明管线必需付的代价）。</p>
     */
    @Redirect(
            method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
                    + "Lnet/minecraft/resources/ResourceKey;"
                    + "Lnet/minecraft/client/model/Model;"
                    + "Ljava/lang/Object;"
                    + "Lnet/minecraft/world/item/ItemStack;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 2,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel("
                            + "Lnet/minecraft/client/model/Model;"
                            + "Ljava/lang/Object;"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
                            + "III"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
                            + "I"
                            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private static void xtweak$submitTrim(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        if (ArmorSeeThrough.isFullyHidden())
        {
            return;
        }

        if (ArmorSeeThrough.isTranslucent())
        {
            renderType = RenderTypes.armorTranslucent(Sheets.ARMOR_TRIMS_SHEET);
            color = ArmorSeeThrough.applyAlpha(color);
        }

        xtweak$forwardSubmitModel(collector, model, object, poseStack, renderType, light, overlay,
                color, sprite, outlineColor, crumbling);
    }

    /**
     * 转发 {@code submitModel}。
     *
     * <p>目标方法在字节码里是 {@code (Model, Object, PoseStack, RenderType, int, int, int,
     * TextureAtlasSprite, int, CrumblingOverlay)V}，签名里的
     * {@code <S>} / {@code Model<? super S>} / {@code S} 已被擦除；
     * 本方法的形参也按擦除后的裸类型写，两边描述符一致。</p>
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void xtweak$forwardSubmitModel(OrderedSubmitNodeCollector collector, Model<?> model,
            Object object, PoseStack poseStack, RenderType renderType, int light, int overlay,
            int color, TextureAtlasSprite sprite, int outlineColor,
            ModelFeatureRenderer.CrumblingOverlay crumbling)
    {
        ((OrderedSubmitNodeCollector) collector).submitModel((Model) model, object, poseStack,
                renderType, light, overlay, color, sprite, outlineColor, crumbling);
    }
}
