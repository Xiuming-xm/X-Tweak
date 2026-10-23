package ink.xiuming.xtweak.feature.fix;

import org.lwjgl.glfw.GLFW;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.input.KeyEvent;

/**
 * <b>按键绑定连点修复</b> —— 把攻击/交互键重新绑定到键盘之后，长按会高频点击。
 *
 * <h2>1. 玩家看到的现象</h2>
 *
 * <p>默认攻击/交互键是鼠标左/右键，长按是「持续挖掘 / 持续放置」，节奏由每 tick 的逻辑决定。
 * 一旦把这两个键改绑到键盘（比如 {@code K}），同一个长按动作就变成了<b>高频连点</b>：
 * 一秒钟里冒出几十次攻击/使用，明显快过「按住不放」该有的节奏。</p>
 *
 * <h2>2. 原版为什么会有这个 bug（字节码依据）</h2>
 *
 * <p>根因是「GLFW 的按键自动重复事件和真正的按下事件，在按键绑定的计数上没有区分」。
 * 四份字节码拼起来就是完整链路（{@code javap -p -c}，1.21.11 官方映射 jar）：</p>
 *
 * <h3>① GLFW 的键盘回调把 action 原样透传，重复事件没有被过滤</h3>
 * <pre>
 * KeyboardHandler.method_22676(JIII I)V      ← 真正的 GLFW 键盘回调
 *    0: new KeyEvent(key, scancode, modifiers)
 *   20: iload 5                              ← 第 5 个形参就是 action（1=按下、2=自动重复、0=松开）
 *   24: invokedynamic ... run:(...;JILnet/minecraft/client/input/KeyEvent;)Ljava/lang/Runnable;
 *           ↓ 交给 minecraft.execute，原样往后送
 * KeyboardHandler.method_22678(JILnet/minecraft/client/input/KeyEvent;)V
 *    5: invokevirtual keyPress:(JILnet/minecraft/client/input/KeyEvent;)V
 * </pre>
 *
 * <h3>② keyPress 里「非松开」全都算一次点击</h3>
 * <pre>
 * KeyboardHandler.keyPress:
 *  971: iload_3 / 972: ifne 982              ← action != 0 就往下走（1 与 2 都进）
 * 1238: aload 11 / 1240: iconst_1
 * 1241: invokestatic KeyMapping.set:(...InputConstants$Key;Z)V      ← 置「按下」
 * 1244: aload 11
 * 1246: invokestatic KeyMapping.click:(...InputConstants$Key;)V     ← 记一次点击
 * </pre>
 *
 * <h3>③ clickCount 无条件 +1，没有任何重复保护</h3>
 * <pre>
 * KeyMapping.click(Key) → forAllKeyMappings → method_74182(KeyMapping):
 *  527: dup / 529: getfield clickCount:I / 530: iconst_1 / 531: iadd / 532: putfield clickCount:I
 * </pre>
 * <p>对比一下 {@code KeyMapping.set}/{@code setDown}：它们只写 {@code isDown} 布尔，
 * 重复置 true 是无害的 —— <b>出问题的只有 {@code clickCount} 被反复累加</b>。</p>
 *
 * <h3>④ 累加出来的点击在同一个 tick 里被一次性抽干</h3>
 * <pre>
 * Minecraft.handleKeybinds:
 *  699..719: while (keyAttack.consumeClick()) { flag |= startAttack(); }
 *  722..739: while (keyUse.consumeClick())    { startUseItem(); }
 * </pre>
 * <p>{@code consumeClick()} 每返回一次 true 就把 {@code clickCount} 减 1，所以一个 tick 内
 * 积压了 N 次重复，就会连打 N 发 {@code startAttack()} / {@code startUseItem()} ——
 * 这就是「高频点击」的来源（比 1 次/tick 的正常按住节奏快得多）。</p>
 *
 * <h3>⑤ 为什么鼠标绑定完全正常</h3>
 * <p>鼠标走的是 {@code MouseHandler.onButton}，那是 GLFW 的<b>鼠标按键</b>回调，只有按下/松开两种
 * action，操作系统不会为鼠标按键产生自动重复；{@code KeyMapping.click} 因此一次物理点击只被调用一次。
 * 所以这个 bug 只在「键盘绑定 + 长按」这一种组合下出现。</p>
 *
 * <h2>3. 修法（本工程为什么这么做）</h2>
 *
 * <p>判定条件收得很紧，四条同时成立才算「多余的那一发」：</p>
 *
 * <pre>
 * action == GLFW_REPEAT(2)           ① 只拦自动重复
 *   && minecraft.screen == null      ② 界面里一律放行（列表滚动、Tab 导航要靠原版连发）
 *   && 该事件匹配 keyAttack / keyUse ③ 只认这两个绑定
 *   && 该绑定此刻 isDown()           ④ 确认「按下」这一发已经处理过了
 * </pre>
 *
 * <p><b>作用面只限于「那一次 {@code KeyMapping.click} 不执行」</b> ——
 * {@code keyPress} 的其余部分（包括开头偏移 20–27 的
 * {@code FramerateLimitTracker.onInputReceived()}，即 AFK 限帧的输入续期）一律照常执行。
 * 注入点的分工见 {@code mixin/KeybindRepeatFixMixin.java}：HEAD 只计算并记下这个判定，
 * 再由 {@code @Redirect} 决定那一次 {@code click} 跳不跳。这样做的影响面：</p>
 *
 * <ul>
 *   <li><b>鼠标绑定零影响</b>：{@link KeyMapping#matches(KeyEvent)} 只对
 *       {@code KEYSYM}/{@code SCANCODE} 类型的键返回 true，鼠标绑定必然返回 false；
 *       何况鼠标回调本来就不产生重复事件。</li>
 *   <li><b>其它正常按键零影响</b>：只匹配攻击/交互两个绑定。按住 {@code Q} 连发掉落、
 *       快捷栏 {@code 1..9}、背包、切换副手、{@code F3} 组合键等一律保持原版
 *       （它们同样依赖重复事件，动不得）。</li>
 *   <li><b>界面内零影响</b>：{@code screen != null} 时直接放行，方向键/Tab 的原版连发保留。</li>
 *   <li><b>单击零影响</b>：{@code action == 1} 永远不算「多余」，第一发按下照旧记一次点击。</li>
 *   <li><b>AFK 限帧零影响</b>：不再取消整个 {@code keyPress}，所以开头的
 *       {@code FramerateLimitTracker.onInputReceived()} 照常执行（上一版 HEAD cancel 会把它一起吃掉，
 *       那是本版修正的偏差）。</li>
 *   <li><b>长按仍然有效</b>：原版「按住不放」的正规通路走的是 {@code isDown()} 而不是
 *       {@code consumeClick()} —— {@code Minecraft.handleKeybinds} 偏移 798 起
 *       （{@code keyUse.isDown() && rightClickDelay == 0} → {@code startUseItem()}）
 *       与偏移 832 起（{@code screen == null && keyAttack.isDown()} → {@code continueAttack(...)}）。
 *       我们只跳过重复事件带来的那一发 {@code click}，{@code isDown} 在真正的按下事件里已经置为 true
 *       且全程不动，所以长按节奏与鼠标绑定完全一致。</li>
 * </ul>
 *
 * <p><b>开关关闭时</b>：{@link #isEnabled()} 为 false，{@link #shouldSuppressRepeatClick}
 * 第一行就返回 false；注入层的 HEAD 回调也第一行 return，那个布尔恒为 false，
 * 重定向处于是原样调用原方法，两处都对原版零影响。</p>
 *
 * <h2>4. 第二道防线：每 tick 最多生效一次（2026-10-23 追加）</h2>
 *
 * <p>根因层上线后实机反馈「仍然高频」。离线无法复现，因此追加一层<b>结果侧</b>兜底：
 * 在 {@code Minecraft.handleKeybinds} 里把攻击 / 交互两个绑定的
 * {@code consumeClick()} 重定向到 {@link #consumeCapped(KeyMapping)}，
 * <b>一个 tick 只放行一发</b>，多出来的 {@code clickCount} 静默清空
 * （否则会残留到后面的 tick，表现为「松手后还在攻击」）。</p>
 *
 * <p>这一层不依赖任何事件判定，所以它能覆盖「根因层漏判」的情况。
 * 按住节奏不受影响：原版「按住持续挖掘 / 放置」走的是
 * {@code keyAttack.isDown()} / {@code keyUse.isDown()} 那两条每 tick 一次的路径。
 * 注入点与 ordinal 取值见 {@code mixin/KeybindRepeatFixKeybindsMixin}。</p>
 *
 * <h3>怎么确认它真的在工作</h3>
 * <p>本类每 5 秒最多打一条 INFO（只在真的拦到东西时）：</p>
 * <pre>
 * [X-Tweak][INFO][按键绑定连点修复] 统计 | 近 5 秒：跳过键盘自动重复的多余点击 N 次、每 tick 限额丢弃 M 次
 * </pre>
 * <p>第一次介入时会先打一条「绑定 | 攻击键=…，交互键=…」，用来确认它看到的键位就是你改的那个。</p>
 */
