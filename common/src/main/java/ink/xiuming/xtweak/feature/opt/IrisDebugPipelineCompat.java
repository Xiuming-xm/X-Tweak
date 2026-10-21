package ink.xiuming.xtweak.feature.opt;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * <b>Iris 调试管线兼容</b> —— 把本模组与 MaLiLib 系模组用的原版渲染管线，
 * 映射到光影包实际实现的 program 上。
 *
 * <h2>问题</h2>
 *
 * <p>Iris 开着光影包时，会按自己的「覆盖列表」重定向原版 {@code RenderPipeline}。
 * 原版 1.21.11 的 {@code RenderPipelines.DEBUG_FILLED_BOX}（{@code RenderTypes.debugFilledBox()}）
 * 与 {@code LINES}（{@code RenderTypes.lines()}）不在部分光影包的覆盖列表里，Iris 会打印
 * {@code Missing program minecraft:pipeline/debug_filled_box}，并让使用它的几何
 * （Litematica 选区框、X-Tweak 的各类方框高亮等）整片画不出来。</p>
 *
 * <h2>修法（Iris 官方 API，不依赖任何第三方库）</h2>
 *
 * <p>Iris 提供了 {@code IrisApi.assignPipeline(RenderPipeline, IrisProgram)}，
 * 让第三方模组把自己用的管线映射到光影包已实现的 program 上。本类把原版几条
 * 调试/线框管线统一映射到 {@code IrisProgram.BASIC}，Iris 不再认为「缺 program」，
 * 几何恢复绘制。</p>
 *
 * <p>覆盖的管线：{@code DEBUG_FILLED_BOX}、{@code DEBUG_QUADS}、{@code DEBUG_TRIANGLE_FAN}、
 * {@code DEBUG_POINTS}、{@code LINES}、{@code LINES_TRANSLUCENT}。后两条是本模组高亮的主体
 * （范围填充选区、容器填充、活塞描边、睡眠怪物方框都是线框）。</p>
 *
 * <p><b>为什么用反射</b>：X-Tweak 不硬依赖 Iris（玩家可以只装原版）。反射只在
 * {@code iris} 模组存在时执行；类缺失/版本内部改动都会被 catch 住，不影响启动。
 * 通过 {@link OptRuntimeTicker} 每 tick 轻量轮询「光影包是否启用」，
 * 在光影包启用 / 重新进入服务器后重新注册一次。</p>
 *
 * <p><b>这不是完整的光影兼容</b>：映射之后几何仍然由光影的 program 绘制，
 * 颜色会受雾/曝光等影响；Litematica 投影本体也仍被光影照亮。
 * 要做到「颜色完全不被改写」，需要把几何画进独立的 RenderTarget、在光影画完后
 * 按深度合回——那是另一套渲染管线（自建 RenderPass + 深度种子 + 合成着色器），
 * 不属于本功能的量级。</p>
 */
public final class IrisDebugPipelineCompat
{
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicBoolean PROBED = new AtomicBoolean(false);

    private static Method isPackInUse;
    private static boolean lastPackInUse;
    private static boolean warned;
    private static boolean pollWarned;
    private static int ticks;

    private IrisDebugPipelineCompat()
    {
    }

    /** 总开关（{@code irisDebugPipelineFix}）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.IRIS_DEBUG_PIPELINE_FIX.getBooleanValue();
    }

    /** 由 {@link OptRuntimeTicker} 每 tick 调用：负责首次安装与光影包切换后的重装。 */
    public static void tick()
    {
        if (!isEnabled() || !ModRequirements.isLoaded("iris"))
        {
            return;
        }

 ticks++;

        // 给 Iris 留出初始化时间；之后每 20 tick 轮询一次「光影包是否启用」
        if (ticks < 40 || ticks % 20 != 0)
        {
            return;
        }

        boolean packInUse = pollPackInUse();

        if (packInUse && !INSTALLED.get())
        {
            install();
        }
        else if (packInUse && !lastPackInUse)
        {
            // 光影包从关→开：Iris 可能重建了覆盖列表，重新注册一次
            reinstall();
        }

        lastPackInUse = packInUse;
    }

