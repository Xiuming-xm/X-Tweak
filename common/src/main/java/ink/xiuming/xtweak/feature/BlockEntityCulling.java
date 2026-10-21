package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * <b>方块实体渲染优化</b>（⑦a，2026-10-17 新增）—— 纯客户端渲染裁剪：
 * 方块实体<b>超出配置距离</b>或<b>落在视锥外</b>时，不再把它的
 * {@code BlockEntityRenderState} 塞进 {@code LevelRenderState.blockEntityRenderStates}，
 * 于是后面的 {@code submitBlockEntities} 根本看不到它 —— 一个顶点都不会提交。
 *
 * <h2>1. 本功能的裁剪点</h2>
 *
 * <p>另一种做法是把方块实体
 * <b>烘进区块网格</b>（{@code SectionCompiler} / {@code BlockStateModelSet}，
 * 静态的直接走地形渲染，动画的才回落到原版渲染器）—— 那是渲染管线级重写，
 * 代码与本工程完全不通用，<b>不能搬</b>。本工程只借用它的落点思路：</p>
 *
 * <pre>
 * // 在抽帧阶段把方块实体变成渲染状态的那一步做裁剪
 * 把自己认为「不该渲染」的方块实体从列表里去掉
 * </pre>
 *
 * <p>也就是说：<b>裁剪点放在「抽帧阶段把方块实体变成渲染状态」这一步</b>，
 * 而不是放在提交阶段。本实现照这个语义做，但用 1.21.11 的真实结构：
 * 不删列表，而是让 {@code List.add} 这一次调用不生效（见
 * {@code mixin/BlockEntityCullingMixin}）。</p>
 *
 * <h2>2. javap 实测的 1.21.11 结构（官方映射）</h2>
 *
 * <pre>
 * LevelRenderer.extractVisibleBlockEntities(Camera, float, LevelRenderState)
 *   ├─ 遍历 visibleSections → SectionMesh.getRenderableBlockEntities()
 *   │    └─ 每个 BlockEntity：
 *   │         BlockEntityRenderDispatcher.tryExtractRenderState(be, partialTick, crumbling)
 *   │         → 非 null 时 LevelRenderState.blockEntityRenderStates.add(state)   ← 262/278
 *   └─ 再遍历 ClientLevel.getGloballyRenderedBlockEntities()（全局渲染的那批）
 *         → 同样 tryExtractRenderState(...) 后 add(state)                        ← 352/368
 * </pre>
 *
 * <p>原版 {@code tryExtractRenderState} 已经做了三件事：
 * 没有渲染器就返回 null；{@code hasLevel()==false} 或
 * {@code BlockEntityType.isValid(blockState)==false} 时返回 null；
 * 以及 {@code BlockEntityRenderer.shouldRender(be, cameraPos)}（默认实现 =
 * <b>距方块中心 64 格</b>，{@code getViewDistance()} 默认 64）为 false 时返回 null。
 * <b>所以「距离裁剪」在原版其实已经有一条 64 格的底线</b> —— 本功能的距离项是把它
 * 变成用户可调的旋钮（调小才有效，调大不会超过原版那条线，因为状态根本不会被创建）；
 * 本功能真正新增的是<b>逐方块实体的视锥裁剪</b>（原版只按 16³ 区块段做视锥剔除）。</p>
 *
 * <h2>3. 裁剪判据（只在总开关打开时执行）</h2>
 *
 * <ol>
 *   <li><b>特殊方块实体</b>（子设置 {@code blockEntityCullingSkipSpecial}，默认<b>开</b>）：
 *       箱子 / 告示牌 / 床 这类「有交互价值」的方块实体一律不裁 —— 用户明确要求，
 *       避免「远处箱子看不见了但其实是能开的」这种困惑。名单见
 *       {@link #INTERACTIVE_TYPES}，覆盖容器、告示牌、床、工作台类、信标/潮涌核心、
 *       末地传送门/折跃门等（后两类是渲染范围远大于 1 格的，保守起见也一律保留）。</li>
 *   <li><b>距离</b>：方块中心到相机的距离 &gt; 子设置
 *       {@code blockEntityCullingDistance}（默认 64，16~256 格）→ 裁掉。
 *       调大上限只是「不裁得更狠」，不会让原版 64 格之外的东西重新出现。</li>
 *   <li><b>视锥</b>：以方块位置为原点、向四周各外扩 {@link #BOX_MARGIN} 格得到的
 *       {@link AABB} 与当帧 {@link Frustum} 求交，不可见 → 裁掉。外扩 1 格是保守量，
 *       宁可多画一个也不能把边缘的箱子切掉。</li>
 * </ol>
 *
 * <h2>4. 关闭时与原版等价</h2>
 *
 * <p>{@link #captureFrustum} 与 {@link #shouldCull} 的<b>第一行</b>都是
 * {@code isEnabled() == false → return}：不写任何静态字段、不碰任何渲染状态。
 * mixin 侧的 {@code @Redirect} 在这种情况下原样执行 {@code list.add(state)} 并返回它的
 * 返回值（调用方 {@code pop} 丢弃），与不装本模组时逐条指令等价。</p>
 *
 * <h2>5. 已知限制</h2>
 *
 * <ul>
 *   <li>只裁剪 {@code extractVisibleBlockEntities} 里<b>第一段</b>（按区块段遍历的那批）；
 *       第二段「全局渲染」的方块实体不裁 —— 那一批本来就是原版有意不按区块剔除的
 *       （{@code shouldRenderOffScreen()} 为 true 的渲染器），裁掉会丢信标光柱之类的画面。</li>
 *   <li>视锥用的是当帧 {@code LevelRenderer.extractVisibleEntities} 收到的那一个
 *       {@code Frustum}（{@code prepareCullFrustum} 的产物），与实体剔除同源。</li>
 *   <li>纯客户端：不写世界、不发包、不碰服务端；服务端始终按原版同步所有方块实体。</li>
 *   <li>未实机验证（本工程从未启动过游戏），只做了 javap 证据 + 产物 ASM 审计。</li>
 * </ul>
 */
public final class BlockEntityCulling
{
    /** 功能标识 —— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "blockEntityCulling";

    /**
     * 视锥求交用的包围盒外扩量（格）。
     *
     * <p>1.21.11 的 {@code BlockEntityRenderer} 已经<b>没有</b>
     * {@code getRenderBoundingBox()} 了（javap 实测接口只剩
     * {@code createRenderState / extractRenderState / submit / shouldRenderOffScreen /
     * getViewDistance / shouldRender}），所以拿不到每个渲染器真实的渲染包围盒；
     * 这里用「方块本身 + 四周各 1 格」的保守盒子，宁可多留一个方块也不能切掉边缘。</p>
     */
    private static final double BOX_MARGIN = 1.0D;

    /**
     * 「有交互价值」的方块实体类型 —— 子设置 {@code blockEntityCullingSkipSpecial} 打开时
     * 这些一律<b>不裁</b>。
     *
     * <p>全部取自 1.21.11 的 {@code BlockEntityType} 静态常量（javap 实测存在），
     * 用<b>实例同一性</b>比较（注册表里每种类型只有一个实例）。
     * {@code BEACON} / {@code CONDUIT} / {@code END_PORTAL} / {@code END_GATEWAY}
     * 的渲染范围远大于 1 格（光柱 / 折跃门光幕），保守保留。</p>
     */
    private static final BlockEntityType<?>[] INTERACTIVE_TYPES = new BlockEntityType<?>[]
    {
            BlockEntityType.CHEST,
            BlockEntityType.TRAPPED_CHEST,
            BlockEntityType.ENDER_CHEST,
            BlockEntityType.BARREL,
            BlockEntityType.SHULKER_BOX,
            BlockEntityType.HOPPER,
            BlockEntityType.DISPENSER,
            BlockEntityType.DROPPER,
            BlockEntityType.FURNACE,
            BlockEntityType.BLAST_FURNACE,
            BlockEntityType.SMOKER,
            BlockEntityType.BREWING_STAND,
            BlockEntityType.ENCHANTING_TABLE,
            BlockEntityType.LECTERN,
            BlockEntityType.CRAFTER,
            BlockEntityType.CHISELED_BOOKSHELF,
            BlockEntityType.SHELF,
            BlockEntityType.VAULT,
            BlockEntityType.SIGN,
            BlockEntityType.HANGING_SIGN,
            BlockEntityType.BED,
            BlockEntityType.JUKEBOX,
            BlockEntityType.BELL,
            BlockEntityType.CAMPFIRE,
            BlockEntityType.BANNER,
            BlockEntityType.SKULL,
            BlockEntityType.DECORATED_POT,
            BlockEntityType.BEACON,
            BlockEntityType.CONDUIT,
            BlockEntityType.END_PORTAL,
            BlockEntityType.END_GATEWAY
    };

    /** 当帧的剔除视锥（{@code extractVisibleEntities} 的入参）。 */
    private static Frustum frustum;

    /** 当帧相机位置（方块实体的距离判据）。 */
    private static double cameraX;
    private static double cameraY;
    private static double cameraZ;

    /** 当帧是否已经拿到过相机/视锥（第一帧之前为 false，避免用 (0,0,0) 误裁）。 */
    private static boolean cameraValid;

    private BlockEntityCulling()
    {
    }

    /**
     * 总开关状态。
     *
     * <p>走 malilib 的 {@code getBooleanValue()}，所以热键/界面按钮/配置文件三种入口
     * 都一致；本功能没有前置模组要求，{@code ConfigBooleanHotkeyedWithSettings}
     * 的默认实现直接返回配置值。</p>
     */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.BLOCK_ENTITY_CULLING.getBooleanValue();
    }

    /**
     * 每帧在 {@code LevelRenderer.extractVisibleEntities} 的 HEAD 处记下当帧视锥与相机位置。
     *
     * <p>{@code extractVisibleEntities} 与 {@code extractVisibleBlockEntities} 在
     * {@code addMainPass} 的同一个 lambda 里<b>先后</b>调用（javap 实测偏移 197 / 219），
     * 所以这里记下的视锥正好是随后方块实体抽帧要用的那一个。</p>
     *
     * <p><b>第一行</b>：开关关闭时直接返回，不写任何字段。</p>
     */
    public static void captureFrustum(Camera camera, Frustum currentFrustum)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (camera == null)
        {
            cameraValid = false;
            frustum = null;
            return;
        }

        Vec3 position = camera.position();
        cameraX = position.x;
        cameraY = position.y;
        cameraZ = position.z;
        frustum = currentFrustum;
        cameraValid = true;
    }

    /**
     * 这个方块实体渲染状态要不要<b>不提交</b>（true = 本帧不加入渲染状态列表）。
     *
     * <p><b>第一行</b>：开关关闭时直接返回 false，即完全走原版。</p>
     */
    public static boolean shouldCull(BlockEntityRenderState state)
    {
        if (isEnabled() == false)
        {
            return false;
        }

        if (state == null || cameraValid == false)
        {
            return false;
        }

        BlockPos pos = state.blockPos;

        if (pos == null)
        {
            return false;
        }

        // 有交互价值的方块实体不裁（默认开）。
        // blockEntityType 为 null 时「看不出来是什么」，保守起见一律不裁。
        if (PersonalConfig.BlockEntityCulling.SKIP_SPECIAL.getBooleanValue()
                && (state.blockEntityType == null || isInteractive(state.blockEntityType)))
        {
            return false;
        }

        // 判据 1：距离
        int range = PersonalConfig.BlockEntityCulling.DISTANCE.getIntegerValue();
        double dx = (pos.getX() + 0.5D) - cameraX;
        double dy = (pos.getY() + 0.5D) - cameraY;
        double dz = (pos.getZ() + 0.5D) - cameraZ;

        if (dx * dx + dy * dy + dz * dz > (double) range * (double) range)
        {
            return true;
        }

        // 判据 2：视锥
        Frustum currentFrustum = frustum;

        if (currentFrustum != null)
        {
            AABB box = new AABB(
                    pos.getX() - BOX_MARGIN, pos.getY() - BOX_MARGIN, pos.getZ() - BOX_MARGIN,
                    pos.getX() + 1.0D + BOX_MARGIN, pos.getY() + 1.0D + BOX_MARGIN,
                    pos.getZ() + 1.0D + BOX_MARGIN);

            if (currentFrustum.isVisible(box) == false)
            {
                return true;
            }
        }

        return false;
    }

    /** 是否属于「有交互价值」的方块实体类型（实例同一性比较）。 */
    public static boolean isInteractive(BlockEntityType<?> type)
    {
        if (type == null)
        {
            return false;
        }

        for (BlockEntityType<?> interactive : INTERACTIVE_TYPES)
        {
            if (interactive == type)
            {
                return true;
            }
        }

        return false;
    }
}
