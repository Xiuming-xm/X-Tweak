package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;

@Mixin(Gui.class)
public interface StackedBarsGuiAccessor
{
    @Invoker("renderFood")
    void xtweak$invokeRenderFood(GuiGraphics guiGraphics, Player player, int baseY, int rightX);

    @Invoker("renderAirBubbles")
    void xtweak$invokeRenderAirBubbles(GuiGraphics guiGraphics, Player player, int vehicleHearts, int baseY, int rightX);

    @Invoker("renderArmor")
    static void xtweak$invokeRenderArmor(GuiGraphics guiGraphics, Player player, int healthY, int rows, int rowSpacing,
            int leftX)
    {
        throw new AssertionError("X-Tweak: @Invoker 未被应用 —— StackedBarsGuiAccessor.xtweak$invokeRenderArmor");
    }
}
