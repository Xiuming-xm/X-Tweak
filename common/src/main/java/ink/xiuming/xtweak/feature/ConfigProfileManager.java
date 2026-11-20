package ink.xiuming.xtweak.feature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.JsonUtils;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.IConfigWithSettings;

/**
 * 配置档案：把 X-Tweak 全部配置（含热键）存成 profiles/&lt;名字&gt;.json，
 * 支持切换、导出到 exports/、从 imports/ 导入。
 */
public final class ConfigProfileManager
{
    private static final String EXPANDED_KEY = "expandedGroups";
    private static final String PLUGIN_CONFIGS_KEY = "pluginConfigs";
    private static final String META_NAME = "profileName";
    private static final String META_SAVED_AT = "savedAt";

    private ConfigProfileManager()
    {
    }

    public static Path profilesDirectory()
    {
        return FileUtils.getConfigDirectoryAsPath().resolve(Reference.MOD_ID).resolve("profiles");
    }

    public static Path exportsDirectory()
    {
        return profilesDirectory().resolve("exports");
    }

    public static Path importsDirectory()
    {
        return profilesDirectory().resolve("imports");
    }

    public static List<String> listProfiles()
    {
        final List<String> names = new ArrayList<>();

        try
        {
            Files.createDirectories(profilesDirectory());
            try (Stream<Path> stream = Files.list(profilesDirectory()))
            {
                stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .map(path -> path.getFileName().toString())
                        .map(name -> name.substring(0, name.length() - 5))
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .forEach(names::add);
            }
        }
        catch (IOException ignored)
        {
        }

        return names;
    }

    public static List<String> listImports()
    {
        final List<String> names = new ArrayList<>();

        try
        {
            Files.createDirectories(importsDirectory());
            try (Stream<Path> stream = Files.list(importsDirectory()))
            {
                stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .map(path -> path.getFileName().toString())
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .forEach(names::add);
            }
        }
        catch (IOException ignored)
        {
        }

        return names;
    }

