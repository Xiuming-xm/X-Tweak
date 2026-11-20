package ink.xiuming.xtweak.plugin;

import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 插件启用状态与顺序文件 {@code <config>/xtweak/plugin-states.json} 的读写。
 *
 * <p>格式：{@code { "version": 2, "states": { "<插件id>": true }, "order": ["<插件id>", ...] }}。
 * 写入使用"临时文件 + move"原子替换，避免游戏崩溃时留下半截 JSON。</p>
 */
final class PluginStateStore
{
    private static final String TAG = "插件";
    private static final int FORMAT_VERSION = 2;

    /** 一次读出的完整快照。 */
    record Snapshot(Map<String, Boolean> states, List<String> order)
    {
    }

    private final Path file;

    PluginStateStore(Path file)
    {
        this.file = file;
    }

    Snapshot load()
    {
        Map<String, Boolean> states = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();

        if (this.file == null || Files.isRegularFile(this.file) == false)
        {
            return new Snapshot(states, order);
        }

        try
        {
            String text = Files.readString(this.file, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(text);

            if (root == null || root.isJsonObject() == false)
            {
                return new Snapshot(states, order);
            }

            JsonObject obj = root.getAsJsonObject();

            if (obj.has("states") && obj.get("states").isJsonObject())
            {
                for (Map.Entry<String, JsonElement> entry : obj.getAsJsonObject("states").entrySet())
                {
                    JsonElement value = entry.getValue();

                    if (value != null && value.isJsonPrimitive())
                    {
                        try
                        {
                            states.put(entry.getKey(), value.getAsBoolean());
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                }
            }

            if (obj.has("order") && obj.get("order").isJsonArray())
            {
                for (JsonElement element : obj.getAsJsonArray("order"))
                {
                    if (element != null && element.isJsonPrimitive())
                    {
                        try
                        {
                            String id = element.getAsString();

                            if (id != null && id.isBlank() == false && order.contains(id) == false)
                            {
                                order.add(id);
                            }
                        }
                        catch (Throwable ignored)
                        {
                        }
                    }
                }
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "读取状态", "读取插件状态文件 {} 失败，本次按默认状态处理（不影响启动）：{}",
                    this.file, String.valueOf(throwable));
        }

        return new Snapshot(states, order);
    }

    void save(Map<String, Boolean> states, List<String> order)
    {
        if (this.file == null)
        {
            return;
        }

        try
        {
            Path parent = this.file.getParent();

            if (parent != null)
            {
                Files.createDirectories(parent);
            }

            JsonObject rawStates = new JsonObject();

            if (states != null)
            {
                for (Map.Entry<String, Boolean> entry : states.entrySet())
                {
                    rawStates.addProperty(entry.getKey(), Boolean.TRUE.equals(entry.getValue()));
                }
            }

            JsonArray rawOrder = new JsonArray();

            if (order != null)
            {
                for (String id : order)
                {
                    if (id != null && id.isBlank() == false)
                    {
                        rawOrder.add(id);
                    }
                }
            }

            JsonObject root = new JsonObject();
            root.addProperty("version", FORMAT_VERSION);
            root.add("states", rawStates);
            root.add("order", rawOrder);

            Path temp = this.file.resolveSibling(this.file.getFileName().toString() + ".tmp");
            Files.writeString(temp, root.toString(), StandardCharsets.UTF_8);

            try
            {
                Files.move(temp, this.file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException ignored)
            {
                Files.move(temp, this.file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "保存状态", "保存插件状态文件 {} 失败（本次状态不会持久化）：{}",
                    this.file, String.valueOf(throwable));
        }
    }
}
