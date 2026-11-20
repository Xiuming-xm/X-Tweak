package ink.xiuming.xtweak.feature.opt;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.renderer.RenderPipelines;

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

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.IRIS_DEBUG_PIPELINE_FIX.getBooleanValue();
    }

    public static void tick()
    {
        if (!isEnabled() || !ModRequirements.isLoaded("iris"))
        {
            return;
        }

 ticks++;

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
            reinstall();
        }

        lastPackInUse = packInUse;
    }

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

    public static void reinstall()
    {
        if (!isEnabled() || !ModRequirements.isLoaded("iris"))
        {
            return;
        }

        INSTALLED.set(false);
        install();
    }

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

    private static final int RESULT_ASSIGNED = 1;

    private static final int RESULT_ALREADY = 2;

    private static final int RESULT_FAILED = 0;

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
            Throwable cause = e.getCause();

            if (cause instanceof IllegalStateException)
            {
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
