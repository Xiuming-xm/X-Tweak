import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * <b>结构指纹表生成器</b>（离线工具，不进模组 jar）。
 *
 * <p>用途：从 Minecraft 客户端 jar 的 {@code data/minecraft/structure/**.nbt}
 * 里提取每种结构的<b>方块调色板</b>（模板里真正用到的方块），
 * 生成 {@code assets/xtweak/seedcrack/structure_palettes.json}，
 * 供模组在游戏里「扫方块 ⇒ 认结构 ⇒ 算置信度」。</p>
 *
 * <p>为什么要自己写 NBT 解析：MC 的 {@code net.minecraft.nbt} 在 jar 里是混淆的，
 * 而模板文件里的关键字段（{@code palette} 列表）结构很简单，自己解析最省事。</p>
 *
 * <p>运行：{@code java StructurePaletteTool <minecraft-client.jar> <输出目录>}</p>
 */
public final class StructurePaletteTool
{
    /** 模板目录名 → 模组里的结构集 id。 */
    private static final Map<String, String> ALIAS = new LinkedHashMap<>();

    static
    {
        ALIAS.put("jungle_temple", "jungle_pyramid");
        ALIAS.put("nether_fortress", "fortress");
        ALIAS.put("mansion", "mansion");
        ALIAS.put("woodland_mansion", "mansion");
        ALIAS.put("underwater_ruin", "ocean_ruin");
        ALIAS.put("fossil", "nether_fossil");
        ALIAS.put("bastion", "bastion_remnant");
        ALIAS.put("end_city", "end_city");
        ALIAS.put("ruined_portal", "ruined_portal");
        ALIAS.put("trail_ruins", "trail_ruins");
        ALIAS.put("trial_chambers", "trial_chambers");
        ALIAS.put("ancient_city", "ancient_city");
        ALIAS.put("pillager_outpost", "pillager_outpost");
        ALIAS.put("ocean_monument", "monument");
        ALIAS.put("ocean_ruin", "ocean_ruin");
        ALIAS.put("desert_pyramid", "desert_pyramid");
        ALIAS.put("swamp_hut", "swamp_hut");
        ALIAS.put("shipwreck", "shipwreck");
        ALIAS.put("igloo", "igloo");
        ALIAS.put("village", "village");
        ALIAS.put("nether_fossil", "nether_fossil");
    }

    public static void main(String[] args) throws Exception
    {
        String jar = args[0];
        String outDir = args[1];

        // 结构集 id → 模板列表（每个模板一份方块集合）
        Map<String, List<Set<String>>> perType = new LinkedHashMap<>();
        int templates = 0;

        try (ZipFile zip = new ZipFile(jar))
        {
            Enumeration<? extends ZipEntry> entries = zip.entries();

            while (entries.hasMoreElements())
            {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();

                if (!name.startsWith("data/minecraft/structure/") || !name.endsWith(".nbt"))
                {
                    continue;
                }

                String rest = name.substring("data/minecraft/structure/".length());
                int slash = rest.indexOf('/');
                String dir;

                if (slash <= 0)
                {
                    // 单块结构（沉船/沙漠金字塔/丛林神庙…）是顶层文件：shipwreck.nbt
                    dir = rest.substring(0, rest.length() - 4);
                }
                else
                {
                    dir = rest.substring(0, slash);
                }

                String type = ALIAS.getOrDefault(dir, dir);

                try (InputStream in = zip.getInputStream(entry))
                {
                    Set<String> palette = readPalette(in);

                    if (palette.isEmpty())
                    {
                        continue;
                    }

                    templates++;
                    perType.computeIfAbsent(type, k -> new java.util.ArrayList<>()).add(palette);
                }
                catch (IOException | RuntimeException ignored)
                {
                    // 个别模板格式特殊，跳过
                }
            }
        }

        System.out.println("解析模板 " + templates + " 个，结构类型 " + perType.size() + " 种");

        // 每种方块出现在多少种结构里 ⇒ 越少越有辨识度
        Map<String, Integer> typeCount = new HashMap<>();

        for (List<Set<String>> list : perType.values())
        {
            Set<String> union = new HashSet<>();

            for (Set<String> palette : list)
            {
                union.addAll(palette);
            }

            for (String block : union)
            {
                typeCount.merge(block, 1, Integer::sum);
            }
        }

        int totalTypes = perType.size();
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        boolean firstType = true;

        for (Map.Entry<String, List<Set<String>>> entry : perType.entrySet())
        {
            if (firstType == false)
            {
                json.append(",\n");
            }

            firstType = false;
            json.append("  \"").append(entry.getKey()).append("\": [");

            boolean firstTemplate = true;

            for (Set<String> palette : entry.getValue())
            {
                if (firstTemplate == false)
                {
                    json.append(", ");
                }

                firstTemplate = false;
                json.append("{");

                boolean firstBlock = true;

                for (String block : new java.util.TreeSet<>(palette))
                {
                    if (firstBlock == false)
                    {
                        json.append(", ");
                    }

                    firstBlock = false;
                    int seen = typeCount.getOrDefault(block, 1);
                    // 权重：出现在越少的结构里 ⇒ 越有辨识度（1.0 = 只有这一种结构用）
                    double weight = Math.log(totalTypes + 1.0D) / Math.log(seen + 1.0D);
                    json.append("\"").append(block).append("\": ")
                            .append(String.format(java.util.Locale.ROOT, "%.3f", weight));
                }

                json.append("}");
            }

            json.append("]");
        }

        json.append("\n}\n");

        java.nio.file.Path out = java.nio.file.Paths.get(outDir, "structure_palettes.json");
        java.nio.file.Files.createDirectories(out.getParent());
        java.nio.file.Files.write(out, json.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("写出 " + out + "（" + out.toFile().length() + " 字节）");

        for (Map.Entry<String, List<Set<String>>> entry : perType.entrySet())
        {
            System.out.println("  " + entry.getKey() + "：模板 " + entry.getValue().size() + " 个");
        }
    }

    /** 读出模板根节点的 {@code palette} 列表里的方块名。 */
    private static Set<String> readPalette(InputStream raw) throws IOException
    {
        // ⚠ 1.21.11 的数据文件<b>一半是 gzip、一半是原始 NBT</b>
        // （沉船/沙漠金字塔这些是原始的，村庄/古代城市是 gzip 的）⇒ 两种都得认。
        java.io.PushbackInputStream pushback = new java.io.PushbackInputStream(raw, 2);
        int first = pushback.read();
        int second = pushback.read();

        if (first < 0)
        {
            return new LinkedHashSet<>();
        }

        pushback.unread(second);
        pushback.unread(first);

        InputStream source = pushback;

        if (first == 0x1f && second == 0x8b)
        {
            source = new GZIPInputStream(pushback);
        }

        DataInputStream in = new DataInputStream(source);
        Set<String> out = new LinkedHashSet<>();

        int type = in.readUnsignedByte();

        if (type != 10)
        {
            return out;
        }

        in.readUTF(); // 根节点名字
        readCompound(in, out);

        return out;
    }

    /** 读一个 compound；遇到 {@code palette} 就收集方块名。 */
    private static void readCompound(DataInputStream in, Set<String> palette) throws IOException
    {
        while (true)
        {
            int type = in.readUnsignedByte();

            if (type == 0)
            {
                return;
            }

            String name = in.readUTF();

            if (type == 8)
            {
                String value = in.readUTF();

                if ("Name".equals(name))
                {
                    palette.add(value);
                }
            }
            else if (type == 9)
            {
                int itemType = in.readUnsignedByte();
                int length = in.readInt();

                for (int i = 0; i < length; i++)
                {
                    if (itemType == 10)
                    {
                        readCompound(in, palette);
                    }
                    else
                    {
                        skipPayload(in, itemType);
                    }
                }
            }
            else if (type == 10)
            {
                readCompound(in, palette);
            }
            else
            {
                skipPayload(in, type);
            }
        }
    }

    private static void skipPayload(DataInputStream in, int type) throws IOException
    {
        switch (type)
        {
            case 1:
                in.readByte();
                break;
            case 2:
                in.readShort();
                break;
            case 3:
                in.readInt();
                break;
            case 4:
                in.readLong();
                break;
            case 5:
                in.readFloat();
                break;
            case 6:
                in.readDouble();
                break;
            case 7:
                in.readInt();
                int bytes = in.readInt();
                in.skipBytes(bytes);
                break;
            case 11:
                int ints = in.readInt();
                in.skipBytes(ints * 4);
                break;
            case 12:
                int longs = in.readInt();
                in.skipBytes(longs * 8);
                break;
            default:
                break;
        }
    }

    private StructurePaletteTool()
    {
    }
}
