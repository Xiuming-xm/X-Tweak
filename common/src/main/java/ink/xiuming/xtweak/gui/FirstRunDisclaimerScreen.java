package ink.xiuming.xtweak.gui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import ink.xiuming.xtweak.DisclaimerGate;
import ink.xiuming.xtweak.Reference;

/** 首次启动免责声明：不同意则无法进入游戏，同意后关闭客户端并记住选择。 */
public class FirstRunDisclaimerScreen extends Screen
{
    private final Screen parent;

    public FirstRunDisclaimerScreen(Screen parent)
    {
        super(Component.translatable("xtweak.disclaimer.title"));
        this.parent = parent;
    }

    private static final List<Component> LINES = List.of(
            Component.translatable("xtweak.disclaimer.line1"),
            Component.translatable("xtweak.disclaimer.line2"),
            Component.translatable("xtweak.disclaimer.line3"),
            Component.translatable("xtweak.disclaimer.line4"),
            Component.translatable("xtweak.disclaimer.line5"));

    @Override
    protected void init()
    {
        final int y = Math.min(this.height - 52, this.height / 2 + 48);

        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.disclaimer.accept"),
                        button -> this.accept())
                .bounds(this.width / 2 - 110, y, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("xtweak.disclaimer.refuse"),
                        button -> this.refuse())
                .bounds(this.width / 2 + 10, y, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        super.render(graphics, mouseX, mouseY, partialTick);

        int y = this.height / 2 - 60;

        graphics.drawCenteredString(this.font, this.title, this.width / 2, y, 0xFFFFFFFF);

        for (Component line : LINES)
        {
            for (var wrapped : this.font.split(line, Math.min(420, this.width - 80)))
            {
                y += 14;
                graphics.drawCenteredString(this.font, wrapped, this.width / 2, y, 0xFFCCCCCC);
            }

            y += 6;
        }
    }

    @Override
    public boolean shouldCloseOnEsc()
    {
        return false;
    }

    @Override
    public boolean isPauseScreen()
    {
        return true;
    }

    private void accept()
    {
        DisclaimerGate.accept();

        final Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null)
        {
            // 同意后直接回到主界面；如果之前抓到的是加载遮罩，就用标题界面兜底。
            minecraft.setScreen(this.parent instanceof net.minecraft.client.gui.screens.TitleScreen
                    ? this.parent : new net.minecraft.client.gui.screens.TitleScreen());
        }
    }

    private void refuse()
    {
        final Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null)
        {
            minecraft.stop();
        }

        System.exit(0);
    }
}
