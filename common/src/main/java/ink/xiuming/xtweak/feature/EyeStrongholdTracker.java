package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.EyeOfEnder;

public final class EyeStrongholdTracker
{
    public static final String FEATURE_ID = "eyeStrongholdFinder";

    public static final int MAX_RAYS = 32;

    private static final int MAX_SAMPLE_TICKS = 100;

    private static final double CONSISTENCY_TOLERANCE = 64.0;

    private static final Map<Integer, Track> ACTIVE = new HashMap<>();

    private static final Map<Integer, EyeStrongholdSolver.Ray> RAYS = new LinkedHashMap<>();

    private static volatile EyeStrongholdSolver.CrossCheck latestCheck;

    private static volatile EyeStrongholdSolver.Solved latestSolved;

    private static volatile ConfigEnums.EyeStrongholdMode latestMode = ConfigEnums.EyeStrongholdMode.DOUBLE;

    private static volatile int latestRayCount;

    private static volatile EyeStrongholdSolver.Failure latestFailure;

    private static volatile double latestPlayerX = Double.NaN;
    private static volatile double latestPlayerZ = Double.NaN;

    private static boolean loggedFirstCapture;

    private static volatile long lastDiscardedAt;

    private static final long DIRECTION_DISCARD_WINDOW_MS = 6000L;

