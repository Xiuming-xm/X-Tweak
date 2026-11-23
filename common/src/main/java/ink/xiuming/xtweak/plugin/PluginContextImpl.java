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

    
    private final Map<String, PluginConditionsImpl> conditions = new LinkedHashMap<>();

    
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

    
    List<IConfigBase> registeredOptions()
    {
        return new ArrayList<>(this.registeredOptions);
    }

    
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

    
    Set<String> registeredHudIds()
    {
        return new LinkedHashSet<>(this.registeredHudIds);
    }

    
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
