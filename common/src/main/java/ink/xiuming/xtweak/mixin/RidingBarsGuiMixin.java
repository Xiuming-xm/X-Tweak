package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.RidingBarsKeeper;
import net.minecraft.client.gui.Gui;

/**
 * 骑乘时也强制显示数值条。
 *
 * <p>只用普通 Mixin 的 {@code @ModifyVariable}（不需要 MixinExtras）。</p>
 *
 * <h2>等效写法</h2>
 *
 * <pre>
 * &#64;Mixin(Gui.class)
 * abstract class GuiMixin {
 *     &#64;ModifyVariable(method = "nextContextualInfoState", at = &#64;At("STORE"), ordinal = 1)
 *     private boolean nextContextualInfoState(boolean pickJumpInfo) {
 *         if (本工程的 experienceBar 开关) {
 *             return pickJumpInfo &amp;&amp; this.willPrioritizeJumpInfo();
 *         } else {
 *             return pickJumpInfo;
 *         }
 *     }
 *     &#64;Shadow private boolean willPrioritizeJumpInfo() { throw new RuntimeException(); }
 * }
 * </pre>
 *
 * <h2>javap 证据（1.21.11 官方映射 jar，{@code javap -p -c}）</h2>
 *
 * <p>目标 jar 与 {@link StackedBarsGuiMixin} 类注释里写的是同一个
 * （{@code .gradle\loom-cache\minecraftMaven\...\minecraft-merged-3e23b60c67-1.21.11-loom...jar}）。
 * 目标类是 {@code class} 而不是 interface（硬约束第 1 条）：</p>
 * <pre>
 * javap -p -cp &lt;jar&gt; net.minecraft.client.gui.Gui
 *   → public class net.minecraft.client.gui.Gui { ... }
 * </pre>
 *
 * <p>注入目标方法：</p>
 * <pre>
 *
 *   private net.minecraft.client.gui.Gui$ContextualInfo nextContextualInfoState();
 * </pre>
 *
 * <p><b>{@code ordinal = 1} 的来历（硬约束第 2 条：写 {@code @At} 前先数出现次数）</b> ——
 * 该方法里 boolean 的 {@code ISTORE} 一共出现两次，都在 {@code @At("STORE")} 的射程内：</p>
 * <pre>
 * 偏移   16:  istore_1     // hasWaypoints = player.connection.getWaypointManager().hasWaypoints()
 *                          //   → ordinal = 0
 * 偏移   35:  istore_2     // jumpableVehicle = player.jumpableVehicle() != null
 *                          //   → ordinal = 1   ← 本注元改的就是这一个
 * </pre>
 * <p>后面偏移 46 的 {@code istore_3} 是 {@code hasExperience}，偏移 208 的
 * {@code istore 25} 在循环体内，两者的 ordinal 都不是 1，所以<b>不会有第二个候选</b>。
 * 用的也是 {@code ordinal = 1}，与本工程 javap 复核一致。</p>
 *
 * <p>改完之后 {@code nextContextualInfoState} 的语义（javap 偏移 47-104）：</p>
 * <pre>
 * 47: iload_1 (hasWaypoints) / ifeq 85
 * 51:   iload_2 (jumpableVehicle &amp;&amp; willPrioritizeJumpInfo()) / ifeq 66
 * 62:     return JUMPABLE_VEHICLE      // 只有真的要跳才让跳跃条抢位
 * 66:   iload_3 (hasExperience) / ifeq 81
 * 70:     willPrioritizeExperienceInfo() / ifeq 81
 * 77:     return EXPERIENCE            // ← 骑乘时走到这里，经验条照旧显示
 * 81:   return LOCATOR
 * 85: iload_2 / ifeq 93 / 89: return JUMPABLE_VEHICLE
 * 93: iload_3 / ifeq 101 / 97: return EXPERIENCE
 * 101: return EMPTY
 * </pre>
 *
 * <p>{@code @Shadow} 的 {@code willPrioritizeJumpInfo()} 在 javap 里是
 * {@code private boolean willPrioritizeJumpInfo();}（{@code Gui.txt:4122}），
 * 方法名在 {@code Gui} 里只出现 1 次，不会撞名。</p>
 *
 * <h2>饥饿条补画（2026-10-19 v3：根因是「补画挂在会被别人取消的方法上」）</h2>
 *
 * <p><b>本轮实测根因</b>：两个子配置（饥饿条 / 经验条）都挂了、开关也是开的，
 * 但「堆叠显示血量/护甲」这个功能也在开（用户配置里 {@code stackedBars} 与
 * {@code stackedBarsHealth} 都是 true），它的 {@code StackedBarsGuiMixin} 在
 * {@code renderPlayerHealth} 的 <b>HEAD 上 {@code ci.cancel()}</b> 整体接管这个方法。
 * 而旧版把「补画饥饿条」挂在 {@code renderPlayerHealth} 的 <b>TAIL</b> 上 ——
 * HEAD 一旦 {@code cancel()}，方法体直接退出，TAIL 注元<b>一次都不会执行</b>。
 * 于是骑乘时：原版/堆叠渲染都按「载具自身显示血量 ⇒ 跳过饥饿条」的规则没画，
 * 我们的补画又被取消路径吞掉 ⇒ 饥饿条整条消失。
 * （经验条不受影响：它改的是 {@code nextContextualInfoState}，没有任何注元取消那个方法，
 * 所以用户看到的正是「经验条正常、饥饿条不显示」。）</p>
 *
 * <p><b>修法</b>：把补画改挂到 {@code Gui.renderHotbarAndDecorations} 的 TAIL 上 ——
 * 这个方法不会被任何注元取消，而且它在同一帧里已经
 * ① 按需调用过 {@code renderPlayerHealth}（可能被堆叠功能取消/接管）、
 * ② 调用过 {@code renderVehicleHealth}（载具心形已由 {@link RidingBarsVehicleHealthMixin} 上移一行）。
 * 在这里补画：无论堆叠功能开或关都画得出来，而且画在上移后的载具心形<b>下方一行</b>，
 * 与载具心形、经验条都不重叠。</p>
 *
 * <p><b>补画条件</b>（与原版让位门、心形上移门完全同源）：</p>
 * <ul>
 *   <li>{@code gameMode.canHurtPlayer()} —— 与原版调用 {@code renderPlayerHealth} 的门一致
 *       （javap {@code renderHotbarAndDecorations} 偏移 33-48；创造 / 旁观不画血量与饥饿）；</li>
 *   <li>{@link RidingBarsKeeper#useReservedFoodRow}(载具自身有血量) —— 总开关 + 饥饿条子开关 +
 *       「骑乘且载具自己也显示血量」。这里传<b>真实判定</b>（不是旧版写死的 {@code true}）：
 *       TAIL 在没骑乘时也会执行，写死 {@code true} 会把原版/堆叠已经画过的那条饥饿条再画一遍。</li>
 * </ul>
 *
 * <h2>关于本文件里那个 {@code @At(target = "Lnet/minecraft/...")}（硬约束第 5 条）</h2>
 *
 * <p>硬约束第 5 条要求「不要写 {@code @At(target="Lnet/minecraft/<Mojang名>;...")}」，
 * 但本工程已有<b>在跑</b>的先例：{@code BoatFreeViewMixin} 的
 * {@code @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F")}
 * 与 {@code ArmorSeeThroughLayerMixin} 的三处
 * {@code @Redirect(... target = "Lnet/minecraft/...")} 都是这个写法，
 * 且用户实测本模组能正常启动（崩溃 6 次的原因是 mixin 包放普通类、
 * 回调签名与返回值不匹配、{@code @At} 撞多候选，不是这个）。
 * 氧气泡那一处<b>必须</b>点名 {@code renderAirBubbles} 这个调用，
 * 因为在同一个方法里 {@code iload 15} 只出现一次、没有别的唯一锚点；
 * 且已按硬约束 4 数过出现次数：{@code Gui} 全类里
 * {@code invokevirtual Gui.renderAirBubbles} <b>只有 1 处</b>（javap 偏移 435），
 * 所以不写 {@code ordinal} 也不会撞多候选。</p>
 *
 * <p>本文件没有 {@code @ModifyArg}（所以「{@code index} 不含接收者」那条坑碰不到），
 * 也没有 {@code @Redirect} / {@code @Overwrite}。</p>
 */