    /** 安装一次（幂等）；没有 Iris / 开关关闭时直接返回。 */
    public static void install()
    {
        if (!isEnabled() || !ModRequirements.isLoaded("iris") || INSTALLED.get())
        {
            return;
        }

        try
        {
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            Class<?> programClass = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");

            @SuppressWarnings({"rawtypes", "unchecked"})
            Object basic = Enum.valueOf((Class) programClass, "BASIC");

            Method assign = apiClass.getMethod("assignPipeline",
                    com.mojang.blaze3d.pipeline.RenderPipeline.class, programClass);

            int assigned = 0;
            int already = 0;
            int failed = 0;

            // 方框填充 / 四边形 / 三角扇 / 点：MaLiLib、Litematica 与本模组的高亮都用这几条
            // 线框：本模组四类高亮里绝大多数几何都是线（范围填充选区、容器填充、活塞描边、
            // 睡眠怪物方框），光影包不覆盖 LINES 时它们会整片消失，比填充更常见。
            RenderPipeline[] pipelines = {
                    RenderPipelines.DEBUG_FILLED_BOX,
                    RenderPipelines.DEBUG_QUADS,
                    RenderPipelines.DEBUG_TRIANGLE_FAN,
                    RenderPipelines.DEBUG_POINTS,
                    RenderPipelines.LINES,
                    RenderPipelines.LINES_TRANSLUCENT };

            for (RenderPipeline pipeline : pipelines)
            {
                int result = assignOne(assign, api, basic, pipeline);

                if (result == RESULT_ASSIGNED)
                {
                    ++assigned;
                }
                else if (result == RESULT_ALREADY)
                {
                    ++already;
                }
                else
                {
                    ++failed;
                }
            }

            if (assigned + already > 0)
            {
                INSTALLED.set(true);
                XtweakLog.info("Iris 调试管线兼容", "注册管线",
                        "已把 {} 条原版调试/线框渲染管线映射到 Iris 的 BASIC program"
                                + "（修复 Missing program minecraft:pipeline/debug_filled_box 与 LINES）；"
                                + "其中 {} 条此前已由 Iris 自己建立过映射，跳过",
                        assigned + already, already);
            }
            else
            {
                // 一条都没装上 ⇒ 多半是 Iris 版本变了（API 名字/签名不对）。
                // 记一次，之后不再每 20 tick 重试（否则会一直抛异常刷日志）。
                if (!warned)
                {
                    warned = true;
                    XtweakLog.warn("Iris 调试管线兼容", "注册失败",
                            "Iris API 可用，但 {} 条管线的映射全部失败"
                                    + "（Iris 版本内部结构可能变了）；"
                                    + "本次不再重试，光影下的调试框可能不显示（不影响游戏）",
                            failed);
                }
            }
        }
        catch (Throwable throwable)
        {
            if (!warned)
            {
                warned = true;
                XtweakLog.warn("Iris 调试管线兼容", "注册失败",
                        "Iris API 不可用或版本不兼容，本次不注册调试管线（不影响游戏，仅调试框可能不显示）",
                        throwable);
            }
        }
    }

    /**
     * 光影包切换后重新注册（Iris 重建覆盖列表时用）。
     *
     * <p>注意：Iris 的 {@code assignPipeline} 不允许覆盖已有映射（会抛
     * {@code IllegalStateException}）。本方法把「已存在」当成「已就绪」，
     * 所以重装是安全的、幂等的 —— 不会因为重复调用而永远处于「没装上」的状态。</p>
     */
    public static void reinstall()
    {
        if (!isEnabled() || !ModRequirements.isLoaded("iris"))
        {
            return;
        }

        INSTALLED.set(false);
        install();
    }

