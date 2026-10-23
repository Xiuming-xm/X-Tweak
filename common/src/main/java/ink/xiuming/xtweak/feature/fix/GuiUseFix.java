package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.mixin.fix.KeyMappingClickCountAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * <b>GUI 持续使用修复</b>（修复类）—— 修 MC-306119 / MC-306147：
 * 打开背包或 ESC 暂停后，物品使用状态还会残留（继续吃、继续举盾、继续拉弩）。
 *
 * <h2>根因（工单自带代码分析，与 1.21.11 映射复核一致）</h2>
 *
 * <ul>
 *   <li>{@code KeyMapping.release()} 原本会 {@code setDown(false)} 且把 {@code clickCount} 清零；</li>
 *   <li>但<b>使用键与攻击键是 {@code ToggleKeyMapping}</b>，它<b>覆写了 {@code release()}</b>，
 *       只调 {@code reset()} ⇒ {@code clickCount} <b>原样留着</b>；</li>
 *   <li>{@code Minecraft.handleKeybinds()} 先处理 {@code keyInventory.consumeClick()} 打开背包，
 *       同一个方法继续往下走到 {@code keyUse.consumeClick()} ⇒ 已经开界面了，使用却照样起手；
 *       此后 {@code handleKeybinds} 不再执行，没人取消它。</li>
 * </ul>
 *
 * <p>MC-306147 是同一个洞的暂停版本：远程服不会像单人内嵌服那样取消使用。</p>
 *
 * <h2>两半都做（对应两个子开关）</h2>
 *
 * <ol>
 *   <li><b>A 防"起手"</b>（{@code guiUseFixClearQueued}）：开界面前把使用键的
 *       {@code clickCount} 清零。<b>只清 clickCount，不动 {@code isDown}</b> ——
 *       {@code ToggleKeyMapping.releasedByScreenWhenDown} 与
 *       {@code restoreToggleStatesOnScreenClosed} 的"关界面自动恢复按下"要保持原版；</li>
 *   <li><b>B 断"已起手"</b>（{@code guiUseFixReleaseUsing}）：界面打开后若玩家仍在
 *       {@code isUsingItem()}，调用 {@code releaseUsingItem()} 真正结束使用
 *       （原版会走 {@code ServerboundPlayerActionPacket.RELEASE_USE_ITEM} 那条官方出口，服务端正常结算）。</li>
 * </ol>
 *
 * <h2>白名单（必须窄）</h2>
 *
 * <p>只对 <b>容器类界面</b>（{@code AbstractContainerScreen}：背包/箱子/工作台…）与
 * <b>暂停菜单</b>（{@code PauseScreen}）生效。聊天、进度界面、加载遮罩、关界面（{@code setScreen(null)}）
 * <b>一律不动</b>，否则会把原版体验改坏。</p>
 *
 * <p>绝对不用 {@code KeyMapping.releaseAll()} 代替：那会把移动键一起松开，
 * 开背包时角色会"松刹车"。</p>
 */
public final class GuiUseFix
{
    private GuiUseFix()
    {
    }

    /** 总开关（一级开关 {@code guiUseFix}，修复类）。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.GUI_USE_FIX.getBooleanValue();
    }

    /** 子开关 A：开界面前清掉使用键的排队点击。 */
    public static boolean shouldClearQueuedUse()
    {
        return isEnabled() && PersonalConfig.GuiUseFix.CLEAR_QUEUED.getBooleanValue();
    }

    /** 子开关 B：开界面时取消正在进行的物品使用。 */
    public static boolean shouldReleaseUsing()
    {
        return isEnabled() && PersonalConfig.GuiUseFix.RELEASE_USING.getBooleanValue();
    }

    /**
     * 这个界面属于「会残留使用状态」的白名单吗。
     *
     * <p>只认容器界面与暂停菜单两类；其余（聊天/进度/加载/关闭界面）一律不处理。</p>
     */
    public static boolean isAffectedScreen(Screen screen)
    {
        if (screen == null)
        {
            return false;
        }

        return screen instanceof AbstractContainerScreen<?> || screen instanceof PauseScreen;
    }

    /** A：把使用键的排队点击清零（不清 {@code isDown}）。 */
    public static void clearQueuedUse(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.options == null)
        {
            return;
        }

        if (minecraft.options.keyUse instanceof KeyMappingClickCountAccessor accessor)
        {
            accessor.xtweak$setClickCount(0);
        }
    }

    /** B：若玩家此刻正在使用物品，则原地结束（走原版的 RELEASE_USE_ITEM 出口）。 */
    public static void releaseUsing(Minecraft minecraft)
    {
        if (minecraft == null || minecraft.player == null)
        {
            return;
        }

        if (minecraft.player.isUsingItem())
        {
            minecraft.player.releaseUsingItem();
        }
    }
}