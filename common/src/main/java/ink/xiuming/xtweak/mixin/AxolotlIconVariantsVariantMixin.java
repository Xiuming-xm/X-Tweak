package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import ink.xiuming.xtweak.feature.AxolotlIconVariants;

/**
 * 把「美西螈品种」选择属性注册进 1.21.11 原版的<b>选择属性表</b>
 * （{@code assets/minecraft/items/axolotl_bucket.json} 里
 * {@code "type": "minecraft:select"} / {@code "property": "xtweak:axolotl_variant"} 的那一项）。
 *
 * <h2>一、为什么注 {@code bootstrap()} 的 TAIL</h2>
 *
 * <p>与 {@link AxolotlIconVariantsBabyMixin} 完全同理：现成环境里该构建
 * 用的是原版自带的 {@code minecraft:component} 选择属性
 * （{@code ComponentContents(AXOLOTL_VARIANT)}），不需要注册；
 * 本模组为了能接总开关、也为了让品种白名单固定为「只放行原版 5 个品种」，
 * 改成自己的选择属性，因此需要在同一个装配点把名字塞进表里。字段
 * {@code private static final}、无 setter、反射要绕模块访问 ——
 * 所以仍然用「{@code @Accessor} + 注入 {@code bootstrap()} TAIL」这条路。</p>
 *
 * <h2>二、目标类型（javap 原文，1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties {
 *   private static final ExtraCodecs$LateBoundIdMapper&lt;Identifier,
 *       SelectItemModelProperty$Type&lt;?, ?&gt;&gt; ID_MAPPER;
 *   public static final Codec&lt;SelectItemModelProperty$Type&lt;?, ?&gt;&gt; CODEC;
 *   public SelectItemModelProperties();
 *   public static void bootstrap();
 *   static {};
 * }
 * </pre>
 *
 * <p><b>目标类型：{@code class}（不是 interface）</b> —— javap 第一行是
 * {@code public class SelectItemModelProperties}，因此本 mixin 写成普通
 * {@code abstract class} 即可。（本工程踩过的坑：目标是接口时 mixin 必须写成 interface。）</p>
 *
 * <p>注意值类型与另外两张表<b>不同</b>：这里存的是
 * {@code SelectItemModelProperty.Type<?, ?>}（一对 codec），不是 {@code MapCodec}。
 * {@code bootstrap()} 实测 10 条 put（{@code custom_model_data} / {@code main_hand} /
 * {@code charge_type} / {@code trim_material} / {@code block_state} /
 * {@code display_context} / {@code local_time} / {@code context_entity_type} /
 * {@code context_dimension} / {@code component}），方法名唯一，不会撞多候选。</p>
 *
 * <h2>三、为什么需要自家的属性，而不是直接用 {@code minecraft:component}</h2>
 *
 * <p>原版 {@code ComponentContents(AXOLOTL_VARIANT)} 已经能按品种名派发
 * （{@code AXOLOTL_VARIANT} 的 codec 就是 {@code StringRepresentable.fromEnum}，
 * case 的 {@code when} 写 {@code "lucy"} 这种纯名字），直接用它可以按品种名派发。
 * 本模组改用自己的属性只为了两件事：一是总开关关闭时能整体退回原版桶，
 * 二是能把「数据包塞进来的非原版品种」挡在 {@code fallback} 上
 * 而不是画一张与实体不符的贴图。
 * 两者都不影响派发形状（{@code condition} 外层 + 内层选择
 * + {@code fallback} 指原版桶）的一致性。</p>
 */
@Mixin(SelectItemModelProperties.class)
public abstract class AxolotlIconVariantsVariantMixin
{
    /**
     * 把私有的静态字段 {@code ID_MAPPER} 开放给本 mixin 使用。
     *
     * <p>方法名故意带 {@code xtweak$} 前缀，避免和目标类将来可能新增的同名成员撞车。</p>
     */
    @Accessor("ID_MAPPER")
    private static ExtraCodecs.LateBoundIdMapper<Identifier, SelectItemModelProperty.Type<?, ?>> xtweak$getIdMapper()
    {
        // mixin 会替换掉方法体，这里只是给编译器一个返回值
        throw new AssertionError("mixin accessor was not applied");
    }

    /**
     * 在原版选择属性表装配完成之后追加「品种」属性。
     *
     * <p>只做一件写操作、不读任何返回值，因此不需要 {@code CallbackInfoReturnable}；
     * 也故意不引用 {@code MaLiLib.LOGGER}（理由见 {@link AxolotlIconVariantsBabyMixin}）。</p>
     */
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void xtweak$registerAxolotlVariantProperty(CallbackInfo ci)
    {
        AxolotlIconVariants.registerSelectProperties(xtweak$getIdMapper());
    }
}
