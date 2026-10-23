package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import ink.xiuming.xtweak.compat.MixinTargets;
import ink.xiuming.xtweak.feature.fix.SpearInteractionFix;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;

/**
 * <b>「长矛交互修复」的靶点</b>：{@code LocalPlayer.raycastHitResult(float, Entity)}
 * （intermediary {@code method_76762}，javap 实测 public）。
 *
 * <p>它用<b>主手物品的 {@code AttackRange} 组件</b>做实体拾取，只有返回 {@code null}/MISS 时
 * 才回退到普通拾取 —— 长矛带 {@code minRange≈2}，贴脸时实体被排除、返回的却是<b>方块命中</b>，
 * 回退分支永远不执行（MC-304551）。</p>
 *
 * <p>修法：结果不是实体命中时，用原版那条<b>普通拾取</b>
 * （{@code LocalPlayer.pick(Entity, double, double, float)}，私有静态，经 {@link LocalPlayerPickInvoker} 调用）
 * 重算一次，它只吃「方块交互距离 / 实体交互距离」，不含 {@code AttackRange}。</p>
 *
 * <h2>两个距离为什么用强转而不是 {@code @Shadow}</h2>
 *
 * <p>{@code blockInteractionRange()} / {@code entityInteractionRange()} 声明在父类
 * {@code Player} 上，而 {@code @Shadow} 只认<b>目标类本身</b>的成员
 * （实机实测：{@code @Shadow method method_55754()D ... was not located in the target class
 * net.minecraft.class_746}）。它们本来就是 {@code public}，所以直接
 * {@code (Player) (Object) this} 调用即可，既不用 shadow 也不会踩访问权限。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class SpearInteractionFixMixin
{
    /** 生效日志只打一次：用来确认本 wrap 到底有没有被调用。 */
    @org.spongepowered.asm.mixin.Unique
    private static boolean loggedActive;

    @WrapMethod(method = MixinTargets.SPEAR_PICK_METHOD, remap = false, require = 0)
    private HitResult xtweak$spearInteractionFix(float partialTick, Entity entity, Operation<HitResult> original)
    {
        HitResult hit = original.call(partialTick, entity);

        if (SpearInteractionFix.isEnabled() == false)
        {
            return hit;
        }

        if (loggedActive == false)
        {
            loggedActive = true;
            ink.xiuming.xtweak.feature.XtweakLog.info("长矛交互修复", "生效",
                    "已接管准星拾取（只在原版没选中实体时才用普通拾取重算）");
        }

        // 原版已经选中实体：正常，不干预。
        if (hit != null && hit.getType() == HitResult.Type.ENTITY)
        {
            return hit;
        }

        try
        {
            Player self = (Player) (Object) this;

            HitResult normal = LocalPlayerPickInvoker.xtweak$normalPick(entity,
                    self.blockInteractionRange(), self.entityInteractionRange(), partialTick);

            if (normal != null && normal.getType() == HitResult.Type.ENTITY)
            {
                return normal;
            }
        }
        catch (Throwable ignored)
        {
            // 任何异常都退回原版结果，绝不影响正常点击。
        }

        return hit;
    }
}