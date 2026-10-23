package ink.xiuming.xtweak.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>无冷却弩</b>（特殊类）—— 修/绕过原版 <b>MC-299193</b> 与 <b>MC-306408</b>。
 *
 * <h2>机制（实测）</h2>
 *
 * <p>1.21.x 的"使用冷却"是数据组件：{@code ItemStack.finishUsingItem(...)} →
 * {@code applyAfterUseComponentSideEffects(...)} 读 {@code DataComponents.USE_COOLDOWN} →
 * {@code UseCooldown.apply(...)} → {@code ItemCooldowns.addCooldown(...)}。而弩装好后
 * <b>切槽</b>走的是另一个出口 {@code LivingEntity.releaseUsingItem() → ItemStack.releaseUsing(...)}，
 * <b>不经过</b> {@code applyAfterUseComponentSideEffects} ⇒ {@code addCooldown} 从没被调用。
 * 手速够快就能必现（MC-299193）。</p>
 *
 * <p>本功能的做法：在 {@code ItemCooldowns.addCooldown} 的入口<b>窄条件</b>拦截 ——
 * 只拦"客户端 + 开关开 + 主/副手是弩"，<b>不碰</b>食物/药水/末影珍珠等其它带冷却的物品
 * （那些冷却取消会改变语义，且服务端独立记账会被回滚）。</p>
 *
 * <h2>子项</h2>
 *
 * <ul>
 *   <li><b>提前松手视为充满</b>（MC-306408，默认关）：{@code releaseUsing} 返回"未完成"时，
 *       若剩余时间 ≤ 2 tick 就当作完成 —— 即"差一点点松手"不再退回未装填；</li>
 *   <li><b>显示服务端冷却</b>（默认开）：{@code ClientboundCooldownPacket} 是<b>服务端权威</b>的冷却，
 *       收到时在动作栏打一行「[服务端冷却] … 2.3s」。这是本功能<b>是否被服务端接受</b>的唯一诚实指示器 ——
 *       服务端认了就会显示，没认就不显示。</li>
 * </ul>
 *
 * <p><b>纯客户端</b>：不伪造权限、不发自定义包；服务端若坚持记账，客户端冷却显示会照样出现
 * （那说明仅"本地手感"生效，任务书对此已有预期）。</p>
 */
public final class CrossbowNoCooldown
{
    /** 动作栏提示的最小间隔（毫秒），避免连续包刷屏。 */
    private static final long NOTIFY_INTERVAL_MS = 1000L;

    /** 生效日志只打一次。 */
    private static boolean loggedActive;

    private static long lastNotifyAt;



    private CrossbowNoCooldown()
    {
    }



    /** 诊断文件（每次启动覆盖，最多保留 64 行）。 */
    private static final java.util.List<String> DIAG_LINES = new java.util.ArrayList<>();

