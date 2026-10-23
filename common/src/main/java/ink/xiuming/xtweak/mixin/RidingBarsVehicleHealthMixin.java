package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ink.xiuming.xtweak.feature.RidingBarsKeeper;
import net.minecraft.client.gui.Gui;

/**
 * 骑乘数值条（问题 A）：把<b>载具心形整体向上让出一行</b>，好让
 * {@link RidingBarsGuiMixin} 补画的玩家饥饿条有位置。
 *
 * <h2>为什么必须新开一个 mixin（根因：画的位置和我们以为的不是同一处）</h2>
 *
 * <p>上一轮推断「载具心形在 {@code guiHeight - 49}，与饥饿条的 {@code guiHeight - 39}
 * 差 10 像素、不重叠」—— <b>那个推断是错的，用户实测的重叠因此发生</b>。
 * 用 {@code javap -p -c net.minecraft.client.gui.Gui} 复核后，1.21.11 的真实调用链是：</p>
 *
 * <pre>
 * Gui.renderHotbarAndDecorations(GuiGraphics, DeltaTracker)（Gui.txt 偏移 33-53）：
 *   33-43: gameMode.canHurtPlayer() / ifeq ...      // 创造 / 旁观不画血量
 *   48: invokevirtual Gui.renderPlayerHealth(GuiGraphics)      // 血量 / 饥饿 / 氧气
 *   53: invokevirtual Gui.renderVehicleHealth(GuiGraphics)     // ← 载具心形其实在这里
 *   （该方法的唯一 return 在偏移 227；{@code Gui.render} 只是在偏移 43-46 调它）
 * </pre>
 *
 * <p>也就是说载具心形<b>并不</b>在 {@code renderAirBubbles} 里画
 * （{@code renderAirBubbles} 只画氧气泡；它多收的那个 {@code int} 参数是
 * {@code getVehicleMaxHearts} 的值，仅用于把氧气泡往上让出载具心形占的行）。
 * 载具心形是 {@code renderHotbarAndDecorations} 里紧跟着 {@code renderPlayerHealth}
 * 的那个独立方法画的，本身算的基线是：</p>
 *
 * <pre>
 * Gui.renderVehicleHealth(GuiGraphics)（Gui.txt:3077-3187）
 *    43: aload_1 / 44: invokevirtual GuiGraphics.guiHeight:()I
 *    47: bipush 39 / 49: isub / 50: istore 5      // ← k5 = guiHeight - 39（与饥饿条同一行！）
 *    52: aload_1 / 53: invokevirtual GuiGraphics.guiWidth:()I
 *    56: iconst_2 / 57: idiv / 58: bipush 91 / 60: iadd / 61: istore 6   // k6 = guiWidth/2 + 91
 *    63: iload 5 / 65: istore 7                  // k7 = 行基线
 *   117: iload 11 / 119: iload 7                 // blitSprite(..., x, y=k7, 9, 9)
 *   198: iinc 7, -10                             // 下一行向上 10 像素
 * </pre>
 *
 * <p>而饥饿条（{@code Gui.renderFood}，Gui.txt:2971-3075）的每个贴图是
 * {@code blitSprite(..., iload 12 = baseY - 9 - i*8, iload 8 = baseY, 9, 9)}，
 * baseY 又由 {@code renderPlayerHealth} 偏移 211-218 算成 {@code guiHeight - 39}
 * （偏移 279-284 的 {@code k15 = k10 - 10} 只用于氧气泡，<b>不</b>参与饥饿条）。
 * 所以两者本来是<b>同一个 y 基线、同一个 x 右端、同为 9×9 贴图</b>：
 * 载具心形在 {@code [guiHeight-48, guiHeight-39]}，饥饿条恰好在同一个矩形里 —— 这就是重叠。</p>
 *
 * <h2>修法（本 mixin 做的唯一一件事：让载具心形整体上移一行）</h2>
 *
 * <p>在 {@code renderVehicleHealth} 里把那个<b>行基线</b>局部变量（{@code istore 5}
 * 写入的值，全方法只此一处 STORE，见上面偏移 50）减 10，于是：</p>
 * <ul>
 *   <li>载具心形从 {@code guiHeight - 39} 上移到 {@code guiHeight - 49}
 *       （玩家饥饿条仍然画在原版位置 {@code guiHeight - 39}）；</li>
 *   <li>多行载具（{@code getVehicleMaxHearts} &gt; 20）跟着整体上移，
 *       行距仍是原版的 10 像素（{@code iinc 7, -10} 不动）；</li>
 *   <li>氧气泡通过 {@code renderAirBubbles} 的第一个 {@code int} 参数<b>加</b> 10
 *       （{@code getAirBubbleYLine(vehicleHearts, baseY)} 里
 *       {@code ceil(vehicleHearts/10)-1} 行 × 10 像素，所以 +10 正好多上移一行），
 *       于是气泡始终在「上移后的载具心形」上方一行，不会压住心形、也不会落进饥饿条那一行。
 *       这一处改在 {@link RidingBarsGuiMixin} 的 {@code @ModifyVariable} 里（同一文件族）。</li>
 * </ul>
 *
 * <p><b>只在本功能真的要画那一行饥饿条时才动手</b>：
 * {@link RidingBarsKeeper#useReservedFoodRow(boolean)} 与
 * {@link RidingBarsGuiMixin} 补画饥饿条用的是<b>同一个判定</b>
 * （总开关 + 饥饿条子开关 + 骑乘 + 载具自身血量非 0），所以：</p>
 * <ul>
 *   <li>开关关掉时本方法原样返回 {@code baseY}，<b>一个字节都不改</b>；</li>
 *   <li>没骑乘 / 载具没血量的路径也原样返回，与原版相同；</li>
 *   <li>不会出现「心形上移了但饥饿条没画」或者「饥饿条画了但心形没上移」这两种半开状态。</li>
 * </ul>
 *
 * <p>本文件<b>没有任何</b> {@code @At(target = "Lnet/minecraft/...")} 字符串（硬约束 5），
 * 只使用 {@code @At("STORE")}；目标类是 {@code class} 而不是 interface（硬约束 3）；
 * {@code @ModifyVariable} 的回调返回 {@code int}（目标不是 void，但改的是局部变量，
 * 所以按 Mixin 约定返回与局部变量同类型的值 —— 这里不存在
 * {@code CallbackInfoReturnable} 与 {@code CallbackInfo} 写反的机会，硬约束 2）。</p>
 *
 * <p>{@code getPlayerVehicleWithHealth} / {@code getVehicleMaxHearts} 是
 * {@code private} 方法，Mixin 允许 {@code @Shadow} 私有方法（与
 * {@link RidingBarsGuiMixin} 里同名影子一致）；名字在 {@code Gui} 里各只出现一次。</p>
 */
