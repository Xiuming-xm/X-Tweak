package ink.xiuming.xtweak.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 美西螈桶显示修复 —— 让美西螈桶根据桶里那只美西螈的「品种」与「是否幼年」渲染成正确的图标
 *
 *
 * <h2>一、这个 mod 修的是什么</h2>
 *
 * <p>原版 {@code items/axolotl_bucket.json} 里只有一句写死的
 * {@code {"type": "minecraft:model", "model": "minecraft:item/axolotl_bucket"}}，
 * 也就是说<b>无论桶里装的是哪只美西螈，物品图标都是同一张蓝图</b>
 * （{@code assets/minecraft/textures/item/axolotl_bucket.png} 那张「蓝身粉鳃」的贴图）。
 * 本功能要做的事就是：读出桶里的品种/年龄，
 * 换成对应的图标（露西 / 野生 / 金黄 / 青色 / 蓝色 …，幼年还有单独的贴图）。</p>
 *
 * <p>本功能把它拆成两个 <b>物品模型属性</b>：</p>
 * <pre>
 * xtweak:axolotl_variant   // 品种
 * xtweak:axolotl_baby      // 年龄
 * </pre>
 *
 * <h2>二、1.21.11 为什么完全不能沿用（必须改写的地方）</h2>
 *
 * <p>1.21.4 起物品模型改成<b>数据驱动</b>的「物品模型定义」（{@code assets/<ns>/items/<id>.json}），
 * 1.21.9 起又全面换成 RenderState 制，老写法一个都不剩：</p>
 * <ol>
 *   
 *   
 *   <li>{@code ItemStack.getTag()} 没了，品种改存在数据组件
 *       {@code DataComponents.AXOLOTL_VARIANT}（类型 {@code Axolotl.Variant} 枚举），
 *       年龄存在 {@code DataComponents.BUCKET_ENTITY_DATA} 里的 NBT 键 {@code "Age"}。</li>
 * </ol>
 *
 * <p>于是 1.21.11 的等价实现是：</p>
 * <ul>
 *   <li>自己写两个自定义物品模型属性：
 *       {@link BabyProperty}（<b>布尔</b>条件属性，{@code ConditionalItemModelProperty}）与
 *       {@link VariantProperty}（<b>字符串</b>选择属性，{@code SelectItemModelProperty&lt;String&gt;}）；</li>
 *   <li>用 mixin 把这两个属性塞进原版的属性注册表
 *       （见 {@link ink.xiuming.xtweak.mixin.AxolotlIconVariantsBabyMixin} 与
 *       {@link ink.xiuming.xtweak.mixin.AxolotlIconVariantsVariantMixin}）；</li>
 *   <li>用 {@code assets/minecraft/items/axolotl_bucket.json} 的
 *       {@code condition}（外层：幼年？）+ {@code select}（内层：哪个品种？）
 *       引用这两个属性做 26 选 1 的模型派发。</li>
 * </ul>
 *
 * <h2>三、本设计的依据</h2>
 *
 * <p>本工程对 1.21.11 的写法做过完整核对，结论是：必须以
 * <b>数据驱动的物品模型定义</b>为骨架，两条关键结论如下：</p>
 * <ol>
 *   <li><b>幼年怎么判</b>：{@code BabyProperty} 是
 *       {@code record BabyProperty() implements ConditionalItemModelProperty}，
 *       实现的是 {@code ItemModelPropertyTest.get(ItemStack, ClientLevel, LivingEntity,
 *       int, ItemDisplayContext) -> boolean}，函数体只有两行：
 *       <pre>
 *       CompoundTag tag = stack.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag();
 *       return tag.getInt("Age").orElse(0) &lt; 0;
 *       </pre>
 *       —— 即读 {@code BUCKET_ENTITY_DATA} 的 {@code "Age"}，判定 {@code &lt; 0}。
 *       本模组 {@link BabyProperty#isBabyBucket} 的取值路径与判定与之等价
 *       （用 {@code getIntOr("Age", 0)}，对 NBT 数值子类型更宽容）。</li>
 * </ol>
 *
 * <p><b>为什么不再用 {@code range_dispatch} 表达「幼年」</b>：{@code range_dispatch} 的语义是
 * 「在一串 float 阈值里查最后一个 {@code <= 属性值} 的下标，查不到就用 {@code fallback}」
 * （{@code RangeSelectItemModel.lastIndexLessOrEqual}）。用一个只有单档阈值 {@code 1.0} 的
 * 数值属性去表达一个天然的布尔量，需要「属性值恰好等于阈值」这种浮点巧合才能命中，
 * 而且拿不到原版对 {@code NaN} 的兜底语义；原版自己表达布尔量的方式就是
 * {@code ConditionalItemModelProperty} + {@code minecraft:condition}（{@code broken} /
 * {@code damaged} / {@code using_item} 全是这么写的）。所以这里改成与 1.21.11 原版
 * 一致的三件套：{@code condition} + {@code select} + {@code model}。</p>
 *
 * <p>数值属性（旧的 {@code xtweak:axolotl_variant} / {@code xtweak:axolotl_baby}
 * 两个 {@code RangeSelectItemModelProperty}）<b>仍然注册着</b>，只是当前模型定义不再引用：
 * 万一某个资源包/数据包按旧结构覆盖了本模组的 {@code axolotl_bucket.json}，
 * 旧结构也不会因为「属性查不到」而整份模型解析失败（紫黑格）。</p>
 *
 * <h2>三之二、资源包整体覆盖 items 定义 —— 已定位到的真因与对策</h2>
 *
 * <p>上面那套结构有一处先天弱点：物品模型定义 {@code assets/minecraft/items/axolotl_bucket.json}
 * 是<b>普通资源文件</b>、命名空间又是 {@code minecraft}，所以<b>任何</b>启用的资源包只要带同名文件
 * 就会把它整个盖掉；而资源包优先级由玩家排序决定，<b>代码无法把自己的 jar 内资源排到玩家包之后</b>。</p>
 *
 * <p><b>实测确认这就是「小美西螈桶显示成大美西螈桶样式」的真因</b>：现成环境里的
 * {@code resourcepacks/梧桐加减法/梧桐：加减法 Re3.7.4/assets/minecraft/items/axolotl_bucket.json}
 * 只按 {@code minecraft:component}（{@code axolotl/variant}）派发品种、<b>完全没有「幼年」这一维</b>，
 * 于是幼年桶落进品种分支，画出来就是成年样式。全盘扫描（3 个资源包目录 + 190 个 mod jar）
 * 确认它是唯一的覆盖源。</p>
 *
 * <p>对策不是在资源包顺序上硬碰，而是在<b>资源读取</b>那一层把「实际生效的该定义」
 * 包一层补上幼年维：见 {@link AxolotlIconVariantsModel} 与
 * {@link ink.xiuming.xtweak.mixin.AxolotlIconVariantsDefinitionMixin}。
 * 本类（属性求值、开关）与那一层是叠加关系：属性照旧在<b>每次求值</b>时实时读配置，
 * 所以无论最终生效的是哪份定义，总开关/幼年开关都立刻起作用。</p>
 *
 * <p>模型 / 贴图资产直接沿用的做法（可自由再分发），已改命名空间为
 * {@code xtweak:item/axolotl_bucket_*}，放在 {@code fabric/src/main/resources/assets/xtweak/} 下。</p>
 *
 * <h2>四、配置项</h2>
 *
 * <p>本模组只保留<b>一个</b>子开关：{@link PersonalConfig.AxolotlIconVariants#BABY}
 * （{@code axolotlVariantsBaby}，默认 true）—— 幼年桶是否使用单独的幼年图标。</p>
 *
 * <p><b>品种那一维是恒定行为、没有开关</b>：{@link VariantProperty} 只放行原版枚举里
 * 存在的 5 个品种名（{@code lucy/wild/gold/cyan/blue}），返回 {@code null} 时派发落到
 * {@code select} 的 {@code fallback} = 原版桶。</p>
 *
 * <p><b>为什么这么定</b>：1.21.11 的 {@code Axolotl.Variant} 只有 5 个 id
 * （{@code VANILLA_VARIANT_COUNT} 的 javap 依据见下），
 * 原版 {@code AXOLOTL_VARIANT} 组件<b>不可能</b>装进 id ≥ 5 的值，
 * 所以「放行 id ≥ 5 的分支」在原版数据下永远选不中。</p>
 *
 * <p><b>模式开关</b>：没有「只改原版 / 兼容其它模组」这类模式开关 ——
 * 本模组整套做法不占用任何原版 id（自定义属性名 {@code xtweak:axolotl_baby} /
 * {@code xtweak:axolotl_variant}，组件选择用原版 {@code minecraft:component}），
 * 只是<b>覆盖</b>了 {@code assets/minecraft/items/axolotl_bucket.json}
 * 这一个文件，覆盖面仅限这一个文件，因此「兼容其它模组」是天然成立的，没有额外开关可接。</p>
 */
public final class AxolotlIconVariants
{
    /**
     * 「品种」属性的注册名 —— 现在挂在 {@code SelectItemModelProperties.ID_MAPPER} 上
     * （{@code Identifier → SelectItemModelProperty.Type<?,?>}）。
     *
     * <p>属性名在物品模型定义里是<b>全局唯一</b>的：每张
     * {@code LateBoundIdMapper} 就是一张 {@code Identifier → codec} 的 Guava
     * {@code HashBiMap}（javap {@code ExtraCodecs$LateBoundIdMapper}：
     * {@code private final BiMap<I, V> idToValue = HashBiMap.create();}），
     * 解析 {@code "property": "…"} 时直接按这个 Identifier 查表。
     * 原版那些属性全部注册在默认命名空间（javap 三个 {@code bootstrap()} 里一律是
     * {@code Identifier.withDefaultNamespace("damage")} 这种写法），
     * 所以这里带上本模组的命名空间 {@code xtweak:} 避免撞名；
     * {@code Identifier} 的解析本来就允许任意命名空间，写 {@code xtweak:...} 完全合法。</p>
     *
     * <p>同一个 {@code Identifier} 在<b>三类</b>属性表里各注册一次是安全的：
     * {@code range_dispatch} / {@code condition} / {@code select} 各自解析自己的表，
     * 三张表互不相干。</p>
     */
    public static final Identifier VARIANT_PROPERTY_ID = Identifier.fromNamespaceAndPath("xtweak", "axolotl_variant");

    /** 幼年判定属性的注册名（挂在 {@code ConditionalItemModelProperties.ID_MAPPER} 上）。 */
    public static final Identifier BABY_PROPERTY_ID = Identifier.fromNamespaceAndPath("xtweak", "axolotl_baby");

    /**
     * 品种值到<b>旧版数值阈值</b>的换算系数 —— 只在
     * {@link LegacyVariantProperty}（保留的 {@code range_dispatch} 兼容形态）里使用。
     *
     * <p>当前的 {@code assets/minecraft/items/axolotl_bucket.json} 已经不再使用任何
     * {@code range_dispatch}（见类注释第二节），所以这个常量与 {@link #VARIANT_STEP} 一起
     * 只服务于「被旧结构资源包覆盖」这一种退化场景。保留它是因为：万一一现成环境里的
     * 某个数据包按旧版本模组的结构覆盖了 {@code axolotl_bucket.json}，
     * 属性表里这三个名字都还在，该旧定义仍然能解析成功、正常出图，
     * 而不是整份模型变成紫黑格。</p>
     */
    public static final float VARIANT_STEP = 0.01F;

    /**
     * 原版 {@code Axolotl.Variant} 里有几个<b>互不相同</b>的 id。
     *
     * <p><b>是 5，不是 6</b> —— 这是 1.21.11 javap 实测的结论，
     * {@code javap -c -p 'net.minecraft.world.entity.animal.axolotl.Axolotl$Variant'} 的
     * {@code static {}} 原文：</p>
     * <pre>
     *   new Variant / ldc "LUCY" / iconst_0 / iconst_0 / ldc "lucy"  → LUCY(id=0)
     *   new Variant / ldc "WILD" / iconst_1 / iconst_1 / ldc "wild"  → WILD(id=1)
     *   new Variant / ldc "GOLD" / iconst_2 / iconst_2 / ldc "gold"  → GOLD(id=2)
     *   new Variant / ldc "CYAN" / iconst_3 / iconst_3 / ldc "cyan"  → CYAN(id=3)
     *   new Variant / ldc "BLUE" / iconst_4 / iconst_4 / ldc "blue"  → BLUE(id=4)
     *   invokestatic $values() / putstatic $VALUES          ← 枚举常量表在这里就封口了
     *   getstatic LUCY / putstatic DEFAULT                  ← DEFAULT 只是 LUCY 的「别名」
     * </pre>
     * <p>也就是说 {@code DEFAULT} <b>没有自己的 id</b>：它是 {@code static final Variant DEFAULT}
     * 字段直接指向 {@code LUCY}，而 {@code values()} 里只有 5 项。所以
     * {@code Variant#getId()} 的取值域是 <b>{@code 0..4}</b>，
     * {@code AXOLOTL_VARIANT} 组件永远不可能装进 5 及以上的值。</p>
     *
     * <p>写成 6 的后果是「幼年之外的第二个维度（品种）判定阈值」与枚举脱节：
     * 模型定义里 0.05~0.12 那 8 档（{@code lucia/wilder/golden/green/skulk/black/red/glowxolotl}）
     * 在原版数据下<b>永远选不中</b>，只是给数据包留的口子。修成 5 后这两个概念才一致。</p>
     */
    public static final int VANILLA_VARIANT_COUNT = 5;

    private AxolotlIconVariants()
    {
    }

    /**
     * 总开关。
     *
     * <p>在<b>每次属性求值</b>时实时读取（也就是每帧渲染物品时），
     * 所以界面上勾掉之后立刻恢复原版图标，<b>不需要</b> F3+T 重载资源 ——
     * 变的只是属性返回值，模型定义里那套派发结构是固定的。
     * 这一条也是「总开关关闭 = 与不装本模组逐像素一致」的实现基础：
     * 关上后 {@link VariantProperty#get} 恒返回 {@code null}、
     * {@link BabyProperty#get} 恒返回 {@code false}，
     * 派发分别落到 {@code select} 的 {@code fallback} 与
     * {@code condition} 的 {@code on_false}（其内层又是同一个 {@code fallback}），
     * 两者都指向 {@code minecraft:item/axolotl_bucket}。</p>
     */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.AXOLOTL_BUCKET_FIX.getBooleanValue();
    }

    /** 幼年图标子开关（同样实时读取，见 {@link #isEnabled()}）。 */
    public static boolean showBaby()
    {
        return PersonalConfig.AxolotlIconVariants.BABY.getBooleanValue();
    }

    /**
     * 把「幼年」条件属性注册进原版<b>条件属性表</b>。
     *
     * <p><b>谁调用</b>：{@link ink.xiuming.xtweak.mixin.AxolotlIconVariantsBabyMixin}，
     * 它注入的是 {@link ConditionalItemModelProperties#bootstrap()} 的 TAIL ——
     * 效果等同于在「模组初始化」时机对
     * {@code BabyProperty.register()} 做一次 {@code ID_MAPPER.put}，
     * 只是本模组没有「模组初始化」这个时机去碰私有字段，改在装配点注入。
     * 之所以用「访问器 + 注入」而不是反射去拿私有的
     * {@code ID_MAPPER} 字段，是因为目标字段是 {@code private static final}，
     * 1.21.11 的 javap 显示它没有任何 setter，反射还要处理模块访问；
     * mixin 的 {@code @Accessor} 生成的是<b>类内</b>访问，最稳。</p>
     *
     * <p>参数类型与 javap 到的字段签名等价：</p>
     * <pre>
     * private static final ExtraCodecs$LateBoundIdMapper&lt;Identifier,
     *     MapCodec&lt;? extends ConditionalItemModelProperty&gt;&gt; ID_MAPPER;
     * </pre>
     *
     * <p>时序：{@code bootstrap()} 只在 {@code Bootstrap.bootStrap()} 里跑一次
     * （早于所有 {@code ClientModInitializer}），属性表建完之后
     * 每个资源重载才会拿它去解析物品模型定义里的 {@code "property"}，
     * 所以「先注册、后解析」是天然成立的，不需要任何延迟注册技巧。</p>
     */
    public static void registerConditionalProperties(
            ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ConditionalItemModelProperty>> idMapper)
    {
        idMapper.put(BABY_PROPERTY_ID, BabyProperty.INSTANCE.type());
    }

    /**
     * 把「品种」选择属性注册进原版<b>选择属性表</b>。
     *
     * <p>谁调用、为什么注入 {@code bootstrap()} 的 TAIL，与
     * {@link #registerConditionalProperties} 完全同理，只是目标换成了
     * {@code SelectItemModelProperties}</p>
     * <pre>
     * private static final ExtraCodecs$LateBoundIdMapper&lt;Identifier,
     *     SelectItemModelProperty$Type&lt;?, ?&gt;&gt; ID_MAPPER;
     * </pre>
     * <p>注意 {@code select} 的表里存的是 {@code Type}（一对 codec）而不是
     * {@code MapCodec}，所以这里 put 的是 {@link VariantProperty#TYPE}，
     * 它由 {@code SelectItemModelProperty.Type.create(属性 codec, 值 codec)} 构造，
     * 值 codec 是 {@code Codec.STRING}（{@link VariantProperty#get} 直接返回
     * {@code Axolotl.Variant#getSerializedName()}，所以 JSON 里 {@code "when"} 就写
     * {@code "lucy"} 这种纯名字）。</p>
     */
    public static void registerSelectProperties(
            ExtraCodecs.LateBoundIdMapper<Identifier, SelectItemModelProperty.Type<?, ?>> idMapper)
    {
        idMapper.put(VARIANT_PROPERTY_ID, VariantProperty.TYPE);
    }

    /**
     * 【兼容保留】把两个<b>旧版数值属性</b>注册进 {@code range_dispatch} 的属性表。
     *
     * <p>{@link ink.xiuming.xtweak.mixin.AxolotlIconVariantsRangeMixin} 同时也注入
     * {@link RangeSelectItemModelProperties#bootstrap()} 的 TAIL。当前本模组自带的
     * {@code assets/minecraft/items/axolotl_bucket.json} <b>不</b>使用这两个属性
     * （见类注释第二节），保留它们的唯一理由是容错：如果有资源包/数据包按旧结构
     * 覆盖了该定义，旧定义里的 {@code "property": "xtweak:axolotl_baby"} /
     * {@code "xtweak:axolotl_variant"} 仍然能解析成功，不会因为「属性查不到」
     * 把整份模型变成紫黑格。</p>
     *
     * <p>参数类型 {@code ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends RangeSelectItemModelProperty>>}
     * 与 javap 到的字段签名等价：</p>
     * <pre>
     * private static final ExtraCodecs$LateBoundIdMapper&lt;Identifier,
     *     MapCodec&lt;? extends RangeSelectItemModelProperty&gt;&gt; ID_MAPPER;
     * </pre>
     */
    public static void registerProperties(
            ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends RangeSelectItemModelProperty>> idMapper)
    {
        idMapper.put(VARIANT_PROPERTY_ID, LegacyVariantProperty.INSTANCE.type());
        idMapper.put(BABY_PROPERTY_ID, LegacyBabyProperty.INSTANCE.type());
    }

    /**
     * 「品种」<b>选择</b>属性 —— 与
     * {@code ComponentContents(AXOLOTL_VARIANT)} 等效，只是把「名字从组件里取」
     * 这一步放在本属性内部，从而不依赖 {@code AXOLOTL_VARIANT} 组件 codec 的具体形状
     * （用 {@code minecraft:component} 也能达到同样效果，见类注释第二节；
     * 这里选自定义属性是为了能接总开关）。</p>
     *
     * <p>接口签名逐字来自 1.21.11 javap：</p>
     * <pre>
     * public interface SelectItemModelProperty&lt;T&gt; {
     *   T get(ItemStack, ClientLevel, LivingEntity, int, ItemDisplayContext);
     *   Codec&lt;T&gt; valueCodec();
     *   SelectItemModelProperty$Type&lt;? extends SelectItemModelProperty&lt;T&gt;, T&gt; type();
     * }
     * </pre>
     *
     * <p>返回值就是 {@code Axolotl.Variant#getSerializedName()}（{@code StringRepresentable}），
     * 取值域 {@code "lucy" / "wild" / "gold" / "cyan" / "blue"}；
     * 返回 {@code null} 表示「没有品种信息 / 不在白名单内」，
     * {@code SelectItemModel.UnbakedSwitch} 会用 {@code Object2ObjectMap.defaultReturnValue}
     * 把 {@code null} 兜到 {@code select} 的 {@code fallback}（原版桶图标）。</p>
     */
    public static final class VariantProperty implements SelectItemModelProperty<String>
    {
        /** 无参属性用一个单例即可；原版 {@code LocalTime} 之类带参数的属性才是 record。 */
        public static final VariantProperty INSTANCE = new VariantProperty();

        /** 无参属性的 codec —— {@code MapCodec.unit(...)} 正好对应「没有字段要解析」。 */
        private final MapCodec<VariantProperty> codec = MapCodec.unit(this);

        /**
         * 交给 {@code SelectItemModelProperties.ID_MAPPER} 的那对 codec。
         *
         * <p>{@code Type.create(属性 codec, 值 codec)} 里第二个参数决定
         * {@code cases[].when} 的写法；这里用 {@code Codec.STRING}，
         * 所以模型定义里写的是 {@code "when": "lucy"} 这种纯字符串，
         * 与从 {@code ComponentContents} 衍生出的形状一致。</p>
         */
        public static final SelectItemModelProperty.Type<VariantProperty, String> TYPE =
                SelectItemModelProperty.Type.create(INSTANCE.codec, Codec.STRING);

        private VariantProperty()
        {
        }

        @Override
        public String get(ItemStack stack, ClientLevel level, LivingEntity entity, int seed, ItemDisplayContext context)
        {
            // 总开关关闭 → 恒返回 null，派发落到 select 的 fallback = 原版桶图标
            if (isEnabled() == false)
            {
                return null;
            }

            Axolotl.Variant variant = stack.get(DataComponents.AXOLOTL_VARIANT);

            // 没有品种组件（空桶 / 命令造出来的怪桶）也退回原版桶
            if (variant == null)
            {
                return null;
            }

            // 原版枚举只有 5 个 id（javap 依据见 VANILLA_VARIANT_COUNT 的注释），
            // 把 id ≥ 5 的值挡回 fallback = 原版桶图标，而不是画一张与实体不符的贴图
            if (variant.getId() >= VANILLA_VARIANT_COUNT)
            {
                return null;
            }

            return variant.getSerializedName();
        }

        @Override
        public SelectItemModelProperty.Type<VariantProperty, String> type()
        {
            return TYPE;
        }

        @Override
        public Codec<String> valueCodec()
        {
            return Codec.STRING;
        }
    }

    /**
     * 「幼年」<b>布尔条件</b>属性 —— 与 {@code BabyProperty} 等效。
     *
     * <p>1.21.11 的等价写法里，这个类是
     * {@code record BabyProperty() implements ConditionalItemModelProperty}，
     * 函数体只有两行：</p>
     * <pre>
     * CompoundTag tag = stack.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag();
     * return tag.getInt("Age").orElse(0) &lt; 0;
     * </pre>
     *
     * <p>接口签名逐字来自 1.21.11 javap：</p>
     * <pre>
     * public interface ItemModelPropertyTest {
     *   boolean get(ItemStack, ClientLevel, LivingEntity, int, ItemDisplayContext);
     * }
     * public interface ConditionalItemModelProperty extends ItemModelPropertyTest {
     *   MapCodec&lt;? extends ConditionalItemModelProperty&gt; type();
     * }
     * </pre>
     *
     * <p><b>判定「幼年」的确切方式</b>：数据组件 {@code BUCKET_ENTITY_DATA}
     * （{@code DataComponents.BUCKET_ENTITY_DATA}，类型 {@code CustomData}）
     * 的 NBT 键 {@code "Age"}，判定写成 {@code Age < 0}
     * —— 与既有口径等价，取值细节见 {@link #isBabyBucket}。</p>
     *
     * <p>为什么读 NBT 而不是组件：1.21.11 的 {@code Axolotl.saveToBucketTag} 只往物品上写两个组件 ——
     * {@code AXOLOTL_VARIANT} 与 {@code BUCKET_ENTITY_DATA}，<b>年龄没有独立组件</b>，
     * 只能按 {@code Axolotl.loadFromBucketTag} 的同一套规则读
     * {@code BUCKET_ENTITY_DATA} 里的 {@code "Age"}：{@code Age < 0} 即幼年
     * （原版读回时是 {@code getIntOr("Age", 0)}，默认 0 = 成年；幼年个体存负数）。</p>
     */
    public static final class BabyProperty implements ConditionalItemModelProperty
    {
        public static final BabyProperty INSTANCE = new BabyProperty();

        private final MapCodec<BabyProperty> codec = MapCodec.unit(this);

        private BabyProperty()
        {
        }

        @Override
        public boolean get(ItemStack stack, ClientLevel level, LivingEntity entity, int seed, ItemDisplayContext context)
        {
            if (isEnabled() == false || showBaby() == false)
            {
                return false;
            }

            return isBabyBucket(stack);
        }

        @Override
        public MapCodec<? extends ConditionalItemModelProperty> type()
        {
            return this.codec;
        }
    }

    /**
     * 【兼容保留】旧版「品种」数值属性 —— 返回 {@code 品种 id * 0.01}（0.00 ~ 0.12）。
     *
     * <p>只服务于「被旧结构 {@code range_dispatch} 资源包覆盖」的退化场景，
     * 见 {@link #registerProperties}。语义与改造前相同。</p>
     */
    public static final class LegacyVariantProperty implements RangeSelectItemModelProperty
    {
        public static final LegacyVariantProperty INSTANCE = new LegacyVariantProperty();

        private final MapCodec<LegacyVariantProperty> codec = MapCodec.unit(this);

        private LegacyVariantProperty()
        {
        }

        @Override
        public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed)
        {
            if (isEnabled() == false)
            {
                return 0.0F;
            }

            Axolotl.Variant variant = stack.get(DataComponents.AXOLOTL_VARIANT);

            if (variant == null)
            {
                return 0.0F;
            }

            if (variant.getId() >= VANILLA_VARIANT_COUNT)
            {
                return 0.0F;
            }

            return variant.getId() * VARIANT_STEP;
        }

        @Override
        public MapCodec<? extends RangeSelectItemModelProperty> type()
        {
            return this.codec;
        }
    }

    /**
     * 【兼容保留】旧版「幼年」数值属性 —— 返回 0（成年）/ 1（幼年）。
     *
     * <p>只服务于「被旧结构 {@code range_dispatch} 资源包覆盖」的退化场景
     * （旧结构里唯一的 threshold 就是 {@code 1.0}）。</p>
     */
    public static final class LegacyBabyProperty implements RangeSelectItemModelProperty
    {
        /** 幼年时返回的值，同时也是旧结构里唯一的 threshold。 */
        public static final float BABY_VALUE = 1.0F;

        public static final LegacyBabyProperty INSTANCE = new LegacyBabyProperty();

        private final MapCodec<LegacyBabyProperty> codec = MapCodec.unit(this);

        private LegacyBabyProperty()
        {
        }

        @Override
        public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed)
        {
            if (isEnabled() == false || showBaby() == false)
            {
                return 0.0F;
            }

            return isBabyBucket(stack) ? BABY_VALUE : 0.0F;
        }

        @Override
        public MapCodec<? extends RangeSelectItemModelProperty> type()
        {
            return this.codec;
        }
    }

    /**
     * 从这个桶的 {@code BUCKET_ENTITY_DATA} 里读 {@code "Age"}，判断是不是幼年。
     *
     * <p>与 1.21.11 的等价写法（{@code BabyProperty.get}）
     * <b>取值路径与判定等价</b>：</p>
     * <pre>
     * 等价写法：stack.getOrDefault(BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag().getInt("Age").orElse(0) &lt; 0
     * 本模组：stack.get(BUCKET_ENTITY_DATA) → data.copyTag() → tag.getIntOr("Age", 0) &lt; 0
     * </pre>
     * <p>等价写法走 {@code getOrDefault(..., CustomData.EMPTY)}，所以「组件不存在」时
     * 等价于空 NBT ⇒ {@code getInt} 取默认 0 ⇒ 成年；本模组提前判 {@code null}
     * 直接返回 {@code false}（成年），结果相同。</p>
     *
     * <p>其余依据：</p>
     * <ol>
     *   <li><b>写入侧</b>（{@code javap -c -p net.minecraft.world.entity.animal.axolotl.Axolotl}）：
     *       {@code saveToBucketTag(ItemStack)} 先调
     *       {@code Bucketable.saveDefaultDataToBucketTag(mob, stack)}
     *       （那一份只写 {@code NoAI/Silent/NoGravity/Glowing/Invulnerable/Health}，
     *       <b>没有 Age</b>），随后
     *       {@code CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, consumer)}
     *       才是写年龄的地方，其 lambda 的字节码就是
     *       {@code compoundTag.putInt("Age", this.getAge());}。
     *       ⇒ 年龄<b>只</b>在数据组件 {@code BUCKET_ENTITY_DATA} 的 {@code Age} 键里，
     *       而且数值就是实体的 {@code getAge()}。</li>
     *   <li><b>判定</b>：{@code AgeableMob.getAge()} 对幼年个体是<b>负数</b>
     *       （原版 {@code isBaby()} 就是 {@code getAge() < 0}），
     *       而 {@code loadFromBucketTag} 用的是
     *       {@code tag.getIntOr("Age", 0)}（默认 0 = 成年）。
     *       ⇒ 这里同样取 {@code getIntOr("Age", 0)}，<b>&lt; 0 即幼年</b>，
     *       与读回路径逐字对应（写进去多少就读出来多少，不会出现
     *       「放出来是幼年、图标却是成年」这种不对称）。</li>
     *   <li>为什么用 {@code getIntOr} 而不是 {@code getInt(...).orElse(0)}：
     *       {@code CompoundTag.getIntOr(name, def)} 的字节码是
     *       「{@code tags.get(name) instanceof NumericTag} → {@code intValue()}，
     *       否则返回默认值」，对 {@code ByteTag/ShortTag/LongTag/FloatTag} 一律宽容；
     *       而 NBT 在存档 / 网络往返（{@code CustomData.CODEC} 与
     *       {@code CustomData.STREAM_CODEC}）之后数值标签的具体子类型<b>不保证</b>与写入时一致。
     *       走 {@code getIntOr} 就不会因为「-24000 变成了别的 NumericTag 子类」而读不到。</li>
     * </ol>
     */
    private static boolean isBabyBucket(ItemStack stack)
    {
        CustomData data = stack.get(DataComponents.BUCKET_ENTITY_DATA);

        if (data == null || data.isEmpty())
        {
            // 空桶 / 命令造出来的怪桶：没有实体数据 ⇒ 按成年处理（与 getIntOr 的默认 0 一致）
            return false;
        }

        CompoundTag tag = data.copyTag();

        // 与 Axolotl.loadFromBucketTag 的 getIntOr("Age", 0) 逐字对应：默认 0 = 成年
        return tag.getIntOr(AGE_KEY, ADULT_AGE) < 0;
    }

    /** 实体数据里的年龄键名（对应原版 {@code BabyProperty} 里的 {@code private static final String NBT_AGE = "Age"}）。 */
    private static final String AGE_KEY = "Age";

    /** {@code Axolotl.loadFromBucketTag} 里 {@code getIntOr("Age", 0)} 的默认值 —— 0 表示成年。 */
    private static final int ADULT_AGE = 0;
}
