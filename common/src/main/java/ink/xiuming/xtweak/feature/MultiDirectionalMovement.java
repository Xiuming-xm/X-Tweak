package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 全向移动 —— 允许玩家朝任意方向冲刺（侧向、后退、斜向），而不只是朝视线正前方。
 *
 * <p>原版通过 {@code ClientInput#hasForwardImpulse()} 判断“是否有前进输入”，
 * 该判断同时用于开始冲刺与维持冲刺，因此侧向/后退移动时会掉出冲刺状态。
 * 本功能在客户端把这个判断放宽为“任意方向有输入”。</p>
 *
 * <h2>速度设置：作弊模式 + 两套互不影响的数值</h2>
 *
 * <ul>
 *   <li><b>不作弊</b>（{@code multiDirectionalCheatMode} 关闭，<b>默认</b>）——
 *       所有方向统一按原版速度 <b>1.0</b> 处理，即完全不做速度修正；
 *       界面上与速度有关的子设置也全部隐藏（见
 *       {@link PersonalConfig.MultiDirectionalMovement} 里的 {@code ConfigVisibility} 注册）。</li>
 *   
 *         

 *   </li>
 * </ul>
 *
 * <p><b>两套数值互不影响</b>：它们分别存在两组彼此独立的配置项里
 * （{@code multiDirectionalSharedSpeed} 与 {@code multiDirectionalForward} 等 8 项），
 * 本类<b>只读不写</b> —— 切类型、切作弊模式都不会改动任何一套的值，
 * 改其中一套的数值也不会动到另一套。</p>
 *
 * <p>纯客户端实现，不会向服务端发送任何额外数据包。</p>
 */
public final class MultiDirectionalMovement
{
    private static final double EPSILON = 1.0E-5D;

    private MultiDirectionalMovement()
    {
    }

    /**
     * @return 全向移动开关是否开启
     */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MULTI_DIRECTIONAL_MOVEMENT.getBooleanValue();
    }

    /**
     * @return 作弊模式是否开启（关闭时所有方向统一按原版 1.0，且不读任何速度配置）
     */
    public static boolean isCheatMode()
    {
        return PersonalConfig.MultiDirectionalMovement.CHEAT_MODE.getBooleanValue();
    }

    /**
     * @return 当前是否使用「独立方向设置」那一套（作弊模式 + 类型为独立方向）
     */
    public static boolean usesPerDirectionSettings()
    {
        return isCheatMode() && getSettingType() == ConfigEnums.DirectionalSpeedSettingType.DIRECTIONAL;
    }

    /**
     * @return 当前选的「类型」（读不到时按「全向设置」处理，与配置默认值一致）
     */
    public static ConfigEnums.DirectionalSpeedSettingType getSettingType()
    {
        Object value = PersonalConfig.MultiDirectionalMovement.SETTING_TYPE.getOptionListValue();

        return value instanceof ConfigEnums.DirectionalSpeedSettingType type
                ? type
                : ConfigEnums.DirectionalSpeedSettingType.OMNI;
    }

    /**
     * 所有方向统一使用的那一个倍率。
     *
     * <p>不作弊时恒为原版 <b>1.0</b>（<b>不读</b> {@code multiDirectionalSharedSpeed}，
     * 所以不作弊期间改不了速度）；作弊 + 全向设置时读那一项配置。</p>
     */
    public static double unifiedMultiplier()
    {
        return isCheatMode() ? PersonalConfig.MultiDirectionalMovement.MULTI_DIRECTIONAL_SHARED_SPEED.getDoubleValue() : 1.0D;
    }

    /**
     * @return 当前生效的倍率是否不是 1.0（用于跳过无意义的速度修正）
     */
    public static boolean hasCustomSpeed()
    {
        if (isCheatMode() == false)
        {
            return false;
        }

        if (usesPerDirectionSettings() == false)
        {
            return !isNear(unifiedMultiplier(), 1.0D);
        }

        return !isNear(PersonalConfig.MultiDirectionalMovement.FORWARD_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.BACKWARD_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.LEFT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.RIGHT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.FORWARD_LEFT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.FORWARD_RIGHT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.BACKWARD_LEFT_MULTIPLIER.getDoubleValue(), 1.0D)
                || !isNear(PersonalConfig.MultiDirectionalMovement.BACKWARD_RIGHT_MULTIPLIER.getDoubleValue(), 1.0D);
    }

    /**
     * 根据本地移动输入取出对应的方向速度倍率。
     *
     * <p>不作弊 → 恒为 1.0；作弊 + 全向设置 → 那一个数值；作弊 + 独立方向设置 → 分方向倍率。</p>
     *
     * @param forward 前进输入（{@code moveVector.y}，正数为前）
     * @param side    侧移输入（{@code moveVector.x}，正数为左）
     * @return 该方向的速度倍率
     */
    public static double directionMultiplier(double forward, double side)
    {
        if (usesPerDirectionSettings() == false)
        {
            return unifiedMultiplier();
        }

        boolean movingForward = forward > EPSILON;
        boolean movingBackward = forward < -EPSILON;
        boolean movingLeft = side > EPSILON;
        boolean movingRight = side < -EPSILON;

        if (movingForward && movingLeft)
        {
            return PersonalConfig.MultiDirectionalMovement.FORWARD_LEFT_MULTIPLIER.getDoubleValue();
        }
        if (movingForward && movingRight)
        {
            return PersonalConfig.MultiDirectionalMovement.FORWARD_RIGHT_MULTIPLIER.getDoubleValue();
        }
        if (movingBackward && movingLeft)
        {
            return PersonalConfig.MultiDirectionalMovement.BACKWARD_LEFT_MULTIPLIER.getDoubleValue();
        }
        if (movingBackward && movingRight)
        {
            return PersonalConfig.MultiDirectionalMovement.BACKWARD_RIGHT_MULTIPLIER.getDoubleValue();
        }
        if (movingBackward)
        {
            return PersonalConfig.MultiDirectionalMovement.BACKWARD_MULTIPLIER.getDoubleValue();
        }
        if (movingLeft)
        {
            return PersonalConfig.MultiDirectionalMovement.LEFT_MULTIPLIER.getDoubleValue();
        }
        if (movingRight)
        {
            return PersonalConfig.MultiDirectionalMovement.RIGHT_MULTIPLIER.getDoubleValue();
        }

        return PersonalConfig.MultiDirectionalMovement.FORWARD_MULTIPLIER.getDoubleValue();
    }

    /**
     * @return 输入向量是否表示“有移动”
     */
    public static boolean hasMovementInput(double forward, double side)
    {
        return (forward * forward + side * side) > 1.0E-7D;
    }

    private static boolean isNear(double a, double b)
    {
        return Math.abs(a - b) < EPSILON;
    }
}
