package ink.xiuming.xtweak.plugin;

import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.event.TickHandler;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.Minecraft;

import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.api.PluginHandle;
import ink.xiuming.xtweak.api.PluginImportResult;
import ink.xiuming.xtweak.api.PluginRuntime;
import ink.xiuming.xtweak.api.PluginSource;
import ink.xiuming.xtweak.api.PluginState;
import ink.xiuming.xtweak.api.XtweakPlugin;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.hud.HudElementRegistry;
import ink.xiuming.xtweak.options.ConfigUiLayout;















public final class PluginManager implements PluginRuntime
{
    
    public static final PluginManager INSTANCE = new PluginManager();

    private static final String TAG = "插件";

    private static final String XTWEAK_DIR_NAME = "xtweak";
    private static final String PLUGIN_DIR_NAME = "plugins";
    private static final String STATE_FILE_NAME = "plugin-states.json";
    private static final String INVALID_ID_PREFIX = "invalid:";

    
    private static final String LEGACY_CONFIG_BACKUP_NAME = ".legacy-config.json";

    private final Map<String, PluginRecord> plugins = new LinkedHashMap<>();
    private final Map<String, Boolean> enabledStates = new LinkedHashMap<>();

    
    private final List<String> pluginOrder = new ArrayList<>();

    private PluginStateStore stateStore;
    private Path configDirectory;
    private Path pluginsDirectory;
    private PluginWatcher watcher;
    private boolean initialized;

    
    private int revision;
    private int tickSnapshotRevision = Integer.MIN_VALUE;
    private PluginRecord[] tickSnapshot = new PluginRecord[0];

    private PluginManager()
    {
    }

    
    public static void initialize()
    {
        INSTANCE.initializeInternal();
    }

    private synchronized void initializeInternal()
    {
        if (this.initialized)
        {
            return;
        }

        this.initialized = true;

        try
        {
            this.prepareDirectories();
            this.backupLegacyConfigOnce();
            this.stateStore = new PluginStateStore(
                    this.configDirectory.resolve(XTWEAK_DIR_NAME).resolve(STATE_FILE_NAME));
            PluginStateStore.Snapshot snapshot = this.stateStore.load();
            this.enabledStates.putAll(snapshot.states());
            this.pluginOrder.addAll(snapshot.order());

            this.discoverFabricPlugins();
            this.discoverHotPlugins();
            this.loadDiscoveredPlugins();
            this.reloadPluginOptions();
            this.startWatcher();

            
            
            try
            {
                TickHandler.getInstance().registerClientTickHandler(PluginManager.INSTANCE::onClientTick);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(TAG, "注册 tick", "注册客户端 tick 失败，热加载插件 tick 回调不可用：{}",
                        String.valueOf(throwable));
            }

            this.touch();
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(TAG, "初始化", "插件系统初始化失败（已跳过插件加载，其余功能不受影响）", throwable);
        }
        finally
        {
            XtweakPlugins.bind(this);
        }

        XtweakLog.info(TAG, "初始化", "插件系统就绪：已发现 {} 个插件，其中 {} 个已加载",
                this.plugins.size(), this.countLoaded());
    }

    private void prepareDirectories()
    {
        try
        {
            this.configDirectory = FabricLoader.getInstance().getConfigDir();
        }
        catch (Throwable ignored)
        {
            this.configDirectory = Path.of("config");
        }

        this.pluginsDirectory = this.configDirectory.resolve(XTWEAK_DIR_NAME).resolve(PLUGIN_DIR_NAME);

        try
        {
            Files.createDirectories(this.pluginsDirectory);
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(TAG, "创建目录", "无法创建插件目录 {}（插件加载仍会继续尝试）：{}",
                    this.pluginsDirectory, String.valueOf(throwable));
        }
    }

    private void discoverFabricPlugins()
    {
        for (PluginCandidate candidate : FabricPluginLoader.scan())
        {
            this.addCandidate(candidate);
        }
    }

    private void discoverHotPlugins()
    {
        for (PluginCandidate candidate : HotPluginLoader.scan(this.pluginsDirectory))
        {
            this.addCandidate(candidate);
        }
    }

    private void loadDiscoveredPlugins()
    {
        for (PluginRecord record : new ArrayList<>(this.plugins.values()))
        {
            if (record.enabled && record.state == PluginState.DISCOVERED
                    && record.error == null && record.plugin == null)
            {
                this.loadPlugin(record);
            }
        }
    }