public final class KeybindRepeatFix
{
    /** 日志里的功能标识（与配置 id 的中文名一致，便于在日志里一眼找到）。 */
    private static final String LOG_TAG = "按键绑定连点修复";

    /**
     * GLFW 按键回调的 {@code action} 取值：{@code 0 = RELEASE}、{@code 1 = PRESS}、
     * {@code 2 = REPEAT}（按住时操作系统自动重复）。
     *
     * <p>直接用 LWJGL 的 {@link GLFW#GLFW_REPEAT}（它本身是编译期常量，javac 会内联成字面量，
     * 不引入运行期依赖）：{@code KeyboardHandler.method_22676} 第 5 个形参就是这个值，
     * 写名字比写数字更不容易看错，也让「我们只拦 REPEAT」在代码里一眼可见。</p>
     */
    private static final int GLFW_ACTION_REPEAT = GLFW.GLFW_REPEAT;

    /** 诊断日志节流间隔（只在真的拦到东西时才打，最多一条 / 5 秒）。 */
    private static final long STATS_INTERVAL_MS = 5000L;

    /** 攻击键上一次「放行消耗」发生在哪个 player tick（防同 tick 多发）。 */
    private static int attackConsumeTick = Integer.MIN_VALUE;

    /** 交互键上一次「放行消耗」发生在哪个 player tick。 */
    private static int useConsumeTick = Integer.MIN_VALUE;

