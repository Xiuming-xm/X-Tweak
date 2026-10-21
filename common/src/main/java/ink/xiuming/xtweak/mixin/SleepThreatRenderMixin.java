package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.SleepMonsterHighlight;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

/**
 * 「高亮影响你睡觉的怪物」的<b>描边 / 发光</b>注入点（OUTLINE 与 GLOW 两种样式）。
 *
 * <h2>为什么选这个靶子，而不是的 {@code Minecraft.shouldEntityAppearGlowing}</h2>
 *
 * <p>1.21.9 起实体渲染是 RenderState 制：描边的信息落在
 * {@code EntityRenderState.outlineColor}（{@code 0} = {@code NO_OUTLINE}；
 * {@code appearsGlowing()} 的字节码就是 {@code outlineColor != 0}）。
 * 整个 jar 里写这个字段的<b>唯一</b>地方是
 * {@code EntityRenderer.extractRenderState} 的末尾（{@code :850-880}），
 * 而它是被 {@code EntityRenderer.createRenderState} 调的，
 * {@code createRenderState} 又是 {@code EntityRenderDispatcher.extractEntity} 里唯一的一句
 * （字节码 {@code :6-12}：{@code getRenderer(entity)} → {@code createRenderState(entity, partialTick)} → areturn）。</p>
 *
 * <p>所以在 {@code extractEntity} 的 {@code TAIL} 写字段，等价于「所有实体渲染器抽完帧之后统一贴一次」，
 * 不需要去动 {@code Minecraft}，也顺手拿到了 {@code EntityRenderer} 后面才写的
 * {@code lightCoords}（GLOW 样式要把它改成 {@code LightTexture.FULL_BRIGHT}）：
 * {@code extractRenderState} 的写入顺序是 {@code outlineColor}(:880) 之后才
 * {@code lightCoords}(:890)，只有它在最外层出口才保证是最后写的。</p>
 *
 * <h2>靶子确认（javap -p -c，1.21.11 官方映射）</h2>
 *
 * <ul>
 *   <li>{@code net.minecraft.client.renderer.entity.EntityRenderDispatcher} 类声明是
 *       {@code public class ... implements ResourceManagerReloadListener} —— <b>class</b>，
 *       且本 mixin 未与任何 interface 目标打交道。</li>
 *   <li>该类里名为 {@code extractEntity} 的方法<b>只有 1 个</b>：
 *       {@code public <E extends Entity> EntityRenderState extractEntity(E, float)}
 *       （擦除后描述符 {@code (Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;}）。
 *       全文件只出现 1 次定义（另外两处 {@code getRenderer} 是重载、与本注入无关），
 *       所以 {@code defaultRequire: 1} 下唯一命中，<b>不需要 ordinal</b>。</li>
 *   <li>注入类型只写 {@code @At("TAIL")} —— <b>没有 {@code target = "Lnet/minecraft/..."}</b>。</li>
 * </ul>
 *
 * <p>逻辑在 {@link SleepMonsterHighlight#applyRenderState(Entity, EntityRenderState)}（{@code feature/} 包）。</p>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class SleepThreatRenderMixin
{
    @Inject(method = "extractEntity", at = @At("TAIL"))
    private void xtweak$sleepMonsterOutline(Entity entity, float partialTick,
                                            CallbackInfoReturnable<EntityRenderState> cir)
    {
        SleepMonsterHighlight.applyRenderState(entity, cir.getReturnValue());
    }
}