    private PluginRecord addCandidate(PluginCandidate candidate)
    {
        if (candidate == null || candidate.descriptor() == null)
        {
            return null;
        }

        PluginDescriptor descriptor = candidate.descriptor();
        String id = descriptor.id();

        if (id == null || id.isBlank())
        {
            XtweakLog.error(TAG, "扫描插件", "跳过缺少 id 的插件（jar：{}）", candidate.jarPath());
            return null;
        }

        if (this.plugins.containsKey(id))
        {
            XtweakLog.error(TAG, "扫描插件", "跳过重复 id 的插件 [{}]（{}）；同一 id 只加载一个",
                    id, candidate.jarPath());
            return null;
        }

        PluginRecord record = new PluginRecord(candidate);

        if (candidate.valid() == false)
        {
            record.state = PluginState.FAILED;
            record.error = candidate.error();
            record.enabled = false;
            XtweakLog.error(TAG, "扫描插件", "插件无法加载，已跳过（可在插件管理器里查看原因）：{}",
                    candidate.error());
        }
        else
        {
            record.enabled = Boolean.TRUE.equals(this.enabledStates.getOrDefault(id, Boolean.TRUE));
            this.validate(record);
        }

        this.plugins.put(id, record);

        if (id.startsWith(INVALID_ID_PREFIX) == false && this.pluginOrder.contains(id) == false)
        {
            this.pluginOrder.add(id);
        }

        return record;
    }

    
    private void validate(PluginRecord record)
    {
        PluginDescriptor descriptor = record.descriptor;

        if (descriptor.apiVersion() > XtweakPlugins.API_VERSION)
        {
            this.markIncompatible(record, "插件 API 版本 " + descriptor.apiVersion()
                    + " 高于 X-Tweak 支持的 " + XtweakPlugins.API_VERSION);
            return;
        }

        if (descriptor.apiVersion() <= 0)
        {
            this.markIncompatible(record, "插件 API 版本非法：" + descriptor.apiVersion());
            return;
        }

        if (descriptor.minXtweakVersion().isBlank() == false
                && isXtweakVersionAtLeast(descriptor.minXtweakVersion()) == false)
        {
            this.markIncompatible(record, "需要 X-Tweak " + descriptor.minXtweakVersion()
                    + " 或更高版本（当前 " + currentXtweakVersion() + "）");
            return;
        }

        List<String> missing = new ArrayList<>();

        for (String modId : descriptor.requires())
        {
            if (modId == null || modId.isBlank())
            {
                continue;
            }

            boolean loaded;

            try
            {
                loaded = FabricLoader.getInstance().isModLoaded(modId);
            }
            catch (Throwable ignored)
            {
                loaded = false;
            }

            if (loaded == false)
            {
                missing.add(modId);
            }
        }

        if (missing.isEmpty() == false)
        {
            record.state = PluginState.DISCOVERED;
            record.error = "缺少前置模组：" + String.join("、", missing);
            XtweakLog.warn(TAG, descriptor.id(), "插件所需前置模组缺失，本次不加载：{}", record.error);
        }
    }

    private void markIncompatible(PluginRecord record, String reason)
    {
        record.state = PluginState.INCOMPATIBLE;
        record.error = reason;
        record.enabled = false;
        XtweakLog.warn(TAG, record.descriptor.id(), "插件版本不兼容，已跳过加载：{}", reason);
    }

    private boolean loadPlugin(PluginRecord record)
    {
        String id = record.descriptor.id();

        try
        {
            
            
            
            if (record.source == PluginSource.HOT_FOLDER && record.jarPath != null
                    && HotPluginLoader.hasMixinConfiguration(record.jarPath))
            {
                throw new IllegalStateException(HotPluginLoader.mixinChannelError());
            }

            XtweakPlugin plugin;

            if (record.source == PluginSource.FABRIC_MOD)
            {
                if (record.entrypoint == null)
                {
                    throw new IllegalStateException("缺少 Fabric 入口点实例");
                }

                plugin = record.entrypoint.getEntrypoint();
            }
            else
            {
                record.classLoader = HotPluginLoader.createClassLoader(record.jarPath);
                plugin = HotPluginLoader.instantiate(record.classLoader, record.descriptor.mainClass());
            }

            if (plugin == null)
            {
                throw new IllegalStateException("插件主类没有返回实例");
            }

            PluginContextImpl context = new PluginContextImpl(this, record.descriptor);
            plugin.onLoad(context);

            if (context.commit() == false)
            {
                throw new IllegalStateException("插件注册配置项失败，本次注册已整体回滚");
            }

            record.plugin = plugin;
            record.context = context;
            record.state = PluginState.LOADED;
            record.error = null;

            
            this.loadPluginConfig(record);

            try
            {
                plugin.onEnable();
            }
            catch (Throwable throwable)
            {
                
                context.setActive(false);
                record.state = PluginState.FAILED;
                record.error = "onEnable 抛异常：" + describe(throwable);
                XtweakLog.error(TAG, id, "插件 onEnable 抛异常，已标记 FAILED（已注册的配置项保留）", throwable);
                return false;
            }

            if (record.source == PluginSource.HOT_FOLDER && record.jarPath != null)
            {
                
                HotPluginLanguage.enqueue(record.jarPath);
            }

            XtweakLog.info(TAG, id, "插件加载成功：{} v{}（来源：{}，API {}）",
                    record.descriptor.name(), record.descriptor.version(),
                    record.source == PluginSource.FABRIC_MOD ? "Fabric 模组" : "热加载",
                    record.descriptor.apiVersion());

            return true;
        }
        catch (Throwable throwable)
        {
            if (record.classLoader != null)
            {
                closeQuietly(record.classLoader);
                record.classLoader = null;
            }

            record.plugin = null;
            record.context = null;
            record.state = PluginState.FAILED;
            record.error = describe(throwable);
            XtweakLog.error(TAG, id, "插件加载失败，已标记 FAILED 并跳过（不影响其他插件与客户端启动）", throwable);

            return false;
        }
    }

