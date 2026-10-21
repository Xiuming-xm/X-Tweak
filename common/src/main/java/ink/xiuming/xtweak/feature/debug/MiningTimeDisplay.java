package ink.xiuming.xtweak.feature.debug;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ThresholdMining;
import ink.xiuming.xtweak.feature.XtweakLog;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * <b>显示挖掘耗时</b>（调试）—— 挖完一个方块后报出「逐层叠加」的耗时分解。
 *
 * <h2>为什么必须事件驱动，不能轮询</h2>
 *
 * <p>用户实测：「用镐子<b>秒破</b>的方块不显示实际耗时」。根因是<b>秒破的时序</b>：</p>
 *
 * <pre>
 * tick N:
 *   MultiPlayerGameMode.startDestroyBlock(pos)   ← 内部 predict，进度直接 1.0
 *   ...同一次调用里就 destroyBlock 完成...
 *   isDestroying 从未在我们的轮询点被观测到 true
 * tick N 末尾（上一版的轮询点）: isDestroying == false  ⇒ 误判"没在挖"
 * </pre>
 *
 * <p>「正在挖」在秒破时<b>持续 0 个 tick 边界</b>，轮询必然看不到。
 * 所以改成由 {@code mixin/debug/MiningTimeDisplayMixin} 直接钩原版入口做事件驱动。</p>
 *
 * <h2>原版 {@code Player.getDestroySpeed} 的真实叠加顺序（javap 实测）</h2>
 *
 * <pre>
 *  0-11:  f = 手持物品.getDestroySpeed(state)      // 工具基础速度（空手=1）
 * 12-28:  if (f &gt; 1) f += 效率附魔属性            // 只做加法，且只在 f&gt;1 时
 * 29-51:  if (急迫) f *= 1 + (等级+1) * 0.2
 * 52-125: if (挖掘疲劳) f *= 0.3 / 0.09 / 0.0027 / 8.1E-4
 * 126-136: f *= BLOCK_BREAK_SPEED 属性
 * 137-160: if (接触水) f *= SUBMERGED_MINING_SPEED
 * 161-173: if (!onGround) f /= 5                  // 空中硬惩罚
 * </pre>
 *
 * <p>再经 {@code BlockBehaviour.method_9594}（字节码 37-48）：
 * {@code progress = getDestroySpeed(state) / hardness / (工具正确 ? 30 : 100)}，
 * 耗时 {@code = ceil(1 / progress)}。</p>
 *
 * <h2>输出</h2>
 *
 * <p>动作栏一行摘要 + 聊天栏逐层明细（动作栏同一刻只能显示最后一条，明细必须走聊天栏）。</p>
 *
 * <pre>
 * 动作栏：石头 10t→10t
 * 聊天栏：【挖掘耗时】石头（硬度 1.50，工具正确）
 *          基线 空手            160t
 *          + 工具 铁镐          -140t → 20t
 *          + 效率附魔 +18.00    -16t  → 4t
 *          × 急迫 II            -2t   → 2t
 *          ÷ 空中惩罚 ×5        +8t   → 10t
 *          = 原版预期 10t ｜ 实际 10t
 * </pre>
 */
public final class MiningTimeDisplay
{
    private static final String LOG_TAG = "显示挖掘耗时";

    /** 空中硬惩罚除数（{@code Player.getDestroySpeed} 偏移 169 的 {@code ldc 5.0f; fdiv}）。 */
    private static final float AIR_DIVISOR = 5.0F;

    /** 正确工具 / 空手的基础除数（{@code BlockBehaviour.method_9594} 偏移 28-33）。 */
    private static final float DIVISOR_CORRECT_TOOL = 30.0F;
    private static final float DIVISOR_WRONG_TOOL = 100.0F;

    /** 挖掘疲劳各等级系数（偏移 100-118 的 tableswitch）。 */
    private static final float FATIGUE_0 = 0.3F;
    private static final float FATIGUE_1 = 0.09F;
    private static final float FATIGUE_2 = 0.0027F;
    private static final float FATIGUE_3PLUS = 8.1E-4F;

    /**
     * 连续多少个 tick 没有新的挖掘调用就认为「这次挖掘被放弃了」。
     *
     * <p>秒破只有 1 次调用，所以不能设 0；挖到一半松手时也不该永远挂着。</p>
     */
    private static final long STALE_TICKS = 3L;

