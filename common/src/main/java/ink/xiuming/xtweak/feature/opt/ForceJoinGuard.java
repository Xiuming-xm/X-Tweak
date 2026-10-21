package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>强制进入服务器</b>（忽略 Fabric 注册表同步失败）。
 *
 * <h2>原版/Fabric 行为</h2>
 *
 * <p>Fabric API 在进入服务器前会做注册表同步：若服务端有客户端没有的注册项
 * （典型：服务端装了某个模组而客户端没装），{@code ClientRegistrySyncHandler.apply}
 * 会抛 {@code RemapException}，客户端被拒绝进入服务器。</p>
 *
 * <h2>本实现</h2>
 *
 * <p>在该方法入口直接取消：不再把远端注册表映射到本地，于是缺失注册项不会阻断进服。
 * 代价是「服务端有、客户端没有」的那些内容在客户端拿不到正确 id（可能显示为未知方块/物品），
 * 属于<b>明确由玩家自己承担</b>的取舍；默认关闭，仅在需要硬进服时打开。</p>
 *
 * <p>纯客户端行为：不伪造包、不修改发往服务端的任何数据。</p>
 */
public final class ForceJoinGuard
{
    private ForceJoinGuard()
    {
    }

    /** 总开关（{@code forceJoinServer}，默认关闭）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.FORCE_JOIN_SERVER.getBooleanValue();
    }
}
