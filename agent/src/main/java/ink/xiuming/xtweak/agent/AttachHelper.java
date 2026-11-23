package ink.xiuming.xtweak.agent;

import com.sun.tools.attach.VirtualMachine;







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
