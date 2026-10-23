package ink.xiuming.xtweak.feature.litematica;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>生存全投影功能</b>（操作类，Litematica 联动）。
 *
 * <h2>原版的限制</h2>
 *
 * <p>Litematica 的「工具模式」共 <b>9 个</b>，但其中 6 个被标成「仅创造可用」，
 * 于是生存模式下只能在这 3 个之间循环：区域选择 / 投影放置 / 重建。</p>
 *
 * <p>判定只有一处（javap 实测，Litematica 0.26.16）：
 * {@code fi.dy.masa.litematica.tool.ToolMode#cycle(Player, boolean)} ——</p>
 *
 * <pre>
 *   5: invokestatic  EntityUtils.isCreativeMode(Player)  → 存到局部变量 isCreative
 *   ...
 *  74: iload isCreative / 76: ifne 87              ← 创造 ⇒ 直接接受这个模式
 *  79: aload loopMode / 81: getfield creativeOnly:Z
 *  84: ifne 90                                      ← 非创造 且 creativeOnly ⇒ 跳过
 *  87: aload loopMode / 89: areturn                 ← 返回这个模式
 * </pre>
 *
 * <p>判定量是 {@code player.getAbilities().instabuild}（创造模式），
 * <b>不是 OP 权限等级、也不是任何配置项</b> —— 全 jar 常量池里
 * {@code creativeOnly} 只出现在 {@code ToolMode.class}。</p>
 *
 * <h2>本功能做什么 / 不做什么</h2>
 *
 * <ul>
 *   <li><b>做</b>：把那次 {@code creativeOnly} 的读取结果在开关打开时改成 {@code false}
 *       ⇒ 生存模式下 9 个模式都能切。</li>
 *   <li><b>不做</b>：不伪造权限、不写 {@code PlayerAbilities}、不发任何包。
 *       需要 OP 的操作（填充 / 粘贴 / 移动 / 删除等）在执行时仍由 Litematica 自己的
 *       {@code ToolUtils} / {@code SchematicPlacementManager} 检查创造模式，
 *       服务端命令也仍按权限拒绝 —— 那就是「跟原版一样命令输入失败」，符合预期。</li>
 * </ul>
 *
 * <p><b>软依赖</b>：没装 Litematica 时本功能<b>无法开启</b>
 * （配置项是 {@code ConfigBooleanHotkeyedRequired}，要求 {@code litematica} 模组），
 * 对应的 mixin 也由 {@code OptMixinPlugin} 拦在门外，不会因为找不到类而报错。</p>
 */
public final class SurvivalToolModes
{
    private SurvivalToolModes()
    {
    }

    /** 开关是否打开（默认 false，且没装 Litematica 时压不回 true）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SURVIVAL_TOOL_MODES.getBooleanValue();
    }
}