    /** 统计：被 {@code @Redirect} 跳过的重复点击次数。 */
    private static int skippedRepeatClicks;

    /** 统计：被「每 tick 一次」限额丢弃的点击次数。 */
    private static int cappedClicks;

    /** 上次打统计日志的时间。 */
    private static long lastStatsAt;

    /** 有没有打过「绑定表」那条一次性日志。 */
    private static boolean bindingsLogged;

    private KeybindRepeatFix()
    {
    }

    /** 开关是否打开（默认 false：不改原版行为的底线）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.KEYBIND_REPEAT_FIX.getBooleanValue();
    }

    /**
     * 这一次键盘事件是不是「多余的一发点击」，应当整段放行掉（不记 clickCount）。
     *
     * <p>由 mixin 注入在 {@code KeyboardHandler.keyPress} 的 HEAD 调用；返回值只被注入层记下，
     * 用来决定 {@code keyPress} 尾部那一次 {@code KeyMapping.click} 跳不跳（不取消整个方法）。</p>
     *
     * @param action GLFW 的 action（1=按下、2=自动重复、0=松开）
     * @param event  本次按键事件（带 key / scancode / modifiers）
     * @return true = 这次是键盘自动重复造成的多余点击，应当取消
     */
    public static boolean shouldSuppressRepeatClick(int action, KeyEvent event)
    {
        if (isEnabled() == false || action != GLFW_ACTION_REPEAT)
        {
            return false;
        }

        // 单功能容错：这里一旦出事只让「修复」失效，不能影响键盘输入本身
        return FeatureGuard.call(XTweakConfigs.Features.KEYBIND_REPEAT_FIX, "屏蔽键盘重复的多余点击",
                () -> wouldSpamClick(event), Boolean.FALSE);
    }

