package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WingTrail
{
    public static final int LANE_COUNT = 2;

    public static final int LANE_LEFT = 0;

    public static final int LANE_RIGHT = 1;

    private static final int HISTORY_SIZE = 3;

    private static final int MAX_TRACKED_PLAYERS = 512;

    private static final int PRUNE_INTERVAL_TICKS = 200;

    private static final int MAX_SEGMENTS_PER_LANE = 40;

    private static final int MAX_SEGMENTS_TOTAL = 80;


    public static final double LANE_SPACING = 1.0;

    public static final double LANE_WIDTH = 0.0;

    public static final double HEIGHT_OFFSET = 0.5;

    public static final double MODEL_ORIGIN_HEIGHT_ABOVE_FEET = 1.501;

    public static final double WING_TIP_Y_BELOW_MODEL_ORIGIN = 21.0 / 16.0;

    public static final double WING_VERTICAL_OFFSET =
            MODEL_ORIGIN_HEIGHT_ABOVE_FEET - WING_TIP_Y_BELOW_MODEL_ORIGIN;

    public static final double WING_DEPTH_OFFSET = 3.0 / 16.0;

    private static final Map<Player, LaneStates> STATE = new HashMap<>();

    private static long clientTickCounter;
    private static long lastPruneTick;

    private WingTrail()
    {
    }


    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ELYTRA_TRAIL.getBooleanValue();
    }

    public static ConfigEnums.WingTrailColorMode getColorMode()
    {
        IConfigOptionListEntry value = PersonalConfig.WingTrail.COLOR_MODE.getOptionListValue();

        if (value instanceof ConfigEnums.WingTrailColorMode mode)
        {
            return mode;
        }

        return ConfigEnums.WingTrailColorMode.SOLID;
    }

    public static ConfigEnums.WingTrailSpan getSpan()
    {
        IConfigOptionListEntry value = PersonalConfig.WingTrail.SPAN.getOptionListValue();

        if (value instanceof ConfigEnums.WingTrailSpan span)
        {
            return span;
        }

        return ConfigEnums.WingTrailSpan.SELF;
    }

    public static ConfigEnums.WingTrailStyle getStyle()
    {
        IConfigOptionListEntry value = PersonalConfig.WingTrail.STYLE.getOptionListValue();

        if (value instanceof ConfigEnums.WingTrailStyle style)
        {
            return style;
        }

        return ConfigEnums.WingTrailStyle.RIBBON;
    }

    public static int getSegmentsTotal()
    {
        int configured = PersonalConfig.WingTrail.PARTICLES.getIntegerValue();

        if (getStyle() == ConfigEnums.WingTrailStyle.PUFF)
        {
            configured = Math.max(2, configured / 3);
        }

        return Math.max(2, Math.min(MAX_SEGMENTS_TOTAL, configured));
    }

    public static int getSegmentsPerLane()
    {
        return Math.max(2, Math.min(MAX_SEGMENTS_PER_LANE, getSegmentsTotal() / LANE_COUNT));
    }

    public static double getSpreadRadius()
    {
        if (getStyle() == ConfigEnums.WingTrailStyle.PUFF)
        {
            return PersonalConfig.WingTrail.SPREAD.getDoubleValue();
        }

        return 0.0;
    }

    public static int getLifetimeTicks()
    {
        return PersonalConfig.WingTrail.LIFETIME.getIntegerValue();
    }

    public static double getWidth()
    {
        return LANE_WIDTH;
    }

    public static double getSideOffset()
    {
        return LANE_SPACING;
    }

    public static double getHeightOffset()
    {
        return HEIGHT_OFFSET;
    }

    public static int getSegmentIntervalTicks()
    {
        return Math.max(1, PersonalConfig.WingTrail.SEGMENT_INTERVAL.getIntegerValue());
    }

    public static boolean isFollowWingTip()
    {
        return PersonalConfig.WingTrail.FOLLOW_WING_TIP.getBooleanValue();
    }

    public static long currentTick()
    {
        return clientTickCounter;
    }

    public static boolean isGlideOnly()
    {
        return PersonalConfig.WingTrail.GLIDE_ONLY.getBooleanValue();
    }

    public static boolean targets(Player player)
    {
        LocalPlayer self = Minecraft.getInstance().player;

        return switch (getSpan())
        {
            case SELF -> player == self;
            case OTHERS -> self != null && player != self;
            case ALL -> true;
        };
    }


    public static void onPlayerTick(Player player)
    {
        if (!isEnabled())
        {
            return;
        }

        if (player.level().isClientSide() == false)
        {
            return;
        }

        clientTickCounter++;

        if (Minecraft.getInstance().player == null)
        {
            return;
        }

        pruneState(player.level());

        ElytraWingPoints.prune();

        LaneStates lanes = STATE.get(player);

        if (lanes == null)
        {
            if (STATE.size() >= MAX_TRACKED_PLAYERS)
            {
                return;
            }

            lanes = new LaneStates();
            STATE.put(player, lanes);
        }

        if (targets(player) == false || lanes.record(player) == false)
        {
            lanes.clear();
            return;
        }

        lanes.ticksSinceSpawn++;

        if (lanes.ticksSinceSpawn < getSegmentIntervalTicks())
        {
            return;
        }

        lanes.ticksSinceSpawn = 0;
        spawnSegment(player, lanes);
    }

    static boolean qualifies(Player player)
    {
        if (player.isAlive() == false || player.isSpectator())
        {
            return false;
        }

        if (isGlideOnly() && player.isFallFlying() == false)
        {
            return false;
        }

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        return chest.isEmpty() == false && chest.is(Items.ELYTRA);
    }

    private static void spawnSegment(Player player, LaneStates lanes)
    {
        Vec3 velocity = player.getDeltaMovement();

        int color = resolveColor(player, velocity);
        int lifetime = getLifetimeTicks();
        int segmentsPerLane = getSegmentsPerLane();
        double spread = getSpreadRadius();
        double width = getWidth();

        if (getStyle() == ConfigEnums.WingTrailStyle.CONTOUR)
        {
            submitContourSegment(player, lanes, color, lifetime);
            return;
        }

        if (WingTrailContour.hasSnapshots())
        {
            WingTrailContour.clearAll();
        }

        for (int lane = 0; lane < LANE_COUNT; lane++)
        {
            TrailState state = lanes.lane(lane);

            WingTrailParticles.spawnTrail(
                    player.level(),
                    state.at(2),
                    state.at(1),
                    state.current,
                    velocity,
                    width,
                    segmentsPerLane,
                    spread,
                    color,
                    lifetime,
                    player.getRandom());
        }
    }

    private static void submitContourSegment(Player player, LaneStates lanes, int color, int lifetime)
    {
        Vec3[] left = new Vec3[HISTORY_SIZE];
        Vec3[] right = new Vec3[HISTORY_SIZE];

        for (int lane = 0; lane < LANE_COUNT; lane++)
        {
            TrailState state = lanes.lane(lane);
            Vec3[] target = lane == LANE_LEFT ? left : right;

            target[0] = state.at(2);
            target[1] = state.at(1);
            target[2] = state.current;
        }

        WingTrailContour.record(player, color, lifetime, left, right);
    }

    private static int resolveColor(Player player, Vec3 velocity)
    {
        if (getColorMode() == ConfigEnums.WingTrailColorMode.RAINBOW)
        {
            double hue = WingTrailParticles.rainbowHue(player.tickCount, velocity);
            return WingTrailParticles.brighten(WingTrailParticles.rainbowRgb(hue, 0.75, 1.0));
        }

        return PersonalConfig.WingTrail.COLOR.getIntegerValue() & 0xFFFFFF;
    }

    private static void pruneState(Level level)
    {
        if (clientTickCounter - lastPruneTick <= PRUNE_INTERVAL_TICKS)
        {
            return;
        }

        lastPruneTick = clientTickCounter;

        if (level instanceof ClientLevel clientLevel)
        {
            List<Player> loaded = new ArrayList<>(clientLevel.players());
            STATE.keySet().removeIf(player -> loaded.contains(player) == false);

            Set<Integer> loadedIds = new HashSet<>(loaded.size());
            for (Player player : loaded)
            {
                loadedIds.add(player.getId());
            }
            WingTrailContour.prune(loadedIds, clientLevel.getGameTime());
        }
        else
        {
            STATE.clear();
        }
    }

    public static int trackedCount()
    {
        return STATE.size();
    }

    private static final class LaneStates
    {
        private final TrailState[] lanes;

        private int ticksSinceSpawn;

        private LaneStates()
        {
            this.lanes = new TrailState[LANE_COUNT];

            for (int lane = 0; lane < LANE_COUNT; lane++)
            {
                this.lanes[lane] = new TrailState();
            }
        }

        private TrailState lane(int index)
        {
            return this.lanes[Math.max(0, Math.min(LANE_COUNT - 1, index))];
        }

        private boolean record(Player player)
        {
            if (qualifies(player) == false)
            {
                return false;
            }

            Vec3[] wingTips = isFollowWingTip()
                    ? ElytraWingPoints.lookup(player.getId())
                    : null;

            if (wingTips != null && wingTips.length >= LANE_COUNT
                    && wingTips[LANE_LEFT] != null && wingTips[LANE_RIGHT] != null)
            {
                this.lanes[LANE_LEFT].push(wingTips[LANE_LEFT]);
                this.lanes[LANE_RIGHT].push(wingTips[LANE_RIGHT]);

                return true;
            }

            Vec3[] offsets = WingTrailParticles.laneOffsets(player);

            for (int lane = 0; lane < LANE_COUNT; lane++)
            {
                this.lanes[lane].push(player.position().add(offsets[lane]));
            }

            return true;
        }

        private void clear()
        {
            for (int lane = 0; lane < LANE_COUNT; lane++)
            {
                this.lanes[lane].clear();
            }

            this.ticksSinceSpawn = 0;
        }
    }

    private static final class TrailState
    {
        private final Vec3[] history = new Vec3[HISTORY_SIZE];

        private int pushed;

        private Vec3 current = Vec3.ZERO;

        private void push(Vec3 position)
        {
            for (int i = HISTORY_SIZE - 1; i > 0; i--)
            {
                history[i] = history[i - 1];
            }

            history[0] = position;
            current = position;

            if (pushed < HISTORY_SIZE)
            {
                pushed++;
            }
        }

        private Vec3 at(int index)
        {
            int available = Math.max(0, pushed - 1);
            int actual = Math.min(index, available);

            Vec3 value = history[actual];
            return value != null ? value : current;
        }

        private void clear()
        {
            for (int i = 0; i < HISTORY_SIZE; i++)
            {
                history[i] = null;
            }

            pushed = 0;
        }
    }
}
