package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

public final class ArmorDetailRenderer
{
    private static final int ICONS_PER_ROW = 10;

    private static final int ICON_SIZE = 9;

    private static final int ICON_SEPARATION = 8;


    private static final Identifier ARMOR_BAR_TEXTURE =
            Identifier.fromNamespaceAndPath("xtweak", "textures/gui/detailarmor/armor_bar.png");

    private static final int ARMOR_BAR_SIZE = 128;

    private static final int TRIM_TEXTURE_SIZE = 18;


    private static final int V_ICON = 9;

    private static final int U_EMPTY = 45;
    private static final int V_EMPTY = 0;

    private static final int U_OUTLINE = 9;
    private static final int U_OUTLINE_HALF = 27;
    private static final int V_OUTLINE = 0;

    private static final int U_THORNS_FULL = 36;
    private static final int U_THORNS_HALF = 27;
    private static final int V_THORNS = 18;

    private static final int V_AURA_FULL = 27;
    private static final int V_AURA_RIGHT = 36;
    private static final int V_AURA_LEFT = 45;
    private static final int AURA_FRAMES = 12;

    private static final int AURA_TICK_DIVISOR = 3;

    private static final int AURA_PERIOD = 36;

    private record MaterialCell(int fullU, int halfU, int v, boolean dyed)
    {
    }

    private static final MaterialCell MATERIAL_DEFAULT = new MaterialCell(63, 54, V_ICON, false);

    private static final Map<Item, MaterialCell> MATERIAL_CELLS = new HashMap<>();

    static
    {
        MaterialCell netherite = new MaterialCell(9, 0, V_ICON, false);
        MaterialCell diamond = new MaterialCell(27, 18, V_ICON, false);
        MaterialCell turtle = new MaterialCell(45, 36, V_ICON, false);
        MaterialCell iron = new MaterialCell(63, 54, V_ICON, false);
        MaterialCell chainmail = new MaterialCell(81, 72, V_ICON, false);
        MaterialCell golden = new MaterialCell(99, 90, V_ICON, false);
        MaterialCell leather = new MaterialCell(117, 108, V_ICON, true);
        MaterialCell copper = new MaterialCell(9, 0, 74, false);

        register(netherite, Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE,
                Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS);
        register(diamond, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE,
                Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
        register(turtle, Items.TURTLE_HELMET);
        register(iron, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
        register(chainmail, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE,
                Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS);
        register(golden, Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE,
                Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS);
        register(leather, Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE,
                Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS);
        register(copper, Items.COPPER_HELMET, Items.COPPER_CHESTPLATE,
                Items.COPPER_LEGGINGS, Items.COPPER_BOOTS);
    }

    private static void register(MaterialCell cell, Item... items)
    {
        for (Item item : items)
        {
            MATERIAL_CELLS.put(item, cell);
        }
    }

    private static final Map<String, Identifier> TRIM_TEXTURES = new HashMap<>();

    static
    {
        for (String name : new String[] {
                "amethyst", "copper", "diamond", "emerald", "gold", "iron",
                "lapis", "netherite", "quartz", "redstone", "resin"
        })
        {
            TRIM_TEXTURES.put(name,
                    Identifier.fromNamespaceAndPath("xtweak", "textures/gui/detailarmor/trim_" + name + ".png"));
        }
    }

    private static final float DURABILITY_FLASH_DAMAGE_RATIO = 0.92F;

    private static final int AURA_ALPHA = 80;

    private static final int ANIM_SPEED = 30;

    private static final int THORNS_DURATION = 12;

    private static final int MENDING_WINDOW = 12;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };


    private static java.util.UUID lastPlayerId;

    private static float lastHealth = -1.0F;

    private static int lastExperience;

    private static long lastThorns;

    private static long lastMending;

    private static int lastWarnLevel;

    private static long lastWarnTick;

    private ArmorDetailRenderer()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ARMOR_DETAIL.getBooleanValue();
    }

    public static boolean durabilityWarn()
    {
        return PersonalConfig.ArmorDetail.DURABILITY_WARN.getBooleanValue();
    }

