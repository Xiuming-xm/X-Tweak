package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;

/**
 * 「书页上限翻页音效修复」—— 修 MC-166792 / MC-270906。
 *
 * <h2>原版为什么会在第 100 页还响</h2>
 *
 * <p>书与笔最多 100 页。{@code BookEditScreen#pageForward()} 到最后一页时会调
 * {@code appendPageToBook()}，而它在 {@code getNumPages() >= 100} 时<b>直接 return</b>，
 * 所以第 100 页点「下一页」什么都不会发生。</p>
 *
 * <p>问题在 {@code updateButtonVisibility()}：原版只维护左箭头
 * （{@code backButton.visible = currentPage > 0}），<b>右箭头从来没被隐藏过</b>。
 * 于是第 100 页仍然显示「下一页」，点下去先由 {@code PageButton#playDownSound}
 * 播放翻页音效，然后才轮到什么都不做的 {@code pageForward()}。</p>
 *
 * <h2>修法</h2>
 *
 * <p>在 {@code updateButtonVisibility} 的 TAIL 补上右箭头可见性：</p>
 *
 * <pre>
 * 可见 ⇔ 「不是最后一页」 或者「还没到 100 页（点它还能新建一页）」
 * </pre>
 *
 * <p>未满 100 页时保持原版行为（最后一页可以点右箭头新建一页）；
 * 到了 100 页则箭头消失 —— 既看不见、也点不到、自然不会再响。
 * 原版 {@code keyPressed} 直接调 {@code forwardButton.onPress} 而不经过
 * {@code playDownSound}，所以键盘翻页本来就不会出声，无需另外处理。</p>
 */
@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin
{
    /** 原版 {@code appendPageToBook()} 里的硬上限：书与笔最多 100 页。 */
    private static final int XTweak$MAX_PAGES = 100;

    @Shadow
    private PageButton forwardButton;

    @Shadow
    private int currentPage;

    /** 原版 {@code private int getNumPages()} —— 直接返回 {@code pages.size()}。 */
    @Shadow
    private int getNumPages()
    {
        // Mixin 会用目标类的方法替换这个体，这里只是为了让「私有方法 shadow」能通过 javac
        throw new AssertionError("shadow");
    }

    @Inject(method = "updateButtonVisibility", at = @At("TAIL"))
    private void xtweak$hideForwardAtPageLimit(CallbackInfo ci)
    {
        if (XTweakConfigs.Features.BOOK_PAGE_LIMIT_SOUND_FIX.getBooleanValue() == false)
        {
            return;
        }

        int pages = this.getNumPages();

        // 最后一页 + 已到上限 = 再加也加不出来，右箭头只会白响一声
        this.forwardButton.visible = this.currentPage < pages - 1 || pages < XTweak$MAX_PAGES;
    }
}
