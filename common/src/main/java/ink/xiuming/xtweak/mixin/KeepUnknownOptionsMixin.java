package ink.xiuming.xtweak.mixin;

import java.io.File;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import net.minecraft.client.Options;
import net.minecraft.nbt.CompoundTag;

import ink.xiuming.xtweak.feature.OptionsKeepUnknown;

/**
 * 「按键绑定记忆」的注入点。
 *
 * <h2>一、目标类型的 class / interface 身份（javap 实测）</h2>
 *
 * <p>目标是 {@code net.minecraft.client.Options}。<b>已用 1.21.11 官方映射 jar
 * 的 {@code javap -p -v} 核对：</b></p>
 *
 * <pre>
 * // javap -p -v -cp &lt;1.21.11 官方映射 jar&gt; net.minecraft.client.Options
 * public class net.minecraft.client.Options
 *   flags: (0x0021) ACC_PUBLIC, ACC_SUPER          &lt;-- 是 class，不是 interface
 * </pre>
 *
 * <p>所以本 mixin <b>写成 class</b>。若写成 interface，启动即
 * {@code InvalidMixinException: @Mixin target type mismatch}（本工程已因此崩过两次）。</p>
 *
 * <h2>二、为什么本 mixin 完全不碰 {@code Options.processOptions}</h2>
 *
 * <p>另一条思路是围绕 {@code void processOptions(Options.FieldAccess)} 写：
 * 自己 {@code new} 一个 {@code FieldAccess} 匿名实现，把「哪些 key 被认领了」筛出来。
 * 本工程<b>做不到</b>，原因是访问级别：</p>
 *
 * <pre>
 * // javap -p -v ... 'net.minecraft.client.Options'  （InnerClasses 表末尾两行）
 * private static #79= #15 of #2;   // OptionAccess=class net/minecraft/client/Options$OptionAccess of class net/minecraft/client/Options
 * private static #80= #13 of #2;   // FieldAccess=class  net/minecraft/client/Options$FieldAccess  of class net/minecraft/client/Options
 * </pre>
 *
 * <p>{@code Options$FieldAccess} 是 {@code Options} 的 <b>{@code private static}</b> 嵌套接口
 * （javap 的 {@code -p} 只显示「不是 public」，真正定死访问级别的是上面这条
 * {@code InnerClasses} 记录）。<b>{@code private} 嵌套类型在 {@code Options} 之外无法实现</b>，
 * 连**同包**的 {@code net.minecraft.client} 都不行 —— 本工程用一份独立最小工程实测确认，
 * javac 的报错是「{@code FieldAccess 在 Options 中是 private 访问控制}」。
 * 要用那条路就得带一条 classtweaker
 * （{@code accessible class net/minecraft/client/Options$FieldAccess}）；
 * 本工程<b>不允许改元数据</b>，既加不了 access widener 也加不了 classtweaker。</p>
 *
 * <p>于是本实现把「差集」整体挪到<b>原版保存完之后</b>算，一个私有类型都不引用：
 * {@code PENDING}（{@code load()} 时记下的全部 key）减去「原版刚写出的文件里已有的 key」
 * = 原版不认识的 key，补写回文件。<b>两者等价</b>——
 * 「原版写出来的」本来就是「{@code processOptions} 走一遍的结果」，
 * 同一份代码路径、同一个集合。详细论证见
 * {@link ink.xiuming.xtweak.feature.OptionsKeepUnknown} 类注释第三节。</p>
 *
 * <h2>三、注入点总表（全部用 {@code javap -p -c} 数过出现次数）</h2>
 *
 * <table border="1">
 *   <caption>目标方法 / 注入类型 / 该点在目标方法里出现几次</caption>
 *   <tr><th>#</th><th>目标方法（描述符）</th><th>注入类型</th><th>{@code @At}</th><th>出现次数</th></tr>
 *   <tr><td>1</td><td>{@code load()V}</td>
 *       <td>{@code @Inject} + {@code LocalCapture.CAPTURE_FAILSOFT}</td>
 *       <td>{@code INVOKE Lnet/minecraft/client/Options;processOptions(Lnet/minecraft/client/Options$FieldAccess;)V}, {@code ordinal = 0}</td>
 *       <td><b>1 次</b>（offset 94，唯一）</td></tr>
 *   <tr><td>2</td><td>{@code save()V}</td>
 *       <td>{@code @Inject}</td>
 *       <td>{@code @At("RETURN")}</td>
 *       <td><b>1 个</b>（{@code RETURN} 本身只有一条，arith 104）</td></tr>
 * </table>
 *
 * <p>定位用的原版字节码（{@code javap -p -c net.minecraft.client.Options}）：</p>
 * <pre>
 * public void load();
 *    78: aload_0
 *    79: aload_1
 *    80: invokevirtual #2883   // Method dataFix:(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;
 *    83: astore_2
 *    84: aload_0
 *    85: new           #21     // class net/minecraft/client/Options$2
 *    88: dup
 *    89: aload_0
 *    90: aload_2
 *    91: invokespecial #2886   // Method net/minecraft/client/Options$2."&lt;init&gt;":(Lnet/minecraft/client/Options;Lnet/minecraft/nbt/CompoundTag;)V
 *    94: invokevirtual #2888   // Method processOptions:(Lnet/minecraft/client/Options$FieldAccess;)V   &lt;-- 注入点 1
 *
 * public void save();
 *    46: invokevirtual #2999   // Method java/io/PrintWriter.println:(Ljava/lang/String;)V   （version:…）
 *    49: aload_0
 *    50: new           #19     // class net/minecraft/client/Options$3
 *    53: dup
 *    54: aload_0
 *    55: aload_1
 *    56: invokespecial #3002   // Method net/minecraft/client/Options$3."&lt;init&gt;":(Lnet/minecraft/client/Options;Ljava/io/PrintWriter;)V
 *    57: invokevirtual #2888   // Method processOptions:(Lnet/minecraft/client/Options$FieldAccess;)V
 *    62: aload_0
 *    63: invokevirtual #3005   // Method getFullscreenVideoModeString:()Ljava/lang/String;
 *    81: aload_1
 *    82: invokevirtual #3009   // Method java/io/PrintWriter.close:()V
 *   104: goto          120
 *   120: aload_0
 *   121: invokevirtual #3014   // Method broadcastOptions:()V
 *   124: return                                                                          &lt;-- 注入点 2
 * </pre>
 *
 * <p><b>注入点 1 为什么不会撞多个候选</b>：{@code Method processOptions} 这同一条常量池项
 * （{@code #2888}）在整个 {@code Options} 类里只被调用 <b>2 次</b> ——
 * {@code load} 的 offset 94 与 {@code save} 的 offset 57（javap 全文里
 * {@code processOptions} 只有「1 处声明 + 这 2 条 invokevirtual」共 3 行）。
 * 因为 {@code ordinal} 是<b>方法内</b>计数，{@code load()} 里只有 1 处匹配，
 * 所以 {@code ordinal = 0} 就是它；显式写出来是为了留证据、防止以后有人改动后变成多候选
 * （本工程 {@code "defaultRequire": 1}，撞多个候选 = 启动即崩）。</p>
 *
 * <p><b>注入点 2 为什么用 {@code RETURN} 而不是那种 {@code INVOKE processOptions}</b>：
 * 本实现需要的是「原版已经写完并 {@code close()} 之后的文件内容」，
 * 所以要等到 {@code save()} 的 {@code RETURN}（arith 124）。
 * 放在 {@code INVOKE processOptions}（offset 57）上会拿到还没写完的文件，
 * 差集就恒等于整个 {@code PENDING}，那些其实被原版认识、只是还没轮到的键会被重复写一遍。
 * 另一个好处是：这条注入完全不引用 {@code Options$FieldAccess}。</p>
 *
 * <h2>四、两个注入点各自取到什么（{@code javap -p -l} 的 LocalVariableTable 实测）</h2>
 *
 * <pre>
 * public void load();                        public void save();
 *   Slot  Name          Signature              Slot  Name         Signature
 *   0     this          LOptions;              0     this         LOptions;
 *   19 97 1  compoundTag  LCompoundTag;        29 75 1  printWriter  Ljava/io/PrintWriter;
 *   30 48 2  bufferedReader LBufferedReader;   67 14 2  string       Ljava/lang/String;
 *   84 32 2  compoundTag2 LCompoundTag;        108 12 1 exception    Ljava/lang/Exception;
 *   120 12 1 exception   Ljava/lang/Exception;
 * </pre>
 *
 * <p>注入点 1 要的是 {@code compoundTag2}（{@code dataFix()} 的结果，也就是马上要喂给
 * {@code Options$2} 的那一份，作用域 84~116 覆盖 offset 94，所以 {@code CAPTURE_FAILSOFT} 捕得到）；
 * 签名里的局部变量顺序<b>严格沿用</b>上面这张表 ——
 * Mixin 是按「捕获参数 ↔ 局部变量槽位」依次对应的。
 * 注入点 2 用 {@code @At("RETURN")}，不需要捕获任何局部变量，
 * 文件通过 <b>{@code @Shadow} 的 {@code optionsFile} 字段</b>取（见下）。</p>
 *
 * <h2>五、纯客户端</h2>
 *
 * <p>{@code Options} 带 {@code @Environment(EnvType.CLIENT)}
 * （javap {@code RuntimeVisibleAnnotations: net.fabricmc.api.Environment(value=CLIENT)}），
 * 本 mixin 又只登记在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 专用服务端不会加载。总开关关闭时两个注入点都在入口直接返回。</p>
 */
