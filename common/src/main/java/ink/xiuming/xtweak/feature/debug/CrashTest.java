package ink.xiuming.xtweak.feature.debug;

/**
 * 「触发崩溃测试」的崩溃触发器：排队一次，然后在下一个客户端 tick 里抛未捕获异常。
 *
 * <p>为什么不在按钮回调里直接调 {@code Minecraft.emergencySaveAndCrash(...)}：
 * 那条链是 {@code emergencySaveAndCrash -> crash(Minecraft, File, CrashReport) -> saveReport + System.exit(-1)}，
 * 全程不抛异常，NotEnoughCrashes 之类的崩溃拦截根本拿不到控制权，只会静默结束进程。</p>
 *
 * <p>从 {@code Minecraft.tick()} 抛异常则会穿过 {@code runTick}（内部没有 try/catch），
 * 落到 {@code Minecraft.run()} 的 catch 里；NEC 正是在那两个 catch 上把 CrashReport 接走并显示崩溃界面，
 * 所以这条路径才能验证「崩溃拦截 + 崩溃报告 + 下次启动恢复」。</p>
 */
public final class CrashTest
{
    private static volatile boolean pending;

    private CrashTest()
    {
    }

    /** 排队一次崩溃：点击按钮时调用，真正抛异常发生在下一个客户端 tick。 */
    public static void schedule()
    {
        pending = true;
        System.out.println("[X-Tweak] crashTest: 已排队，下一个客户端 tick 抛异常（等待崩溃拦截接管）");
    }

    /** 客户端 tick HEAD 调用：只在排队过时抛异常。 */
    public static void tick()
    {
        if (!pending)
        {
            return;
        }

        pending = false;

        throw new IllegalStateException("X-Tweak 调试崩溃（由「触发崩溃测试」触发）");
    }
}
