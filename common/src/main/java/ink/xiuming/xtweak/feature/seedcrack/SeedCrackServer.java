package ink.xiuming.xtweak.feature.seedcrack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <b>服务器识别与种子记录的持久化</b>。
 *
 * <h2>多服务器怎么区分</h2>
 *
 * <p>用<b>服务器地址</b>（{@code ServerData.ip}）当主键。单机存档记成
 * {@code singleplayer}。这样同一个整合包里连不同的服务器，记录互不干扰。</p>
 *
 * <h2>存哪儿</h2>
 *
 * <p>版本根目录下的 {@code xtweak/seedcrack/}：</p>
 * <pre>
 * &lt;版本根&gt;/
 * └─ xtweak/
 *    └─ seedcrack/
 *       ├─ 127.0.0.1:25565.txt     ← 该服务器的观测与种子记录
 *       ├─ play.example.com.txt
 *       └─ singleplayer.txt
 * </pre>
 *
 * <p>版本根目录 = {@code Minecraft.gameDirectory}（PCL2 下就是
 * {@code .minecraft2/versions/&lt;版本名&gt;/}）。</p>
 *
 * <p>文件是<b>人类可读</b>的纯文本：一行一条记录，
 * 开头是 {@code #} 的是注释。这样玩家可以直接打开看、自己改。</p>
 */
public final class SeedCrackServer
{
    /** 记录文件里的一行。 */
    public static final class Record
    {
        /** 时间戳（毫秒）。 */
        public final long timestamp;

        /** 记录种类：{@code seed} / {@code structure} / {@code bedrock} / {@code biome} … */
        public final String kind;

        /** 主值（种子类记录是种子值；其它种类是坐标或统计量）。 */
        public final long value;

        /** 附加说明。 */
        public final String note;

        public Record(long timestamp, String kind, long value, String note)
        {
            this.timestamp = timestamp;
            this.kind = kind;
            this.value = value;
            this.note = note == null ? "" : note;
        }

        @Override
        public String toString()
        {
            return timestamp + "|" + kind + "|" + value + "|" + note;
        }

        /** 解析一行；格式不对返回 null。 */
        public static Record parse(String line)
        {
            if (line == null || line.isBlank() || line.startsWith("#"))
            {
                return null;
            }

            String[] parts = line.split("\\|", 4);

            if (parts.length < 3)
            {
                return null;
            }

            try
            {
                return new Record(Long.parseLong(parts[0].trim()), parts[1].trim(),
                        Long.parseLong(parts[2].trim()), parts.length > 3 ? parts[3] : "");
            }
            catch (NumberFormatException ignored)
            {
                return null;
            }
        }
    }

    private SeedCrackServer()
    {
    }

    // ------------------------------------------------------------------
    // 服务器标识
    // ------------------------------------------------------------------

    /** 当前连接的服务器地址（单机存档返回 {@code singleplayer}）。 */
    public static String currentKey()
    {
        try
        {
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

            if (minecraft == null)
            {
                return "unknown";
            }

            net.minecraft.client.multiplayer.ServerData server = minecraft.getCurrentServer();

            if (server == null)
            {
                return "singleplayer";
            }

            String ip = server.ip;

            if (ip == null || ip.isBlank())
            {
                return "singleplayer";
            }

            return sanitize(ip);
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return "unknown";
        }
    }

    /** 把地址里的非法文件名字符换掉。 */
    private static String sanitize(String raw)
    {
        StringBuilder out = new StringBuilder();

        for (char c : raw.toCharArray())
        {
            out.append(Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_' ? c : '_');
        }

        return out.toString();
    }

    // ------------------------------------------------------------------
    // 存储位置
    // ------------------------------------------------------------------

    /** 版本根目录（{@code Minecraft.gameDirectory}）。 */
    public static File gameDirectory()
    {
        try
        {
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();

            if (minecraft != null && minecraft.gameDirectory != null)
            {
                return minecraft.gameDirectory;
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 落到工作目录
        }

        return new File(".");
    }

    /** {@code <版本根>/xtweak/}。 */
    public static File xtweakDirectory()
    {
        return new File(gameDirectory(), "xtweak");
    }

    /** {@code <版本根>/xtweak/seedcrack/}。 */
    public static File storageDirectory()
    {
        return new File(xtweakDirectory(), "seedcrack");
    }

    /** 某个服务器的记录文件。 */
    public static File fileFor(String serverKey)
    {
        return new File(storageDirectory(), sanitize(serverKey) + ".txt");
    }

    // ------------------------------------------------------------------
    // 读写
    // ------------------------------------------------------------------

    /**
     * 追加一条记录。
     *
     * @param serverKey 服务器标识
     * @param kind      记录种类
     * @param value     主值
     * @param note      附加说明
     * @return 是否写成功
     */
    public static boolean append(String serverKey, String kind, long value, String note)
    {
        try
        {
            File dir = storageDirectory();

            if (dir.exists() == false && dir.mkdirs() == false && dir.exists() == false)
            {
                return false;
            }

            File file = fileFor(serverKey);
            String line = new Record(System.currentTimeMillis(), kind, value, note) + System.lineSeparator();

            Files.write(file.toPath(), line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);

            return true;
        }
        catch (IOException | RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    /** 读某个服务器的全部记录。 */
    public static List<Record> read(String serverKey)
    {
        List<Record> out = new ArrayList<>();

        try
        {
            File file = fileFor(serverKey);

            if (file.exists() == false)
            {
                return out;
            }

            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8))
            {
                Record record = Record.parse(line);

                if (record != null)
                {
                    out.add(record);
                }
            }
        }
        catch (IOException | RuntimeException | LinkageError ignored)
        {
            // 读不出来就当没有记录
        }

        return out;
    }

    /** 读全部服务器的记录（按服务器分组）。 */
    public static Map<String, List<Record>> readAll()
    {
        Map<String, List<Record>> out = new LinkedHashMap<>();
        File dir = storageDirectory();

        if (dir.exists() == false || dir.isDirectory() == false)
        {
            return out;
        }

        File[] files = dir.listFiles((d, name) -> name.endsWith(".txt"));

        if (files == null)
        {
            return out;
        }

        for (File file : files)
        {
            String key = file.getName().substring(0, file.getName().length() - 4);
            List<Record> records = new ArrayList<>();

            try
            {
                for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8))
                {
                    Record record = Record.parse(line);

                    if (record != null)
                    {
                        records.add(record);
                    }
                }
            }
            catch (IOException ignored)
            {
                continue;
            }

            out.put(key, records);
        }

        return out;
    }

    /** 清空某个服务器的全部记录。 */
    public static boolean clear(String serverKey)
    {
        try
        {
            File file = fileFor(serverKey);

            if (file.exists())
            {
                Files.write(file.toPath(), new byte[0]);
            }

            return true;
        }
        catch (IOException | RuntimeException | LinkageError ignored)
        {
            return false;
        }
    }

    /** 取某个服务器最近一次记录下来的种子（没有则返回 null）。 */
    public static Long lastSeed(String serverKey)
    {
        Long best = null;

        for (Record record : read(serverKey))
        {
            if ("seed".equals(record.kind) && (best == null || record.timestamp >= best))
            {
                best = record.timestamp;
            }
        }

        return best;
    }
}
