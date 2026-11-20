package ink.xiuming.xtweak.feature;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ExtraClimbable
{
    private static final double PROBE_INFLATE = 0.1D;

    private static final double EPSILON = 1.0E-4D;

    private static final double MAX_CLIMB_SPEED = 0.5D;

    /** 脚底离方块顶小于这个值就直接翻上去（翻越是一次位置修正，不靠物理连跳）。 */
    private static final double MANTLE_GAP = 0.65D;

    /** 翻越时朝方块方向的水平位移：把人的中心挪到方块上方（按主轴对齐，避免斜着跳）。 */
    private static final double[] MANTLE_SHIFTS = { 0.36D, 0.28D, 0.20D };

    private static final int MANTLE_COOLDOWN_TICKS = 6;

    private static final BlockPos.MutableBlockPos MUTABLE_POS = new BlockPos.MutableBlockPos();

    private static List<String> cachedNames = ImmutableList.of();

    private static Set<Block> cachedBlocks = ImmutableSet.of();

    private static int mantleCooldown;

    private ExtraClimbable()
    {
    }

    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (XTweakConfigs.Features.SPECIAL_MOVEMENT.getBooleanValue() == false
                || XTweakConfigs.Features.EXTRA_CLIMBABLE.getBooleanValue() == false
                || player == null || canClimb(player) == false)
        {
            mantleCooldown = 0;
            return;
        }

        if (WallSlide.suppressesExtraClimb(player))
        {
            mantleCooldown = 0;
            return;
        }

        if (mantleCooldown > 0)
        {
            mantleCooldown--;
        }

        boolean allTypes = PersonalConfig.ExtraClimbable.ALL_TYPES.getBooleanValue();

        if (allTypes && PersonalConfig.ExtraClimbable.JUMP_TO_CLIMB.getBooleanValue()
                && isJumpKeyDown(minecraft) == false)
        {
            return;
        }

        HugTarget target = findHugTarget(player, allTypes);

        if (target == null)
        {
            return;
        }

        double speed = Mth.clamp(PersonalConfig.ExtraClimbable.SPEED.getDoubleValue(), 0.0D, MAX_CLIMB_SPEED);
        double gap = target.topY() - player.getY();

        // 翻越上沿：1.5 格高的栅栏 / 墙靠"每 tick 加一点 y"永远差最后半格（顶面一到就没有水平碰撞，
        // 而 move() 先结算 Y 再结算 X/Z，落脚瞬间又被侧面挡回）。这里直接做一次带水平偏移的位置修正，
        // 把人放到方块顶面之上、并把中心朝方块方向挪一点，之后自然落到方块顶上。
        if (mantleCooldown == 0 && gap > -0.15D && gap <= MANTLE_GAP && tryMantle(player, target))
        {
            mantleCooldown = MANTLE_COOLDOWN_TICKS;
            return;
        }

        Vec3 delta = player.getDeltaMovement();

        if (player.horizontalCollision && delta.y < speed)
        {
            player.setDeltaMovement(delta.x, speed, delta.z);
            delta = player.getDeltaMovement();
        }

        // 与「攀爬逻辑修改」联动：开启后额外攀爬方块也享受自动挂住 / Shift 下滑。
        if (LadderAutoHang.isEnabled() && LadderAutoHang.linksExtraClimbable())
        {
            double linkedY = LadderAutoHang.extraClimbableY(player, delta.y);

            if (linkedY != delta.y)
            {
                player.setDeltaMovement(delta.x, linkedY, delta.z);
            }
        }

        // 「禁用漂移动量」：额外攀爬方块同样要在松开方向键时压掉水平残留。
        NoDriftMomentum.applyToExtraClimbable(player);
    }

    private static boolean tryMantle(LocalPlayer player, HugTarget target)
    {
        double[] direction = mantleDirection(player, target);

        if (direction == null)
        {
            return false;
        }

        double destinationY = target.topY() + 0.02D;

        for (double shift : MANTLE_SHIFTS)
        {
            double dx = direction[0] * shift;
            double dz = direction[1] * shift;
            AABB destination = player.getBoundingBox().move(dx, destinationY - player.getY(), dz);

            if (player.level().noCollision(player, destination) == false)
            {
                continue;
            }

            player.setPos(player.getX() + dx, destinationY, player.getZ() + dz);
            player.setDeltaMovement(direction[0] * 0.12D, 0.08D, direction[1] * 0.12D);
            return true;
        }

        return false;
    }

    /** 翻越方向：优先用玩家的移动输入方向（世界坐标）并吸附到最近的横轴，避免斜着乱跳。 */
    private static double[] mantleDirection(LocalPlayer player, HugTarget target)
    {
        double dirX = target.pushX();
        double dirZ = target.pushZ();
        Vec2 input = player.input != null ? player.input.getMoveVector() : null;

        if (input != null && (Math.abs(input.x) > 0.01D || Math.abs(input.y) > 0.01D))
        {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            dirX = input.x * cos - input.y * sin;
            dirZ = input.y * cos + input.x * sin;
        }

        if (Math.abs(dirX) >= Math.abs(dirZ))
        {
            dirX = dirX >= 0.0D ? 1.0D : -1.0D;
            dirZ = 0.0D;
        }
        else
        {
            dirZ = dirZ >= 0.0D ? 1.0D : -1.0D;
            dirX = 0.0D;
        }

        if (dirX == 0.0D && dirZ == 0.0D)
        {
            return null;
        }

        return new double[] { dirX, dirZ };
    }

    private static boolean isJumpKeyDown(Minecraft minecraft)
    {
        return minecraft.options != null && minecraft.options.keyJump.isDown();
    }

    private static boolean canClimb(LocalPlayer player)
    {
        if (player.isSpectator() || player.getAbilities().flying || player.isFallFlying() || player.isPassenger())
        {
            return false;
        }

        return player.onClimbable() == false;
    }

    /** 找到当前贴着 / 撞着的可攀爬方块，返回它碰撞箱的顶面高度与"向方块中心"的水平方向。 */
    private static HugTarget findHugTarget(LocalPlayer player, boolean allTypes)
    {
        Set<Block> whitelist = allTypes ? null : whitelist();

        if (allTypes == false && whitelist.isEmpty())
        {
            return null;
        }

        AABB probe = player.getBoundingBox().inflate(PROBE_INFLATE, 0.0D, PROBE_INFLATE);
        Level level = player.level();

        int minX = Mth.floor(probe.minX);
        int maxX = Mth.floor(probe.maxX);
        int minY = Mth.floor(probe.minY);
        int maxY = Mth.floor(probe.maxY);
        int minZ = Mth.floor(probe.minZ);
        int maxZ = Mth.floor(probe.maxZ);

        HugTarget best = null;

        for (int y = minY; y <= maxY; y++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    BlockPos pos = MUTABLE_POS.set(x, y, z);
                    BlockState state = level.getBlockState(pos);

                    if (state.isAir() || (allTypes == false && whitelist.contains(state.getBlock()) == false))
                    {
                        continue;
                    }

                    VoxelShape shape = state.getCollisionShape(level, pos);

                    if (shape.isEmpty())
                    {
                        continue;
                    }

                    AABB box = shape.bounds();

                    if (probe.minX >= box.maxX + pos.getX() || probe.maxX <= box.minX + pos.getX()
                            || probe.minY >= box.maxY + pos.getY() || probe.maxY <= box.minY + pos.getY()
                            || probe.minZ >= box.maxZ + pos.getZ() || probe.maxZ <= box.minZ + pos.getZ())
                    {
                        continue;
                    }

                    double topY = pos.getY() + box.maxY;
                    double dx = pos.getX() + 0.5D - player.getX();
                    double dz = pos.getZ() + 0.5D - player.getZ();
                    double length = Math.sqrt(dx * dx + dz * dz);

                    if (best != null && (topY < best.topY() - EPSILON
                            || (Math.abs(topY - best.topY()) <= EPSILON && length >= best.distance())))
                    {
                        continue;
                    }

                    double pushX = length < EPSILON ? 0.0D : dx / length;
                    double pushZ = length < EPSILON ? 0.0D : dz / length;

                    best = new HugTarget(topY, pushX, pushZ, length);
                }
            }
        }

        return best;
    }

    private static Set<Block> whitelist()
    {
        List<String> names = PersonalConfig.ExtraClimbable.getEffectiveBlockList();

        if (names.equals(cachedNames))
        {
            return cachedBlocks;
        }

        ImmutableSet.Builder<Block> builder = ImmutableSet.builder();

        for (String raw : names)
        {
            String name = raw.trim();
            Identifier id = name.isEmpty() ? null : Identifier.tryParse(name);

            if (id == null)
            {
                XtweakLog.warn("额外攀爬", "解析方块白名单", "有一项不是合法注册名，已忽略: '{}'", raw);
                continue;
            }

            Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);

            if (block.isPresent())
            {
                builder.add(block.get());
            }
            else
            {
                XtweakLog.warn("额外攀爬", "解析方块白名单", "'{}' 在当前版本不存在，已忽略", name);
            }
        }

        cachedNames = ImmutableList.copyOf(names);
        cachedBlocks = builder.build();

        return cachedBlocks;
    }

    private record HugTarget(double topY, double pushX, double pushZ, double distance)
    {
    }
}