    private void unloadHotPlugin(PluginRecord record)
    {
        if (record.plugin != null && record.enabled && record.state == PluginState.LOADED)
        {
            try
            {
                record.plugin.onDisable();
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(TAG, record.descriptor.id(), "插件 onDisable 抛异常（已忽略）：{}",
                        String.valueOf(throwable));
            }
        }

        if (record.plugin != null)
        {
            try
            {
                record.plugin.onUnload();
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(TAG, record.descriptor.id(), "插件 onUnload 抛异常（已忽略）：{}",
                        String.valueOf(throwable));
            }
        }

        
        this.savePluginConfig(record);
        HotPluginLanguage.unload(record.jarPath);
        this.releaseRegistrations(record);

        if (record.classLoader != null)
        {
            closeQuietly(record.classLoader);
            record.classLoader = null;
        }

        record.plugin = null;
        record.context = null;
        this.touch();
    }

    private static void closeQuietly(URLClassLoader classLoader)
    {
        try
        {
            classLoader.close();
        }
        catch (Throwable ignored)
        {
        }
    }

    
    private boolean removeMissingHotPlugins()
    {
        boolean removed = false;
        Iterator<PluginRecord> iterator = this.plugins.values().iterator();

        while (iterator.hasNext())
        {
            PluginRecord record = iterator.next();

            if (record.source != PluginSource.HOT_FOLDER || record.jarPath == null
                    || Files.isRegularFile(record.jarPath))
            {
                continue;
            }

            this.unloadHotPlugin(record);
            iterator.remove();
            this.pluginOrder.remove(record.descriptor.id());
            removed = true;
            XtweakLog.info(TAG, record.descriptor.id(), "插件 jar 已被移除，已停止回调并卸载（类仍驻留到下次重启）");
        }

        return removed;
    }

    private boolean containsJar(Path jar)
    {
        Path target = normalize(jar);

        for (PluginRecord record : this.plugins.values())
        {
            if (record.jarPath != null && normalize(record.jarPath).equals(target))
            {
                return true;
            }
        }

        return false;
    }

    private static Path normalize(Path path)
    {
        try
        {
            return path.toAbsolutePath().normalize();
        }
        catch (Throwable ignored)
        {
            return path;
        }
    }

    @Override
    public synchronized List<PluginHandle> handles()
    {
        List<PluginHandle> list = new ArrayList<>(this.plugins.size());

        for (PluginRecord record : this.plugins.values())
        {
            list.add(this.toHandle(record));
        }

        
        list.sort(Comparator.comparingInt((PluginHandle handle) -> this.orderIndex(handle.id())));

        return List.copyOf(list);
    }

    private int orderIndex(String pluginId)
    {
        int index = this.pluginOrder.indexOf(pluginId);

        return index < 0 ? Integer.MAX_VALUE : index;
    }

    @Override
    public synchronized PluginHandle handle(String pluginId)
    {
        PluginRecord record = pluginId == null ? null : this.plugins.get(pluginId);

        return record == null ? null : this.toHandle(record);
    }

    private PluginHandle toHandle(PluginRecord record)
    {
        String jarName = record.jarPath == null ? null : record.jarPath.getFileName().toString();

        return new PluginHandle(record.descriptor, record.source, record.state, record.enabled,
                record.error, jarName, record.source == PluginSource.HOT_FOLDER,
                record.source == PluginSource.FABRIC_MOD);
    }

