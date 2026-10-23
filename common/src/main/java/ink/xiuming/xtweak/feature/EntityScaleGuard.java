package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * <b>实体体积崩溃防护</b>（安全类）—— 挡住 MC-305468：服务端可以把实体的
 * {@code Size} / {@code minecraft:scale} 属性设成天文数字，客户端渲染时把它乘进
 * 顶点坐标 / 包围盒 / 阴影 / 粒子，于是 GL 挂起甚至崩溃。工单明写
 * "This can be used in a malicious way to crash other players on multiplayer servers"。
 *
 * <h2>为什么拦在渲染层，而不是钳碰撞盒</h2>
 *
 * <p>钳 {@code scale}/包围盒会连带改<b>本地碰撞</b>（{@code Entity#getBoundingBox} 也乘 scale），
 * 结果会出现「看起来很小但我撞不到」的错位。而这条崩溃发生在<b>渲染</b>：把尺寸乘进顶点、
 * 阴影、轮廓几何。所以本实现只做一件事 —— <b>尺寸超阈值的实体这一帧不画</b>
 * （挂在 {@code EntityRenderDispatcher.shouldRender}，它是每个可见实体每帧都要过的总闸门）。</p>
 *
 * <p>这也是任务书里的关键结论：{@code crashGuard} 拦的是<b>异常</b>，
 * 而 GL 挂起/进程级崩溃<b>不抛异常</b> ⇒ 拦不住，必须<b>前置</b>跳过。</p>
 *
 * <h2>阈值与边界</h2>
 *
 * <ul>
 *   <li>阈值默认 {@code 64} 格（{@code entityScaleGuardLimit}，可调 8~4096）——
 *       宽松到不影响任何合法的大型展示实体（巨型 HUD 展示一般也在几格量级）；</li>
 *   <li><b>永远不拦本地玩家自己</b>（哪怕玩家被服务器放大），否则会出现「自己看不见自己」的诡异现象；</li>
 *   <li>只影响<b>渲染</b>：碰撞、交互、判定全按原版走；</li>
 *   <li>开关关闭时 {@link #shouldSkip} 恒为 false ⇒ 对原版逐字节无影响。</li>
 * </ul>
 */
public final class EntityScaleGuard
{
    private EntityScaleGuard()
    {
    }

    /** 开关（一级开关 {@code entityScaleGuard}，安全类）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.ENTITY_SCALE_GUARD.getBooleanValue();
    }

    /** 当前阈值（格）。 */
    public static double limit()
    {
        return Math.max(8, PersonalConfig.EntityScaleGuard.LIMIT.getIntegerValue());
    }

    /**
     * 这一帧要不要跳过这个实体的渲染。
     *
     * @param entity 待判定的实体（{@code shouldRender} 的第一个参数）
     * @return {@code true} = 跳过渲染（尺寸异常超大）
     */
    public static boolean shouldSkip(Entity entity)
    {
        if (isEnabled() == false || entity == null)
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        // 永远不拦自己：被服务器放大时也要能看见自己。
        if (minecraft != null && entity == minecraft.player)
        {
            return false;
        }

        try
        {
            AABB box = entity.getBoundingBox();

            if (box == null)
            {
                return false;
            }

            double limit = limit();

            return box.getXsize() > limit || box.getYsize() > limit || box.getZsize() > limit;
        }
        catch (Throwable ignored)
        {
            // 任何异常都当作「正常实体」，绝不因为防护本身影响渲染。
            return false;
        }
    }
}