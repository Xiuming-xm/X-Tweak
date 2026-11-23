package ink.xiuming.xtweak.feature.debug;












public final class CrashTest
{
    private static volatile boolean pending;

    private CrashTest()
    {
    }

    
    public static void schedule()
    {
        pending = true;
        System.out.println("[X-Tweak] crashTest: 已排队，下一个客户端 tick 抛异常（等待崩溃拦截接管）");
    }

    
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
