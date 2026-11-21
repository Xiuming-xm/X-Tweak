package ink.xiuming.xtweak.feature.piston;

import java.util.function.Predicate;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

public final class PbRegions
{
    private static final long PROMPT_INTERVAL_MS = 1500L;

    private static long lastPromptAt;
    private static String lastPromptMessage;

    public static final class Region
    {
        private final String label;
        private final Predicate<BlockPos> predicate;
        private final BlockPos min;
        private final BlockPos max;
        private final boolean empty;

        private Region(String label, Predicate<BlockPos> predicate, BlockPos min, BlockPos max, boolean empty)
        {
            this.label = label;
            this.predicate = predicate;
            this.min = min;
            this.max = max;
            this.empty = empty;
        }

        public boolean contains(BlockPos pos)
        {
            return pos != null && this.predicate.test(pos);
        }

        public String label()
        {
            return this.label;
        }

        boolean isEmptyRegion()
        {
            return this.empty;
        }

        public BlockPos min()
        {
            return this.min;
        }

        public BlockPos max()
        {
            return this.max;
        }

        public long volume()
        {
            double dx = (double) this.max.getX() - this.min.getX() + 1.0D;
            double dy = (double) this.max.getY() - this.min.getY() + 1.0D;
            double dz = (double) this.max.getZ() - this.min.getZ() + 1.0D;
            double volume = dx * dy * dz;

            return volume >= (double) Long.MAX_VALUE ? Long.MAX_VALUE : (long) volume;
        }
    }

    private PbRegions()
    {
    }

    public static Region forMode(PbMode mode)
    {
        if (mode == null)
        {
            return null;
        }

        return switch (mode)
        {
            case CORNER -> PistonForceBreak.isCornerSelectionSet()
                    ? fromCorners(
                    PersonalConfig.PistonForceBreak.CORNER_1X.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_1Y.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_1Z.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_2X.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_2Y.getIntegerValue(),
                    PersonalConfig.PistonForceBreak.CORNER_2Z.getIntegerValue())
                    : emptyRegion("还没框选：按「选区取点」热键对准方块点两个角点");
                case LITEMATICA -> fromLitematica();
        };
    }

    public static Region fromCorners(int ax, int ay, int az, int bx, int by, int bz)
    {
        int minX = Math.min(ax, bx);
        int maxX = Math.max(ax, bx);
        int minY = Math.min(ay, by);
        int maxY = Math.max(ay, by);
        int minZ = Math.min(az, bz);
        int maxZ = Math.max(az, bz);

        String label = "角点 (" + minX + "," + minY + "," + minZ
                + ")..(" + maxX + "," + maxY + "," + maxZ + ")";

        return createRegion(label, pos ->
                pos.getX() >= minX && pos.getX() <= maxX
                        && pos.getY() >= minY && pos.getY() <= maxY
                        && pos.getZ() >= minZ && pos.getZ() <= maxZ,
                new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
    }

    public static Region fromLitematica()
    {
        if (PbCompat.hasLitematica() == false)
        {
            prompt("未安装投影（Litematica）：投影选区模式不可用（请改用角点模式，或安装 Litematica 后重试）");

            return null;
        }

        return readOptional(PbRegionReaders.LITEMATICA_READER_CLASS,
                "投影选区读取器加载失败（可能是 Litematica 版本与编译时不一致）");
    }

    private static Region readOptional(String readerClassName, String loadFailureReason)
    {
        PbRegionSource source = PbRegionReaders.load(readerClassName);

        if (source == null)
        {
            prompt(loadFailureReason);

            return null;
        }

        Region region;

        try
        {
            region = source.read();
        }
        catch (Throwable throwable)
        {
            prompt("读取选区时出错（" + throwable.getClass().getSimpleName() + "）："
                    + String.valueOf(throwable.getMessage()));

            return null;
        }

        if (region != null)
        {
            return region;
        }

        String reason = source.reason();

        if (reason == null || reason.isBlank())
        {
            reason = "当前没有可用选区";
        }

        prompt(reason);

        return emptyRegion(reason);
    }

    static Region emptyRegion(String label)
    {
        BlockPos at = BlockPos.ZERO;
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.player != null)
        {
            at = minecraft.player.blockPosition();
        }

        return new Region(label, pos -> false, at, at, true);
    }

    static Region createRegion(String label, Predicate<BlockPos> predicate, BlockPos min, BlockPos max)
    {
        return new Region(label, predicate, min, max, false);
    }

    private static void prompt(String message)
    {
        if (message == null || message.isBlank())
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (message.equals(lastPromptMessage) && now - lastPromptAt < PROMPT_INTERVAL_MS)
        {
            return;
        }

        lastPromptAt = now;
        lastPromptMessage = message;

        XtweakLog.warn("活塞强制破坏", "选区", message);

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.player != null)
        {
            minecraft.player.displayClientMessage(Component.literal("活塞强制破坏：" + message), true);
        }
    }
}