    public static boolean enchantIndicator()
    {
        return PersonalConfig.ArmorDetail.ENCHANT_INDICATOR.getBooleanValue();
    }

    public static boolean mendingIndicator()
    {
        return PersonalConfig.ArmorDetail.MENDING_INDICATOR.getBooleanValue();
    }

    public static boolean thornsIndicator()
    {
        return PersonalConfig.ArmorDetail.THORNS_INDICATOR.getBooleanValue();
    }

    public static int warnLevel()
    {
        return Math.max(0, Math.min(4, PersonalConfig.ArmorDetail.DURABILITY_WARN_LEVEL.getIntegerValue()));
    }

    public static void tick(Player player, long ticks)
    {
        if (player == null)
        {
            lastHealth = -1.0F;
            lastExperience = 0;
            lastWarnLevel = 0;
            lastPlayerId = null;
            return;
        }

        if (lastPlayerId == null || lastPlayerId.equals(player.getUUID()) == false)
        {
            lastPlayerId = player.getUUID();
            lastHealth = -1.0F;
            lastExperience = player.totalExperience;
            lastWarnLevel = 0;
        }

        float health = player.getHealth();

        if (lastHealth > health && lastHealth != -1.0F && hasThorns(player))
        {
            lastThorns = ticks;
        }

        lastHealth = health;

        if (player.totalExperience > lastExperience)
        {
            lastMending = ticks;
        }

        lastExperience = player.totalExperience;

        int level = worstDurabilityLevel(player);

        if (level > lastWarnLevel)
        {
            lastWarnLevel = level;
            return;
        }

        if (level > 0 && level < lastWarnLevel && ticks - lastWarnTick >= 100L)
        {
            lastWarnTick = ticks;
        }

        lastWarnLevel = level;
    }