    /**
     * 反射调用 {@code IrisApi.isShaderPackInUse()}；失败只代表「当前判断不了」。
     *
     * <p>失败时<b>记一条 WARN</b>（只记一次）：原来这里是静默 {@code return false}，
     * 于是「判断不了」和「光影包没开」完全分不开 —— 兼容层永远不装，玩家也永远
     * 不知道为什么这个功能像是没生效。</p>
     */
    private static boolean pollPackInUse()
    {
        try
        {
            if (isPackInUse == null && !PROBED.get())
            {
                PROBED.set(true);
                Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object api = apiClass.getMethod("getInstance").invoke(null);
                isPackInUse = apiClass.getMethod("isShaderPackInUse");
                return (boolean) isPackInUse.invoke(api);
            }

            if (isPackInUse != null)
            {
                Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object api = apiClass.getMethod("getInstance").invoke(null);
                return (boolean) isPackInUse.invoke(api);
            }

            // 探测过一次且没拿到方法 ⇒ 以后都不会有
            if (!pollWarned)
            {
                pollWarned = true;
                XtweakLog.warn("Iris 调试管线兼容", "状态探测",
                        "Iris 的 isShaderPackInUse() 取不到，光影包是否启用无法判断；"
                                + "本功能不会自动注册管线（不影响游戏）");
            }
        }
        catch (Throwable ignored)
        {
            // Iris 版本内部改动：当作「判断不了」，不重装，也不影响已安装的映射
            if (!pollWarned)
            {
                pollWarned = true;
                XtweakLog.warn("Iris 调试管线兼容", "状态探测",
                        "Iris 的 isShaderPackInUse() 调用失败，光影包是否启用无法判断；"
                                + "本功能不会自动注册管线（不影响游戏）");
            }
        }

        return false;
    }

    /** 注册结果：本次真的注册成功。 */
    private static final int RESULT_ASSIGNED = 1;

    /** 注册结果：Iris 之前已经给这条管线建过映射，跳过即可。 */
    private static final int RESULT_ALREADY = 2;

    /** 注册结果：真失败（API 变了 / 反射调用不通）。 */
    private static final int RESULT_FAILED = 0;

    /**
     * 注册一条管线。
     *
     * <h2>为什么必须区分「已注册过」和「注册失败」</h2>
     *
     * <p>Iris 的 {@code IrisPipelines.assignPipeline} 在「这条管线已经有映射」时
     * <b>抛 {@code IllegalStateException}</b>（字节码：
     * {@code coreShaderMap.containsKey(pipeline) → throw}）。
     * 而反射调用会把目标异常包成 {@link InvocationTargetException} ——
     * 不拆开看就会把「已经注册过」当成「注册失败」。</p>
     *
     * <p>这个区别是致命的：2026-10-21 之前本方法把异常一律吞掉并返回 0，
     * 于是 {@code install()} 认为「一条都没装上」→ 标志位永远为 false →
     * 每 20 tick 重试一次，永远装不上，而且日志里什么线索都没有。</p>
     *
     * @return {@link #RESULT_ASSIGNED} / {@link #RESULT_ALREADY} / {@link #RESULT_FAILED}
     */
    private static int assignOne(Method assign, Object api, Object program,
            com.mojang.blaze3d.pipeline.RenderPipeline pipeline)
    {
        try
        {
            assign.invoke(api, pipeline, program);
            return RESULT_ASSIGNED;
        }
        catch (InvocationTargetException e)
        {
            // 拆包：反射调用抛出的目标异常在 getCause() 里
            Throwable cause = e.getCause();

            if (cause instanceof IllegalStateException)
            {
                // Iris 已经给这条管线建过映射 ⇒ 已经有 program 可用，不需要再注册
                return RESULT_ALREADY;
            }

            return RESULT_FAILED;
        }
        catch (Throwable ignored)
        {
            return RESULT_FAILED;
        }
    }
}