    @Override
    public synchronized boolean setEnabled(String pluginId, boolean enabled)
    {
        PluginRecord record = pluginId == null ? null : this.plugins.get(pluginId);

        if (record == null)
        {
            XtweakLog.warn(TAG, "启用状态", "找不到插件 [{}]，启用 / 禁用被忽略", pluginId);
            return false;
        }

        if (record.enabled == enabled)
        {
            return false;
        }

        if (enabled && record.state == PluginState.INCOMPATIBLE)
        {
            XtweakLog.warn(TAG, pluginId, "插件版本不兼容，不能启用：{}", record.error);
            return false;
        }

        if (enabled)
        {
            record.enabled = true;

            if (record.plugin == null)
            {
                this.loadPlugin(record);
            }
            else
            {
                
                this.restoreRegistrations(record);

                if (record.context != null)
                {
                    record.context.setActive(true);
                }

                record.state = PluginState.LOADED;
                record.error = null;

                try
                {
                    record.plugin.onEnable();
                }
                catch (Throwable throwable)
                {
                    if (record.context != null)
                    {
                        record.context.setActive(false);
                    }

                    record.state = PluginState.FAILED;
                    record.error = "onEnable 抛异常：" + describe(throwable);
                    XtweakLog.error(TAG, pluginId, "插件 onEnable 抛异常，已标记 FAILED", throwable);
                }
            }
        }
        else
        {
            record.enabled = false;

            if (record.source == PluginSource.HOT_FOLDER
                    && (record.plugin != null || record.classLoader != null))
            {
                
                
                
                this.unloadHotPlugin(record);
                record.state = PluginState.DISABLED;
                record.error = null;
            }
            else
            {
                
                this.savePluginConfig(record);

                if (record.context != null)
                {
                    
                    this.removeOptions(record.context.registeredOptions());
                    record.context.setActive(false);
                }

                if (record.plugin != null && record.state == PluginState.LOADED)
                {
                    try
                    {
                        record.plugin.onDisable();
                    }
                    catch (Throwable throwable)
                    {
                        XtweakLog.warn(TAG, pluginId, "插件 onDisable 抛异常（已忽略）：{}", String.valueOf(throwable));
                    }

                    record.state = PluginState.DISABLED;
                }
            }
        }

        this.persistStates();
        this.touch();

        return true;
    }

    @Override
    public synchronized int reloadHotPlugins()
    {
        if (this.initialized == false || this.pluginsDirectory == null)
        {
            return 0;
        }

        boolean changed = this.removeMissingHotPlugins();
        int loaded = 0;

        for (PluginCandidate candidate : HotPluginLoader.scan(this.pluginsDirectory))
        {
            if (candidate.jarPath() != null && this.containsJar(candidate.jarPath()))
            {
                continue;
            }

            PluginRecord record = this.addCandidate(candidate);

            if (record == null)
            {
                continue;
            }

            changed = true;

            if (record.enabled && record.state == PluginState.DISCOVERED
                    && record.error == null && record.plugin == null)
            {
                if (this.loadPlugin(record))
                {
                    loaded++;
                }
            }
        }

        if (loaded > 0)
        {
            this.reloadPluginOptions();
        }

        if (changed)
        {
            this.persistStates();
            this.touch();
        }

        return loaded;
    }

    @Override
    public Path pluginsDirectory()
    {
        if (this.pluginsDirectory == null)
        {
            try
            {
                this.configDirectory = FabricLoader.getInstance().getConfigDir();
            }
            catch (Throwable ignored)
            {
                this.configDirectory = Path.of("config");
            }

            this.pluginsDirectory = this.configDirectory.resolve(XTWEAK_DIR_NAME).resolve(PLUGIN_DIR_NAME);
        }

        try
        {
            Files.createDirectories(this.pluginsDirectory);
        }
        catch (Throwable ignored)
        {
        }

        return this.pluginsDirectory;
    }