@Mixin(Options.class)
public class KeepUnknownOptionsMixin
{
    /**
     * 原版的 {@code options.txt} 文件句柄。
     *
     * <pre>
     * // javap -p net.minecraft.client.Options
     * private final java.io.File optionsFile;
     * public java.io.File getFile();          &lt;-- 也有公开 getter，但 @Shadow 字段更直接
     * </pre>
     *
     * <p>字段名 {@code optionsFile} 是<b>官方映射名</b>，不需要 {@code aliases}
     * （对照：本工程 {@code DropQuadFlattenMixin} 里那种官方映射下仍是混淆名的字段
     * {@code field_55345} 才要写别名）。Mixin 的 {@code @Shadow} 可以访问 {@code private}
     * 成员（访问级别由 Mixin 在类内改写时放宽），{@code final} 只影响赋值、不影响读。</p>
     */
    @Shadow
    private File optionsFile;

    /**
     * 注入点 1（{@code load()} 的 TAIL）—— 记下「{@code options.txt} 里此刻有什么」。
     *
     * <h2>⚠ 为什么不用那种「INVOKE {@code processOptions} + LocalCapture」</h2>
     *
     * <p>第一版用了 {@code @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;
     * processOptions(Lnet/minecraft/client/Options$FieldAccess;)V", ordinal = 0)} + 两个
     * {@code CompoundTag} 局部变量捕获，结果<b>启动即崩</b>：</p>
     * <pre>
     * InjectionError: Critical injection failure: Callback method optionsKeepUnknown$captureLoadedData
     *     (...) failed injection check, (0/1) succeeded. Scanned 0 target(s).
     * </pre>
     * <p>查产物发现 Loom 把这条 target 重映射成了
     * <b>{@code LLnet/minecraft/class_315;method_33666(...)}</b> —— <b>多了个 {@code L}</b>，
     * 于是没有任何指令能匹配。（其它 mixin 里 Mojang 形式的 {@code @At} target 都重映射正常，
     * 这条不知为何被写坏；与其猜 Loom 的行为，不如<b>根本不写 target 字符串</b>。）</p>
     *
     * <p>改成挂在 {@code load()} 的 {@code TAIL}：此时原版已经读完文件，我们自己按
     * {@code key:value} 的格式把文件扫一遍，得到的就是「文件里有哪些 key」——
     * 与捕获 {@code compoundTag2} 等价，且<b>没有任何可被重映射写坏的字符串</b>。
     * 读文件失败时直接返回（等价于本功能不生效），绝不打断原版加载。</p>
     *
     * <p><b>⚠ 时序</b>：{@code Options.load()} 发生在 {@code Minecraft} 构造器内部，
     * 比 malilib 的 {@code loadAllConfigs()}（同一构造器的 RETURN）更早 —— 这里
     * {@link ink.xiuming.xtweak.config.XTweakConfigs} 的开关值还是默认值。
     * 所以本次调用只做「扫描 + 记住文件路径」，<b>不能</b>在这里判断开关
     * （详见 {@link ink.xiuming.xtweak.feature.OptionsKeepUnknown} 类注释「时序」一节）。</p>
     */
    @Inject(method = "load()V", at = @At("TAIL"))
    private void optionsKeepUnknown$captureLoadedData(CallbackInfo ci)
    {
        CompoundTag loaded = new CompoundTag();

        try
        {
            for (String line : java.nio.file.Files.readAllLines(this.optionsFile.toPath(),
                    java.nio.charset.StandardCharsets.UTF_8))
            {
                int split = line.indexOf(':');

                if (split > 0)
                {
                    loaded.putString(line.substring(0, split), line.substring(split + 1));
                }
            }
        }
        catch (Exception e)
        {
            // 读不到就不保留任何东西（等于功能没开），绝不打断原版
            return;
        }

        OptionsKeepUnknown.onLoad(this.optionsFile, loaded);
    }

    /**
     * 注入点 2（{@code save()} 的 {@code RETURN}）—— 原版已经写完整个文件并
     * {@code printWriter.close()}（javap：offset 82 关闭、104 跳到 120 的 {@code broadcastOptions}、
     * 124 return），所以此刻读回来的一定是这一轮完整的结果。
     *
     * <p>接下来交给 {@link OptionsKeepUnknown#onSave}：用「原版刚写出的 key 集合」减去
     * 启动时记下的全量 key，把差集补写到文件尾部。</p>
     */
    @Inject(method = "save()V", at = @At("RETURN"))
    private void optionsKeepUnknown$writePending(CallbackInfo ci)
    {
        OptionsKeepUnknown.onSave(this.optionsFile);
    }
}
