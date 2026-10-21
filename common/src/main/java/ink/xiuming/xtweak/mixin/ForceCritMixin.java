package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ForceCrit;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * 强制暴击（欺骗版）的包序注入点。
 *
 * <p><b>目标（javap 实证）</b>：</p>
 *
 * <pre>
 * public class net.minecraft.client.multiplayer.MultiPlayerGameMode {
 *   public void attack(net.minecraft.world.entity.player.Player, net.minecraft.world.entity.Entity);
 *   public void piercingAttack(net.minecraft.world.item.component.PiercingWeapon);
 * }
 * </pre>
 *
 * <p>全类只有<b>一个</b> {@code attack}（无重载），描述符
 * {@code (Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V}，
 * 返回 void ⇒ 两个注入点都用 {@link CallbackInfo}（不是 {@code CallbackInfoReturnable}）。
 * 选择器直接写完整描述符，避免以后加了重载时歧义。</p>
 *
 * <p><b>为什么是 HEAD / RETURN 两个点</b>：</p>
 * <ul>
 *   <li>{@code HEAD}：在方法体任何逻辑之前，先把「停疾跑 + 伪造下落」两个包排到
 *       attack 包前面（同一个连接上 C2S 包<b>保序</b>）；</li>
 *   <li>{@code RETURN}：方法正常返回时（攻击包已经发出）补发「真实坐标 + 真实 onGround」
 *       并把疾跑状态恢复；</li>
 *   <li>两个点都<b>只用 {@code HEAD}/{@code RETURN}</b>，不写 {@code target=}，
 *       因此没有「Mojang 名被 Loom 二次加前缀」的风险（硬规则第 2 条）。</li>
 * </ul>
 *
 * <p><b>关闭开关 / 条件不满足时</b>：{@link ForceCrit#begin} 与 {@link ForceCrit#restore}
 * 都直接 return，一个包都不发、不写任何字段 —— 与原版等价。</p>
 *
 * <p><b>为什么不塞进已有的 {@code MultiPlayerGameModeMixin}</b>：那个类已经有两个
 * 注入点（{@code sameDestroyTarget} 的 {@code @ModifyVariable} 与 {@code useItemOn} 的
 * {@code @ModifyVariable}），本功能的包序与它们完全无关。单独一个 mixin 便于审计时
 * 一眼数清「本条需求新增了几个注入点」。</p>
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class ForceCritMixin
{
    /** HEAD：发前置包（停疾跑 → 伪造 0.1 格下落）。 */
    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"))
    private void xtweak$forceCritPrologue(Player player, Entity target, CallbackInfo ci)
    {
        if (XTweakConfigs.Features.FORCE_CRIT.getBooleanValue() == false)
        {
            return;
        }

        if (player instanceof LocalPlayer localPlayer)
        {
            ForceCrit.begin(localPlayer, target);
        }
    }

    /** RETURN：发恢复包（真实坐标 → 恢复疾跑）。 */
    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("RETURN"))
    private void xtweak$forceCritEpilogue(Player player, Entity target, CallbackInfo ci)
    {
        if (ForceCrit.hasPending() == false)
        {
            return;
        }

        if (player instanceof LocalPlayer localPlayer)
        {
            ForceCrit.restore(localPlayer);
        }
    }
}
