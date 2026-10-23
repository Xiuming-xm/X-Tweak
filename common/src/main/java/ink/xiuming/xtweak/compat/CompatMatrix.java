package ink.xiuming.xtweak.compat;

import java.util.LinkedHashMap;
import java.util.Map;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * <b>功能 × 版本 的能力表</b>（多版本移植的基础设施）。
 *
 * <h2>它解决什么问题</h2>
 *
 * <p>移植到 26.x 时，同一个功能在不同版本可能：完全可用 / 需要换注入点 /
 * 根本没有对应机制（比如某个原版 bug 在新版被修了）。<b>静默失效是最坏的结果</b>：
 * 玩家以为开着，实际没起作用。所以每个功能都要能回答"我在这个版本可用吗、为什么不可用"。</p>
 *
 * <h2>设计</h2>
 *
 * <ul>
 *   <li>默认策略：<b>只在已验证的版本区间内声明支持</b>，其它版本一律
 *       {@code 不支持 + 原因}（安全优先，不假装能用）；</li>
 *   <li>注册入口 {@link #declare} 允许后续为单个功能追加特化区间；</li>
 *   <li>{@link #logSummary()} 在启动时把"哪些功能在本版本不可用"打一条汇总，
 *       方便玩家与排查；</li>
 *   <li>目前<b>不阻断</b>任何功能（阶段 1 只搭骨架），阶段 2 会接到配置界面灰显与
 *       功能入口的早退判断上。</li>
 * </ul>
 */
public final class CompatMatrix
{
    /** 已验证可用的版本下限（当前工程唯一验证过的版本）。 */
    public static final String VERIFIED_MIN = "1.21.11";

    /** 已验证可用的版本上限（不含）。26.x 未验证 ⇒ 默认不在区间内。 */
    public static final String VERIFIED_MAX_EXCLUSIVE = "26.0";

    /** 单个功能的支持声明。 */
    public record Support(String minInclusive, String maxExclusive, String note)
    {
        public boolean matches(MinecraftVersion version)
        {
            return version.isBetween(this.minInclusive, this.maxExclusive);
        }
    }

    /** 每个功能的特化声明（缺省 = 全版本按 {@link #VERIFIED_MIN} 区间判断）。 */
    private static final Map<String, Support> OVERRIDES = new LinkedHashMap<>();

    private CompatMatrix()
    {
    }

    /**
     * 为某个功能声明支持区间（阶段 2 用；现在可以先不调用）。
     *
     * @param featureId  一级开关 id，例如 {@code "localFlight"}
     * @param minInclusive 支持的最小版本（含）
     * @param maxExclusive 支持的最大版本（不含）
     * @param note       给玩家看的原因/备注（不可用时显示）
     */
    public static void declare(String featureId, String minInclusive, String maxExclusive, String note)
    {
        OVERRIDES.put(featureId, new Support(minInclusive, maxExclusive, note));
    }

    /** 这个功能在当前版本可用吗。 */
    public static boolean isSupported(String featureId)
    {
        Support support = OVERRIDES.get(featureId);
        MinecraftVersion version = MinecraftVersion.current();

        if (support != null)
        {
            return support.matches(version);
        }

        if (version.isUnknown())
        {
            return false;
        }

        return version.isBetween(VERIFIED_MIN, VERIFIED_MAX_EXCLUSIVE);
    }

    /** 不可用原因（可用时返回 null）。 */
    public static String unsupportedReason(String featureId)
    {
        if (isSupported(featureId))
        {
            return null;
        }

        Support support = OVERRIDES.get(featureId);

        if (support != null && support.note() != null)
        {
            return support.note();
        }

        return "本版本（" + MinecraftVersion.current().raw() + "）尚未验证，已默认标记为不可用";
    }

    /** 启动汇总：统计当前版本下有多少功能可用/不可用，并列出不可用的少数几个。 */
    public static void logSummary()
    {
        try
        {
            int supported = 0;
            int unsupported = 0;
            java.util.List<String> sample = new java.util.ArrayList<>();

            for (IConfigBase config : XTweakConfigs.Features.OPTIONS)
            {
                if (config == null)
                {
                    continue;
                }

                if (isSupported(config.getName()))
                {
                    supported++;
                }
                else
                {
                    unsupported++;

                    if (sample.size() < 5)
                    {
                        sample.add(config.getName());
                    }
                }
            }

            XtweakLog.info("版本能力表", "汇总",
                    "Minecraft " + MinecraftVersion.current().raw()
                            + " | 可用 " + supported + " 项 / 不可用 " + unsupported + " 项"
                            + (unsupported == 0 ? "" : " | 例：" + String.join(", ", sample)));
        }
        catch (Throwable ignored)
        {
            // 能力表只是诊断信息，绝不能影响启动。
        }
    }
}