    @Override
    public void openPluginsDirectory()
    {
        Path directory = this.pluginsDirectory();

        try
        {
            if (java.awt.Desktop.isDesktopSupported())
            {
                java.awt.Desktop.getDesktop().open(directory.toFile());
                return;
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "打开目录", "调用系统文件管理器失败：{}", String.valueOf(throwable));
        }

        XtweakLog.warn(TAG, "打开目录", "无法自动打开插件目录，请手动前往：{}", directory.toAbsolutePath());
    }

    
    public void onClientTick(Minecraft minecraft)
    {
        if (this.initialized == false || minecraft == null)
        {
            return;
        }

        HotPluginLanguage.tick();

        
        if (this.tickSnapshotRevision != this.revision)
        {
            this.tickSnapshot = this.plugins.values().toArray(new PluginRecord[0]);
            this.tickSnapshotRevision = this.revision;
        }

        for (PluginRecord record : this.tickSnapshot)
        {
            if (record.enabled == false || record.state != PluginState.LOADED || record.context == null)
            {
                continue;
            }

            record.context.runTicks(minecraft);
        }
    }

    
    boolean applyOption(FeatureCategories.Category category, IConfigBase option)
    {
        if (option == null)
        {
            return false;
        }

        try
        {
            
            if (XTweakConfigs.Features.OPTIONS.contains(option))
            {
                return true;
            }

            if (this.hasDuplicateName(option))
            {
                return false;
            }

            XTweakConfigs.Features.OPTIONS.add(option);
            FeatureCategories.registerOptionName(
                    category == null ? FeatureCategories.Category.ALL : category, option.getName());
            ConfigUiLayout.registerDynamic(List.of(option));

            return true;
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(TAG, "注册配置项", "注册插件配置项 [{}] 失败", throwable, option.getName());
            return false;
        }
    }

    
    private boolean hasDuplicateName(IConfigBase option)
    {
        for (IConfigBase existing : XTweakConfigs.Features.OPTIONS)
        {
            if (existing != option && existing.getName().equals(option.getName()))
            {
                XtweakLog.error(TAG, "注册配置项",
                        "插件配置项 [{}] 与已有配置项同名，已拒绝注册（配置名必须全局唯一）", option.getName());
                return true;
            }
        }

        return false;
    }

    void removeOptions(List<IConfigBase> options)
    {
        if (options == null || options.isEmpty())
        {
            return;
        }

        try
        {
            XTweakConfigs.Features.OPTIONS.removeAll(options);
        }
        catch (Throwable ignored)
        {
        }
    }

    
    void discardOptions(List<IConfigBase> options)
    {
        this.removeOptions(options);

        try
        {
            ConfigUiLayout.unregisterDynamic(options);
        }
        catch (Throwable ignored)
        {
        }
    }

    




