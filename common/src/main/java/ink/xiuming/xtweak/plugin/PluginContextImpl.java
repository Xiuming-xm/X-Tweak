package ink.xiuming.xtweak.plugin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import fi.dy.masa.malilib.config.IConfigBase;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import ink.xiuming.xtweak.api.ConfigBackgroundRenderer;
import ink.xiuming.xtweak.api.PluginConditions;
import ink.xiuming.xtweak.api.PluginContext;
import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.hud.HudElement;
import ink.xiuming.xtweak.hud.HudElementRegistry;
import ink.xiuming.xtweak.hud.HudLayout;
import ink.xiuming.xtweak.hud.HudSize;
import ink.xiuming.xtweak.gui.ConfigScreenBackgrounds;
import ink.xiuming.xtweak.requirements.FeatureRequirements;

/**
 * 每个插件一份的注册上下文。
 *
 * <p>onLoad 阶段的所有注册都先缓冲，onLoad 成功后才提交到全局（配置项 / 分类 / 界面布局 / HUD / tick）；
 * onLoad 抛异常或提交失败则整体丢弃，不留半份注册。插件禁用时停止 tick / HUD 回调并保留配置项。</p>
 */
final class PluginContextImpl implements PluginContext
{
    private static final String TAG = "插件";

    private final PluginManager manager;
    private final PluginDescriptor descriptor;

    private final List<OptionRegistration> pendingOptions = new ArrayList<>();
    private final List<HudElement> pendingHudElements = new ArrayList<>();
    private final List<Consumer<Minecraft>> pendingTicks = new ArrayList<>();
    private final List<Runnable> pendingTickEnds = new ArrayList<>();
    private final List<ConfigBackgroundRenderer> pendingBackgrounds = new ArrayList<>();

    private final List<Consumer<Minecraft>> ticks = new CopyOnWriteArrayList<>();
    private final List<Runnable> tickEnds = new CopyOnWriteArrayList<>();
    private final List<ConfigBackgroundRenderer> registeredBackgrounds = new ArrayList<>();

    /** 已声明的条件（按配置项 name 索引）；提交统一调用 FeatureRequirements.attach。 */
    private final Map<String, PluginConditionsImpl> conditions = new LinkedHashMap<>();

    /** 已提交的注册项：卸载插件时用来从全局表里摘掉（HUD / 功能表）。 */
    private final List<IConfigBase> registeredOptions = new ArrayList<>();
    private final Set<String> registeredHudIds = new LinkedHashSet<>();

    private boolean committed;
    private volatile boolean active;

    PluginContextImpl(PluginManager manager, PluginDescriptor descriptor)
    {
        this.manager = manager;
        this.descriptor = descriptor;
    }

    @Override
    public PluginDescriptor descriptor()
    {
        return this.descriptor;
    }

    @Override
    public String id()
    {
        return this.descriptor.id();
    }

    @Override
    public boolean isEnabled()
    {
        // onLoad 阶段还没有提交，但插件正在被启用，此时也应回答"是"；禁用后 active 为 false。
        return this.active || this.committed == false;
    }

    @Override
    public <T extends IConfigBase> T registerFeatureOption(FeatureCategories.Category category, T option)
    {
        if (option == null)
        {
            return null;
        }

        FeatureCategories.Category target = category == null ? FeatureCategories.Category.ALL : category;

        if (this.committed)
        {
            if (this.manager.applyOption(target, option))
            {
                this.registeredOptions.add(option);
                this.attachConditions(option);
            }
        }
        else
        {
            this.pendingOptions.add(new OptionRegistration(target, option));
        }

        return option;
    }

    @Override
    public PluginConditions declareConditions(IConfigBase option)
    {
        if (option == null)
        {
            return null;
        }

        PluginConditionsImpl declared = this.conditions.get(option.getName());

        if (declared == null)
        {
            declared = new PluginConditionsImpl(option);
            this.conditions.put(option.getName(), declared);
        }

        // 已经提交过的配置项：立即刷新一次 Tooltip，不用等下一次重载。
        if (this.committed)
        {
            this.attachConditions(option);
        }

        return declared;
    }

    @Override
    public void registerHudElement(HudElement element)
    {
        if (element == null)
        {
            return;
        }

        if (this.committed)
        {
            HudElement managed = new ManagedHudElement(this, element);
            HudElementRegistry.register(managed);
            this.registeredHudIds.add(managed.getId());
        }
        else
        {
            this.pendingHudElements.add(element);
        }
    }