    public static void drawArmorBar(GuiGraphics guiGraphics, Player player, int leftX, int baseY, int armor)
    {
        if (armor <= 0)
        {
            return;
        }

        List<Point> points = armorPoints(player);

        int currentRow = (armor - 1) / StackedBarsRenderer.ARMOR_POINTS_PER_ROW;
        int rowStart = currentRow * StackedBarsRenderer.ARMOR_POINTS_PER_ROW;

        boolean stacked = armor > StackedBarsRenderer.ARMOR_POINTS_PER_ROW;

        int currentY = baseY;

        int worstTier = durabilityWarn() ? worstDurabilityLevel(player) : 0;
        int flashAlpha = worstTier > 0 ? lowDurabilityAlpha(StackedBarsRenderer.ticks()) : 0;
        int flashColor = withAlpha(0xFFFF1919, flashAlpha);

        int warnRgb = warnRgb(worstTier);
        int warnColor = warnRgb == 0
                ? 0
                : withAlpha(warnRgb, notifyAlpha(StackedBarsRenderer.ticks(), worstTier));

        int thornsOverlayColor = thornsIndicator() ? thornsColor(StackedBarsRenderer.ticks()) : 0;

        if (stacked)
        {
            drawShadowRow(guiGraphics, leftX, currentY, points);
        }

        for (int col = 0; col < ICONS_PER_ROW; col++)
        {
            int firstIndex = rowStart + col * 2;
            int secondIndex = firstIndex + 1;
            int x = leftX + col * ICON_SEPARATION;

            Point first = firstIndex < points.size() ? points.get(firstIndex) : null;
            Point second = secondIndex < points.size() ? points.get(secondIndex) : null;
            boolean hasFirst = firstIndex < armor;
            boolean hasSecond = secondIndex < armor;
            boolean fullIcon = hasFirst && hasSecond && first != null && second != null && first.sameItem(second);
            boolean twoHalves = hasFirst && hasSecond && fullIcon == false;
            boolean leftHalfOnly = hasFirst && hasSecond == false;

            if (fullIcon)
            {
                drawIcon(guiGraphics, first, x, currentY, false, false);
            }
            else if (twoHalves)
            {
                drawIcon(guiGraphics, second, x, currentY, true, true);
                drawIcon(guiGraphics, first, x, currentY, true, false);
            }
            else if (leftHalfOnly)
            {
                drawBaseCell(guiGraphics, x, currentY, stacked, points, firstIndex);
                drawIcon(guiGraphics, first, x, currentY, true, false);
            }
            else
            {
                drawBaseCell(guiGraphics, x, currentY, stacked, points, firstIndex);
                continue;
            }


            if (enchantIndicator())
            {
                if (fullIcon || leftHalfOnly)
                {
                    String trim = trimMaterial(first);

                    if (trim != null)
                    {
                        drawTrim(guiGraphics, x, currentY, trim, leftHalfOnly, false);
                    }
                    else
                    {
                        drawAura(guiGraphics, x, currentY, fullIcon ? 0 : 2, protectBorderColor(first));
                    }
                }
                else
                {
                    String trimFirst = trimMaterial(first);
                    String trimSecond = trimMaterial(second);

                    if (trimFirst != null || trimSecond != null)
                    {
                        if (trimSecond != null)
                        {
                            drawTrim(guiGraphics, x, currentY, trimSecond, true, true);
                        }

                        if (trimFirst != null)
                        {
                            drawTrim(guiGraphics, x, currentY, trimFirst, true, false);
                        }
                    }
                    else
                    {
                        drawAura(guiGraphics, x, currentY, 1, protectBorderColor(second));
                        drawAura(guiGraphics, x, currentY, 2, protectBorderColor(first));
                    }
                }
            }

            if (thornsOverlayColor != 0)
            {
                drawThorns(guiGraphics, x, currentY, fullIcon ? 0 : 2, false, thornsOverlayColor);

                if (twoHalves)
                {
                    drawThorns(guiGraphics, x, currentY, 1, true, thornsOverlayColor);
                }
            }

            if (mendingIndicator() && (hasMending(first) || hasMending(second)))
            {
                drawMendingSparkle(guiGraphics, x, currentY, StackedBarsRenderer.ticks());
            }

            if (flashAlpha != 0)
            {
                drawDurabilityOutline(guiGraphics, x, currentY, fullIcon, twoHalves, first, second, flashColor);
            }

            if (warnColor != 0)
            {
                drawDurabilityOutline(guiGraphics, x, currentY, fullIcon, twoHalves, first, second, warnColor);
            }
        }

    }

    private static void drawShadowRow(GuiGraphics guiGraphics, int leftX, int y, List<Point> points)
    {
        for (int col = 0; col < ICONS_PER_ROW; col++)
        {
            drawBaseCell(guiGraphics, leftX + col * ICON_SEPARATION, y, true, points, col * 2);
        }
    }

    private static void drawBaseCell(GuiGraphics guiGraphics, int x, int y, boolean stacked,
            List<Point> points, int index)
    {
        if (stacked == false)
        {
            drawCell(guiGraphics, x, y, U_EMPTY, V_EMPTY, false, 0xFFFFFFFF);
            return;
        }

        Point reference = null;

        for (int i = Math.min(index, points.size() - 1); i >= 0 && reference == null; i--)
        {
            reference = points.get(i);
        }

        if (reference == null && points.isEmpty() == false)
        {
            reference = points.get(points.size() - 1);
        }

        MaterialCell cell = materialFor(reference);
        drawCell(guiGraphics, x, y, cell.fullU(), cell.v(), false,
                StackedBarsRenderer.OVERFLOW_TINT);
    }

    private static void drawIcon(GuiGraphics guiGraphics, Point point, int x, int y, boolean half, boolean mirror)
    {
        MaterialCell cell = materialFor(point);
        int color = iconColor(cell, point);

        drawCell(guiGraphics, x, y, half ? cell.halfU() : cell.fullU(), cell.v(), mirror, color);
    }

