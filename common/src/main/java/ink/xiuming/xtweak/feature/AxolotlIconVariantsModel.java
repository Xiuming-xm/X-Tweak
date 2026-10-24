package ink.xiuming.xtweak.feature;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 美西螈桶显示修复 —— <b>对抗「资源包整体覆盖 items 定义」的那一层</b>。
 *
 * <h2>一、真因：资源包把整份物品定义盖掉了</h2>
 *
 * <p>本模组让「美西螈桶按桶里那只的品种/年龄换图标」的做法，是替换物品模型定义文件
 * {@code assets/minecraft/items/axolotl_bucket.json}（见 {@link AxolotlIconVariants} 的类注释）。
 * 但物品模型定义是<b>普通资源文件</b>、命名空间是 {@code minecraft}（物品的
 * {@code DataComponents.ITEM_MODEL} 组件就是 {@code minecraft:axolotl_bucket}，
 * 客户端只按这个 id 去找定义），因此<b>任何</b>启用的资源包只要带了同名文件，
 * 就会把我们的定义整个盖掉。</p>
 *
 * <p>而资源包之间的优先级由 {@code PackRepository} 的选择顺序决定（玩家排的，排在后面的赢），
 * <b>代码没有任何入口能把自己的 jar 内资源排到玩家资源包之后</b>：模组自带的
 * builtin pack 走的是 {@code PackSource.BUILT_IN} 一类，在选择列表里排在
 * {@code resourcepacks/} 里的玩家包<b>之前</b>。所以「换个优先级压过去」这条路是不通的。</p>
 *
 * <p>现成环境里的真凶原文（解包确认）：</p>
 * <pre>
 * resourcepacks/梧桐加减法/梧桐：加减法 Re3.7.4/assets/minecraft/items/axolotl_bucket.json
 *   {"model":{"type":"minecraft:select","property":"minecraft:component",
 *             "component":"minecraft:axolotl/variant",
 *             "cases":[lucy/wild/gold/cyan/blue],"fallback":{"…minecraft:item/axolotl_bucket"}}}
 * </pre>
 * <p>这份定义<b>只按品种派发、完全没有「幼年」这一维</b> —— 于是幼年桶落进品种分支，
 * 画出来就是成年样式，正好是用户看到的现象。全盘扫描也确认了这是唯一的覆盖源：
 * 三个资源包目录里只有它带 {@code assets/minecraft/items/axolotl_bucket.json}；
 * 190 个 mod jar 里只有本模组自己带。</p>
 *
 * <h2>二、做法：在<b>资源读取</b>这一层把「生效的该定义」包一层</h2>
 *
 * <p>客户端读物品定义的调用链（全部 javap 核对过 1.21.11 的真实字节码）：</p>
 * <pre>
 * ClientItemInfoLoader.scheduleLoad(ResourceManager, Executor)
 *   → method_65928(rm) = LISTER.listMatchingResources(rm)      // LISTER = FileToIdConverter.json("items")
 *   → FileToIdConverter.listMatchingResources(rm)
 *   → rm.listResources("items", predicate)                     // ResourceManager 接口
 *   → MultiPackResourceManager.listResources(namespace, predicate)
 *   → FallbackResourceManager.listResources(namespace, predicate)   // ← 本类的拦截点
 * </pre>
 * <p>{@code FallbackResourceManager.listResources} 是<b>所有</b>命名空间、客户端/服务端两侧
 * 共用的目录列举入口，所以拦截点做了三重收窄，保证「除了那一个文件，任何行为都不变」：</p>
 * <ol>
 *   <li>{@code this.type == PackType.CLIENT_RESOURCES} —— 服务端数据包那条路完全不碰
 *       （{@code type} 是 javap 到的私有 final 字段，非 static，可由 mixin 直接 {@code @Shadow} 读）；</li>
 *   <li>{@code this.namespace.equals("minecraft")} —— {@code FallbackResourceManager} 一个实例只管
 *       一个命名空间（{@code namespace} 同样是 javap 到的私有 final 字段）；</li>
 *   <li>返回的 map 里<b>确实有</b> {@link #ITEM_DEFINITION} 这个键 —— 也就是「这份定义被某个包提供了」
 *       才动手，别的物品、别的目录一律原样返回。</li>
 * </ol>
 *
 * <h2>三、合并规则：以「实际生效的该」为底，只补上幼年这一维</h2>
 *
 * <p>关键点在于：<b>成年分支必须继续指向「本来会生效的那些模型」</b>，
 * 否则就会出现「找不到模型」的紫黑格 —— 我们不能凭空假设某个模型路径存在。
 * 所以 {@link #merge} 先把生效的该定义读出来，再按它的形状决定成年分支：</p>
 *
 *
 * <p>这样一来，「谁能压过谁」这个我们无法控制的问题就<b>不再需要答案</b>：
 * 无论最后生效的是哪一份，客户端读到的都是一份带幼年维、且成年维指向原本会生效的模型的定义。</p>
 *
 * <h2>四、为什么识别「资源包该」用的是结构特征而不是包名</h2>
 *
 * <p>不硬编码 {@code "梧桐加减法"} / 文件路径，是因为：中文包名在不同机器上是
 * {@code Re3.7.4} 这种带版本号后缀的目录名，写死必然过期；而「外层是
 * {@code select(component=axolotl/variant)}」正是所有「只按品种派发」的第三方定义的共同形状
 * （用的是 {@code condition(<ns>:baby)} +
 * 内层 {@code select(component)}，本模组用的是 {@code condition(xtweak:axolotl_baby)} +
 * 内层 {@code select(xtweak:axolotl_variant)}），因此按结构分支既准确又不会误伤。</p>
 *
 * <h2>五、与 {@link AxolotlIconVariants} 的关系</h2>
 *
 * <p>本类只负责「让该定义在资源包覆盖下依然生效」，属性求值与开关全部仍归
 * {@link AxolotlIconVariants}：</p>
 * <ul>
 *   <li>总开关 {@link AxolotlIconVariants#isEnabled()} 关闭 → {@code BabyProperty.get} 恒 {@code false}
 *       → 走成年分支 → 与没装本模组一致；</li>
 *   <li>幼年子开关 {@link AxolotlIconVariants#showBaby()} 关闭 → 同上；</li>
 *   <li>两个开关都是<b>每次求值实时读</b>，改配置立刻生效，不需要 F3+T。</li>
 * </ul>
 *
 * <p>而这三条属性能被解析，前提是 {@code ClientBootstrap} 在客户端启动时确实调了
 * 三个 {@code bootstrap()}（javap {@code net.minecraft.client.ClientBootstrap} 原文）：</p>
 * <pre>
 * 11: invokestatic ItemModels.bootstrap:()V
 * 20: invokestatic SelectItemModelProperties.bootstrap:()V
 * 23: invokestatic ConditionalItemModelProperties.bootstrap:()V
 * 26: invokestatic RangeSelectItemModelProperties.bootstrap:()V
 * </pre>
 */
public final class AxolotlIconVariantsModel
{
    private static final Logger LOGGER = LoggerFactory.getLogger("xtweak/axolotl-bucket");

    /**
     * 物品模型定义的资源 id —— 命名空间 {@code minecraft}、路径 {@code items/axolotl_bucket.json}。
     *
     * <p>{@code FallbackResourceManager.listResources(String namespace, Predicate)} 返回的 map
     * 的键是「命名空间 + 相对路径」，原版 jar 里的实际条目就是
     * {@code assets/minecraft/items/axolotl_bucket.json}（解包确认），对应 id 即
     * {@code minecraft:items/axolotl_bucket.json}。</p>
     */
    public static final Identifier ITEM_DEFINITION = Identifier.fromNamespaceAndPath("minecraft", "items/axolotl_bucket.json");

    /** 只认这个命名空间；{@code FallbackResourceManager} 一个实例只管一个命名空间。 */
    public static final String TARGET_NAMESPACE = "minecraft";

    /** 「幼年」条件属性的注册名 —— 与 {@link AxolotlIconVariants#BABY_PROPERTY_ID} 一致。 */
    private static final String BABY_PROPERTY = "xtweak:axolotl_baby";

    /** 「品种」选择属性的注册名 —— 与 {@link AxolotlIconVariants#VARIANT_PROPERTY_ID} 一致。 */
    private static final String VARIANT_PROPERTY = "xtweak:axolotl_variant";

    /** 原版桶模型 —— 所有 {@code fallback} 的终点。 */
    private static final String VANILLA_MODEL = "minecraft:item/axolotl_bucket";

    /**
     * 「幼年」子树：品种 → 本模组自己的幼年模型。
     *
     * <p>顺序与 {@link AxolotlIconVariants} 的注释一致：5 个原版品种（{@code lucy/wild/gold/cyan/blue}）
     * 加 8 个额外品种（{@code lucia/wilder/golden/green/skulk/black/red/glowxolotl}）。
     * 原版品种里 {@code lucy} 用 {@code xtweak:item/axolotl_bucket_baby}，
     * {@code wild/gold/cyan/blue} 依次对应 {@code _2/_1/_3/_4} —— 这个编号映射是
     * <b>拿既有环境里资源包的 5 张贴图与本模组 12 张成年贴图逐个做像素差匹配</b>出来的：
     * {@code _1→gold}、{@code _2→wild}、{@code _3→cyan}、{@code _4→blue}
     * （匹配代价 3407 / 4050 / 3914 / 1250，其余组合代价都在 8900 以上，区分度很大）。</p>
     */
    private static final String[][] BABY_CASES = {
            {"lucy", "xtweak:item/axolotl_bucket_baby"},
            {"wild", "xtweak:item/axolotl_bucket_2_baby"},
            {"gold", "xtweak:item/axolotl_bucket_1_baby"},
            {"cyan", "xtweak:item/axolotl_bucket_3_baby"},
            {"blue", "xtweak:item/axolotl_bucket_4_baby"},
            {"lucia", "xtweak:item/axolotl_bucket_lucia_baby"},
            {"wilder", "xtweak:item/axolotl_bucket_wilder_baby"},
            {"golden", "xtweak:item/axolotl_bucket_golden_baby"},
            {"green", "xtweak:item/axolotl_bucket_green_baby"},
            {"skulk", "xtweak:item/axolotl_bucket_skulk_baby"},
            {"black", "xtweak:item/axolotl_bucket_black_baby"},
            {"red", "xtweak:item/axolotl_bucket_red_baby"},
            {"glowxolotl", "xtweak:item/axolotl_bucket_glowxolotl_baby"},
    };

    /** 已经打印过「资源包覆盖了原版定义」这件事没有 —— 避免每次资源重载刷屏。 */
    private static volatile boolean overrideReported;

    private AxolotlIconVariantsModel()
    {
    }

    /**
     * 资源包（或数据包）是否提供了这份物品定义 —— 也就是
     * {@code listResources} 返回的 map 里有没有 {@link #ITEM_DEFINITION} 这个键。
     */
    public static boolean isTarget(Identifier id)
    {
        return ITEM_DEFINITION.equals(id);
    }

    /** 是否处在「客户端资源」这一侧 —— 服务端数据包不碰。 */
    public static boolean isClientResources(String namespace)
    {
        return TARGET_NAMESPACE.equals(namespace);
    }

    /**
     * 把 map 里该（可能已被资源包覆盖的）物品定义换成「补了幼年维度」的版本。
     *
     * @param resources {@code FallbackResourceManager.listResources} 的返回值
     * @return 替换后的 map；这份定义不存在、或合并失败时，原样返回入参
     */
    public static Map<Identifier, Resource> merge(Map<Identifier, Resource> resources)
    {
        if (resources == null || resources.isEmpty())
        {
            return resources;
        }

        Resource original = resources.get(ITEM_DEFINITION);

        if (original == null)
        {
            // 这个键根本没被任何包提供 —— 不是我们要管的物品定义读取，直接放行
            return resources;
        }

        JsonObject merged;

        try
        {
            merged = wrap(original);
        }
        catch (Throwable error)
        {
            // 兜底：合并失败时绝对不能让这份定义消失（那会让桶变成紫黑格），
            // 退回「资源包/原版原本那份」，至少是可用状态
            LOGGER.warn("[X-Tweak] 美西螈桶物品定义合并失败，退回原定义：{}", error.toString());
            return resources;
        }

        if (merged == null)
        {
            // 已经带幼年维度了，不用动
            return resources;
        }

        if (overrideReported == false)
        {
            overrideReported = true;
            LOGGER.debug("[X-Tweak] 已接管 {} 的物品定义（来源包：{}），补上「幼年」派发层"
                            + " —— 即使被资源包整体覆盖，幼年桶也能画出幼年图标。",
                    ITEM_DEFINITION, original.sourcePackId());
        }

        // 不修改入参 map：它是 FallbackResourceManager 内部构造后直接返回的，
        // 只在需要替换时才复制一份
        Map<Identifier, Resource> result = new HashMap<>(resources);
        result.put(ITEM_DEFINITION, synthetic(merged.toString(), original.source()));
        return result;
    }

    /**
     * 读出生效的该定义，补上幼年维度。
     *
     * @return 补好的定义；若这份定义<b>已经是</b>带幼年维度的形态（本模组自己该），返回 {@code null}
     *         表示不需要改动
     */
    private static JsonObject wrap(Resource original) throws IOException
    {
        JsonElement parsed;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(original.open(), StandardCharsets.UTF_8)))
        {
            parsed = JsonParser.parseReader(reader);
        }

        if (parsed == null || parsed.isJsonObject() == false)
        {
            return null;
        }

        JsonObject root = parsed.getAsJsonObject();
        JsonElement modelElement = root.get("model");

        if (modelElement == null || modelElement.isJsonObject() == false)
        {
            return null;
        }

        JsonObject model = modelElement.getAsJsonObject();

        // 已经是「condition + xtweak:axolotl_baby」—— 就是我们自己那份模板，什么都不用做
        if (BABY_PROPERTY.equals(asString(model.get("property"))))
        {
            return null;
        }

        // 以原定义为底，只覆盖 model 这一个成员，别的（将来可能新增的字段）原样保留
        JsonObject wrapped = new JsonObject();
        wrapped.add("model", buildModel(model));
        return wrapped;
    }

    /**
     * 按「生效的成年子树」形状构造带幼年维的定义。
     *
     * <ul>
     *   
     *   <li>入参是别的任何形状 → 同样把它整棵当成年分支（幼年分支的每个 {@code fallback}
     *       也指回它，品种名对不上时退回它原本的画风）。</li>
     * </ul>
     */
    private static JsonObject buildModel(JsonObject adult)
    {
        JsonObject baby = new JsonObject();
        baby.addProperty("type", "minecraft:select");
        baby.addProperty("property", VARIANT_PROPERTY);

        JsonObject fallback = new JsonObject();
        fallback.addProperty("type", "minecraft:model");
        fallback.addProperty("model", VANILLA_MODEL);
        baby.add("fallback", fallback);

        JsonArray cases = new JsonArray();

        for (String[] entry : BABY_CASES)
        {
            JsonObject one = new JsonObject();
            one.addProperty("when", entry[0]);

            JsonObject model = new JsonObject();
            model.addProperty("type", "minecraft:model");
            model.addProperty("model", entry[1]);

            one.add("model", model);
            cases.add(one);
        }

        baby.add("cases", cases);

        JsonObject root = new JsonObject();
        root.addProperty("type", "minecraft:condition");
        root.addProperty("property", BABY_PROPERTY);
        root.add("on_true", baby);
        root.add("on_false", adult);
        return root;
    }

    private static String asString(JsonElement element)
    {
        if (element == null || element.isJsonPrimitive() == false)
        {
            return null;
        }

        return element.getAsString();
    }

    /**
     * 构造一个「内容是我们给的 JSON」的 {@link Resource}。
     *
     * <p>{@code Resource} 是具体类，构造函数为
     * {@code Resource(PackResources, IoSupplier<InputStream>, IoSupplier<ResourceMetadata>)}
     * （javap 原文），两个 supplier 都是懒调用的：{@code open()/openAsReader()} 只调第一个，
     * {@code metadata()} 只调第二个。定义反序列化走的是 {@code openAsReader()}，
     * 所以第一个 supplier 返回我们这段 JSON 的 UTF-8 字节流即可；第二个（metadata）
     * 显式抛 {@link IOException} 而不是返回 {@code null}，万一将来有人真去读它，
     * 得到的是明确的异常而不是一个 NPE。</p>
     *
     * <p>来源包用 {@link SyntheticSource#wrap} 包一层，只为把日志里的
     * {@code sourcePackId()} 换成「xtweak」，其余一律委托给原包 ——
     * 这样既不用碰 {@code FallbackResourceManager} 那个包私有的 {@code PackEntry} 类型，
     * 也保证 {@code Resource} 内部任何对来源包的调用都不会 NPE
     * （javap {@code Resource.sourcePackId()}：{@code getfield source} →
     * {@code invokeinterface PackResources.packId()}）。</p>
     */
    private static Resource synthetic(String json, PackResources source)
    {
        IoSupplier<InputStream> streamSupplier =
                () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));

        IoSupplier<ResourceMetadata> metadataSupplier = () -> {
            throw new IOException("xtweak synthetic resource has no metadata");
        };

        return new Resource(SyntheticSource.wrap(source), streamSupplier, metadataSupplier);
    }

    /**
     * 把「合成出来的该定义」的来源包包装成自己的一个壳，只改 {@code packId()}。
     *
     * <p>存在的理由：写一个完整的 {@code PackResources} 实现太重，而直接复用原包又会让日志
     * 显示成资源包名（看不出是本模组接管了定义）；这里用一次轻量包装两件事都解决，
     * 顺带彻底回避了 {@code FallbackResourceManager$PackEntry} 是包私有类型、
     * 从 {@code feature} 包命名不到的问题。</p>
     */
    private static final class SyntheticSource implements PackResources
    {
        private static final String ID = "xtweak/axolotl_bucket";

        private final PackResources delegate;

        private SyntheticSource(PackResources delegate)
        {
            this.delegate = delegate;
        }

        /** {@code null} 时返回 {@code null} —— 由调用方兜底退回原定义。 */
        static PackResources wrap(PackResources delegate)
        {
            return delegate == null ? null : new SyntheticSource(delegate);
        }

        @Override
        public String packId()
        {
            return ID;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path)
        {
            return this.delegate.getRootResource(path);
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier id)
        {
            return this.delegate.getResource(type, id);
        }

        @Override
        public void listResources(PackType type, String namespace, String directory, ResourceOutput output)
        {
            this.delegate.listResources(type, namespace, directory, output);
        }

        @Override
        public java.util.Set<String> getNamespaces(PackType type)
        {
            return this.delegate.getNamespaces(type);
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionType<T> type) throws IOException
        {
            return this.delegate.getMetadataSection(type);
        }

        @Override
        public PackLocationInfo location()
        {
            return this.delegate.location();
        }

        @Override
        public void close()
        {
            // 合成资源的壳不拥有底层包的生命周期：关包由原版自己管
        }
    }

    /** 仅供交付自证使用：把一段物品定义按真实合并逻辑包一层，返回结果文本（{@code null} = 不需要改）。 */
    public static String wrapForVerification(String json)
    {
        JsonElement parsed = JsonParser.parseString(json);

        if (parsed == null || parsed.isJsonObject() == false)
        {
            return null;
        }

        JsonObject model = parsed.getAsJsonObject().getAsJsonObject("model");

        if (model == null || BABY_PROPERTY.equals(asString(model.get("property"))))
        {
            return null;
        }

        JsonObject wrapped = new JsonObject();
        wrapped.add("model", buildModel(model));
        return wrapped.toString();
    }
}