    @Override
    public void registerClientTick(Consumer<Minecraft> task)
    {
        if (task == null)
        {
            return;
        }

        if (this.committed)
        {
            this.ticks.add(task);
        }
        else
        {
            this.pendingTicks.add(task);
        }
    }

    @Override
    public void registerClientTickEnd(Runnable task)
    {
        if (task == null)
        {
            return;
        }

        if (this.committed)
        {
            this.tickEnds.add(task);
        }
        else
        {
            this.pendingTickEnds.add(task);
        }
    }

    @Override
    public void registerConfigBackground(ConfigBackgroundRenderer renderer)
    {
        if (renderer == null)
        {
            return;
        }

        if (this.committed)
        {
            this.registerManagedBackground(renderer);
        }
        else
        {
            this.pendingBackgrounds.add(renderer);
        }
    }

    @Override
    public void info(String message, Object... args)
    {
        XtweakLog.info(TAG, this.id(), message, args);
    }

    @Override
    public void warn(String message, Object... args)
    {
        XtweakLog.warn(TAG, this.id(), message, args);
    }

    @Override
    public void error(String message, Object... args)
    {
        XtweakLog.error(TAG, this.id(), message, args);
    }

    @Override
    public void error(String message, Throwable throwable, Object... args)
    {
        XtweakLog.error(TAG, this.id(), message, throwable, args);
    }

    @Override
    public Path gameDirectory()
    {
        try
        {
            return FabricLoader.getInstance().getGameDir();
        }
        catch (Throwable ignored)
        {
            return Path.of(".");
        }
    }

    @Override
    public Path configDirectory()
    {
        try
        {
            return FabricLoader.getInstance().getConfigDir();
        }
        catch (Throwable ignored)
        {
            return Path.of("config");
        }
    }

    /** onLoad 成功后提交全部缓冲注册；返回 false 表示已回滚、插件应标记 FAILED。 */
    synchronized boolean commit()
    {
        if (this.committed)
        {
            return true;
        }

        List<IConfigBase> applied = new ArrayList<>();

        try
        {
            for (OptionRegistration registration : this.pendingOptions)
            {
                if (this.manager.applyOption(registration.category(), registration.option()) == false)
                {
                    throw new IllegalStateException("注册配置项 [" + registration.option().getName() + "] 失败");
                }

                applied.add(registration.option());
                this.registeredOptions.add(registration.option());
            }

            for (HudElement element : this.pendingHudElements)
            {
                HudElement managed = new ManagedHudElement(this, element);
                HudElementRegistry.register(managed);
                this.registeredHudIds.add(managed.getId());
            }

            this.ticks.addAll(this.pendingTicks);
            this.tickEnds.addAll(this.pendingTickEnds);

            for (ConfigBackgroundRenderer renderer : this.pendingBackgrounds)
            {
                this.registerManagedBackground(renderer);
            }

            this.pendingOptions.clear();
            this.pendingHudElements.clear();
            this.pendingTicks.clear();
            this.pendingTickEnds.clear();
            this.pendingBackgrounds.clear();
            this.committed = true;
            this.active = true;

            // 配置项已经进了功能表，此时才能安全注册可用性并刷新 Tooltip。
            for (PluginConditionsImpl declared : this.conditions.values())
            {
                this.attachConditions(declared.option());
            }

            return true;
        }
        catch (Throwable throwable)
        {
            this.manager.discardOptions(applied);

            for (String hudId : this.registeredHudIds)
            {
                try
                {
                    HudElementRegistry.unregister(hudId);
                }
                catch (Throwable ignored)
                {
                }
            }

            this.registeredOptions.clear();
            this.registeredHudIds.clear();
            this.pendingOptions.clear();
            this.pendingHudElements.clear();
            this.pendingTicks.clear();
            this.pendingTickEnds.clear();
            this.pendingBackgrounds.clear();
            XtweakLog.error(TAG, this.id(), "插件注册配置项时抛异常，本次注册已整体回滚", throwable);

            return false;
        }
    }

    void setActive(boolean active)
    {
        this.active = active && this.committed;
    }

    /** 已提交进全局功能表的配置项（复制一份，避免外部改动）。 */
    List<IConfigBase> registeredOptions()
    {
        return new ArrayList<>(this.registeredOptions);
    }

