package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.StonecutterMenu;

/**
 * 「切石机空点击音效修复」—— 修 MC-149032。
 *
 * <h2>原版为什么会在空白格上响</h2>
 *
 * <p>{@code StonecutterScreen#mouseClicked} 把配方区当成固定的 4×3 格来判定，
 * 只要点在格子矩形里就调 {@code menu.clickMenuButton(player, startIndex + i)}，
 * <b>完全不看这一格有没有配方</b>。而 {@code StonecutterMenu#clickMenuButton}
 * 对越界序号也返回 {@code true}（见 {@code javap -c}：末尾无条件 {@code iconst_1}），
 * 屏幕拿到 {@code true} 就播放 {@code UI_STONECUTTER_SELECT_RECIPE} 并发送按钮包。</p>
 *
 * <p>最后一页填不满时，那些空格就成了「点了有声音、但什么都没发生」的假按钮。</p>
 *
 * <h2>修法</h2>
 *
 * <p>在菜单层把越界序号判成失败（HEAD + {@code setReturnValue(false)}）：
 * 有效序号的行为逐字节不变；越界序号本来也不会做任何事，现在只是不再谎报成功。
 * 于是屏幕既不会出声，也不会多发一个没有意义的按钮包。</p>
 *
 * <p>只依赖原版自己的 {@code isValidRecipeIndex}，不重复实现页数 / 过滤规则的判断。</p>
 */
@Mixin(StonecutterMenu.class)
public abstract class StonecutterMenuMixin
{
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void xtweak$ignoreBlankRecipeClick(Player player, int index, CallbackInfoReturnable<Boolean> cir)
    {
        if (XTweakConfigs.Features.STONECUTTER_CLICK_SOUND_FIX.getBooleanValue() == false)
        {
            return;
        }

        StonecutterMenu menu = (StonecutterMenu) (Object) this;

        // 原版 isValidRecipeIndex 就是「0 <= index < recipesForInput.size()」；
        // 这里用公开的 getNumberOfVisibleRecipes() 拿到同一个 size，避免 shadow 私有方法
        if (index < 0 || index >= menu.getNumberOfVisibleRecipes())
        {
            // 原版这里返回 true，屏幕据此播放音效 + 发包；改成 false 就等于「这一格不是按钮」
            cir.setReturnValue(false);
        }
    }
}