    void savePluginConfig(PluginRecord record)
    {
        PluginContextImpl context = record == null ? null : record.context;

        if (context == null || this.configDirectory == null)
        {
            return;
        }

        List<IConfigBase> options = context.registeredOptions();

        if (options.isEmpty())
        {
            return;
        }

        try
        {
            new PluginConfigStore(this.pluginConfigDirectory(record.descriptor.id())).save(options);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, record.descriptor.id(), "保存插件独立配置失败（已忽略）：{}",
                    String.valueOf(throwable));
        }
    }

    





    private void backupLegacyConfigOnce()
    {
        if (this.configDirectory == null || this.pluginsDirectory == null)
        {
            return;
        }

        Path source = this.configDirectory.resolve(Reference.MOD_ID + ".json");
        Path backup = this.pluginsDirectory.resolve(LEGACY_CONFIG_BACKUP_NAME);

        if (Files.isRegularFile(source) == false || Files.isRegularFile(backup))
        {
            return;
        }

        try
        {
            Files.createDirectories(this.pluginsDirectory);
            Files.copy(source, backup);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "插件配置", "备份旧主配置到 {} 失败（已忽略）：{}", backup,
                    String.valueOf(throwable));
        }
    }

    
    private void loadPluginConfig(PluginRecord record)
    {
        if (record == null || record.context == null || this.configDirectory == null)
        {
            return;
        }

        List<IConfigBase> options = record.context.registeredOptions();

        if (options.isEmpty())
        {
            return;
        }

        try
        {
            PluginConfigStore store = new PluginConfigStore(this.pluginConfigDirectory(record.descriptor.id()));

            if (store.load(options))
            {
                return;
            }

            
            
            store.migrate(options,
                    this.configDirectory.resolve(Reference.MOD_ID + ".json"),
                    this.pluginsDirectory == null ? null
                            : this.pluginsDirectory.resolve(LEGACY_CONFIG_BACKUP_NAME));
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, record.descriptor.id(), "读取插件独立配置失败（已忽略）：{}",
                    String.valueOf(throwable));
        }
    }

    





    private void restoreRegistrations(PluginRecord record)
    {
        PluginContextImpl context = record == null ? null : record.context;

        if (context == null)
        {
            return;
        }

        for (IConfigBase option : context.registeredOptions())
        {
            
            this.applyOption(FeatureCategories.Category.ALL, option);
        }
    }

    
    private Path pluginConfigDirectory(String pluginId)
    {
        Path root = this.configDirectory;

        if (root == null)
        {
            try
            {
                root = FabricLoader.getInstance().getConfigDir();
            }
            catch (Throwable ignored)
            {
                root = Path.of("config");
            }
        }

        return root.resolve(XTWEAK_DIR_NAME).resolve(PLUGIN_DIR_NAME).resolve(safeDirectoryName(pluginId));
    }

    
    private static String safeDirectoryName(String pluginId)
    {
        if (pluginId == null || pluginId.isBlank())
        {
            return "unknown";
        }

        String name = pluginId.replaceAll("[^a-zA-Z0-9._-]", "_");

        return name.isEmpty() ? "unknown" : name;
    }

    
    void failRuntime(PluginContextImpl context, Throwable throwable, String step)
    {
        PluginRecord record = this.findByContext(context);

        if (record == null)
        {
            XtweakLog.error(TAG, step, "插件回调抛异常（插件记录已不存在）", throwable);
            return;
        }

        context.setActive(false);
        record.state = PluginState.FAILED;
        record.error = step + " 抛异常：" + describe(throwable);

        XtweakLog.error(TAG, record.descriptor.id(),
                "插件在「" + step + "」抛异常：已停止该插件回调并标记 FAILED（本次只报一次）", throwable);

        if (record.plugin != null)
        {
            try
            {
                record.plugin.onDisable();
            }
            catch (Throwable ignored)
            {
            }
        }

        this.persistStates();
        this.touch();
    }

    private PluginRecord findByContext(PluginContextImpl context)
    {
        for (PluginRecord record : this.plugins.values())
        {
            if (record.context == context)
            {
                return record;
            }
        }

        return null;
    }

    @Override
    public synchronized int revision()
    {
        return this.revision;
    }

    private void touch()
    {
        this.revision++;
    }

    @Override
    public synchronized Path pluginConfigPath(String pluginId)
    {
        return this.pluginConfigDirectory(pluginId);
    }

    




    public synchronized void savePluginConfigs()
    {
        if (this.initialized == false || this.configDirectory == null)
        {
            return;
        }

        for (PluginRecord record : this.plugins.values())
        {
            if (record.descriptor.id().startsWith(INVALID_ID_PREFIX))
            {
                continue;
            }

            this.savePluginConfig(record);
        }
    }

    
    public synchronized boolean isPluginOption(IConfigBase option)
    {
        if (option == null || this.initialized == false)
        {
            return false;
        }

        for (PluginRecord record : this.plugins.values())
        {
            PluginContextImpl context = record.context;

            if (context != null && context.containsOption(option))
            {
                return true;
            }
        }

        return false;
    }

    @Override
    public synchronized PluginImportResult importPluginJars(List<Path> jars)
    {
        List<String> errors = new ArrayList<>();

        if (this.initialized == false || this.pluginsDirectory == null)
        {
            return new PluginImportResult(0, jars == null ? 0 : jars.size(), List.of("插件系统尚未初始化"));
        }

        if (jars == null || jars.isEmpty())
        {
            return new PluginImportResult(0, 0, errors);
        }

        Path directory = this.pluginsDirectory();
        Set<Path> forceReload = new LinkedHashSet<>();
        List<Path> importedTargets = new ArrayList<>();
        int imported = 0;

        for (Path source : jars)
        {
            String label = source == null || source.getFileName() == null
                    ? "(未知文件)" : source.getFileName().toString();

            try
            {
                if (source == null || Files.isRegularFile(source) == false)
                {
                    errors.add(shortError(label + "：不是文件"));
                    continue;
                }

                if (label.toLowerCase(Locale.ROOT).endsWith(".jar") == false)
                {
                    errors.add(shortError(label + "：不是 .jar 文件"));
                    continue;
                }

                
                
                try
                {
                    HotPluginLoader.readDescriptor(source);
                }
                catch (Throwable throwable)
                {
                    errors.add(shortError(label + "：缺少有效的 " + XtweakPlugins.DESCRIPTOR_FILE));
                    continue;
                }

                Path target = directory.resolve(label);
                boolean sameFile = false;

                try
                {
                    sameFile = Files.isSameFile(source, target);
                }
                catch (Throwable ignored)
                {
                }

                if (sameFile == false)
                {
                    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                }

                imported++;
                importedTargets.add(target);

                if (this.findHotRecordByJar(target) != null)
                {
                    
                    forceReload.add(target);
                }
            }
            catch (Throwable throwable)
            {
                errors.add(shortError(label + "：导入失败（" + describe(throwable) + "）"));
            }
        }

        for (Path target : forceReload)
        {
            PluginRecord record = this.findHotRecordByJar(target);

            if (record != null)
            {
                this.hardReloadHotPlugin(record);
            }
        }

        int loaded = this.reloadHotPlugins();

        int failedImports = 0;

        
        
        for (Path target : importedTargets)
        {
            PluginRecord record = this.findHotRecordByJar(target);

            if (record != null && record.state == PluginState.FAILED)
            {
                failedImports++;
                errors.add(shortError(target.getFileName() + "：" + (record.error == null ? "插件加载失败" : record.error)));
            }
        }

        imported = Math.max(0, imported - failedImports);

        if (imported > 0 || failedImports > 0)
        {
            XtweakLog.info(TAG, "导入插件", "导入 {} 个热加载插件（新加载 {} 个，拒绝 {} 个）",
                    imported, loaded, errors.size());
        }

        this.touch();

        return new PluginImportResult(imported, errors.size(), errors);
    }

    @Override
    public synchronized boolean movePlugin(String pluginId, int delta)
    {
        if (pluginId == null || delta == 0)
        {
            return false;
        }

        int index = this.pluginOrder.indexOf(pluginId);

        if (index < 0)
        {
            return false;
        }

        int target = Math.max(0, Math.min(this.pluginOrder.size() - 1, index + delta));

        if (target == index)
        {
            return false;
        }

        String moved = this.pluginOrder.remove(index);
        this.pluginOrder.add(target, moved);
        this.persistStates();
        this.touch();

        return true;
    }

    
    void onHotPluginsDirectoryChanged(Set<String> fileNames)
    {
        if (this.initialized == false || this.pluginsDirectory == null
                || fileNames == null || fileNames.isEmpty())
        {
            return;
        }

        synchronized (this)
        {
            for (String fileName : fileNames)
            {
                if (fileName == null || fileName.toLowerCase(Locale.ROOT).endsWith(".jar") == false)
                {
                    continue;
                }

                Path jar = this.pluginsDirectory.resolve(fileName);
                PluginRecord record = this.findHotRecordByJar(jar);

                if (Files.isRegularFile(jar) == false)
                {
                    if (record != null)
                    {
                        String id = record.descriptor.id();
                        this.unloadHotPlugin(record);
                        this.plugins.remove(id);
                        this.pluginOrder.remove(id);
                        this.persistStates();
                        this.touch();
                        XtweakLog.info(TAG, id, "插件 jar 已被删除，已停止回调并卸载（类仍驻留到下次重启）");
                    }

                    continue;
                }

                if (record != null)
                {
                    
                    
                    String stamp = jarStamp(jar);

                    if (stamp != null && stamp.equals(record.jarStamp))
                    {
                        continue;
                    }

                    record.jarStamp = stamp;
                    this.hardReloadHotPlugin(record);
                }
                else
                {
                    this.reloadHotPlugins();
                }
            }
        }
    }

    



    private void hardReloadHotPlugin(PluginRecord record)
    {
        if (record == null || record.jarPath == null)
        {
            return;
        }

        Path jar = record.jarPath;
        String oldId = record.descriptor.id();
        boolean wasEnabled = record.enabled;
        boolean wasFailed = record.state == PluginState.FAILED;

        this.unloadHotPlugin(record);

        try
        {
            
            
            if (HotPluginLoader.hasMixinConfiguration(jar)
                    && (wasFailed == false || HotPluginLoader.retryMixin(jar) == false))
            {
                record.plugin = null;
                record.context = null;
                record.state = PluginState.FAILED;
                
                record.error = "含 mixin 的插件 jar 已变化，mixin 配置不能热替换，请重启游戏后生效";
                XtweakLog.warn(TAG, oldId, "插件 jar 已变化且含 mixin，已拒绝热加载：{}", record.error);
                this.touch();

                return;
            }

            PluginDescriptor descriptor = HotPluginLoader.readDescriptor(jar);
            PluginCandidate candidate = new PluginCandidate(descriptor, PluginSource.HOT_FOLDER, jar, null, null);
            PluginRecord next = new PluginRecord(candidate);
            next.enabled = wasEnabled;
            this.validate(next);

            String newId = descriptor.id();

            if (newId.equals(oldId) == false && this.plugins.containsKey(newId))
            {
                throw new IllegalStateException("新的插件 id [" + newId + "] 与已存在的插件重复");
            }

            this.plugins.remove(oldId);
            this.plugins.put(newId, next);

            int index = this.pluginOrder.indexOf(oldId);

            if (index >= 0)
            {
                this.pluginOrder.set(index, newId);
            }
            else if (this.pluginOrder.contains(newId) == false)
            {
                this.pluginOrder.add(newId);
            }

            if (next.enabled && next.state == PluginState.DISCOVERED
                    && next.error == null && next.plugin == null)
            {
                this.loadPlugin(next);
            }

            this.reloadPluginOptions();
            this.persistStates();
            XtweakLog.info(TAG, newId, "插件 jar 已变化，已热重载（{}）",
                    oldId.equals(newId) ? newId : oldId + " -> " + newId);
        }
        catch (Throwable throwable)
        {
            record.plugin = null;
            record.context = null;
            record.state = PluginState.FAILED;
            record.error = "重新读取描述符失败：" + describe(throwable);
            XtweakLog.error(TAG, oldId, "插件热重载失败，已标记 FAILED", throwable);
        }

        this.touch();
    }

    
    private static String jarStamp(Path jar)
    {
        if (jar == null)
        {
            return null;
        }

        try
        {
            return Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private PluginRecord findHotRecordByJar(Path jar)
    {
        Path target = normalize(jar);

        for (PluginRecord record : this.plugins.values())
        {
            if (record.source == PluginSource.HOT_FOLDER && record.jarPath != null
                    && normalize(record.jarPath).equals(target))
            {
                return record;
            }
        }

        return null;
    }

    
    private void releaseRegistrations(PluginRecord record)
    {
        PluginContextImpl context = record == null ? null : record.context;

        if (context == null)
        {
            return;
        }

        try
        {
            this.discardOptions(context.registeredOptions());

            for (String hudId : context.registeredHudIds())
            {
                try
                {
                    HudElementRegistry.unregister(hudId);
                }
                catch (Throwable ignored)
                {
                }
            }

            context.clearRegistrations();
            context.setActive(false);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, record.descriptor.id(), "释放插件注册项时抛异常（已忽略）：{}",
                    String.valueOf(throwable));
        }
    }

    private void startWatcher()
    {
        if (this.watcher != null || this.pluginsDirectory == null)
        {
            return;
        }

        try
        {
            this.watcher = new PluginWatcher(this, this.pluginsDirectory);
            this.watcher.start();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "实时监视", "启动插件目录实时监视失败（拖拽导入与手动重扫仍可用）：{}",
                    String.valueOf(throwable));
        }
    }

    private static String shortError(String text)
    {
        if (text == null)
        {
            return "";
        }

        return text.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private void reloadPluginOptions()
    {
        try
        {
            XTweakConfigHandler.reloadPluginOptionsNow();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "读取插件配置", "重新读取插件配置项失败：{}", String.valueOf(throwable));
        }
    }

    private void persistStates()
    {
        if (this.stateStore == null)
        {
            return;
        }

        for (PluginRecord record : this.plugins.values())
        {
            if (record.descriptor.id().startsWith(INVALID_ID_PREFIX))
            {
                continue;
            }

            this.enabledStates.put(record.descriptor.id(), record.enabled);
        }

        this.stateStore.save(this.enabledStates, this.pluginOrder);
    }

    private int countLoaded()
    {
        int count = 0;

        for (PluginRecord record : this.plugins.values())
        {
            if (record.state == PluginState.LOADED)
            {
                count++;
            }
        }

        return count;
    }

    private static String currentXtweakVersion()
    {
        try
        {
            return FabricLoader.getInstance().getModContainer(Reference.MOD_ID)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse(Reference.MOD_VERSION);
        }
        catch (Throwable ignored)
        {
            return Reference.MOD_VERSION;
        }
    }

    private static boolean isXtweakVersionAtLeast(String minVersion)
    {
        String current = currentXtweakVersion();

        try
        {
            return Version.parse(current).compareTo(Version.parse(minVersion)) >= 0;
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "版本校验", "无法比较版本 {} 与 {}，本次放行：{}",
                    current, minVersion, String.valueOf(throwable));
            return true;
        }
    }

    private static String describe(Throwable throwable)
    {
        if (throwable == null)
        {
            return "未知错误";
        }

        String message = XtweakLog.sanitize(throwable.getMessage());

        return (message == null || message.isBlank())
                ? throwable.getClass().getSimpleName()
                : throwable.getClass().getSimpleName() + ": " + message;
    }

    
    private static final class PluginRecord
    {
        private final PluginDescriptor descriptor;
        private final PluginSource source;
        private final Path jarPath;
        private final EntrypointContainer<XtweakPlugin> entrypoint;

        private URLClassLoader classLoader;
        private XtweakPlugin plugin;
        private PluginContextImpl context;
        private PluginState state = PluginState.DISCOVERED;
        private boolean enabled;
        private String error;
        
        private String jarStamp;

        private PluginRecord(PluginCandidate candidate)
        {
            this.descriptor = candidate.descriptor();
            this.source = candidate.source();
            this.jarPath = candidate.jarPath();
            this.entrypoint = candidate.entrypoint();
            this.jarStamp = jarStamp(this.jarPath);
        }
    }
}
