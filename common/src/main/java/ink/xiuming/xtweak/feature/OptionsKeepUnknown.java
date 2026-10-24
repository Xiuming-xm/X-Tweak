package ink.xiuming.xtweak.feature;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 按键绑定记忆 —— 保住 {@code options.txt} 里「当前装了的模组都不认识」的那些行。
 *
 * <h2>一、它到底记什么、记在哪、什么时候恢复</h2>
 *
 * <p>名字叫「按键绑定记忆」，但它记的<b>不是按键绑定本身</b>，也<b>不写自己的任何文件</b>。
 * 本功能的语义是「{@code options.txt} 里没被认出来的值，在改动其它选项时也要跟着存下去」。
 * 机制：</p>
 *
 * <ol>
 *   <li><b>记什么</b>：{@code options.txt} 里<b>所有</b>「这一版游戏 + 已装模组都没去读」的
 *       {@code key:value} 行 —— 不只是按键绑定，也包括别的模组写的音量、渲染距离之类的选项。
 *       判定标准是「{@code Options.processOptions} 有没有拿这个 key 走一遍」，
 *       而不是按 key 的名字前缀筛，所以这件事跟具体是哪个模组完全无关。</li>
 *   <li><b>什么时候恢复</b>：不是启动时「恢复」，而是在<b>原版每一次保存 options.txt 之后</b>
 *       把那些行<b>补回同一个文件</b>。补写位置在文件<b>尾部</b>：重复键以<b>靠后</b>的为准，
 *       但我们补写之前已经确认过「原版刚写出的文件里没有这个 key」，所以根本不会产生重复键
 *       （见第三节）。</li>
 * </ol>
 *
 * <p>原版为什么会弄丢这些行：{@code Options.save()} 只把自己认识的值重新序列化一遍，
 * 文件是整份重写的，所以只要改任何一个设置、或者退游戏，那些行就没了。
 * 典型场景是「给模组升级 / 等模组更新期间先不装它」，
 * 一旦启动过一次没有该模组的游戏，{@code key_*.某地图mod_*} 之类就丢了。</p>
 *
 * <h2>⚠ 时序（这一段是本功能能不能生效的关键）</h2>
 *
 * <p>{@code Options} 是 {@code Minecraft} 构造器里 {@code new} 出来的，它的 {@code load()}
 * 也在那一刻执行；而 malilib 读取<b>所有模组配置</b>（{@code ConfigManager.loadAllConfigs()}）
 * 挂在<b>同一个构造器的 {@code RETURN}</b>（{@code InitializationHandler.onGameInitDone()}），
 * 也就是<b>晚于</b> {@code Options.load()}。更麻烦的是 {@code Minecraft} 构造器在
 * {@code new Options(...)} 之后紧接着就调了一次 {@code options.save()}（1.21.11 字节码
 * offset 631），这次保存同样早于配置读取。</p>
 *
 * <p>所以扫描阶段<b>不能</b>拿 {@link #isEnabled()} 当闸门：那一刻配置项还是构造时的默认值
 * （本功能默认 {@code false}），一旦按默认值提前返回，{@link #PENDING} 永远是空的，
 * 后面所有 {@code save()} 都补不了，<b>功能整场失效</b>（界面上却显示「已启用」）。
 * 正因为这样：</p>
 *
 * <ul>
 *   <li>{@link #onLoad} <b>无条件扫描</b>（只读文件、只存内存，没有副作用）；</li>
 *   <li>开关只在 {@link #onSave} 里判 —— 每次保存时配置都已读进来了；</li>
 *   <li>配置读完的那一刻由 {@code XTweakConfigHandler.load()} 调
 *       {@link #repairAfterConfigLoaded()} 立刻补写一次，把「启动时那次 {@code options.save()}
 *       已经写掉的行」当场补回去，不用等用户改设置或退出游戏。</li>
 * </ul>
 *
 * <h2>二、本实现补的两个子设置</h2>
 *
 * <p>本实现按本工程惯例
 * （与其它一级功能同一套写法）拆成总开关 + 两个子设置，
 * 见 {@link PersonalConfig.OptionsKeepUnknown}：</p>
 *
 * <h2>三、本实现为什么不用「自己造一个 FieldAccess」那条路</h2>
 *
 * <p>那条路的核心是「自己造一个 {@code Options.FieldAccess} 实现」，用它把
 * 「哪些 key 被接受了」筛出来。实测 1.21.11 的官方映射 jar：</p>
 *
 * <pre>
 * // javap -p -v ... 'net.minecraft.client.Options' | grep FieldAccess
 * private static #80= #13 of #2;   // FieldAccess=class net/minecraft/client/Options$FieldAccess of class net/minecraft/client/Options
 * </pre>
 *
 * <p>也就是说 {@code Options$FieldAccess} 是 {@code Options} 的 <b>{@code private static}</b> 嵌套接口 ——
 * 这个访问级别<b>不可能</b>从 {@code Options} 之外实现（连同包的
 * {@code net.minecraft.client} 都不行，javac 直接报 {@code FieldAccess 在 Options 中是 private 访问控制}；
 * 本工程已用一份最小工程实测确认）。另一条常见做法是带一条 classtweaker
 * （{@code accessible class net/minecraft/client/Options$FieldAccess}）；
 * 本工程<b>不允许改元数据</b>，加不了 access widener / classtweaker。</p>
 *
 * <p>所以本实现改用一条<b>完全不碰那个私有接口</b>的等价路线 —— 把「差集」挪到<b>保存之后</b>算：</p>
 *
 * <ol>
 *   <li>{@code load()} 之前 / 之中：把 {@code options.txt} 里<b>全部</b> key 记进 {@link #PENDING}。
 *       这是「全集」。</li>
 *   
 *   <li>在 {@code save()} 的 {@code RETURN}（文件已 {@code close()}）读回刚写出的内容，
 *       {@code PENDING - 文件里已有的 key} 就是「原版不认识的」；把它们补写到文件尾部。</li>
 * </ol>
 *
 * <p><b>为什么补写在尾部也安全</b>：唯一要避免的是「原版自己也写了同名键」。
 * 这里补写之前已经确认过「这个 key 在原版刚写出的文件里<b>不存在</b>」，
 * 所以根本不会产生重复键，写在头还是尾都不影响读取结果；
 * 何况我们的写入发生在原版写完、句柄关闭之后，物理上也不可能被覆盖。</p>
 *
 * <p><b>为什么不会把「模组中途注册了该键」的项重复写</b>：那种情况原版这次就写了它，
 * 第 3 步的差集里自然没有它。</p>
 *
 * <p><b>读回文件的代价</b>：{@code save()} 只在设置变动 / 退出时触发（不是每 tick），
 * 文件也就几 KB，一次读取 + 一次追加重写的开销可以忽略；
 * 而且任何 IO 异常都被吞掉并记日志，<b>绝不让本功能把原版保存流程搞崩</b>。</p>
 *
 * <h2>四、纯客户端 &amp; 关闭时的行为</h2>
 *
 * <p>只碰 {@code net.minecraft.client.Options}，不发任何网络包、不注册任何服务端内容；
 * 两个注入点都登记在 {@code xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 专用服务端不会加载。总开关关闭时：{@code load()} 那次扫描直接返回（内存里什么都不攒），
 * {@code save()} 那次也直接返回（一行都不多写）——
 * 保存出来的 {@code options.txt} 与不装本模组时<b>逐字节一致</b>。</p>
 */
public final class OptionsKeepUnknown
{
    /** {@code key:value} 的分隔符（原版 {@code Options.OPTION_SPLITTER} 切的就是第一个 {@code ':'}）。 */
    private static final char SEPARATOR = ':';

    /**
     * 「本次启动时 {@code options.txt} 里原版不认识的选项」。
     *
     * <p><b>键序有意义</b>：用 {@link LinkedHashMap} 保持文件里的先后顺序，
     * 补写回去时相对顺序与原来一致（用无序 {@code HashMap} 也行，但这里顺手保持顺序，代价为零）。</p>
     *
     * <p><b>为什么是 static</b>：{@code Options} 是长生命周期对象，
     * 但「哪些键当前不被认识」是全局属性（取决于装了哪些模组），
     * 与具体哪个 {@code Options} 实例无关。
     * 每次 {@code load()} 整份替换，不会累积。</p>
     */
    private static final Map<String, String> PENDING = new LinkedHashMap<>();

    /**
     * 本次启动的 {@code options.txt} 路径 —— 由 {@link #onLoad} 记下。
     *
     * <p>用途：{@link #onLoad}（扫描）和 {@code Minecraft} 构造器里那次 {@code options.save()}
     * 都发生在 malilib 读取模组配置之前，那时开关还是默认值；等配置真正读进来
     * （{@code XTweakConfigHandler.load()}）后，要用这个路径立刻补写一次。
     * 没有它就得在 config 包里反向依赖 {@code Minecraft.getInstance()}，这里顺手存下来更干净。</p>
     */
    private static File LAST_FILE;

    private OptionsKeepUnknown()
    {
    }

    /** 总开关 —— {@code xtweak.config} 里的 {@code optionsKeepUnknown}。每次 load / save 实时读取。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.REMEMBER_MY_TXT.getBooleanValue();
    }

    /**
     * 扫描阶段 —— 由 {@code KeepUnknownOptionsMixin} 在 {@code Options.load()} 的
     * {@code TAIL}（原版已经读完文件）调到。mixin 把 {@code options.txt} 按
     * {@code key:value} 扫成 {@link CompoundTag}，这里存进 {@link #PENDING}。
     *
     * <p><b>这里一律不看开关</b>（原因见类注释「时序」一节）：{@code Options.load()} 发生在
     * {@code Minecraft} 构造器内部，比 malilib 的 {@code loadAllConfigs()}（同一构造器的
     * {@code RETURN}）更早，此刻 {@link #isEnabled()} 只会读到默认值。
     * 扫描本身没有副作用（只读文件、只写内存），真正的开关判定放在
     * {@link #onSave} / {@link #repairAfterConfigLoaded}。</p>
     *
     * <p><b>为什么过滤「含冒号的 key」</b>：原版读文件的那个 lambda
     * 对每行做 {@code OPTION_SPLITTER.split(line)} 后只取 {@code next()} 两次，
     * 切不出两段的行会被它整行丢掉；而含冒号的 key 反过来说明这一行至少有两处冒号
     * （key 里一个、分隔处一个），原版读回来时同样对不上，写回去也是死的。
     * 丢掉它们与「只记原版真能读回来的行」这一意图一致。</p>
     *
     * @param optionsFile  原版的 {@code options.txt}（存起来给配置加载后的补偿写回用）
     * @param fixedOptions mixin 从文件扫出来的全部 {@code key:value}
     */
    public static void onLoad(File optionsFile, CompoundTag fixedOptions)
    {
        LAST_FILE = optionsFile;

        PENDING.clear();

        if (fixedOptions == null)
        {
            return;
        }

        for (String key : fixedOptions.keySet())
        {
            if (key.isEmpty() || key.indexOf(SEPARATOR) >= 0)
            {
                continue;
            }

            // 拿不到字符串值就跳过（原版读文件时一律 putString，理论上不会发生）
            fixedOptions.getString(key).ifPresent(value -> PENDING.put(key, value));
        }

        // 显式把 version 排除掉（它由原版自己维护）
        PENDING.remove("version");
    }

    /**
     * 补写阶段 —— 由 {@code KeepUnknownOptionsMixin} 在 {@code Options.save()} 的
     * {@code RETURN}（原版已经 {@code printWriter.close()}）调到。
     *
     * @param optionsFile 原版的 {@code options.txt}（{@code Options.getFile()}）
     */
    public static void onSave(File optionsFile)
    {
        if (isEnabled() == false || PENDING.isEmpty() || optionsFile == null)
        {
            return;
        }

        try
        {
            writeBack(optionsFile);
        }
        catch (IOException | RuntimeException e)
        {
            // 绝不因为本功能让原版保存流程炸掉：吞异常 + 记日志即可
            XtweakLog.error("按键绑定记忆", "补写 options.txt",
                    "补写失败，本次未保留未识别的选项（原版保存流程已正常结束，不影响游戏）", e);
        }
    }

    /**
     * 配置加载完成后的补偿写回 —— 由 {@code XTweakConfigHandler.load()} 在配置真正读进来之后调到。
     *
     * <p><b>为什么需要它</b>：{@code Options.load()}（本功能的扫描时机）与 {@code Minecraft}
     * 构造器里那次 {@code options.save()} 都发生在 malilib 的 {@code loadAllConfigs()} 之前
     * （见类注释「时序」一节）。扫描是无条件做的，所以 {@link #PENDING} 里已经有行；
     * 但{@code 启动时那次 save()} 执行时开关还是默认值、补写被跳过，文件里那些行可能已经被写掉。
     * 配置一读进来就立刻补一次，把它们当场补回去，不依赖「用户改设置」或「正常退出」。语义上它
     * 等价于又一次 {@link #onSave}，所以幂等：只补文件里没有的 key，重复调用不会写重复行；
     * 异常在 {@link #onSave} 里已经吞掉，这里不向外抛。</p>
     */
    public static void repairAfterConfigLoaded()
    {
        File optionsFile = LAST_FILE;

        if (optionsFile != null)
        {
            onSave(optionsFile);
        }
    }

    /**
     * 真正的读-差集-补写。
     *
     * <p>读回文件用的是 {@code Files.readAllLines}（原版写文件用 UTF-8，
     * 见 {@code Options.save()} 里 {@code new OutputStreamWriter(fos, StandardCharsets.UTF_8)}），
     * 所以这里必须也用 {@link StandardCharsets#UTF_8}，否则中文 / 特殊字符的键值会花掉。</p>
     */
    private static void writeBack(File optionsFile) throws IOException
    {
        List<String> existingLines = Files.readAllLines(optionsFile.toPath(), StandardCharsets.UTF_8);
        Set<String> existingKeys = new LinkedHashSet<>();

        for (String line : existingLines)
        {
            int separatorIndex = line.indexOf(SEPARATOR);

            if (separatorIndex > 0)
            {
                existingKeys.add(line.substring(0, separatorIndex));
            }
        }

        // 差集：原版刚写出的文件里没有的键 = 原版（以及已装模组）都不认识
        Map<String, String> missing = new LinkedHashMap<>();

        for (Map.Entry<String, String> entry : PENDING.entrySet())
        {
            if (existingKeys.contains(entry.getKey()) == false)
            {
                missing.put(entry.getKey(), entry.getValue());
            }
        }

        if (missing.isEmpty())
        {
            return;
        }

        for (Map.Entry<String, String> entry : missing.entrySet())
        {
            existingLines.add(entry.getKey() + SEPARATOR + entry.getValue());
        }

        Files.write(optionsFile.toPath(), existingLines, StandardCharsets.UTF_8);

        if (PersonalConfig.OptionsKeepUnknown.ANNOUNCE.getBooleanValue())
        {
            XtweakLog.info("按键绑定记忆", "补写完成", "已把 {} 条原版不认识的选项补写回 options.txt", missing.size());
        }
        else
        {
            XtweakLog.debug("按键绑定记忆", "补写完成", "已把 {} 条原版不认识的选项补写回 options.txt", missing.size());
        }
    }

}
