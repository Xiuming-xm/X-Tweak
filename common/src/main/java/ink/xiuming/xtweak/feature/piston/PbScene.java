package ink.xiuming.xtweak.feature.piston;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 一次「破坏活塞」的瞬时场景：等破坏包发出后，要靠它把替换活塞放到正确的位置与朝向。
 *
 * <p>为什么单独成类：破坏包的 HEAD 与 RETURN 是两次分开的 mixin 回调，场景必须在两次回调之间
 * 排队传递；以后并行时同一 tick 可能出现多个场景，所以它不能是某个状态机的私有字段。</p>
 *
 * <p>{@code bedrockDir} 是「从活塞指向目标」的方向，用来推算替换活塞的 FACING。</p>
 */
public record PbScene(BlockPos pistonPos, Direction bedrockDir, BlockPos leverPos)
{
}
