package ink.xiuming.xtweak.feature.opt;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ModRequirements;

/**
 * <b>优化 / QoL 分组的状态登记</b>。
 *
 * <p>两类「按条件可用」：</p>
 * <ul>
 *   <li>子设置只在父开关打开时可调（与工程里其它功能的子设置同一做法，
 *       见 {@link ConfigAvailability}）；</li>
 *   <li>软依赖功能的开关与子项，在对应模组没装时置灰（同时由
 *       {@code ConfigBooleanHotkeyedRequired} 负责「标红 + 压不回 true」，
 *       两者配合：红色说明缺什么，灰色说明当前不可操作）。</li>
 * </ul>
 *
 * <p>本类在 {@code XTweakConfigs.Features} 的静态块末尾调用一次；
 * 登记只发生一次，不会随配置界面重开反复注册。</p>
 */
public final class OptAvailability
{
    private static boolean installed;

    private OptAvailability()
    {
    }

    /** 幂等安装。 */
    public static void install()
    {
        if (installed)
        {
            return;
        }

        installed = true;

        // 展示框优化的子设置：父开关关闭时置灰（值不收敛，重新打开后仍是上次的设置）
        ConfigAvailability.register(PersonalConfig.ItemFrameOptimization.MODE,
                () -> XTweakConfigs.Features.ITEM_FRAME_OPTIMIZATION.getBooleanValue());
        ConfigAvailability.register(PersonalConfig.ItemFrameOptimization.HIDE_FIRE,
                () -> XTweakConfigs.Features.ITEM_FRAME_OPTIMIZATION.getBooleanValue());

        // 软依赖：没装 MiniHUD / Litematica 时置灰（Required 开关同时会标红、禁止开启）
        ConfigAvailability.register(XTweakConfigs.Features.OPT_MINI_HUD,
                () -> ModRequirements.isLoaded("minihud"));
        ConfigAvailability.register(XTweakConfigs.Features.ASYNC_LITEMATICA_LOAD,
                () -> ModRequirements.isLoaded("litematica"));

        // 延迟到游戏 tick 里执行「等 Iris 就绪后注册调试管线」（配置初始化早于 Iris 初始化）
        OptRuntimeTicker.register();
    }
}
