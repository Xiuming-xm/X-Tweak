package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;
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

public final class CrashGuard
{
    private static final String LOG_TAG = "常见崩溃拦截";

    private static final Map<String, double[]> notified = new LinkedHashMap<>();

    private static int total;

    private static long lastPruneTick;


    public static final ConfigBoolean ENABLED = new ConfigBoolean(
            "crashGuard", false,
            "")
            .apply("xtweak.config");

    public static final ConfigInteger REPRISE_DISTANCE = new ConfigInteger(
            "crashGuardRepriseDistance", 32, 8, 256,
            "")
            .apply("xtweak.config");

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

        if (notified.putIfAbsent(key, at == null ? new double[] { 0, 0, 0 } : at) == null)
        {
            report(where, entityDesc(entity), error);
        }

        return true;
    }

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

    private static boolean isFatal(Throwable error)
    {
        return error instanceof VirtualMachineError || error instanceof InterruptedException;
    }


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
                player.displayClientMessage(line, false);
            }
            catch (RuntimeException | LinkageError ignored)
            {
            }
        }

        XtweakLog.warn(LOG_TAG, where,
                "已拦截并跳过（游戏继续运行）｜对象={}｜异常={}: {}｜栈={}",
                location, error.getClass().getName(), message, keyFrames(error));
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

    private static String entityKey(ResourceKey<Level> dimension, Entity entity)
    {
        String dim = dimension == null ? "?" : dimension.identifier().toString();

        if (entity == null)
        {
            return dim + "|entity|?";
        }

        return dim + "|entity|" + entity.getType() + '#' + entity.getId();
    }

    private static String blockKey(ResourceKey<Level> dimension, BlockPos pos)
    {
        String dim = dimension == null ? "?" : dimension.identifier().toString();

        return dim + "|block|" + (pos == null ? "?" : pos.toShortString());
    }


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

    public static void onWorldUnavailable()
    {
        if (notified.isEmpty() == false)
        {
            notified.clear();
        }
    }

    public static String summary()
    {
        return "已拦截 " + total + " 次，涉及 " + notified.size() + " 个对象";
    }

    private CrashGuard()
    {
    }
}
