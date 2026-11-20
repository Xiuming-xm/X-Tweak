package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class RidingBarsKeeper
{
    private static final String FEATURE = "骑乘数值条";

    private RidingBarsKeeper()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.LEAVE_MY_BARS_ALONE.getBooleanValue();
    }

    public static boolean experienceBar()
    {
        return isEnabled() && PersonalConfig.RidingBarsConfig.EXPERIENCE_BAR.getBooleanValue();
    }

    public static boolean foodLevel()
    {
        return isEnabled() && PersonalConfig.RidingBarsConfig.FOOD_LEVEL.getBooleanValue();
    }

    public static boolean useReservedFoodRow(boolean vehicleHasHearts)
    {
        return foodLevel() && vehicleHasHearts;
    }

    public static void logOnce()
    {
        FeatureGuard.run("ridingBarsKeeper", "首次生效自证", () ->
                XtweakLog.once("ridingBarsKeeper.firstApply", FEATURE, "首次生效",
                        "骑乘时也强制显示数值条已生效 —— ① 骑乘且未蓄力跳时经验条不再被跳跃条顶掉；"
                                + "② 载具自己也显示血量时（原版会整段跳过饥饿条）补画玩家自己的饥饿条，"
                                + "并把载具心形与氧气泡整体上移一行让出该行（纯客户端，只改 HUD 布局与选条逻辑）"));
    }
}
