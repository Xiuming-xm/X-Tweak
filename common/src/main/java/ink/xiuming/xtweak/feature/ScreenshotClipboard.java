package ink.xiuming.xtweak.feature;

import java.awt.EventQueue;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.config.XTweakConfigs;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 截图复制到剪贴板（参考 half 的 {@code feature/ScreenshotClipboard.java}）。
 *
 * <pre>
 * public static Consumer&lt;NativeImage&gt; wrap(Consumer&lt;NativeImage&gt; original) {
 *     if (!Configs.SCREENSHOT_TO_CLIPBOARD.getBooleanValue()) return original;
 *     return image -&gt; { copy(image); original.accept(image); };
 * }
 *
 * private static void copy(NativeImage nativeImage) {
 *     BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
 *     image.setRGB(0, 0, width, height, nativeImage.getPixels(), 0, width);
 *     EventQueue.invokeLater(() -&gt; Toolkit.getDefaultToolkit().getSystemClipboard()
 *             .setContents(new ImageSelection(image), null));
 * }
 * </pre>
 */
public final class ScreenshotClipboard
{
    /** 日志里的功能名 */
    private static final String FEATURE = "截图到剪贴板";

    private ScreenshotClipboard()
    {
    }

    /** 在 mod 初始化时调用：Windows 上必须关掉 headless，否则拿不到剪贴板 */
    public static void initialize()
    {
        if (System.getProperty("os.name", "").toLowerCase().contains("win"))
        {
            System.setProperty("java.awt.headless", "false");
        }
    }

    /** 包装截图回调：开启时先复制到剪贴板，再执行原本的保存逻辑 */
    public static Consumer<NativeImage> wrap(Consumer<NativeImage> original)
    {
        if (XTweakConfigs.Features.SCREENSHOT_TO_CLIPBOARD.getBooleanValue() == false)
        {
            return original;
        }

        return image ->
        {
            copy(image);
            original.accept(image);
        };
    }

    private static void copy(NativeImage nativeImage)
    {
        try
        {
            int width = nativeImage.getWidth();
            int height = nativeImage.getHeight();
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, width, height, nativeImage.getPixels(), 0, width);

            EventQueue.invokeLater(() ->
            {
                try
                {
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new ImageSelection(image), null);
                    message("xtweak.message.screenshotCopied", ChatFormatting.GREEN);
                }
                catch (RuntimeException e)
                {
                    XtweakLog.error(FEATURE, "写入系统剪贴板", "把截图放进系统剪贴板失败（已提示玩家，游戏继续运行）", e);
                    message("xtweak.message.screenshotCopyFailed", ChatFormatting.RED);
                }
            });
        }
        catch (RuntimeException e)
        {
            XtweakLog.error(FEATURE, "读取截图像素", "把截图转成 AWT 图像失败，本次不复制到剪贴板", e);
        }
    }

    private static void message(String key, ChatFormatting color)
    {
        Minecraft minecraft = Minecraft.getInstance();

        minecraft.execute(() ->
        {
            if (minecraft.player != null)
            {
                minecraft.player.displayClientMessage(Component.translatable(key).withStyle(color), false);
            }
        });
    }

    private record ImageSelection(Image image) implements Transferable
    {
        @Override
        public DataFlavor[] getTransferDataFlavors()
        {
            return new DataFlavor[] {DataFlavor.imageFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor)
        {
            return DataFlavor.imageFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException, IOException
        {
            if (this.isDataFlavorSupported(flavor) == false)
            {
                throw new UnsupportedFlavorException(flavor);
            }

            return this.image;
        }
    }
}
