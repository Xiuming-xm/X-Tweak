package ink.xiuming.xtweak.feature.litematica;

import java.nio.file.Path;
import java.util.Collection;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 选区覆盖投影：把世界里框选的区域写回已加载的 litematic。
 * <p>为安全起见不覆盖原文件，而是另存为 {@code <原名>-edited-<时间戳>.litematic}。</p>
 */
public final class SelectionOverwrite
{
    private SelectionOverwrite()
    {
    }

    public static void run()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        AreaSelection selection = DataManager.getSelectionManager().getCurrentSelection();

        if (selection == null)
        {
            XtweakLog.info("SelectionOverwrite", "选区", "没有选区，先在 Litematica 里框选一块区域");
            return;
        }

        Collection<Box> targets = selection.getAllSubRegionBoxes();

        if (targets == null || targets.isEmpty())
        {
            XtweakLog.info("SelectionOverwrite", "选区", "选区里没有盒子");
            return;
        }
        int total = 0;

        for (SchematicPlacement placement : DataManager.getSchematicPlacementManager().getAllSchematicsPlacements())
        {
            total += overwrite(placement, targets, minecraft.level);
        }

        XtweakLog.info("SelectionOverwrite", "选区", "覆盖完成，写入 {} 个方块", total);
    }

    private static int overwrite(SchematicPlacement placement, Collection<Box> boxes, Level level)
    {
        LitematicaSchematic schematic = placement.getSchematic();

        if (schematic == null || schematic.getAreas() == null)
        {
            return 0;
        }

        BlockPos origin = placement.getOrigin();
        int changed = 0;

        for (String region : schematic.getAreas().keySet())
        {
            LitematicaBlockStateContainer container = schematic.getSubRegionContainer(region);

            if (container == null)
            {
                continue;
            }

            BlockPos regionPos = schematic.getSubRegionPosition(region);
            int sizeX = container.getSize().getX();
            int sizeY = container.getSize().getY();
            int sizeZ = container.getSize().getZ();

            for (Box box : boxes)
            {
                if (box.getPos1() == null || box.getPos2() == null)
                {
                    continue;
                }

                BlockPos min = new BlockPos(
                        Math.min(box.getPos1().getX(), box.getPos2().getX()),
                        Math.min(box.getPos1().getY(), box.getPos2().getY()),
                        Math.min(box.getPos1().getZ(), box.getPos2().getZ()));
                BlockPos max = new BlockPos(
                        Math.max(box.getPos1().getX(), box.getPos2().getX()),
                        Math.max(box.getPos1().getY(), box.getPos2().getY()),
                        Math.max(box.getPos1().getZ(), box.getPos2().getZ()));

                for (int x = Math.max(min.getX(), origin.getX() + regionPos.getX());
                        x <= Math.min(max.getX(), origin.getX() + regionPos.getX() + sizeX - 1); x++)
                {
                    for (int y = Math.max(min.getY(), origin.getY() + regionPos.getY());
                            y <= Math.min(max.getY(), origin.getY() + regionPos.getY() + sizeY - 1); y++)
                    {
                        for (int z = Math.max(min.getZ(), origin.getZ() + regionPos.getZ());
                                z <= Math.min(max.getZ(), origin.getZ() + regionPos.getZ() + sizeZ - 1); z++)
                        {
                            int lx = x - origin.getX() - regionPos.getX();
                            int ly = y - origin.getY() - regionPos.getY();
                            int lz = z - origin.getZ() - regionPos.getZ();
                            BlockState worldState = level.getBlockState(new BlockPos(x, y, z));

                            container.set(lx, ly, lz, worldState);
                            ++changed;
                        }
                    }
                }
            }
        }

        if (changed > 0)
        {
            Path file = placement.getSchematicFile();

            if (file != null)
            {
                String name = file.getFileName().toString();
                int dot = name.toLowerCase().endsWith(".litematic") ? name.length() - 10 : name.length();
                String output = name.substring(0, dot) + "-edited-" + System.currentTimeMillis() % 100000 + ".litematic";
                Path target = file.resolveSibling(output);
                boolean saved = schematic.writeToFile(target, "x-tweak", true);

                XtweakLog.info("SelectionOverwrite", "选区", "{}：写入 {} 个方块，另存为 {}（{}）",
                        placement.getName(), changed, target, saved ? "成功" : "失败");
            }
        }

        return changed;
    }
}