    public static String sanitize(String rawName)
    {
        String name = rawName == null ? "" : rawName.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        name = name.replaceAll("\s+", " ");

        if (name.isEmpty())
        {
            name = "profile-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        }

        return name.length() > 48 ? name.substring(0, 48) : name;
    }

    public static boolean saveCurrent(String rawName)
    {
        final String name = sanitize(rawName);

        try
        {
            final JsonObject root = snapshot();
            root.addProperty(META_NAME, name);
            root.addProperty(META_SAVED_AT, LocalDateTime.now().toString());
            Files.createDirectories(profilesDirectory());
            JsonUtils.writeJsonToFile(root, profilesDirectory().resolve(name + ".json").toFile());
            return true;
        }
        catch (IOException | RuntimeException ignored)
        {
            return false;
        }
    }

    public static boolean apply(String name)
    {
        final JsonElement root = readProfile(name);

        if (root == null || root.isJsonObject() == false)
        {
            return false;
        }

        final JsonObject object = root.getAsJsonObject();
        readAll(object);
        applyPluginConfigs(object);
        ink.xiuming.xtweak.options.ConfigUiLayout.reloadFromConfig();
        ink.xiuming.xtweak.options.CrossModEdit.reload();
        ink.xiuming.xtweak.gui.XTweakConfigGui.reloadTabOrderFromConfig();
        XTweakConfigHandler.saveNow();
        return true;
    }

    /**
     * 按选择导出：基础配置始终包含；勾选的插件把各自的 {@code config.json} 里的 options 嵌进档案。
     *
     * @param pluginIds 允许为 null（表示只导出基础配置）
     */
    public static boolean exportWithSelection(String rawName, java.util.Set<String> pluginIds)
    {
        return exportWithSelection(rawName, pluginIds, true);
    }

    public static boolean exportWithSelection(String rawName, java.util.Set<String> pluginIds,
            boolean includeCrossMod)
    {
        final String name = sanitize(rawName);

        try
        {
            final JsonObject root = snapshot(pluginIds);

            if (includeCrossMod == false)
            {
                root.remove("crossModLayout");
            }
            root.addProperty(META_NAME, name);
            root.addProperty(META_SAVED_AT, LocalDateTime.now().toString());
            Files.createDirectories(profilesDirectory());
            JsonUtils.writeJsonToFile(root, profilesDirectory().resolve(name + ".json").toFile());
            return true;
        }
        catch (IOException | RuntimeException ignored)
        {
            return false;
        }
    }

    /** 档案文件的完整路径。 */
    public static Path profileFile(String name)
    {
        return profilesDirectory().resolve(name + ".json");
    }

    /** 用系统文件管理器打开档案文件夹（仅 Windows 走 explorer；失败静默）。 */
    public static void openProfilesDirectory()
    {
        try
        {
            Files.createDirectories(profilesDirectory());
            new ProcessBuilder("explorer.exe", profilesDirectory().toAbsolutePath().toString()).start();
        }
        catch (Throwable ignored)
        {
        }
    }

    public static boolean exportProfile(String name)
    {
        final JsonElement root = readProfile(name);

        if (root == null || root.isJsonObject() == false)
        {
            return false;
        }

        try
        {
            Files.createDirectories(exportsDirectory());
            JsonUtils.writeJsonToFile(root.getAsJsonObject(), exportsDirectory().resolve(name + ".json").toFile());
            return true;
        }
        catch (IOException | RuntimeException ignored)
        {
            return false;
        }
    }

    public static String importProfile(String fileName)
    {
        if (fileName == null || fileName.endsWith(".json") == false)
        {
            return null;
        }

        final Path source = importsDirectory().resolve(fileName);
        final String base = sanitize(fileName.substring(0, fileName.length() - 5));

        try
        {
            Files.createDirectories(profilesDirectory());
            String target = base;
            int index = 1;

            while (Files.exists(profilesDirectory().resolve(target + ".json")))
            {
                target = base + "-" + index++;
            }

            Files.copy(source, profilesDirectory().resolve(target + ".json"));
            return target;
        }
        catch (IOException ignored)
        {
            return null;
        }
    }

    public static boolean delete(String name)
    {
        try
        {
            return Files.deleteIfExists(profilesDirectory().resolve(name + ".json"));
        }
        catch (IOException ignored)
        {
            return false;
        }
    }

    private static JsonElement readProfile(String name)
    {
        final Path file = profilesDirectory().resolve(name + ".json");

        if (Files.isRegularFile(file) == false)
        {
            return null;
        }

        return JsonUtils.parseJsonFile(file.toFile());
    }

    private static JsonObject snapshot(java.util.Set<String> pluginIds)
    {
        final JsonObject root = snapshot();

        if (pluginIds == null || pluginIds.isEmpty())
        {
            return root;
        }

        final JsonObject plugins = new JsonObject();

        for (String id : pluginIds)
        {
            final Path directory = XtweakPlugins.pluginConfigPath(id);

            if (directory == null)
            {
                continue;
            }

            final Path file = directory.resolve("config.json");

            if (Files.isRegularFile(file) == false)
            {
                continue;
            }

            final JsonElement parsed = JsonUtils.parseJsonFile(file.toFile());

            if (parsed != null && parsed.isJsonObject()
                    && parsed.getAsJsonObject().has("options")
                    && parsed.getAsJsonObject().get("options").isJsonObject())
            {
                plugins.add(id, parsed.getAsJsonObject().get("options"));
            }
        }

        if (plugins.size() > 0)
        {
            root.add(PLUGIN_CONFIGS_KEY, plugins);
        }

        return root;
    }

    private static JsonObject snapshot()
    {
        final JsonObject root = new JsonObject();
        writeOptions(root, XTweakConfigs.Generic.OPTIONS);
        writeOptions(root, XTweakConfigs.HudEditing.OPTIONS);
        writeOptions(root, XTweakConfigs.Features.OPTIONS);
        writeOptions(root, XTweakConfigs.Features.HIDDEN_OPTIONS);
        writeOptions(root, XTweakConfigs.Instance.OPTIONS);

        final JsonObject expanded = new JsonObject();
        collectExpandedState(XTweakConfigs.Generic.OPTIONS, expanded);
        collectExpandedState(XTweakConfigs.HudEditing.OPTIONS, expanded);
        collectExpandedState(XTweakConfigs.Features.OPTIONS, expanded);
        collectExpandedState(XTweakConfigs.Instance.OPTIONS, expanded);

        if (expanded.size() > 0)
        {
            root.add(EXPANDED_KEY, expanded);
        }

        return root;
    }

    private static void writeOptions(JsonObject obj, List<? extends IConfigBase> options)
    {
        for (final IConfigBase config : options)
        {
            if (config instanceof ConfigBase<?> cfg)
            {
                obj.add(cfg.getName(), cfg.getAsJsonElement());
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                writeOptions(obj, withSettings.getSubSettings());
            }
        }
    }

    private static void collectExpandedState(List<? extends IConfigBase> options, JsonObject out)
    {
        for (final IConfigBase config : options)
        {
            if (config instanceof IConfigWithSettings withSettings)
            {
                out.add(config.getName(), new JsonPrimitive(withSettings.isExpanded()));
                collectExpandedState(withSettings.getSubSettings(), out);
            }
        }
    }

    private static void readAll(JsonObject object)
    {
        readOptions(object, XTweakConfigs.Generic.OPTIONS);
        readOptions(object, XTweakConfigs.HudEditing.OPTIONS);
        readOptions(object, XTweakConfigs.Features.OPTIONS);
        readOptions(object, XTweakConfigs.Features.HIDDEN_OPTIONS);
        readOptions(object, XTweakConfigs.Instance.OPTIONS);

        if (object.has(EXPANDED_KEY) && object.get(EXPANDED_KEY).isJsonObject())
        {
            final JsonObject expanded = object.getAsJsonObject(EXPANDED_KEY);
            readExpanded(XTweakConfigs.Generic.OPTIONS, expanded);
            readExpanded(XTweakConfigs.HudEditing.OPTIONS, expanded);
            readExpanded(XTweakConfigs.Features.OPTIONS, expanded);
            readExpanded(XTweakConfigs.Instance.OPTIONS, expanded);
        }
    }

    /** 把档案里嵌的插件配置写回各插件自己的 config.json，然后重新加载热加载插件让值生效。 */
    private static void applyPluginConfigs(JsonObject object)
    {
        if (object == null || object.has(PLUGIN_CONFIGS_KEY) == false
                || object.get(PLUGIN_CONFIGS_KEY).isJsonObject() == false)
        {
            return;
        }

        boolean changed = false;
        final JsonObject plugins = object.getAsJsonObject(PLUGIN_CONFIGS_KEY);

        for (var entry : plugins.entrySet())
        {
            final Path directory = XtweakPlugins.pluginConfigPath(entry.getKey());

            if (directory == null || entry.getValue().isJsonObject() == false)
            {
                continue;
            }

            try
            {
                Files.createDirectories(directory);
                final JsonObject file = new JsonObject();
                file.addProperty("version", 1);
                file.add("options", entry.getValue());
                JsonUtils.writeJsonToFile(file, directory.resolve("config.json").toFile());
                changed = true;
            }
            catch (IOException | RuntimeException ignored)
            {
            }
        }

        if (changed)
        {
            try
            {
                XtweakPlugins.reloadHotPlugins();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static void readOptions(JsonObject obj, List<? extends IConfigBase> options)
    {
        for (final IConfigBase config : options)
        {
            if (config instanceof ConfigBase<?> cfg)
            {
                com.google.gson.JsonElement value = obj.get(cfg.getName());

                if (value == null)
                {
                    String legacy = ink.xiuming.xtweak.config.LegacyConfigNames.resolve(cfg.getName());

                    if (legacy.equals(cfg.getName()) == false)
                    {
                        value = obj.get(legacy);
                    }
                }

                if (value != null)
                {
                    cfg.setValueFromJsonElement(value);
                }
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                readOptions(obj, withSettings.getSubSettings());
            }
        }
    }

    private static void readExpanded(List<? extends IConfigBase> options, JsonObject expanded)
    {
        for (final IConfigBase config : options)
        {
            if (config instanceof IConfigWithSettings withSettings)
            {
                com.google.gson.JsonElement expandedValue = expanded.get(config.getName());

                if (expandedValue == null)
                {
                    String legacy = ink.xiuming.xtweak.config.LegacyConfigNames.resolve(config.getName());

                    if (legacy.equals(config.getName()) == false)
                    {
                        expandedValue = expanded.get(legacy);
                    }
                }

                if (expandedValue != null && expandedValue.isJsonPrimitive())
                {
                    withSettings.setExpanded(expandedValue.getAsBoolean());
                }

                readExpanded(withSettings.getSubSettings(), expanded);
            }
        }
    }
}