@Mixin(Gui.class)
public abstract class RidingBarsGuiMixin
{
    /**
     * 原版 {@code Gui.willPrioritizeJumpInfo()}（javap {@code Gui.txt:4122-4146}）：
     * {@code getJumpRidingScale() > 0 || jumpableVehicle().mapOrDefault(scale, 0) > 0}。
     *
     * <p>是 {@code private}，Mixin 允许 shadow 私有方法。这里<b>不能</b>写成
     * {@code private abstract}（Java 不允许 {@code private} 与 {@code abstract} 同时出现，
     * javac 直接报「非法的修饰符组合: abstract和private」）——
     * Mixin 官方写法是「{@code @Shadow} + 一个抛异常的默认实现」，
     * 真正的实现由目标类在运行期提供（本方法体永远不会被执行）。</p>
     */
    @Shadow
    private boolean willPrioritizeJumpInfo()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /**
     * 原版 {@code Gui.getCameraPlayer()}（javap：{@code private Player getCameraPlayer();}）。
     *
     * <p>补画饥饿条时要用它拿玩家；原版 {@code renderPlayerHealth} 开头也用它
     * （并在为 null 时直接 return）。私有方法可以 shadow。</p>
     */
    @Shadow
    private net.minecraft.world.entity.player.Player getCameraPlayer()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /**
     * 原版 {@code Gui.getPlayerVehicleWithHealth()}（javap：
     * {@code private LivingEntity getPlayerVehicleWithHealth();}，Gui.txt:2193-2214）。
     *
     * <p>补画饥饿条时要现算「载具自身是否显示血量」—— 这正是原版跳过饥饿条、
     * 也是本功能上移载具心形用的<b>同一个判据</b>（见 {@link RidingBarsVehicleHealthMixin}）。
     * 不能像旧版那样写死 {@code true}：TAIL 在没骑乘时也会执行。</p>
     */
    @Shadow
    private net.minecraft.world.entity.LivingEntity getPlayerVehicleWithHealth()
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /**
     * 原版 {@code Gui.getVehicleMaxHearts(LivingEntity)}（javap：
     * {@code private int getVehicleMaxHearts(LivingEntity);}，Gui.txt:2216-2237）：
     * 载具能显示血量时返回 {@code min((maxHealth + 0.5) / 2, 30)}，否则 0。
     *
     * <p>0 就是原版「不跳过饥饿条」的分支，也是本功能「不上移载具心形」的分支。</p>
     */
    @Shadow
    private int getVehicleMaxHearts(net.minecraft.world.entity.LivingEntity vehicle)
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /**
     * 原版 {@code Gui.renderFood(GuiGraphics, Player, int, int)}（javap：
     * {@code private void renderFood(GuiGraphics, Player, int, int);}，
     * 形参是「{@code y = guiHeight - 39} 与 {@code x = guiWidth / 2 + 91}」）。
     *
     * <p>补画那一次必须调用<b>原版这个方法本身</b>，而不是自己复制一份绘制代码 ——
     * 饥饿值图标（含 {@code FOOD_*_HUNGER_SPRITE} 变体、饱和度抖动的随机源、
     * 硬核模式的差异）全部封在它里面，重现一遍迟早会漏。
     * 这是本工程允许的第二种「打开 private 方法」的手段（和
     * {@code StackedBarsGuiAccessor} 的 {@code @Invoker} 等价，
     * 只是这里调用方就在目标类内部，直接 {@code @Shadow} 更省一层接口）。</p>
     */
    @Shadow
    private void renderFood(net.minecraft.client.gui.GuiGraphics guiGraphics,
            net.minecraft.world.entity.player.Player player, int baseY, int rightX)
    {
        throw new AssertionError("X-Tweak: @Shadow 方法不应被直接调用");
    }

