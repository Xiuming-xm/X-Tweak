package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.MergedBlockOutlines;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 连接双方块的轮廓 —— 把准星那一格的轮廓换成「连同规则表允许的相邻方块」的合并轮廓。
 *
 * <h2>1. 选定实现形态</h2>
 *
 * <p>本工程的目标版本是 <b>1.21.11 + Java 21 + Mojang 官方映射</b>。
 * 轮廓合并的连通规则引擎与渲染注入点都按这一套写。这也意味着：</p>
 *
 * <ul>
 *   <li>连通规则引擎与轮廓合并算法都与「按方块类型 + 方向连邻居」同一套语义；</li>
 *   <li>渲染注入点按 1.21.11 官方映射写（见第 3 节），不需要任何 access widener。</li>
 * </ul>
 *
 * <h2>2. 另一套注入点（用于对照，本工程不采用）</h2>
 *
 * <pre>
 *   35: &#64;Mixin(LevelRenderer.class)
 *   36: public abstract class LevelRendererMixin implements ResourceManagerReloadListener, AutoCloseable {
 *   42:     &#64;Shadow private &#64;Nullable ClientLevel level;
 *   44:     &#64;Inject(method = "renderHitOutline", at = &#64;At("HEAD"), cancellable = true)
 *   45:     private void renderHitOutline(PoseStack poseStack, VertexConsumer vertexConsumer, Entity entity,
 *                                     double d, double e, double f, BlockPos blockPos, BlockState blockState,
 *                                     int i, CallbackInfo ci) {
 *   59:         OutlineFinder.Recursion recursion =
 *                    OutlineFinder.findAndAddShapes(level, blockState, blockPos, new HashSet&lt;&gt;(), blockPos, entity);
 *   60:         shape = recursion.voxelShape().optimize();
 *   71:         ShapeRenderer.renderShape(poseStack, vertexConsumer, shape,
 *                                  blockPos.getX() - d, blockPos.getY() - e, blockPos.getZ() - f, i);
 *   72:         ci.cancel();
 * </pre>
 *
 * <p>那条路还带另外两个只做配置承载的 mixin（把「合并描边」塞进视频设置界面），
 * 以及一个给小型垂滴叶补上半格形状的独立修正 —— 与轮廓合并本身无关。</p>
 *
 * <h2>3. 1.21.11 的注入点（用官方映射 jar 的 {@code javap -p -c} 核对）</h2>
 *
 * <p>核对命令（jar 路径即任务给的那一个）：</p>
 *
 * <pre>
 * javap -p -c -cp "
 *   1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2\
 *   minecraft-merged-3e23b60c67-1.21.11-loom.mappings.1_21_11.layered+hash.40545-v2.jar" \
 *   net.minecraft.client.renderer.LevelRenderer
 * </pre>
 *
 *
 * <h3>3.1 签名差异：旧版方案的 10 个参数 → 1.21.11 的 8 个参数</h3>
 *
 * <p>1.21.9+ 的轮廓绘制已经切成 <b>RenderState 制</b>：抽帧阶段
 * {@code LevelRenderer.extractBlockOutline(Camera, LevelRenderState)}（javap 实测存在）
 * 把 {@code BlockPos} / 是否半透明 / 是否高对比 / 四个 {@code VoxelShape} 打包成
 * {@link BlockOutlineRenderState} 记录，绘制阶段再取出来画。所以：</p>
 *
 * <ul>
 *   <li>抽取阶段的 {@code Entity entity} 参数<b>没了</b> —— 抽取阶段用的是
 *       {@code CollisionContext.of(camera.entity())}（{@code extractBlockOutline} 字节码
 *       {@code :114-121}：{@code invokevirtual Camera.entity()} →
 *       {@code invokestatic CollisionContext.of(Entity)}），这里改成从
 *       {@code Minecraft.getInstance().getCameraEntity()} 现取，语义相同。</li>
 *   <li>{@code BlockPos blockPos} 与 {@code BlockState blockState} 参数<b>没了</b> ——
 *       {@code BlockPos} 从 {@code renderState.pos()} 拿（记录分量 {@code comp_4932}）；
 *       {@code BlockState} 用 {@code level.getBlockState(pos)} 现取
 *       （原版 {@code extractBlockOutline} 也是这么取状态再算形状的）。</li>
 *   <li>多了一个 {@code float} 参数（行宽）—— 直接原样透传给
 *       {@code ShapeRenderer.renderShape} 的第 8 个参数。</li>
 *   
 * </ul>
 *
 * <h3>3.2 {@code ShapeRenderer.renderShape} 本身（javap 实测）</h3>
 *
 * <pre>
 * public class net.minecraft.client.renderer.ShapeRenderer {
 *   public static void renderShape(com.mojang.blaze3d.vertex.PoseStack,
 *                                  com.mojang.blaze3d.vertex.VertexConsumer,
 *                                  net.minecraft.world.phys.shapes.VoxelShape,
 *                                  double, double, double, int, float);   // ← 8 个参数，public static
 * }
 * </pre>
 *
 * <p>intermediary：类 {@code net/minecraft/class_9974}、方法 {@code method_62296}、
 * 描述符 {@code (Lfzm;Lfzp;Lfug;DDDIF)V}。
 * <b>它是 {@code public static}，所以本实现不需要 accesswidener</b> ——
 * 旧版方案曾在 accesswidener 里放宽
 * {@code net/minecraft/client/renderer/LevelRenderer renderShape (...)}，
 * 那条放宽在 1.21.11 里既不需要也无法沿用。</p>
 *
 * <h3>3.3 颜色与行宽：原样复用原版算好的值</h3>
 *
 * <p>{@code renderHitOutline} 的 {@code int} 与 {@code float} 参数就是原版已经算好的颜色与行宽
 * （调用点字节码 {@code renderBlockOutline:89-143}：高对比度时颜色 {@code -11010079}，
 * 否则 {@code ARGB.black(102)}；行宽来自
 * {@code Minecraft.getWindow().getAppropriateLineWidth()}）。
 * 本 mixin 把这两个值<b>原样转发</b>，所以合并后的轮廓在颜色 / 粗细上与原版相同。</p>
 *
 * <h2>4. 本实现的语义与「只在选择时生效」</h2>
 *
 * <p>默认行为 = <b>只连规则表明确写了的方块与方向</b>：门的上下半、床的头尾、
 * 大箱子的左右、高花 / 高草 / 大型蕨 / 小型垂滴叶的上下半、活塞底座与活塞头，
 * 以及装了对应模组时的巨型睡莲 / 吊床 / 画 / 亚麻 / 弹簧发射器 / 路标石。
 * 规则表里的 46 条规则放在 {@link MergedBlockOutlines} 的 {@code RULES} 里。</p>
 *
 * <p><b>规则表里没写的方块一律不连</b> —— 梯子、草径、锁链、花、耕地、藤蔓、铁栏杆
 * 都不连（也没写它们，连铁栏杆都特意避开了：装了 DiagonalWindows 时本实现
 * 会跳过 {@code iron_bars} / 玻璃板）。详见 {@link MergedBlockOutlines} 的类注释第 2、4 节。</p>
 *
 * <p>{@code mergedOutlinesOnlySelected}（默认 <b>true</b>）对应的是
 * {@code renderHitOutline} 内部的 {@code SharedConstants.DEBUG_SHAPES} 分支
 * （字节码 {@code :7 getstatic SharedConstants.DEBUG_SHAPES} → {@code :10 ifeq 226}）：
 * F3 打开形状调试时，同一个方法还负责画白 / 黑 / 绿 / 蓝四色调试箱。
 * 打开这项开关时本 mixin <b>完全不介入</b>，F3 调试形状保持原版；
 * 关掉后连调试形状也合并（四色的颜色与顺序沿用原版字节码
 * {@code :50 ARGB.colorFromFloat(1,1,1,1)}、{@code :108 (0.4,0,0,0)}、
 * {@code :165 (0.4,0,1,0)}、{@code :220 (0.4,0,0,1)}）。
 * 换句话说：<b>普通的那条准星轮廓只有这一条渲染路径</b>
 * （{@code renderBlockOutline} 里的两处调用都是「准星选中方块」这一件事：
 * 一处是高对比度黑底，一处是主轮廓），所以除了 F3 调试形状之外，
 * 并不存在第二个「非选择状态」的方块轮廓可以去开关。</p>
 *
 * <h2>5. 纯客户端 / 注册位置</h2>
 *
 * <p>只读客户端世界、只改客户端这一条线怎么画：不改方块属性、不改全局注册表、
 * 不发任何包。本 mixin 注册在
 * {@code fabric/src/main/resources/xtweak-common.mixins.json} 的 {@code client} 数组末尾，
 * 专用服务端根本不加载这个类，构成双重保证。</p>
 *
 * <h2>6. 与光影 / 钠这类渲染模组的相容性</h2>
 *
 * <p>本 mixin 只替换「用哪个 {@code VoxelShape} 去调
 * {@code ShapeRenderer.renderShape}」，不碰 pipeline / RenderType / shader，
 * 也不改任何渲染状态。同类做法通常还会给自己往钠的设置页塞一个配置入口，
 * 那说明这条路对钠是安全的；而把 {@code renderHitOutline} 整段 cancel 掉
 * 交给同一套 {@code ShapeRenderer} 重画，对光影包而言与「原版画了一条更大的轮廓」
 * 无法区分。真正需要留意的只有：极少数替换了方块轮廓绘制的渲染模组
 * （如果它也 mixin 了 {@code renderHitOutline}），会与本 mixin 争同一个 HEAD 注入点
 * （两个 HEAD {@code @Inject} 可以共存，都是 cancel 的话谁后执行谁生效）。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class OutlineMergeMixin
{
    /**
     * 把准星方块的轮廓换成合并轮廓。
     *
     * <p>参数顺序与 1.21.11 的 {@code renderHitOutline} 相同（javap 实测），
     * 末尾追加一个 {@link CallbackInfo}。方法名随意（这里按本工程惯例用
     * {@code xtweak$} 前缀），匹配靠的是 {@code method} 的名字 + 由参数推导出的描述符。</p>
     */
    @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
    private void xtweak$mergedBlockOutlines(PoseStack poseStack,
                                         VertexConsumer vertexConsumer,
                                         double camX, double camY, double camZ,
                                         BlockOutlineRenderState renderState,
                                         int color,
                                         float lineWidth,
                                         CallbackInfo ci)
    {
        if (XTweakConfigs.Features.MERGED_BLOCK_OUTLINES.getBooleanValue() == false)
        {
            return;
        }

        final boolean debugShapes = SharedConstants.DEBUG_SHAPES;

        // 默认不介入 F3 的形状调试显示，见类注释第 4 节
        if (debugShapes && PersonalConfig.MergedBlockOutlines.ONLY_WHEN_SELECTED.getBooleanValue())
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;

        if (level == null)
        {
            return;
        }

        BlockPos pos = renderState.pos();
        BlockState state = level.getBlockState(pos);
        Entity camera = minecraft.getCameraEntity();
        CollisionContext ctx = (camera != null) ? CollisionContext.of(camera) : CollisionContext.empty();
        VoxelShape merged = MergedBlockOutlines.getMergedShape(level, renderState, state, ctx);

        // null = 黑名单命中 / 形状为空 / 配置关掉：交回原版
        if (merged == null || merged.isEmpty())
        {
            return;
        }

        final double offsetX = pos.getX() - camX;
        final double offsetY = pos.getY() - camY;
        final double offsetZ = pos.getZ() - camZ;

        if (debugShapes)
        {
            // 原版 DEBUG_SHAPES 分支的四趟绘制，颜色与顺序沿用字节码，只把第一趟换成合并形状
            ShapeRenderer.renderShape(poseStack, vertexConsumer, merged, offsetX, offsetY, offsetZ,
                    ARGB.colorFromFloat(1.0F, 1.0F, 1.0F, 1.0F), lineWidth);

            VoxelShape collisionShape = renderState.collisionShape();

            if (collisionShape != null)
            {
                ShapeRenderer.renderShape(poseStack, vertexConsumer, collisionShape, offsetX, offsetY, offsetZ,
                        ARGB.colorFromFloat(0.4F, 0.0F, 0.0F, 0.0F), lineWidth);
            }

            VoxelShape occlusionShape = renderState.occlusionShape();

            if (occlusionShape != null)
            {
                ShapeRenderer.renderShape(poseStack, vertexConsumer, occlusionShape, offsetX, offsetY, offsetZ,
                        ARGB.colorFromFloat(0.4F, 0.0F, 1.0F, 0.0F), lineWidth);
            }

            VoxelShape interactionShape = renderState.interactionShape();

            if (interactionShape != null)
            {
                ShapeRenderer.renderShape(poseStack, vertexConsumer, interactionShape, offsetX, offsetY, offsetZ,
                        ARGB.colorFromFloat(0.4F, 0.0F, 0.0F, 1.0F), lineWidth);
            }
        }
        else
        {
            // 画合并形状，然后把原版那趟取消掉
            ShapeRenderer.renderShape(poseStack, vertexConsumer, merged, offsetX, offsetY, offsetZ, color, lineWidth);
        }

        ci.cancel();
    }
}
