package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

/**
 * 「堆叠显示血量/护甲」专用的 {@code Gui} 访问器。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>本功能要<b>整体接管</b>原版 {@code Gui.renderPlayerHealth}，而原版把「护甲 / 血量 /
 * 饥饿 / 氧气」四件套的纵向布局全算在这个方法内部，并且饥饿条与氧气泡的绘制方法都是
 * {@code private}（javap 实测）：</p>
 * <pre>
 *    private void renderFood(GuiGraphics, Player, int, int);
 *    private void renderAirBubbles(GuiGraphics, Player, int, int, int);
 * </pre>
 *
 * <p>而 {@link ink.xiuming.xtweak.feature.StackedBarsRenderer} 在
 * {@code ink.xiuming.xtweak.feature} 包里 —— 既不是 {@code net.minecraft.client.gui}
 * 的子包、也不在同一个包，所以<b>没法直接调这几个 private 方法</b>。
 * 这里用 Mixin 官方的 {@code @Invoker} 把它们的可见性「打开」，在 {@code Gui} 上
 * 生成 public 桥方法，于是功能代码可以直接调用。</p>
 *
 * <p><b>本接口必须「只剩 accessor 家族成员」</b>（{@code @Accessor} / {@code @Invoker}）：
 * 靶子 {@code Gui} 是 <b>class</b>，只有被 Mixin 判成 {@code SubType.Accessor} 才允许
 * class 靶子；混入任何一个普通抽象方法都会退化成 {@code SubType.Interface}，
 * 其 {@code validateTarget} 要求靶子必须是 interface ⇒ 启动即崩
 * （{@code InvalidMixinException: @Mixin target type mismatch ... is not an interface}）。
 * 新增成员时务必带上 {@code @Accessor} / {@code @Invoker}。</p>
 *
 * <h2>为什么不用 accesswidener</h2>
 *
 * <p>本工程 common 子项目<b>没有 accesswidener</b>（{@code 元数据} 里没有
 * {@code accessWidener} 字段，写进去也超出本次可改动范围），而
 * {@code @Invoker} 是纯 Mixin 能力，注册本文件即可，不动任何构建配置。</p>
 *
 * <h2>javap 证据（1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-...jar&gt; net.minecraft.client.gui.Gui
 *   → public class net.minecraft.client.gui.Gui { ... }        // ← class，不是 interface
 *   private void renderFood(net.minecraft.client.gui.GuiGraphics, net.minecraft.world.entity.player.Player, int, int);
 *   private void renderAirBubbles(net.minecraft.client.gui.GuiGraphics, net.minecraft.world.entity.player.Player, int, int, int);
 * </pre>
 *
 * <p>两个名字在 {@code Gui} 里各只出现一次（声明各 1 处、调用点各 1 处，都在
 * {@code renderPlayerHealth} 内部：Gui.txt:402 与 Gui.txt:426），所以 {@code @Invoker}
 * 的 {@code method = "renderFood"} / {@code method = "renderAirBubbles"} 不会撞多候选。
 * 描述符按工程硬约束写成<b>不含 {@code @At(target=...)} 字符串</b>的形式 ——
 * 本文件一个 {@code @At} 都没有。</p>
 */
@Mixin(Gui.class)
public interface StackedBarsGuiAccessor
{
    /**
     * 打开 {@code Gui.renderFood}。
     *
     * <p>原版 {@code renderPlayerHealth} 在 {@code getVehicleMaxHearts(vehicle) == 0} 时
     * 于血量基线处调它（javap {@code Gui.txt:386-412}），随后把「下一行的基线」再减 10。</p>
     */
    @Invoker("renderFood")
    void xtweak$invokeRenderFood(GuiGraphics guiGraphics, Player player, int baseY, int rightX);

    /**
     * 打开 {@code Gui.renderAirBubbles}。
     *
     * <p>原版在饥饿条之后调它（javap {@code Gui.txt:426}），y 参数是「护甲基线再扣掉载具血量行数」。</p>
     */
    @Invoker("renderAirBubbles")
    void xtweak$invokeRenderAirBubbles(GuiGraphics guiGraphics, Player player, int vehicleHearts, int baseY, int rightX);

    /**
     * 把原版 {@code Gui.renderArmor} 那一次绘制<b>调起来</b> ——
     * 专供「检测到该功能时让位」这一条路径
     * （见 {@code StackedBarsRenderer.细节护甲条()} 的javap 实测实证）。
     *
     * <h2>目标是 private static，所以访问器也必须是 static {@code @Invoker}</h2>
     *
     * <p>javap {@code Gui.txt:2481}：
     * {@code private static void renderArmor(GuiGraphics, Player, int, int, int, int)} ——
     * {@code @Invoker} 对静态目标要求访问器方法<b>同样声明为 {@code static}</b>，否则
     * Mixin 会在 APPLY 阶段报静态性不匹配。而 Java 接口里不允许
     * {@code static abstract} 方法，所以这里按 Mixin 官方写法
     * （Fabric Wiki「Invoker for static methods」：{@code static void invokeX(...) { throw new AssertionError(); }}）
     * 给一个占位方法体 —— 它在 APPLY 阶段被替换成对目标的真实调用，永不执行。</p>
     *
     * <p><b>必须用接口名直接调</b>：{@code StackedBarsGuiAccessor.xtweak$invokeRenderArmor(...)}。
     * 接口的静态方法不被实现类继承，写成 {@code gui.xtweak$invokeRenderArmor(...)} 既编译不过、
     * 语义上也不成立（见 {@link ink.xiuming.xtweak.feature.StackedBarsRenderer#renderHealthBar}）。</p>
     *
     * <p><b>为什么必须是 {@code @Invoker} 而不能留普通抽象方法</b>：本接口的
     * {@code @Mixin} 靶子是 {@code net.minecraft.client.gui.Gui}（<b>class</b>）。
     * Mixin 只有在「接口 mixin 的成员全部是 accessor 家族注解」时才把它判成
     * {@code SubType.Accessor}（允许 class 靶子）；一旦掺入普通抽象方法就退化成
     * {@code SubType.Interface}，而它的 {@code validateTarget} 要求靶子必须是 interface
     * ⇒ 启动即崩（本次崩溃的根因）。</p>
     *
     * <h2>参数就是原版那 6 个</h2>
     *
     * <p>调用点是原版 {@code renderPlayerHealth} 里唯一的一处（{@code Gui.txt:335}），
     * 实参原文是 {@code (guiGraphics, player, i10 = 血量基线 k, i13 = rows, i14 = 行距, i8 = 左起 x)}。
     * 本模组传的 {@code rows} 是<b>自己算的总行数</b>（{@code totalRows}）、
     * {@code rowSpacing} 是 {@code ROW_SPACING}，于是挂在它 {@code RETURN} 上的
     * 该功能会把护甲条画在<b>我们堆叠布局的护甲基线上</b>（两边算式相同）。</p>
     */
    @Invoker("renderArmor")
    static void xtweak$invokeRenderArmor(GuiGraphics guiGraphics, Player player, int healthY, int rows, int rowSpacing,
            int leftX)
    {
        throw new AssertionError("X-Tweak: @Invoker 未被应用 —— StackedBarsGuiAccessor.xtweak$invokeRenderArmor");
    }
}
