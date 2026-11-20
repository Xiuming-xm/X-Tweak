package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.StackedBarsGuiAccessor;
import ink.xiuming.xtweak.options.ModRequirements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

public final class StackedBarsRenderer
{
    private static final int PER_ROW = 10;

    private static final int ICON_SIZE = 9;

    private static final int ICON_SEPARATION = 8;

    public static final int ROW_SPACING = 10;

    private static final int ARMOR_OFFSET = 10;

    private static final int LEFT_X_OFFSET = 91;

    private static final int HEALTH_Y_FROM_BOTTOM = 39;

    private static final int HEALTH_POINTS_PER_ROW = 20;

    public static final int ARMOR_POINTS_PER_ROW = 20;

    public static final int OVERFLOW_TINT = 0xA0606060;

    private static final int NUMBER_COLOR = 0xFFFFFFFF;

    private static final int NUMBER_GAP = 2;

    private static final int FONT_LINE_HEIGHT = 8;

    private static final Identifier ARMOR_FULL_SPRITE = Identifier.withDefaultNamespace("hud/armor_full");
    private static final Identifier ARMOR_HALF_SPRITE = Identifier.withDefaultNamespace("hud/armor_half");
    private static final Identifier ARMOR_EMPTY_SPRITE = Identifier.withDefaultNamespace("hud/armor_empty");

    private static final String[] EXTERNAL_ARMOR_BAR_MOD_IDS = { "detailabreconst", "detailab" };

    private static Boolean detailedArmorBarCache;

    private static boolean logged = false;