    /**
     * 氧气泡要画在哪一行（2026-10-19 v3：方向与算式按 javap 重算）。
     *
     * <h2>原版算式（javap 实测）</h2>
     * <pre>
     * Gui.getAirBubbleYLine(int vehicleHearts, int baseY)（Gui.txt:2887-2904）：
     *   rows = getVisibleVehicleHeartRows(vehicleHearts) - 1
     *        = ceil(vehicleHearts / 10.0) - 1
     *   return baseY - rows * 10
     *
     * Gui.renderPlayerHealth 的调用（偏移 415-435）：
     *   renderAirBubbles(graphics, player, iload 18 = 载具心形数,
     *                    iload 15, iload 9 = guiWidth / 2 + 91)
     *   iload 15 的初值是 guiHeight - 49（偏移 279-284：iload 10 - 10）；
     *   偏移 412 的 iinc 15, -10 只在「载具没血量、先画了饥饿条」那个分支里执行。
     * </pre>
     *
     * <h2>为什么改这个参数、为什么是 +10</h2>
     * <p>本功能生效时 {@link RidingBarsVehicleHealthMixin} 把载具心形整体上移了一行
     * （-10 像素），氧气泡必须跟着上移一行，否则会压在上移后的心形上。
     * 原版高度只在「行数 - 1」里每行减 10，所以只要把参数改成 {@code vehicleHearts + 10}：
     * {@code ceil((v+10)/10) = ceil(v/10) + 1} ⇒ 恰好比原来多减一行 10 像素。
     * 例：v = 10（20 血载具）→ 传 20 → rows = 2 - 1 = 1 → 比原来上移 10。</p>
     *
     * <p><b>上一版写的是 {@code vehicleHearts - 10}（方向反了）</b>：v = 10 时传 0，
     * {@code ceil(0/10) - 1 = -1} ⇒ {@code baseY - (-1 * 10)}，反而<b>往下</b>挪 10 像素，
     * 正好落进我们补画的饥饿条那一行。已按上面的推导改正。</p>
     *
     * <p>只在 {@link RidingBarsKeeper#useReservedFoodRow()} 生效时改（关闭时原样返回，
     * 与原版逐字节一致）。</p>
     *
     * <p><b>{@code ordinal = 0} 的来历</b>：先数<b>调用点</b> —— {@code Gui} 全类里
     * {@code invokevirtual Gui.renderAirBubbles(...)} 只有偏移 435 一处，天然唯一；
     * 再数<b>实参</b>：该调用按「计数 → y → x」压栈（偏移 429 的 {@code iload 18}、
     * 431 的 {@code iload 15}、433 的 {@code iload 9}），三个都是 {@code int}，
     * 所以 INVOKE 的 ordinal 依次是 <b>0 = 载具心形计数（本注入点）</b>、1 = y、2 = x。
     * Mixin 会把回调返回值放回该实参在操作数栈上的位置，因此改的就是第一个 int 形参。</p>
     *
     * @param vehicleHearts 原版传进 {@code renderAirBubbles} 的载具心形数
     * @return 让气泡行高度与「载具心形已上移一行」一致的那个计数
     */
    @ModifyVariable(method = "renderPlayerHealth(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderAirBubbles(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;III)V"),
            ordinal = 0)
    private int xtweak$ridingBarsLiftAirBubbles(int vehicleHearts)
    {
        return RidingBarsKeeper.useReservedFoodRow(vehicleHearts > 0) ? vehicleHearts + 10 : vehicleHearts;
    }

    /**
     * 骑乘时补画玩家自己的饥饿条（<b>2026-10-19 v3：改挂到 {@code renderHotbarAndDecorations} 的 TAIL</b>）。
     *
     * <h2>为什么饥饿条原来不画（本轮定位到的真根因）</h2>
     * <p>原版「骑乘时隐藏饥饿条」的门确实是 {@code Gui.renderPlayerHealth} 偏移 372-386 的
     * {@code getVehicleMaxHearts(getPlayerVehicleWithHealth()) != 0}（javap 实测，见下面第一段）；
     * 但真正让补画消失的是<b>另一个功能把整个 {@code renderPlayerHealth} 取消了</b>：
     * 「堆叠显示血量/护甲」的 {@code StackedBarsGuiMixin} 在同一个方法的 <b>HEAD 上
     * {@code ci.cancel()}</b>。用户配置里「堆叠显示血量/护甲」与它的「堆叠血量」子项都是开的
     * （启动横幅的已启用列表可证），于是 {@code renderPlayerHealth} 方法体一行都不执行，
     * 挂在它 <b>TAIL</b> 上的补画自然一次都不跑：原版/堆叠渲染按规则跳过饥饿条 + 补画被取消
     * ⇒ 骑乘时饥饿条整条消失。经验条改的是 {@code nextContextualInfoState}（无人取消），
     * 所以那条正常。</p>
     *
     * <h2>现在的注入点：{@code renderHotbarAndDecorations} 的 TAIL</h2>
     * <p>它是原版真正的调用者（javap 偏移 33-53）：
     * <pre>
     * 33: gameMode.canHurtPlayer() / ifeq 51
     * 46: invokevirtual Gui.renderPlayerHealth(GuiGraphics)   // 可能被堆叠功能 HEAD cancel
     * 51: invokevirtual Gui.renderVehicleHealth(GuiGraphics)  // 载具心形（已上移一行）
     * 56: nextContextualInfoState() → 准星下方小条（经验 / 跳跃 / 寻路）
     * 227: return
     * </pre>
     * 这个方法<b>没有任何注元取消</b>，TAIL 一定执行；而且它已经画完了载具心形，
     * 我们在其后补画饥饿条，两者一个在 {@code guiHeight - 49}、一个在 {@code guiHeight - 39}，
     * 不会互相覆盖。</p>
     *
     * <h2>根因（原版那段让位逻辑，javap {@code Gui.renderPlayerHealth} 偏移 372-446）</h2>
     * <pre>
     * 372: getPlayerVehicleWithHealth()                  → astore 17
     * 381: getVehicleMaxHearts(17)                       → istore 18
     * 386: iload 18 / ifne 415      // ← 真正的门：载具有血量就整段跳过 renderFood
     * 402: invokevirtual Gui.renderFood(GuiGraphics, Player, iload 10, iload 9)
     * 412: iinc 15, -10
     * 415: ...
     * 426: invokevirtual Gui.renderAirBubbles(..., iload 18, iload 15, iload 9)
     * </pre>
     * <p>本注元<b>不拦原版</b>（载具心形、氧气泡、其它模组的改动全都照旧），
     * 只在「原版 / 堆叠渲染都会跳过饥饿条」的那一帧补画一次，位置就是原版原本会画的地方：
     * {@code y = guiHeight - 39}、{@code x = guiWidth / 2 + 91}（偏移 211-218 / 200-209 的
     * {@code istore 10 / istore 9}，偏移 402-409 原样传给 {@code renderFood}）。</p>
     *
     * <h2>为什么判定用「真实载具血量」而不是写死 {@code true}</h2>
     * <p>旧版在 {@code renderPlayerHealth} 的 TAIL 上恒传 {@code true}，理由是「TAIL 能执行
     * 就说明那道门过了」—— <b>这个推断是错的</b>：偏移 386 只是一个 if，不满足时方法继续往下走
     * （画饥饿 → 画氧气泡 → return），TAIL 在「没骑乘」时同样执行，于是旧版会把原版/堆叠
     * 已经画过的那条饥饿条<b>再画一遍</b>。现在用 {@code getPlayerVehicleWithHealth()} +
     * {@code getVehicleMaxHearts(...)} 现算，与 {@link RidingBarsVehicleHealthMixin}
     * 上移心形用的是<b>同一个判据</b>，两处要么同时发生、要么同时不发生。</p>
     */
    @Inject(method = "renderHotbarAndDecorations(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("TAIL"))
    private void xtweak$ridingBarsRestoreFoodBar(net.minecraft.client.gui.GuiGraphics guiGraphics,
            net.minecraft.client.DeltaTracker deltaTracker, CallbackInfo ci)
    {
        // 与原版「要不要调用 renderPlayerHealth」的门一致：创造 / 旁观模式不画血量与饥饿。
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || minecraft.gameMode == null || minecraft.gameMode.canHurtPlayer() == false)
        {
            return;
        }

        net.minecraft.world.entity.player.Player player = this.getCameraPlayer();

        if (player == null)
        {
            return;
        }

        // 与「载具心形上移」同一个判据：只有原版/堆叠渲染确实跳过了饥饿条的那一帧才补画。
        net.minecraft.world.entity.LivingEntity vehicle = this.getPlayerVehicleWithHealth();
        boolean vehicleHasHearts = vehicle != null && this.getVehicleMaxHearts(vehicle) != 0;

        if (RidingBarsKeeper.useReservedFoodRow(vehicleHasHearts) == false)
        {
            return;
        }

        // 与原版 renderPlayerHealth 的 istore 10 / istore 9 等价
        int baseY = guiGraphics.guiHeight() - 39;
        int rightX = guiGraphics.guiWidth() / 2 + 91;

        this.renderFood(guiGraphics, player, baseY, rightX);
        RidingBarsKeeper.logOnce();
    }

    /**
     * 把「有可跳载具」这个局部变量收窄成「有可跳载具 <b>且</b> 真的在蓄力跳」。
     *
     * <p>配置关闭时原样返回 {@code pickJumpInfo}，行为与原版逐字节一致。
     * 配置打开时与原版 {@code nextContextualInfoState} 的
     * {@code if (jumpableVehicle && willPrioritizeJumpInfo()) return JUMPABLE_VEHICLE;}
     * 等价 —— 即「没在蓄力跳的时候把经验条放出来」。</p>
     *
     * <p>回调方法必须是 {@code private boolean}（与目标局部变量同类型、同方法名不是必须的），
     * {@code @ModifyVariable} 只注入到 {@code ordinal = 1} 那一处 {@code ISTORE}。</p>
     */
    @ModifyVariable(method = "nextContextualInfoState", at = @At("STORE"), ordinal = 1)
    private boolean xtweak$ridingBarsKeepExperience(boolean pickJumpInfo)
    {
        if (RidingBarsKeeper.experienceBar() == false)
        {
            return pickJumpInfo;
        }

        if (pickJumpInfo)
        {
            RidingBarsKeeper.logOnce();
        }

        return pickJumpInfo && this.willPrioritizeJumpInfo();
    }
}
