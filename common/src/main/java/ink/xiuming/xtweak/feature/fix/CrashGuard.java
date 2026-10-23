package ink.xiuming.xtweak.feature.fix;

import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigInteger;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * <b>常见崩溃拦截</b>（修复）—— 把「渲染失败 / 取值失败」这类可安全跳过的异常挡在客户端，
 * 让玩家能继续玩，同时<b>清楚地告诉玩家是哪个方块 / 实体出的问题</b>。
 *
 * <h2>它拦什么、绝不拦什么</h2>
 *
 * <p><b>只拦渲染层</b>（实体渲染、方块实体渲染）。理由是渲染是
 * <b>幂等、可重试、无副作用</b>的：这帧不画，下一帧再试，世界状态一点没变。</p>
 *
 * <p><b>绝不拦</b>：</p>
 * <ul>
 *   <li>世界逻辑 / 方块更新 / 实体 tick / 网络包 —— 吞掉会造成客户端与服务端不同步，
 *       比崩溃更难排查；</li>
 *   <li>{@link VirtualMachineError}（{@code OutOfMemoryError} / {@code StackOverflowError}）——
 *       JVM 已不可信，继续跑只会产生更诡异的状态，必须让它崩；</li>
 *   <li>{@code InterruptedException}。</li>
 * </ul>
 *
 * <h2>提示策略（不刷屏，但要能定位）</h2>
 *
 * <ul>
 *   <li><b>只在真的渲染到出错对象时提示</b>，不是每 tick 提示；</li>
 *   <li><b>同一个对象只提示一次</b>：第一次渲染到它出错 → 提示；之后继续出错 → 不再提示；</li>
 *   <li><b>玩家离开后再次渲染到它 → 会再提示一次</b>：靠 {@link #onClientTick()} 把
 *       「玩家已经离该对象超过 {@code crashGuardRepriseDistance} 格」的记录清掉。</li>
 * </ul>
 *
 * <h2>日志策略</h2>
 *
 * <p>聊天栏给玩家看「人能读懂的一行」；日志里给 AI / 开发者看「完整可诊断的一段」：
 * 异常类型、完整消息、关键栈帧、对象坐标。同一个对象**只写一次详细日志**，不刷屏。</p>
 */
public final class CrashGuard
{
    private static final String LOG_TAG = "常见崩溃拦截";

    /**
     * 已提示过的对象记录：key = 对象唯一键，value = 该对象的世界坐标。
     *
     * <p>存在这里 = 「已经提示过，不再提示」；玩家走远后由
     * {@link #onClientTick()} 删除 ⇒ 再回来会重新提示。</p>
     */
    private static final Map<String, double[]> notified = new LinkedHashMap<>();

    /** 总拦截次数（诊断用）。 */
    private static int total;

    /** 上次清理记录的 tick。 */
    private static long lastPruneTick;

    // ------------------------------------------------------------------
    // 配置
    // ------------------------------------------------------------------

    /** 功能开关（一级开关 {@code crashGuard}）。 */
    public static final ConfigBoolean ENABLED = new ConfigBoolean(
            "crashGuard", false,
            "常见崩溃拦截 —— 拦截「渲染失败 / 模型贴图取值失败 / 数值为 null」这类可安全跳过的异常，"
                    + "跳过这一次绘制并在聊天栏告诉你是哪个方块/实体出的问题"
                    + "[默认关；只拦渲染层，绝不吞世界逻辑或内存溢出]")
            .apply("xtweak.config");

    /**
     * 重新提示距离（格）：玩家离开出错对象超过这个距离后，再次接近会重新提示。
     *
     * <p>这就是「离开再回来就再提示」的判据。</p>
     */
    public static final ConfigInteger REPRISE_DISTANCE = new ConfigInteger(
            "crashGuardRepriseDistance", 32, 8, 256,
            "重新提示距离[格] —— 玩家离开出错对象超过这个距离，之后再接近会重新提示一次"
                    + "[默认 32，范围 8~256]")
            .apply("xtweak.config");

    /** 当前是否启用。 */
    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.CRASH_GUARD.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    /** 重新提示距离。 */
    public static int repriseDistance()
    {
        try
        {
            return Math.max(8, Math.min(256, REPRISE_DISTANCE.getIntegerValue()));
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return 32;
        }
    }

    // ------------------------------------------------------------------
    // 核心入口（两个重载：实体 / 方块实体）
    // ------------------------------------------------------------------

    /**
     * <b>实体渲染</b>失败时调用。
     *
     * @param where  发生位置（日志用，如 "实体渲染"）
     * @param entity 出错的实体（定位用；可为 null）
     * @param error  捕获到的异常
     * @return {@code true} = 拦下（调用方返回 null 跳过该实体）
     */
    public static boolean shouldCatch(String where, Entity entity, Throwable error)
    {
        if (error == null || isEnabled() == false || isFatal(error))
        {
            return false;
        }

        ++total;

        ResourceKey<Level> dimension = entity == null || entity.level() == null
                ? null : entity.level().dimension();
        String key = entityKey(dimension, entity);
        double[] at = entity == null ? null
                : new double[] { entity.getX(), entity.getY(), entity.getZ() };

        // 第一次渲染到这个对象出错 ⇒ 提示；已经提示过就静默。
        if (notified.putIfAbsent(key, at == null ? new double[] { 0, 0, 0 } : at) == null)
        {
            report(where, entityDesc(entity), error);
        }

        return true;
    }

    /**
     * <b>方块实体渲染</b>失败时调用。
     *
     * @param where       发生位置（如 "方块实体渲染"）
     * @param blockEntity 出错的方块实体（定位用；可为 null）
     * @param error       捕获到的异常
     * @return {@code true} = 拦下（调用方返回 null 跳过该方块实体）
     */
    public static boolean shouldCatch(String where, BlockEntity blockEntity, Throwable error)
    {
        if (error == null || isEnabled() == false || isFatal(error))
        {
            return false;
        }

        ++total;

        ResourceKey<Level> dimension = blockEntity == null || blockEntity.getLevel() == null
                ? null : blockEntity.getLevel().dimension();
        BlockPos pos = blockEntity == null ? null : blockEntity.getBlockPos();
        String key = blockKey(dimension, pos);
        double[] at = pos == null ? new double[] { 0, 0, 0 }
                : new double[] { pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D };

        if (notified.putIfAbsent(key, at) == null)
        {
            report(where, blockEntityDesc(blockEntity), error);
        }

        return true;
    }

    /**
     * <b>没有「具体对象」可归因的渲染失败</b>（粒子、贴图集、模型表、渲染器表……）。
     *
     * <p>2026-10-23 补充：用户实测过两条不是「某个实体渲染坏了」的崩溃 ——
     * 资源重载还没跑完时世界就开始渲染：</p>
     * <ul>
     *   <li>{@code EntityRenderDispatcher.shouldRender} 里渲染器表还没建好 ⇒ 拿到的渲染器是 null；</li>
     *   <li>{@code ParticleEngine.createParticle} 里贴图集 {@code sprites} 还是 null。</li>
     * </ul>
     *
     * <p>这类失败<b>没有实体/方块实体可以归因</b>，所以单独给一个「用字符串当去重键」的重载：
     * 同一个位置只提示一次，之后静默跳过。</p>
     *
     * @param where 发生位置（如 "粒子生成"）
     * @param key   去重键（同一个 key 只提示一次）
     * @param error 捕获到的异常
     * @return {@code true} = 拦下（调用方丢弃这一次绘制 / 创建）
     */
    public static boolean shouldCatch(String where, String key, Throwable error)
    {
        if (error == null || isEnabled() == false || isFatal(error))
        {
            return false;
        }

        ++total;

        String realKey = where + "|" + (key == null ? "?" : key);

        if (notified.putIfAbsent(realKey, new double[] { 0, 0, 0 }) == null)
        {
            report(where, key == null ? "未知对象" : key, error);
        }

        return true;
    }

    /** JVM 级错误 / 线程中断：不可拦。 */
    private static boolean isFatal(Throwable error)
    {
        return error instanceof VirtualMachineError || error instanceof InterruptedException;
    }

    // ------------------------------------------------------------------
    // 提示与日志
    // ------------------------------------------------------------------

    /**
     * 报告一次拦截：聊天栏一行「人看得懂」，日志一段「可诊断」。
     */
    private static void report(String where, String location, Throwable error)
    {
        String kind = error.getClass().getSimpleName();
        String message = readableMessage(error);

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player != null)
        {
            Component line = Component.literal("【常见崩溃拦截】" + where + "出错，已跳过：")
                    .withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(location).withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(
                            "（" + kind + (message.isEmpty() ? "" : "：" + message) + "）")
                            .withStyle(ChatFormatting.GRAY));

            try
            {
                // 第二参 false = 进聊天栏（用户要求「聊天栏提示」）
                player.displayClientMessage(line, false);
            }
            catch (RuntimeException | LinkageError ignored)
            {
                // 提示失败不影响拦截。
            }
        }

        XtweakLog.warn(LOG_TAG, where,
                "已拦截并跳过（游戏继续运行）｜对象={}｜异常={}: {}｜栈={}",
                location, error.getClass().getName(), message, keyFrames(error));
    }

    /**
     * 提取关键栈帧：只保留前 6 个「非框架内部」的帧。
     *
     * <p>目的：让把日志贴给 AI 时，AI 能直接看到「是哪个模组的哪个类哪一行」，
     * 又不会因为整段栈帧把日志写爆。</p>
     */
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

            // 跳过这些噪音帧：JDK 反射/集合、mixin 框架内部。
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

    /** 异常消息压成单行、限长（避免超长消息塞满聊天栏）。 */
    private static String readableMessage(Throwable error)
    {
        String message = error.getMessage();

        if (message == null || message.isBlank())
        {
            return "";
        }

        message = message.replace('\n', ' ').replace('\r', ' ').trim();

        return message.length() > 90 ? message.substring(0, 90) + "…" : message;
    }

    // ------------------------------------------------------------------
    // 定位描述（让玩家看得懂）
    // ------------------------------------------------------------------

    /** 实体描述：类型 + 名字 + 坐标。 */
    private static String entityDesc(Entity entity)
    {
        if (entity == null)
        {
            return "未知实体";
        }

        String type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();

        if (type.startsWith("minecraft:"))
        {
            type = type.substring("minecraft:".length());
        }

        StringBuilder builder = new StringBuilder("实体 ").append(type);
        String name = entity.getName() == null ? "" : entity.getName().getString();

        if (name.isEmpty() == false && name.equalsIgnoreCase(type) == false)
        {
            builder.append("「").append(name).append("」");
        }

        builder.append(" @ ").append(entity.blockPosition().toShortString());

        return builder.toString();
    }

    /** 方块实体描述：方块名 + 坐标。 */
    private static String blockEntityDesc(BlockEntity blockEntity)
    {
        if (blockEntity == null)
        {
            return "未知方块实体";
        }

        StringBuilder builder = new StringBuilder();
        BlockState state = blockEntity.getBlockState();

        if (state != null)
        {
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

            if (id.startsWith("minecraft:"))
            {
                id = id.substring("minecraft:".length());
            }

            builder.append("方块 ").append(id);
        }
        else
        {
            builder.append("方块实体");
        }

        builder.append(" @ ").append(blockEntity.getBlockPos().toShortString());

        return builder.toString();
    }

    /** 实体唯一键：维度 + 类型 + 实体 id。 */
    private static String entityKey(ResourceKey<Level> dimension, Entity entity)
    {
        String dim = dimension == null ? "?" : dimension.identifier().toString();

        if (entity == null)
        {
            return dim + "|entity|?";
        }

        return dim + "|entity|" + entity.getType() + '#' + entity.getId();
    }

    /** 方块实体唯一键：维度 + 坐标。 */
    private static String blockKey(ResourceKey<Level> dimension, BlockPos pos)
    {
        String dim = dimension == null ? "?" : dimension.identifier().toString();

        return dim + "|block|" + (pos == null ? "?" : pos.toShortString());
    }

    // ------------------------------------------------------------------
    // 「离开再回来要重新提示」
    // ------------------------------------------------------------------

    /**
     * 每 tick 调用（由模组 tick 回调驱动）：把「玩家已经走远」的记录清掉。
     *
     * <p>清掉后，玩家再接近该对象会重新收到一次提示 —— 正好对上
     * 「离开再回来就再提示，没离开就不提示」的要求。</p>
     *
     * <p>每 20 tick 才扫一次，且 {@code notified} 通常只有个位数条目，开销可忽略。</p>
     */
    public static void onClientTick()
    {
        if (notified.isEmpty() || isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null || player.level() == null)
        {
            // 不在世界里（退回标题等）：清空记录，下次进世界重新提示。
            notified.clear();

            return;
        }

        long now = player.level().getGameTime();

        if (now - lastPruneTick < 20L)
        {
            return;
        }

        lastPruneTick = now;

        double limit = repriseDistance();
        double limitSq = limit * limit;

        notified.entrySet().removeIf(entry ->
        {
            double[] xyz = entry.getValue();

            if (xyz == null)
            {
                return true;
            }

            double dx = player.getX() - xyz[0];
            double dy = player.getY() - xyz[1];
            double dz = player.getZ() - xyz[2];

            return dx * dx + dy * dy + dz * dz > limitSq;
        });
    }

    /**
     * <b>离开世界时复位</b>（由主循环的空场景守卫调用，见经验库 {@code core-03}）。
     *
     * <p>清空「已提示」记录：换世界 / 退回标题后再进来，同一对象应该能重新提示一次。
     * 这个方法只清内存里的表，<b>不做任何</b>需要玩家 / 世界对象的事情，
     * 所以可以在 {@code player == null} 时安全调用。</p>
     */
    public static void onWorldUnavailable()
    {
        if (notified.isEmpty() == false)
        {
            notified.clear();
        }
    }

    /** 诊断：本次游戏一共拦了多少次、涉及多少对象。 */
    public static String summary()
    {
        return "已拦截 " + total + " 次，涉及 " + notified.size() + " 个对象";
    }

    private CrashGuard()
    {
    }
}
