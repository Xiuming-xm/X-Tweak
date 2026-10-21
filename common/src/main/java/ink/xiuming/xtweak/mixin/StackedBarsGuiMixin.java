package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ArmorDetailRenderer;
import ink.xiuming.xtweak.feature.StackedBarsRenderer;
import ink.xiuming.xtweak.feature.PreciseHeartRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * 堆叠显示血量 / 护甲—— 整体接管左侧状态栏。
 *
 * <p>完整的功能说明、该功能 LICENSE（代码 / 贴图 ，故未复制贴图）、
 * 布局算式推导与三种模组组合的行为，全部写在
 * {@link ink.xiuming.xtweak.feature.StackedBarsRenderer} 的类注释里。本文件只负责
 * 「在原版的血量计时状态上做同样的事」+「两个 {@code @At("HEAD")} 注入」。</p>
 *
 * <h2>javap 证据（1.21.11 官方映射 jar，{@code javap -p -c}）</h2>
 *
 * <p>目标类是 {@code class} 而不是 interface（硬约束第 1 条）：</p>
 * <pre>
 * javap -p -cp &lt;minecraft-merged-...jar&gt; net.minecraft.client.gui.Gui
 *   → public class net.minecraft.client.gui.Gui { ... }
 * </pre>
 *
 * <p>两个注入目标与<b>出现次数</b>（写 {@code @At} 之前数过，硬约束第 2 条）：</p>
 * <pre>
 *
 *   private void renderPlayerHealth(net.minecraft.client.gui.GuiGraphics);
 *     方法名在 Gui 里的调用点出现次数 = 1  （Gui.txt:1460，唯一的调用点在
 *     renderHotbarAndDecorations 内，且被 Minecraft.gameMode.canHurtPlayer() 保护）
 *
 *   private static void renderArmor(GuiGraphics, Player, int, int, int, int);
 *     调用点出现次数 = 1  （Gui.txt:335，在 renderPlayerHealth 内）
 * </pre>
 *
 * <p>两个注元都只用 {@code @At("HEAD")}，<b>没有任何 {@code @At(target = "Lnet/minecraft/...")}
 * 字符串</b>（硬约束第 4 条：Loom 会把那种写法重映射成 {@code LLnet/minecraft/...} 导致启动崩）。
 * 也没有 {@code @ModifyArg}，所以「{@code index} 不含接收者」那条坑碰不到。</p>
 *
 * <h2>本文件自己实现的「原版血量计时」</h2>
 *
 * <p>原版把「平滑血量 / 受伤闪烁」的状态（{@code lastHealth}、{@code lastHealthTime}、
 * {@code healthBlinkTime}、{@code displayHealth}、{@code tickCount}）存在 {@code Gui} 的私有字段里，
 * 而 {@code renderPlayerHealth} 一开头就在更新它们（javap {@code Gui.txt:61-169}）。
 * 本模组既然用 {@code ci.cancel()} 顶掉了整个方法，就必须把这段更新自己做一遍，
 * 否则 {@code displayHealth} 永远是 0、掉血后的白色闪烁与「旧血量 1 秒缓冲」会消失。
 * 这里用 {@code @Unique} static 字段重现同一套算式 —— 不碰原版字段，因此
 * <b>与原版互不干扰</b>（关掉本开关时原版字段一个字节都没被改过）。</p>
 *
 * <p>{@code tickCount} 的推进挂在本类自己的 {@code @Inject} 到 {@code Gui.tick()} 的
 * TAIL 上（javap {@code Gui.txt} 里该方法是 {@code private void tick();}），
 * 与原版「{@code tick()} 里 {@code ++this.tickCount}」同频。</p>
 */
@Mixin(Gui.class)
public abstract class StackedBarsGuiMixin implements StackedBarsGuiAccessor
{
    /** 原版 {@code Gui.minecraft}（javap：{@code private final net.minecraft.client.Minecraft minecraft;}）。 */
    @Shadow
    private Minecraft minecraft;

    // ---- 复刻原版血量计时状态（@Unique = 不写进目标类，不会与其它 mixin 撞名） ----

    @Unique
    private static int xtweak$tickCount;
    @Unique
    private static int xtweak$lastHealth;
    @Unique
    private static int xtweak$displayHealth;
    @Unique
    private static long xtweak$lastHealthTime;
    @Unique
    private static long xtweak$healthBlinkTime;