@Mixin(Gui.class)
public abstract class RidingBarsVehicleHealthMixin
{
    /** 原版 {@code Gui.getPlayerVehicleWithHealth()}（javap：{@code private LivingEntity getPlayerVehicleWithHealth();}）。 */
    @Shadow
    private net.minecraft.world.entity.LivingEntity getPlayerVehicleWithHealth()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /** 原版 {@code Gui.getVehicleMaxHearts(LivingEntity)}（javap：{@code private int getVehicleMaxHearts(LivingEntity);}）。 */
    @Shadow
    private int getVehicleMaxHearts(net.minecraft.world.entity.LivingEntity vehicle)
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /**
     * 载具心形的行基线上移一行（10 像素）。
     *
     * <p><b>为什么必须写 {@code ordinal = 0}</b>（硬约束第 4 条：写 {@code @At} 前先数出现次数）——
     * {@code renderVehicleHealth} 里 {@code @At("STORE")} 能命中的 {@code int}
     * 局部变量不止一个，按出现顺序是：</p>
     * <pre>
     * 偏移   15:  istore_3     // 载具心形数 getVehicleMaxHearts(...)  → ordinal 0
     * 偏移   30:  istore 4     // 载具当前血量 ceil(getHealth())       → ordinal 1
     * 偏移   50:  istore 5     // 行基线 guiHeight - 39                → ordinal 2  ← 本注入点
     * 偏移   61:  istore 6     // 右端 x  guiWidth / 2 + 91            → ordinal 3
     * 偏移   65:  istore 7     // 行起点 y（= k5）                     → ordinal 4
     * 偏移   80:  istore 9     // 本行最多画几颗心 Math.min(k3, 10)     → ordinal 5
     * 偏移   88:  istore 10    // 行内第几颗心（循环变量，初值 0）      → ordinal 6
     * 偏移  108:  istore 11    // 心形贴图 x                           → ordinal 7
     * </pre>
     * <p>所以基线那个 {@code istore 5} 是<b>第 3 个</b> int STORE ⇒ {@code ordinal = 2}。
     * 不写 ordinal 会命中 8 个候选，{@code defaultRequire = 1} 下启动即抛
     * {@code InvalidInjectionException}。</p>
     *
     * @param baseY 原版算出的 {@code guiHeight - 39}
     * @return 要画载具心形的那一行（本功能生效时上移 10 像素）
     */
    @ModifyVariable(method = "renderVehicleHealth(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At("STORE"), ordinal = 2)
    private int xtweak$ridingBarsLiftVehicleHearts(int baseY)
    {
        if (RidingBarsKeeper.useReservedFoodRow(this.xtweak$vehicleHasHearts()) == false)
        {
            return baseY;
        }

        // 用户口径（2026-10-23）：
        //   有水（正在耗氧 ⇒ 氧气条会显示）⇒ 载具血条放<b>第三行</b>（饥饿→氧气→载具），上移 2 行；
        //   没水（氧气满/不显示）          ⇒ 载具血条放<b>第二行</b>（饥饿→载具），上移 1 行。
        // 这样载具血条与氧气条永不重叠。
        boolean hasAir = this.xtweak$playerConsumingAir();

        return baseY - (hasAir ? 20 : 10);
    }

    /**
     * 玩家此刻是否在消耗氧气（⇒ 氧气条会显示）。
     *
     * <p>判据与 {@code StackedBarsRenderer.vehicleBarY} 保持一致：
     * {@code getAirSupply() < getMaxAirSupply()}。</p>
     */
    private boolean xtweak$playerConsumingAir()
    {
        var player = net.minecraft.client.Minecraft.getInstance().player;

        return player != null && player.getAirSupply() < player.getMaxAirSupply();
    }

    /** 「骑乘且载具自己也显示血量」—— 与饥饿条补画使用的是同一个判定（见类注释）。 */
    private boolean xtweak$vehicleHasHearts()
    {
        net.minecraft.world.entity.LivingEntity vehicle = this.getPlayerVehicleWithHealth();

        return vehicle != null && this.getVehicleMaxHearts(vehicle) != 0;
    }
}
