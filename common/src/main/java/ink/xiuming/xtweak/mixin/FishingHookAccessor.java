package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.projectile.FishingHook;

/**
 * 「自动钓鱼 · 实体检测」专用的 {@code FishingHook} 访问器。
 *
 * <h2>一、它读的是什么</h2>
 *
 * <p>读浮标本体（{@code net.minecraft.world.entity.projectile.FishingHook}）的
 * <b>同步咬钩状态</b> —— 也就是那个由服务端下发、客户端整段「咬钩窗口」都保持为真的私有布尔字段
 * {@code biting}。</p>
 *
 * <p>为什么这是「实体检测」而不是「位置检测」：{@code biting} 是原版服务端在
 * {@code catchingFish(BlockPos)} 里<b>亲口宣布</b>「有东西咬钩了」的那一刻写下去的，
 * 客户端拿到它就只有一条路 —— {@code onSyncedDataUpdated(EntityDataAccessor)} 把它抄进
 * {@code biting} 字段；而位置 / 下沉判定只能从浮标的运动<b>反推</b>这件事。
 * 所以实体检测既不依赖阈值调参、也不依赖 30 刻稳定期，判定天然是「服务端说咬了就是咬了」。</p>
 *
 * <h2>二、javap 证据（1.21.11 官方映射 jar）</h2>
 *
 * <pre>
 * javap -p -cp &lt;minecraft-merged-1.21.11-loom.mappings...jar&gt; \
 *         net.minecraft.world.entity.projectile.FishingHook
 *
 * private boolean biting;                                                              ← 本访问器读的字段
 * private static final EntityDataAccessor&lt;Boolean&gt; DATA_BITING;                        ← 同步用的 data accessor
 * protected void defineSynchedData(SynchedEntityData$Builder);                         ← 注册点
 * public void onSyncedDataUpdated(EntityDataAccessor&lt;?&gt;);                              ← 同步落地（public）
 * </pre>
 *
 * <p>{@code defineSynchedData} 只注册了两个 data accessor（javap -c 全文里
 * {@code Builder.define} 只有两处调用）：先是 {@code DATA_HOOKED_ENTITY}
 * （{@code Integer.valueOf(0)}），紧接着就是
 * {@code DATA_BITING}（{@code Boolean.valueOf(false)}）—— 也就是说<b>默认值 false</b>，
 * 客户端在没有收到任何咬钩包时读到的一定是 {@code false}。</p>
 *
 * <pre>
 * // defineSynchedData 字节码（偏移 12-23）
 * 12: aload_1
 * 13: getstatic   #265   // Field DATA_BITING:Lnet/minecraft/network/syncher/EntityDataAccessor;
 * 16: iconst_0
 * 17: invokestatic #270  // Method java/lang/Boolean.valueOf:(Z)Ljava/lang/Boolean;
 * 20: invokevirtual #263 // Method SynchedEntityData$Builder.define:(L...EntityDataAccessor;Ljava/lang/Object;)...
 * </pre>
 *
 * <p>{@code onSyncedDataUpdated} 在 {@code DATA_BITING} 命中的分支里（偏移 49-120）把
 * data accessor 的值抄进 {@code biting} 字段（{@code putfield biting:Z}），并且<b>只有在它为 true 时</b>
 * 才执行 {@code setDeltaMovement(dm.x, -0.4 * rand, dm.z)}（偏移 86-117）——
 * 这正是「咬钩那一刻浮标会猛地往下沉」的来源，也是现有 MOTION 档
 * （{@code baselineY - hook.getY() &gt; 0.06}）能work的原因。</p>
 *
 * <h2>三、咬钩窗口有多长（决定了实体检测有多可靠）</h2>
 *
 * <p>{@code catchingFish} 的字节码（javap -c）里，真正「咬钩」的那一段是：</p>
 * <pre>
 * 398: playSound(SoundEvents.FISHING_BOBBER_SPLASH, ...)          // 咬钩音效
 * 443: sendParticles(ParticleTypes.BUBBLE, ...)                  // 冒泡
 * 486: sendParticles(ParticleTypes.FISHING, ...)                 // 钓鱼粒子
 * 529: putfield nibble:I = Mth.nextInt(random, 20, 40)           // ← 咬钩窗口 = 20~40 刻
 * 544: getEntityData().set(DATA_BITING, Boolean.valueOf(true))   // ← 同步给客户端
 * </pre>
 * <p>窗口结束时（{@code nibble} 递减到 0，偏移 95-123）才把 {@code DATA_BITING} 置回 false。</p>
 *
 * <p>所以客户端能观察到 {@code biting == true} 的时长是 <b>20~40 刻（1~2 秒）</b>，
 * 而且是在真正可收竿的那一刻就开始 —— 这比「浮标下沉 0.06 格」那一瞬间宽得多，
 * 也解释了为什么实体检测「更准、更快」：它不会漏掉任何一个咬钩窗口。</p>
 *
 * <h2>四、为什么必须用 {@code @Accessor}</h2>
 *
 * <p>{@code biting} 是 {@code private}（javap -p 实测），本工程的控制器在
 * {@code ink.xiuming.xtweak.feature} 包里，既不是它的子类也不在同一个包，读不到；
 * 而 1.21.11 的 {@code FishingHook} 上<b>没有任何公开的 getter</b>
 * （javap -p 全类成员里既没有 {@code isBiting()} 也没有 {@code getBiting()}，
 * 与之最接近的 {@code isOpenWaterFishing()} 读的是完全另一个字段 {@code openWater}）。</p>
 *
 * <p>用 {@link org.spongepowered.asm.mixin.gen.Invoker} 去调
 * {@code onSyncedDataUpdated} 是另一条路，但它需要现造一个
 * {@code EntityDataAccessor} 参数，而那个 accessor 又是 {@code private static final}
 * —— 只会把注入面扩大。直接读字段是可行方案里最小的一步。</p>
 *
 * <h2>五、注册与调用点</h2>
 *
 * <ul>
 *   <li>注册：{@code fabric/src/main/resources/xtweak-common.mixins.json} 的 {@code client} 列表；
 *       目标是 class（不是 interface），但 {@code @Accessor} / {@code @Invoker} 必须写在
 *       {@code interface} 上，所以这里按 Mixin 的规矩写成 interface。</li>
 *   
 * </ul>
 *
 * <p><b>本文件没有任何 {@code @At}</b>，也不写 {@code Lnet/minecraft/&lt;Mojang名&gt;...}
 * 形式的靶子字符串 —— 目标字段名由 {@code @Accessor("biting")} 显式给出，
 * 由 Mixin 注解处理器在 {@code :fabric:remapJar} 阶段重映射成 intermediary 名
 * （tiny 映射实测：{@code biting} = {@code field_23232}），
 * 与本工程既有的 {@code DropPhysicsEntityAccessor} /
 * {@code StackedBarsGuiAccessor} 完全同款。</p>
 */
@Mixin(FishingHook.class)
public interface FishingHookAccessor
{
    /**
     * 读浮标本体的同步咬钩状态。
     *
     * <p>对应 {@code FishingHook.biting}（{@code private boolean}，intermediary
     * {@code field_23232}），由 {@code DataTracker} 在 {@code DATA_BITING} 变化时写入。
     * 默认 {@code false}（{@code defineSynchedData} 注册的就是 false）。</p>
     *
     * @return true = 服务端已宣布「有东西咬钩了」，且还没过完 20~40 刻的咬钩窗口
     */
    @Accessor("biting")
    boolean xtweak$isBiting();
}
