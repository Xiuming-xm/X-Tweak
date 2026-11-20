package ink.xiuming.xtweak.feature.seedmap;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.zip.CRC32;

import net.fabricmc.loader.api.FabricLoader;

import ink.xiuming.xtweak.feature.XtweakLog;

public final class NativeSeedMap
{
    private static final String LOG_TAG = SeedMapFeature.LOG_TAG;

    private static final String RESOURCE = "/xtweak/native/xtweak_seedmap.dll";

    private static final String EXTRACT_DIR = "xtweak/native";

    private static volatile int state;

    private static volatile String reason = "";

    private NativeSeedMap()
    {
    }


    public static boolean isSupportedPlatform()
    {
        try
        {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);

            boolean windows = os.contains("win");
            boolean x64 = "amd64".equals(arch) || "x86_64".equals(arch);

            return windows && x64;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    public static boolean available()
    {
        if (state != 0)
        {
            return state > 0;
        }

        synchronized (NativeSeedMap.class)
        {
            if (state != 0)
            {
                return state > 0;
            }

            state = load() ? 1 : -1;

            return state > 0;
        }
    }

    public static String unavailableReason()
    {
        return reason;
    }

    private static boolean load()
    {
        if (isSupportedPlatform() == false)
        {
            reason = "原生库只带 Windows x64";
            XtweakLog.info(LOG_TAG, "原生库", "平台不支持（{} {}），种子地图不可用",
                    System.getProperty("os.name"), System.getProperty("os.arch"));

            return false;
        }

        try
        {
            Path dll = extract();

            if (dll == null)
            {
                reason = "jar 里找不到原生库";

                return false;
            }

            try
            {
                System.load(dll.toAbsolutePath().toString());
            }
            catch (UnsatisfiedLinkError alreadyLoaded)
            {
                // 热重载会换一个 URLClassLoader，而同一个路径的原生库已经被旧类加载器加载：
                // JVM 会报 "Native Library ... already loaded in another classloader"。
                // 复制成独立文件（不同路径 = Windows 允许再映射一份）再加载，新实例即可继续用。
                if (isAlreadyLoadedError(alreadyLoaded) == false)
                {
                    throw alreadyLoaded;
                }

                Path copy = copyForNewClassLoader(dll);
                System.load(copy.toAbsolutePath().toString());
                dll = copy;
                XtweakLog.info(LOG_TAG, "原生库", "旧实例已占用同名库，改用独立副本 {}", copy.getFileName());
            }

            int types = structureTypeCount();

            if (types <= 0)
            {
                reason = "原生库自检失败（结构类型数=" + types + "）";
                XtweakLog.warn(LOG_TAG, "原生库", "自检失败：结构类型数为 {}，种子地图不可用", types);

                return false;
            }

            XtweakLog.info(LOG_TAG, "原生库", "已加载 {}（结构类型 {} 种）", dll.getFileName(), types);

            return true;
        }
        catch (Throwable throwable)
        {
            reason = throwable.getClass().getSimpleName()
                    + (throwable.getMessage() == null ? "" : "：" + throwable.getMessage());
            XtweakLog.error(LOG_TAG, "原生库", "加载失败，种子地图不可用", throwable);

            return false;
        }
    }

    private static boolean isAlreadyLoadedError(UnsatisfiedLinkError error)
    {
        String message = error.getMessage();
        return message != null && (message.contains("already loaded") || message.contains("另一"));
    }

    /** 热重载后给新类加载器准备一份独立文件名的 dll 副本（同名库会被 JVM 拒绝）。 */
    private static Path copyForNewClassLoader(Path dll) throws Exception
    {
        String name = dll.getFileName().toString();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".dll")
                ? name.substring(0, name.length() - 4)
                : name;
        Path dir = dll.getParent();

        for (int attempt = 1; attempt <= 64; attempt++)
        {
            Path candidate = dir.resolve(base + "_r" + attempt + ".dll");

            if (Files.isRegularFile(candidate) == false)
            {
                Files.copy(dll, candidate, StandardCopyOption.COPY_ATTRIBUTES);
                return candidate;
            }
        }

        throw new IllegalStateException("无法为热重载副本找到可用文件名");
    }

    private static Path extract() throws Exception
    {
        byte[] data;

        try (InputStream in = NativeSeedMap.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
            {
                return null;
            }

            data = in.readAllBytes();
        }

        CRC32 crc = new CRC32();
        crc.update(data);

        Path dir = FabricLoader.getInstance().getConfigDir().resolve(EXTRACT_DIR);
        Files.createDirectories(dir);

        Path target = dir.resolve("xtweak_seedmap_" + Long.toHexString(crc.getValue()) + ".dll");

        if (Files.isRegularFile(target) && Files.size(target) == data.length)
        {
            return target;
        }

        Path temp = dir.resolve(target.getFileName() + ".tmp");

        Files.write(temp, data);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);

        return target;
    }


    static native long create();

    static native void destroy(long handle);

    static native int init(long handle, int mc, int dim, long seed, int flags);

    static native int biomes(long handle, int scale, int x, int z, int w, int h, int[] out);

    static native int structureConfig(int type, int mc, int[] out);

    static native int structurePos(int type, int mc, long seed, int regX, int regZ, int[] out);

    static native int structureViable(long handle, int type, int blockX, int blockZ);

    static native int strongholds(long handle, int mc, long seed, int[] out, int max);

    static native int spawn(long handle, int[] out);

    static native int versions(int[] out);

    static native int structureTypeCount();
}