    /**
     * 推进「GUI tick」计数 —— 与原版 {@code Gui.tick()} 里的 {@code ++this.tickCount} 同频。
     *
     * <p>原版那个字段是 {@code private int tickCount}（javap 实测），本类<b>不去 shadow 它</b>，
     * 而是维护自己的 {@link #xtweak$tickCount}，理由见类注释「本文件自己实现的「原版血量计时」」。</p>
     *
     * <p>同一个钩子顺带推进两件事：</p>
     * <ol>
     *   <li>{@link StackedBarsRenderer#advanceTick()} —— 「细节盔甲」那边的呼吸 / 闪光
     *       动画时钟（{@code ArmorDetailRenderer} 要用，见那个类的类注释）；</li>
     *   
     * </ol>
     *
     * <p>两者都<b>只读</b>玩家状态、只更新本模组的静态量，不发包、不改实体。</p>
     */
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void xtweak$stackedBarsTick(CallbackInfo ci)
    {
        xtweak$tickCount++;
        StackedBarsRenderer.advanceTick();
        ArmorDetailRenderer.tick(Minecraft.getInstance().player, StackedBarsRenderer.ticks());
    }

    /**
     * 接管整个左侧状态栏。
     *
     * <p>让位判定交给 {@link StackedBarsRenderer#shouldYield()}
     * （<b>只有</b>「总开关关」或「血量堆叠关」时返回 true）——
     * 那两种情况下本注元<b>不 {@code cancel()}</b>，原版流程一字不改地跑完。
     *
     * <p>⚠️ <b>本轮修复（用户实测：堆叠血量完全无效）</b>：以前这个判据里还含
     * 「更精细的显示生命值（该功能）打开就让位」，于是用户同时打开两者时，
     * 这里直接 return ⇒ 堆叠血量与左侧 {@code Nx} 一个都不画。
     * 用户已决定两者<b>共存</b>：现在堆叠照画，且最后一颗心由堆叠渲染自己调用
     * {@link PreciseHeartRenderer#beginPass} / {@code endPass} 把「精细裁切」整合进来
     * （见 {@link StackedBarsRenderer#renderHealthBar}）。</p>
     *
     * <p>取消之后仍会显式调一次 {@link PreciseHeartRenderer#endPass()}：
     * 这是为了防「上一帧恰好停在 {@code renderHearts} 内部、没走到 RETURN」这种极端情况
     * （例如别的模组在那里抛异常被上层吞掉），把它的裁切窗口状态清干净；
     * {@code renderHealthBar} 内部随后会自己 begin / end 一次。</p>
     */
    @Inject(method = "renderPlayerHealth(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void xtweak$stackedBarsHealth(GuiGraphics guiGraphics, CallbackInfo ci)
    {
        if (StackedBarsRenderer.shouldYield())
        {
            // 让位（总开关关 / 堆叠血量关）：原版流程一字不改地跑完，
            // 若「更精细的显示生命值」也开着，它的裁切照常生效（本工程的做法单开这条路不变）。
            // 但「护甲堆叠」是本功能的独立子项：这里仍然自己按堆叠后的布局画一遍护甲，
            // 原版 renderArmor 那一次由 shouldSkipVanillaArmor() 让掉（不会画出两条）。
            // 上一版直接 return，导致「只开护甲堆叠」与「同时开本工程的做法」两种组合下
            // 护甲堆叠静默失效（用户报的「看不到堆叠护甲」）。
            StackedBarsRenderer.renderArmorOnly(guiGraphics, this.xtweak$getCameraPlayer());
            return;
        }

        Player player = this.xtweak$getCameraPlayer();

        if (player == null)
        {
            // 与原版 javap Gui.txt:5-9 的 `if (player == null) return;` 等价
            return;
        }

        // ---- 复刻原版 javap Gui.txt:61-169 的血量计时与平滑血量 ----
        int currentHealth = Mth.ceil(player.getHealth());
        boolean blink = xtweak$healthBlinkTime > (long) xtweak$tickCount
                && (xtweak$healthBlinkTime - (long) xtweak$tickCount) / 3L % 2L == 1L;
        long millis = Util.getMillis();

        if (currentHealth < xtweak$lastHealth && player.invulnerableTime > 0)
        {
            xtweak$lastHealthTime = millis;
            xtweak$healthBlinkTime = xtweak$tickCount + 20;
        }
        else if (currentHealth > xtweak$lastHealth && player.invulnerableTime > 0)
        {
            xtweak$lastHealthTime = millis;
            xtweak$healthBlinkTime = xtweak$tickCount + 10;
        }

        if (millis - xtweak$lastHealthTime > 1000L)
        {
            xtweak$displayHealth = currentHealth;
            xtweak$lastHealthTime = millis;
        }

        xtweak$lastHealth = currentHealth;

        // ---- 复刻原版 javap Gui.txt:171-188：给随机源播种（原版用 Gui.random + tickCount*312871）
        // 本类不 shadow 那个 RandomSource 字段（避免 @Shadow 名字冲突），改用自己的一份：
        // 同一个 tick 内种子相同，所以那一行心的抖动是稳定的（与本工程的做法
        // 血量条渲染器,54 自带 RandomSource 的做法一致）。
        RandomSource random = RandomSource.create((long) xtweak$tickCount * 312871L);

        // ---- 复刻原版 javap Gui.txt:220-312：maxHealth / 吸收 / 生命恢复跳动 ----
        float maxHealth = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH),
                (float) Math.max(xtweak$displayHealth, currentHealth));
        int absorption = Mth.ceil(player.getAbsorptionAmount());
        int heartOffsetByRegen = -1;

