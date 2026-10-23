package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;

/**
 * <b>按键覆盖修复</b>（配置里叫「按键覆盖修复」；实现上专治「长按丢弃时按别的键会停止丢弃」）
 * —— 按住丢弃键（默认 {@code Q}）时，<b>按固定节奏连续丢弃</b>，
 * 不再依赖操作系统的按键自动重复，所以「边走边丢」不会中断。
 *
 * <h2>1. 原版为什么会「按别的键就停止丢弃」</h2>
 *
 * <p>原版 {@code Minecraft.handleKeybinds}（intermediary {@code class_310.method_1508}）
 * 对丢弃的处理是一个<b>点击驱动</b>的循环（javap 实测偏移 508~555）：</p>
 * <pre>
 * 508: aload_0 / 509: getfield options / 512: getfield keyDrop
 * 515: invokevirtual KeyMapping.consumeClick()   ← 有「点击」才继续
 * 518: ifeq 558                                    ← 没有就结束
 * 525: player.isSpectator() → ifne 508            ← 旁观者跳过
 * 539: player.drop(Minecraft.hasControlDown())    ← Ctrl 按住 = 丢整堆
 * 552: player.swing(MAIN_HAND)
 * </pre>
 *
 * <p>而 {@code consumeClick()} 的计数只由键盘事件累加：<b>真正按下</b>那一发，
 * 以及之后操作系统送来的<b>自动重复</b>事件（GLFW {@code action = 2}）。
 * 也就是说，原版的「按住连丢」其实是<b>靠系统按键重复在驱动</b>。</p>
 *
 * <p>问题在于：<b>Windows 的按键自动重复只对「最近按下的那个键」生效</b>
 * （按住 A 再按 B，之后只有 B 会重复，A 不再产生重复事件）。
 * 所以「按住 Q 丢东西的时候按下 W 往前走」会让系统把重复转移到 W，
 * Q 的重复事件就此停止 ⇒ {@code consumeClick()} 再也拿不到点击 ⇒ <b>丢弃中断</b>。</p>
 *
 * <p>这不是 Minecraft 独有的现象，而是「所有靠系统按键重复来实现长按连发」的行为共有的缺陷：
 * 本工程之前修的「攻击/交互键绑到键盘后长按高频点击」是同一个根因的<b>另一种表现</b>
 * （那时重复事件太多了，这次是重复事件被别的键抢走了）。</p>
 *
 * <h2>2. 修法</h2>
 *
 * <ul>
 *   <li>在 {@code handleKeybinds} 的 <b>HEAD</b> 里，先把 {@code keyDrop} 的点击
 *       <b>全部吃掉</b>（原版那个循环于是什么都不做）—— 否则「系统重复 ~30/秒」
 *       与「本功能 ~N/秒」两套节奏会叠加；</li>
 *   <li>然后由本类按固定节奏调用原版完全相同的那两步：
 *       {@code player.drop(hasControlDown())} + {@code player.swing(MAIN_HAND)}。
 *       所以 {@code Ctrl+Q} 丢整堆、旁观者跳过、丢成功才挥手这些语义都保留。</li>
 * </ul>
 *
 * <p>节奏：按下立刻丢 1 个，之后等 {@code holdToDropInitialDelayMs}（模拟系统的重复延迟），
 * 再按 {@code holdToDropPerSecond} 持续丢。系统重复被抢走也不影响。</p>
 *
 * <p><b>默认关</b>；关闭时 HEAD 注入只多一次布尔判断，原版逐字不变。</p>
 */
public final class HoldToDropFix
{
    /** 上一次 {@code handleKeybinds} 时丢弃键是否按着（用来抓「按下」那一沿）。 */
    private static boolean wasDown;

    /** 本次按下的时间戳（毫秒）。 */
    private static long pressAt;

    /** 上一次真正丢弃的时间戳（毫秒）。 */
    private static long lastDropAt;

    private HoldToDropFix()
    {
    }

    /** 开关是否打开（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.HOLD_TO_DROP_FIX.getBooleanValue();
    }

    /**
     * 由 {@code mixin/HoldToDropFixMixin} 注入在 {@code Minecraft.handleKeybinds} 的 HEAD，
     * <b>每 tick 恰好一次</b>。
     */
    public static void onHandleKeybinds()
    {
        if (isEnabled() == false)
        {
            reset();

            return;
        }

        // 单功能容错：出事就永久跳过（之后原版循环照常工作，只是本修复失效）
        FeatureGuard.run(XTweakConfigs.Features.HOLD_TO_DROP_FIX, "按固定节奏连续丢弃",
                HoldToDropFix::compute);
    }

    private static void compute()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.options == null
                || minecraft.options.keyDrop == null)
        {
            reset();

            return;
        }

        KeyMapping drop = minecraft.options.keyDrop;

        // 把原版「靠系统按键重复驱动」的点击全部吃掉：本功能自己按固定节奏驱动。
        // 真正按下那一发也在这里被吃掉，由下面的「按下沿」补回来。
        boolean hadClick = false;

        while (drop.consumeClick())
        {
            hadClick = true;
        }

        // 界面里不丢（原版 keyPress 在界面打开时不会累加点击，这里只是双保险）
        if (minecraft.screen != null || minecraft.player.isSpectator())
        {
            reset();

            return;
        }

        boolean down = drop.isDown();
        long now = Util.getMillis();

        if (down == false)
        {
            // 极快的单击（按下与松开落在同一 tick）：补回那一发
            if (wasDown == false && hadClick)
            {
                dropOne(minecraft);
            }

            reset();

            return;
        }

        if (wasDown == false)
        {
            // 「按下」那一沿：立刻丢一发（与单击一次的表现一致）
            wasDown = true;
            pressAt = now;
            lastDropAt = now;
            dropOne(minecraft);

            return;
        }

        // 持续按住：先等「重复延迟」，再按设定速度连续丢
        long delay = Math.max(0L, PersonalConfig.HoldToDropFix.INITIAL_DELAY_MS.getIntegerValue());

        if (now - pressAt < delay)
        {
            return;
        }

        int perSecond = Math.max(1, PersonalConfig.HoldToDropFix.DROPS_PER_SECOND.getIntegerValue());
        long interval = Math.max(1L, 1000L / perSecond);

        if (now - lastDropAt < interval)
        {
            return;
        }

        lastDropAt = now;
        dropOne(minecraft);
    }

    /** 原版丢弃循环体的等价实现（连 Ctrl+Q 丢整堆、丢成功才挥手都照旧）。 */
    private static void dropOne(Minecraft minecraft)
    {
        if (minecraft.player.drop(minecraft.hasControlDown()))
        {
            minecraft.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private static void reset()
    {
        wasDown = false;
    }
}
