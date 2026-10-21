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

/**
 * <b>渲染崩溃拦截</b> —— 「常见崩溃拦截」在渲染管线这一层的延伸。
 *
 * <h2>它拦的是什么</h2>
 *
 * <p>顶点缓冲在<b>刷新</b>时才会发现顶点写坏了。典型症状：</p>
 * <pre>
 * java.lang.IllegalStateException: Missing elements in vertex: Normal, LineWidth
 *   at BufferBuilder.endVertex
 *   at VertexConsumerProvider$Immediate.draw
 *   at GuiRenderer.prepare
 * </pre>
 *
 * <p>这类异常有三个特点，让它特别难查：</p>
 * <ul>
 *   <li><b>写的地方和崩的地方隔了一帧</b>：顶点是世界渲染阶段写的，异常却到
 *       GUI 阶段刷缓冲时才抛，栈里完全看不出是谁写的；</li>
 *   <li><b>栈全是原版</b>：{@code BufferBuilder} / {@code GuiRenderer} 都是原版类，
 *       光看栈会以为是原版的问题；</li>
 *   <li><b>会反复发生</b>：只要还有模组每帧往同一条管线写坏顶点，就每帧崩一次。</li>
 * </ul>
 *
 * <h2>怎么拦</h2>
 *
 * <p>拦截点在 {@code MultiBufferSource$BufferSource.endBatch(RenderType, BufferBuilder)} 里
 * 的 {@code BufferBuilder.build()} 调用（见 {@code MultiBufferSourceMixin}）。
 * 原版在这条路径上的行为是：</p>
 * <pre>
 * build() 抛异常 ⇒ MeshData 为空 ⇒ 这一层不画 ⇒ 其余渲染照常
 * </pre>
 *
 * <p>所以「catch 住异常并当作这一层没画」与原版的失败路径<b>完全等价</b>，
 * 不会留下半成品状态：{@code startedBuilders.remove(type)} 在 {@code build()} 之前
 * 就执行了，出错的缓冲已经被丢弃，下一帧会新建一个干净的。</p>
 *
 * <h2>报告什么</h2>
 *
 * <p>聊天栏给玩家一行能看懂的话，日志给开发者能定位的话：</p>
 * <ul>
 *   <li>异常类型与消息（消息里通常直接写着「缺了哪些顶点元素」）；</li>
 *   <li>是哪条管线（{@code RenderType} 的 location）与它的顶点格式；</li>
 *   <li><b>渲染位置</b>：相机所在维度与坐标；</li>
 *   <li><b>渲染原因 / 所属功能</b>：本模组里最近谁往这条管线提交过几何
 *       （靠 {@link GeometrySources} 登记），以及最后提交者的位置。</li>
 * </ul>
 *
 * <p><b>同一个问题只提示一次</b>（之后每 {@value #REPORT_INTERVAL_MS} 毫秒才允许再提示一次），
 * 否则每帧刷屏。但拦截本身是<b>一直生效</b>的：坏的那一层每帧都会被跳过，
 * 游戏照常运行，只是那一层画不出来。</p>
 *
 * <h2>边界</h2>
 *
 * <ul>
 *   <li><b>开关关着时完全不拦</b>（异常照常抛出，游戏照原版崩）—— 「关掉即原版」；</li>
 *   <li>{@link VirtualMachineError} / {@link InterruptedException} 不拦；</li>
 *   <li>归因是<b>推断</b>不是定论：别的模组也可能往同一条管线写几何，
 *       报告里的「可能来源」只代表「本模组最近也用过这条管线」。</li>
 * </ul>
 */
public final class RenderCrashGuard
{
    private static final String LOG_TAG = "常见崩溃拦截";

    /** 同一个问题多久允许再提示一次（毫秒）。 */
    private static final long REPORT_INTERVAL_MS = 10_000L;

    /** 已提示过的问题 → 上次提示时刻。 */
    private static final Map<String, Long> REPORTED = new HashMap<>();

    /** 总拦截次数（诊断用）。 */
    private static int total;

    private RenderCrashGuard()
    {
    }

    /**
     * 处理一次「刷新顶点缓冲失败」。
     *
     * @param type  出错的是哪条管线（可能为 null）
     * @param error 捕获到的异常
     * @return {@code true} = 已拦下（调用方当作这一层没画）；{@code false} = 不该拦，交给调用方原样抛出
     */
    public static boolean onFlushFailure(RenderType type, Throwable error)
    {
        if (error == null)
        {
            return false;
        }

        // 开关关着 ⇒ 完全不介入，保持原版行为（游戏照原版崩）
        if (!CrashGuard.isEnabled())
        {
            return false;
        }

        // JVM 级错误 / 线程中断：不可拦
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

    /** 诊断：本次游戏一共拦了多少次。 */
    public static String summary()
    {
        return "已拦截渲染缓冲失败 " + total + " 次";
    }

    // ------------------------------------------------------------------
    // 报告
    // ------------------------------------------------------------------

    private static void report(RenderType type, Throwable error)
    {
        String kind = error.getClass().getSimpleName();
        String message = readableMessage(error);
        String pipeline = typeName(type);
        String where = cameraPosition();
        Set<String> sources = GeometrySources.recentOf(type);
        String lastSource = GeometrySources.lastOf(type);
        double[] lastPos = GeometrySources.lastPositionOf(type);

        // 归属判断：本模组最近也用过这条管线 ⇒ 嫌疑在本模组；否则多半是别的模组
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
                // 提示失败不影响拦截。
            }
        }

        XtweakLog.warn(LOG_TAG, "渲染缓冲",
                "已拦截并跳过这一层（游戏继续运行）｜管线={}｜异常={}: {}｜渲染位置={}｜可能来源={}"
                        + "｜最后提交={}｜栈={}",
                pipeline, error.getClass().getName(), message, where, owner, lastSource,
                keyFrames(error));
    }

    // ------------------------------------------------------------------
    // 各种小工具
    // ------------------------------------------------------------------

    /** 管线名：优先用 RenderType 的 location（读起来最直观）。 */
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

    /** 相机位置：维度 + 坐标。 */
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

    /** 异常消息压成单行、限长（避免超长消息塞满聊天栏）。 */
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

    /** 提取关键栈帧：只保留前 6 个「非框架内部」的帧。 */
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
