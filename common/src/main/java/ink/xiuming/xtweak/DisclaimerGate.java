package ink.xiuming.xtweak;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;

/** 首次启动免责声明状态：同意后写一个标记文件，之后不再显示。 */
public final class DisclaimerGate
{
    private static Boolean accepted;

    private DisclaimerGate()
    {
    }

    private static Path marker()
    {
        return FabricLoader.getInstance().getConfigDir().resolve("xtweak").resolve("disclaimer_accepted.txt");
    }

    public static boolean isAccepted()
    {
        if (accepted == null)
        {
            accepted = Files.exists(marker());
        }

        return accepted;
    }

    public static void accept()
    {
        try
        {
            Files.createDirectories(marker().getParent());
            Files.writeString(marker(), "accepted", StandardCharsets.UTF_8);
        }
        catch (Exception ignored)
        {
        }

        accepted = Boolean.TRUE;
    }
}