    /** 该实例是否由本插件提交注册过（主配置读写时用身份判断，不依赖 equals）。 */
    boolean containsOption(IConfigBase option)
    {
        if (option == null)
        {
            return false;
        }

        for (IConfigBase registered : this.registeredOptions)
        {
            if (registered == option)
            {
                return true;
            }
        }

        return false;
    }

    /** 已注册的 HUD 元素 id（复制一份）。 */
    Set<String> registeredHudIds()
    {
        return new LinkedHashSet<>(this.registeredHudIds);
    }

    /** 卸载插件时由内核调用：清掉注册记账（全局表由内核负责摘除）。 */
    void clearRegistrations()
    {
        for (ConfigBackgroundRenderer renderer : this.registeredBackgrounds)
        {
            ConfigScreenBackgrounds.unregister(renderer);
        }

        this.registeredBackgrounds.clear();
        this.pendingBackgrounds.clear();
        this.registeredOptions.clear();
        this.registeredHudIds.clear();
    }

    /** 包一层插件状态判断：禁用后不渲染，但重新启用后回调还在。 */
    private void registerManagedBackground(ConfigBackgroundRenderer delegate)
    {
        ConfigBackgroundRenderer managed = (graphics, screen, mouseX, mouseY, tickDelta) ->
        {
            if (this.active)
            {
                try
                {
                    delegate.renderConfigBackground(graphics, screen, mouseX, mouseY, tickDelta);
                }
                catch (Throwable throwable)
                {
                    this.manager.failRuntime(this, throwable, "配置界面背景渲染");
                }
            }
        };

        this.registeredBackgrounds.add(managed);
        ConfigScreenBackgrounds.register(managed);
    }

    private void attachConditions(IConfigBase option)
    {
        if (option == null || this.conditions.containsKey(option.getName()) == false)
        {
            return;
        }

        try
        {
            FeatureRequirements.attach(option);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, this.id(), "刷新插件配置项条件失败（已忽略）：{}", String.valueOf(throwable));
        }
    }

    /** 主线程执行该插件的 tick 回调；任一回调抛异常则停掉该插件（只报一次）。 */
    void runTicks(Minecraft minecraft)
    {
        if (this.committed == false || this.active == false)
        {
            return;
        }

        for (Consumer<Minecraft> task : this.ticks)
        {
            if (this.active == false)
            {
                return;
            }

            try
            {
                task.accept(minecraft);
            }
            catch (Throwable throwable)
            {
                this.manager.failRuntime(this, throwable, "客户端 tick");
                return;
            }
        }

        for (Runnable task : this.tickEnds)
        {
            if (this.active == false)
            {
                return;
            }

            try
            {
                task.run();
            }
            catch (Throwable throwable)
            {
                this.manager.failRuntime(this, throwable, "客户端 tick 末尾");
                return;
            }
        }
    }

    private record OptionRegistration(FeatureCategories.Category category, IConfigBase option)
    {
    }

    /**
     * 包在插件注册的 HUD 元素外面：插件被禁用后不再渲染 / 不再隐藏自己造成布局异常，
     * 但布局的读写仍然转发给插件元素，保证禁用再启用后位置不丢。
     */
    private static final class ManagedHudElement implements HudElement
    {
        private final PluginContextImpl context;
        private final HudElement delegate;

        ManagedHudElement(PluginContextImpl context, HudElement delegate)
        {
            this.context = context;
            this.delegate = delegate;
        }

        @Override
        public String getId()
        {
            return this.delegate.getId();
        }

        @Override
        public String getNameKey()
        {
            return this.delegate.getNameKey();
        }

        @Override
        public HudLayout getLayout()
        {
            return this.delegate.getLayout();
        }

        @Override
        public void setLayout(HudLayout layout)
        {
            this.delegate.setLayout(layout);
        }

        @Override
        public HudLayout createDefaultLayout()
        {
            return this.delegate.createDefaultLayout();
        }

        @Override
        public HudSize measure(Minecraft minecraft)
        {
            return this.delegate.measure(minecraft);
        }

        @Override
        public void render(GuiGraphics graphics, Minecraft minecraft, int width, int height, boolean editing)
        {
            if (this.context.active)
            {
                try
                {
                    this.delegate.render(graphics, minecraft, width, height, editing);
                }
                catch (Throwable throwable)
                {
                    this.context.manager.failRuntime(this.context, throwable, "HUD 渲染");
                }
            }
        }

        @Override
        public boolean isVisible()
        {
            return this.context.active && this.delegate.isVisible();
        }

        @Override
        public boolean isEditable()
        {
            return this.delegate.isEditable();
        }
    }
}