    private EyeStrongholdTracker()
    {
    }


    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.EYE_STRONGHOLD_FINDER.getBooleanValue();
    }

    public static ConfigEnums.EyeStrongholdMode mode()
    {
        try
        {
            Object value = PersonalConfig.EyeStrongholdFinder.MODE.getOptionListValue();

            if (value instanceof ConfigEnums.EyeStrongholdMode selected)
            {
                return selected;
            }
        }
        catch (RuntimeException e)
        {
        }

        try
        {
            String stored = PersonalConfig.EyeStrongholdFinder.MODE.getStringValue();

            for (ConfigEnums.EyeStrongholdMode candidate : ConfigEnums.EyeStrongholdMode.values())
            {
                if (candidate.getStringValue().equalsIgnoreCase(stored))
                {
                    return candidate;
                }
            }
        }
        catch (RuntimeException ignored)
        {
        }

        return ConfigEnums.EyeStrongholdMode.DOUBLE;
    }

    public static int requiredRays()
    {
        return EyeStrongholdSolver.requiredRays(mode().ordinal());
    }

    public static int validRayCount()
    {
        return latestRayCount;
    }

    public static EyeStrongholdSolver.Solved latestSolution()
    {
        return latestSolved;
    }

    public static EyeStrongholdSolver.CrossCheck latestResult()
    {
        return latestCheck;
    }

    public static int rayCount()
    {
        return RAYS.size();
    }


    public static void onClientTick()
    {
        if (isEnabled() == false)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "每 tick 采集末影之眼轨迹", EyeStrongholdTracker::tickInternal);
    }

    private static void tickInternal()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null || minecraft.player == null)
        {
            ACTIVE.clear();
            return;
        }

        Map<Integer, Boolean> seen = new HashMap<>();
        double playerX = minecraft.player.getX();
        double playerZ = minecraft.player.getZ();

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity instanceof EyeOfEnder eye)
            {
                seen.put(eye.getId(), Boolean.TRUE);
                sample(eye, playerX, playerZ);
            }
        }

        if (ACTIVE.isEmpty())
        {
            return;
        }

        List<Integer> finished = new ArrayList<>();

        for (Map.Entry<Integer, Track> entry : ACTIVE.entrySet())
        {
            if (seen.containsKey(entry.getKey()) == false)
            {
                finished.add(entry.getKey());
            }
        }

        for (Integer id : finished)
        {
            Track track = ACTIVE.remove(id);

            if (track != null)
            {
                finish(id, track);
            }
        }

        if (ACTIVE.isEmpty() == false)
        {
            List<Integer> stale = new ArrayList<>();

            for (Map.Entry<Integer, Track> entry : ACTIVE.entrySet())
            {
                if (entry.getValue().expired())
                {
                    stale.add(entry.getKey());
                }
            }

            for (Integer id : stale)
            {
                Track track = ACTIVE.remove(id);

                if (track != null)
                {
                    finish(id, track);
                }
            }
        }
    }

    private static void sample(EyeOfEnder eye, double playerX, double playerZ)
    {
        Track track = ACTIVE.computeIfAbsent(eye.getId(), id -> new Track());

        if (track.hasOrigin == false)
        {
            track.setOrigin(playerX, playerZ);
        }

        if (track.sample(eye.getX(), eye.getZ()))
        {
            if (loggedFirstCapture == false)
            {
                loggedFirstCapture = true;
                XtweakLog.once(FEATURE_ID + ".firstCapture", FEATURE_ID, "采集末影之眼轨迹",
                        "已开始记录末影之眼轨迹（客户端只读实体坐标与速度，不发任何网络包）");
            }
        }
    }

    private static void finish(int entityId, Track track)
    {
        EyeStrongholdSolver.Ray ray = track.toRay();

        if (ray == null || ray.isValid() == false)
        {
            lastDiscardedAt = System.currentTimeMillis();
            XtweakLog.debug(FEATURE_ID, "轨迹收尾",
                    "本次投掷的轨迹不足以拟合方向（采样 {} tick），已忽略", track.count);
            return;
        }

        RAYS.put(entityId, ray);

        while (RAYS.size() > MAX_RAYS)
        {
            Iterator<Integer> iterator = RAYS.keySet().iterator();

            if (iterator.hasNext())
            {
                iterator.next();
                iterator.remove();
            }
        }

        solveAndReport(false);
    }


    public static void solveAndReport(boolean manual)
    {
        FeatureGuard.run(FEATURE_ID, "解算要塞坐标并播报", () -> solveInternal(manual));
    }

    private static void solveInternal(boolean manual)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        List<EyeStrongholdSolver.Ray> rays = new ArrayList<>(RAYS.values());
        ConfigEnums.EyeStrongholdMode selected = mode();

        if (rays.isEmpty())
        {
            latestSolved = null;
            latestMode = selected;
            latestRayCount = 0;

            if (manual && player != null)
            {
                player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.noData")
                        .withStyle(ChatFormatting.YELLOW), false);
            }

            return;
        }

        double playerX = (player != null) ? player.getX() : 0.0;
        double playerZ = (player != null) ? player.getZ() : 0.0;

        EyeStrongholdSolver.Outcome outcome =
                EyeStrongholdSolver.solveForModeOutcome(selected.ordinal(), rays, playerX, playerZ);
        EyeStrongholdSolver.Solved solved = outcome.solved();

        EyeStrongholdSolver.CrossCheck check = crossCheckEnabled()
                ? EyeStrongholdSolver.crossCheck(rays, playerX, playerZ, CONSISTENCY_TOLERANCE)
                : null;

        latestSolved = solved;
        latestMode = selected;
        latestCheck = check;
        latestFailure = outcome.failure();
        latestRayCount = EyeStrongholdSolver.validRays(rays).size();
        latestPlayerX = playerX;
        latestPlayerZ = playerZ;

        if (player != null && (manual || PersonalConfig.EyeStrongholdFinder.CHAT.getBooleanValue()
                || PersonalConfig.EyeStrongholdFinder.ACTION_BAR.getBooleanValue()))
        {
            message(player, selected, solved, check);
        }

        if (solved != null && PersonalConfig.EyeStrongholdFinder.RESET_AFTER_SOLVE.getBooleanValue())
        {
            RAYS.clear();
        }
    }

    private static boolean crossCheckEnabled()
    {
        return PersonalConfig.EyeStrongholdFinder.CROSS_CHECK.getBooleanValue();
    }

    private static void message(LocalPlayer player, ConfigEnums.EyeStrongholdMode selected,
            EyeStrongholdSolver.Solved solved, EyeStrongholdSolver.CrossCheck check)
    {
        boolean actionBar = PersonalConfig.EyeStrongholdFinder.ACTION_BAR.getBooleanValue()
                && PersonalConfig.EyeStrongholdFinder.CHAT.getBooleanValue() == false;
        int rays = rayCount();

        player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.header", rays,
                selected.getDisplayName()).withStyle(ChatFormatting.AQUA), actionBar);

        if (solved == null)
        {
            player.displayClientMessage(Component.translatable(failureKey()).withStyle(ChatFormatting.GRAY),
                    actionBar);

            if (latestFailureSnapshot() == EyeStrongholdSolver.Failure.BASELINE_TOO_SMALL)
            {
                player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.lateralHint",
                        suggestedLateralDistance()).withStyle(ChatFormatting.YELLOW), actionBar);
            }
        }
        else if (selected == ConfigEnums.EyeStrongholdMode.SINGLE)
        {
            player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.single",
                    coord(solved.x()), coord(solved.z()), solved.ringNumber(),
                    radius(solved.errorRadius()), percent(solved.ringMembership()))
                    .withStyle(ChatFormatting.YELLOW), actionBar);

            player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.singleOnly")
                    .withStyle(ChatFormatting.GRAY), actionBar);
        }
        else
        {
            player.displayClientMessage(Component.translatable(
                    selected == ConfigEnums.EyeStrongholdMode.TRIPLE
                            ? "xtweak.message.eyeStronghold.triple"
                            : "xtweak.message.eyeStronghold.pair",
                    coord(solved.x()), coord(solved.z()), radius(solved.rmsError()), radius(solved.errorRadius()))
                    .withStyle(ChatFormatting.GREEN), actionBar);

            player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.best",
                    coord(solved.x()), coord(solved.z()), radius(solved.errorRadius()))
                    .withStyle(ChatFormatting.GOLD), actionBar);

            if (solved.errorRadius() <= 16.0)
            {
                player.displayClientMessage(Component.translatable("xtweak.message.eyeStronghold.exact",
                        coord(solved.x()), coord(solved.z())).withStyle(ChatFormatting.LIGHT_PURPLE), actionBar);
            }
        }

        if (check != null && check.solvedCount() >= 2 && check.maxSpread() >= 0.0)
        {
            ChatFormatting color = check.consistent() ? ChatFormatting.GREEN : ChatFormatting.RED;
            player.displayClientMessage(Component.translatable(
                    check.consistent() ? "xtweak.message.eyeStronghold.crossCheckOk"
                            : "xtweak.message.eyeStronghold.crossCheckWarn",
                    radius(check.maxSpread())).withStyle(color), actionBar);
        }
    }

    private static EyeStrongholdSolver.Failure latestFailureSnapshot()
    {
        EyeStrongholdSolver.Failure failure = latestFailure;

        if (failure == EyeStrongholdSolver.Failure.NEED_RAYS
                && System.currentTimeMillis() - lastDiscardedAt <= DIRECTION_DISCARD_WINDOW_MS)
        {
            return EyeStrongholdSolver.Failure.DIRECTION_UNRELIABLE;
        }

        return failure;
    }

    private static String failureKey()
    {
        EyeStrongholdSolver.Failure failure = latestFailureSnapshot();

        if (failure == null)
        {
            return "xtweak.message.eyeStronghold.needMore";
        }

        return "xtweak.message.eyeStronghold." + failure.keySuffix();
    }

    private static long suggestedLateralDistance()
    {
        double estimate = 64.0;

        for (EyeStrongholdSolver.Ray ray : RAYS.values())
        {
            estimate = Math.max(estimate, ray.span() * 4.0);
        }

        long rounded = (long) Math.ceil(estimate / 16.0) * 16L;

        return Math.max(64L, rounded);
    }

    public static void reset()
    {
        ACTIVE.clear();
        RAYS.clear();
        latestCheck = null;
        latestSolved = null;
        latestFailure = null;
        latestRayCount = 0;
        latestPlayerX = Double.NaN;
        latestPlayerZ = Double.NaN;
    }


    public record HudLine(String text, int color)
    {
    }

    private static List<HudLine> cachedHudLines;
    private static long cachedHudRevision = Long.MIN_VALUE;
    private static long cachedHudAtNanos;
    private static final long HUD_CACHE_NANOS = 100_000_000L;

    /**
     * HUD 行内容缓存 100 ms：measure 与 render 在同一帧各调一次时复用同一份，
     * 也避免每帧重复 translatable()/String.format()。当前跟踪状态最多延迟 100 ms 展示。
     */
    public static List<HudLine> hudLines()
    {
        final long now = System.nanoTime();
        final long revision = ConfigLiveUpdate.revision();

        if (cachedHudLines != null && revision == cachedHudRevision && now - cachedHudAtNanos < HUD_CACHE_NANOS)
        {
            return cachedHudLines;
        }

        final List<HudLine> fresh = computeHudLines();

        cachedHudLines = fresh;
        cachedHudRevision = revision;
        cachedHudAtNanos = now;

        return fresh;
    }

    private static List<HudLine> computeHudLines()
    {
        EyeStrongholdSolver.Solved solved = latestSolved;
        EyeStrongholdSolver.CrossCheck check = latestCheck;

        if (isEnabled() == false || (solved == null && check == null))
        {
            return List.of();
        }

        List<HudLine> lines = new ArrayList<>(8);
        int aqua = 0xFF55FFFF;
        int yellow = 0xFFFFFF55;
        int green = 0xFF55FF55;
        int red = 0xFFFF5555;
        int gray = 0xFFAAAAAA;
        ConfigEnums.EyeStrongholdMode selected = mode();

        lines.add(new HudLine(text("xtweak.hud.eyeStronghold.title", rayCount(), selected.getDisplayName()), aqua));

        if (PersonalConfig.EyeStrongholdFinder.DIRECTION_ARROW.getBooleanValue())
        {
            Direction direction = directionToSolution();

            if (direction != null)
            {
                lines.add(new HudLine(text("xtweak.hud.eyeStronghold.direction", direction.arrow(),
                        coord(Math.abs(direction.relativeDegrees())),
                        direction.relativeDegrees() >= 0.0 ? "R" : "L",
                        radius(direction.distance())), aqua));
            }
        }

        if (solved == null)
        {
            lines.add(new HudLine(text(hudFailureKey()), gray));

            if (latestFailureSnapshot() == EyeStrongholdSolver.Failure.BASELINE_TOO_SMALL)
            {
                lines.add(new HudLine(text("xtweak.hud.eyeStronghold.lateralHint",
                        suggestedLateralDistance()), yellow));
            }
        }
        else if (selected == ConfigEnums.EyeStrongholdMode.SINGLE)
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.single", coord(solved.x()), coord(solved.z()),
                    solved.ringNumber(), radius(solved.errorRadius())), yellow));
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.singleOnly"), gray));
        }
        else if (selected == ConfigEnums.EyeStrongholdMode.TRIPLE)
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.triple", coord(solved.x()), coord(solved.z()),
                    radius(solved.errorRadius())), green));
        }
        else
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.pair", coord(solved.x()), coord(solved.z()),
                    radius(solved.errorRadius())), green));
        }

        if (check != null && check.solvedCount() >= 2 && check.maxSpread() >= 0.0)
        {
            lines.add(new HudLine(text("xtweak.hud.eyeStronghold.spread", radius(check.maxSpread())),
                    check.consistent() ? green : red));
        }

        return lines;
    }

    private static String hudFailureKey()
    {
        EyeStrongholdSolver.Failure failure = latestFailureSnapshot();

        if (failure == null || mode() == ConfigEnums.EyeStrongholdMode.SINGLE)
        {
            return "xtweak.hud.eyeStronghold.needMore";
        }

        return "xtweak.hud.eyeStronghold." + failure.keySuffix();
    }

    public static double distanceToSolution()
    {
        EyeStrongholdSolver.Solved solved = latestSolved;

        if (solved == null || Double.isFinite(latestPlayerX) == false)
        {
            return -1.0;
        }

        return Math.hypot(solved.x() - latestPlayerX, solved.z() - latestPlayerZ);
    }

    public static EyeStrongholdSolver.Solved bestSolution(EyeStrongholdSolver.CrossCheck check)
    {
        if (check == null)
        {
            return null;
        }

        if (check.triple() != null) return check.triple();
        if (check.pair() != null) return check.pair();
        return check.single();
    }

    public record Direction(String arrow, double relativeDegrees, double distance)
    {
    }

    public static Direction directionToSolution()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            return null;
        }

        EyeStrongholdSolver.Solved best = latestSolved;

        if (best == null)
        {
            return null;
        }

        double dx = best.x() - player.getX();
        double dz = best.z() - player.getZ();
        double distance = Math.hypot(dx, dz);

        if (distance < 1.0E-3)
        {
            return new Direction("•", 0.0, 0.0);
        }

        double yaw = player.getYRot();
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = normalizeDegrees(targetYaw - yaw);

        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        int index = (int) Math.floor(((relative + 22.5 + 360.0) % 360.0) / 45.0) % 8;

        return new Direction(arrows[index], relative, distance);
    }

    private static double normalizeDegrees(double degrees)
    {
        double value = degrees % 360.0;

        if (value > 180.0) value -= 360.0;
        if (value < -180.0) value += 360.0;

        return value;
    }


    private static String text(String key, Object... args)
    {
        return Component.translatable(key, args).getString();
    }

    private static String coord(double value)
    {
        return Long.toString(Math.round(value));
    }

    private static String radius(double value)
    {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String percent(double value)
    {
        return Long.toString(Math.round(value * 100.0));
    }

    private static long round(double value)
    {
        return Math.round(value);
    }

    private static final class Track
    {
        private double[] xs = new double[128];
        private double[] zs = new double[128];
        private int count;
        private int ticks;

        private double originX;
        private double originZ;
        private boolean hasOrigin;

        boolean expired()
        {
            return this.ticks >= MAX_SAMPLE_TICKS;
        }

        void setOrigin(double playerX, double playerZ)
        {
            if (this.hasOrigin || Double.isFinite(playerX) == false || Double.isFinite(playerZ) == false)
            {
                return;
            }

            this.originX = playerX;
            this.originZ = playerZ;
            this.hasOrigin = true;
        }

        boolean sample(double x, double z)
        {
            if (this.ticks >= MAX_SAMPLE_TICKS)
            {
                return false;
            }

            this.ticks++;

            if (Double.isFinite(x) == false || Double.isFinite(z) == false)
            {
                return false;
            }

            this.ensure(count + 1);
            this.xs[this.count] = x;
            this.zs[this.count] = z;
            this.count++;
            return true;
        }

        private void ensure(int capacity)
        {
            if (capacity <= this.xs.length)
            {
                return;
            }

            int next = Math.max(capacity, this.xs.length * 2);
            this.xs = java.util.Arrays.copyOf(this.xs, next);
            this.zs = java.util.Arrays.copyOf(this.zs, next);
        }

        EyeStrongholdSolver.Ray toRay()
        {
            if (this.count < 2)
            {
                return null;
            }

            double[] movedX = new double[this.count];
            double[] movedZ = new double[this.count];
            int moved = 0;

            for (int i = 0; i < this.count; i++)
            {
                if (i > 0)
                {
                    double step = Math.hypot(this.xs[i] - this.xs[i - 1], this.zs[i] - this.zs[i - 1]);

                    if (step < EyeStrongholdSolver.MIN_STEP)
                    {
                        continue;
                    }
                }

                movedX[moved] = this.xs[i];
                movedZ[moved] = this.zs[i];
                moved++;
            }

            if (moved < 2)
            {
                movedX = java.util.Arrays.copyOf(this.xs, this.count);
                movedZ = java.util.Arrays.copyOf(this.zs, this.count);
                moved = this.count;
            }

            double[] px = java.util.Arrays.copyOf(movedX, moved);
            double[] pz = java.util.Arrays.copyOf(movedZ, moved);
            EyeStrongholdSolver.Ray fitted = EyeStrongholdSolver.fitRay(px, pz);

            if (fitted == null)
            {
                XtweakLog.debug(FEATURE_ID, "轨迹收尾",
                        "本次投掷的轨迹不足以拟合方向（采样 {} tick，可用 {} 点），已忽略",
                        this.count, moved);
                return null;
            }

            double dirX = fitted.dirX();
            double dirZ = fitted.dirZ();

            double travelX = px[moved - 1] - px[0];
            double travelZ = pz[moved - 1] - pz[0];
            double span = Math.hypot(travelX, travelZ);

            if (dirX * travelX + dirZ * travelZ < 0.0)
            {
                dirX = -dirX;
                dirZ = -dirZ;
            }

            if (span > 0.5
                    && EyeStrongholdSolver.isUsableDirection(dirX, dirZ, travelX, travelZ) == false)
            {
                XtweakLog.debug(FEATURE_ID, "轨迹收尾",
                        "方向 ({}, {}) 与实际行进 ({}, {}) 不一致，已忽略",
                        round(dirX), round(dirZ), round(travelX), round(travelZ));
                return null;
            }

            double ox = this.hasOrigin ? this.originX : this.xs[0];
            double oz = this.hasOrigin ? this.originZ : this.zs[0];
            return new EyeStrongholdSolver.Ray(ox, oz, dirX, dirZ, this.count, span);
        }
    }
}