    /** 把诊断写进 {@code <gameDir>/xtweak/diag-crossbow.txt}（同时打聊天栏）。 */
    private static void appendDiagFile(String line)
    {
        try
        {
            synchronized (DIAG_LINES)
            {
                if (DIAG_LINES.size() < 64)
                {
                    DIAG_LINES.add(line);
                }

                java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance()
                        .getGameDir().resolve("xtweak");
                java.nio.file.Files.createDirectories(dir);
                java.nio.file.Files.write(dir.resolve("diag-crossbow.txt"), DIAG_LINES,
                        java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        catch (Throwable ignored)
        {
            // 诊断失败不影响游戏。
        }
    }
    /** 时序追踪：每次调用都记一行（最多 64 行），用来还原"首发 vs 后续"的差异。 */
    public static void trace(String line)
    {
        appendDiagFile("T" + System.currentTimeMillis() % 100000L + " " + line);
    }

    /** 已经提示过的诊断键（每个只提示一次）。 */
    private static final java.util.Set<String> DIAG_SHOWN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * <b>可见诊断</b>：把一次拦截尝试写进<b>聊天栏</b>（只写一次/键）。
     *
     * <p>为什么不用日志：实机会话里 {@code XtweakLog.info} 受日志级别开关影响
     * （{@code logLevel} 关掉时 INFO 全丢），排查"到底有没有命中"时不可靠。
     * 聊天栏提示<b>肉眼可见、且会留在历史里</b>，一次测试就能定位。</p>
     */
    public static void diag(String where, ItemStack stack)
    {
        try
        {
            if (DIAG_SHOWN.add(where) == false)
            {
                return;
            }

            Minecraft minecraft = Minecraft.getInstance();

            String item = stack == null || stack.isEmpty() ? "<空>" : stack.getItem().toString();
            boolean crossbow = stack != null && stack.isEmpty() == false
                    && stack.getItem() instanceof net.minecraft.world.item.CrossbowItem;

            appendDiagFile(where + " | item=" + item + " | crossbow=" + crossbow + " | on=" + isEnabled());

            minecraft.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "[X-Tweak·诊断] " + where + " | 物品=" + item + " | 判定弩=" + crossbow
                            + " | 开关=" + isEnabled()), false);
        }
        catch (Throwable ignored)
        {
            // 诊断本身绝不影响游戏。
        }
    }

    /** 上一次自动发射的 tick（防止同一 tick 重复触发）。 */
    private static long lastAutoFireTick = Long.MIN_VALUE;

    /**
     * 自动发射：装满就射。
     *
     * <p>每 tick 由 {@code LocalPlayerAutoFireMixin} 调一次；只在开关+子项都开时动作。
     * 开火走原版 {@code gameMode.useItem(player, hand)} —— 服务端正常处理与校验。</p>
     */
    /**
     * <b>把当前手持的弩补成"已装填"</b>（不进入任何使用状态）。
     *
     * <p>由 {@code CrossbowInstantLoadMixin} 在 {@code Minecraft.startUseItem()} 的 HEAD 调用：
     * 紧接着原版的 {@code use} 就会命中"已装填 ⇒ performShooting"分支，
     * <b>由原版自己发包</b>，服务端正常结算。</p>
     *
     * <p>为什么不在每 tick 主动调用：那会让原版反复起手/取消（抽搐），
     * 且无法解决"发包"问题 —— 只有原版的 {@code use} 才会发包。</p>
     */
    public static void preloadHeldCrossbow(Minecraft minecraft)
    {
        if (isEnabled() == false
                || PersonalConfig.CrossbowNoCooldown.INSTANT_RELOAD.getBooleanValue() == false)
        {
            return;
        }

        if (minecraft == null || minecraft.player == null || minecraft.screen != null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);

            if (stack.isEmpty() || stack.getItem() instanceof net.minecraft.world.item.CrossbowItem == false)
            {
                continue;
            }

            if (net.minecraft.world.item.CrossbowItem.isCharged(stack))
            {
                return;
            }

            try
            {
                ink.xiuming.xtweak.mixin.CrossbowChargeInvoker.xtweak$tryLoadProjectiles(player, stack);
            }
            catch (Throwable ignored)
            {
                // 没有弹药等情况：交给原版流程。
            }

            return;
        }
    }

    /**
     * 每个客户端 tick：处理「自动发射」子项（长按右键连发）。
     *
     * <p><b>不再自己调 performShooting</b>（那不发包，实机表现为"射不出去"）。
     * 自动发射 = 当按住右键且弩已装填时，让原版走一次完整的 {@code startUseItem}
     * （它会先经过 {@link #preloadHeldCrossbow} 补装填，再由原版 {@code use} 发包开火）。</p>
     */
    public static void onClientTick()
    {
        if (isEnabled() == false
                || PersonalConfig.CrossbowNoCooldown.AUTO_FIRE.getBooleanValue() == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.screen != null)
        {
            return;
        }

        if (minecraft.options == null || minecraft.options.keyUse == null
                || minecraft.options.keyUse.isDown() == false)
        {
            return;
        }

        LocalPlayer player = minecraft.player;
        long tick = player.tickCount;

        if (tick == lastAutoFireTick)
        {
            return;
        }

        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);

            if (stack.isEmpty() || stack.getItem() instanceof net.minecraft.world.item.CrossbowItem == false)
            {
                continue;
            }

            // 先补装填，再让原版完整走一次 use（发包开火）。
            preloadHeldCrossbow(minecraft);

            if (net.minecraft.world.item.CrossbowItem.isCharged(stack) && minecraft.gameMode != null)
            {
                lastAutoFireTick = tick;

                try
                {
                    // 走原版发包入口（MultiPlayerGameMode.useItem → ServerboundUseItemPacket）。
                    // 已装填的弩在 use 里会立刻 performShooting 并由服务端结算。
                    minecraft.gameMode.useItem(player, hand);
                }
                catch (Throwable ignored)
                {
                    // 失败就什么都不做，绝不反复起手。
                }
            }

