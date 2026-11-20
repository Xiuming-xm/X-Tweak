package ink.xiuming.xtweak.feature.piston;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.selection.SelectionManager;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class PbLitematicaRegionReader implements PbRegionSource
{
    private static final long MAX_SCAN_CELLS = 8_000_000L;

    private String reason;

    @Override
    public PbRegions.Region read()
    {
        this.reason = null;

        SelectionManager selectionManager = DataManager.getSelectionManager();

        if (selectionManager == null)
        {
            this.reason = "投影选区读取失败：Litematica 的选区管理器不可用";

            return null;
        }

        AreaSelection selection = selectionManager.getCurrentSelection();

        if (selection == null)
        {
            this.reason = "投影选区为空：先用木棍圈一个区域（木棍 = Litematica 的选区工具）";

            return null;
        }

        List<Box> boxes = selection.getAllSubRegionBoxes();

        if (boxes == null || boxes.isEmpty())
        {
            this.reason = "投影选区为空：先用木棍圈一个区域（木棍 = Litematica 的选区工具）";

            return null;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null)
        {
            this.reason = "投影选区：还不在世界里，读不到选区位置的方块状态";

            return null;
        }

        List<String> unsetBoxes = new ArrayList<>();
        List<BoxRange> ranges = new ArrayList<>();
        long totalCells = 0L;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (Box box : boxes)
        {
            BlockPos pos1 = box == null ? null : box.getPos1();
            BlockPos pos2 = box == null ? null : box.getPos2();

            if (pos1 == null || pos2 == null)
            {
                unsetBoxes.add(box == null || box.getName() == null ? "未命名盒子" : box.getName());
                continue;
            }

            int loX = Math.min(pos1.getX(), pos2.getX());
            int loY = Math.min(pos1.getY(), pos2.getY());
            int loZ = Math.min(pos1.getZ(), pos2.getZ());
            int hiX = Math.max(pos1.getX(), pos2.getX());
            int hiY = Math.max(pos1.getY(), pos2.getY());
            int hiZ = Math.max(pos1.getZ(), pos2.getZ());

            ranges.add(new BoxRange(loX, loY, loZ, hiX, hiY, hiZ));

            minX = Math.min(minX, loX);
            minY = Math.min(minY, loY);
            minZ = Math.min(minZ, loZ);
            maxX = Math.max(maxX, hiX);
            maxY = Math.max(maxY, hiY);
            maxZ = Math.max(maxZ, hiZ);

            totalCells += cellsOf(loX, loY, loZ, hiX, hiY, hiZ);

            if (totalCells > MAX_SCAN_CELLS)
            {
                this.reason = "投影选区太大：" + totalCells + " 格超过扫描上限 " + MAX_SCAN_CELLS
                        + " 格（逐格读取方块状态会卡住客户端）—— 请缩小选区";

                return null;
            }
        }

        if (unsetBoxes.isEmpty() == false)
        {
            this.reason = "投影选区里有盒子还没设好两个角（位置 1 / 位置 2）："
                    + String.join("、", unsetBoxes) + " —— 用木棍把两个角都点一下";

            return null;
        }

        if (ranges.isEmpty())
        {
            this.reason = "投影选区为空：先用木棍圈一个区域（木棍 = Litematica 的选区工具）";

            return null;
        }

        PbRegions.Region region = PbRegions.createRegion(
                "投影选区（木棍）" + ranges.size() + " 个盒子 (" + minX + "," + minY + "," + minZ
                        + ")..(" + maxX + "," + maxY + "," + maxZ + ")",
                pos ->
                {
                    if (insideAny(ranges, pos) == false)
                    {
                        return false;
                    }

                    BlockState state = minecraft.level.getBlockState(pos);

                    return PbBlockFinder.isWhitelisted(state);
                },
                new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));

        XtweakLog.once("pistonForceBreak.litematica.areaSelection", "活塞强制破坏", "投影选区",
                "已读到投影选区（木棍）的 {} 个盒子，包围盒 ({},{},{})..({},{},{})，共 {} 格候选范围",
                ranges.size(), minX, minY, minZ, maxX, maxY, maxZ, totalCells);

        return region;
    }

    @Override
    public String reason()
    {
        return this.reason;
    }


    private static boolean insideAny(List<BoxRange> ranges, BlockPos pos)
    {
        for (BoxRange range : ranges)
        {
            if (range.contains(pos))
            {
                return true;
            }
        }

        return false;
    }

    private static long cellsOf(int loX, int loY, int loZ, int hiX, int hiY, int hiZ)
    {
        long dx = (long) hiX - loX + 1L;
        long dy = (long) hiY - loY + 1L;
        long dz = (long) hiZ - loZ + 1L;

        return dx * dy * dz;
    }

    private record BoxRange(int loX, int loY, int loZ, int hiX, int hiY, int hiZ)
    {
        boolean contains(BlockPos pos)
        {
            return pos.getX() >= this.loX && pos.getX() <= this.hiX
                    && pos.getY() >= this.loY && pos.getY() <= this.hiY
                    && pos.getZ() >= this.loZ && pos.getZ() <= this.hiZ;
        }
    }
}
