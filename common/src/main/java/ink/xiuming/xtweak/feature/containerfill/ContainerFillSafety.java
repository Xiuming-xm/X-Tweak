package ink.xiuming.xtweak.feature.containerfill;

import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 漏斗安全检测：填充未锁的漏斗时，物品会被它推到下游容器，导致快照「漏」掉。
 *
 * <p>规则（用户需求 + 原版机制）：</p>
 * <ol>
 *   <li>漏斗已充能（{@code ENABLED=false}，锁住）→ 安全；</li>
 *   <li>快照全空 → 没有东西可漏，安全；</li>
 *   <li>漏斗未锁：看它朝向的下游。下游不是容器 → 推不出去，安全；</li>
 *   <li>下游是另一个漏斗：若它未锁（会继续往下推），无法保证；只有「已锁 + 已满」才安全；</li>
 *   <li>下游是普通容器：判断它还能不能接收快照里的物品；能接收 = 会漏 = 不安全。</li>
 * </ol>
 *
 * <p>当前版本对「下游漏斗已锁但未做满判定」按不安全处理（保守）；后续可静默打开下游容器读内容。</p>
 */
public final class ContainerFillSafety
{
    private static final String LOG_TAG = "容器填充";

    private ContainerFillSafety()
    {
    }

    /** 预检结果：error 非空 = 直接拒绝；probePos 非空 = 需要静默打开它读内容判断；
     *  highlightPos = 需要额外橙色高亮的下游方块（链路提示）。 */
    public record Check(String error, BlockPos probePos, BlockPos highlightPos)
    {
    }

    /**
     * 预检（不读下游内容）：判断是否需要打开下游容器做「满/不满」判定。
     */
    public static Check inspect(ClientLevel level, BlockPos pos, BlockState state, ContainerFillSnapshot snapshot)
    {
        if (level == null || pos == null || state == null || snapshot == null)
        {
            return new Check(null, null, null);
        }

        if (!(state.getBlock() instanceof HopperBlock))
        {
            return new Check(null, null, null);
        }

        if (snapshot.isEmpty())
        {
            return new Check(null, null, null);
        }

        if (state.getValue(HopperBlock.ENABLED) == false)
        {
            return new Check(null, null, null); // 已充能 = 锁住
        }

        BlockPos outPos = pos.relative(state.getValue(HopperBlock.FACING));
        BlockState outState = level.getBlockState(outPos);

        if (!(level.getBlockEntity(outPos) instanceof Container))
        {
            return new Check(null, null, null); // 下游不是容器，推不出去
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null
                || minecraft.player.isWithinBlockInteractionRange(outPos, 0.0D) == false)
        {
            return new Check("下游容器不可达，无法确认是否已满；请靠近后重试", null, outPos);
        }

        // 下游是漏斗时不再“未锁就直接拒绝”：未锁但已经被其它物品占满（没有能接收快照物品的空间）
        // 同样不会漏。统一打开读内容判断。
        return new Check(null, outPos, null);
    }

    /**
     * 探测结果判定：下游容器只要还能接收快照里的任意一种物品，就会漏 → 拒绝。
     *
     * @param downstreamSlots 下游容器当前槽位（副本）
     */
    public static String evaluateProbe(java.util.List<ItemStack> downstreamSlots, ContainerFillSnapshot snapshot)
    {
        if (downstreamSlots == null || snapshot == null || snapshot.isEmpty())
        {
            return null;
        }

        for (ItemStack want : snapshot.slots())
        {
            if (want == null || want.isEmpty())
            {
                continue;
            }

            int max = want.getMaxStackSize();

            for (ItemStack current : downstreamSlots)
            {
                if (current == null || current.isEmpty())
                {
                    // 空槽通常能接住（禁用槽/特殊容器的插入限制这里按保守处理）。
                    return "下游容器未满，填充会漏下去；请先把它填满或锁住漏斗";
                }

                if (ItemStack.isSameItemSameComponents(current, want) && current.getCount() < max)
                {
                    return "下游容器还能接收 " + want.getHoverName().getString()
                            + "（未满），填充会漏下去；请先把它填满或锁住漏斗";
                }
            }
        }

        return null;
    }
}
