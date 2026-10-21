package ink.xiuming.xtweak.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.Resource;

import ink.xiuming.xtweak.feature.AxolotlIconVariantsModel;

/**
 * 让 {@code assets/minecraft/items/axolotl_bucket.json} 在<b>被资源包整体覆盖</b>的情况下依然
 * 带着「幼年」这一维 —— 直接修掉「小美西螈桶显示成大美西螈桶样式」。
 *
 * <h2>一、要拦的是哪一次调用（javap 核对过 1.21.11 的真实字节码）</h2>
 *
 * <p>客户端加载物品模型定义 {@code assets/<ns>/items/<id>.json} 的调用链：</p>
 * <pre>
 * net.minecraft.client.resources.model.ModelManager.reload(...)
 *   → ClientItemInfoLoader.scheduleLoad(ResourceManager, Executor)          // :50 invokeStatic
 *       → ClientItemInfoLoader.method_65928(rm)
 *           :0 getstatic LISTER  :3 invokevirtual FileToIdConverter.listMatchingResources(ResourceManager)
 *       → FileToIdConverter.listMatchingResources(rm)
 *           :11 invokeinterface ResourceManager.listResources(String, Predicate)
 *   → MultiPackResourceManager.listResources(namespace, predicate)
 *       :55 invokevirtual FallbackResourceManager.listResources(String, Predicate)   // 逐命名空间转发
 *   → net.minecraft.server.packs.resources.FallbackResourceManager.listResources(String, Predicate)   ← 本 mixin
 * </pre>
 *
 * <p>选 {@code FallbackResourceManager.listResources} 而不是上层的
 * {@code MultiPackResourceManager.listResources}：后者只是把每个命名空间的结果
 * {@code putAll} 起来（javap 确认），真正遍历资源包、决定「同一个 id 谁能生效」的语义
 * 完全落在 {@code FallbackResourceManager} 里；而且它对客户端资源/服务端数据两侧是
 * <b>同一个类、同一个方法</b>，可以在那一个点上用 {@code type} 字段精确区分，
 * 不必去猜上层调用者是谁。</p>
 *
 * <h2>二、目标类型与方法签名（javap 原文）</h2>
 *
 * <pre>
 * public class net.minecraft.server.packs.resources.FallbackResourceManager
 *       implements net.minecraft.server.packs.resources.ResourceManager {
 *   static final org.slf4j.Logger LOGGER;
 *   protected final java.util.List&lt;FallbackResourceManager$PackEntry&gt; fallbacks;
 *   private final net.minecraft.server.packs.PackType type;
 *   private final java.lang.String namespace;
 *   public FallbackResourceManager(PackType, String);
 *   public java.util.Map&lt;Identifier, Resource&gt; listResources(String, Predicate&lt;Identifier&gt;);
 *   …
 * }
 * </pre>
 *
 * <p><b>目标类型：{@code class}（不是 interface）</b> —— javap 第一行是
 * {@code public class FallbackResourceManager}。它<b>实现</b>了 {@code ResourceManager}
 * 接口，所以 {@code @Mixin} 写在接口上会直接 {@code InvalidMixinException}；
 * 这里挂实现类，写成普通 {@code abstract class}。
 * （本工程踩过的坑：目标是接口时 mixin 必须写成 interface。）</p>
 *
 * <p>{@code method = "listResources"} 在这个类里<b>唯一</b>（名字相近的
 * {@code listResourceStacks} 是另一个方法），{@code defaultRequire: 1} 下不会撞多候选。
 * 这里把完整描述符也写上，与回调签名一一对应：</p>
 * <pre>
 * 目标  : public Map&lt;Identifier, Resource&gt; listResources(String, Predicate&lt;Identifier&gt;)
 * 描述符: (Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;
 * 回调  : private Map&lt;Identifier, Resource&gt; xtweak$mergeAxolotlBucketItemDefinition(Map&lt;Identifier, Resource&gt; original)
 * </pre>
 * <p><b>回调签名</b>：{@code @ModifyReturnValue} 的回调就是「收原返回值、返回新返回值」，
 * 参数类型与目标返回类型一致（{@code Map&lt;Identifier, Resource&gt;}），不需要 
 * {@code CallbackInfoReturnable}（也不该再用它，理由见下面那段崩溃分析）。</p>
 *
 * <h2>三、注入点为什么是 {@code RETURN} 而不是 {@code HEAD}</h2>
 *
 * <p>要的是「原版已经把各资源包合并完之后的结果」，才能看出<b>实际生效的是哪一份定义</b>
 * （资源包该，还是我们 jar 里该），进而决定成年分支该怎么接 —— 合并规则见
 * {@link AxolotlIconVariantsModel#merge}。{@code HEAD} 拿不到这个信息。</p>
 *
 * <h2>四、只动那一个文件，别的行为一律不变</h2>
 *
 * <p>回调体里的四道闸门（任何一道不过就原样返回，不做任何分配）：</p>
 * <ol>
 *   <li>{@code this.type == PackType.CLIENT_RESOURCES} —— 服务端数据包不碰；</li>
 *   <li>{@code this.namespace.equals("minecraft")} —— 只认原版命名空间；</li>
 *   <li>{@code map.containsKey(minecraft:items/axolotl_bucket.json)} —— 只认这一个文件；</li>
 *   <li>合并失败时退回原 map（{@link AxolotlIconVariantsModel#merge} 内部 catch），
 *       保证最坏情况只是「幼年图标没生效」，永远不会把桶变成紫黑格。</li>
 * </ol>
 *
 * <h2>五、为什么这里只 {@code @Shadow} 两个字段，不碰 {@code fallbacks}</h2>
 *
 * <p>{@code type} / {@code namespace} 是 javap 到的实例私有 final 字段
 * （描述符 {@code Lnet/minecraft/server/packs/PackType;} 与 {@code Ljava/lang/String;}），
 * 用 {@code @Shadow} 直接声明即可 —— 它只是声明、不产生注入点，所以不存在
 * 「{@code @At} 找不到」的启动期风险。</p>
 *
 * <p>而 {@code fallbacks} 的元素类型 {@code FallbackResourceManager$PackEntry} 是 javap 到的
 * <b>包私有</b>嵌套 record（{@code final class FallbackResourceManager$PackEntry}，
 * 没有 {@code public} 修饰），从 {@code ink.xiuming.xtweak.mixin} 包<b>命名不到</b> ——
 * 写进 {@code @Shadow} 会直接编译失败（本工程实测：
 * {@code 错误: PackEntry 在 FallbackResourceManager 中是不可见的类}，两处）。
 * 所以本 mixin <b>完全不引用它</b>：合成资源需要的「来源包」直接从
 * {@link Resource#source()} 拿 —— 那是 javap 到的方法
 * {@code public net.minecraft.server.packs.PackResources source()}，
 * 公开且非空，比反射遍历 {@code fallbacks} 更简单也更稳。</p>
 */
