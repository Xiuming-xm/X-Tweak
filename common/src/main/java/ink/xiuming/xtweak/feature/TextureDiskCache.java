package ink.xiuming.xtweak.feature;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;

public final class TextureDiskCache
{
    private static final int MAX_ERRORS = 8;

    private static final String VERSION = "v1";

    private static int errors;

    private static boolean disabled;

    private static int diskHits;

    private static int diskMisses;

    public static final String ELIGIBLE_MARKER = "gui/";

    private TextureDiskCache()
    {
    }

    public static boolean isEnabled()
    {
        return disabled == false && XTweakConfigs.Features.STORAGE_LOAD_ACCEL.getBooleanValue();
    }

    public static boolean isEligible(String name)
    {
        return name != null && name.contains(ELIGIBLE_MARKER) && isEnabled();
    }

    public static String stats()
    {
        return "diskHits=" + diskHits + " diskMisses=" + diskMisses + " errors=" + errors;
    }


    public static NativeImage[] tryLoad(String diskKey)
    {
        if (diskKey == null || isEnabled() == false)
        {
            return null;
        }

        File dir = new File(dir(diskKey));

        if (dir.isDirectory() == false)
        {
            diskMisses++;
            return null;
        }

        try
        {
            File[] files = dir.listFiles();

            if (files == null)
            {
                diskMisses++;
                return null;
            }

            java.util.List<Integer> levels = new java.util.ArrayList<>();

            for (File file : files)
            {
                String n = file.getName();

                if (n.endsWith(".png") && n.length() > 4)
                {
                    try
                    {
                        levels.add(Integer.parseInt(n.substring(0, n.length() - 4)));
                    }
                    catch (NumberFormatException ignored)
                    {
                    }
                }
            }

            if (levels.isEmpty())
            {
                diskMisses++;
                return null;
            }

            java.util.Collections.sort(levels);

            for (int i = 0; i < levels.size(); i++)
            {
                if (levels.get(i) != i)
                {
                    diskMisses++;
                    return null;
                }
            }

            NativeImage[] chain = new NativeImage[levels.size()];

            for (int i = 0; i < chain.length; i++)
            {
                try (InputStream in = new FileInputStream(new File(dir, i + ".png")))
                {
                    chain[i] = NativeImage.read(in);
                }

                if (chain[i] == null)
                {
                    closeAll(chain);
                    diskMisses++;
                    return null;
                }
            }

            diskHits++;
            return chain;
        }
        catch (Throwable error)
        {
            noteError("读取缓存", error);
            return null;
        }
    }


    public static void trySave(String diskKey, NativeImage[] chain)
    {
        if (diskKey == null || isEnabled() == false || chain == null || chain.length == 0)
        {
            return;
        }

        File target = new File(dir(diskKey));

        if (target.isDirectory())
        {
            return;
        }

        try
        {
            File staging = new File(target.getPath() + ".tmp");

            deleteTree(staging);

            if (staging.mkdirs() == false)
            {
                noteError("建缓存目录", null);
                return;
            }

            for (int i = 0; i < chain.length; i++)
            {
                if (chain[i] == null)
                {
                    deleteTree(staging);
                    return;
                }

                chain[i].writeToFile(new File(staging, i + ".png"));
            }

            deleteTree(target);

            if (staging.renameTo(target) == false)
            {
                deleteTree(staging);
                noteError("提交缓存目录", null);
            }
        }
        catch (Throwable error)
        {
            noteError("写入缓存", error);
        }
    }


    private static String dir(String diskKey)
    {
        return root().getPath() + File.separator + diskKey;
    }

    private static File root()
    {
        Minecraft minecraft = Minecraft.getInstance();
        File base = minecraft == null ? null : minecraft.gameDirectory;
        File dir = new File(base == null ? new File(".") : base, "xtweak" + File.separator
                + "texturecache" + File.separator + VERSION);
        return dir;
    }

    private static void closeAll(NativeImage[] images)
    {
        for (NativeImage image : images)
        {
            if (image != null)
            {
                try
                {
                    image.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static void deleteTree(File file)
    {
        if (file == null || file.exists() == false)
        {
            return;
        }

        File[] children = file.listFiles();

        if (children != null)
        {
            for (File child : children)
            {
                deleteTree(child);
            }
        }

        if (file.delete() == false && file.exists())
        {
            file.deleteOnExit();
        }
    }

    private static void noteError(String what, Throwable error)
    {
        errors++;

        if (errors <= MAX_ERRORS)
        {
            XtweakLog.warn("存储加载加速", what,
                    "该条缓存跳过，退回原版现算（不影响正确性）", error);
        }

        if (errors >= MAX_ERRORS && disabled == false)
        {
            disabled = true;
            XtweakLog.warn("存储加载加速", "已停用",
                    "磁盘层连续出错 {} 次，本局不再使用磁盘缓存（渲染照常）", MAX_ERRORS);
        }
    }

    public static void clear()
    {
        try
        {
            deleteTree(root());
        }
        catch (Throwable error)
        {
            noteError("清理缓存目录", error);
        }
    }
}