    private StackedBarsRenderer()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.STACKED_STATUS_BARS.getBooleanValue();
    }

    public static boolean stackHealth()
    {
        return PersonalConfig.StackedStatusBars.STACK_HEALTH.getBooleanValue();
    }

    public static boolean stackArmor()
    {
        return PersonalConfig.StackedStatusBars.STACK_ARMOR.getBooleanValue();
    }

    public static boolean showNumbers()
    {
        return PersonalConfig.StackedStatusBars.SHOW_NUMBERS.getBooleanValue();
    }

    private static long ticks;

    public static long ticks()
    {
        return ticks;
    }

    public static void advanceTick()
    {
 ticks++;
    }

    public static boolean detailedArmorBar()
    {
        if (detailedArmorBarCache == null)
        {
            boolean found = false;

            for (String modId : EXTERNAL_ARMOR_BAR_MOD_IDS)
            {
                if (ModRequirements.isLoaded(modId))
                {
                    found = true;
                    break;
                }
            }

            detailedArmorBarCache = found;
            XtweakLog.debug("堆叠显示血量/护甲", "细节护甲条 检测",
                    "{}（命中 = 它本体在场，护甲整条让给它画；未命中 = 由本模组自己的「细节盔甲」实现画。检测结果 {}）",
                    String.join(" / ", EXTERNAL_ARMOR_BAR_MOD_IDS), found ? "命中" : "未命中");
        }

        return detailedArmorBarCache;
    }

    public static boolean shouldYield()
    {
        return isEnabled() == false || stackHealth() == false;
    }

    public static boolean shouldSkipVanillaArmor()
    {
        if (detailedArmorBar())
        {
            return false;
        }

        if (ArmorDetailRenderer.isEnabled())
        {
            return true;
        }

        return isEnabled() && stackArmor();
    }


    public static int vanillaHealthY(int guiHeight)
    {
        return guiHeight - HEALTH_Y_FROM_BOTTOM;
    }

    public static int healthLeftX(int guiWidth)
    {
        return guiWidth / 2 - LEFT_X_OFFSET;
    }

    public static int healthBaseY(int guiHeight)
    {
        return vanillaHealthY(guiHeight);
    }

    public static int totalRows(int healthSlots, int absorbSlots)
    {
        return Math.max(1, Mth.ceil((healthSlots + absorbSlots) / (float) PER_ROW));
    }

    public static int displayRows(int trueRows)
    {
        return trueRows;
    }

    public static int armorY(int healthBaseY, int rows)
    {
        return healthBaseY - Math.max(0, rows - 1) * ROW_SPACING - ARMOR_OFFSET;
    }

    public static int foodY(int guiHeight)
    {
        return vanillaHealthY(guiHeight);
    }

    public static int airY(int guiHeight, int vehicleHearts)
    {
        return vanillaHealthY(guiHeight) - ROW_SPACING;
    }

    public static int vehicleBarY(int guiHeight, boolean hasAir)
    {
        return hasAir
                ? vanillaHealthY(guiHeight) - ROW_SPACING * 2
                : vanillaHealthY(guiHeight) - ROW_SPACING;
    }


    public static void renderHealthBar(StackedBarsGuiAccessor gui, GuiGraphics guiGraphics, Player player,
            float maxHealth, int absorption, int displayHealth, int heartOffsetByRegen,
            boolean blink, int vehicleHearts, RandomSource random)
    {
        if (logged == false)
        {
            logged = true;
            XtweakLog.debug("堆叠显示血量/护甲", "首次生效",
                    "血量按 20 点一行向上堆叠、行数用原版字体绘制，最后一颗心交给「更精细的显示生命值」按比例裁切（两者共存）；"
                            + "护甲由{}绘制（数字贴图为 All Rights Reserved，未复制；本会话只打这一条）",
                    armorRendererName());
        }

        int guiWidth = guiGraphics.guiWidth();
        int guiHeight = guiGraphics.guiHeight();
        int leftX = healthLeftX(guiWidth);
        int rightX = guiWidth / 2 + LEFT_X_OFFSET;

        int healthY = healthBaseY(guiHeight);
        int healthSlots = Mth.ceil(maxHealth / 2.0);
        int absorbSlots = Mth.ceil(absorption / 2.0);
        int rows = 1;
        int armorY = armorY(healthY, rows);

        if (detailedArmorBar())
        {
            StackedBarsGuiAccessor.xtweak$invokeRenderArmor(guiGraphics, player, healthY, rows, ROW_SPACING, leftX);
        }
        else if (ArmorDetailRenderer.isEnabled())
        {
            ArmorDetailRenderer.drawArmorBar(guiGraphics, player, leftX, armorY, player.getArmorValue());
        }
        else if (stackArmor())
        {
            drawArmorBar(guiGraphics, player, leftX, armorY);
        }
        else
        {
            StackedBarsGuiAccessor.xtweak$invokeRenderArmor(guiGraphics, player, healthY, 1, ROW_SPACING, leftX);
        }

        PreciseHeartRenderer.beginPass(player, leftX, healthY, ROW_SPACING, maxHealth);

        try
        {
            drawHeartRows(guiGraphics, player, leftX, healthY, healthSlots, absorbSlots,
                    displayHealth, heartOffsetByRegen, blink, absorption, random);
        }
        finally
        {
            PreciseHeartRenderer.endPass();
        }

        if (showNumbers())
        {
            drawRowCount(guiGraphics, leftX, healthY, Mth.ceil(player.getHealth()), HEALTH_POINTS_PER_ROW);

            if (stackArmor() && detailedArmorBar() == false)
            {
                drawRowCount(guiGraphics, leftX, armorY, player.getArmorValue(), ARMOR_POINTS_PER_ROW);
            }
        }

        if (vehicleHearts == 0)
        {
            gui.xtweak$invokeRenderFood(guiGraphics, player, foodY(guiHeight), rightX);
        }

        int airCompensation = vehicleAirRows(vehicleHearts) * ROW_SPACING;

        gui.xtweak$invokeRenderAirBubbles(guiGraphics, player, vehicleHearts,
                airY(guiHeight, vehicleHearts) + airCompensation, rightX);
    }

    public static int vehicleAirRows(int vehicleHearts)
    {
        return Mth.ceil(vehicleHearts / 10.0F) - 1;
    }

    public static void renderArmorOnly(GuiGraphics guiGraphics, Player player)
    {
        boolean detail = ArmorDetailRenderer.isEnabled();

        if (player == null || detailedArmorBar())
        {
            return;
        }

        if (detail == false && (isEnabled() == false || stackArmor() == false))
        {
            return;
        }

        int baseY = armorY(healthBaseY(guiGraphics.guiHeight()), vanillaHealthRows(player));
        int leftX = healthLeftX(guiGraphics.guiWidth());

        if (detail)
        {
            ArmorDetailRenderer.drawArmorBar(guiGraphics, player, leftX, baseY, player.getArmorValue());
            return;
        }

        drawArmorBar(guiGraphics, player, leftX, baseY);

        if (showNumbers())
        {
            drawRowCount(guiGraphics, leftX, baseY, player.getArmorValue(), ARMOR_POINTS_PER_ROW);
        }
    }

    public static int vanillaHealthRows(Player player)
    {
        float maxHealth = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH),
                (float) Mth.ceil(player.getHealth()));
        int absorption = Mth.ceil(player.getAbsorptionAmount());

        return totalRows(Mth.ceil(maxHealth / 2.0), Mth.ceil(absorption / 2.0));
    }

    private static String armorRendererName()
    {
        if (detailedArmorBar())
        {
            return "细节护甲条（检测到它，整条让位）";
        }

        return ArmorDetailRenderer.isEnabled() ? "本模组的「细节盔甲」实现" : "原版图标堆叠";
    }


    private static void drawHeartRows(GuiGraphics guiGraphics, Player player, int leftX, int healthBaseY,
            int healthSlots, int absorbSlots, int displayHealth, int heartOffsetByRegen, boolean blink,
            int absorption, RandomSource random)
    {
        int ceilHealth = Mth.ceil(player.getHealth());
        boolean hardcore = player.level().getLevelData().isHardcore();
        HeartSprites.Kind heartType = HeartSprites.forPlayer(player, false);
        HeartSprites.Kind absorptionType = HeartSprites.forPlayer(player, true);
        int totalSlots = healthSlots + absorbSlots;

        int maxSlots = displayRows(totalRows(healthSlots, absorbSlots)) * PER_ROW;

        int visibleSlots = Math.min(totalSlots, maxSlots);

        int litHearts = Mth.ceil(ceilHealth / 2.0);
        int currentRow = litHearts <= 0 ? 0 : (litHearts - 1) / PER_ROW;

        boolean rowExactlyFull = ceilHealth > 0
                && ceilHealth % HEALTH_POINTS_PER_ROW == 0
                && litHearts % PER_ROW == 0;
        int shadowRow = rowExactlyFull ? -1 : currentRow - 1;

        for (int col = 0; col < PER_ROW; col++)
        {
            int slotOfCurrent = col + currentRow * PER_ROW;
            int slotOfShadow = col + shadowRow * PER_ROW;

            boolean hasCurrent = slotOfCurrent < visibleSlots;
            boolean hasShadow = shadowRow >= 0 && slotOfShadow < visibleSlots;

            if (hasCurrent == false && hasShadow == false)
            {
                continue;
            }

            int x = leftX + col * ICON_SEPARATION;

            int y = healthBaseY;

            if (ceilHealth + absorption <= 4)
            {
                y += random.nextInt(2);
            }

            if (col < healthSlots && col == heartOffsetByRegen)
            {
                y -= 2;
            }

            drawHeart(guiGraphics, HeartSprites.Kind.CONTAINER, x, y, hardcore, false, false, 0xFFFFFFFF);

            if (hasShadow)
            {
                drawHeartSlot(guiGraphics, player, x, y, slotOfShadow, healthSlots, absorbSlots,
                        ceilHealth, displayHealth, blink, absorption,
                        heartType, absorptionType, hardcore, OVERFLOW_TINT, true);
            }

            if (hasCurrent)
            {
                drawHeartSlot(guiGraphics, player, x, y, slotOfCurrent, healthSlots, absorbSlots,
                        ceilHealth, displayHealth, blink, absorption,
                        heartType, absorptionType, hardcore, 0xFFFFFFFF, false);
            }
        }
    }

    private static void drawHeartSlot(GuiGraphics guiGraphics, Player player, int x, int y, int slot,
            int healthSlots, int absorbSlots, int ceilHealth, int displayHealth, boolean blink, int absorption,
            HeartSprites.Kind heartType, HeartSprites.Kind absorptionType, boolean hardcore,
            int tint, boolean shadow)
    {
        int value = slot * 2;
        boolean drewSomething = false;

        if (slot >= healthSlots)
        {
            int absorptionValue = value - healthSlots * 2;

            if (absorptionValue < absorption)
            {
                drawHeart(guiGraphics, absorptionType, x, y, hardcore, false,
                        absorptionValue + 1 == absorption, tint);
                drewSomething = true;
            }
        }
        else
        {
            if (blink && value < displayHealth)
            {
                drawHeart(guiGraphics, heartType, x, y, hardcore, true, value + 1 == displayHealth, tint);
                drewSomething = true;
            }

            if (value < ceilHealth)
            {
                drawHeart(guiGraphics, heartType, x, y, hardcore, false, value + 1 == ceilHealth, tint);
                drewSomething = true;
            }
        }

        if (drewSomething == false && shadow)
        {
            drawHeart(guiGraphics, HeartSprites.Kind.CONTAINER, x, y, hardcore, false, false, tint);
        }
    }

    private static void drawHeart(GuiGraphics guiGraphics, HeartSprites.Kind heartType, int x, int y,
            boolean hardcore, boolean blinking, boolean half, int tint)
    {
        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED,
                HeartSprites.get(heartType, hardcore, half, blinking), x, y, ICON_SIZE, ICON_SIZE, tint);
    }


    private static void drawArmorBar(GuiGraphics guiGraphics, Player player, int leftX, int baseY)
    {
        int armor = player.getArmorValue();

        if (armor <= 0)
        {
            return;
        }

        if (ArmorDetailRenderer.isEnabled())
        {
            ArmorDetailRenderer.drawArmorBar(guiGraphics, player, leftX, baseY, armor);
            return;
        }

        int iconsPerRow = ARMOR_POINTS_PER_ROW / 2;
        int rows = Mth.ceil(armor / (float) ARMOR_POINTS_PER_ROW);
        int currentRow = rows <= 0 ? 0 : (rows - 1);
        int shadowRow = currentRow - 1;

        for (int col = 0; col < iconsPerRow; col++)
        {
            int x = leftX + col * ICON_SEPARATION;

            int currentThreshold = (currentRow * iconsPerRow + col) * 2 + 1;
            int shadowThreshold = shadowRow < 0 ? -1 : (shadowRow * iconsPerRow + col) * 2 + 1;

            if (shadowRow >= 0)
            {
                drawArmorCell(guiGraphics, x, baseY, shadowThreshold, armor, OVERFLOW_TINT, true);
            }

            drawArmorCell(guiGraphics, x, baseY, currentThreshold, armor, 0xFFFFFFFF, false);
        }
    }

    private static void drawArmorCell(GuiGraphics guiGraphics, int x, int y, int threshold, int armor,
            int tint, boolean shadow)
    {
        if (threshold < 0)
        {
            return;
        }

        if (threshold < armor)
        {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_FULL_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
        else if (threshold == armor)
        {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_HALF_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
        else if (threshold - 1 < armor)
        {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_EMPTY_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
        else if (shadow)
        {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_EMPTY_SPRITE, x, y,
                    ICON_SIZE, ICON_SIZE, tint);
        }
    }


    private static void drawRowCount(GuiGraphics guiGraphics, int leftX, int rowY, int barValue, int pointsPerRow)
    {
        if (barValue <= 0 || pointsPerRow <= 0)
        {
            return;
        }

        float rowCount = barValue / (float) pointsPerRow;

        if (rowCount <= 1.0F)
        {
            return;
        }

        String text = Mth.floor(rowCount) + "x";
        Font font = Minecraft.getInstance().font;
        int textWidth = font.width(text);

        int textX = leftX - NUMBER_GAP - textWidth;
        int textY = rowY + (ICON_SIZE - FONT_LINE_HEIGHT) / 2;

        guiGraphics.drawString(font, Component.literal(text), textX, textY, NUMBER_COLOR, true);
    }
}