    /** 当前是否启用。 */
    public static boolean isEnabled()
    {
        try
        {
            return XTweakConfigs.Features.SHOW_MINING_TIME.getBooleanValue();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 计时状态
    // ------------------------------------------------------------------

    private static BlockPos trackedPos;
    private static long startTick;
    private static long lastCallTick;
    private static long ticks;
    private static Breakdown breakdown;

    // ------------------------------------------------------------------
    // 事件入口（由 mixin 调用）
    // ------------------------------------------------------------------

    /** {@code startDestroyBlock} 的 HEAD。 */
    public static void onStartDestroy(BlockPos pos)
    {
        if (pos == null || isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        trackedPos = pos.immutable();
        startTick = ticks;
        lastCallTick = ticks;
        breakdown = Breakdown.of(minecraft.player, minecraft.level, trackedPos);
    }

    /** {@code continueDestroyBlock} 的 HEAD。 */
    public static void onContinueDestroy(BlockPos pos)
    {
        if (pos == null || isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        lastCallTick = ticks;

        if (trackedPos == null || trackedPos.equals(pos) == false)
        {
            trackedPos = pos.immutable();
            startTick = ticks;
            breakdown = Breakdown.of(minecraft.player, minecraft.level, trackedPos);
        }
    }

    /** 挖掘调用之后：方块是否已被挖掉（秒破在这里被捕获）。 */
    public static void afterDestroyCall()
    {
        if (trackedPos == null || breakdown == null || isEnabled() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.level == null)
        {
            return;
        }

        BlockState now = minecraft.level.getBlockState(trackedPos);

        if (now.isAir() || now.getBlock() != breakdown.state.getBlock())
        {
            finish(minecraft.player);
        }
    }

    /** {@code stopDestroyBlock} —— 松手/换目标。 */
    public static void onStopDestroy()
    {
        lastCallTick = ticks;
    }

    /** 每 tick：只做超时清理。 */
    public static void onClientTick()
    {
        ++ticks;

        if (trackedPos == null)
        {
            return;
        }

        if (isEnabled() == false)
        {
            reset();

            return;
        }

        if (ticks - lastCallTick > STALE_TICKS)
        {
            reset();
        }
    }

    // ------------------------------------------------------------------
    // 分解计算
    // ------------------------------------------------------------------

    /** 一次挖掘的完整分解数据（全部在开挖那一刻快照）。 */
    private static final class Breakdown
    {
        BlockState state;
        float hardness;
        boolean correctTool;
        float toolSpeedRaw;
        String heldName;
        float efficiencyBonus;
        float hasteMultiplier = 1.0F;
        int hasteLevel = -1;
        float fatigueMultiplier = 1.0F;
        int fatigueLevel = -1;
        float blockBreakSpeedAttr = 1.0F;
        float submergedAttr = 1.0F;
        boolean touchingWater;
        boolean airborne;
        float progressActual;

        static Breakdown of(LocalPlayer player, ClientLevel level, BlockPos pos)
        {
            Breakdown b = new Breakdown();

            try
            {
                b.state = level.getBlockState(pos);
                b.hardness = b.state.getDestroySpeed(level, pos);
                b.correctTool = player.hasCorrectToolForDrops(b.state);

                ItemStack tool = player.getMainHandItem();
                b.heldName = tool.isEmpty() ? "空手" : tool.getHoverName().getString();
                b.toolSpeedRaw = tool.getDestroySpeed(b.state);

                float efficiency = (float) player.getAttributeValue(Attributes.MINING_EFFICIENCY);
                b.efficiencyBonus = (b.toolSpeedRaw > 1.0F) ? efficiency : 0.0F;

                if (player.hasEffect(MobEffects.HASTE))
                {
                    var haste = player.getEffect(MobEffects.HASTE);

                    if (haste != null)
                    {
                        b.hasteLevel = haste.getAmplifier();
                        b.hasteMultiplier = 1.0F + (b.hasteLevel + 1) * 0.2F;
                    }
                }

                if (player.hasEffect(MobEffects.MINING_FATIGUE))
                {
                    var fatigue = player.getEffect(MobEffects.MINING_FATIGUE);

                    if (fatigue != null)
                    {
                        b.fatigueLevel = fatigue.getAmplifier();
                        b.fatigueMultiplier = switch (b.fatigueLevel)
                        {
                            case 0 -> FATIGUE_0;
                            case 1 -> FATIGUE_1;
                            case 2 -> FATIGUE_2;
                            default -> FATIGUE_3PLUS;
                        };
                    }
                }

                b.blockBreakSpeedAttr = (float) player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
                b.touchingWater = player.isEyeInFluid(FluidTags.WATER);

                if (b.touchingWater)
                {
                    b.submergedAttr = (float) player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
                }

                // 真实离地：用于展示"空中惩罚 ×5"那一层
                b.airborne = player.onGround() == false;

                float speed = b.toolSpeedRaw;
                speed += b.efficiencyBonus;
                speed *= b.hasteMultiplier;
                speed *= b.fatigueMultiplier;
                speed *= b.blockBreakSpeedAttr;

                if (b.touchingWater)
                {
                    speed *= b.submergedAttr;
                }

                float divisor = b.correctTool ? DIVISOR_CORRECT_TOOL : DIVISOR_WRONG_TOOL;

                // 硬度的三种语义（1.21.11 BlockBehaviour.BlockStateBase#getDestroySpeed）：
                //   > 0  正常方块，耗时 = hardness * divisor / speed
                //   = 0  秒破方块（进度与工具无关，瞬间破坏）⇒ 进度直接算满
                //   < 0  不可破坏（基岩之类），多快都挖不动 ⇒ 无法估算
                //
                // 2026-10-21 修正：原来写成 `hardness > 0` 才算，
                // 于是「硬度 0」被归进了「无法估算」—— 但硬度 0 是<b>秒破</b>，
                // 真正「不可破坏」的是<b>负</b>硬度。这两种情况的耗时天差地别。
                float progress;

                if (b.hardness < 0.0F)
                {
                    progress = -1.0F;
                }
                else if (b.hardness == 0.0F)
                {
                    progress = 1.0F;
                }
                else
                {
                    progress = speed > 0.0F ? speed / b.hardness / divisor : -1.0F;
                }

                if (b.airborne && progress > 0.0F)
                {
                    progress /= AIR_DIVISOR;
                }

                b.progressActual = progress;
            }
            catch (RuntimeException | LinkageError e)
            {
                b.hardness = -1.0F;
                b.progressActual = -1.0F;
            }

            return b;
        }
    }

    // ------------------------------------------------------------------
    // 播报
    // ------------------------------------------------------------------

    private static void finish(LocalPlayer player)
    {
        long actual = Math.max(1L, ticks - startTick + 1L);
        Breakdown b = breakdown;
        long expected = ticksOf(b.progressActual);

        StringBuilder bar = new StringBuilder();
        bar.append(nameOf(b.state)).append(' ');

        if (expected > 0)
        {
            bar.append(expected).append("t→");
        }

        bar.append(actual).append('t');

        List<String> lines = buildBreakdown(b, expected, actual);

        try
        {
            player.displayClientMessage(
                    Component.literal(bar.toString()).withStyle(ChatFormatting.AQUA), true);

            for (String line : lines)
            {
                player.displayClientMessage(
                        Component.literal(line).withStyle(ChatFormatting.GRAY), false);
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 播报失败不影响功能。
        }

        XtweakLog.debug(LOG_TAG, "耗时", "{} ｜ 预期={}t 实际={}t", nameOf(b.state), expected, actual);

        reset();
    }

    /** 逐层分解：每步正向独立重算，不做反推。 */
    private static List<String> buildBreakdown(Breakdown b, long expected, long actual)
    {
        List<String> out = new ArrayList<>();
        out.add("【挖掘耗时】" + nameOf(b.state)
                + "（硬度 " + num(b.hardness)
                + (b.correctTool ? "，工具正确" : "，工具不对") + "）");

        if (b.hardness < 0.0F)
        {
            // 负硬度 = 不可破坏（基岩之类）。另外「读取失败」时也会落到这里
            // （见 breakdown() 的 catch 分支），所以文案不能把话说死。
            out.add("  硬度为负 —— 不可破坏或无法读取，无法估算");

            return out;
        }

        if (b.hardness == 0.0F)
        {
            // 硬度 0 = 秒破：进度与工具无关，瞬间破坏，不耗时。
            out.add("  硬度为 0 —— 秒破（瞬间破坏），不耗时");

            return out;
        }

        float divisor = b.correctTool ? DIVISOR_CORRECT_TOOL : DIVISOR_WRONG_TOOL;

        float speed = 1.0F;
        long prev = ticksOfSpeed(speed, b.hardness, divisor);
        out.add("  基线 空手" + pad(prev));

        if (b.toolSpeedRaw > 1.0F)
        {
            speed = b.toolSpeedRaw;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("+ 工具 " + b.heldName, t, prev));
                prev = t;
            }
        }

        if (b.efficiencyBonus > 0.0F)
        {
            speed += b.efficiencyBonus;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("+ 效率附魔 +" + num(b.efficiencyBonus), t, prev));
                prev = t;
            }
        }

        if (b.hasteLevel >= 0)
        {
            speed *= b.hasteMultiplier;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("× 急迫 " + levelRoman(b.hasteLevel + 1)
                        + "（×" + num(b.hasteMultiplier) + "）", t, prev));
                prev = t;
            }
        }