            return;
        }
    }

    /**
     * 这个 tick 要不要把弩的"充能结果"直接当成满。
     *
     * <p>原版 {@code releaseUsing} 里是 {@code power = getPowerForTime(duration - timeLeft)}，
     * 所以<b>只压 duration 是不够的</b>：duration 变小会让"进度"一起变小，松手反而判定不充满
     * （2026-10-23 实机：只剩首次装填仍需等满）。正确做法是把
     * {@code getPowerForTime(...)} 的返回值直接压成 1.0。</p>
     */
    public static boolean shouldForceCharge()
    {
        return isEnabled() && PersonalConfig.CrossbowNoCooldown.INSTANT_RELOAD.getBooleanValue();
    }
    /** 总开关（一级开关 {@code crossbowNoCooldown}，特殊类）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.CROSSBOW_NO_COOLDOWN.getBooleanValue();
    }

    /**
     * 这一次 {@code addCooldown} 要不要取消。
     *
     * <p><b>窄条件</b>：只弩 + 只在客户端。返回 true 时调用方直接 cancel。</p>
     */
    public static boolean shouldCancelCooldown(ItemStack stack)
    {
        if (isEnabled() == false || stack == null || stack.isEmpty())
        {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.level == null || minecraft.level.isClientSide() == false)
        {
            return false;
        }

        // 用 instanceof 而不是 registry 比对：模组弩（继承 CrossbowItem）同样生效。
        boolean crossbow = stack.getItem() instanceof net.minecraft.world.item.CrossbowItem;

        if (crossbow && loggedActive == false)
        {
            loggedActive = true;
            ink.xiuming.xtweak.feature.XtweakLog.info("无冷却弩", "生效",
                    "已接管弩的冷却记账与装填时长（本会话只打这一条）");
        }

        return crossbow;
    }

    /**
     * 这次 {@code getUseDuration} 要不要压成 2 tick（瞬间装填）。
     *
     * <p>用户口径：「什么时候都能瞬间装填发射」。所以只要<b>开关开 + 子项开 + 持弩</b>
     * 就返回 true —— <b>包括第一发</b>。若想保留"首发放正常"，把子项关掉即可。</p>
     */
    public static boolean shouldInstantReload(ItemStack stack)
    {
        return isEnabled()
                && PersonalConfig.CrossbowNoCooldown.INSTANT_RELOAD.getBooleanValue()
                && stack != null
                && stack.isEmpty() == false
                && stack.getItem() instanceof net.minecraft.world.item.CrossbowItem;
    }

    /** 提前松手的子项：这一帧要不要把"未完成"当成"已完成"。 */
    public static boolean shouldTreatAsCharged(LivingEntity entity, int remainingTicks)
    {
        return isEnabled()
                && PersonalConfig.CrossbowNoCooldown.QUICK_CHARGE_EARLY_RELEASE.getBooleanValue()
                && entity instanceof Player
                && remainingTicks >= 0
                && remainingTicks <= 2;
    }

    /**
     * 可视化：服务端下发冷却时，在动作栏显示（节流）。
     *
     * @param itemId   冷却组 id（通常就是物品 id）
     * @param duration 冷却总 tick
     */
    public static void onServerCooldown(Identifier itemId, int duration)
    {
        if (isEnabled() == false
                || PersonalConfig.CrossbowNoCooldown.SHOW_SERVER_COOLDOWN.getBooleanValue() == false)
        {
            return;
        }

        // 只显示弩的（服务端可能推送任何物品）。
        if (itemId == null || itemId.getPath().contains("crossbow") == false)
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null)
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (now - lastNotifyAt < NOTIFY_INTERVAL_MS)
        {
            return;
        }

        lastNotifyAt = now;

        String seconds = String.format("%.1f", Math.max(0, duration) / 20.0D);

        minecraft.player.displayClientMessage(Component.literal(
                "[服务端冷却] " + itemId.getPath() + " " + seconds + "s"), true);
    }

    /** 松开右键时的钩子（当前实现不再需要它，保留空实现）。 */
    public static void onUseKeyReleased()
    {
    }
}
