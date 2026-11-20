package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;

@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin
{
    private static final int XTweak$MAX_PAGES = 100;

    @Shadow
    private PageButton forwardButton;

    @Shadow
    private int currentPage;

    @Shadow
    private int getNumPages()
    {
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

        this.forwardButton.visible = this.currentPage < pages - 1 || pages < XTweak$MAX_PAGES;
    }
}
