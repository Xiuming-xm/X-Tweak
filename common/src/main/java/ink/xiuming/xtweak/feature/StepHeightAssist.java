package ink.xiuming.xtweak.feature;

import ink.xiuming.xtweak.config.ConfigEnums;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 步高增强 —— 直接改写玩家的 {@code STEP_HEIGHT} 属性，让玩家一步能跨上更高的台阶。
 *
 * <p><b>做法</b>：不做任何 mixin，而是在每 tick 的钩子里重设属性：</p>
 *
 * <pre>
 * prevStepHeight = mc.player.maxUpStep();                             // 记下原值，便于还原
 * mc.player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(height); // 写入目标步高
 * </pre>
 *
 * <p>1.21.11 官方映射下的名字（javap 已核）：{@code EntityAttributes} 在本版不存在，
 * 等价物是 {@code Attributes.STEP_HEIGHT}（{@code public static final Holder&lt;Attribute&gt; STEP_HEIGHT}，
 * intermediary {@code field_47761}）；{@code getStepHeight()} 在官方映射里叫
 * {@code Entity.maxUpStep()}（{@code public float maxUpStep()}，intermediary {@code method_49476}）。
 * 属性实例由 {@code LivingEntity.getAttribute(Holder)}（{@code method_5996}）取得，
 * 值的读写是 {@code AttributeInstance.getBaseValue()/setBaseValue(double)}
 * （{@code method_6201} / {@code method_6192}）。</p>
 *
 * <h2>分级上限（作弊模式）—— 不作弊时直接锁定 1.0（需求 #5）</h2>
 *
 * <ul>
 *   <li>{@code stepHeightCheatMode} <b>关闭</b>（默认）→ 步高被<b>强制锁定</b>在
 *       <b>1.0 格</b>（{@link #MAX_STEP_HEIGHT_NO_CHEAT}）：配置项本身也<b>不允许调整</b>
 *       —— 界面上那一行被 {@code options/ConfigAvailability} 置灰、点不动、也输入不进去
 *       （禁用逻辑在 {@code gui.XTweakWidgetConfigOption}）；</li>
 *   <li>{@code stepHeightCheatMode} <b>打开</b> → 恢复可编辑，上限 <b>5.0 格</b>
 *       （{@link #MAX_STEP_HEIGHT_CHEAT}）。</li>
 * </ul>
 *
 * <p>「锁定」在三处落实：</p>
 * <ol>
 *   <li><b>界面</b>—— 非作弊时这一行的所有输入被吞掉、按钮被禁用，
 *       而且建行之前会先执行一次「锁定动作」（把值写成 1.0），
 *       所以界面上显示的恒等于真正生效的值；</li>
 *   <li><b>写入属性时</b>（{@link #onClientTick()}）—— 目标值每次都按当前档位的上限钳制，
 *       所以哪怕配置文件被人手改成 9.0，实际生效的也不会超过当前档位；</li>
 *   <li><b>档位切换 / 首次 tick 时</b>（{@link #clampConfiguredHeightToCurrentRange()}）——
 *       非作弊时把<b>配置里存着的值</b>写成 1.0，作弊时只按 {@code [0, 5]} 钳制。</li>
 * </ol>
 *
 * <p><b>作弊档不会重置玩家设的值</b>：在作弊档里只削超过 5.0 的那一段，
 * 区间内的值（0.0 ~ 5.0，含老版本遗留的 1.25 / 1.5）原样保留。
 * 反过来，<b>关闭作弊模式会把步高收敛成 1.0</b> —— 这正是「非作弊时强制锁定在 1」的要求，
 * 与改造前的「只钳上限，0.5 这类低于 1.0 的值原样留着」不同，已同步写进配置说明与语言文件。</p>
 *
 * <p><b>为什么不注入 {@code Entity.maxUpStep()}</b>：javap 显示它每次被调用都现读
 * {@code getAttributeValue(Attributes.STEP_HEIGHT)}（偏移 0-8），而它被碰撞、寻路、渲染多处调用；
 * 更重要的是服务端也在跑同一份代码、读本身该实体属性，只改客户端返回值会变成
 * “客户端认为能上去、服务端的 AABB 却还插在方块里”。<b>改属性</b>在客户端只影响本地
 * {@code Entity.move()} 的抬升分支，服务端根本不重算玩家物理（{@code Player.isEffectiveAi()} 在服务端为 false），
 * 所以本功能既有效又不会把服务端搞糊涂。副作用是属性对所有 {@code LivingEntity} 都生效，
 * 因此这里只改 {@code Minecraft.player} 这一个实例。</p>
 *
 * <p><b>与常见的两处差异</b>（都是为了“关掉后完全回到原版”）：</p>
 * <ol>
 *   
 *   <li>只有本功能真的把属性改成过非原值（{@link #overridden}）才去还原，
 *       否则未开启时完全不碰属性 —— 原值在玩家实例变化（重生 / 换维度）时重新记录。</li>
 * </ol>
 *
 * <p><b>纯客户端</b>：属性只存在客户端实体上，不发任何包；离开世界后实体连同属性一起消失，
 * 这里只清掉跟踪状态。</p>
 */
public final class StepHeightAssist
{
    /** 日志里的功能名 */
    private static final String FEATURE = "步高增强";

    /** 故障隔离用的功能标识（= 配置文件名 {@code stepHeight}） */
    private static final String FEATURE_ID = "stepHeight";

    /** 不作弊档的硬上限 —— 同时也是<b>锁定值</b>：不开启作弊模式时步高被强制钉在它上面。 */
    private static final double MAX_STEP_HEIGHT_NO_CHEAT = 1.0D;

    /** 作弊档的硬上限（与配置里声明的 max 一致，配置 JSON 被手工改大时兜底）。 */
    private static final double MAX_STEP_HEIGHT_CHEAT = 5.0D;

    /** 下限（与配置里声明的 min 一致）。 */
    private static final double MIN_STEP_HEIGHT = 0.0D;

    private static final double EPSILON = 1.0E-6D;

    /** 当前正在被照看的玩家实例；换人（重生 / 换维度）就要重新记录原值。 */
    private static LocalPlayer trackedPlayer;

    /** 记录下来的“原版步高”基础值，用于关闭 / 未生效时还原。 */
    private static double originalBaseValue = Double.NaN;

    /** 我们是否已经把属性改成过非原值 —— 只有改过才需要还原。 */
    private static boolean overridden;

    /** 上一次见到的作弊模式；首次 tick 也当作“切换过”，好把存量值钳进当前档位。 */
    private static boolean lastCheatMode;

    /** 是否已经见过一次作弊模式（首次 tick 为 false，强制钳制一次存量值）。 */
    private static boolean cheatModeSeen;

    private StepHeightAssist()
    {
    }

    /** 当前档位的步高上限：不作弊 {@code 1.0}（也正是锁定值），作弊 {@code 5.0}。 */
    public static double maxStepHeight()
    {
        return PersonalConfig.StepHeight.CHEAT_MODE.getBooleanValue()
                ? MAX_STEP_HEIGHT_CHEAT
                : MAX_STEP_HEIGHT_NO_CHEAT;
    }

    /**
     * 把<b>配置里存着的</b>步高按当前档位收敛并写回。
     *
     * <p>两种档位两种语义（需求 #5）：</p>
     * <ul>
     *   <li><b>不作弊</b>（默认）—— 步高被<b>强制锁定</b>在
     *       {@link #MAX_STEP_HEIGHT_NO_CHEAT}（1.0 格）：不管配置里存着什么
     *       （上次作弊档留下的 5.0、手改 JSON 的 0.5），一律写成 1.0。
     *       界面上这一项同时不可编辑（见 {@code options/ConfigAvailability}），
     *       所以「显示值 = 生效值 = 1.0」；</li>
     *   <li><b>作弊</b> —— 只把超出区间 {@code [0, 5]} 的值钳回来，
     *       区间内的值（含用户自己设的 2.5）一个字节都不动。</li>
     * </ul>
     *
     * <p>只在档位切换与首次 tick 时调用（用静态缓存发现「变化」，
     * 所以不需要在配置文件或 GUI 上挂钩子；即使玩家手改 JSON，也会在第一次 tick 被收敛）。</p>
     *
     * @return 是否真的改动了配置值
     */
    public static boolean clampConfiguredHeightToCurrentRange()
    {
        double value = PersonalConfig.StepHeight.HEIGHT.getDoubleValue();
        boolean cheatMode = PersonalConfig.StepHeight.CHEAT_MODE.getBooleanValue();

        // 不作弊：直接锁定到 1.0（是「锁定」而不是「钳上限」—— 低于 1.0 的存量值同样收敛）
        double target = cheatMode
                ? Mth.clamp(value, MIN_STEP_HEIGHT, MAX_STEP_HEIGHT_CHEAT)
                : MAX_STEP_HEIGHT_NO_CHEAT;

        if (Math.abs(target - value) > EPSILON)
        {
            PersonalConfig.StepHeight.HEIGHT.setDoubleValue(target);
            XtweakLog.debug(FEATURE, cheatMode ? "档位钳制" : "非作弊锁定",
                    "步高 {} → {}（{}）", value, target,
                    cheatMode
                            ? "超出作弊档区间 [" + MIN_STEP_HEIGHT + ", " + MAX_STEP_HEIGHT_CHEAT + "]，已钳制"
                            : "不开启作弊模式时步高锁定为 1.0");

            return true;
        }

        return false;
    }

    /**
     * 每个客户端玩家 tick 调一次（由 {@code LocalPlayerTickMixin} 在
     * {@code LocalPlayer.tick()} 的 TAIL 处驱动，即玩家 {@code aiStep()->travel()->move()}
     * 已经跑完、位置包也已经发出去之后；下一 tick 的移动才会用上新步高）。
     */
    public static void onClientTick()
    {
        // 每 tick 由 Mixin 直接驱动：出错必须隔离在本功能内，不能冒到 Minecraft.tick() 顶层
        FeatureGuard.run(FEATURE_ID, "每 tick 同步步高", StepHeightAssist::tickInternal);
    }

    private static void tickInternal()
    {
        // 档位切换（含首次 tick）时把配置里的存量值收敛到当前档位：
        // 不作弊 → 锁定 1.0；作弊 → 只按 [0, 5] 钳制。避免界面值与生效值不一致
        syncCheatModeRange();

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null)
        {
            // 已经离开世界：实体连同属性一起没了，清掉跟踪状态即可
            trackedPlayer = null;
            originalBaseValue = Double.NaN;
            overridden = false;
            return;
        }

        AttributeInstance attribute = player.getAttribute(Attributes.STEP_HEIGHT);

        if (attribute == null)
        {
            // javap：getAttribute 的返回可空（属性没注册到该实体时），按同类逻辑的写法判空兜底
            return;
        }

        if (player != trackedPlayer)
        {
            trackedPlayer = player;
            originalBaseValue = attribute.getBaseValue();
            overridden = false;
            XtweakLog.debug(FEATURE, "记录原值", "玩家实例变化 → 记录步高原值 {}（关闭功能时按它还原）", originalBaseValue);
        }

        if (isActive(player))
        {
            // 双重保护：配置值已在档位切换时钳过，这里再按当前档位的上限钳一次
            double target = Mth.clamp(PersonalConfig.StepHeight.HEIGHT.getDoubleValue(),
                    MIN_STEP_HEIGHT, maxStepHeight());

            // 值和目标不同才写：其它模组 / 状态覆盖了 AttributeInstance 时这里会被拉回来
            if (Math.abs(attribute.getBaseValue() - target) > EPSILON)
            {
                attribute.setBaseValue(target);
                overridden = true;
                // 状态变化时一条：目标值没变就不打（避免「别的模组每 tick 抢属性」把我们变成刷屏源）
                XtweakLog.debugOnStateChange("stepHeight.applied", FEATURE, "写入步高", target,
                        "步高设为 {}（已按当前档位上限钳制）", target);
            }
        }
        else if (overridden)
        {
            attribute.setBaseValue(originalBaseValue);
            overridden = false;
            XtweakLog.debugOnStateChange("stepHeight.applied", FEATURE, "还原步高", "restored",
                    "步高还原为 {}（功能未生效 / 已关闭）", originalBaseValue);
        }
    }

    /**
     * 作弊模式变化（含第一次 tick）时，把配置里存着的步高收敛到当前档位
     * —— 不作弊时锁定 1.0，作弊时按 {@code [0, 5]} 钳制。
     *
     * <p>用一个静态缓存来发现「变化」，因此不需要在配置文件或 GUI 上挂钩子；
     * 即使玩家手改 JSON，也会在第一次 tick 被钳制。</p>
     */
    private static void syncCheatModeRange()
    {
        boolean cheatMode = PersonalConfig.StepHeight.CHEAT_MODE.getBooleanValue();

        if (cheatModeSeen == false || cheatMode != lastCheatMode)
        {
            cheatModeSeen = true;
            lastCheatMode = cheatMode;

            clampConfiguredHeightToCurrentRange();
        }
    }

    /**
     * 生效时机判定（按同类逻辑 {@code Step.ActiveWhen} 的三档）。
     *
     * <p>潜行判定用 {@code Entity.isShiftKeyDown()}（{@code method_5715}），
     * 即 Yarn 的 {@code isSneaking()}，与常见的 {@code mc.player.isSneaking()} 语义一致。</p>
     */
    private static boolean isActive(LocalPlayer player)
    {
        if (XTweakConfigs.Features.STEP_HEIGHT.getBooleanValue() == false)
        {
            return false;
        }

        boolean sneaking = player.isShiftKeyDown();
        ConfigEnums.StepHeightTiming timing = (ConfigEnums.StepHeightTiming) PersonalConfig.StepHeight.ACTIVE_WHEN.getOptionListValue();

        if (timing == ConfigEnums.StepHeightTiming.SNEAKING)
        {
            return sneaking;
        }

        if (timing == ConfigEnums.StepHeightTiming.NOT_SNEAKING)
        {
            return sneaking == false;
        }

        return true;
    }
}
