package ink.xiuming.xtweak.feature.seedmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

public final class SeedMapOverlay
{
    private static final int HOVER_RADIUS = 9;

    
    private static final double MIN_DISPLAY_PIXELS = 4.0D;

    
    private static final long DISPLAY_CELL_BUDGET = 25_000L;

    private static final Map<SeedMapStructure, ItemStack> ICONS = new java.util.EnumMap<>(
            SeedMapStructure.class);

    private SeedMapOverlay()
    {
    }

    private static ItemStack iconOf(SeedMapStructure type)
    {
        ItemStack stack = ICONS.get(type);

        if (stack == null)
        {
            stack = new ItemStack(type.icon());
            ICONS.put(type, stack);
        }

        return stack;
    }

    public static void render(GuiGraphics graphics, int mouseX, int mouseY, XaeroMapAccess.View view)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return;
        }

        if (view == null)
        {
            return;
        }

        double scale = view.guiScalePerBlock();
        double cameraX = view.cameraX();
        double cameraZ = view.cameraZ();

        if (scale <= 0 || Double.isFinite(scale) == false)
        {
            return;
        }

        if (SeedMapFeature.isEnabled() == false || NativeSeedMap.available() == false)
        {
            return;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || client.level == null)
        {
            return;
        }

        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();

        double halfWidth = width / 2.0D / scale;
        double halfHeight = height / 2.0D / scale;

        int minX = (int) Math.floor(cameraX - halfWidth);
        int maxX = (int) Math.ceil(cameraX + halfWidth);
        int minZ = (int) Math.floor(cameraZ - halfHeight);
        int maxZ = (int) Math.ceil(cameraZ + halfHeight);

        SeedMapEngine engine = SeedMapEngine.get();

        SeedMapFilter filter = SeedMapFilter.current();

        if (SeedMapFeature.showBiomes())
        {
            SeedMapEngine.BiomeView biomes = engine.view(cameraX, cameraZ, scale, width, height);

            if (biomes != null)
            {
                drawBiomes(graphics, biomes, filter, cameraX, cameraZ, scale,
                        width, height, minX, minZ, maxX, maxZ);
            }
        }

        if (SeedMapFeature.showStructures())
        {
            drawStructures(graphics, client, engine, filter, cameraX, cameraZ, scale, view.scale(),
                    width, height, minX, minZ, maxX, maxZ, mouseX, mouseY);
        }
    }


    private static void drawBiomes(GuiGraphics graphics, SeedMapEngine.BiomeView view,
            SeedMapFilter filter, double cameraX, double cameraZ, double scale,
            int width, int height, int minX, int minZ, int maxX, int maxZ)
    {
        int alpha = SeedMapFeature.biomeAlpha();

        if (alpha <= 0)
        {
            return;
        }

        
        
        int stride = biomeStride(view, scale);

        List<Rect> rects = biomeRects(view, filter, alpha, stride);

        if (rects.isEmpty())
        {
            return;
        }

        int step = view.step() * stride;
        int originX = view.originX();
        int originZ = view.originZ();

        for (Rect rect : rects)
        {
            int x0 = originX + rect.start * step;

            if (x0 >= maxX)
            {
                continue;
            }

            int x1 = originX + rect.end * step;

            if (x1 <= minX)
            {
                continue;
            }

            int z0 = originZ + rect.topRow * step;

            if (z0 >= maxZ)
            {
                continue;
            }

            int z1 = z0 + rect.rows * step;

            if (z1 <= minZ)
            {
                continue;
            }

            fillCells(graphics, cameraX, cameraZ, scale, width, height, x0, z0, x1, z1, rect.color);
        }
    }


    private static List<Rect> cachedRects = List.of();
    private static SeedMapEngine.BiomeView cachedView;
    private static long cachedStamp = Long.MIN_VALUE;
    private static int cachedAlpha = -1;
    private static int cachedStride = 1;

    
    public static void reset()
    {
        cachedView = null;
        cachedRects = List.of();
        cachedStamp = Long.MIN_VALUE;
        cachedAlpha = -1;
        cachedStride = 1;
        cachedStructureKey = null;
        cachedStructures = List.of();
        SeedMapFilter.invalidate();
        ICONS.clear();
    }

    private static List<Rect> biomeRects(SeedMapEngine.BiomeView view, SeedMapFilter filter, int alpha,
            int stride)
    {
        long stamp = filter == null ? 0L : filter.stamp();

        if (cachedView == view && cachedStamp == stamp && cachedAlpha == alpha && cachedStride == stride)
        {
            return cachedRects;
        }

        List<Rect> built = buildBiomeRects(view, filter, alpha, stride);

        cachedView = view;
        cachedStamp = stamp;
        cachedAlpha = alpha;
        cachedStride = stride;
        cachedRects = built;

        return built;
    }

    



    private static int biomeStride(SeedMapEngine.BiomeView view, double scale)
    {
        double cellPixels = view.step() * scale;

        int stride = 1;

        if (cellPixels > 0 && cellPixels < MIN_DISPLAY_PIXELS)
        {
            stride = Math.max(1, (int) Math.ceil(MIN_DISPLAY_PIXELS / cellPixels));
        }

        while (stride < 1024)
        {
            long cols = (view.cols() + (long) stride - 1) / stride;
            long rows = (view.rows() + (long) stride - 1) / stride;

            if (cols * rows <= DISPLAY_CELL_BUDGET)
            {
                break;
            }

            stride *= 2;
        }

        return stride;
    }

    private static List<Rect> buildBiomeRects(SeedMapEngine.BiomeView view, SeedMapFilter filter,
            int alpha, int stride)
    {
        int alphaBits = (alpha & 0xFF) << 24;
        int cols = Math.max(1, (view.cols() + stride - 1) / stride);
        int rows = Math.max(1, (view.rows() + stride - 1) / stride);
        int lastCol = cols - 1;
        int lastRow = rows - 1;

        Map<Long, Rect> active = new HashMap<>();
        Map<Long, Rect> next = new HashMap<>();
        List<Rect> rects = new ArrayList<>();

        int[] runStart = new int[cols + 1];
        int[] runColor = new int[cols + 1];

        for (int row = 0; row <= lastRow; row++)
        {
            
            int sampleRow = Math.min(row * stride, view.rows() - 1);

            int runs = runsOf(view, filter, sampleRow, 0, lastCol, alphaBits, stride, runStart, runColor);

            next.clear();

            for (int i = 0; i < runs; i++)
            {
                int start = runStart[i];
                int end = i + 1 < runs ? runStart[i + 1] : lastCol + 1;
                int color = runColor[i];

                if (color == 0 || end <= start)
                {
                    continue;
                }

                long key = ((long) start << 32) | (end & 0xFFFFFFFFL);
                Rect rect = active.remove(key);

                if (rect != null && rect.color == color)
                {
                    rect.rows++;
                }
                else
                {
                    if (rect != null)
                    {
                        rects.add(rect);
                    }

                    rect = new Rect(start, end, color, row);
                }

                next.put(key, rect);
            }

            rects.addAll(active.values());

            Map<Long, Rect> swap = active;
            active = next;
            next = swap;
        }

        rects.addAll(active.values());

        return rects;
    }

    private static int runsOf(SeedMapEngine.BiomeView view, SeedMapFilter filter, int row,
            int firstCol, int lastCol, int alphaBits, int stride, int[] runStart, int[] runColor)
    {
        int runs = 0;
        int color = 0;
        int start = firstCol;
        int sampleCol = view.cols() - 1;

        for (int col = firstCol; col <= lastCol + 1; col++)
        {
            int cellColor = 0;

            if (col <= lastCol)
            {
                int biome = view.at(Math.min(col * stride, sampleCol), row);

                if (biome >= 0 && (filter == null || filter.showsBiome(biome)))
                {
                    cellColor = (SeedMapPalette.colorOf(biome) & 0xFFFFFF) | alphaBits;
                }
            }

            if (cellColor != color)
            {
                if (runs < runStart.length)
                {
                    runStart[runs] = start;
                    runColor[runs] = color;
                    runs++;
                }

                start = col;
                color = cellColor;
            }
        }

        return runs;
    }

    private static final class Rect
    {
        final int start;
        final int end;
        final int color;
        final int topRow;
        int rows;

        Rect(int start, int end, int color, int topRow)
        {
            this.start = start;
            this.end = end;
            this.color = color;
            this.topRow = topRow;
            this.rows = 1;
        }
    }

    private static void fillCells(GuiGraphics graphics, double cameraX, double cameraZ, double scale,
            int width, int height, int x0, int z0, int x1, int z1, int color)
    {
        int left = (int) Math.round(width / 2.0D + (x0 - cameraX) * scale);
        int top = (int) Math.round(height / 2.0D + (z0 - cameraZ) * scale);
        int right = (int) Math.round(width / 2.0D + (x1 - cameraX) * scale);
        int bottom = (int) Math.round(height / 2.0D + (z1 - cameraZ) * scale);

        if (right <= left || bottom <= top)
        {
            return;
        }

        graphics.fill(left, top, right, bottom, color);
    }


    
    
    
    
    
    private static final int STRUCTURE_AREA_QUANTUM = 256;

    private record StructureDrawKey(SeedMapEngine.Snapshot snapshot, int qx0, int qz0, int qx1, int qz1,
            int filterStamp, int maxIcons, int width, int height, double scale,
            int extrasStamp, int structureStamp)
    {
    }

    private static StructureDrawKey cachedStructureKey;
    private static List<SeedMapStructures.Found> cachedStructures = List.of();

    private static void drawStructures(GuiGraphics graphics, Minecraft client, SeedMapEngine engine,
            SeedMapFilter filter, double cameraX, double cameraZ, double scale, double mapScale,
            int width, int height, int minX, int minZ, int maxX, int maxZ,
            int mouseX, int mouseY)
    {
        int maxIcons = SeedMapFeature.structureMaxIcons();
        List<SeedMapStructures.Found> found = structuresToDraw(engine, filter,
                width, height, scale, minX, minZ, maxX, maxZ, maxIcons);

        if (found.isEmpty())
        {
            return;
        }

        double iconSize = SeedMapFeature.structureIconSize(mapScale);

        if (iconSize <= 0)
        {
            iconSize = 1.0D;
        }

        Font font = client.font;
        SeedMapStructures.Found hovered = null;
        int hoverDistance = Integer.MAX_VALUE;

        boolean plain = Math.abs(iconSize - 1.0D) < 1.0E-4D;
        int offset = (int) Math.round(8.0D * iconSize);
        Matrix3x2fStack pose = graphics.pose();

        for (SeedMapStructures.Found item : found)
        {
            int guiX = (int) Math.round(width / 2.0D + (item.x() - cameraX) * scale);
            int guiY = (int) Math.round(height / 2.0D + (item.z() - cameraZ) * scale);

            if (guiX < -32 || guiX > width + 32 || guiY < -32 || guiY > height + 32)
            {
                continue;
            }

            ItemStack stack = iconOf(item.type());

            if (plain)
            {
                graphics.renderItem(stack, guiX - offset, guiY - offset);
            }
            else
            {
                pose.pushMatrix();
                pose.translate(guiX - offset, guiY - offset);
                pose.scale((float) iconSize, (float) iconSize);
                graphics.renderItem(stack, 0, 0);
                pose.popMatrix();
            }

            int distance = Math.abs(mouseX - guiX) + Math.abs(mouseY - guiY);

            if (distance <= HOVER_RADIUS * 2 && distance < hoverDistance)
            {
                hoverDistance = distance;
                hovered = item;
            }
        }

        if (hovered != null)
        {
            drawTooltip(graphics, font, hovered, mouseX, mouseY, width, height);
        }
    }

    



    private static List<SeedMapStructures.Found> structuresToDraw(SeedMapEngine engine, SeedMapFilter filter,
            int width, int height, double scale, int minX, int minZ, int maxX, int maxZ, int maxIcons)
    {
        
        
        StructureDrawKey key = new StructureDrawKey(engine.snapshot(),
                Math.floorDiv(minX, STRUCTURE_AREA_QUANTUM), Math.floorDiv(minZ, STRUCTURE_AREA_QUANTUM),
                Math.floorDiv(maxX, STRUCTURE_AREA_QUANTUM), Math.floorDiv(maxZ, STRUCTURE_AREA_QUANTUM),
                filter == null ? 0 : filter.stamp(), maxIcons, width, height, scale,
                engine.extrasStamp(), engine.structureStamp());

        if (key.equals(cachedStructureKey))
        {
            return cachedStructures;
        }

        List<SeedMapStructures.Found> merged = new ArrayList<>(
                engine.structures(minX, minZ, maxX, maxZ, filter, maxIcons));

        if (filter != null && filter.showsStructure(SeedMapStructure.STRONGHOLD))
        {
            merged.addAll(engine.strongholds());
        }

        if (filter != null && filter.showsStructure(SeedMapStructure.WORLD_SPAWN))
        {
            merged.addAll(engine.spawn());
        }

        List<SeedMapStructures.Found> drawn = thinToLimit(merged, width, height, scale, maxIcons);

        cachedStructureKey = key;
        cachedStructures = drawn;

        return drawn;
    }

    




    private static List<SeedMapStructures.Found> thinToLimit(List<SeedMapStructures.Found> found,
            int width, int height, double scale, int maxIcons)
    {
        int totalBudget = Math.max(1, maxIcons);
        int rareBudget = Math.max(32, totalBudget / 2);
        int rare = 0;

        for (SeedMapStructures.Found item : found)
        {
            if (item.type().rare())
            {
                rare++;
            }
        }

        
        
        int rareKeep = Math.min(rare, rareBudget);
        int normalBudget = Math.max(1, totalBudget - rareKeep);
        int normal = found.size() - rare;
        boolean thinRare = rare > rareBudget;
        boolean thinNormal = normal > normalBudget;

        if (thinRare == false && thinNormal == false)
        {
            return found;
        }

        int rareCell = bucketCell(width, height, rareBudget);
        int normalCell = bucketCell(width, height, normalBudget);
        Set<Long> rareUsed = thinRare ? new HashSet<>() : null;
        Set<Long> normalUsed = thinNormal ? new HashSet<>() : null;
        List<SeedMapStructures.Found> kept = new ArrayList<>(
                Math.min(found.size(), rareBudget + normalBudget) + 4);

        for (SeedMapStructures.Found item : found)
        {
            if (item.type().rare())
            {
                if (thinRare == false || rareUsed.add(bucketKey(item, scale, rareCell)))
                {
                    kept.add(item);
                }

                continue;
            }

            if (thinNormal == false || normalUsed.add(bucketKey(item, scale, normalCell)))
            {
                kept.add(item);
            }
        }

        return kept;
    }

    private static int bucketCell(int width, int height, int budget)
    {
        return Math.max(8, (int) Math.ceil(Math.sqrt((double) width * height / Math.max(1, budget))));
    }

    
    private static long bucketKey(SeedMapStructures.Found item, double scale, int cell)
    {
        double worldCell = Math.max(1.0D, cell / scale);
        long bucketX = (long) Math.floor(item.x() / worldCell);
        long bucketZ = (long) Math.floor(item.z() / worldCell);

        return (bucketX << 32) | (bucketZ & 0xFFFFFFFFL);
    }

    private static void drawTooltip(GuiGraphics graphics, Font font, SeedMapStructures.Found found,
            int mouseX, int mouseY, int width, int height)
    {
        String title = found.type().displayName();
        String coords = found.x() + ", " + found.z();

        int titleWidth = font.width(title);
        int coordsWidth = font.width(coords);
        int boxWidth = Math.max(titleWidth, coordsWidth) + 10;
        int boxHeight = 26;

        int left = mouseX + 10;
        int top = mouseY - 6;

        if (left + boxWidth > width)
        {
            left = width - boxWidth - 4;
        }

        if (top + boxHeight > height)
        {
            top = height - boxHeight - 4;
        }

        graphics.fill(left - 2, top - 2, left + boxWidth + 2, top + boxHeight + 2, 0xF0101010);
        graphics.drawString(font, title, left + 4, top + 3, 0xFFFFFFA0, false);
        graphics.drawString(font, coords, left + 4, top + 14, 0xFFA0A0A0, false);
    }
}
