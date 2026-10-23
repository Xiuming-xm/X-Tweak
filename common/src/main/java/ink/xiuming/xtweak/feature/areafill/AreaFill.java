package ink.xiuming.xtweak.feature.areafill;

import java.util.List;

import fi.dy.masa.malilib.event.TickHandler;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 「范围填充」（配置 id {@code areaFill}）。
 *
 * <p>两点框选 + 普通/马赛克 + 只填空气/破坏原有方块；材料从背包取，
 * 用完即停；够不到的格子暂停并橙色高亮，玩家走近后继续。</p>
 */
public final class AreaFill
{
    public static final String FEATURE_ID = "areaFill";
    private static final String LOG_TAG = "范围填充";

    private static final AreaFillSelection selection = new AreaFillSelection();
    private static AreaFillBlockTarget normalTarget;
    private static AreaFillBlockTarget mosaicA;
    private static AreaFillBlockTarget mosaicB;
    private static AreaFillTask task;

    private static ClientPacketListener lastConnection;
    private static ResourceKey<Level> lastDimension;
    private static int tickCounter;
    private static int lastProgressPercent = -1;

    private AreaFill()
    {
    }

    // ==================================================================
    // 初始化
    // ==================================================================

    public static void installHotkeyCallbacks()
    {
        AreaFillConfig.SELECT_POINT_HOTKEY.getKeybind().setCallback((action, key) -> selectPoint());
        AreaFillConfig.SELECT_BLOCK_HOTKEY.getKeybind().setCallback((action, key) -> selectBlock());
        AreaFillConfig.CLEAR_BLOCK_HOTKEY.getKeybind().setCallback((action, key) -> clearBlocks());
        AreaFillConfig.TOGGLE_FILL_HOTKEY.getKeybind().setCallback((action, key) -> toggleFill());
    }

