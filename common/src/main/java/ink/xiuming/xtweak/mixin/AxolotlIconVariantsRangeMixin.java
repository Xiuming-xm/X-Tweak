package ink.xiuming.xtweak.mixin;

import com.mojang.serialization.MapCodec;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import ink.xiuming.xtweak.feature.AxolotlIconVariants;

/**
 * 【兼容保留】把两个<b>旧版数值属性</b>注册进 1.21.11 原版的
 * {@code range_dispatch} 属性表。
 *
 * <h2>一、这个 mixin 现在只为「退化场景」而存在</h2>
 *
 * <p>本模组当前的 {@code assets/minecraft/items/axolotl_bucket.json} 用的是
 * {@code minecraft:condition}（幼年，见 {@link AxolotlIconVariantsBabyMixin}）
 * + {@code minecraft:select}（品种，见 {@link AxolotlIconVariantsVariantMixin}），
 * <b>完全不再使用 {@code range_dispatch}</b> —— 这一改动是为了与用户现成环境里该
 * 真实在 1.21.11 上跑通的构建（{@code 1.5.1}）结构对应，
 * 理由见 {@code AxolotlIconVariants} 的类注释第二节。</p>
 *
 * <p>那为什么还留着这个 mixin？因为「属性名查不到」会让整份物品模型定义
 * <b>解析失败</b>（结果是紫黑格，而不是退回默认图）。一旦某个资源包/数据包按
 * <b>旧结构</b>覆盖了 {@code axolotl_bucket.json}（里面写着
 * {@code "property": "xtweak:axolotl_baby"} / {@code "xtweak:axolotl_variant"}
 * 加 {@code range_dispatch}），只要这两个名字还在表里，该旧定义就仍然正常出图，
 * 表现为「旧结构也能用」而不是「模组坏了」。代价只是启动时多两次 {@code BiMap.put}，
 * 且 key 带 {@code xtweak:} 命名空间，不会和原版那 10 个默认命名空间的 key 冲突。</p>
 *
 * <h2>二、目标类型（javap 原文，1.21.11 官方映射 jar）</h2>
 *
 * <p>核对命令：</p>
 * <pre>
 * javap -p -c -cp "…\minecraft-merged-3e23b60c67-1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2.jar" \
 *       net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties
 * </pre>
 *
 * <p>javap 结果（原样摘录）：</p>
 * <pre>
 * public class net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties {
 *   private static final net.minecraft.util.ExtraCodecs$LateBoundIdMapper&lt;net.minecraft.resources.Identifier,
 *       com.mojang.serialization.MapCodec&lt;? extends net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty&gt;&gt; ID_MAPPER;
 *   public static final com.mojang.serialization.MapCodec&lt;…RangeSelectItemModelProperty&gt; MAP_CODEC;
 *   public RangeSelectItemModelProperties();
 *   public static void bootstrap();
 *   static {};
 * }
 * </pre>
 *
 * <p><b>目标类型：{@code class}（不是 interface）</b> —— javap 第一行是
 * {@code public class RangeSelectItemModelProperties}，因此本 mixin 写成普通类即可。
 * （本工程踩过的坑：目标是接口时 mixin 必须写成 interface，否则
 * {@code InvalidMixinException: @Mixin target type mismatch: … is an interface} 直接崩。）</p>
 *
 * <p>{@code bootstrap()} 的字节码就是一串
 * {@code ID_MAPPER.put(Identifier.withDefaultNamespace("damage"), Damage.MAP_CODEC)} 之类的调用
 * （实测 10 条：{@code custom_model_data} / {@code bundle/fullness} / {@code damage} /
 * {@code cooldown} / {@code time} / {@code compass} / {@code crossbow/pull} / {@code use_cycle} /
 * {@code use_duration} / {@code count}），最后 {@code return}。方法名在这一个类里唯一，
 * {@code defaultRequire: 1} 下解析到唯一目标，不会「撞多候选」。</p>
 *
 * <h2>三、为什么用「@Accessor + 注入」而不是反射</h2>
 *
 * <p>{@code FabricModelPredicateProviderRegistry} 在 fabric-api {@code 0.141.6+1.21.11} 里已经
 * <b>被删除</b>（解包 {@code fabric-model-loading-api-v1-6.0.15} 只剩
 * {@code WrapperUnbakedItemModel} / {@code WrapperBakedItemModel} 两个类，
 * 1.21.3 时代那批 {@code api/client/model/…} 老入口全没了），
 * 原版也没有提供任何自定义属性注册 API；而 {@code ID_MAPPER} 是
 * {@code private static final} 且无 setter，反射写它要绕模块访问，
 * mixin 的 {@code @Accessor} 生成的是<b>类内</b>访问，最稳。</p>
 *
 * <h2>四、为什么不能写 {@code require = 0}</h2>
 *
 * <p>见 {@link AxolotlIconVariantsBabyMixin} 的第三节：注入被静默跳过会留下
 * 「模组看起来加载了、但图标坏了」的状态，比启动期直接报错更难排查。</p>
 */
@Mixin(RangeSelectItemModelProperties.class)
public abstract class AxolotlIconVariantsRangeMixin
{
    /**
     * 把私有的静态字段 {@code ID_MAPPER} 开放给本 mixin 使用。
     *
     * <p>字段签名（javap 原文）：
     * {@code private static final ExtraCodecs$LateBoundIdMapper<Identifier, MapCodec<? extends RangeSelectItemModelProperty>> ID_MAPPER;}。
     * 方法名故意带 {@code xtweak$} 前缀，避免和目标类将来可能新增的同名成员撞车。</p>
     */
    @Accessor("ID_MAPPER")
    private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends RangeSelectItemModelProperty>> xtweak$getIdMapper()
    {
        // mixin 会替换掉方法体，这里只是给编译器一个返回值
        throw new AssertionError("mixin accessor was not applied");
    }

    /**
     * 在原版数值属性表装配完成之后追加两个旧版兼容属性。
     *
     * <p>只做一件写操作、不读任何返回值，因此不需要 {@code CallbackInfoReturnable}；
     * 也故意不引用 {@code MaLiLib.LOGGER} —— 那会在 {@code bootstrap()} 里触发
     * {@code XTweakConfigs} 的静态初始化，平白多一条「启动期类加载」的依赖链。
     * 属性表本身的写入成功与否由 {@code LateBoundIdMapper.put} 保证：
     * 底层是 Guava {@code HashBiMap}，key 重复会抛异常、getter 侧是懒解析
     * （{@code codec()} 里的 lambda 闭包持有 {@code idToValue} 视图，不是快照），
     * 所以这里 put 进去的条目在后续资源重载解析模型定义时一定能查到。</p>
     */
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void xtweak$registerAxolotlLegacyProperties(CallbackInfo ci)
    {
        AxolotlIconVariants.registerProperties(xtweak$getIdMapper());
    }
}
