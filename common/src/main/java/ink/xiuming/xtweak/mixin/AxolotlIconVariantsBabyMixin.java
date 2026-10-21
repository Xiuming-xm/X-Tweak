package ink.xiuming.xtweak.mixin;

import com.mojang.serialization.MapCodec;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import ink.xiuming.xtweak.feature.AxolotlIconVariants;

/**
 * 把「幼年美西螈」条件属性注册进 1.21.11 原版的<b>条件属性表</b>
 * （{@code assets/minecraft/items/axolotl_bucket.json} 里
 * {@code "type": "minecraft:condition"} / {@code "property": "xtweak:axolotl_baby"} 的那一项）。
 *
 * <h2>一、为什么注 {@code bootstrap()} 的 TAIL</h2>
 *
 * <p>若把注册放在「模组初始化」时机，写法是在
 * {@code 客户端入口#onInitializeClient()} 里直接写
 * {@code ConditionalItemModelProperties.ID_MAPPER.put(Identifier.fromNamespaceAndPath(
 * "&lt;本模组命名空间&gt;", "baby"), CODEC)}。本模组拿不到那个私有字段的写权限
 * （字段
 * {@code private static final}，1.21.11 javap 显示无 setter，反射还要绕模块访问），
 * 所以改为 mixin 注入<b>同一个装配方法</b>的 TAIL：语义、时机、落到的那张表相同。</p>
 *
 * <p>时序上也等价甚至更早：{@code bootstrap()} 只在 {@code Bootstrap.bootStrap()} 里
 * 跑一次（早于所有 {@code ClientModInitializer}），而物品模型定义
 * （{@code assets/<ns>/items/*.json}）是客户端资源重载时才解析的，
 * 所以「先注册属性、后解析定义」天然成立。</p>
 *
 * <h2>二、目标类型（javap 原文，1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties {
 *   private static final ExtraCodecs$LateBoundIdMapper&lt;Identifier,
 *       MapCodec&lt;? extends ConditionalItemModelProperty&gt;&gt; ID_MAPPER;
 *   public static final MapCodec&lt;ConditionalItemModelProperty&gt; MAP_CODEC;
 *   public ConditionalItemModelProperties();
 *   public static void bootstrap();
 *   private static MapCodec method_65640(MapCodec);
 *   static {};
 * }
 * </pre>
 *
 * <p><b>目标类型：{@code class}（不是 interface）</b> —— javap 第一行是
 * {@code public class ConditionalItemModelProperties}，因此本 mixin 写成普通
 * {@code abstract class} 即可。（本工程踩过的坑：目标是接口时 mixin 必须写成 interface，
 * 否则 {@code InvalidMixinException: @Mixin target type mismatch: … is an interface} 直接崩。）</p>
 *
 * <p>{@code bootstrap()} 实测 13 条 put（{@code custom_model_data} / {@code using_item} /
 * {@code broken} / {@code damaged} / {@code fishing_rod/cast} / {@code has_component} /
 * {@code bundle/has_selected_item} / {@code selected} / {@code carried} /
 * {@code extended_view} / {@code keybind_down} / {@code view_entity} / {@code component}），
 * 方法名 {@code "bootstrap"} 在这一个类里唯一，{@code defaultRequire: 1} 下不会撞多候选。</p>
 *
 * <h2>三、为什么不能写 {@code require = 0}</h2>
 *
 * <p>本模组把 {@code assets/minecraft/items/axolotl_bucket.json} 整个换掉了，
 * 里面 {@code "property": "xtweak:axolotl_baby"} <b>只有在注入成功时</b>才存在于属性表里。
 * 若注入被静默跳过，资源重载解析这个文件时属性解析失败 ——
 * 物品模型直接变成紫黑格，比崩启动更难排查。所以保持
 * {@code defaultRequire: 1} 语义：将来原版改了这个私有装配方法，
 * 启动期就带着「找不到注入点」的明确报错失败。</p>
 */
@Mixin(ConditionalItemModelProperties.class)
public abstract class AxolotlIconVariantsBabyMixin
{
    /**
     * 把私有的静态字段 {@code ID_MAPPER} 开放给本 mixin 使用。
     *
     * <p>方法名故意带 {@code xtweak$} 前缀，避免和目标类将来可能新增的同名成员撞车。</p>
     */
    @Accessor("ID_MAPPER")
    private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ConditionalItemModelProperty>> xtweak$getIdMapper()
    {
        // mixin 会替换掉方法体，这里只是给编译器一个返回值
        throw new AssertionError("mixin accessor was not applied");
    }

    /**
     * 在原版条件属性表装配完成之后追加「幼年」属性。
     *
     * <p>只做一件写操作、不读任何返回值，因此不需要 {@code CallbackInfoReturnable}；
     * 也故意不引用 {@code MaLiLib.LOGGER} —— 那会在 {@code bootstrap()} 里触发
     * {@code XTweakConfigs} 的静态初始化，平白多一条「启动期类加载」的依赖链。
     * 写入成功与否由 {@code LateBoundIdMapper.put} 保证：底层是 Guava {@code HashBiMap}，
     * key 重复会抛异常、读取侧是懒解析（{@code codec()} 里的闭包持有
     * {@code idToValue} 视图，不是快照），所以这里 put 进去的条目在后续资源重载
     * 解析模型定义时一定能查到。</p>
     */
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void xtweak$registerAxolotlBabyProperty(CallbackInfo ci)
    {
        AxolotlIconVariants.registerConditionalProperties(xtweak$getIdMapper());
    }
}
