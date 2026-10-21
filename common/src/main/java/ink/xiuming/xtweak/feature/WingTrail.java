package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * <b>鞘翅拖尾</b> —— <b>玩家两侧各一条</b>（每条独立成曲线，合起来才是"一对翅膀的尾迹"）。
 *
 * <p>本版把原先那版沿<b>身后一条</b>中线贝塞尔撒粒子的实现
 * 替换为<b>左右两条</b>，因为"两条"才是鞘翅该有的形态 —— 也是需求 #7 的形态。</p>
 *
 * <h2>1. 两条拖尾的定位基准</h2>
 *
 * <p>本功能<b>不是</b>把两条线简单左右平移"大约一下"，而是把粒子的出生点绑到
 * <b>鞘翅模型左右两只翅膀的翼尖</b>上。关键链路：</p>
 *
 * <ol>
 *   <li><b>每侧一个发射点，一共两个。</b>
 *       左/右翼尖各自用「把翼尖<b>局部坐标</b>沿 {@code ModelPart} 树变换到世界坐标」
 *       的方式求出：
 *       <pre>
 *       Vec3 leftTip  = computeTransformedWingTip(stack, elytraRoot, model.leftWing,  LEFT_WING_TIP,  player);
 *       Vec3 rightTip = computeTransformedWingTip(stack, elytraRoot, model.rightWing, RIGHT_WING_TIP, player);
 *       </pre>
 *       即：<b>锚点是 {@code ElytraModel} 的 {@code leftWing} / {@code rightWing} 两个
 *       {@code ModelPart}</b>，发射点各自带一个「是不是左翼」的布尔量，
 *       该布尔量一路传到渲染侧，用来决定条带的<b>翻面法线方向</b>。</li>
 *   <li><b>左右偏移量是硬编码的模型局部坐标，逐字对称。</b>
 *       <pre>
 *       LEFT_WING_TIP  = new Vec3(-11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);
 *       RIGHT_WING_TIP = new Vec3( 11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);
 *       </pre>
 *       单位是<b>模型像素（1/16 格）</b>：x = ∓11px（左右翼尖，关于模型中线对称）、
 *       y = 21px（翼尖在模型原点<b>下方</b> 1.3125 格）、z = 3px（向<b>后</b> 0.1875 格）。
 *       左右各一条的"间距"因此是 {@code 22px = 1.375 格}。</li>
 *   <li><b>每条曲线怎么生成。</b> 每个发射点一条独立的曲线，每帧往自己的 {@code points}
 *       里追加一个点。<b>曲线不是贝塞尔</b>，而是"历史点 + 样条插值"：
 *       渲染时在相邻两点之间插值出连续带状几何。两条线各自独立累积、互不相干，
 *       所以它们天然平行地跟着玩家飞。</li>
 *   <li><b>"两条之间的间距/角度"有没有配置？</b> 本工程的对应旋钮是
 *       {@code wingtipVerticalPosition / wingtipHorizontalPosition / wingtipDepthPosition}
 *       这三个把翼尖三维位置整体缩放的量（默认 {@code 0.5 / 1.0 / 1.0}），
 *       其中<b>左右间距 = 翼尖局部的 ±11px 乘水平缩放</b>（1.0 = 全展）。
 *       另外还有两个"高级"联动开关：{@code trailMovesWithElytraAngle}
 *       （把翼尖位置随翅膀展开角插值，{@code 0.28766277f} 全收 → {@code 1.5f} 全展，
 *       再 {@code Mth.lerp(wingspread, 0.33333f, 1.0f)}）与
 *       {@code trailMovesWithAngleOfAttack}（按攻角插值）。
 *       颜色也是<b>左右分开</b>的：一侧用 {@code color}、另一侧用 {@code colorRight}。</li>
 * </ol>
 *
 * <h2>1.5 纵向基准的换算（2026-10-16 修正，javap 核对）</h2>
 *
 * <p><b>结论：翼尖的 {@code y = 21/16} 是相对「模型原点」的，而模型原点在脚底上方
 * 约 1.5 格；以脚底为基准，翼尖其实在脚底<b>上方</b> {@code 1.501 − 21/16 = +0.1885} 格。</b>
 * 旧的实现直接把它当成"从脚底向下 0.875 格"用，比正确位置低 {@code 0.875 + 0.1885 = 1.0635} 格
 * —— 这正是用户看到的「y 位置低了」（那 0.875 甚至落在脚底<b>以下</b>，粒子出生在地面里）。
 * 而且那个 {@code -0.875} 在旧代码里被<b>施加了两遍</b>（记录历史点时一次、撒粒子时又一次，
 * 见 {@link WingTrailParticles#laneOffsets(Player)} 的注释），所以实际偏低
 * {@code 2 × 0.875 + 0.1885 = 1.9385} 格。</p>
 *
 * <p>逐段推导（每一段都有 javap 证据，证据来源是 Loom 的 mojmap 命名 jar
 * {@code minecraft-merged-*.jar}，即 {@code HumanoidModel} 这类客户端类真正所在的 jar）：</p>
 *
 * <ol>
 *   <li><b>这 1.3125 格是相对翼尖所在的那个 {@code ModelPart} 原点的。</b>
 *       翼尖局部坐标 {@code (±11/16, 21/16, 3/16)} 是<b>相对 {@code leftWing} /
 *       {@code rightWing} 原点</b>取的：先在 {@code wingRoot} 上
 *       {@code translateAndRotate}，再把齐次坐标乘 4×4 矩阵。
 *       javap {@code ElytraModel.createLayer()}：
 *       {@code PartPose.offsetAndRotation(±5, 0, 0, 0.2617994, 0, ∓0.2617994)}，
 *       两个 wing 部件的 <b>y 偏移都是 0</b>，所以相对鞘翅模型 root 也还是 21/16。</li>
 *   <li><b>鞘翅模型 root 与 {@code HumanoidModel} 的 root 是同一个模型坐标系。</b>
 *       {@code ElytraModel.createLayer()} 的 root 没有 PartPose（{@code MeshDefinition.getRoot()}
 *       直接挂 {@code left_wing} / {@code right_wing}），而鞘翅那层的提交
 *       只做 {@code translate(0, 0, 0.125)} —— <b>只动 z，不动 y</b>；
 *       装备层渲染器整类没有任何 {@code PoseStack.translate/scale}。
 *       所以鞘翅 root 就落在 {@code LivingEntityRenderer} 给的那个模型原点上。</li>
 *   <li><b>那个模型原点在脚底上方 1.501 格。</b> {@code LivingEntityRenderer.submit}：
 *       {@code scale(-1,-1,1)} → {@code scale(state, stack)} → {@code translate(0, -1.501, 0)}。
 *       这一步发生在 <b>y 已经翻转</b>之后，所以在世界坐标里等于把模型原点抬高
 *       {@code +1.501} 格（后面各层的提交用的就是这个已经抬高过的 PoseStack）。</li>
 *   <li><b>1.501 与网格自洽。</b> {@code HumanoidModel.createMesh}（javap）：
 *       {@code right_leg}/{@code left_leg} 是
 *       {@code PartPose.offset(∓1.9, 12 + yOffset, 0)}，腿的方块是
 *       {@code addBox(-2, 0, -2, 4, 12, 4)}（局部 y 0~12），于是腿底 = 根原点下方
 *       {@code 12 + 12 = 24px = 1.500} 格；同一份网格里 {@code body} 是
 *       {@code offset(0, 0 + yOffset, 0)} + {@code addBox(-4, 0, -2, 8, 12, 4)}（y 0~12），
 *       {@code head} 的方块是 {@code addBox(-4, -8, -4, 8, 8, 8)}（y −8~0）——
 *       根原点正好是<b>脖子/肩线</b>的高度。网格给出 1.500，渲染期常量给 1.501
 *       （原版刻意多 0.001 免得与地面 z-fighting），本实现取 <b>1.501</b>。</li>
 * </ol>
 *
 * <p><b>误差来源（写清楚，免得被当成新 bug）</b>：翼尖角点还要经过 wing 部件自己的旋转。
 * {@code ElytraModel.createLayer()} 烘焙的是 {@code xRot = +0.2617994}、
 * {@code zRot = ∓0.2617994}（±15°），但 {@code ElytraModel.setupAnim}
 * 会在每帧用渲染状态里的 {@code elytraRotX / elytraRotY / elytraRotZ}
 * <b>直接覆盖</b>这三个分量（{@code leftWing.y = isCrouching ? 3 : 0}，
 * {@code xRot = elytraRotX}，{@code zRot = elytraRotZ}，{@code yRot = elytraRotY}；
 * 右翼取镜像）。所以真实采样点的高度是<b>随姿态变化</b>的：
 * 按烘焙的 ±15° 静态算一遍，那个角点大约在脚底上方 {@code 0.145} 格
 * （比 {@code 0.1885} 低约 {@code 0.04}），而滑翔时 {@code elytraRot*} 的实际值会让它
 * 再上下浮动零点几格。本实现拿不到渲染线程的模型矩阵（见第 3 节），所以这部分不追，
 * 而是由用户在游戏里实测后把差值定成了常量 {@link #HEIGHT_OFFSET}（{@code +0.5}，
 * 2026-10-17「定格」，见第 9 节）。</p>
 *
 * <p><b>向后偏移（{@code 3/16}）的复核结论：数值 0.1875 是对的，旧注释的理由写错了。</b>
 * 翼尖 {@code localPos.z} 乘的是 {@code zScale}，不是 {@code xScale}：
 * 初值 {@code (1 + 0.5 × 2)/3 = 2/3}，但默认配置里
 * {@code trailMovesWithAngleOfAttack = true} 会在其后把 {@code zScale} 覆盖成
 * {@code Mth.lerp(getSignedElytraAoARadiansFast(player), 0.33333f, 1.0f)}；
 * 平稳滑翔时攻角项为 1.0，于是 {@code zScale = 1.0}，{@code 3/16 × 1.0 = 0.1875}
 * （不在滑翔时该函数直接 {@code return 1.0f}，同样是 1.0）。
 * 所以这一项保持 {@code 3/16} 不变，只是注释要从"乘 wingtipDepthPosition"改成
 * "乘 zScale，默认经攻角插值后为 1.0"。</p>
 *
 * <h2>3. 本工程的实现口径（为什么不用模型矩阵）</h2>
 *
 * <p>那套"渲染线程里挖 {@code ElytraModel} 的 PoseStack"要引入
 * RenderState / SubmitNodeStorage / ModelFeatureStorage 访问器 mixin，
 * 而本工程的硬约束（指<b>粒子逻辑侧</b>）是<b>只保留现有那一个
 * {@code Player#tick()} 的 TAIL 注入、不新增任何 mixin</b>；
 * 2026-10-17 C-2 起为 CONTOUR 风格新增了一个<b>渲染提交</b> mixin
 * {@link ink.xiuming.xtweak.mixin.WingTrailContourRenderMixin}（注入
 * {@code LevelRenderer.submitEntities} 的 TAIL，与 {@code Player#tick()} 无关，
 * 两条注入点职责互不重叠，见第 11 节）。所以这里走<b>等价近似</b>：</p>
 *
 * <ul>
 *   <li><b>朝向基准用玩家身体 yaw</b>（{@code player.getYRot()}）而不是飞行速度：
 *       翼尖是<b>模型</b>坐标，跟着身体转，所以悬停、翻滚、侧飞时两条线
 *       仍然贴在两侧；用速度求垂线在低速时会退化成固定方向、线会乱跳。
 *       数学见 {@link WingTrailParticles#bodyRight(float)}。</li>
 * </ul>
 *
 * <h2>4. 每项配置在"两条"下的语义变化</h2>
 *
 * <ul>
 *   
 *   <li>{@code 粒子风格 / 每段粒子数 / 段间隔 / 存活时间 / 随机散布}：<b>保持可用</b>。
 *       {@code 每段粒子数}的语义在 2026-10-16 得到修正：它是「<b>左右两条合计</b>」
 *       每段撒多少颗（配置默认从 12 抬到 24），{@link #getSegmentsPerLane()}
 *       再把它除以 {@link #LANE_COUNT} 分给每条线。也就是说
 *       <b>总粒子数不再因为"两条"而翻倍</b> —— 配置里的数字就是真正撒出去的规模。
 *       性能说明写在 {@link PersonalConfig.WingTrail#PARTICLES} 的注释里。</li>
 *   
 *   <li>{@code 生效对象 / 只在滑翔时}：<b>保持可用</b>，对两条线同时生效
 *       （判定在"要不要给这个玩家画"这一层，与条数无关）。</li>
 *   <li>{@code 左右间距 / 彩带宽度 / 高度微调}：<b>2026-10-17 起全部定格为代码常量</b>
 *       （{@link #LANE_SPACING} / {@link #LANE_WIDTH} / {@link #HEIGHT_OFFSET}），
 *       三个配置项与语言键已删除 —— 详见下节第 9 节。</li>
 * </ul>
 *
 * <h2>位置「定格」的三个常量说明（2026-10-17）</h2>
 *
 * <p>用户原话：「<i>我现在调整的鞘翅尾迹位置是最正确的，把他设定为固定值，
 * 不允许再修改了，删除间距/宽度/高度设置</i>」。于是这三个量从配置项变成代码常量，
 * <b>常量值 = 用户在游戏里调好的实际值</b>，逐字取自用户的 malilib 配置
 * {@code config/xtweak.json}：</p>
 *
 * <table border="1">
 *   <caption>配置键到常量的逐字对应</caption>
 *   <tr><th>xtweak.json 键</th><th>值</th><th>常量</th></tr>
 *   <tr><td>{@code wingTrailSideOffset}</td><td>{@code 1.0}</td>
 *       <td>{@link #LANE_SPACING}</td></tr>
 *   <tr><td>{@code wingTrailWidth}</td><td>{@code 0.0}</td>
 *       <td>{@link #LANE_WIDTH}</td></tr>
 *   <tr><td>{@code wingTrailHeightOffset}</td><td>{@code 0.5}</td>
 *       <td>{@link #HEIGHT_OFFSET}</td></tr>
 * </table>
 *
 * <p><b>不要再改这三个值</b>：它们是用户的主观音感，不是几何推导结果。
 * 界面上已经没有旋钮了 —— 以后若要再调，只能改这三个常量并
 * <b>重新编译、重新部署 jar</b>。完整的「定格」交接说明见下节第 9 节。</p>
 *
 * <h2>5. 注入点与执行时机</h2>
 *
 * <p>注入 {@code net.minecraft.world.entity.player.Player#tick()}
 * （描述符 {@code ()V}，intermediary {@code method_5773}）的 {@code TAIL}，
 * 见 {@link ink.xiuming.xtweak.mixin.WingTrailPlayerTickMixin}。
 * 选 {@code Player} 而不是 {@code LocalPlayer} 是因为本机玩家<b>和</b>别的玩家都要能画：
 * {@code LocalPlayer.tick()} 会 {@code invokespecial AbstractClientPlayer.tick()}、
 * 后者再 {@code invokespecial Player.tick()}（javap 实测两级都是
 * {@code invokespecial} 且都无参），所以在 {@code Player.tick()} 上注入
 * <b>一次就覆盖所有玩家</b>，不管是本机的还是远端的。</p>
 *
 * <p>{@code Player.tick()} 在服务端也会被调用，所以第一件事就是
 * {@code isClientSide()} 守卫 —— 这既是「纯客户端」的要求，也避免那套
 * 「服务端也跑一遍、靠 {@code addParticleClient} 在服务端空转」的浪费。</p>
 *
 * <h2>6. 本地形（body frame）与两个锚点的定义</h2>
 *
 * <p>以玩家身体朝向为基准，右手方向
 * {@code right = (-cos(yaw), 0, -sin(yaw))}（推导见
 * {@link WingTrailParticles#bodyRight}）：</p>
 *
 * <pre>
 * 左线锚点 = 玩家位置 + right × (-间距) + (0, +0.1885 + 高度微调, 0) + back × 0.1875
 * 右线锚点 = 玩家位置 + right × (+间距) + (0, +0.1885 + 高度微调, 0) + back × 0.1875
 * </pre>
 *
 * <p>其中 {@code back = -look}（水平朝向的反向）。玩家位置取 {@code position()}，
 * 即<b>脚底中心</b>，所以纵向那一段必须写成"<b>以脚底为基准、向上</b> {@code 0.1885} 格"
 * —— 这个数就是 {@link #WING_VERTICAL_OFFSET}，由 {@code 1.501 − 21/16} 得来，
 * 推导与 javap 证据在第 2.5 节。<b>旧实现写的是"向下 0.875 格"（
 * {@code 21/16 × 2/3}，还把缩放量配错了对象），既用错了基准又落到了脚底
 * <b>以下</b>，是本轮修掉的那个偏低 bug。</b></p>
 *
 * <p>{@code 高度微调} 是固定常量 {@link #HEIGHT_OFFSET}
 * （{@code 2026-10-17 起固定，值 = 用户实测的 {@code 0.5}，正值<b>向上</b>），
 * 叠加在 {@link #WING_VERTICAL_OFFSET} 之上，见 {@link #getHeightOffset()}。
 * 向后偏移 {@code 0.1875} 是常量 {@link #WING_DEPTH_OFFSET}，复核结论见第 2.5 节末。</p>
 *
 * <h2>7. 纯客户端与「关闭时逐字节等价」</h2>
 *
 * <p>本类只做三件事：读配置、读玩家<b>已经同步到客户端的</b>状态
 * （位置 / 速度 / 视角 / 胸甲槽）、在客户端世界里加<b>纯视觉</b>粒子。
 * 不发任何包、不写实体数据、不碰服务端 —— {@code addParticle} 走的是
 * {@code ClientLevel} 的粒子引擎，服务端完全不知情。</p>
 *
 * <p><b>关掉总开关时的等价性论证</b>：{@link #onPlayerTick} 的第一行就是
 * {@code XTweakConfigs.Features.ELYTRA_TRAIL.getBooleanValue()}，
 * 为 false 时（出厂默认）<b>立刻 {@code return}</b>，后面没有第二处副作用。
 * 也就是说关闭状态下这个功能的全部执行就是
 * 「一次 static 字段读 + 一次 boolean 判断」，没有任何
 * {@code addParticle} 调用、没有任何 {@code level()} 取世界、
 * 也没有任何集合写入（历史点只在开启分支里被写）。
 * 于是客户端的粒子引擎收到的调用序列与原版<b>逐字节相同</b>，
 * 渲染输出也逐字节相同。</p>
 *
 * <p>新增的三个几何常量（{@link #LANE_SPACING}、{@link #LANE_WIDTH}、
 * {@link #HEIGHT_OFFSET}，2026-10-17 由配置项定格而来）<b>不影响这条</b>：
 * 它们在 {@link LaneStates#record} → {@link WingTrailParticles#laneOffsets(Player)}
 * 里被读，而那条路径在 {@link #onPlayerTick} 中位于开关判断<b>之后</b>，
 * 开关关闭时连三角函数都不会算。（2026-10-16 之前这两个偏移还会在
 * {@link #spawnSegment} 里被第二次施加，那处重复已删除，见该方法的注释。）</p>
 *
 * <p>唯一的"残留"是 {@code STATE} 里可能留着上次开启时的历史点。
 * 这不影响渲染（没人读它），但换世界 / 关功能后会被
 * {@link #pruneState} 清掉，不会跨世界泄漏。</p>
 *
 * <h2>8. 状态放在哪，为什么</h2>
 *
 * <p>历史点与「第几个 tick 该撒下一段」放在本类的
 * {@code Map<Player, TrailState>}，<b>不往 {@code Player} 实体上挂字段</b>。
 * 理由：挂字段就得再写一个 mixin 去加 {@code @Unique} 字段，
 * 而多一个 mixin 就多一个启动期崩溃面。
 * 用身份键的 {@code HashMap} 效果一样，而且能在玩家卸载时显式清理。</p>
 *
 * <p>存储的是<b>身份</b>（{@code Player} 单例对象）而不是实体 id：
 * 客户端实体对象在同一个世界里是稳定的，切维度时{@code ClientLevel} 会重建、
 * 对象也跟着换，正好连带把旧状态清掉（{@link #pruneState} 兜底）。</p>
 *
 * <h2>9. 位置「定格」：三个几何量固化为常量（2026-10-17）</h2>
 *
 * <p>用户原话：「<i>我现在调整的鞘翅尾迹位置是最正确的，把他设定为固定值，
 * 不允许再修改了，删除间距/宽度/高度设置</i>」。于是这三个量从配置项变成代码常量，
 * <b>常量值 = 用户在游戏里调好的实际值</b>，逐字取自用户的 malilib 配置
 * {@code config/xtweak.json}（该文件只读、未改动）：</p>
 *
 * <table border="1">
 *   <caption>配置键 → 常量 的逐字对应</caption>
 *   <tr><th>xtweak.json 键</th><th>用户调好的值</th><th>固化成的常量</th></tr>
 *   <tr><td>{@code wingTrailSideOffset}</td><td>{@code 1.0}</td>
 *       <td>{@link #LANE_SPACING}</td></tr>
 *   <tr><td>{@code wingTrailWidth}</td><td>{@code 0.0}</td>
 *       <td>{@link #LANE_WIDTH}</td></tr>
 *   <tr><td>{@code wingTrailHeightOffset}</td><td>{@code 0.5}</td>
 *       <td>{@link #HEIGHT_OFFSET}</td></tr>
 * </table>
 *
 * <p>对应的三个配置项（{@code PersonalConfig.WingTrail} 的
 * {@code SIDE_OFFSET} / {@code WIDTH} / {@code HEIGHT_OFFSET}）与它们的
 * 6 个语言键（中英各 3 项 × name/prettyName/comment）已随本次需求<b>删除</b>，
 * 界面上不再有"间距 / 宽度 / 高度"三个旋钮。</p>
 *
 * <p><b>「两条」这个结构完好保留</b>：{@link #LANE_COUNT} 仍为 {@code 2}、
 * 左右各自一份历史点照旧，{@link #LANE_SPACING} 只决定两条离中线多远。</p>
 *
 * <p><b>不要再改这三个值</b>：它们是用户的<b>主观观感</b>，不是几何推导结果
 * （几何推导给出的每侧间距约 {@code 0.375} 格、高度基准 {@code +0.1885} 格，
 * 而用户实测选了 {@code 1.0} 与 {@code +0.5}）。
 * <b>遗留风险</b>：以后若要再调位置，界面上已经没有旋钮，
 * 只能改这三个常量并<b>重新编译、重新部署 jar</b>。</p>
 *
 * <h2>10. C-1（2026-10-17）：发射点跟随真实翼尖</h2>
 *
 * <p>需求 C-1：让粒子发射点跟随<b>真实的翅尖位置</b>，而不是固定常量偏移。
 * 做法是把"锚点从哪来"这一件事变成二选一，见
 * {@link LaneStates#record(Player)}：</p>
 *
 * <ul>
 *   <li><b>翼尖采样（新）</b>：渲染线程上把 {@code ElytraModel.leftWing / rightWing}
 *       的翼尖局部坐标沿模型矩阵变换成世界坐标，按<b>实体 id</b> 缓存最近一次采样；
 * tick 阶段读取。全部实现在 {@link ElytraWingPoints}
 *       （几何推导、坐标空间、相位差、失效回退都在那个类的注释里），
 *       注入点是 {@link ink.xiuming.xtweak.mixin.ElytraWingTipRenderMixin}。</li>
 *   <li><b>常量偏移（回退）</b>：{@link #LANE_SPACING} / {@link #HEIGHT_OFFSET} /
 *       {@link #WING_VERTICAL_OFFSET} / {@link #WING_DEPTH_OFFSET} 那一套，
 *       <b>与本次改动之前等价</b>（那两行源码原封不动地留在
 *       {@link LaneStates#record(Player)} 里，见其注释）。
 *       上文第 9 节那三个「定格」常量<b>值一个都没改</b>，
 *       它们在本功能里的角色变成"采样不可用时的回退值"。</li>
 * </ul>
 *
 * <p>子设置 {@link PersonalConfig.WingTrail#FOLLOW_WING_TIP}
 * （配置 id {@code wingTrailFollowWingTip}）：<b>开</b> = 允许用采样，
 * <b>关</b> = 强制走回退。<b>没有新增任何几何配置项</b>。</p>
 *
 * <p><b>什么时候会自动回退</b>（全部是硬要求：安静回退，绝不崩、绝不 NPE）：
 * 总开关关闭、子设置关闭、相机≠玩家的灵魂出窍、实体在视锥外、
 * 模型不可见（{@code ModelPart.visible} 为 false 时原版压根不提交）、
 * 实体根本没被渲染、以及采样的新鲜度超过
 * {@code ElytraWingPoints} 的存活阈值。这些情况下
 * {@link ElytraWingPoints#lookup(int)} 返回 {@code null}，
 * 本类立刻走上面那条回退路径。</p>
 *
 * <h2>11. C-2（2026-10-17）：第三档风格 CONTOUR（三角带网格）</h2>
 *
 * <p>需求 C-2：在 {@link ConfigEnums.WingTrailStyle} 追加第三档
 * {@code CONTOUR}（三角带网格），<b>不替代</b> RIBBON / PUFF，只是多一档。
 * 它<b>不撒粒子</b>，改走「tick 侧记录 + 渲染侧自绘」：</p>
 *
 * <ul>
 *   <li><b>tick 侧</b>：{@link #spawnSegment} 在风格为 CONTOUR 时不再走
 *       {@link WingTrailParticles#spawnTrail}，而是把左右两条线当前
 *       「三个历史点」的贝塞尔曲线细分后存进 {@link WingTrailContour} 快照
 *       （{@link #submitContourSegment}，记录在 {@code Player#tick()} 那条
 *       既有注入点里，<b>没有新增</b> tick 侧 mixin）。</li>
 *   
 * </ul>
 *
 * <p><b>发射点与回退</b>：CONTOUR 直接复用 {@code LaneStates} 的历史点 ——
 * 那三个点在 {@link LaneStates#record} 推进时已经由 C-1 翼尖采样
 * （或常量偏移回退）填好，所以<b>灵魂出窍 / 视锥外 / 采样过期都自动安静回退</b>，
 * 与粒子路径同一条纪律，不再加第二套采样通路、也不新增任何配置项。</p>
 *
 * <p><b>三个「定格」几何常量（{@link #LANE_SPACING} / {@link #LANE_WIDTH} /
 * {@link #HEIGHT_OFFSET}）一个都没动</b>；CONTOUR 的半宽是
 * {@link WingTrailContour#HALF_WIDTH}（渲染侧独立常量，与 LANE_WIDTH
 * 的"平行曲线数"语义不同：LANE_WIDTH 管粒子线的宽度，CONTOUR 是自绘网格，
 * 两者没有换算关系）。</p>
 *
 * <p><b>风格切换与残留</b>：快照按实体 id 存、按段龄过期。切回 RIBBON / PUFF 时
 * {@link #spawnSegment} 会立刻 {@link WingTrailContour#clearAll()}，粒子路径不受影响；
 * 反向切换同理 —— 两种渲染路径各自独立，互不干扰。</p>
 *
 * <p><b>12. D-1（2026-10-17）：CONTOUR「很短且非常粗」的修复</b></p>
 *
 * <p>用户实机反馈 CONTOUR 只有紧贴身后的一小截、而且像一块粗板子。根因全在
 * {@link WingTrailContour} 自己（这里只是记录侧，逻辑未变）：</p>
 *
 * <ul>
 *   <li>快照原本是 <b>整份替换</b>（{@code put}），每份只装「本次记录」的 1 条贝塞尔，
 *       而历史点只有 {@code HISTORY_SIZE = 3} 个 = 2 刻行程 ⇒ 永远只画最近 2 刻；</li>
 *   <li>半宽原本 {@code 0.25} 格 ⇒ 带宽 {@code 0.50} 格 = 8 px，比原版 {@code trail}
 *       粒子的贴图还宽，而且整条不透明。</li>
 * </ul>
 *
 * <p>修法：快照改成<b>按刻累积的历史段队列</b>（存活时间与粒子两档同源，
 * 默认 {@code wingTrailLifetime = 100} 刻）、半宽收到 {@code 0.06} 格
 * （带宽 {@code 0.12} 格 ≈ 1.9 px）、每段按自己的段龄线性淡出。
 * 段龄的时间基准从 {@code currentTick()}（每个<b>玩家</b> tick 自增一次）换成
 * {@code Level#getGameTime()}（每个<b>客户端</b> tick 一次），否则视野内 N 个玩家时
 * 历史会以 N 倍速度过期。</p>
 */
public final class WingTrail
{
    /**
     * <b>左右两条</b>拖尾。写死为 2 —— 需求 #7 的形态就是"两侧各一条"，
     * 做成可配置的"条数"会把曲线生成、历史点、间距语义全部复杂化。
     */
    public static final int LANE_COUNT = 2;

    /**
     * 左线在 {@link #LANES} 里的下标。
     *
     * <p>约定：{@code 0 = 左}、{@code 1 = 右}，符号 {@code +1 / -1} 由
     * {@link WingTrailParticles#sideSign(int)} 给出。</p>
     */
    public static final int LANE_LEFT = 0;

    /** 右线在 {@link #LANES} 里的下标。 */
    public static final int LANE_RIGHT = 1;

    /** 每条 trap 需要的历史点个数：二次贝塞尔要 3 个（含当前点）。 */
    private static final int HISTORY_SIZE = 3;

    /** 状态里最多保留多少个玩家。远超正常视野人数，纯属防爆。 */
    private static final int MAX_TRACKED_PLAYERS = 512;

    /** 清理陈旧状态的间隔（ tick）。 */
    private static final int PRUNE_INTERVAL_TICKS = 200;

    /** <b>每条线</b>最多撒多少个粒子（防用户把项调爆后卡帧）。 */
    private static final int MAX_SEGMENTS_PER_LANE = 40;

    /**
     * 左右两条<b>合计</b>最多撒多少个粒子。
     *
     * <p>配置上限（{@code wingTrailParticles} 的 {@code 80}）与这里同值：
     * 配置层挡住绝大多数情况，这里再挡一次是为了防止配置文件被手改成更大的数
     * （{@code ConfigInteger} 能不能钳住手改的越界值不作假设）。
     * 两层上限 + {@link #MAX_SEGMENTS_PER_LANE} 合起来就是"总粒子量的硬天花板"。</p>
     */
    private static final int MAX_SEGMENTS_TOTAL = 80;

    // ==================================================================
    // 2026-10-17「定格」：以下三个几何量原本是配置项，现已固定为代码常量。
    //
    // 【这三个数是用户在游戏里实测调好的，不是推算值，不要再改】
    //   用户原话：「我现在调整的鞘翅尾迹位置是最正确的，把他设定为固定值，
    //              不允许再修改了，删除间距/宽度/高度设置」
    //
    // 【来源：用户游戏的 malilib 配置文件（只读，未改动）】
    //   文件：E:\Games\Minecraft\Launcher\PCL2\.minecraft2\versions\
    //         1.21.11-New Age Vanilla Technogenesis-1.0\config\xtweak.json
    //   原文（第 525-542 行）：
    //     "wingTrailWidth": 0.0,
    //     "wingTrailSideOffset": 1.0,
    //     "wingTrailHeightOffset": 0.5,
    //   逐字对应关系：
    //     wingTrailSideOffset   1.0 → {@link #LANE_SPACING}
    //     wingTrailWidth        0.0 → {@link #LANE_WIDTH}
    //     wingTrailHeightOffset 0.5 → {@link #HEIGHT_OFFSET}
    //
    // 【为什么以后不要再改】
    //   位置是用户在自己的游戏里一点一点试出来的最满意结果，
    //   属于「用户观感」而非「几何推导」。若以后想再调，
    //   必须改这三个常量并重新编译、重新部署 jar —— 界面上已经没有旋钮了。
    // ==================================================================

    /**
     * <b>左右间距</b>（格/侧）：两条拖尾各自相对玩家中线向外偏多少。
     * <b>固定常量，值来自用户实测</b> —— {@code wingTrailSideOffset = 1.0}。
     *
     * <p><b>数值来源（逐字固化）</b>：用户游戏配置文件
     * {@code config/xtweak.json} 的 {@code "wingTrailSideOffset": 1.0}。
     * 这个数不再由任何配置项控制（该配置项已随本次需求删除）。</p>
     *
     * <p>两条线之间的实际距离是本值的两倍 = {@code 2.0} 格。
     * {@link WingTrailParticles#laneOffsets(Player)} 里偏移只被施加<b>一处</b>
     * （历史点里存的已经是"玩家位置 + 本侧偏移"），所以这个 1.0 就是真正的每侧距离。</p>
     *
     * <p><b>为什么不是「翼尖几何」的 11/16</b>：单纯按翼尖局部 x {@code ∓11/16 = 0.6875}
     * 格推导，它相对的是 {@code ElytraModel.leftWing / rightWing} 的<b>部件原点</b>，
     * 而两个部件自己又偏 {@code ±5/16}，模型空间实际相距约 {@code 0.75} 格
     * （每侧约 {@code 0.375}）。用户实测后选了 {@code 1.0} —— 比几何更宽、两条分得更开，
     * 这是用户要的观感，<b>以用户实测值为准，不以几何推导为准</b>。</p>
     *
     * <p><b>「两条」这个结构必须保留</b>：{@link #LANE_COUNT} 恒为 2、
     * {@link #LANE_LEFT} / {@link #LANE_RIGHT} 两条独立历史点照旧；
     * 本常量只决定它们离中线多远，不会把两条合成一条。</p>
     */
    public static final double LANE_SPACING = 1.0;

    /**
     * <b>彩带宽度</b>（格，每条线自身）—— <b>固定常量，值来自用户实测</b>
     * —— {@code wingTrailWidth = 0.0}。
     *
     * <p><b>数值来源（逐字固化）</b>：用户游戏配置文件
     * {@code config/xtweak.json} 的 {@code "wingTrailWidth": 0.0}。
     * 这个数不再由任何配置项控制（该配置项已随本次需求删除）。</p>
     *
     * <p><b>语义</b>：不是曲线的粗细，而是「沿飞行方向的垂线铺几条平行曲线」。
     * {@code 0.0} 取整后 {@code round(0.0) = 0}，即<b>不铺任何平行曲线</b> ——
     * 每条拖尾就是<b>一条</b>干净的曲线（{@code curves = 2 × 0 + 1 = 1}）。
     * 这正是用户调出来的效果：两条细线，而不是一层层铺开的粗带子。
     * 换算与消费点在 {@link WingTrailParticles#spawnTrail}
     * 的 {@code flanks = round(width)} / {@code curves = flanks * 2 + 1}。</p>
     *
     * <p>注意：宽度只作用于<b>每条线自身</b>，<b>不负责"左右两条"</b> ——
     * "两条"由 {@link #LANE_COUNT} 与 {@link #LANE_SPACING} 决定，
     * 别把这两件事混在一起（旧配置项时期就混淆过，见类注释第 4 节）。</p>
     */
    public static final double LANE_WIDTH = 0.0;

    /**
     * <b>高度微调</b>（格，<b>正值向上</b>）—— <b>固定常量，值来自用户实测</b>
     * —— {@code wingTrailHeightOffset = 0.5}。
     *
     * <p><b>数值来源（逐字固化）</b>：用户游戏配置文件
     * {@code config/xtweak.json} 的 {@code "wingTrailHeightOffset": 0.5}。
     * 这个数不再由任何配置项控制（该配置项已随本次需求删除）。</p>
     *
     * <p><b>语义</b>：叠加在几何基准 {@link #WING_VERTICAL_OFFSET}
     * （{@code 1.501 − 21/16 = +0.1885} 格，"原版翼尖在脚底上方多少"）之上，
     * 所以实际纵向偏移 = {@code 0.1885 + 0.5 = 0.6885} 格（脚底上方约 0.69 格，
     * 大致齐腰 —— 比几何翼尖位置高 0.5 格）。</p>
     *
     * <p>基准 {@code 0.1885} 是按未旋转的模型角点算的几何答案，而 wing 部件自己
     * 烘焙了 ±15° 旋转、滑翔时每帧还有 {@code elytraRot*}，真实采样点会上下浮动
     * 零点几格；用户实测后认为再往上抬 0.5 格最合适。
     * <b>以用户实测值为准</b>，这部分不再追几何。</p>
     */
    public static final double HEIGHT_OFFSET = 0.5;

    /**
     * {@code HumanoidModel} 的<b>模型原点</b>（root，即"脖子/肩线"）高于玩家脚底的格数，
     * 取自 {@code LivingEntityRenderer.submit} 的 {@code translate(0, -1.501, 0)}
     * （javap 偏移 104，紧跟在 {@code scale(-1,-1,1)} 之后，所以翻转后等于把模型原点
     * 抬到脚底上方 {@code 1.501} 格）。
     *
     * <p>与网格自洽：{@code HumanoidModel.createMesh} 里腿是
     * {@code PartPose.offset(∓1.9, 12, 0)} + {@code addBox(-2, 0, -2, 4, 12, 4)}，
     * 腿底 = 根原点下方 {@code 12 + 12 = 24px = 1.500} 格；渲染期常量取
     * {@code 1.501}（原版刻意多 0.001 避免与地面 z-fighting）。完整推导见类注释第 2.5 节。</p>
     */
    public static final double MODEL_ORIGIN_HEIGHT_ABOVE_FEET = 1.501;

    /**
     * 翼尖局部坐标的 {@code y} 分量：{@code 21.0 / 16.0 = 1.3125} 格，
     * 方向在<b>模型空间是向下</b>（模型空间 +Y 指向脚底），基准是
     * {@code ElytraModel.leftWing / rightWing} 的原点。
     *
     * <p>它正好是 wing 方块
     * {@code addBox(-10, 0, 0, 10, 20, 2)} 加 {@code CubeDeformation(1)} 之后的
     * <b>外-下-后</b>那个角点。</p>
     */
    public static final double WING_TIP_Y_BELOW_MODEL_ORIGIN = 21.0 / 16.0;

    /**
     * 锚点相对 {@code player.position()}<b>（脚底）</b>的<b>纵向</b>偏移（格）——
     * <b>正值 = 向上</b>。
     *
     * <p>{@code = MODEL_ORIGIN_HEIGHT_ABOVE_FEET − WING_TIP_Y_BELOW_MODEL_ORIGIN
     * = 1.501 − 1.3125 = 0.1885}</b>（若按网格的标称 1.500 算则是 0.1875）。</p>
     *
     * <p><b>2026-10-16 修正</b>：旧值是 {@code 21/16 × 2/3 = 0.875}，且语义写成
     * "从脚底<b>向下</b>"。两处都错：(a) 常见的 {@code y} 分量乘的是
     * {@code yScale = wingtipHorizontalPosition}（默认 1.0），根本不乘那两个
     * 2/3（2/3 属于 {@code zScale}，而它乘的是 {@code localPos.z}）；
     * (b) 基准是模型原点，不是脚底。于是实际渲染位置比正确位置低
     * {@code 0.875 + 0.1885 = 1.0635} 格，还把粒子放到了脚底以下。
     * 推导与 javap 证据见类注释第 2.5 节。</p>
     *
     * <p>本常量只是<b>几何基准</b>；其上的差值微调是常量 {@link #HEIGHT_OFFSET}
     * （{@code 2026-10-17 起固定，值 = 用户实测的 {@code +0.5}}，见
     * {@link #getHeightOffset()}），两者相加后才写进锚点。</p>
     */
    public static final double WING_VERTICAL_OFFSET =
            MODEL_ORIGIN_HEIGHT_ABOVE_FEET - WING_TIP_Y_BELOW_MODEL_ORIGIN;

    /**
     * 锚点相对玩家位置的<b>向后</b>偏移（格），常量 {@code 3.0 / 16.0 = 0.1875} 格
     * （同样是 wing 方块外-下-后角点的 z 分量）。
     *
     * <p><b>2026-10-16 复核结论：数值 0.1875 保持不变，但旧注释写的理由（"乘
     * {@code xScale = wingtipDepthPosition}，默认 1.0，值不变"）是错的。</b>
     * 真正乘在 {@code localPos.z} 上的是 {@code zScale}：它的初值确实是
     * {@code (1 + wingtipVerticalPosition × 2)/3 = 2/3}，但默认配置
     * {@code trailMovesWithAngleOfAttack = true}
     * 会紧接着把它覆盖成 {@code Mth.lerp(getSignedElytraAoARadiansFast(player), 0.33333f, 1.0f)}：
     * 平稳滑翔时攻角项为 1.0 → {@code zScale = 1.0}；不在滑翔时该函数直接
     * {@code return 1.0f} → 同样是 1.0。所以默认输出就是
     * {@code 3/16 × 1.0 = 0.1875}，与本常量一致。{@code xScale}
     * （{@code wingtipDepthPosition}）实际是乘在 {@code localPos.x} 上的 ——
     * 那三个缩放量的变量名与作用对象错位，详见类注释第 2.5 节。</p>
     *
     * <p>后向不受"模型原点 vs 脚底"的影响（原点的差异只在 y 上），所以这里
     * 不需要像纵向那样做基准换算。此外这两个水平分量都是沿<b>身体 yaw</b> 摆的，
     * 而模型空间里翼尖相对身体还有 ±15° 的烘焙旋转外加每帧的
     * {@code elytraRotY}，本实现不复现那部分（同上，见第 2.5 节的误差说明）。</p>
     */
    public static final double WING_DEPTH_OFFSET = 3.0 / 16.0;

    /**
     * 每个被跟踪玩家的拖尾状态：<b>左右各一份</b> {@link TrailState}。
     *
     * <p>两条线各自累积历史点，所以不可能共用一份 ——
     * 否则左线的历史点会被右线的位置覆盖，两条曲线会互相牵拉。
     * 「每侧一条独立曲线」正是需求要的形态。</p>
     */
    private static final Map<Player, LaneStates> STATE = new HashMap<>();

    private static long clientTickCounter;
    private static long lastPruneTick;

    private WingTrail()
    {
    }

    // ------------------------------------------------------------------
    // 开关与子设置读取
    // 注意：几何三项（间距/宽度/高度）2026-10-17 已「定格」为常量，不再是"用户可见参数"
    // ------------------------------------------------------------------

    /** 总开关（默认 false）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ELYTRA_TRAIL.getBooleanValue();
    }

    /** 颜色模式枚举（拿不到时回退固定颜色）。 */
    public static ConfigEnums.WingTrailColorMode getColorMode()
    {
        IConfigOptionListEntry value = PersonalConfig.WingTrail.COLOR_MODE.getOptionListValue();

        if (value instanceof ConfigEnums.WingTrailColorMode mode)
        {
            return mode;
        }

        return ConfigEnums.WingTrailColorMode.SOLID;
    }

    /** 生效对象枚举（拿不到时回退「仅自己」）。 */
    public static ConfigEnums.WingTrailSpan getSpan()
    {
        IConfigOptionListEntry value = PersonalConfig.WingTrail.SPAN.getOptionListValue();

        if (value instanceof ConfigEnums.WingTrailSpan span)
        {
            return span;
        }

        return ConfigEnums.WingTrailSpan.SELF;
    }

    /** 粒子风格枚举（拿不到时回退「彩带」）。 */
    public static ConfigEnums.WingTrailStyle getStyle()
    {
        IConfigOptionListEntry value = PersonalConfig.WingTrail.STYLE.getOptionListValue();

        if (value instanceof ConfigEnums.WingTrailStyle style)
        {
            return style;
        }

        return ConfigEnums.WingTrailStyle.RIBBON;
    }

    /**
     * 每个玩家每段<b>合计</b>撒多少颗粒子（已按风格归一，未按左右两条摊分）。
     *
     * <p><b>语义（2026-10-16 修正）：本值是「左右两条加起来」的总量</b>，
     * 由 {@link #spawnSegment} 再除以 {@link #LANE_COUNT} 分给每条线。
     * 配置项 {@link PersonalConfig.WingTrail#PARTICLES} 的默认值随之从
     * {@code 12} 抬到 {@code 24} —— 用户可见的"浓密度"因此与拆两条之前
     * （单条时期 12 颗/段）持平或更高，而不是被两条各分一半后变稀。</p>
     *
     * <p>这里只在<b>总量</b>这一层钳制（{@value #MAX_SEGMENTS_TOTAL} 为硬性防爆），
     * 摊分到每条线之后再按 {@value #MAX_SEGMENTS_PER_LANE} 钳一次，
     * 两层上限合起来保证「即使用户把配置拉满，单帧单玩家也不会超过
     * {@value #MAX_SEGMENTS_TOTAL} 颗」。</p>
     */
    public static int getSegmentsTotal()
    {
        int configured = PersonalConfig.WingTrail.PARTICLES.getIntegerValue();

        if (getStyle() == ConfigEnums.WingTrailStyle.PUFF)
        {
            // 雾团用更少的点 + 更大的散布，密度大约是彩带的三分之一。
            configured = Math.max(2, configured / 3);
        }

        return Math.max(2, Math.min(MAX_SEGMENTS_TOTAL, configured));
    }

    /**
     * <b>每条线</b>分到多少颗粒子 = {@link #getSegmentsTotal()} / {@value #LANE_COUNT}。
     *
     * <p>顺序很重要：先摊分、再钳 {@value #MAX_SEGMENTS_PER_LANE}。</p>
     */
    public static int getSegmentsPerLane()
    {
        return Math.max(2, Math.min(MAX_SEGMENTS_PER_LANE, getSegmentsTotal() / LANE_COUNT));
    }

    /** 每个粒子的随机散布半径（格）。雾团风格放大，其余为 0（贴着曲线）。 */
    public static double getSpreadRadius()
    {
        if (getStyle() == ConfigEnums.WingTrailStyle.PUFF)
        {
            return PersonalConfig.WingTrail.SPREAD.getDoubleValue();
        }

        return 0.0;
    }

    /** 粒子存活刻数。 */
    public static int getLifetimeTicks()
    {
        return PersonalConfig.WingTrail.LIFETIME.getIntegerValue();
    }

    /**
     * 彩带宽度（格）—— 只作用于<b>每一条线自身</b>。
     *
     * <p><b>2026-10-17「定格」：不再是配置项，改为固定常量 {@link #LANE_WIDTH}
     * （值来自用户实测的 {@code wingTrailWidth = 0.0}）。</b>
     * 语义记录在类注释第 4 节：它不负责"左右两条"，
     * 只在该线自己的轨迹上横向铺平行曲线。取整后 {@code n} 表示"左右各铺 n 条
     * + 中线 1 条"共 {@code 2n+1} 条。本值为 {@code 0.0} → {@code 2×0+1 = 1} 条，
     * 即每条拖尾就是一条干净的曲线（用户调出来的效果）。</p>
     */
    public static double getWidth()
    {
        return LANE_WIDTH;
    }

    /**
     * <b>左右间距</b>（格/侧）：两条线各自相对玩家中线向外偏多少。
     *
     * <p><b>2026-10-17「定格」：不再是配置项，改为固定常量 {@link #LANE_SPACING}
     * （值来自用户实测的 {@code wingTrailSideOffset = 1.0}）。</b>
     * 两条线之间的实际距离是本值的两倍。</p>
     */
    public static double getSideOffset()
    {
        return LANE_SPACING;
    }

    /**
     * <b>高度微调</b>（格，<b>正值向上</b>）—— 叠加在
     * {@link #WING_VERTICAL_OFFSET} 这个几何基准之上的量。
     *
     * <p><b>2026-10-17「定格」：不再是配置项，改为固定常量 {@link #HEIGHT_OFFSET}
     * （值来自用户实测的 {@code wingTrailHeightOffset = 0.5}）。</b>
     * 于是实际纵向偏移 = {@code 0.1885 + 0.5 = 0.6885} 格（脚底上方约 0.69 格）。</p>
     *
     * <p>基准 {@code +0.1885} 是"原版翼尖在脚底上方多少"的<b>几何</b>答案
     * （见类注释第 2.5 节），但那是按未旋转的模型角点算的：wing 部件自己烘焙了
     * ±15° 旋转，滑翔时每帧还有 {@code elytraRot*}，真实采样点会上下浮动
     * 零点几格；用户实测后把这一档定在 {@code +0.5}。</p>
     */
    public static double getHeightOffset()
    {
        return HEIGHT_OFFSET;
    }

    /** 段与段之间隔多少 tick 才记录/撒一次。 */
    public static int getSegmentIntervalTicks()
    {
        return Math.max(1, PersonalConfig.WingTrail.SEGMENT_INTERVAL.getIntegerValue());
    }

    /**
     * 发射点是否跟随翼尖（子设置 {@code wingTrailFollowWingTip}，默认<b>开</b>）。
     *
     * <p><b>2026-10-17 C-1 新增</b>。它只是一个"允不允许用采样"的开关：
     * 为 true 时<b>还要</b>真的采到样本（{@link ElytraWingPoints#lookup(int)}
     * 非 null）才会用翼尖坐标，否则一律走原来的常量偏移路径。
     * 所以"开关开着但没采到样"与"开关关掉"是同一条回退路径，
     * 见 {@link LaneStates#record(Player)}。</p>
     */
    public static boolean isFollowWingTip()
    {
        return PersonalConfig.WingTrail.FOLLOW_WING_TIP.getBooleanValue();
    }

    /**
     * 当前客户端已跑过多少个 {@code Player.tick()}（本功能自己的计刻器）。
     *
     * <p>只增不减，在 {@link #onPlayerTick} 里自增。翼尖采样的"新鲜度"判定用它做时间戳
     * （{@link ElytraWingPoints}）：渲染线程写样本、tick 线程读样本，
     * 两者用同一个刻计数比较，就能判断"这个样本是不是还属于最近的几刻"。</p>
     *
     * <p>注意：功能总开关关闭时 {@link #onPlayerTick} 第一行就 return，这个计数<b>不会</b>自增。
     * 那没关系 —— 采样器第一行同样先判总开关，两个计数要么一起动、要么一起停。</p>
     */
    public static long currentTick()
    {
        return clientTickCounter;
    }

    /**
     * 是否只在滑翔时出拖尾（默认开）。
     *
     * <p>关掉后只保留「穿着鞘翅」这一个条件，所以走路 / 游泳 / 站着也会拖尾 ——
     * 给喜欢到处留痕的用户。</p>
     */
    public static boolean isGlideOnly()
    {
        return PersonalConfig.WingTrail.GLIDE_ONLY.getBooleanValue();
    }

    /** 当前应该被画拖尾的对象（按「仅自己 / 仅他人 / 所有人」过滤）。 */
    public static boolean targets(Player player)
    {
        LocalPlayer self = Minecraft.getInstance().player;

        return switch (getSpan())
        {
            case SELF -> player == self;
            case OTHERS -> self != null && player != self;
            case ALL -> true;
        };
    }

    // ------------------------------------------------------------------
    // 每 tick 的驱动（由 mixin 调用）
    // ------------------------------------------------------------------

    /**
     * 每个玩家每 tick 调用一次（注入 {@code Player#tick()} 的 {@code TAIL}）。
     *
     * <p>对<b>左右两条</b>线各走一遍 {@link TrailState#record}；只要<b>任一</b>条
     * 还没攒够历史点（刚起飞）就整体跳过这一段，免得两条线的长度不一致、看起来一长一短。</p>
     *
     * <p><b>服务端会走到这里</b>，第一行就把服务端挡掉 —— 见类注释第 7 节。</p>
     */
    public static void onPlayerTick(Player player)
    {
        if (!isEnabled())
        {
            return;
        }

        if (player.level().isClientSide() == false)
        {
            return;
        }

        clientTickCounter++;

        if (Minecraft.getInstance().player == null)
        {
            // 还没进世界（或正在切世界）：不动任何状态，等世界稳定。
            return;
        }

        pruneState(player.level());

        // 翼尖采样缓存的过期清理：与上面的 pruneState 同一个 200 刻的节奏，
        // 不额外加注入点（见 ElytraWingPoints.prune 的注释）。
        ElytraWingPoints.prune();

        LaneStates lanes = STATE.get(player);

        if (lanes == null)
        {
            if (STATE.size() >= MAX_TRACKED_PLAYERS)
            {
                return;
            }

            lanes = new LaneStates();
            STATE.put(player, lanes);
        }

        // 前两项是「是否该画」的判定，不满足就清掉历史点
        // （这样停下来再飞不会从很久以前的位置连一条直线过来）。
        if (targets(player) == false || lanes.record(player) == false)
        {
            lanes.clear();
            return;
        }

        lanes.ticksSinceSpawn++;

        if (lanes.ticksSinceSpawn < getSegmentIntervalTicks())
        {
            return;
        }

        lanes.ticksSinceSpawn = 0;
        spawnSegment(player, lanes);
    }

    /**
     * 一个玩家在一次「记录」上是否应该留下拖尾痕迹。
     *
     * <p>条件是：活着 && 不是旁观 && 胸甲槽里是鞘翅 &&
     * （{@link #isGlideOnly()} 时还要求正在滑翔）。</p>
     *
     * <p>鞘翅判定用 {@code ItemStack.is(Items.ELYTRA)} —— 只看物品，
     * <b>不看附魔、不看耐久</b>（本实现按需求改成配置选色，所以这里只认物品）。</p>
     */
    static boolean qualifies(Player player)
    {
        if (player.isAlive() == false || player.isSpectator())
        {
            return false;
        }

        if (isGlideOnly() && player.isFallFlying() == false)
        {
            return false;
        }

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        return chest.isEmpty() == false && chest.is(Items.ELYTRA);
    }

    /**
     * 撒出<b>两条</b>拖尾（左、右各一条，曲线 + 宽度 + 颜色 + 存活时间全部在这一处合成）。
     *
     * <p>颜色与粒子参数两条共用；位置直接取两条线<b>各自的历史点</b> ——
     * 那三个点在 {@link LaneStates#record} 推进时就由
     * {@link WingTrailParticles#laneOffsets(Player)} 加上了「该侧的左右/纵向/向后偏移」，
     * 存的就是世界坐标。<b>不要再在这里加一次偏移</b>：2026-10-16 之前正是多加了这一次，
     * 让每个偏移量生效两遍（纵向 {@code 2 × 0.875 = 1.75} 格向下、左右间距变成文档所写
     * "两倍"的四倍），是本轮"位置偏低"的第二个根因。</p>
     *
     * <p><b>粒子数在这里摊分</b>：{@link #getSegmentsTotal()} 是"左右两条合计"的
     * 总预算，先除以 {@link #LANE_COUNT} 得到每条线的预算，再交给
     * {@link WingTrailParticles#spawnTrail}（它还会在这条线内部按宽度摊到各条平行曲线上）。
     * 所以"两条"不会让总量翻倍，配置里的数字就是真正撒出去的规模。</p>
     */
    private static void spawnSegment(Player player, LaneStates lanes)
    {
        Vec3 velocity = player.getDeltaMovement();

        int color = resolveColor(player, velocity);
        int lifetime = getLifetimeTicks();
        int segmentsPerLane = getSegmentsPerLane();
        double spread = getSpreadRadius();
        double width = getWidth();

        // C-2（2026-10-17）：CONTOUR 风格不走粒子，把两条线当前段转成网格线段
        // 存进快照，渲染侧在 LevelRenderer.submitEntities 出口自绘三角带
        // （见 WingTrailContour 类注释）。发射点直接复用历史点 —— 那三个点
        // 在 LaneStates.record 推进时已含 C-1 翼尖采样或常量偏移回退，
        // 回退语义一并继承，不需要第二套采样通路。
        if (getStyle() == ConfigEnums.WingTrailStyle.CONTOUR)
        {
            submitContourSegment(player, lanes, color, lifetime);
            return;
        }

        // D-1（2026-10-17）：风格切走（CONTOUR → RIBBON / PUFF）时立刻清掉累积的
        // 三角带快照，否则会有一截最多「存活时间」长的幽灵丝带继续飘在身后。
        if (WingTrailContour.hasSnapshots())
        {
            WingTrailContour.clearAll();
        }

        for (int lane = 0; lane < LANE_COUNT; lane++)
        {
            TrailState state = lanes.lane(lane);

            WingTrailParticles.spawnTrail(
                    player.level(),
                    state.at(2),   // 最老点（已含该侧偏移）
                    state.at(1),   // 次老点（已含该侧偏移）
                    state.current, // 当前点（曲线终点，已含该侧偏移）
                    velocity,
                    width,
                    segmentsPerLane,
                    spread,
                    color,
                    lifetime,
                    player.getRandom());
        }
    }

    /**
     * CONTOUR 风格的记录路径：把左右两条线当前「三个历史点」的贝塞尔曲线
     * 转成网格线段存进 {@link WingTrailContour} 快照（渲染侧自绘三角带）。
     *
     * <p>颜色 / 存活时间两条线共用（与粒子路径一致）；发射点取历史点本身 ——
     * 它们在 {@link LaneStates#record} 推进时已经由 C-1 翼尖采样或常量偏移回退填好，
     * 这里<b>不再加任何偏移</b>（与粒子路径同一条纪律，见 {@link #spawnSegment} 注释）。</p>
     */
    private static void submitContourSegment(Player player, LaneStates lanes, int color, int lifetime)
    {
        Vec3[] left = new Vec3[HISTORY_SIZE];
        Vec3[] right = new Vec3[HISTORY_SIZE];

        for (int lane = 0; lane < LANE_COUNT; lane++)
        {
            TrailState state = lanes.lane(lane);
            Vec3[] target = lane == LANE_LEFT ? left : right;

            target[0] = state.at(2);   // 最老点（已含该侧偏移）
            target[1] = state.at(1);   // 次老点（已含该侧偏移）
            target[2] = state.current; // 当前点（曲线终点，已含该侧偏移）
        }

        WingTrailContour.record(player, color, lifetime, left, right);
    }

    /**
     * 当前该用哪个颜色（两条线共用）。
     *
     * <p>固定色取配置里的颜色选择器（ARGB），高 8 位 alpha 被抹掉 ——
     * 原版 {@code trail} 粒子只吃 24 位 RGB。彩虹模式按玩家自己的
     * tick 计数 + 水平速度算色相（见
     * {@link WingTrailParticles#rainbowHue}），每个玩家各自循环，
     * 互不同步。</p>
     *
     * <p>左右异色（一侧 {@code color}、另一侧 {@code colorRight}）
     * 本实现<b>不做</b>，理由见类注释第 4 节。</p>
     */
    private static int resolveColor(Player player, Vec3 velocity)
    {
        if (getColorMode() == ConfigEnums.WingTrailColorMode.RAINBOW)
        {
            double hue = WingTrailParticles.rainbowHue(player.tickCount, velocity);
            return WingTrailParticles.brighten(WingTrailParticles.rainbowRgb(hue, 0.75, 1.0));
        }

        return PersonalConfig.WingTrail.COLOR.getIntegerValue() & 0xFFFFFF;
    }

    /**
     * 清掉不在世界里的玩家状态。
     *
     * <p>每 {@value #PRUNE_INTERVAL_TICKS} tick 做一次：遍历客户端世界里
     * <b>已加载</b>的玩家名单（{@code ClientLevel.players()}），把不在里面的
     * 状态删掉。切世界时旧世界的玩家全都不在名单里，于是全被清掉。</p>
     */
    private static void pruneState(Level level)
    {
        if (clientTickCounter - lastPruneTick <= PRUNE_INTERVAL_TICKS)
        {
            return;
        }

        lastPruneTick = clientTickCounter;

        if (level instanceof ClientLevel clientLevel)
        {
            List<Player> loaded = new ArrayList<>(clientLevel.players());
            STATE.keySet().removeIf(player -> loaded.contains(player) == false);

            // C-2：CONTOUR 快照与粒子逻辑侧同一个清理节奏 —— 玩家离线 / 切世界后
            // 快照不留残；超龄快照也在这里一并清掉（渲染侧只负责"不画超龄段"）。
            Set<Integer> loadedIds = new HashSet<>(loaded.size());
            for (Player player : loaded)
            {
                loadedIds.add(player.getId());
            }
            // D-1：快照段龄现在按「世界游戏刻」计（见 WingTrailContour 类注释），
            // 清理也要用同一个时间基准，不能再用下面那个按玩家 tick 自增的计数。
            WingTrailContour.prune(loadedIds, clientLevel.getGameTime());
        }
        else
        {
            // 理论上到不了（服务端在上面就被挡掉了），真到了就整体清空，
            // 宁可少画一帧也不要让状态表无限增长。
            STATE.clear();
        }
    }

    /** 调试 / 自检用：当前跟踪了多少个玩家。 */
    public static int trackedCount()
    {
        return STATE.size();
    }

    /**
     * 一个玩家<b>左右两条</b>线的状态包。
     *
     * <p>{@link #record} 把"是否该画"的判定（{@link #qualifies}）做<b>一次</b>，
     * 然后按左右各自算锚点、各自推历史点 —— 判定与几何分开，
     * 免得两条线因为浮点差异走出不同的"该不该画"结论。</p>
     *
     * <p>{@link #ticksSinceSpawn} 是<b>两只翅膀共用</b>的：两条线必须同 tick 撒粒子，
     * 否则一左一右会错开一个段间隔，看起来像两条不同步的虫子。</p>
     */
    private static final class LaneStates
    {
        /** 左（index 0）、右（index 1）两条线各自的历史点。 */
        private final TrailState[] lanes;

        /** 距上一次撒粒子的 tick 数（两条共用）。 */
        private int ticksSinceSpawn;

        private LaneStates()
        {
            // 构造期不读任何配置：两条线的历史点容量与几何完全对称，
            // 每 tick 的实际偏移量（随 yaw 变化、按"左右间距"常量 LANE_SPACING 缩放）
            // 在 record / spawnSegment 里重算。
            this.lanes = new TrailState[LANE_COUNT];

            for (int lane = 0; lane < LANE_COUNT; lane++)
            {
                this.lanes[lane] = new TrailState();
            }
        }

        private TrailState lane(int index)
        {
            return this.lanes[Math.max(0, Math.min(LANE_COUNT - 1, index))];
        }

        /**
         * 判定 + 给<b>两条</b>线各记一个点。
         *
         * <p><b>发射点从哪来（2026-10-17 C-1）</b>：先问一次翼尖采样，
         * 然后二选一 —— 见下面两个分支的注释。</p>
         *
         * @return true = 两条线都记上了、可以撒粒子；false = 不该画（调用方会 {@link #clear()}）
         */
        private boolean record(Player player)
        {
            if (qualifies(player) == false)
            {
                return false;
            }

            // 每 tick 只查一次采样表：同一个 tick 内的两个 lane 必须用同一份样本
            // （分开查两次万一中间有帧推进，两条会来自不同帧）。
            // 子设置关闭时连查都不查，wingTips 直接是 null ⇒ 走下面的常量偏移分支。
            Vec3[] wingTips = isFollowWingTip()
                    ? ElytraWingPoints.lookup(player.getId())
                    : null;

            if (wingTips != null && wingTips.length >= LANE_COUNT
                    && wingTips[LANE_LEFT] != null && wingTips[LANE_RIGHT] != null)
            {
                // ---- 新路径：真实翼尖。采样已经是世界坐标，直接当锚点，
                //      不再叠加 player.position()、也不再叠任何偏移。 ----
                this.lanes[LANE_LEFT].push(wingTips[LANE_LEFT]);
                this.lanes[LANE_RIGHT].push(wingTips[LANE_RIGHT]);

                return true;
            }

            // ---- 回退路径：与改动前等价。下面这两行是改动前 record() 里
            //      原封不动的两条语句（同一份 laneOffsets → 同一次位置相加），
            //      常量值也一个都没动（LANE_SPACING / LANE_WIDTH / HEIGHT_OFFSET
            //      仍是 2026-10-17 用户「定格」的那三个数）。 ----
            Vec3[] offsets = WingTrailParticles.laneOffsets(player);

            for (int lane = 0; lane < LANE_COUNT; lane++)
            {
                this.lanes[lane].push(player.position().add(offsets[lane]));
            }

            return true;
        }

        /**
         * 丢掉两条线的全部历史点（停止拖尾时调用，避免下次起飞连出一条长直线）。
         *
         * <p>同时把 {@link #ticksSinceSpawn} 归零：重新起飞时两条线从
         * "第一个段间隔"重新开始计时，不会因为旧计数导致立刻撒一段。</p>
         */
        private void clear()
        {
            for (int lane = 0; lane < LANE_COUNT; lane++)
            {
                this.lanes[lane].clear();
            }

            // 段间隔计时也要归零：不归零的话，"停下来时正好累加到 19（间隔 20）"
            // 会让重新起飞后的第 1 个 tick 就立刻撒一段，两条线在起点处各多出一小截。
            this.ticksSinceSpawn = 0;
        }
    }

    /**
     * 一条线自己的拖尾状态：最近 {@value #HISTORY_SIZE} 个记录点。
     *
     * <p>用定长数组当环形缓冲：{@link #push} 前先整体后移一位、把新的写进 index 0。
     * 只有 3 个元素，直接搬数组比维护 head/tail 下标更不容易写错。</p>
     *
     * <p>形参在 {@link #push} 时就已经是<b>该侧的</b>世界坐标
     * （{@code position + 该侧偏移}），所以本类不需要知道自己是左还是右。</p>
     */
    private static final class TrailState
    {
        /** 记录点，index 0 最新，index 1 次之，index 2 最老。 */
        private final Vec3[] history = new Vec3[HISTORY_SIZE];

        /** 记录历史点的次数（上限 {@value #HISTORY_SIZE}）。用它判断"前两个点还不够老"。 */
        private int pushed;

        private Vec3 current = Vec3.ZERO;

        /** 把一个新点推进历史（index 0 最新）。 */
        private void push(Vec3 position)
        {
            for (int i = HISTORY_SIZE - 1; i > 0; i--)
            {
                history[i] = history[i - 1];
            }

            history[0] = position;
            current = position;

            if (pushed < HISTORY_SIZE)
            {
                pushed++;
            }
        }

        /**
         * 取第 {@code index} 个历史点（0 = 最新）。
         *
         * <p>历史还没攒够时（刚起飞）用已有数据外推：可用下标的上限是
         * {@code pushed - 1}（已推进过 {@code pushed} 个点），被 {@link #push}
         * 搬到的槽位一定已被写过，所以读到的<b>不是 null</b>。
         * 于是 {@code at(1)} / {@code at(2)} 在只有一个点时都返回那个点本身，
         * 启动阶段的回退（{@code p1 = p2} / {@code p0 = p1}）等价 ——
         * 二次贝塞尔在三点重合时退化成原地一个点，不会拉出怪异曲线。</p>
         *
         * <p>{@code pushed == 0}（本帧还没记录过）也走同一条路：返回 {@code current}
         * （初始 {@code Vec3.ZERO}），不会读出 null 来。</p>
         *
         * <p>注意这个回退对<b>两条线</b>仍然有效：{@link LaneStates#record}
         * 保证两条线的 {@code pushed} 完全同步（同一个 tick 各推一次），
         * 所以不会出现一条已经能让曲线成形、另一条还在 {@code ZERO} 的情况。</p>
         */
        private Vec3 at(int index)
        {
            int available = Math.max(0, pushed - 1);
            int actual = Math.min(index, available);

            Vec3 value = history[actual];
            return value != null ? value : current;
        }

        /** 丢掉全部历史点。 */
        private void clear()
        {
            for (int i = 0; i < HISTORY_SIZE; i++)
            {
                history[i] = null;
            }

            pushed = 0;
        }
    }
}