        if (b.fatigueLevel >= 0)
        {
            speed *= b.fatigueMultiplier;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("× 挖掘疲劳 " + levelRoman(b.fatigueLevel + 1)
                        + "（×" + num(b.fatigueMultiplier) + "）", t, prev));
                prev = t;
            }
        }

        if (Math.abs(b.blockBreakSpeedAttr - 1.0F) > 0.001F)
        {
            speed *= b.blockBreakSpeedAttr;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("× 方块破坏速度 ×" + num(b.blockBreakSpeedAttr), t, prev));
                prev = t;
            }
        }

        if (b.touchingWater && Math.abs(b.submergedAttr - 1.0F) > 0.001F)
        {
            speed *= b.submergedAttr;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("× 水下挖掘 ×" + num(b.submergedAttr), t, prev));
                prev = t;
            }
        }

        if (b.airborne)
        {
            speed /= AIR_DIVISOR;

            long t = ticksOfSpeed(speed, b.hardness, divisor);

            if (t != prev)
            {
                out.add(row("÷ 空中惩罚 ×5", t, prev));
                prev = t;
            }
        }

        out.add("  = 原版预期 " + (expected > 0 ? expected + "t" : "?")
                + " ｜ 实际 " + actual + "t");

        if (expected > 0 && actual != expected)
        {
            long delta = expected - actual;

            out.add("  实际" + (delta > 0 ? "快 " : "慢 ") + Math.abs(delta) + "t");
        }

        return out;
    }

    /** 由速度算 tick。 */
    private static long ticksOfSpeed(float speed, float hardness, float divisor)
    {
        if (speed <= 0.0F || hardness <= 0.0F || divisor <= 0.0F)
        {
            return -1L;
        }

        return (long) Math.ceil(hardness * divisor / speed);
    }

    /** 由每 tick 进度算 tick。 */
    private static long ticksOf(float progress)
    {
        if (progress <= 0.0F)
        {
            return -1L;
        }

        return (long) Math.ceil(1.0D / progress);
    }

    /** 基线行对齐填充。 */
    private static String pad(long value)
    {
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < 16; ++i)
        {
            out.append(' ');
        }

        return out.toString() + value + "t";
    }

    /** 一行分解。 */
    private static String row(String label, long now, long before)
    {
        long delta = before - now;
        String change = delta == 0 ? "±0t"
                : (delta > 0 ? "-" + delta + "t" : "+" + (-delta) + "t");

        return "  " + padRight(label, 22) + change + " → " + now + "t";
    }

    /** 按显示宽度右侧补空格（中文按 2 算）。 */
    private static String padRight(String text, int width)
    {
        int visual = 0;

        for (int i = 0; i < text.length(); ++i)
        {
            visual += text.charAt(i) > 0x2E80 ? 2 : 1;
        }

        StringBuilder out = new StringBuilder(text);

        for (int i = visual; i < width; ++i)
        {
            out.append(' ');
        }

        return out.toString();
    }

    private static String num(float value)
    {
        return value < 0.0F ? "?" : String.format(Locale.ROOT, "%.2f", value);
    }

    private static String levelRoman(int level)
    {
        return switch (level)
        {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(level);
        };
    }

    private static String nameOf(BlockState state)
    {
        if (state == null)
        {
            return "?";
        }

        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    private static void reset()
    {
        trackedPos = null;
        breakdown = null;
        startTick = 0L;
        lastCallTick = 0L;
    }

    private MiningTimeDisplay()
    {
    }
}
