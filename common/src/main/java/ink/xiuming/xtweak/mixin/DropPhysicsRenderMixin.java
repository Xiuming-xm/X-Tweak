package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.feature.ItemEntityPhysicsRenderState;
import ink.xiuming.xtweak.feature.ItemEntityPhysicsSubmitor;
import ink.xiuming.xtweak.feature.DropStyleManager;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * 「掉落物形式 → 物理掉落物」三件套里的
 * <b>③ 注入点</b>：拦截 {@code ItemEntityRenderer} 的提取与提交两处。
 *
 * <h2>要挂的两个地方</h2>
 * <pre>
 * &#64;Mixin(ItemEntityRenderer.class)
 * public abstract class ItemEntityRendererMixin extends EntityRenderer&lt;ItemEntity, ItemEntityRenderState&gt; {
 *     &#64;Shadow &#64;Final private RandomSource random;
 *
 *     &#64;Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
 *                      + "Lcom/mojang/blaze3d/vertex/PoseStack;"
 *                      + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
 *                      + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
 *             at = &#64;At("HEAD"), cancellable = true, require = 1)
 *     private void submit(ItemEntityRenderState state, PoseStack poseStack,
 *                         SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
 *         if (接管渲染(state, poseStack, collector, camera, this.random)) {
 *             super.submit(state, poseStack, collector, camera);   // 阴影 / 名牌等仍走原版
 *             ci.cancel();
 *         }
 *     }
 *
 *     &#64;Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;"
 *                      + "Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
 *             at = &#64;At("TAIL"), require = 1)
 *     public void 提取阶段钩子(ItemEntity item, ItemEntityRenderState state, float partialTicks, CallbackInfo info) {
 *         ((ItemEntityPhysicsRenderState) state).extractPhysic(item);
 *     }
 * }
 * </pre>
 *
 * <h2>注入点核对（1.21.11，映射版本 {@code 1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2}，
 * {@code javap -p}）</h2>
 * <pre>
 * public class net.minecraft.client.renderer.entity.ItemEntityRenderer
 *         extends net.minecraft.client.renderer.entity.EntityRenderer&lt;ItemEntity, ItemEntityRenderState&gt; {
 *   private final net.minecraft.util.RandomSource random;                       // ← @Shadow @Final
 *   public void extractRenderState(ItemEntity, ItemEntityRenderState, float);  // ← 注入点 2（具体重载）
 *   public void submit(ItemEntityRenderState, PoseStack, SubmitNodeCollector, CameraRenderState);  // ← 注入点 1
 *   public void extractRenderState(Entity, EntityRenderState, float);          // 桥方法，被描述符排除
 *   public void submit(EntityRenderState, PoseStack, SubmitNodeCollector, CameraRenderState);      // 桥方法，被描述符排除
 * }
 * </pre>
 * <p>两个方法描述符都按<b>具体重载</b>写全，桥方法不会被选中；{@code @At("HEAD")} 与
 * {@code @At("TAIL")} 都是方法首尾，<b>天然唯一</b>。</p>
 * <h3>候选数清点（约束 3 要求：先数出现次数，多就写 ordinal）</h3>
 * <ul>
 *   <li>{@code submit(ItemEntityRenderState, PoseStack, SubmitNodeCollector, CameraRenderState)}：
 *       全类 <b>1 个</b>（另一个 {@code submit} 是
 *       {@code (EntityRenderState, PoseStack, SubmitNodeCollector, CameraRenderState)} 桥方法）。
 *       {@code HEAD} ⇒ 候选唯一，<b>无需 ordinal</b>。</li>
 *   <li>{@code extractRenderState(ItemEntity, ItemEntityRenderState, float)}：
 *       全类 <b>1 个</b>（另一个是 {@code (Entity, EntityRenderState, float)} 桥方法）。
 *       {@code TAIL} ⇒ 候选唯一，<b>无需 ordinal</b>。</li>
 * </ul>
 * <p>整个类<b>没有任何 {@code @At(target = "Lnet/minecraft/<Mojang名>;...")}</b>，
 * 也没有 {@code @ModifyArg} / {@code @Redirect} / {@code @Overwrite}：
 * 不存在「Loom 把这类字符串重映射成 {@code LLnet/...} 而启动崩」的风险
 * （本工程实测过这条坑）。</p>
 *
 * <h2>关闭开关 / 非物理模式时的等价性论证</h2>
 * <p>设 {@code P} ＝「总开关关、或选 {@code VANILLA}、或选 {@code FLAT_2D}」，即
 * {@code isPhysicsMode() == false}。此时：</p>
 * <ol>
 *   <li>{@link #xtweak$submitPhysics} 第一条 {@code if} 立刻 {@code return}：
 *       <b>不 push/pop 姿势栈、不 {@code @Shadow} 读 {@code random}、不 cancel</b>。
 *       原版 {@code submit} 的字节码原样执行 —— 控制流、姿势栈 push/pop 次数、
 *       所有字段读取全都与没有本 mixin 时<b>逐句相同</b>。</li>
 *   <li>{@link #xtweak$extractPhysic} 的 {@code if} 同样立刻 {@code return}：
 *       不写渲染状态的任何 {@code @Unique} 字段，也不调用
 *       {@link DropStyleManager#calculateRotation}（所以<b>不碰实体 {@code xRot}</b>）。</li>
 *   <li>两个注入点都不改变原方法的返回值与异常行为；本类没有静态可变状态。</li>
 * </ol>
 * <p>⇒ 关闭时与原版<b>逐字节等价</b>（字节码层面只是多了两条恒为 false 的分支判断，
 * 不产生任何可观测差异）。</p>
 *
 * <h2>与 2D 模式的互斥</h2>
 * <p>2D 模式由 {@code DropFlatRenderMixin} 在<b>同一个 HEAD</b> 接管，
 * 但两条 {@code if} 的条件（{@code isPhysicsMode()} / {@code isFlat2DMode()}）
 * 来自同一个枚举、<b>不可能同时为真</b>，所以不会重复渲染、也不会互相 cancel 掉对方。
 * 本类<b>没有改动</b>那个 mixin 的任何行为。</p>
 *
 * <h2>暂停时为什么也要早退</h2>
 * <p>另一种做法在暂停时只把 {@code rotateBy} 置 0，但渲染仍由自定义路径接管（只是角度不再增长）。
 * 本工程把暂停也并入早退条件，是为了让「暂停菜单里」这条路径与原版
 * <b>逐字节相同</b>而不是「等价」—— 打开暂停菜单时用户看到的就是原版姿态，
 * 而不是一个被冻结在奇怪角度的自定义姿态。</p>
 * <p>配合 {@code ItemEntityPhysicsSubmitor} 里的<b>本帧登记表</b>，
 * 「暂停时早退」不会留下任何过期字段被拿去做渲染：没登记 ⇒
 * {@code ItemEntityPhysicsSubmitor.submit} 也返回 false ⇒ 原版画。
 * 两条注入点因此是自洽的。</p>
 */
@Mixin(ItemEntityRenderer.class)
public abstract class DropPhysicsRenderMixin extends EntityRenderer<ItemEntity, ItemEntityRenderState>
{
    @Shadow
    @Final
    private RandomSource random;

    protected DropPhysicsRenderMixin(EntityRendererProvider.Context context)
    {
        super(context);
    }

    /**
     * 提交阶段：按同类逻辑接管整堆掉落物的渲染。
     *
     * @see ItemEntityPhysicsSubmitor#submit
     */
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void xtweak$submitPhysics(ItemEntityRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci)
    {
        if (DropStyleManager.isPhysicsMode() == false)
        {
            // 非物理形式 —— 原版（以及 2D 形式）的渲染路径完全不受影响
            return;
        }

        if (state == null || state.item.isEmpty())
        {
            // 兜底：不满足接管条件就放行原版
            // 空物品堆栈本来什么都不用画，交给原版去处理它的早退
            return;
        }

        if (ItemEntityPhysicsSubmitor.submit(state, poseStack, collector, camera, this.random) == false)
        {
            // 返回 false（ageInTicks < 1，即刚生成的第一帧）：原版原样跑完
            return;
        }

        // 先把父类那一趟补上（阴影 / 名牌 / 火焰），再掐掉原版方法体
        super.submit(state, poseStack, collector, camera);

        ci.cancel();
    }

    /**
     * 提取阶段 —— 把物理量写进渲染状态。
     */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"), require = 1)
    private void xtweak$extractPhysic(ItemEntity item, ItemEntityRenderState state,
            float partialTick, CallbackInfo ci)
    {
        if (DropStyleManager.isPhysicsMode() == false)
        {
            // 非物理形式：不写任何字段、不碰实体 xRot ⇒ 与原版逐字节等价
            return;
        }

        if (DropStyleManager.isRenderPaused())
        {
            // 暂停时同样不写（理由见类注释「暂停时为什么也要早退」）
            return;
        }

        if (item == null || state == null)
        {
            return;
        }

        if ((state instanceof ItemEntityPhysicsRenderState) == false)
        {
            // 渲染状态没有被本工程的 mixin 挂上（理论上不会发生）：
            // 宁可这一帧走原版，也不要抛 NPE 让整个实体渲染崩掉
            return;
        }

        ((ItemEntityPhysicsRenderState) (Object) state).extractPhysic(item);
    }
}
