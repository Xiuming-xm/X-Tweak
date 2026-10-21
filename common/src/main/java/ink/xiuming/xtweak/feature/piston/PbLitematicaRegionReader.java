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

/**
 * <b>Litematica 当前选区（木棍圈出来的区域）读取器</b>（软依赖，只有装了 Litematica 才会被加载）。
 *
 * <h2>读的是什么</h2>
 *
 * <p>读的是 Litematica 的<b>区域选区（Area Selection）</b> —— 用「选区工具（木棍）」点出来的那个
 * 盒子，<b>不是</b>投影放置（schematic placement）。投影放置是「已经放下的投影」，
 * 而木棍圈的是「准备拿来做投影 / 复制的区域」，两者是不同的东西。</p>
 *
 * <p>选区里的方块位置全部算候选，但只用<b>世界里当前是白名单方块</b>的格子
 * （{@code PbBlockFinder.isWhitelisted(level.getBlockState(pos))}）。多个盒子取<b>并集</b>。</p>
 *
 * <h2>javap 确认过的调用链（Litematica 0.26.16）</h2>
 *
 * <pre>
 * DataManager.getSelectionManager(): SelectionManager
 * SelectionManager.getCurrentSelection(): AreaSelection
 *     // 内部：打开投影工程时返回工程选区；否则按当前 SelectionMode 返回
 *     //       NORMAL → 木棍编辑的普通选区；SIMPLE → DataManager.getSimpleArea()
 * AreaSelection.getAllSubRegionBoxes(): List&lt;Box&gt;
 * Box.getPos1() / getPos2(): BlockPos（只点了一个角时可能为 null）
 * Box.getName(): String（子区域名，提示里点名用）
 * </pre>
 *
 * <h2>为什么不做缓存</h2>
 *
 * <p>选区的角随时可能被玩家用木棍改，而批量队列会「每次开始 / 批量中每个目标」都来求一次区域。
 * 读取本身只是拿一个已经存在于内存里的 {@link AreaSelection} 再遍历几个 {@link Box}，开销极小，
 * 所以这里<b>完全不缓存</b>：每次调用都读当前选区，永远不会读到过期区域，也不需要 TTL 兜底。</p>
 *
 * <h2>失败要看得懂</h2>
 *
 * <ul>
 *   <li>没有选区 → {@code 投影选区为空：先用木棍圈一个区域}；</li>
 *   <li>有盒子但某个角没设 → 点名盒子并要求「位置 1 / 位置 2 都点一下」；</li>
 *   <li>选区太大 → 提示体积超过上限、请缩小选区（逐格扫描会把客户端卡住）；</li>
 *   <li>这些都不是硬错误：返回 {@code null} 并写 {@link #reason()}，由 {@link PbRegions} 统一 WARN + 动作栏。</li>
 * </ul>
 */
public final class PbLitematicaRegionReader implements PbRegionSource
{
    /**
     * 一次最多扫描的选区格数（各盒子体积之和；多个盒子重叠时按上限估）。
     *
     * <p>批量队列会在选区包围盒里逐格问谓词，选区太大不只是「慢」，还会让「点开始」看起来卡死；
     * 超过就明确拒绝并提示缩小。</p>
     */
    private static final long MAX_SCAN_CELLS = 8_000_000L;

    /** 给玩家看的失败原因；成功时为 null。 */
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

        // getCurrentSelection() 已经处理了两种模式：NORMAL → 木棍编辑的普通选区；
        // SIMPLE → DataManager.getSimpleArea()。打开投影工程时返回工程选区。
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
                // 木棍只点了一个角就退出选区编辑，会留下这种「半个盒子」。
                // 不拿它当 (0,0,0) 之类的默认值猜，直接点名让玩家补齐。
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

        // 谓词：在任一盒子内（含边界）且世界里这一格是白名单方块。
        // 这个白名单判断与批量队列建队时用的是同一个方法；这里先做一遍，
        // 让「选区里没有白名单方块」在真正扫描之前就从区域层可见，
        // 下游还会再判一次（同一个判据，结果一致）。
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

    // ------------------------------------------------------------------
    // 小工具
    // ------------------------------------------------------------------

    /** 位置是否落在任一盒子内（含边界）。 */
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

    /** 盒子体积（含端点）；用 long 相乘防溢出。 */
    private static long cellsOf(int loX, int loY, int loZ, int hiX, int hiY, int hiZ)
    {
        long dx = (long) hiX - loX + 1L;
        long dy = (long) hiY - loY + 1L;
        long dz = (long) hiZ - loZ + 1L;

        return dx * dy * dz;
    }

    /** 一个归一化后的盒子（含端点）。 */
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
