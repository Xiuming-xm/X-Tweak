package ink.xiuming.xtweak.feature.fix;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class RenderCrashGuard
{
    private static final String LOG_TAG = "常见崩溃拦截";

    private static final long REPORT_INTERVAL_MS = 10_000L;

    private static final Map<String, Long> REPORTED = new HashMap<>();

    private static int total;

    private RenderCrashGuard()
    {
    }

    public static boolean onFlushFailure(RenderType type, Throwable error)
    {
        if (error == null)
        {
            return false;
        }

        if (!CrashGuard.isEnabled())
        {
            return false;
        }

        if (error instanceof VirtualMachineError || error instanceof InterruptedException)
        {
            return false;
        }

        ++total;

        String key = (type == null ? "?" : typeName(type)) + "|" + error.getClass().getName()
                + "|" + readableMessage(error);
        long now = System.currentTimeMillis();
        Long last = REPORTED.get(key);
        boolean shouldReport = last == null || now - last >= REPORT_INTERVAL_MS;

        if (shouldReport)
        {
            REPORTED.put(key, now);
            report(type, error);
        }

        return true;
    }

    public static String summary()
    {
        return "已拦截渲染缓冲失败 " + total + " 次";
    }


    private static void report(RenderType type, Throwable error)
    {
        String kind = error.getClass().getSimpleName();
        String message = readableMessage(error);
        String pipeline = typeName(type);
        String where = cameraPosition();
        Set<String> sources = GeometrySources.recentOf(type);
        String lastSource = GeometrySources.lastOf(type);
        double[] lastPos = GeometrySources.lastPositionOf(type);

        String owner = sources.isEmpty()
                ? "其它模组（本模组最近没有向这条管线提交几何）"
                : "本模组（X-Tweak）：" + String.join("、", sources);

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player != null)
        {
            MutableComponent line = Component.literal("【常见崩溃拦截】渲染缓冲区出错，已跳过这一层绘制：")
                    .withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(kind + (message.isEmpty() ? "" : "：" + message))
                            .withStyle(ChatFormatting.GRAY))
                    .append(Component.literal("\n管线：" + pipeline).withStyle(ChatFormatting.AQUA))
                    .append(Component.literal("｜位置：" + where).withStyle(ChatFormatting.AQUA))
                    .append(Component.literal("\n可能来源：" + owner).withStyle(ChatFormatting.AQUA));

            if (lastSource != null && lastPos != null)
            {
                line = line.append(Component.literal(
                        "（最后一次提交：" + lastSource + " @ "
                                + fmt(lastPos[0]) + " / " + fmt(lastPos[1]) + " / " + fmt(lastPos[2]) + "）")
                        .withStyle(ChatFormatting.GRAY));
            }

            try
            {
                player.displayClientMessage(line, false);
            }
            catch (RuntimeException | LinkageError ignored)
            {
            }
        }

        XtweakLog.warn(LOG_TAG, "渲染缓冲",
                "已拦截并跳过这一层（游戏继续运行）｜管线={}｜异常={}: {}｜渲染位置={}｜可能来源={}"
                        + "｜最后提交={}｜栈={}",
                pipeline, error.getClass().getName(), message, where, owner, lastSource,
                keyFrames(error));
    }


    private static String typeName(RenderType type)
    {
        if (type == null)
        {
            return "未知管线";
        }

        String location;

        try
        {
            location = type.pipeline() == null ? null : type.pipeline().getLocation().toString();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            location = null;
        }

        String format;

        try
        {
            format = type.format() == null ? null : type.format().toString();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            format = null;
        }

        if (location == null)
        {
            location = type.toString();
        }

        return format == null ? location : location + "（顶点格式 " + format + "）";
    }

    private static String cameraPosition()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null || player.level() == null)
        {
            return "未知（不在世界里）";
        }

        return player.level().dimension().identifier().toString()
                + " " + fmt(player.getX()) + " / " + fmt(player.getY()) + " / " + fmt(player.getZ());
    }

    private static String fmt(double value)
    {
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    private static String readableMessage(Throwable error)
    {
        String message = error.getMessage();

        if (message == null || message.isBlank())
        {
            return "";
        }

        message = message.replace('\n', ' ').replace('\r', ' ').trim();

        return message.length() > 120 ? message.substring(0, 120) + "…" : message;
    }

    private static String keyFrames(Throwable error)
    {
        StackTraceElement[] frames = error.getStackTrace();

        if (frames == null || frames.length == 0)
        {
            return "无栈帧";
        }

        StringBuilder builder = new StringBuilder();
        int taken = 0;

        for (StackTraceElement frame : frames)
        {
            String className = frame.getClassName();

            if (className.startsWith("java.")
                    || className.startsWith("jdk.")
                    || className.startsWith("sun.")
                    || className.startsWith("org.spongepowered.")
                    || className.startsWith("com.llamalad7."))
            {
                continue;
            }

            if (taken > 0)
            {
                builder.append(" <- ");
            }

            builder.append(className).append('.').append(frame.getMethodName())
                    .append(':').append(frame.getLineNumber());

            if (++taken >= 6)
            {
                break;
            }
        }

        return taken == 0 ? "无有效栈帧" : builder.toString();
    }
}
