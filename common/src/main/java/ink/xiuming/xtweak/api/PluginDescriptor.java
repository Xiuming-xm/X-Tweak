package ink.xiuming.xtweak.api;

import java.util.List;

/**
 * 插件的静态元数据。
 *
 * <p>热加载插件来自 jar 根目录的 {@code xtweak-plugin.json}；Fabric 模组插件来自
 * {@code fabric.mod.json} 的元数据（id / name / version），主类来自 {@code xtweak:plugin} 入口点。</p>
 */
public final class PluginDescriptor
{
    private final String id;
    private final String name;
    private final String version;
    private final String description;
    private final List<String> authors;
    private final int apiVersion;
    private final String mainClass;
    private final String minXtweakVersion;
    private final List<String> requires;

    public PluginDescriptor(String id, String name, String version, String description,
                            List<String> authors, int apiVersion, String mainClass,
                            String minXtweakVersion, List<String> requires)
    {
        this.id = id == null ? "" : id;
        this.name = (name == null || name.isBlank()) ? this.id : name;
        this.version = (version == null || version.isBlank()) ? "0.0.0" : version;
        this.description = description == null ? "" : description;
        this.authors = authors == null ? List.of() : List.copyOf(authors);
        this.apiVersion = apiVersion;
        this.mainClass = mainClass == null ? "" : mainClass;
        this.minXtweakVersion = minXtweakVersion == null ? "" : minXtweakVersion;
        this.requires = requires == null ? List.of() : List.copyOf(requires);
    }

    public String id()
    {
        return this.id;
    }

    public String name()
    {
        return this.name;
    }

    public String version()
    {
        return this.version;
    }

    public String description()
    {
        return this.description;
    }

    public List<String> authors()
    {
        return this.authors;
    }

    public int apiVersion()
    {
        return this.apiVersion;
    }

    public String mainClass()
    {
        return this.mainClass;
    }

    public String minXtweakVersion()
    {
        return this.minXtweakVersion;
    }

    public List<String> requires()
    {
        return this.requires;
    }

    @Override
    public String toString()
    {
        return this.id + "@" + this.version;
    }
}
