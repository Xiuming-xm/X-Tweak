package ink.xiuming.xtweak.plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.JsonUtils;

import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.IConfigWithSettings;












final class PluginConfigStore
{
    private static final String TAG = "插件";
    private static final String FILE_NAME = "config.json";
    private static final String VERSION_KEY = "version";
    private static final String OPTIONS_KEY = "options";
    private static final int FORMAT_VERSION = 1;

    private final Path directory;

    PluginConfigStore(Path directory)
    {
        this.directory = directory;
    }

    Path file()
    {
        return this.directory.resolve(FILE_NAME);
    }

    




    boolean load(List<IConfigBase> options)
    {
        Path file = this.file();

        if (Files.isRegularFile(file) == false)
        {
            return false;
        }

        try
        {
            JsonElement root = JsonUtils.parseJsonFile(file.toFile());

            if (root == null || root.isJsonObject() == false)
            {
                XtweakLog.warn(TAG, "插件配置", "插件配置 {} 格式无效，将尝试从主配置迁移", file);
                return false;
            }

            JsonObject obj = root.getAsJsonObject();

            if (obj.has(VERSION_KEY) && obj.get(VERSION_KEY).isJsonPrimitive()
                    && obj.get(VERSION_KEY).getAsInt() != FORMAT_VERSION)
            {
                XtweakLog.info(TAG, "插件配置", "插件配置 {} 版本不同，按兼容方式读取", file);
            }

            if (obj.has(OPTIONS_KEY) == false || obj.get(OPTIONS_KEY).isJsonObject() == false)
            {
                XtweakLog.warn(TAG, "插件配置", "插件配置 {} 缺少 options 对象，将尝试从主配置迁移", file);
                return false;
            }

            applyFrom(obj.getAsJsonObject(OPTIONS_KEY), options);

            return true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "插件配置", "读取插件配置 {} 失败（已忽略）：{}", file, String.valueOf(throwable));

            return false;
        }
    }

    







    int migrate(List<IConfigBase> options, Path... sources)
    {
        int migrated = 0;

        try
        {
            JsonObject merged = new JsonObject();

            if (sources != null)
            {
                for (Path source : sources)
                {
                    if (source == null || Files.isRegularFile(source) == false)
                    {
                        continue;
                    }

                    JsonElement root = JsonUtils.parseJsonFile(source.toFile());

                    if (root == null || root.isJsonObject() == false)
                    {
                        continue;
                    }

                    for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet())
                    {
                        if (merged.has(entry.getKey()) == false)
                        {
                            merged.add(entry.getKey(), entry.getValue());
                        }
                    }
                }
            }

            migrated = applyFrom(merged, options);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "插件配置", "从主配置迁移插件配置失败（已忽略）：{}", String.valueOf(throwable));
        }

        this.save(options);

        if (migrated > 0)
        {
            XtweakLog.info(TAG, "插件配置", "已从主配置迁移 {} 项插件配置到 {}", migrated, this.file());
        }
        else
        {
            XtweakLog.info(TAG, "插件配置", "已创建插件独立配置文件 {}", this.file());
        }

        return migrated;
    }

    
    void save(List<IConfigBase> options)
    {
        if (options == null || options.isEmpty())
        {
            return;
        }

        try
        {
            Files.createDirectories(this.directory);

            JsonObject values = new JsonObject();
            collect(options, values);

            JsonObject root = new JsonObject();
            root.addProperty(VERSION_KEY, FORMAT_VERSION);
            root.add(OPTIONS_KEY, values);

            JsonUtils.writeJsonToFile(root, this.file().toFile());
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "插件配置", "写出插件配置 {} 失败（已忽略）：{}", this.file(), String.valueOf(throwable));
        }
    }

    private static int applyFrom(JsonObject source, List<? extends IConfigBase> options)
    {
        int applied = 0;

        for (IConfigBase option : options)
        {
            if (option instanceof ConfigBase<?> config && source.has(config.getName()))
            {
                try
                {
                    config.setValueFromJsonElement(source.get(config.getName()));
                    applied++;
                }
                catch (Throwable ignored)
                {
                }
            }

            if (option instanceof IConfigWithSettings withSettings)
            {
                applied += applyFrom(source, withSettings.getSubSettings());
            }
        }

        return applied;
    }

    private static void collect(List<? extends IConfigBase> options, JsonObject out)
    {
        for (IConfigBase option : options)
        {
            if (option instanceof ConfigBase<?> config)
            {
                out.add(config.getName(), config.getAsJsonElement());
            }

            if (option instanceof IConfigWithSettings withSettings)
            {
                collect(withSettings.getSubSettings(), out);
            }
        }
    }
}