    private static boolean wouldSpamClick(KeyEvent event)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null)
        {
            return false;
        }

        // 界面里保留原版连发：列表要能按住方向键滚、Tab 要能按住切换焦点
        if (minecraft.screen != null)
        {
            return false;
        }

        Options options = minecraft.options;

        if (options == null)
        {
            return false;
        }

        // 只认「长按有持续语义」的两个绑定：攻击与交互
        return isHeldRepeat(options.keyAttack, event) || isHeldRepeat(options.keyUse, event);
    }

    /**
     * 该绑定此刻确实按着，而且这次事件正是它 —— 两条都成立才算「多余的那一发」。
     *
     * <p>{@code isDown()} 这一条是安全绳：万一某次真正的按下事件没走到
     * {@code KeyMapping.set(key, true)}（例如窗口失焦期间的按键），
     * 我们就<b>不</b>取消重复事件，让原版照旧处理 —— 宁可保留原版行为，
     * 也不能让某个键在异常情况下变成「永远没按过」。</p>
     */
    private static boolean isHeldRepeat(KeyMapping mapping, KeyEvent event)
    {
        if (mapping == null)
        {
            return false;
        }

        return mapping.isDown() && mapping.matches(event);
    }

    // ------------------------------------------------------------------
    // 第 2 道防线：每 tick 最多消耗一次攻击 / 交互点击
    // ------------------------------------------------------------------

    /**
     * 消费一次「攻击 / 交互」绑定的点击，但<b>每个 tick 最多放行一次</b>，多出来的静默丢弃。
     *
     * <h2>为什么还需要这一层</h2>
     * <p>上面那层（跳过重复事件带来的 {@code KeyMapping.click}）修的是<b>根因</b>，
     * 但它成立的前提是「我们确实把那一次重复事件识别出来了」。实机反馈「修了但观感仍是高频」，
     * 所以再加一层<b>结果侧</b>的兜底：不管多出来的 {@code clickCount} 是从哪来的
     * （GLFW 自动重复 / 别的模组 / 某次边界漏判），一个 tick 里只让<b>一发</b>变成真实动作。</p>
     *
     * <h2>为什么这不改变原版手感</h2>
     * <ul>
     *   <li><b>鼠标绑定</b>：一次物理点击只产生 1 个 clickCount，这里恒等于「放行」，零影响；</li>
     *   <li><b>键盘绑定</b>：按住时的「持续挖掘 / 持续放置」走的是
     *       {@code keyAttack.isDown()} / {@code keyUse.isDown()} 那两条每 tick 一次的路径，
     *       与 {@code consumeClick()} 无关 ⇒ <b>按住节奏完全不变</b>；</li>
     *   <li>人类在 1 tick（50 ms）内对同一个键点两次物理上做不到，所以限额不会吞掉正常连点。</li>
     * </ul>
     *
     * <p>被限额挡下的那些 clickCount 在这里<b>静默清空</b>（循环 {@code consumeClick()} 但不做动作），
     * 否则它们会残留到后面的 tick，表现为「松手后还在继续攻击」。</p>
     *
     * @param mapping 被重定向的那两个绑定（攻击 / 交互）
     * @return 与 {@code KeyMapping.consumeClick()} 同义：true = 本次消耗到了一发点击
     */
    public static boolean consumeCapped(KeyMapping mapping)
    {
        if (mapping == null)
        {
            return false;
        }

        if (isEnabled() == false)
        {
            return mapping.consumeClick();
        }

        try
        {
            return computeCapped(mapping);
        }
        catch (VirtualMachineError fatal)
        {
            throw fatal;
        }
        catch (Throwable throwable)
        {
            // 单功能容错：出事就永久退回原版「该消耗就消耗」，绝不让键盘输入卡住
            // （markFailed 只收功能标识字符串；一级开关的配置名就是它的功能标识）
            FeatureGuard.markFailed(XTweakConfigs.Features.KEYBIND_REPEAT_FIX.getName(),
                    "每 tick 限制一次按键点击", throwable);

            return mapping.consumeClick();
        }
    }

    private static boolean computeCapped(KeyMapping mapping)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.options == null)
        {
            return mapping.consumeClick();
        }

        Options options = minecraft.options;
        boolean attack = mapping == options.keyAttack;
        boolean use = mapping == options.keyUse;

        // 只管攻击 / 交互两个绑定；其它键（Q 连发掉落、快捷栏 1..9、拾取方块…）保持原版连发
        if (attack == false && use == false)
        {
            return mapping.consumeClick();
        }

        int tick = minecraft.player.tickCount;
        int lastTick = attack ? attackConsumeTick : useConsumeTick;

        if (lastTick == tick)
        {
            // 本 tick 已经放过一次 ⇒ 多出来的全部静默清空，不做任何动作
            int dropped = 0;

            while (mapping.consumeClick())
            {
                dropped++;
            }

            cappedClicks += Math.max(dropped, 1);
            logStatsIfDue(options);

            return false;
        }

        boolean consumed = mapping.consumeClick();

        if (consumed)
        {
            if (attack)
            {
                attackConsumeTick = tick;
            }
            else
            {
                useConsumeTick = tick;
            }
        }

        logStatsIfDue(options);

        return consumed;
    }

    // ------------------------------------------------------------------
    // 诊断日志
    // ------------------------------------------------------------------

    /**
     * 每隔 {@link #STATS_INTERVAL_MS} 把「拦了多少」打一条 INFO。
     *
     * <p>为什么要打：这个功能的「生效」在客户端是看不见的（它只是不再多发动作），
     * 出问题时光看现象没法区分「没修好」和「修了但本来就是原版节奏」。
     * 有这两行日志就能直接对账：跳过次数 &gt; 0 说明根因那层在工作；
     * 限额丢弃 &gt; 0 说明确实存在超额点击。只在真的拦到东西时打，最多一条 / 5 秒。</p>
     */
    private static void logStatsIfDue(Options options)
    {
        long now = System.currentTimeMillis();

        if (now - lastStatsAt < STATS_INTERVAL_MS)
        {
            return;
        }

        lastStatsAt = now;

        if (bindingsLogged == false)
        {
            bindingsLogged = true;
            XtweakLog.info(LOG_TAG, "绑定",
                    "攻击键={}，交互键={}（只有绑到非鼠标键时才可能出现重复点击）",
                    keyName(options.keyAttack), keyName(options.keyUse));
        }

        if (skippedRepeatClicks == 0 && cappedClicks == 0)
        {
            return;
        }

        XtweakLog.info(LOG_TAG, "统计",
                "近 {} 秒：跳过键盘自动重复的多余点击 {} 次、每 tick 限额丢弃 {} 次",
                STATS_INTERVAL_MS / 1000L, skippedRepeatClicks, cappedClicks);

        skippedRepeatClicks = 0;
        cappedClicks = 0;
    }

    /** 由 {@code @Redirect} 在「跳过那一次 {@code KeyMapping.click}」时调用，只做计数。 */
    public static void countSkippedRepeatClick()
    {
        skippedRepeatClicks++;
    }

    private static String keyName(KeyMapping mapping)
    {
        if (mapping == null)
        {
            return "<null>";
        }

        try
        {
            return mapping.getTranslatedKeyMessage().getString() + "(" + mapping.saveString() + ")";
        }
        catch (Throwable ignored)
        {
            return "<unknown>";
        }
    }
}
