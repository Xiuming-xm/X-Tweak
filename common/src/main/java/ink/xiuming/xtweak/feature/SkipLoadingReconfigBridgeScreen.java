package ink.xiuming.xtweak.feature;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

public final class SkipLoadingReconfigBridgeScreen extends Screen
{
    private final Connection connection;

    public SkipLoadingReconfigBridgeScreen(Connection connection)
    {
        super(Component.literal("weee"));
        this.connection = connection;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick)
    {
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, SkipLoadingScreenManager.getCapturedFrameId(),
                0, 0, 0.0F, 0.0F, this.width, this.height, this.width, this.height);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick)
    {
    }

    @Override
    public void tick()
    {
        if (this.connection.isConnected())
        {
            this.connection.tick();
        }
        else
        {
            this.connection.handleDisconnection();
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc()
    {
        return false;
    }

    @Override
    protected boolean shouldNarrateNavigation()
    {
        return false;
    }
}
