package ink.xiuming.xtweak.feature.opt;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * <b>光影兼容（高亮/选区）</b> —— 把本模组与 MaLiLib 系模组用的原版渲染管线，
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

            int count = 0;
            // 方框填充 / 四边形 / 三角扇 / 点：MaLiLib、Litematica 与本模组的高亮都用这几条
            count += assignOne(assign, api, basic, RenderPipelines.DEBUG_FILLED_BOX);
            count += assignOne(assign, api, basic, RenderPipelines.DEBUG_QUADS);
            count += assignOne(assign, api, basic, RenderPipelines.DEBUG_TRIANGLE_FAN);
            count += assignOne(assign, api, basic, RenderPipelines.DEBUG_POINTS);
            // 线框：本模组四类高亮里绝大多数几何都是线（范围填充选区、容器填充、活塞描边、
            // 睡眠怪物方框），光影包不覆盖 LINES 时它们会整片消失，比填充更常见。
            count += assignOne(assign, api, basic, RenderPipelines.LINES);
            count += assignOne(assign, api, basic, RenderPipelines.LINES_TRANSLUCENT);

            if (count > 0)
            {
                INSTALLED.set(true);
                XtweakLog.info("光影兼容", "注册管线",
                        "已把 {} 条原版调试/线框渲染管线映射到 Iris 的 BASIC program"
                                + "（修复 Missing program minecraft:pipeline/debug_filled_box 与 LINES）", count);
            }
        }
        catch (Throwable throwable)
        {
            if (!warned)
            {
                warned = true;
                XtweakLog.warn("光影兼容", "注册失败",
                        "Iris API 不可用或版本不兼容，本次不注册调试管线（不影响游戏，仅调试框可能不显示）",
                        throwable);
            }
        }
    }

    /** 光影包切换后重新注册（Iris 重建覆盖列表时用）。 */
    public static void reinstall()
    {
        if (!isEnabled() || !ModRequirements.isLoaded("iris"))
        {
            return;
        }

        INSTALLED.set(false);
        install();
    }

    /** 反射调用 {@code IrisApi.isShaderPackInUse()}；失败只代表「当前判断不了」。 */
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
        }
        catch (Throwable ignored)
        {
            // Iris 版本内部改动：当作「判断不了」，不重装，也不影响已安装的映射
        }

        return false;
    }

    private static int assignOne(Method assign, Object api, Object program,
            com.mojang.blaze3d.pipeline.RenderPipeline pipeline)
    {
        try
        {
            assign.invoke(api, pipeline, program);
            return 1;
        }
        catch (Throwable ignored)
        {
            return 0;
        }
    }
}
