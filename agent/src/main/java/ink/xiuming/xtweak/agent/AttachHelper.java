package ink.xiuming.xtweak.agent;

import com.sun.tools.attach.VirtualMachine;

/**
 * 独立的 attach 辅助进程。
 *
 * <p>JVM 不允许进程 attach 自己，所以宿主 mod 用 {@code java -cp 本jar AttachHelper <pid> <agentjar>}
 * 起一个短命子进程，由它把 agent 加载进游戏进程，然后立刻退出。</p>
 */
public final class AttachHelper
{
    private AttachHelper()
    {
    }

    public static void main(String[] args)
    {
        if (args.length < 2)
        {
            System.err.println("用法: AttachHelper <pid> <agent-jar>");
            System.exit(2);
            return;
        }

        try
        {
            VirtualMachine machine = VirtualMachine.attach(args[0]);

            try
            {
                machine.loadAgent(args[1]);
            }
            finally
            {
                machine.detach();
            }

            System.exit(0);
        }
        catch (Throwable throwable)
        {
            System.err.println("attach 失败：" + throwable);
            throwable.printStackTrace();
            System.exit(1);
        }
    }
}
