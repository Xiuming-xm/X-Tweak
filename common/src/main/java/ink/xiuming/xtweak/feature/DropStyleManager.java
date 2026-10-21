package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.List;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.DropPhysicsEntityAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * 「掉落物形式」—— 把掉落物的渲染 / 本地旋转表现从原版换成两种可选形式之一。
 *
 * <p>本功能把两条技术路线合到<b>一个</b>开关里，由 {@code dropStyleMode} 二选一：</p>
 * <ul>
 *   <li>{@link ConfigEnums.DropStyleMode#PHYSICS} —— <b>物理掉落物</b>，
 *       自转角度与成堆排布都自己算（见 {@link ItemEntityPhysicsSubmitor}）。</li>
 *   <li>{@link ConfigEnums.DropStyleMode#FLAT_2D} —— <b>2D 掉落物</b>，
 *       把掉落物拍成始终正对相机的平面图标。</li>
 * </ul>
 *
 * <p><b>关闭总开关（{@code dropStyle} = false）或选 {@code VANILLA} 时，
 * 所有 mixin 都直接原样放行</b>，不 push/pop 任何 {@code PoseStack}、不写任何渲染状态字段，
 * 渲染路径与原版逐字节一致。</p>
 *
 * <h2>物理模式：三件套（本类只承担 ② 里「不算渲染」的那一半）</h2>
 * <ol>
 *   <li>{@code mixin/DropPhysicsStateMixin} ——
 *       {@code implements} {@link ItemEntityPhysicsRenderState}，给
 *       {@code ItemEntityRenderState} 挂 {@code @Unique} 字段，
 *       并在 {@code extractPhysic} 里算 {@code isBlock} → 推进角度 → 算 offset →
 *       <b>把 {@code entity.getXRot() / getYRot() 搬进渲染状态</b>。</li>
 *   
 *   
 * </ol>
 *
 * <h2>本类里<b>已经删掉</b>的东西（上一版自研方案，禁止再出现）</h2>
 * <p>上一版（用户实测「竖着飘在空中、完全没有物理效果」的那一版）在本类里维护了
 * 一整套自创角度系统，现已<b>整体移除</b>，不与现在的方案并存：
 * {@code PHYSICS_ROTATION_STATES}（按实体 UUID 的 {@code HashMap}）、
 * {@code PhysicsRotationState} 记录、{@code refreshVirtualRotationState}、
 * {@code settleTowards}、{@code computeSettleStep}、{@code computeRotation}、
 * {@code shouldResetFlatRotation}、{@code getPhysicsSpinDegrees} /
 * {@code getPhysicsTiltDegrees}、{@code sweepVirtualRotationStatesIfNeeded}、
 * {@code clearVirtualRotationStates}、{@code frameCounter} /
 * {@code physicsModeActiveLastFrame}、{@code BASE_ROTATE_MULTIPLIER} /
 * {@code SETTLE_MULTIPLIER} / {@code RESTING_LATTICE_DEGREES} /
 * {@code WATER_VISCOSITY_DIVISOR}、{@code getAirRotateMultiplier}、
 * {@code isBlockLike(ItemStack)}。</p>
 * <p>它们错在哪：把角度存在<b>本工程的 Map</b> 里而不是实体上，
 * 于是（a）实体被视锥剔除时不会刷新、（b）区块重载 / 世界切换后与实体状态脱节、
 * （c）「落地回正」是本工程自己发明的语义，用的是 {@code oldRotation}
 * 那套「吸附到 90° 整数倍」。（c）那条特别值得记一笔：落地后<b>并不会</b>让方块类
 * 掉落物转回某个姿态，默认 {@code oldRotation = false} 时它<b>就地冻结</b>在最后的角度上 ——
 * 本工程现在就这么做。</p>
 *
 * <h2>角速度的定量换算（{@code rotateSpeed} 的工具提示按这张表写）</h2>
 * <pre>
 *   rotateBy(度/tick) = RealtimeDeltaTicks · 0.25 · rotateSpeed      // 基准，绕 Y 翻滚
 *   空中再 × airRotateMultiplier（硬编码 2）
 *   ⇒ 空中翻滚 = 0.25 · speed · air · 20 度/秒 = 5 · speed · air 度/秒
 *      （20 是 ticks/秒：0.25 度/tick ⇒ 5 度/秒；再乘 air 与 speed）
 *      默认 speed = 4.0、air = 2.0 ⇒ 40 度/秒（一圈 9 秒）
 *      默认 speed = 1.0 ⇒ 10 度/秒（一圈 36 秒）
 *      老配置里写死的 speed = 2.0（上一版的默认）⇒ 20 度/秒（一圈 18 秒）
 *   ⇒ 落地（方块类）：
 *      oldRotation = false（本工程的默认）→ 就地冻结，不再转
 *      oldRotation = true → 按同一个 rotateBy 朝最近的 90° 整数倍收敛
 *                            （最多 45°；默认 4.0 时约 1.1 秒）
 *   ⇒ 落地（扁平图标，即非方块物品）：
 *      一律 setXRot(0)，立刻放平
 *   量级参考：原版自转 = ageInTicks/20 弧度 ⇒ 1/20 弧度/tick ≈ 57.3 度/秒
 * </pre>
 * <p>所以 <b>0.25 这个基准被原样保留</b>（这一点与上一版不同：上一版抬过基准，
 * 导致同一个 {@code rotateSpeed} 值在两版之间含义不同）；为了让「肉眼明显」，
 * 改的是<b>默认值</b> {@code dropStyleRotateSpeed = 4.0}（空中 40 度/秒，
 * 与原版自转同量级）。注意：用户既有的 {@code xtweak.json} 里已经写死了上一版的默认值
 * {@code 2.0}，改默认值对他们无效 —— 那条路径下是 20 度/秒，
 * 仍然看得见翻滚，只是比新默认慢一半。</p>
 *
 * <p><b>纯客户端 / 纯视觉</b>：物理模式确实会写实体自己的 {@code xRot}，
 * 但这个字段在 1.21.9+ <b>不参与位置结算、不参与碰撞、也不发任何包</b> ——
 * 它对原版唯一的作用就是被 {@code ItemEntityRenderer.submit} 读去当自转角，
 * 而物理模式下那次渲染已经被我们接管了。所以「写 {@code xRot}」不会改变玩法行为，
 * 也不会在多人服务器上被发现。</p>
 */
public final class DropStyleManager
{
    /**
     * 「物品堆叠个数 → 模型个数」的对照表。
     *
     * <p>供物理模式的 {@link ItemEntityPhysicsSubmitor} 重现成堆表现。
     * 原版自己在 {@code ItemClusterRenderState.getRenderedAmount(int)} 里用的是同一张表，
     * 所以物理模式与 2D 模式 / 原版的成堆个数相同。</p>
     */
    public static int getModelCount(int count)
    {
        if (count > 48)
        {
            return 5;
        }

        if (count > 32)
        {
            return 4;
        }

        if (count > 16)
        {
            return 3;
        }

        if (count > 1)
        {
            return 2;
        }

        return 1;
    }

    private DropStyleManager()
    {
    }

    // ------------------------------------------------------------------
    // 总开关与模式判定
    // ------------------------------------------------------------------

    /** @return 总开关是否打开（关闭时一切回到原版） */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ITEM_ENTITY_STYLE.getBooleanValue();
    }

    /** @return 当前选中的「形式」；总开关关闭时恒为 {@code VANILLA} */
    public static ConfigEnums.DropStyleMode getMode()
    {
        if (isEnabled() == false)
        {
            return ConfigEnums.DropStyleMode.VANILLA;
        }

        Object value = PersonalConfig.ItemEntityStyle.MODE.getOptionListValue();

        return value instanceof ConfigEnums.DropStyleMode mode
                ? mode
                : ConfigEnums.DropStyleMode.VANILLA;
    }

    /** @return 是否走「物理掉落物」的翻滚渲染 */
    public static boolean isPhysicsMode()
    {
        return getMode() == ConfigEnums.DropStyleMode.PHYSICS;
    }

    /** @return 是否走「2D 掉落物」的正对镜头渲染 */
    public static boolean isFlat2DMode()
    {
        return getMode() == ConfigEnums.DropStyleMode.FLAT_2D;
    }

    /**
     * @return 游戏是否处于暂停（单人游戏打开暂停菜单 / 失焦）。
     *
     * <p>物理模式在暂停时<b>整段跳过</b>提取与提交（见
     * {@code DropPhysicsRenderMixin#xtweak$extractPhysic}）：
     * 另一种做法是暂停时只把 {@code rotateBy} 置 0、渲染仍由自定义路径接管，
     * 而本工程选择连渲染也交回原版 —— 这样「暂停菜单里看到的掉落物姿态」与原版
     * <b>逐字节相同</b>，而不是「被冻结在一个奇怪角度上的自定义姿态」。</p>
     */
    public static boolean isRenderPaused()
    {
        return Minecraft.getInstance().isPaused();
    }

    // ------------------------------------------------------------------
    // 物理模式的配置读数（四个旋钮）
    // ------------------------------------------------------------------

    /**
     * @return 落地后是否把方块类掉落物朝最近的 90° 整数倍收敛（默认 false）。
     *
     * <p>{@code true} 时，方块类掉落物<b>落地后</b>会把 {@code xRot} 朝最近的
     * 90° 整数倍收敛（±5° 容差内直接吸附）；{@code false}（默认）时，
     * 落地就<b>就地冻结</b>在最后那个角度上。</p>
     */
    public static boolean isOldRotation()
    {
        return PersonalConfig.ItemEntityStyle.OLD_ROTATION.getBooleanValue();
    }

    /** @return 角速度倍率（默认 4.0）。 */
    public static float getRotateSpeed()
    {
        return (float) PersonalConfig.ItemEntityStyle.ROTATE_SPEED.getDoubleValue();
    }

    /**
     * @return 「空中 {@code rotateBy *= 2}」的倍率 —— 本工程抽成可调项，默认 2.0。
     */
    public static float getAirRotateMultiplier()
    {
        return (float) PersonalConfig.ItemEntityStyle.AIR_ROTATE_MULTIPLIER.getDoubleValue();
    }

    /**
     * @return 是否需要给这个方块（或它脚下的方块）额外抬高渲染。
     *
     * <p>本工程不引入第三方集合库，所以把这批方块<b>按注册名写死在</b>
     * {@link #OFFSET_BLOCK_IDS} 里，默认名单是：</p>
     * <pre>
     * 本格命中   = Blocks.SNOW / Blocks.SOUL_SAND / Blocks.MUD
     * 脚下命中   = 空（默认不额外放宽脚下方块）
     * </pre>
     * <p>把「脚下那个方块」也过了一遍同一个名单，所以本方法同样检查
     * {@code pos} 与 {@code pos.below()} 两格（脚下名单默认为空，
     * 因此实际效果就等于「本格是雪/灵魂沙/泥巴」这一条）。</p>
     *
     * <p>作用范围要认清：{@code additionalOffset} 只影响<b>扁平图标</b>
     * （{@code isBlock == false}）在 Z 方向的微量平移（{@code -0.04} → {@code -0.14}，见
     * {@link ItemEntityPhysicsSubmitor} 的 {@code (h2)/(h3)}），方块类是固定 {@code -0.08}。
     * 所以这是一个「掉在雪地上时图标多抬高一点」的细节。</p>
     *
     * @param level 实体所在世界（为 null 时直接返回 false）
     * @param pos   实体所在方块坐标
     */
    public static boolean requiresAdditionalOffset(Level level, BlockPos pos)
    {
        if (level == null || pos == null)
        {
            return false;
        }

        return isOffsetBlock(level.getBlockState(pos))
                || isOffsetBlock(level.getBlockState(pos.below()));
    }

    /**
     * 「需要额外抬升」的默认名单（方块注册名）。
     *
     * <p>{@code minecraft:snow} / {@code minecraft:soul_sand} / {@code minecraft:mud} ——
     * 与 {@code Blocks.SNOW} / {@code Blocks.SOUL_SAND} / {@code Blocks.MUD} 一一对应。
     * 这三个注册名在 1.21.11 里没有改过（javap {@code net.minecraft.world.level.block.Blocks}
     * 可查）。</p>
     */
    private static final List<String> OFFSET_BLOCK_IDS = List.of(
            "minecraft:snow",
            "minecraft:soul_sand",
            "minecraft:mud");

    /** @return 该方块状态是否属于「需要额外抬升」的白名单 */
    private static boolean isOffsetBlock(net.minecraft.world.level.block.state.BlockState state)
    {
        if (state == null || state.isAir())
        {
            return false;
        }

        if (state.is(net.minecraft.world.level.block.Blocks.SNOW)
                || state.is(net.minecraft.world.level.block.Blocks.SOUL_SAND)
                || state.is(net.minecraft.world.level.block.Blocks.MUD))
        {
            return true;
        }

        // 注册名兜底：某些模组的「雪」方块（如雪块变体）也想过这个名单时按名字匹配。
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

        return OFFSET_BLOCK_IDS.contains(id);
    }

    // ------------------------------------------------------------------
    // 物理模式：角度累加
    // ------------------------------------------------------------------

    /**
     * 推进掉落物自己的 {@code xRot}（本工程物理模式的角度累加）。
     *
     * <p>由 {@code DropPhysicsStateMixin.extractPhysic} 在
     * {@code ItemEntityRenderer.extractRenderState} 的 TAIL 调用；调用完之后同一方法会把
     * {@code entity.getXRot()} 搬进渲染状态的 {@code rotX}，提交阶段再施加到
     * {@code Axis.YP} 上。<b>这三步缺一不可</b> —— 上一版漏掉了第三步（搬运），
     * 所以写进去的角度根本没人读。</p>
     *
     * <h3>本实现的角度累加逻辑（伪码）</h3>
     * <pre>
     * float rotateBy = MC.getDeltaTracker().getRealtimeDeltaTicks() * rotSpeed * CONFIG.rotateSpeed;
     * if (MC.isPaused()) rotateBy = 0;
     * Vec3 motionMultiplier = ((EntityAccessor) entity).getStuckSpeedMultiplier();
     * if (motionMultiplier != null &amp;&amp; motionMultiplier.lengthSqr() &gt; 0)
     *     rotateBy *= motionMultiplier.x * 0.2;
     * boolean isBlockLike = ((ItemEntityRenderStateExtender) state).isBlock();
     * if (isBlockLike) {
     *     if (!entity.onGround()) {
     *         rotateBy *= 2;
     *         Fluid fluid = calculateFluid(entity);
     *         if (fluid == null) fluid = calculateFluid(entity, true);
     *         if (fluid != null) rotateBy /= (1 + getViscosity(fluid, entity.level()));
     *         entity.setXRot(entity.getXRot() + rotateBy);
     *     } else if (CONFIG.oldRotation) {
     *         // 吸附 / 朝最近的 90° 收敛（本方法下半段）
     *     }
     * } else if (entity != null &amp;&amp; !NaN(x,y,z) &amp;&amp; entity.level() != null) {
     *     if (entity.onGround()) { entity.setXRot(0); }
     *     else {
     *         rotateBy *= 2;
     *         Fluid fluid = calculateFluid(entity);
     *         if (fluid != null) rotateBy /= (1 + getViscosity(fluid, entity.level()));
     *         entity.setXRot(entity.getXRot() + rotateBy);
     *     }
     * }
     * </pre>
     *
     * <p>一处与本工程约束有关、但<b>不改变观感</b>的替代：</p>
     * <ol>
     *   <li>读流体黏度本来是 {@code 第三方库.loader().getFluidViscosityMultiplier(...)}；
     *       本工程不引入第三方库，改用「流体自身的水/岩浆特性」近似：水 {@code viscosity = 1.0}
     *       （{@code ÷2}）、岩浆 {@code 3.0}（{@code ÷4}）、其它流体 {@code 0.5}。
     *       见 {@link #getViscosity}。</li>
     * </ol>
     *
     * @param entity 正在提取渲染状态的掉落物（必须非 null）
     * @param state  本帧的渲染状态；只读它的 {@code isBlock()}，
     *               <b>不会</b>往它身上写任何东西（写入由调用方 {@code extractPhysic} 负责）
     */
    public static void calculateRotation(ItemEntity entity, net.minecraft.client.renderer.entity.state.ItemEntityRenderState state)
    {
        if (entity == null || (state instanceof ItemEntityPhysicsRenderState) == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        // rotateBy = RealtimeDeltaTicks * 0.25 * rotateSpeed
        float rotateBy = minecraft.getDeltaTracker().getRealtimeDeltaTicks()
                * BASE_ROTATE_MULTIPLIER
                * getRotateSpeed();

        if (minecraft.isPaused())
        {
            // 暂停（单人游戏暂停菜单）时不转，避免菜单里掉落物还在转
            rotateBy = 0.0F;
        }

        // 蛛网 / 蜂蜜等「卡住」状态下的速度乘数
        Vec3 motionMultiplier = ((DropPhysicsEntityAccessor) entity).xtweak$getStuckSpeedMultiplier();

        if (motionMultiplier != null && motionMultiplier.lengthSqr() > 0.0D)
        {
            rotateBy *= motionMultiplier.x * 0.2;
        }

        boolean gui3d = ((ItemEntityPhysicsRenderState) (Object) state).isBlock();

        if (gui3d)
        {
            if (entity.onGround() == false)
            {
                rotateBy *= getAirRotateMultiplier();

                Fluid fluid = calculateFluid(entity);
                if (fluid == null)
                {
                    fluid = calculateFluid(entity, true);
                }

                if (fluid != null)
                {
                    rotateBy /= (1.0F + getViscosity(fluid, entity.level()));
                }

                // ★ 把累积角写回实体自己的 xRot
                entity.setXRot(entity.getXRot() + rotateBy);
            }
            else if (isOldRotation())
            {
                // 先做 ±5° 容差内的直接吸附
                for (int side = 0; side < 4; side++)
                {
                    double rotation = side * 90;
                    double range = 5;

                    if (entity.getXRot() > rotation - range && entity.getXRot() < rotation + range)
                    {
                        entity.setXRot((float) rotation);
                    }
                }

                // 然后朝最近的 90° 整数倍收敛（四个距离量分别判断）
                if (entity.getXRot() != 0 && entity.getXRot() != 90
                        && entity.getXRot() != 180 && entity.getXRot() != 270)
                {
                    double abstand0 = Math.abs(entity.getXRot());
                    double abstand90 = Math.abs(entity.getXRot() - 90);
                    double abstand180 = Math.abs(entity.getXRot() - 180);
                    double abstand270 = Math.abs(entity.getXRot() - 270);

                    if (abstand0 <= abstand90 && abstand0 <= abstand180 && abstand0 <= abstand270)
                    {
                        if (entity.getXRot() < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }

                    if (abstand90 < abstand0 && abstand90 <= abstand180 && abstand90 <= abstand270)
                    {
                        if (entity.getXRot() - 90 < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }

                    if (abstand180 < abstand90 && abstand180 < abstand0 && abstand180 <= abstand270)
                    {
                        if (entity.getXRot() - 180 < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }

                    if (abstand270 < abstand90 && abstand270 < abstand180 && abstand270 < abstand0)
                    {
                        if (entity.getXRot() - 270 < 0)
                        {
                            entity.setXRot(entity.getXRot() + rotateBy);
                        }
                        else
                        {
                            entity.setXRot(entity.getXRot() - rotateBy);
                        }
                    }
                }
            }
        }
        else if (Double.isNaN(entity.getX()) == false
                && Double.isNaN(entity.getY()) == false
                && Double.isNaN(entity.getZ()) == false
                && entity.level() != null)
        {
            if (entity.onGround())
            {
                // 扁平图标（非方块类）落地一律放平
                entity.setXRot(0.0F);
            }
            else
            {
                rotateBy *= getAirRotateMultiplier();

                Fluid fluid = calculateFluid(entity);
                if (fluid != null)
                {
                    rotateBy /= (1.0F + getViscosity(fluid, entity.level()));
                }

                entity.setXRot(entity.getXRot() + rotateBy);
            }
        }
    }

    /**
     * 判断掉落物是否「泡在流体里」（用于给翻滚加阻力）。
     *
     * @param item  掉落物
     * @param below 为 true 时看脚下那一格（用它兜底：正好贴着水面时本格没有流体）
     * @return 命中的流体；没有则 null
     */
    public static Fluid calculateFluid(ItemEntity item, boolean below)
    {
        if (item.level() == null)
        {
            return null;
        }

        BlockPos pos = item.blockPosition();
        if (below)
        {
            pos = pos.below();
        }

        FluidState state = item.level().getFluidState(pos);
        Fluid fluid = state.getType();

        if (fluid == null || fluid.getTickDelay(item.level()) == 0)
        {
            return null;
        }

        if (below)
        {
            return fluid;
        }

        double filled = state.getHeight(item.level(), pos);

        if (item.position().y - pos.getY() - 0.2D <= filled)
        {
            return fluid;
        }

        return null;
    }

    /** {@link #calculateFluid(ItemEntity, boolean)} 只看本格的入口。 */
    public static Fluid calculateFluid(ItemEntity item)
    {
        return calculateFluid(item, false);
    }

    /**
     * 流体黏度系数 —— 用于 {@code rotateBy /= (1 + viscosity)}。
     *
     * <p>本工程的硬约束是<b>不引入第三方库</b>（尤其不引入运行期的方块/流体扩展库），
     * 所以这里按流体自身的水 / 岩浆特性手写同一套数值：</p>
     * <ul>
     *   <li>水（{@code Fluids.WATER} / {@code Fluids.FLOWING_WATER}）→ {@code 1.0}
     *       （于是翻滚速度减半）</li>
     *   <li>岩浆（{@code Fluids.LAVA} / {@code Fluids.FLOWING_LAVA}）→ {@code 3.0}
     *       （于是降到 1/4）</li>
     *   <li>其它带 tick delay 的流体 → {@code 0.5}（轻微阻力）</li>
     * </ul>
     *
     * @param fluid 命中的流体（可为 null）
     * @param level 实体所在世界（保留参数，仅为与本工程调用点签名一致）
     */
    public static float getViscosity(Fluid fluid, Level level)
    {
        if (fluid == null)
        {
            return 0.0F;
        }

        if (fluid.isSame(net.minecraft.world.level.material.Fluids.WATER)
                || fluid.isSame(net.minecraft.world.level.material.Fluids.FLOWING_WATER))
        {
            return 1.0F;
        }

        if (fluid.isSame(net.minecraft.world.level.material.Fluids.LAVA)
                || fluid.isSame(net.minecraft.world.level.material.Fluids.FLOWING_LAVA))
        {
            return 3.0F;
        }

        return WATER_VISCOSITY_DIVISOR;
    }

    /**
     * 角速度基准（度/ tick，乘倍率之前）—— {@code baseMultiplier = 0.25F}，
     * <b>本工程原样保留、不再抬高</b>。
     *
     * <p>上一版把它抬到 1.0（4 倍），副作用是<b>同一个 {@code rotateSpeed} 数值在两版之间
     * 含义不同</b>，用户没法按文档调参，也没法把「我调了 2.0」这件事和对照。
     * 本版改回 0.25，让 {@code rotateSpeed} 保持「相对 0.25 基准的倍率」这一含义；
     * 「肉眼明显」由<b>默认值 4.0</b> 承担（见 {@link PersonalConfig.ItemEntityStyle#ROTATE_SPEED}）。
     * 换算表见类注释。</p>
     */
    private static final float BASE_ROTATE_MULTIPLIER = 0.25F;

    /** 非水非岩浆流体的近似粘度（见 {@link #getViscosity}）。 */
    private static final float WATER_VISCOSITY_DIVISOR = 0.5F;

    // ------------------------------------------------------------------
    // 2D 模式：与原版图标渲染对应的那部分（本次重做未改动）
    // ------------------------------------------------------------------

    /**
     * 2D 模式：是否要砍掉物品的「侧面」，只留正面那一层厚度。
     *
     * <p>取反后与「只渲染正面」的条件等价：
     * {@code enable && !renderSidesOfItems && !model.isGui3d() && displayContext == GROUND}。</p>
     */
    public static boolean shouldHideItemSides()
    {
        return isFlat2DMode() && PersonalConfig.ItemEntityStyle.RENDER_SIDES.getBooleanValue() == false;
    }

    /** 2D 模式：是否保留掉落物的实体阴影。 */
    public static boolean shouldCastShadows()
    {
        return PersonalConfig.ItemEntityStyle.CAST_SHADOWS.getBooleanValue();
    }

    /**
     * 2D 模式：是否连 3D 物品（方块、工具等）也一起正对镜头（默认 true）。
     */
    public static boolean shouldAffect3DModels()
    {
        return PersonalConfig.ItemEntityStyle.AFFECT_3D_MODELS.getBooleanValue();
    }

    /**
     * 把一批物品四边形过滤成「只有正面」。
     *
     * <p>一种做法是包一层 {@code BakedModel}，
     * 只放行 {@code Direction.SOUTH} 那一个面（以及 {@code null} 面里方向为 SOUTH 的四边形）。
     * 1.21.9+ 的 RenderState 制下模型已经不在这里解析了 —— 四边形在
     * {@code extractRenderState} 阶段就被烘进 {@code ItemStackRenderState}，
     * 到渲染时只是一份 {@code List<BakedQuad>}，所以这里直接对列表做同样的过滤。</p>
     *
     * @param quads       原始四边形列表（来自 {@code LayerRenderState}）
     * @param displayContext 当前的 {@code ItemDisplayContext}；只有 {@code GROUND}
     *                       （掉落物用的就是这个）才过滤
     * @return 过滤后的列表；不需要过滤时<b>原样返回入参</b>，零额外分配
     */
    public static List<BakedQuad> flattenQuads(List<BakedQuad> quads, net.minecraft.world.item.ItemDisplayContext displayContext)
    {
        if (shouldHideItemSides() == false
                || displayContext != net.minecraft.world.item.ItemDisplayContext.GROUND
                || quads == null
                || quads.isEmpty())
        {
            return quads;
        }

        List<BakedQuad> flattened = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads)
        {
            if (quad.direction() == Direction.SOUTH)
            {
                flattened.add(quad);
            }
        }

        // 一个正面都没找到时不要交出空列表，否则物品会整个消失
        return flattened.isEmpty() ? quads : flattened;
    }
}
