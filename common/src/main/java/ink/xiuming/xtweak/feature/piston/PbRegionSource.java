package ink.xiuming.xtweak.feature.piston;

/**
 * 可选模组选区读取器的<b>隔离接口</b>。
 *
 * <h2>为什么需要这个接口</h2>
 *
 * <p>MiniHUD / Litematica 是编译期依赖（{@code modCompileOnly}）、运行期可选。
 * 真正读数据的类（{@code PbMiniHudRegionReader} / {@code PbLitematicaRegionReader}）
 * 必须 {@code import} 对方的类，所以它们<b>只能</b>在确认模组在场之后才被加载 ——
 * 否则没装模组的玩家会在类加载期吃 {@code NoClassDefFoundError}。</p>
 *
 * <p>本接口没有任何可选模组的类型：它只引用本工程自己的 {@link PbRegions.Region}，
 * 所以随便谁加载都安全。{@link PbRegions} 只依赖本接口，
 * 具体的读取器实现由 {@link PbRegionReaders#load(String)} 用类名字符串反射加载，
 * 再把拿到的对象当成本接口来用。这样「可选模组类」与「主逻辑」之间只有一条反射桥，
 * 编译期与运行期的依赖边界都干净。</p>
 *
 * <h2>返回值约定</h2>
 *
 * <ul>
 *   <li>读取成功（哪怕选中区域里一格都没有）→ 返回一个 {@link PbRegions.Region}；
 *       空的区域由 {@link PbRegions#emptyRegion(String)} 构造，谓词恒 false。
 *       这样上游（批量队列）拿到的是「区域存在但没有目标」，
 *       会走它自己的「选区里没有白名单方块」提示，而不是误导性的「集成未接入」。</li>
 *   <li>没有可用选区（没选中形状 / 没选中投影 / 投影太大 / 读取失败）→ 返回 {@code null}，
 *       并把给玩家看的一句话写进 {@link #reason()}。</li>
 * </ul>
 */
public interface PbRegionSource
{
    /**
     * 读取当前区域的快照。
     *
     * <p>调用方保证：只在 {@link PbCompat} 确认对应模组在场之后才会加载实现类并调用本方法。
     * 实现类可以抛异常（例如对方版本变化导致的方法不匹配），
     * 调用方 {@link PbRegions} 会把异常兜成「不可用」并给出提示。</p>
     *
     * @return 区域；{@code null} = 当前没有可用选区（原因见 {@link #reason()}）
     */
    PbRegions.Region read();

    /**
     * 上一次 {@link #read()} 返回 {@code null} 的原因（给玩家看的短句）。
     *
     * @return 原因；读取成功 / 还没读过时返回 {@code null}
     */
    String reason();
}