        if (player.hasEffect(MobEffects.REGENERATION))
        {
            heartOffsetByRegen = xtweak$tickCount % Mth.ceil(Math.min(20.0F, maxHealth) + 5.0F);
        }

        int vehicleHearts = this.xtweak$getVehicleMaxHearts(player);

        // ---- 接管绘制；常见的窗口状态顺手清掉（纯保险，见本方法注释） ----
        PreciseHeartRenderer.endPass();
        StackedBarsRenderer.renderHealthBar((StackedBarsGuiAccessor) this, guiGraphics, player,
                maxHealth, absorption, xtweak$displayHealth, heartOffsetByRegen, blink, vehicleHearts, random);

        ci.cancel();
    }

    /**
     * 护甲条：血量那一段已经按堆叠后的布局统一画过，这里把原版那一次让掉。
     *
     * <p>只在「血量已经接管」时跳过（{@link StackedBarsRenderer#shouldSkipVanillaArmor()}）；
     * 血量让位给该功能时这个开关也返回 false，原版护甲照常画在自己的位置上。</p>
     *
     * <p>{@code renderArmor} 是 {@code static}（javap {@code Gui.txt:2481}），
     * 所以回调方法也必须是 {@code private static} —— 否则 Mixin 会报
     * {@code InvalidInjectionException: static handler for non-static ...}。</p>
     */
    @Inject(method = "renderArmor(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIII)V",
            at = @At("HEAD"), cancellable = true)
    private static void xtweak$stackedBarsArmor(GuiGraphics guiGraphics, Player player, int healthY,
            int rows, int rowSpacing, int leftX, CallbackInfo ci)
    {
        if (StackedBarsRenderer.shouldSkipVanillaArmor())
        {
            ci.cancel();
        }
    }

    /*
     * 变更说明（本次修复启动崩溃）：「让位时把原版 renderArmor 调起来」的手段<b>已不在这里</b> ——
     * 改为 {@link StackedBarsGuiAccessor#xtweak$invokeRenderArmor} 上的
     * {@code @Invoker("renderArmor")}（访问器家族，见那个方法的完整说明）。
     *
     * 本类原先 @Shadow 了同一个 private static renderArmor 并在本处手写桥
     * （@Override public void xtweak$invokeRenderArmor(...)）。那样做会把一个「普通抽象方法」
     * 塞进接口形态的 GuiAccessor，使 Mixin 不再把它判成 SubType.Accessor
     * （判定见 MixinInfo.getVariant：接口里只要有一个非 accessor 成员就退化成 SubType.Interface），
     * 而 SubType.Interface.validateTarget 要求靶子必须是 interface ⇒ Gui（class）启动即崩。
     * 因此那个 @Shadow 与 @Override 都已删除。
     *
     * 上面那个 @Inject 的 HEAD 取消不会误伤新的 @Invoker 路径：
     * Renderer.shouldSkipVanillaArmor() 在检测到该功能时返回 false。
     */

    /**
     * 原版 {@code Gui.getCameraPlayer()}（javap {@code Gui.txt:2176-2192}）的等价实现。
     *
     * <p>原方法是 {@code private}，本类与它同在目标类里，但因为没 shadow 它，
     * 这里用 {@link #minecraft} 自己写一遍，语义逐字对应。</p>
     */
    @Unique
    private Player xtweak$getCameraPlayer()
    {
        if (this.minecraft != null && this.minecraft.getCameraEntity() instanceof Player player)
        {
            return player;
        }

        return null;
    }

    /**
     * 原版 {@code Gui.getVehicleMaxHearts(LivingEntity)}（javap {@code Gui.txt:2216-2237}）的等价实现：
     * 载具能显示血量时返回 {@code min((int)(maxHealth + 0.5) / 2, 30)}，否则 0。
     *
     * <p>这个值决定原版要不要画饥饿条（非 0 就不画），以及氧气泡要往上挪几行，
     * 所以必须一起重现，否则骑乘时的饥饿 / 氧气位置会和原版不一致。</p>
     */
    @Unique
    private int xtweak$getVehicleMaxHearts(Player player)
    {
        if (player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity vehicle
                && vehicle.showVehicleHealth())
        {
            return Math.min((int) ((vehicle.getMaxHealth() + 0.5F) / 2.0F), 30);
        }

        return 0;
    }
}
