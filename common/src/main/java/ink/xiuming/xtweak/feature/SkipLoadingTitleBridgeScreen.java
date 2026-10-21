package ink.xiuming.xtweak.feature;

import net.minecraft.client.gui.screens.TitleScreen;

/**
 * 标题界面「桥接类」—— 只是为了让原版 {@code TitleScreen} 的淡入关掉
 * （较早版本
 * 的 {@code TitleBridgeScreen.java}）。
 *
 * <h2>为什么需要一个子类而不是 mixin</h2>
 *
 * <p>这件事本身很朴素：{@code Minecraft.setScreen} 拿到 {@code TitleScreen} 时
 * 换成这个子类，子类唯一的贡献是把父类构造的第一个参数（{@code fade}）传 {@code false}。
 * 用继承而不是 mixin，是因为「淡入」这个状态是构造时定死的字段，注入点反而更麻烦。</p>
 *
 * <p>{@code javap} 核对 1.21.11 的
 * {@code net.minecraft.client.gui.screens.TitleScreen(boolean, LogoRenderer)}：</p>
 *
 * <pre>
 * public net.minecraft.client.gui.screens.TitleScreen(boolean, LogoRenderer);
 *   Code:
 *      7: aload_0
 *      8: iload_1                                    // &lt;-- 第 1 个参数
 *      9: putfield  #70  // Field fading:Z            &lt;-- 直接就是字段 fading
 *     12: aload_0
 *     13: aload_2
 *     14: invokedynamic ... Supplier                 // &lt;-- 第 2 个参数为 null 时
 *     19: invokestatic #95 // Objects.requireNonNullElseGet  走默认 LogoRenderer，安全
 *     25: putfield  #99  // Field logoRenderer:...
 * </pre>
 *
 * <p>所以 {@code super(false, null)} 既关掉了淡入，又不会因为 {@code null} 抛 NPE。</p>
 *
 * <p>本类<b>不覆写任何行为</b> —— 它就是个「构造参数改写器」。</p>
 */
public class SkipLoadingTitleBridgeScreen extends TitleScreen
{
    public SkipLoadingTitleBridgeScreen()
    {
        // 第 1 个参数 fade=false：干掉回到标题界面时的 1 秒淡入
        // 第 2 个参数 LogoRenderer=null：走原版默认 logo（1.21.11 里是 null-safe 的）
        super(false, null);
    }
}