    public static void registerTickHandler()
    {
        try
        {
            TickHandler.getInstance().registerClientTickHandler(AreaFill::onClientTick);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "注册 tick", "注册范围填充 tick 回调失败：{}", throwable.toString());
        }
    }

    // ==================================================================
    // 热键
    // ==================================================================

    private static boolean selectPoint()
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (task != null)
        {
            stopTask("选区变更，已停止填充");
        }

        BlockPos pos = pointUnderCrosshair();

        if (pos == null)
        {
            actionBar("准星 6 格内没有可用位置");
            return true;
        }

        ResourceKey<Level> dim = Minecraft.getInstance().level == null
                ? null : Minecraft.getInstance().level.dimension();
        selection.setNextPoint(pos, dim);

        if (selection.hasTwoPoints() == false)
        {
            actionBar("已设第 1 点 " + shortPos(pos) + "；再按一次设第 2 点");
        }
        else
        {
            actionBar("选区已设：体积 " + selection.volume() + " 格（" + shortPos(selection.min())
                    + " → " + shortPos(selection.max()) + "）");
        }

        return true;
    }

    private static boolean selectBlock()
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (task != null)
        {
            stopTask("方块选择变更，已停止填充");
        }

        AreaFillBlockTarget target = blockUnderCrosshair();

        if (target == null)
        {
            return true;
        }

        if (target.isAir() == false && AreaFillBlockRules.isAllowed(target.desiredState()) == false)
        {
            actionBar("该方块需要附着/特殊放置（门/床/梯子/告示牌等），范围填充不支持");
            return true;
        }

        if (mode() == ConfigEnums.AreaFillMode.NORMAL)
        {
            if (target.isAir())
            {
                actionBar("普通模式不能选择空气");
                return true;
            }

            normalTarget = target;
            actionBar(statusText());
            return true;
        }

        if (mosaicA == null || mosaicB != null)
        {
            if (mode() == ConfigEnums.AreaFillMode.REPLACE && target.isAir())
            {
                actionBar("替换模式不能选择空气作为替换用方块");
                return true;
            }

            mosaicA = target;
            mosaicB = null;
            actionBar(mode() == ConfigEnums.AreaFillMode.REPLACE
                    ? "替换用方块已选：" + target.label() + "；再瞄准「要被替换的方块」按选择键"
                    : "马赛克第一种已选：" + target.label() + "；再瞄准另一种方块按选择键");
            return true;
        }

        if (sameTarget(mosaicA, target))
        {
            actionBar((mode() == ConfigEnums.AreaFillMode.REPLACE
                    ? "要被替换的方块不能与替换用方块相同（当前："
                    : "第二种方块不能与第一种相同（当前：") + mosaicA.label() + "）");
            return true;
        }

        mosaicB = target;
        actionBar(statusText());
        return true;
    }

    private static boolean clearBlocks()
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (task != null)
        {
            stopTask("清空方块选择，已停止填充");
        }

        normalTarget = null;
        mosaicA = null;
        mosaicB = null;
        actionBar("已清空方块选择");
        return true;
    }

    private static boolean toggleFill()
    {
        if (isFeatureOn() == false)
        {
            return false;
        }

        if (task != null)
        {
            stopTask("手动停止");
            return true;
        }

        if (selection.hasTwoPoints() == false)
        {
            actionBar("请先按取点键设置两个角点");
            return true;
        }

        if (selection.dimension() != null && Minecraft.getInstance().level != null
                && selection.dimension().equals(Minecraft.getInstance().level.dimension()) == false)
        {
            clearAll("维度已变化，选区已清空");
            return true;
        }

        long volume = selection.volume();

        if (volume <= 0)
        {
            actionBar("选区为空");
            return true;
        }

        int limit = AreaFillConfig.VOLUME_LIMIT.getIntegerValue();

        if (limit > 0 && volume > limit)
        {
            actionBar("选区体积 " + volume + " 超过上限 " + limit + "（可在配置里调大）");
            return true;
        }

        ConfigEnums.AreaFillMode mode = mode();

        if (mode == ConfigEnums.AreaFillMode.NORMAL)
        {
            if (normalTarget == null || normalTarget.isAir())
            {
                actionBar("普通模式请先选择一个方块");
                return true;
            }
        }
        else if (mosaicA == null || mosaicB == null)
        {
            actionBar(mode == ConfigEnums.AreaFillMode.REPLACE
                    ? "替换模式需要两种方块：替换用的 + 要被替换的"
                    : "马赛克模式需要选择两种不同的方块");
            return true;
        }

        if (mode == ConfigEnums.AreaFillMode.REPLACE && (mosaicA.isAir() || mosaicB.isAir()))
        {
            actionBar("替换模式的两种方块都不能是空气（选中的方块已失效，请重新选择）");
            return true;
        }

        task = new AreaFillTask(selection, mode, fillType(), normalTarget, mosaicA, mosaicB);
        lastProgressPercent = -1;
        actionBar("开始填充：" + statusText());
        XtweakLog.info(LOG_TAG, "开始", "体积={} 模式={} 类型={}", volume, mode, fillType());
        return true;
    }

    // ==================================================================
    // tick
    // ==================================================================

    private static void onClientTick(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            if (task != null)
            {
                stopTask("不在世界里");
            }

            return;
        }

        if (isFeatureOn() == false)
        {
            if (task != null)
            {
                stopTask("功能已关闭");
            }

            return;
        }

        ClientPacketListener connection = minecraft.getConnection();
        ResourceKey<Level> dimension = minecraft.level.dimension();

        if (lastConnection != null && connection != null && lastConnection != connection)
        {
            clearAll("重新连接，选区/方块/填充已清空");
            lastConnection = connection;
            lastDimension = dimension;
            return;
        }

        if (lastDimension != null && dimension != null && lastDimension.equals(dimension) == false)
        {
            clearAll("切换维度，选区/方块/填充已清空");
            lastDimension = dimension;
            return;
        }

        lastConnection = connection;
        lastDimension = dimension;

        if (task == null)
        {
            return;
        }

        if (task.mode() != mode() || task.fillType() != fillType())
        {
            stopTask("填充模式/类型变更，已停止填充");
            return;
        }

        task.tick(minecraft);

        if (task == null)
        {
            return;
        }

        if (task.paused())
        {
            if (tickCounter % 20 == 0)
            {
                actionBar(statusText() + " 够不到，靠近后继续");
            }
        }
        else if (++tickCounter % 10 == 0)
        {
            int percent = task.percent();

            if (percent != lastProgressPercent)
            {
                lastProgressPercent = percent;
                actionBar(statusText() + " 进度 " + percent + "%");
            }
        }
    }

    // ==================================================================
    // 任务回调 / 状态
    // ==================================================================

    public static void onTaskFinished(AreaFillTask finishedTask)
    {
        if (finishedTask == null || task != finishedTask)
        {
            return;
        }

        task = null;
        String reason = finishedTask.stopReason();
        actionBar(statusText() + " 已完成 " + finishedTask.percent() + "%"
                + (finishedTask.skipped() > 0 ? "，跳过 " + finishedTask.skipped() + " 格" : "")
                + (reason == null ? "" : "（" + reason + "）"));
        XtweakLog.info(LOG_TAG, "结束", "完成={}% 放置={} 破坏={} 跳过={} 原因={}",
                finishedTask.percent(), finishedTask.placed(), finishedTask.broken(),
                finishedTask.skipped(), reason == null ? "完成" : reason);
    }

    public static void clearAll(String message)
    {
        if (task != null)
        {
            task.finish(message);
        }

        task = null;
        selection.clear();
        normalTarget = null;
        mosaicA = null;
        mosaicB = null;
        lastProgressPercent = -1;

        if (message != null)
        {
            actionBar(message);
        }
    }

    private static void stopTask(String reason)
    {
        if (task != null)
        {
            AreaFillTask current = task;
            task = null;
            current.finish(reason);
            actionBar(reason + "，已停止（" + current.percent() + "%）");
        }
    }

    // ==================================================================
    // 渲染数据
    // ==================================================================

    public static boolean hasSelection()
    {
        return selection.hasTwoPoints();
    }

    public static BlockPos selectionMin()
    {
        return selection.min();
    }

    public static BlockPos selectionMax()
    {
        return selection.max();
    }

    public static List<BlockPos> renderTargets(LocalPlayer player, int max)
    {
        return task == null ? List.of() : task.renderPositions(player, max);
    }

    /** 当前正在处理的格子（给高亮用，见 AreaFillTask#currentWorkPositions）。 */
    public static List<BlockPos> currentWorkPositions()
    {
        return task == null ? List.of() : task.currentWorkPositions();
    }

    public static boolean isHighlightEnabled()
    {
        return isFeatureOn() && AreaFillConfig.HIGHLIGHT.getBooleanValue();
    }

    public static AreaFillTask task()
    {
        return task;
    }

    // ==================================================================
    // 辅助
    // ==================================================================

    private static boolean isFeatureOn()
    {
        return XTweakConfigs.Features.AREA_FILL.getBooleanValue();
    }

    private static ConfigEnums.AreaFillMode mode()
    {
        Object value = AreaFillConfig.MODE.getOptionListValue();

        return value instanceof ConfigEnums.AreaFillMode mode ? mode : ConfigEnums.AreaFillMode.NORMAL;
    }

    private static ConfigEnums.AreaFillFillType fillType()
    {
        Object value = AreaFillConfig.FILL_TYPE.getOptionListValue();

        return value instanceof ConfigEnums.AreaFillFillType type ? type : ConfigEnums.AreaFillFillType.AIR_ONLY;
    }

    private static AreaFillBlockTarget blockUnderCrosshair()
    {
        Minecraft minecraft = Minecraft.getInstance();
        HitResult hit = minecraft == null ? null : minecraft.hitResult;

        if (hit instanceof BlockHitResult blockHit && minecraft.level != null)
        {
            return AreaFillBlockTarget.fromState(minecraft.level.getBlockState(blockHit.getBlockPos()));
        }

        return AreaFillBlockTarget.air();
    }

    private static BlockPos pointUnderCrosshair()
    {
        Minecraft minecraft = Minecraft.getInstance();
        HitResult hit = minecraft == null ? null : minecraft.hitResult;

        if (hit instanceof BlockHitResult blockHit)
        {
            return blockHit.getBlockPos();
        }

        LocalPlayer player = minecraft == null ? null : minecraft.player;

        if (player == null)
        {
            return null;
        }

        Vec3 end = player.getEyePosition().add(player.getViewVector(1.0F).scale(6.0D));
        return BlockPos.containing(end);
    }

    private static boolean sameTarget(AreaFillBlockTarget a, AreaFillBlockTarget b)
    {
        if (a == null || b == null)
        {
            return false;
        }

        if (a.isAir() || b.isAir())
        {
            return a.isAir() && b.isAir();
        }

        return a.block() == b.block()
                && a.desiredState().equals(b.desiredState());
    }

    private static String statusText()
    {
        ConfigEnums.AreaFillMode mode = mode();
        String blocks;

        if (mode == ConfigEnums.AreaFillMode.NORMAL)
        {
            blocks = normalTarget == null ? "未选方块" : normalTarget.label();
            return "普通模式(" + blocks + ")";
        }

        if (mode == ConfigEnums.AreaFillMode.REPLACE)
        {
            return "替换模式(替换用=" + (mosaicA == null ? "?" : mosaicA.label())
                    + "，要被替换=" + (mosaicB == null ? "?" : mosaicB.label()) + ")";
        }

        blocks = (mosaicA == null ? "?" : mosaicA.label()) + ", "
                + (mosaicB == null ? "?" : mosaicB.label());
        return "马赛克模式(" + blocks + ")";
    }

    private static String shortPos(BlockPos pos)
    {
        return pos == null ? "?" : pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private static void actionBar(String message)
    {
        LocalPlayer player = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;

        if (player != null && message != null)
        {
            player.displayClientMessage(Component.literal("[范围填充] " + message), true);
        }
    }
}
