package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.phys.EntityHitResult;

/**
 * <b>「举盾交互不冲突」</b>—— 举盾（格挡）期间左键仍然能攻击，主手长矛时仍然能冲刺。
 *
 * <h2>原版为什么举盾时按左键没反应</h2>
 *
 * <p>1.21.11 的 {@code Minecraft.handleKeybinds} 里有这样一段：</p>
 *
 * <pre>
 * if (player.isUsingItem())
 * {
 *     if (options.keyUse.isDown() == false) gameMode.releaseUsingItem(player);
 *     while (options.keyAttack.consumeClick()) { }   // ← 点击被直接排空
 *     while (options.keyUse.consumeClick()) { }
 *     ...
 * }
 * else
 * {
 *     while (options.keyAttack.consumeClick()) continueAttack(startAttack());
 *     ...
 * }
 * </pre>
 *
 * <p>并且 {@code Minecraft.continueAttack} 开头还有一句
 * {@code if (player.isUsingItem()) return;}，所以「按住左键」的持续攻击路径也被挡住。
 * 结果是：<b>举起盾牌（或任何正在使用的物品）时，左键既不会攻击，也不会冲刺</b>。</p>
 *
 * <h2>为什么纯客户端就能修</h2>
 *
 * <p>服务端那条路完全不检查 {@code isUsingItem}：{@code ServerGamePacketListenerImpl}
 * 收到攻击包后直接调 {@code ServerPlayer.attack}，长矛冲刺包也只看主手有没有
 * {@code PIERCING_WEAPON}。挡住我们的只是<b>客户端输入层</b>这一道门。所以这里不新造协议、
 * 不改服务端规则，只把被原版丢弃的那次点击<b>补回原版同一条发包路径</b>：</p>
 *
 * <ul>
 *   <li>普通攻击：{@code MultiPlayerGameMode.attack(player, entity)} +
 *       {@code player.swing(MAIN_HAND)}（与 {@code startAttack} 的实体分支逐字一致，
 *       后者自己不发 swing，swing 在方法末尾统一做）；</li>
 *   <li>长矛：{@code MultiPlayerGameMode.piercingAttack(piercingWeapon)} +
 *       {@code player.swing(MAIN_HAND)}（与 {@code startAttack} 的长矛分支一致）。</li>
 * </ul>
 *
 * <p>守卫条件也照 {@code startAttack} 抄：物品在当前特性集里可用、
 * {@code cannotAttackWithItem(stack, 0)}（即原版的最小攻击蓄力）、
 * 主手 {@code ATTACK_RANGE} 的范围判定、旁观者不动作。</p>
 *
 * <h2>边界</h2>
 *
 * <ul>
 *   <li><b>只处理实体攻击</b>：不接管「举盾时挖方块」。原版举盾时左键本来也不挖，
 *       这里不额外放开，避免误挖。</li>
 *   <li><b>不做「一边举盾一边吃 / 拉弓」</b>：{@code LivingEntity} 的
 *       {@code useItem} 只有一个槽位，使用状态天然互斥；同时开两种使用状态需要改服务端
 *       判定，属于改规则而不是解冲突，因此不做。</li>
 *   <li>开关关闭时 {@link #onHandleKeybinds} 第一行就返回，不碰点击队列。</li>
 * </ul>
 */
public final class ShieldInteractionFix
{
    /** 生效日志只打一次，方便实机确认注入确实跑到了。 */
    private static boolean loggedActive;

    private ShieldInteractionFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SHIELD_INTERACTION_FIX.getBooleanValue();
    }

    /**
     * 在 {@code Minecraft.handleKeybinds} 的 <b>HEAD</b> 调用。
     *
     * <p>必须赶在原版那段 {@code while (keyAttack.consumeClick()) {}} 之前 ——
     * 那之后点击计数已经被清空，再想看也看不到了。</p>
     *
     * @param minecraft 当前客户端实例
     */
    public static void onHandleKeybinds(Minecraft minecraft)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (minecraft == null || minecraft.player == null
                || minecraft.level == null || minecraft.gameMode == null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        // 只在「真的在格挡」时接管：吃食物、拉弓等其它使用状态仍走原版。
        if (player.isUsingItem() == false || player.isBlocking() == false)
        {
            return;
        }

        if (player.isSpectator())
        {
            return;
        }

        KeyMapping keyAttack = minecraft.options.keyAttack;

        // 先把点击队列排空（原版在那段分支里也是全部丢掉），
        // 再决定这一 tick 要不要真的打一下。
        boolean clicked = false;

        while (keyAttack.consumeClick())
        {
            clicked = true;
        }

        if (clicked == false && keyAttack.isDown() == false)
        {
            return;
        }

        ItemStack mainHand = player.getMainHandItem();

        if (mainHand.isItemEnabled(minecraft.level.enabledFeatures()) == false)
        {
            return;
        }

        if (loggedActive == false)
        {
            loggedActive = true;
            XtweakLog.info("举盾交互不冲突", "生效",
                    "举盾期间已接管左键：普通攻击走 gameMode.attack，长矛走 piercingAttack");
        }

        // 长矛：原版在 continueAttack 里对 PIERCING_WEAPON 直接 return，
        // 所以冲刺是「按一次冲一次」，这里也只响应点击边沿，按住不连发。
        PiercingWeapon piercing = mainHand.get(DataComponents.PIERCING_WEAPON);

        if (piercing != null)
        {
            if (clicked == false)
            {
                return;
            }

            minecraft.gameMode.piercingAttack(piercing);
            player.swing(InteractionHand.MAIN_HAND);
            return;
        }

        // 普通攻击：照 startAttack 的实体分支来。
        if (player.cannotAttackWithItem(mainHand, 0))
        {
            return;
        }

        if ((minecraft.hitResult instanceof EntityHitResult) == false)
        {
            return;
        }

        EntityHitResult hit = (EntityHitResult) minecraft.hitResult;
        AttackRange range = mainHand.get(DataComponents.ATTACK_RANGE);

        if (range != null && range.isInRange(player, hit.getLocation()) == false)
        {
            return;
        }

        Entity target = hit.getEntity();

        if (target == null)
        {
            return;
        }

        minecraft.gameMode.attack(player, target);
        player.swing(InteractionHand.MAIN_HAND);
    }
}