@Mixin(FallbackResourceManager.class)
public abstract class AxolotlIconVariantsDefinitionMixin
{
    /** 这份 manager 管的是客户端资源还是服务端数据 —— 用来把服务端整条路排除掉。 */
    @Shadow
    private PackType type;

    /** 这份 manager 只管一个命名空间（javap：{@code private final java.lang.String namespace;}）。 */
    @Shadow
    private String namespace;

    /**
     * 在 {@code listResources} 返回前，把 {@code minecraft:items/axolotl_bucket.json} 该定义
     * 换成「补了幼年维度」的版本。
     *
     * <p>只改返回值：不改任何字段、不改原 map 的内容
     * （{@link AxolotlIconVariantsModel#merge} 内部复制一份再替换）。</p>
     *
     * <h2>⚠ 2026-10-19 关键修复：改用 {@code @ModifyReturnValue}，不再用 {@code @Inject(RETURN)}</h2>
     *
     * <p><b>崩溃现象</b>：进游戏后资源重载失败，日志里
     * {@code Caught error loading resourcepacks, removing all selected resourcepacks}
     * —— <b>所有材质包都被卸掉</b>（表现为「材质包装不上去了」）。</p>
     *
     * <p><b>根因</b>：本 mixin 原本用
     * {@code @Inject(at = @At("RETURN"))} + {@code cir.setReturnValue(...)}。
     * 而 {@code listResources} 这个方法调用点<b>被另一个模组用
     * {@code @WrapOperation} 包装了</b>（owo 的 json5 支持，日志里可见
     * {@code class_7654.mixinextras$bridge$method_14488$21} 与
     * {@code wrapOperation$mmd000$owo$json5$findResources}）。</p>
     *
     * <p>MixinExtras 的 {@code @WrapOperation} 会在原调用位置生成一个
     * <b>{@code mixinextras$bridge$...} 桥接方法</b>，而桥接方法内部并不注册
     * 可取消的 {@code CallbackInfo}。此时任何 {@code @Inject(RETURN)} 想去
     * {@code setReturnValue(...)} 就会抛出：</p>
     *
     * <pre>
     * org.spongepowered.asm.mixin.injection.callback.CancellationException:
     *     The call method_14488 is not cancellable.
     * </pre>
     *
     * <p>这个异常在资源重载的 {@code CompletableFuture} 里冒泡，被原版当成
     * 「本次资源重载失败」，于是<b>把所有已选资源包整体移除</b>。
     * 也就是说：<b>我们的 mixin 把玩家的材质包搞掉了</b>。</p>
     *
     * <p><b>为什么 {@code @ModifyReturnValue} 能解决</b>：它属于 MixinExtras，
     * 走的是「改写目标方法的返回值」而不是「取消调用」，不依赖
     * {@code CallbackInfo} 的取消能力，所以即使同一个调用点被别的
     * {@code @WrapOperation} 包装也不冲突。两者可以安全共存。</p>
     *
     * <p><b>依赖说明</b>：{@code @ModifyReturnValue} 来自 MixinExtras，
     * 而 Fabric Loader 自 0.15 起<b>内置</b> MixinExtras（本环境实测 0.5.5 已加载，
     * 见启动日志 {@code Initializing MixinExtras via ...version=0.5.5}），
     * 因此运行期一定可用；编译期通过下面的
     * {@code compileOnly "io.github.llamalad7:mixinextras-fabric:0.5.5"} 提供。</p>
     *
     * @param original 原方法（及其它 mixin）已经算好的返回值；可能为 {@code null}
     * @return 合并后的 map；不需要改动时原样返回 {@code original}
     */
    @ModifyReturnValue(method = "listResources(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;",
            at = @At("RETURN"))
    private Map<Identifier, Resource> xtweak$mergeAxolotlBucketItemDefinition(
            Map<Identifier, Resource> original)
    {
        if (this.type != PackType.CLIENT_RESOURCES)
        {
            return original;
        }

        if (AxolotlIconVariantsModel.isClientResources(this.namespace) == false)
        {
            return original;
        }

        if (original == null || original.containsKey(AxolotlIconVariantsModel.ITEM_DEFINITION) == false)
        {
            return original;
        }

        Map<Identifier, Resource> merged = AxolotlIconVariantsModel.merge(original);

        // merge 内部已做异常兜底：失败返回 null 或原 map ⇒ 原样返回，绝不让桶变成紫黑格。
        return merged != null ? merged : original;
    }
}
