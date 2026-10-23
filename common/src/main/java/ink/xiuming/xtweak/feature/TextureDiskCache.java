package ink.xiuming.xtweak.feature;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;

/**
 * <b>存储加载加速</b>（调试类）—— 把 <b>GUI 相关精灵</b>的 mip 结果写到磁盘，下次启动直接读回来。
 *
 * <h2>为什么要做这一步</h2>
 *
 * <p>{@link TextureOptimization} 已经在<b>内存</b>里按内容 key 缓存了
 * {@code MipmapGenerator.generateMipLevels} 的结果 —— 但那只能在<b>同一次游戏</b>里省时间
 * （比如你在游戏内切资源包触发的第二次重载）。关掉游戏缓存就没了，所以每次启动都要
 * 把每张精灵的 mip 链重新算一遍。</p>
 *
 * <p>本类把这份结果<b>落盘</b>：同一份像素 + 同一组参数 ⇒ 同一串 key ⇒ 直接读回
 * 之前算好的 mip 链，跳过重复的逐像素盒式滤波。</p>
 *
 * <h2>只缓存按钮相关 GUI（用户口径）</h2>
 *
 * <p>落盘有磁盘成本，而真正影响「进游戏时像不像加载完了」的是主界面那一片 GUI 贴图。
 * 所以 {@link #isEligible} 只放行路径里带 {@code gui/} 的精灵（按钮、容器界面、HUD 部件），
 * 方块/地形/物品等大图一律不碰。</p>
 *
 * <h2>为什么用 PNG 落盘（而不是裸像素）</h2>
 *
 * <p>1.21.11 的 {@code NativeImage} 只有 {@code read(...)}（PNG/JPEG 解码）这类入口，
 * <b>没有</b>「从裸像素批量构造」的公开 API（只有逐点 {@code setPixel}，那比重新滤波还慢）。
 * 而 {@code writeToFile}/{@code read} 是原版自己的编解码器，<b>颜色格式、通道顺序、
 * 预乘与否全部逐位保真</b> —— 缓存永远不会画错贴图，这一点比省几个 CPU 指令重要得多。</p>
 *
 * <h2>失效与兜底</h2>
 *
 * <ul>
 *   <li>key 是<b>内容寻址</b>的（像素哈希 + 参数），源贴图一变 key 就变 ⇒ 不存在「缓存脏了」；</li>
 *   <li>单条缓存读不出来/写不进去，只影响那一条，最坏退回「原版现算」；</li>
 *   <li>连续出错 {@link #MAX_ERRORS} 次就<b>整局停用</b>磁盘层，绝不让磁盘问题拖慢或搞坏渲染；</li>
 *   <li>关掉开关：{@link #isEnabled()} 第一行就返回 false，不读不写不建目录。</li>
 * </ul>
 *
 * <p>缓存目录：{@code <游戏目录>/xtweak/texturecache/v1/}（想清理直接删这个目录）。</p>
 */
public final class TextureDiskCache
{
    /** 磁盘层连续出错多少次后停用。 */
    private static final int MAX_ERRORS = 8;

    /** 缓存格式版本；将来格式变了换目录名即可，不写迁移逻辑。 */
    private static final String VERSION = "v1";

    private static int errors;

    private static boolean disabled;

    private static int diskHits;

    private static int diskMisses;

    /** 只放行 GUI 相关精灵（用户口径：按钮那一片）。 */
    public static final String ELIGIBLE_MARKER = "gui/";

    private TextureDiskCache()
    {
    }

    /** 总开关（一级开关 {@code storageLoadAccel}，调试类）。 */
    public static boolean isEnabled()
    {
        return disabled == false && XTweakConfigs.Features.STORAGE_LOAD_ACCEL.getBooleanValue();
    }

    /** 这张精灵要不要落盘。 */
    public static boolean isEligible(String name)
    {
        return name != null && name.contains(ELIGIBLE_MARKER) && isEnabled();
    }

    /** 运行期统计（写日志用）。 */
    public static String stats()
    {
        return "diskHits=" + diskHits + " diskMisses=" + diskMisses + " errors=" + errors;
    }

    // ------------------------------------------------------------------
    // 读
    // ------------------------------------------------------------------

    /**
     * 试读一条整链（含第 0 层）。
     *
     * @param diskKey {@link #isEligible} 通过时由调用方给出的内容 key；{@code null} = 不缓存
     * @return 读回的 mip 链；没有缓存 / 不完整 / 出错都返回 {@code null}（调用方退回原版）
     */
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

            // 只认 <i>.png，按层号升序 —— 层数由文件本身决定，避免「key 里记的层数」与
            // 实际内容不一致时读出错位的数据。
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

            // 层号必须是连续的 0..n-1，否则说明写到一半被中断过 —— 整条作废。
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

    // ------------------------------------------------------------------
    // 写
    // ------------------------------------------------------------------

    /**
     * 试存一条整链。
     *
     * <p>先写临时目录再整体改名：这样「写到一半被中断」不会留下一条<b>看起来存在却缺层</b>
     * 的坏缓存（{@link #tryLoad} 的连续性检查是第二道保险）。</p>
     */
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

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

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
            // 删不掉就算了，下一次用别的时间片再试；不影响正确性。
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

    /** 给日志用：清理整个缓存目录（目前没有界面入口，保留给将来的「清空缓存」按钮）。 */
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