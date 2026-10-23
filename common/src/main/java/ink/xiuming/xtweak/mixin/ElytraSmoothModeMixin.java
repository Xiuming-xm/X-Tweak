package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.world.entity.LivingEntity;

/**
 * <b>「鞘翅平滑模式」的靶点</b>：让本地 {@code LivingEntity.aiStep} 里的
 * {@code isFallFlying()} 判定返回 {@code false}，从而<b>跳过 {@code updateFallFlying()}</b>。
 *
 * <h2>为什么这样就能免耐久</h2>
 *
 * <p>javap 实测（1.21.11）：</p>
 * <pre>
 * LivingEntity.aiStep()（method_6007）偏移 497-505：
 *   497: aload_0
 *   498: invokevirtual isFallFlying()      // ← 本类拦这里
 *   501: ifeq 508
 *   504: aload_0
 *   505: invokevirtual updateFallFlying()  // method_6053：扣耐久的入口
 *   508: ...
 * </pre>
 *
 * <p>{@code updateFallFlying()} 内部才是 {@code fallFlyTicks++} 与
 * {@code hurtAndBreak(1, ...)}。把它整段跳过 ⇒ <b>永不扣耐久</b>，
 * 而且<b>不需要切甲</b> —— 所以不会出现「滑翔/站立来回切」与掉速。</p>
 *
 * <h2>与原作的关系</h2>
 *
 * <p>这就是 LeavesHack 里 {@code Stand} 的等价实现：它对
 * {@code LivingEntity.tick} 里的同一个 {@code isGliding()} 调用做
 * {@code @WrapOperation}，并用 {@code ElytraUpdateEvent} 取消。
 * 本工程不需要事件总线，直接按开关返回 false。</p>
 *
 * <h2>安全边界</h2>
 *
 * <ul>
 *   <li><b>只对本地玩家</b>（{@code this == Minecraft.player}）生效，其它实体不受影响；</li>
 *   <li><b>只在滑翔中 + 开关打开</b>时返回 false，其余情况一律原样返回原版结果；</li>
 *   <li>开关关闭时逐字节回原版。</li>
 * </ul>
 *
 * <p><b>注意</b>：这是纯客户端状态欺骗 —— 服务端仍认为你在滑翔并按它自己的逻辑结算。
 * 单人 / 整合包完全有效；严格反作弊服有风险（服务端耐久照掉、可能被判异常）。</p>
 */
@Mixin(LivingEntity.class)
public abstract class ElytraSmoothModeMixin
{
    @WrapOperation(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;isFallFlying()Z"),
            require = 0)
    private boolean xtweak$smoothElytra(LivingEntity instance, Operation<Boolean> original)
    {
        boolean actual = original.call(instance);

        if (actual == false)
        {
            return false;
        }

        // 只处理本地玩家。
        var minecraft = net.minecraft.client.Minecraft.getInstance();

        if (minecraft == null || instance != minecraft.player)
        {
            return actual;
        }

        // 开关：无限耐久总开关 + 平滑模式子项。
        if (XTweakConfigs.Features.ELYTRA_DURABILITY.getBooleanValue() == false
                || PersonalConfig.ElytraDurability.SMOOTH_MODE.getBooleanValue() == false)
        {
            return actual;
        }

        // 骗过本地：让 aiStep 以为没在滑翔 ⇒ 跳过 updateFallFlying()（扣耐久入口）。
        return false;
    }
}
