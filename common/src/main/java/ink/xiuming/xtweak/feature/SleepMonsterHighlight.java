package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.feature.fix.GeometrySources;
import ink.xiuming.xtweak.feature.highlight.HighlightStyles;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

public final class SleepMonsterHighlight
{

    public static final double VANILLA_HORIZONTAL_RANGE = 8.0D;

    public static final double VANILLA_VERTICAL_RANGE = 5.0D;

    public static final String NOT_SAFE_MESSAGE_KEY = "block.minecraft.bed.not_safe";

    private static final int OUTLINE_WHITE = 0xFFFFFFFF;

    private static final int BOX_COLOR = 0xFFFF5555;

    private static final float BOX_LINE_WIDTH = 1.5F;

    private static final Set<Entity> HIGHLIGHTED = new HashSet<>();

    private static Level cachedLevel;

    private static long highlightUntilNanos;

    private static boolean loggedFirstUse;

    private SleepMonsterHighlight()
    {
    }


    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SLEEP_MONSTER_HIGHLIGHT.getBooleanValue();
    }

    public static ConfigEnums.SleepMonsterHighlightStyle getStyle()
    {
        IConfigOptionListEntry value = PersonalConfig.SleepMonsterHighlight.STYLE.getOptionListValue();

        if (value instanceof ConfigEnums.SleepMonsterHighlightStyle style)
        {
            return style;
        }

        return ConfigEnums.SleepMonsterHighlightStyle.OUTLINE;
    }

    public static boolean isOutlineOrGlow()
    {
        ConfigEnums.SleepMonsterHighlightStyle style = getStyle();
        return style == ConfigEnums.SleepMonsterHighlightStyle.OUTLINE
                || style == ConfigEnums.SleepMonsterHighlightStyle.GLOW;
    }

    public static boolean isBox()
    {
        return getStyle() == ConfigEnums.SleepMonsterHighlightStyle.BOX;
    }

    public static boolean isHighlighted(Entity entity)
    {
        return HIGHLIGHTED.isEmpty() == false && HIGHLIGHTED.contains(entity);
    }

    public static int highlightedCount()
    {
        return HIGHLIGHTED.size();
    }

    public static boolean isActive()
    {
        return highlightUntilNanos != 0L && System.nanoTime() < highlightUntilNanos;
    }

    public static int highlightDurationTicks()
    {
        return PersonalConfig.SleepMonsterHighlight.HIGHLIGHT_DURATION.getIntegerValue();
    }


    public static void onChatMessage(Component message)
    {
        if (isEnabled() == false || message == null || containsTranslatableKey(message, NOT_SAFE_MESSAGE_KEY) == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;

        if (level == null || player == null)
        {
            return;
        }

        if (player.isCreative())
        {
            return;
        }

        if (PersonalConfig.SleepMonsterHighlight.NIGHT_ONLY.getBooleanValue() && isNight(level) == false)
        {
            return;
        }

        if (PersonalConfig.SleepMonsterHighlight.BED_ONLY.getBooleanValue() && isHoldingBed(player) == false)
        {
            return;
        }

        double horizontal = PersonalConfig.SleepMonsterHighlight.RANGE.getDoubleValue();
        double vertical = verticalRangeFor(horizontal);

        Vec3 center = Vec3.atBottomCenterOf(player.blockPosition());
        AABB box = new AABB(
                center.x - horizontal, center.y - vertical, center.z - horizontal,
                center.x + horizontal, center.y + vertical, center.z + horizontal);

        List<Monster> monsters = level.getEntitiesOfClass(Monster.class, box, SleepMonsterHighlight::preventsRest);

        HIGHLIGHTED.clear();
        HIGHLIGHTED.addAll(monsters);
        cachedLevel = level;
        highlightUntilNanos = System.nanoTime() + highlightDurationTicks() * 50_000_000L;

        if (loggedFirstUse == false)
        {
            loggedFirstUse = true;
            XtweakLog.debug("高亮影响睡觉的怪物", "首次生效",
                    "已生效（纯客户端，瞬时触发）：本次命中 {} 只，半径 水平 {} / 垂直 {}，时长 {} tick，样式 {}",
                    monsters.size(), horizontal, vertical, highlightDurationTicks(),
                    getStyle().getStringValue());
        }
    }

    private static boolean containsTranslatableKey(Component component, String key)
    {
        if (component == null)
        {
            return false;
        }

        ComponentContents contents = component.getContents();

        if (contents instanceof TranslatableContents translatable && key.equals(translatable.getKey()))
        {
            return true;
        }

        for (Component sibling : component.getSiblings())
        {
            if (containsTranslatableKey(sibling, key))
            {
                return true;
            }
        }

        return false;
    }


    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (cachedLevel != level)
        {
            cachedLevel = level;
            HIGHLIGHTED.clear();
            highlightUntilNanos = 0L;
        }

        if (HIGHLIGHTED.isEmpty())
        {
            return;
        }

        if (isEnabled() == false || System.nanoTime() >= highlightUntilNanos)
        {
            HIGHLIGHTED.clear();
            highlightUntilNanos = 0L;
        }
    }

    public static double verticalRangeFor(double horizontal)
    {
        if (horizontal == VANILLA_HORIZONTAL_RANGE)
        {
            return VANILLA_VERTICAL_RANGE;
        }

        return VANILLA_VERTICAL_RANGE * (horizontal / VANILLA_HORIZONTAL_RANGE);
    }

    private static boolean preventsRest(Monster monster)
    {
        return monster.isAlive();
    }

    private static boolean isNight(Level level)
    {
        if (level.dimensionType().hasFixedTime())
        {
            return false;
        }

        long time = level.getDayTime() % 24000L;
        return time >= 13000L && time <= 23000L;
    }

    private static boolean isHoldingBed(LocalPlayer player)
    {
        return isBed(player.getMainHandItem()) || isBed(player.getOffhandItem());
    }

    private static boolean isBed(ItemStack stack)
    {
        return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof BedBlock;
    }


    public static void applyRenderState(Entity entity, EntityRenderState state)
    {
        if (state == null || isActive() == false || isOutlineOrGlow() == false || isHighlighted(entity) == false)
        {
            return;
        }

        if (state.outlineColor == 0)
        {
            state.outlineColor = OUTLINE_WHITE;
        }

        if (getStyle() == ConfigEnums.SleepMonsterHighlightStyle.GLOW)
        {
            state.lightCoords = LightTexture.FULL_BRIGHT;
        }
    }


    public static void submitBoxes(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector)
    {
        if (HIGHLIGHTED.isEmpty() || isActive() == false || isBox() == false || levelRenderState == null)
        {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;

        if (cameraPos == null)
        {
            return;
        }

        for (Entity entity : new ArrayList<>(HIGHLIGHTED))
        {
            if (entity.isRemoved() || entity.isAlive() == false)
            {
                continue;
            }

            AABB box = entity.getBoundingBox().inflate(0.05D);

            double offsetX = box.minX - cameraPos.x;
            double offsetY = box.minY - cameraPos.y;
            double offsetZ = box.minZ - cameraPos.z;
            VoxelShape shape = Shapes.create(box.move(-box.minX, -box.minY, -box.minZ));

            int color = HighlightStyles.color(HighlightStyles.Kind.ERROR, BOX_COLOR);
            float width = HighlightStyles.width(HighlightStyles.Kind.ERROR, BOX_LINE_WIDTH);
            boolean penetrate = HighlightStyles.penetrate(HighlightStyles.Kind.ERROR);

            RenderType lineType = HighlightStyles.linesType(penetrate);
            int lineMask = HighlightStyles.maskOf(lineType);

            GeometrySources.markAt("睡眠怪物高亮", lineType,
                    entity.getX(), entity.getY(), entity.getZ());

            collector.submitCustomGeometry(poseStack, lineType,
                    (pose, consumer) -> writeBoxEdges(consumer, pose, shape, offsetX, offsetY, offsetZ,
                            color, width, lineMask));
        }
    }

    private static void writeBoxEdges(VertexConsumer consumer,
                                      PoseStack.Pose pose,
                                      VoxelShape shape,
                                      double offsetX, double offsetY, double offsetZ,
                                      int color, float lineWidth, int mask)
    {
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) ->
        {
            Vector3f normal = new Vector3f(
                    (float) (x2 - x1), (float) (y2 - y1), (float) (z2 - z1)).normalize();

            HighlightStyles.vertex(consumer, pose, color, mask, lineWidth,
                    normal.x, normal.y, normal.z,
                    (float) (x1 + offsetX), (float) (y1 + offsetY), (float) (z1 + offsetZ));

            HighlightStyles.vertex(consumer, pose, color, mask, lineWidth,
                    normal.x, normal.y, normal.z,
                    (float) (x2 + offsetX), (float) (y2 + offsetY), (float) (z2 + offsetZ));
        });
    }
}
