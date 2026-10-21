package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 盔甲透明度（需求 #22）—— 逻辑层。
 *
 * <h2>要做什么</h2>
 *
 * <p>纯客户端地把<b>本地看到的</b>盔甲整体变半透明，并且<b>逐部位 × 自己 / 他人</b>地调
 * —— 矩阵的两条轴是：</p>
 *
 *
 * <p>全部 12 个值都是 0~100%，默认都是 100（= 原版完全不透明、0 = 隐藏）。
 * 这 12 个值分成<b>两套彼此独立的数值</b>，由
 * {@link PersonalConfig.ArmorSeeThrough#TYPE 类型}（{@code armorSeeThroughType}）
 * 决定当前显示 / 生效哪一套（需求 #3，与「全向移动」的类型切换一致）：</p>
 *
 * <ul>
 *   <li><b>全套</b>（{@code full}，默认）—— 只用上面那两个总档（{@code SELF} / {@code OTHERS}），
 *       整套盔甲共用一个值；逐部位 10 项在界面上隐藏；</li>
 *   <li><b>单独</b>（{@code per_piece}）—— 只用下面那 10 个逐部位值，两个总档在界面上隐藏。</li>
 * </ul>
 *
 * <p><b>两套数值互不影响</b>：切换类型不写任何配置项，选到哪一套就只用哪一套
 * （见 {@link #percentOf(boolean, Piece)}）。总开关是
 * {@link XTweakConfigs.Features#ARMOR_TRANSPARENCY}（默认关）。</p>
 *
 * <h2>「逐部位」是怎么接到渲染层的（javap 核实，含一处必须改路线的地方）</h2>
 *
 * <p>需求原文希望「在 {@code renderLayers} 的 HEAD 里同时解析部位」，
 * 并且优先找 {@code EquipmentSlot} 参数。javap 的结论是：<b>那个参数不存在</b>，
 * 必须换一条路取部位。</p>
 *
 * <ol>
 *   <li>{@code javap -p EquipmentLayerRenderer}（1.21.11 官方映射）只有两个 {@code renderLayers}：
 *       <pre>
 * public &lt;S&gt; void renderLayers(EquipmentClientInfo$LayerType, ResourceKey&lt;EquipmentAsset&gt;,
 *        Model&lt;? super S&gt;, S, ItemStack, PoseStack, SubmitNodeCollector, int, int);
 * public &lt;S&gt; void renderLayers(EquipmentClientInfo$LayerType, ResourceKey&lt;EquipmentAsset&gt;,
 *        Model&lt;? super S&gt;, S, ItemStack, PoseStack, SubmitNodeCollector, int, Identifier, int, int);
 *       </pre>
 *       <b>两个重载都没有 {@code EquipmentSlot}</b> —— 11 个参数里唯一与部位沾边的是第 1 个
 *       {@code EquipmentClientInfo$LayerType}。</li>
 *   <li>{@code javap -p EquipmentClientInfo$LayerType} 的常量是
 *       {@code HUMANOID / HUMANOID_LEGGINGS / WINGS / WOLF_BODY / HORSE_BODY / LLAMA_BODY /
 *       PIG_SADDLE / STRIDER_SADDLE / CAMEL_SADDLE / …}。
 *       <b>人类盔甲四件里，头盔 / 胸甲 / 靴子共用同一个 {@code HUMANOID}</b>
 *       （只有护腿是 {@code HUMANOID_LEGGINGS}），所以 {@code LayerType}
 *       <b>区分不出 head / chest / feet</b>，最多能把{wings}（鞘翅）与坐骑铠分出来。</li>
 *   <li>{@code javap -c HumanoidArmorLayer}：{@code EquipmentSlot} 只存在于
 *       {@code renderArmorPiece(PoseStack, SubmitNodeCollector, ItemStack, EquipmentSlot, int, S)}
 *       这一层，它<b>并没有往下传 slot</b>（偏移 89 那条
 *       {@code renderLayers(...II)V} 的实参里没有 slot）。所以 slot 在
 *       {@code renderLayers} 里已经丢了。</li>
 * </ol>
 *
 * <p>于是部位改从 <b>{@code ItemStack} 上的 {@code DataComponents.EQUIPPABLE}</b> 取
 * —— javap 证据：{@code WingsLayer} / {@code SimpleEquipmentLayer} / {@code WolfArmorLayer} /
 * {@code LlamaDecorLayer} 在调用 {@code renderLayers} 之前同样都是
 * {@code getstatic DataComponents.EQUIPPABLE; checkcast Equippable; invokevirtual assetId()}
 * 这样取装备信息的。{@code Equippable} 是 record，{@code javap -p net.minecraft.world.item.equipment.Equippable}
 * 显示它有 {@code public EquipmentSlot slot()} 与 {@code public Optional&lt;ResourceKey&lt;EquipmentAsset&gt;&gt; assetId()}。</p>
 *
 * <p>鞘翅再单独一步：{@code WingsLayer} 穿的是 {@code LayerType.WINGS}，而鞘翅的
 * {@code Equippable.slot()} 是 {@code CHEST}（javap {@code WingsLayer}：
 * {@code getstatic LayerType.WINGS} 与 {@code Equippable.assetId()} 同行）。
 * 所以判定顺序是「先 {@code DataComponents.GLIDER}（javap
 * {@code DataComponents} 里有 {@code GLIDER:Lnet/minecraft/core/component/DataComponentType<Unit>}，
 * 这是「能滑翔 = 鞘翅」的官方标记）→ 再 {@code Equippable.slot()}」，
 * 保证鞘翅不会被算进「胸甲」那一档。</p>
 *
 * <p><b>拿不到部位时不猜</b>：{@code LayerType} 是鞍 / 狼铠 / 马铠 / 羊驼装饰这类
 * 「不在矩阵里」的装备，或者 {@code ItemStack} 上没有 {@code EQUIPPABLE}
 * （理论上不会发生，但保留兜底）时，{@link Piece#UNKNOWN} 直接退回到
 * {@code SELF} / {@code OTHERS} 那两个总档，既不会漏掉透明，也不会把马铠错算成胸甲。</p>
 *
 * <h2>关于「透明度」这个叫法的由来（核对结论）</h2>
 *
 * <p><b>结论：「修改盔甲透明度」这个名字是误导 —— 1.21.11 上按这套做出来的不是透明度，
 * 而是逐部位的「隐藏 / 显示」。</b>理由是配置层根本没有承载比例值的地方：</p>
 *
 * <ol>
 *   <li>相关配置类里的字段只有 {@code head/chest/legs/feet} 这几个部位开关、
 *       {@code elytra/shield/hat}，以及 {@code showInCombat/showNameTag/forceElytraWhenFlying}
 *       —— 全部是 {@code boolean}，<b>整个配置类里没有一个数值字段</b>。</li>
 *   <li>GUI 里每个部位只有 3 个勾选框（甲本体 / 纹饰 / 光效），
 *       <b>没有任何滑块 / 百分比控件</b>。</li>
 *   <li>另有「战斗时自动关透明 / 淡出时长」这类死代码残留（字段还在、也还在算淡出进度），
 *       但<b>没有任何调用方消费这个 alpha</b>。这些字段是早年淡入淡出用的，
 *       功能删了、字段留下了 —— 也印证「透明度」是历史名称而不是当前行为。</li>
 * </ol>
 *
 * <h2>本实现的做法</h2>
 *
 * <p>本文件按「逐部位 × 自己 / 他人」的矩阵实现，三段提交（本体 / 光效 / 纹饰）
 * 共用同一套判定：</p>
 *
 * <ul>
 *   <li>把 {@code RenderTypes.armorCutoutNoCull} 换成
 *       {@code RenderTypes.armorTranslucent}；</li>
 *   <li>只改顶点色高 8 位（alpha），RGB 不动；</li>
 *   <li>盔甲纹饰同样换成 translucent 版并丢掉 decal
 *       —— 两者在「trim 丢 {@code EQUAL_DEPTH_TEST}」这一点上是同一处理；</li>
 * </ul>
 *
 * <p>旧版 {@code ArmorConfig.ArmorPieceConfig} 的数值字段是
 * {@code public byte transparency = 100}（0~100，默认 100），按
 * {@code pieces / trims / glints} 三张 {@code HashMap} <b>逐部位</b>存，
 * 并用 {@code ModConfig.getApplicablePieceTransparency(UUID, HideableEquipment)} <b>逐玩家</b>取。</p>
 *
 * <p>所以与{@link PersonalConfig.ArmorSeeThrough SELF/OTHERS} 的关系是：
 * <b>数值语义相同</b>（0~100 整数、默认 100 = 原版不透明、0 = 隐藏），
 * 差别只在其形态是「按部位 + 按玩家」，我们是「按自己 / 他人」。
 * 用户明确要求「不用精确到人，区分自己和别人就行」，所以<b>不引入那套按玩家维度</b>。</p>
 *
 * <p>旧版 1.21.8 之前的 {@code ArmorFeatureRendererMixin}（{@code origin/1.21} 等）走的是更老的
 * {@code renderArmorParts} + 自建 {@code ModRenderLayers.ARMOR_TRANSLUCENT_NO_CULL} 路线；
 * 1.21.11 已经改成「提交节点」模型，那条路不复存在，能用的只有
 * {@code RenderTypes.armorTranslucent}（原版自带），也就是本文件的路线。</p>
 *
 * <h2>1.21.11 上的技术路线</h2>
 *
 * <p>1.21.11（官方映射）里那条链是
 * {@code HumanoidArmorLayer.renderArmorPiece}
 * → {@code EquipmentLayerRenderer.renderLayers(...)}
 * → {@code SubmitNodeCollector.order(int)}
 * → {@code OrderedSubmitNodeCollector.submitModel(Model, Object, PoseStack, RenderType, int light,
 * int overlay, int color, TextureAtlasSprite, int outlineColor, CrumblingOverlay)}
 * —— 与 {@code 某早期版本} 那一版<b>同名一致</b>，只是 yarn 名
 * {@code EquipmentRenderer}/{@code RenderCommandQueue} 在官方映射下叫
 * {@code EquipmentLayerRenderer}/{@code OrderedSubmitNodeCollector}，
 * {@code ColorHelper} 叫 {@code ARGB}，{@code RenderLayer} 叫 {@code RenderType}。</p>
 *
 * <p>于是本功能做两件事，都在 {@code EquipmentLayerRenderer.renderLayers} 的内部调用点上：</p>
 *
 * <ol>
 *   
 *   <li><b>改顶点色 alpha</b>：{@code submitModel} 的 {@code color} 参数（第 7 个参数，
 *       不含接收者时 {@code index = 6}）被原版填成 {@code -1}（不染色）或染色皮革的
 *       {@code 0xAARRGGBB}；把高 8 位换成我们的 alpha 即可。RGB 保留，
 *       所以<b>皮革染色层颜色不变，只是整体变淡</b>。</li>
 * </ol>
 *
 * <h2>「自己」怎么判定</h2>
 *
 * <p>只看 {@link AvatarRenderState#id} —— javap {@code AvatarRenderer.extractRenderState}
 * 偏移 227-232 有一条唯一的 {@code putfield AvatarRenderState.id:I}，值来自
 * {@code Avatar.getId()}（实体网络 id，客户端唯一）。把它与
 * {@code Minecraft.getInstance().player.getId()} 比对即可：
 * <b>相等 = 自己</b>。不要求精确到具体玩家，非玩家的 {@code HumanoidRenderState}
 * （僵尸 / 盔甲架 / 马铠 …）一律算「他人」。</p>
 *
 * <h2>状态怎么传</h2>
 *
 * <p>1.21.11 的 {@code @Inject} / {@code @Redirect} 拿不到「当前正在渲染哪个 render state」
 * 这个局部量（那是 MixinExtras {@code @Local} 的能力，而本工程 common 没有 MixinExtras），
 * 所以在 {@code renderLayers} 的 HEAD 用 {@code @Inject} 把算好的 alpha 存进本类的
 * {@link #currentAlpha}，方法体内的 {@code @Redirect} 再读它。渲染只发生在渲染线程，
 * 且 {@code renderLayers} <b>不会重入</b>（提交是延后的），所以单个静态字段是安全的。</p>
 *
 * <h2>代价（详见 mixin 的类注释）</h2>
 *
 * <p>先把两条管线的真实定义摆出来（{@code javap -c -p net.minecraft.client.renderer.RenderPipelines}，
 * 1.21.11 官方映射，偏移 1343-1383 与 1455-1501）：</p>
 *
 * <pre>
 * pipeline/armor_cutout_no_cull      = ENTITY_SNIPPET + ALPHA_CUTOUT 0.1f + NO_OVERLAY + PER_FACE_LIGHTING + withCull(false)
 * pipeline/armor_decal_cutout_no_cull= 同上 + EQUAL_DEPTH_TEST
 * pipeline/armor_translucent         = ENTITY_SNIPPET + ALPHA_CUTOUT 0.1f + NO_OVERLAY + PER_FACE_LIGHTING + withBlend(TRANSLUCENT) + withCull(false)
 * </pre>
 *
 * <p>也就是说 {@code armor_cutout_no_cull} 与 {@code armor_translucent} 的
 * <b>唯一差别就是多了一次 {@code withBlend(BlendFunction.TRANSLUCENT)}</b>，
 * 其余着色器定义与状态对应。由此得到三条诚实的代价与一条<b>更正</b>：</p>
 *
 * <ul>
 *   
 *   <li><b>（更正，原文写错了）「半透明后不再被受伤红闪染色」是不成立的</b>：
 *       {@code NO_OVERLAY} 这条着色器定义<b>两条管线都有</b>（原版盔甲 cutout 管线同样带它），
 *       换 RenderType 完全没有改变 overlay 行为。原来那句是把「两条管线共有的定义」
 *       误当成「半透明管线独有的代价」，属于过度归因，已删除。
 *       真正会因为半透明而变化的只有下面的批次问题。</li>
 *   <li><b>（新增）批次变化</b>：盔甲从 cutout（不混合、按不透明批次深度写入）挪到
 *       translucent（混合、需要在不透明几何之后按序叠加），与披风 / 鞘翅 / 水之类的
 *       遮挡与叠加顺序可能略有差异；这也是透明渲染固有的代价。</li>
 *   
 * </ul>
 *
 * <p><b>关闭总开关、或与本次部位相关的两个值（部位值 + 总档）都是 100 时</b>：
 * {@link #currentAlpha} 恒为 1，所有注入点都用原参数
 * 原样调用原版方法 —— 不换 RenderType、不改颜色，绘制路径与不装本模组<b>逐像素一致</b>。</p>
 *
 * <h2>「隐藏」（hide）怎么接的</h2>
 *
 * <p>1.21.11 的隐藏是<b>逐部位 × 逐层</b>（7 个部位 × base/glint/trim，共 21 个布尔），
 * 那是一整套「护甲渲染自定义」功能，与本需求 #22「透明度（自己 / 他人分开）」不是一回事，
 * 且需要 {@code gui/**} 里的矩阵式界面（不在本次允许改动的范围内），因此<b>没有沿用</b>。
 * 但「把隐藏接上」这件事在本功能内部是成立的，而且现在是<b>精确</b>的：</p>
 *
 * <ul>
 *   <li>滑块 <b>0</b> 即完全隐藏（{@link #currentAlpha} 为 0）；</li>
 *   <li>由于 {@code ALPHA_CUTOUT 0.1}，<b>0~9% 整段</b>都落在同一个死区里，
 *       所以 {@link #isFullyHidden()} 把 &lt; 0.1 一律当成「隐藏」；</li>
 *   
 * </ul>
 *
 * <p>也就是说：<b>透明度与隐藏共用同一个滑块</b>（0 = 隐藏，10~100 = 线性透明，100 = 原版），
 * 没有额外的「隐藏开关」。那套「只隐藏纹饰 / 只隐藏光效、保留甲本体」的逐层能力我们没有
 * —— 逐层（base / glint / trim）在本功能里<b>一律跟随本部位的值</b>：
 * 换 RenderType、压 alpha、以及「隐藏时不提交」三段都用<b>同一个</b>
 * {@link #currentAlpha()}。这是有意为之：Matrix 是「自己 / 他人 × 5 部位」共 10 个逐部位值，
 * 再乘 3 层会变成 30 个逐层值 + 2 个总档，界面与心智负担都不划算，
 * 而「只要甲本体透明、纹饰保持不透明」这种需求在本需求里没有出现。
 * 因此三段提交各自读的都是<b>该部位自己的</b> alpha，不存在「本体用一种、光效用另一种」。</p>
 *
 * <h2>「部位值」与「自己 / 他人总档」的合成规则（重要）</h2>
 *
 * <p>12 个配置项分成两套<b>彼此独立</b>的数值：{@code SELF} / {@code OTHERS} 是<b>全套</b>那一套
 * （一整套盔甲共用一个值），10 个 {@code *_HEAD/CHEST/LEGS/FEET/ELYTRA} 是<b>单独</b>那一套
 * （每个部位单独调）。当前用哪一套只看
 * {@link PersonalConfig.ArmorSeeThrough#TYPE}：</p>
 *
 * <pre>
 * 类型 == 全套（full）      →  用总档（SELF 或 OTHERS），整套盔甲一个值
 * 类型 == 单独（per_piece） →  用该部位自己的值（每个部位一个值）
 * </pre>
 *
 * <p><b>两套之间没有任何继承 / 回退关系</b>：这就是需求 #3「两套数值互不影响」的落点 ——
 * 在「全套」里把总档改成 40 不会动到逐部位那些值，切到「单独」把头盔改成 10 也不会动到总档，
 * 切回来读到的仍然是各自存着的那一份。切换类型本身<b>不写任何配置项</b>。</p>
 *
 * <p>原先那条「部位值 == 100 就跟随总档」的哨兵规则因此<b>取消</b>了。
 * 一个直接后果：<b>「单独」那一套里的 100 就是「原版完全不透明」</b>，
 * 不再表示「跟随总档」；而「单独」这一套覆盖不到的装备
 * （鞍 / 狼铠 / 马铠 / 羊驼装饰 —— 它们不属于那五个部位，见 {@link Piece#UNKNOWN}）
 * 在「单独」模式下保持原版（100），因为那一套里没有能表达它们总档的项。</p>
 *
 * <p><b>纯客户端</b>：只读配置与 {@code Minecraft.getInstance().player}，
 * 只改本地这一帧的提交参数，不发包、不写实体、不碰服务端任何逻辑。</p>
 */
public final class ArmorSeeThrough
{
    /** 原版 alpha（1.0f = 完全不透明）。 */
    private static final float VANILLA_ALPHA = 1.0f;

    /** {@code RenderPipelines.ARMOR_TRANSLUCENT} 里 {@code ALPHA_CUTOUT} 的阈值。 */
    public static final float ALPHA_CUTOUT_THRESHOLD = 0.1f;

    /** 「原版完全不透明」的百分比 —— 两套数值的出厂默认值，也是「单独」模式下矩阵外装备的取值。 */
    private static final int FULLY_OPAQUE_PERCENT = 100;

    /**
     * 盔甲部位 —— 逐部位透明度的那条轴。
     *
     * <p>取值来自 {@code ItemStack} 上的 {@link Equippable#slot()}（见类注释的 javap 证据：
     * 1.21.11 的 {@code renderLayers} 根本没有 {@code EquipmentSlot} 参数），
     * 鞘翅先靠 {@code DataComponents.GLIDER} 从 {@code CHEST} 里分出来。</p>
     */
    public enum Piece
    {
        /** 头盔（{@code EquipmentSlot.HEAD}）。 */
        HEAD,
        /** 胸甲（{@code EquipmentSlot.CHEST}，且不是鞘翅）。 */
        CHEST,
        /** 护腿（{@code EquipmentSlot.LEGS}）。 */
        LEGS,
        /** 靴子（{@code EquipmentSlot.FEET}）。 */
        FEET,
        /** 鞘翅（{@code DataComponents.GLIDER}，{@code LayerType.WINGS}）。 */
        ELYTRA,
        /**
         * 不在矩阵里的装备（鞍 / 狼铠 / 马铠 / 羊驼装饰 ……）或拿不到 {@code EQUIPPABLE}。
         *
         * <p>退回总档，不猜部位 —— 猜错会把马铠当成胸甲，
         * 而「按总档透明」与旧版本行为一致，是安全的兜底。</p>
         */
        UNKNOWN
    }

    /**
     * 当前这次 {@code EquipmentLayerRenderer.renderLayers} 该用的 alpha。
     *
     * <p>由 {@link ink.xiuming.xtweak.mixin.ArmorSeeThroughLayerMixin}
     * 在方法 HEAD 写入，方法体内的各注入点读取。不在渲染中时保持 1.0（原版）。</p>
     */
    private static float currentAlpha = VANILLA_ALPHA;

    /** 本次渲染目标是不是本地玩家（由 HEAD 一起算好，避免每段提交重复判定）。 */
    private static boolean currentIsLocal;

    private ArmorSeeThrough()
    {
    }

    /** 总开关。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ARMOR_TRANSPARENCY.getBooleanValue();
    }

    /**
     * 记录这一次 {@code renderLayers} 要用的 alpha（由 mixin 在 HEAD 调用）。
     *
     * <p>部位来自 {@code stack}（javap 结论：{@code renderLayers} 的参数里没有 slot），
     * 见 {@link #pieceOf(ItemStack, EquipmentClientInfo.LayerType)}。</p>
     *
     * @param state 渲染状态；不是 {@code EntityRenderState} 时为 {@code null}（按「他人 + 总档」处理）
     * @param stack 正在渲染的那件装备（原版实参，不为 {@code null}）
     * @param layerType 原版第 1 个实参，用于把「不认识的装备类型」判成 {@link Piece#UNKNOWN}
     */
    public static void begin(EntityRenderState state, ItemStack stack,
            EquipmentClientInfo.LayerType layerType)
    {
        currentIsLocal = state != null && isLocalPlayer(state);

        if (!isEnabled())
        {
            currentAlpha = VANILLA_ALPHA;

            return;
        }

        currentAlpha = alphaFor(percentOf(currentIsLocal, pieceOf(stack, layerType)));
    }

    /**
     * 这一次渲染最外层（本体）用的顶点色 alpha，由 mixin 在 HEAD 算好。
     *
     * <p>逐层（附魔光效 / 纹饰）<b>刻意</b>复用同一个值 —— 见类注释「逐层」那一节。</p>
     */
    public static float currentAlpha()
    {
        return currentAlpha;
    }

    /**
     * 当前是否需要换成半透明 RenderType。
     *
     * <p>读的是本次 HEAD 算好的 {@link #currentAlpha}，而这个值已经含了
     * 「部位 × 自己 / 他人」两层信息，所以注入层不需要再单独关心部位或
     * 「是不是自己」—— 这是三个 {@code submitModel} 的 {@code @Redirect}
     * 只读一个静态字段就能各自用对 alpha 的原因。</p>
     */
    public static boolean isTranslucent()
    {
        return currentAlpha < VANILLA_ALPHA;
    }

    /**
     * 当前是不是「隐藏」—— alpha 低到连 {@code ALPHA_CUTOUT} 都过不了。
     *
     * <p>{@code RenderPipelines.ARMOR_TRANSLUCENT} 带 {@code ALPHA_CUTOUT 0.1f}，
     * alpha &lt; 0.1 的片元在着色器里就被丢弃，所以 <b>0%~9% 是一段死区</b>：
     * 视觉上与 0% 完全相同。对这一段常见的处理是
     * {@code if (percentage <= 0.1) return;}（干脆不提交绘制）。
     *
     * <p>本方法就是那个判断，被三段提交（本体 / 光效 / 纹饰）和 RenderType 替换处共用：
     * 为 true 时<b>不提交任何几何、也不换半透明 RenderType</b>，
     * 于是「0~9% = 隐藏」变成我们显式实现的行为，而不是依赖管线丢片元的副作用。</p>
     */
    public static boolean isFullyHidden()
    {
        return currentAlpha < ALPHA_CUTOUT_THRESHOLD;
    }

    /** 当前是否需要换成半透明 RenderType（隐藏时不换，因为根本不提交）。 */
    public static boolean needsTranslucentRenderType()
    {
        return isTranslucent() && !isFullyHidden();
    }

    /**
     * 把顶点色（{@code 0xAARRGGBB}）的 alpha 换成当前透明度。
     *
     * <p>RGB 一个字节都不动，所以皮革染色层的颜色不变。
     * 未开启 / 100% 时<b>原样返回</b>，调用方也就不会改动任何东西。</p>
     */
    public static int applyAlpha(int argb)
    {
        if (!isTranslucent())
        {
            return argb;
        }

        int alpha = Math.round(currentAlpha * 255.0f);

        if (alpha < 0)
        {
            alpha = 0;
        }
        else if (alpha > 255)
        {
            alpha = 255;
        }

        return (argb & 0x00FFFFFF) | (alpha << 24);
    }

    /**
     * 渲染目标是不是本地玩家自己。
     *
     * <p>非玩家（僵尸 / 盔甲架 / 马铠 / 假人……）一律返回 false，也就是算「他人」。</p>
     */
    public static boolean isLocalPlayer(EntityRenderState state)
    {
        if (!(state instanceof AvatarRenderState avatar))
        {
            return false;
        }

        var player = Minecraft.getInstance().player;

        return player != null && avatar.id == player.getId();
    }

    /**
     * 这件装备算哪个部位。
     *
     * <p>顺序是<b>先鞘翅再 slot</b>：鞘翅的 {@code Equippable.slot()} 也是
     * {@code CHEST}（javap {@code WingsLayer}：{@code LayerType.WINGS} 与
     * {@code Equippable.assetId()} 相邻），只按 slot 分会被算成胸甲。
     * {@code DataComponents.GLIDER} 是「能滑翔」的官方标记，鞘翅带它。</p>
     *
     * <p>拿不到 {@code EQUIPPABLE}（理论上原版不会发生，但这是第三方模组也会走的注入点，
     * 所以不赌）时，退回按 {@code layerType} 判：{@code WINGS} → 鞘翅，
     * 其余一律 {@link Piece#UNKNOWN}（跟随总档）而不是猜一个部位。</p>
     */
    public static Piece pieceOf(ItemStack stack, EquipmentClientInfo.LayerType layerType)
    {
        if (stack == null)
        {
            return Piece.UNKNOWN;
        }

        if (stack.has(DataComponents.GLIDER))
        {
            return Piece.ELYTRA;
        }

        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);

        if (equippable == null)
        {
            return layerType == EquipmentClientInfo.LayerType.WINGS ? Piece.ELYTRA : Piece.UNKNOWN;
        }

        EquipmentSlot slot = equippable.slot();

        if (slot == EquipmentSlot.HEAD)
        {
            return Piece.HEAD;
        }

        if (slot == EquipmentSlot.CHEST)
        {
            return Piece.CHEST;
        }

        if (slot == EquipmentSlot.LEGS)
        {
            return Piece.LEGS;
        }

        if (slot == EquipmentSlot.FEET)
        {
            return Piece.FEET;
        }

        // BODY（狼铠 / 马铠 / 羊驼装饰）与 SADDLE（鞍）不在矩阵里。
        return Piece.UNKNOWN;
    }

    /**
     * 取某个部位在「自己 / 他人」某一档下的百分比。
     *
     * <p>两个档位（{@code local}）与五个部位（{@link Piece}）的判定都保持不变，
     * 变的是「用哪一套数值」：见类注释的
     * {@link PersonalConfig.ArmorSeeThrough#TYPE 类型切换} ——
     * <b>全套</b>用两个总档（整套盔甲共用一个值），<b>单独</b>用该部位自己的值。
     * 两套值之间没有继承、也没有回退：选到哪一套就只用哪一套。</p>
     *
     * <p>「单独」模式下矩阵外的装备（{@link Piece#UNKNOWN}：鞍 / 狼铠 / 马铠 / 羊驼装饰）
     * 返回 {@value #FULLY_OPAQUE_PERCENT}（= 原版完全不透明）—— 那一套里没有能表达它们总档的项，
     * 所以宁可<b>不动</b>也不猜一个部位（猜错会把马铠当成胸甲）。</p>
     */
    private static int percentOf(boolean local, Piece piece)
    {
        // 「全套」那一套：只有两个总档，整套盔甲（头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅）共用一个值。
        if (PersonalConfig.ArmorSeeThrough.currentType() != ConfigEnums.ArmorSeeThroughType.PER_PIECE)
        {
            return local
                    ? PersonalConfig.ArmorSeeThrough.SELF.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS.getIntegerValue();
        }

        // 「单独」那一套：只用逐部位值本身（100 = 原版完全不透明）。
        return switch (piece)
        {
            case HEAD -> local ? PersonalConfig.ArmorSeeThrough.SELF_HEAD.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_HEAD.getIntegerValue();
            case CHEST -> local ? PersonalConfig.ArmorSeeThrough.SELF_CHEST.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_CHEST.getIntegerValue();
            case LEGS -> local ? PersonalConfig.ArmorSeeThrough.SELF_LEGS.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_LEGS.getIntegerValue();
            case FEET -> local ? PersonalConfig.ArmorSeeThrough.SELF_FEET.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_FEET.getIntegerValue();
            case ELYTRA -> local ? PersonalConfig.ArmorSeeThrough.SELF_ELYTRA.getIntegerValue()
                    : PersonalConfig.ArmorSeeThrough.OTHERS_ELYTRA.getIntegerValue();
            case UNKNOWN -> FULLY_OPAQUE_PERCENT;
        };
    }

    /** 百分比 → alpha；{@code >= 100} 一律 1.0（原版不透明）。 */
    private static float alphaFor(int percent)
    {
        if (percent >= 100)
        {
            return VANILLA_ALPHA;
        }

        if (percent <= 0)
        {
            return 0.0f;
        }

        return percent / 100.0f;
    }
}