    private static void drawCell(GuiGraphics guiGraphics, int x, int y, int u, int v, boolean mirror, int color)
    {
        if (mirror)
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, ARMOR_BAR_TEXTURE,
                    x, y, u + ICON_SIZE, v, ICON_SIZE, ICON_SIZE, -ICON_SIZE, ICON_SIZE,
                    ARMOR_BAR_SIZE, ARMOR_BAR_SIZE, color);
        }
        else
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, ARMOR_BAR_TEXTURE,
                    x, y, u, v, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE,
                    ARMOR_BAR_SIZE, ARMOR_BAR_SIZE, color);
        }
    }

    private static void drawDurabilityOutline(GuiGraphics guiGraphics, int x, int y, boolean fullIcon,
            boolean twoHalves, Point first, Point second, int color)
    {
        if (fullIcon)
        {
            if (isDurabilityCritical(first))
            {
                drawCell(guiGraphics, x, y, U_OUTLINE, V_OUTLINE, false, color);
            }

            return;
        }

        if (twoHalves)
        {
            if (isDurabilityCritical(second))
            {
                drawCell(guiGraphics, x, y, U_OUTLINE_HALF, V_OUTLINE, true, color);
            }

            if (isDurabilityCritical(first))
            {
                drawCell(guiGraphics, x, y, U_OUTLINE_HALF, V_OUTLINE, false, color);
            }

            return;
        }

        if (isDurabilityCritical(first))
        {
            drawCell(guiGraphics, x, y, U_OUTLINE_HALF, V_OUTLINE, false, color);
        }
    }

    private static void drawAura(GuiGraphics guiGraphics, int x, int y, int half, int color)
    {
        if (color == 0 || half < 0)
        {
            return;
        }

        long t = StackedBarsRenderer.ticks() / AURA_TICK_DIVISOR % AURA_PERIOD;

        if (t >= AURA_FRAMES)
        {
            return;
        }

        int v = half == 0 ? V_AURA_FULL : (half == 1 ? V_AURA_RIGHT : V_AURA_LEFT);
        drawCell(guiGraphics, x, y, (int) (t % AURA_FRAMES) * ICON_SIZE, v, false,
                withAlpha(color, AURA_ALPHA));
    }

    private static void drawThorns(GuiGraphics guiGraphics, int x, int y, int half, boolean mirror, int color)
    {
        if (half == 0)
        {
            drawCell(guiGraphics, x, y, U_THORNS_FULL, V_THORNS, false, color);
        }
        else
        {
            drawCell(guiGraphics, x, y, U_THORNS_HALF, V_THORNS, mirror, color);
        }
    }

    private static void drawTrim(GuiGraphics guiGraphics, int x, int y, String material, boolean half, boolean mirror)
    {
        Identifier texture = TRIM_TEXTURES.get(material);

        if (texture == null)
        {
            return;
        }

        int u = half ? ICON_SIZE : 0;

        if (mirror)
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture,
                    x, y, u + ICON_SIZE, 0.0F, ICON_SIZE, ICON_SIZE, -ICON_SIZE, ICON_SIZE,
                    TRIM_TEXTURE_SIZE, TRIM_TEXTURE_SIZE, 0xFFFFFFFF);
        }
        else
        {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture,
                    x, y, u, 0.0F, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE,
                    TRIM_TEXTURE_SIZE, TRIM_TEXTURE_SIZE, 0xFFFFFFFF);
        }
    }


    private static List<Point> armorPoints(Player player)
    {
        List<Point> points = new ArrayList<>();

        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack stack = player.getItemBySlot(slot);

            if (stack.isEmpty())
            {
                continue;
            }

            ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                    ItemAttributeModifiers.EMPTY);
            int defense = (int) modifiers.compute(
                    net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0.0, slot);

            for (int i = 0; i < defense; i++)
            {
                points.add(new Point(stack));
            }
        }

        return points;
    }

    private static MaterialCell materialFor(Point point)
    {
        if (point == null)
        {
            return MATERIAL_DEFAULT;
        }

        MaterialCell cell = MATERIAL_CELLS.get(point.stack().getItem());
        return cell == null ? MATERIAL_DEFAULT : cell;
    }

    private static int iconColor(MaterialCell cell, Point point)
    {
        if (cell.dyed() == false || point == null)
        {
            return 0xFFFFFFFF;
        }

        return 0xFF000000 | (DyedItemColor.getOrDefault(point.stack(), DyedItemColor.LEATHER_COLOR) & 0xFFFFFF);
    }

    private record Point(ItemStack stack)
    {
        boolean sameItem(Point other)
        {
            return other != null && this.stack == other.stack;
        }
    }


    private static int worstDurabilityLevel(Player player)
    {
        int level = 0;
        int configured = warnLevel();

        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack stack = player.getItemBySlot(slot);

            if (stack.isEmpty() || stack.getMaxDamage() <= 0)
            {
                continue;
            }

            float percent = durabilityPercent(stack);
            int tier = tierFor(percent, configured);
            level = Math.max(level, tier);
        }

        return level;
    }

    private static int tierFor(float percent, int configured)
    {
        if (configured >= 4 && percent <= 50.0F)
        {
            return 4;
        }

        if (configured >= 3 && percent <= 25.0F)
        {
            return 3;
        }

        if (configured >= 2 && percent <= 10.0F)
        {
            return 2;
        }

        if (configured >= 1 && percent <= 5.0F)
        {
            return 1;
        }

        return 0;
    }

    private static float durabilityPercent(ItemStack stack)
    {
        int maxDamage = stack.getMaxDamage();
        return maxDamage <= 0 ? 100.0F : (1.0F - (float) stack.getDamageValue() / (float) maxDamage) * 100.0F;
    }

    private static boolean isDurabilityCritical(Point point)
    {
        if (point == null)
        {
            return false;
        }

        ItemStack stack = point.stack();
        int maxDamage = stack.getMaxDamage();

        if (maxDamage <= 0)
        {
            return false;
        }

        return (float) stack.getDamageValue() / (float) maxDamage >= DURABILITY_FLASH_DAMAGE_RATIO;
    }

    private static int lowDurabilityAlpha(long ticks)
    {
        long cycle = ticks % (ANIM_SPEED * 4L);

        if (cycle >= ANIM_SPEED * 2L)
        {
            return 0;
        }

        return breathe(ticks, ANIM_SPEED, 0.65F);
    }

    private static int notifyAlpha(long ticks, int tier)
    {
        if (tier <= 0 || lastWarnLevel != tier)
        {
            return 0;
        }

        int duration = switch (tier)
        {
            case 4 -> 20;
            case 3 -> 30;
            case 2 -> 40;
            default -> 50;
        };

        long since = ticks - lastWarnTick;

        if (since < 0L || since > duration)
        {
            return 0;
        }

        int speed = ANIM_SPEED / 2;

        if (tier == 1)
        {
            speed /= 2;
        }

        return breathe(ticks, Math.max(1, speed), 0.85F);
    }

    private static int breathe(long ticks, int speed, float peak)
    {
        int divisor = Math.max(1, speed - 1);
        float t = (float) (ticks % speed) / (float) divisor;
        float ratio = ticks % (speed * 2L) < speed ? t * peak : peak * (1.0F - t);

        return Math.round(Math.max(0.0F, Math.min(1.0F, ratio)) * 255.0F);
    }

    private static int warnRgb(int tier)
    {
        return switch (tier)
        {
            case 4 -> 0xFFFF00;
            case 3 -> 0xFFA500;
            case 2 -> 0xFF6400;
            case 1 -> 0xFF0000;
            default -> 0;
        };
    }


    private static int protectBorderColor(Point point)
    {
        ItemStack stack = point == null ? null : point.stack();

        if (stack == null || stack.isEmpty())
        {
            return 0;
        }

        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);

        if (enchantments.isEmpty())
        {
            return 0;
        }

        if (levelOf(enchantments, Enchantments.PROJECTILE_PROTECTION) > 0)
        {
            return 0x99FFFF;
        }

        if (levelOf(enchantments, Enchantments.BLAST_PROTECTION) > 0)
        {
            return 0x7033AD;
        }

        if (levelOf(enchantments, Enchantments.FIRE_PROTECTION) > 0)
        {
            return 0xFFFF00;
        }

        if (levelOf(enchantments, Enchantments.PROTECTION) > 0)
        {
            return 0xD23800;
        }

        return 0;
    }

    private static int levelOf(ItemEnchantments enchantments, net.minecraft.resources.ResourceKey<Enchantment> key)
    {
        for (var entry : enchantments.entrySet())
        {
            if (entry.getKey().is(key))
            {
                return enchantments.getLevel(entry.getKey());
            }
        }

        return 0;
    }

    private static int thornsColor(long ticks)
    {
        if (lastThorns == 0L)
        {
            return 0;
        }

        long since = ticks - lastThorns;

        if (since < 0L || since > THORNS_DURATION)
        {
            return 0;
        }

        int phase1 = THORNS_DURATION / 2;
        int phase2 = phase1 + THORNS_DURATION / 4;

        if (since < phase1)
        {
            return 0xFFFF0000;
        }

        return since < phase2 ? 0xFFFF3C3C : 0xFFFF9696;
    }

    private static boolean hasMending(Point point)
    {
        ItemStack stack = point == null ? null : point.stack();

        if (stack == null || stack.isEmpty())
        {
            return false;
        }

        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        return levelOf(enchantments, Enchantments.MENDING) > 0;
    }

    private static boolean hasThorns(Player player)
    {
        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack stack = player.getItemBySlot(slot);

            if (stack.isEmpty())
            {
                continue;
            }

            ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);

            if (levelOf(enchantments, Enchantments.THORNS) > 0)
            {
                return true;
            }
        }

        return false;
    }

    private static void drawMendingSparkle(GuiGraphics guiGraphics, int x, int y, long ticks)
    {
        long since = ticks - lastMending;

        if (lastMending == 0L || since < 0L || since >= MENDING_WINDOW)
        {
            return;
        }

        double speed = (double) ANIM_SPEED / 2.5;

        int star1 = (int) ((double) ticks / speed % 12.0);

        if (star1 < 6)
        {
            drawSparkle(guiGraphics, x + 1, y + 1, star1 % 3);
        }

        int star2 = (int) ((double) (ticks + 4L) / (speed * 0.8) % 12.0);

        if (star2 < 6)
        {
            drawSparkle(guiGraphics, x + 6, y + 3, star2 % 3);
        }

        int star3 = (int) ((double) (ticks + 8L) / (speed * 0.6) % 12.0);

        if (star3 < 6)
        {
            drawSparkle(guiGraphics, x + 2, y + 6, star3 % 3);
        }
    }

    private static void drawSparkle(GuiGraphics guiGraphics, int x, int y, int frame)
    {
        int alpha = frame == 0 ? 100 : (frame == 1 ? 200 : 255);
        int color = alpha << 24 | 0xFFFFFF;
        int size = 2;

        guiGraphics.fill(x, y, x + size, y + size, color);
        guiGraphics.fill(x, y - 1, x + size, y, color);
        guiGraphics.fill(x, y + size, x + size, y + size + 1, color);
        guiGraphics.fill(x - 1, y, x, y + size, color);
        guiGraphics.fill(x + size, y, x + size + 1, y + size, color);
    }

    private static String trimMaterial(Point point)
    {
        ItemStack stack = point == null ? null : point.stack();

        if (stack == null || stack.isEmpty())
        {
            return null;
        }

        ArmorTrim trim = stack.get(DataComponents.TRIM);

        if (trim == null)
        {
            return null;
        }

        String name = trim.material().value().description().getString().toLowerCase();

        for (String candidate : new String[] {
                "amethyst", "copper", "diamond", "emerald", "gold", "iron",
                "lapis", "netherite", "quartz", "redstone", "resin"
        })
        {
            if (name.contains(candidate) && TRIM_TEXTURES.containsKey(candidate))
            {
                return candidate;
            }
        }

        return null;
    }


    private static int withAlpha(int rgb, int alpha)
    {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }
}
