package ink.xiuming.xtweak.options;

import ink.xiuming.xtweak.config.XTweakConfigs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.gui.CrossModRenameScreen;
import ink.xiuming.xtweak.gui.XTweakConfigGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import fi.dy.masa.malilib.util.StringUtils;








public final class CrossModEdit
{
    private static final char SEP = (char) 1;
    private static final String ORDER = "order";
    private static final String NAME = "name";
    private static final String TIP = "tip";
    private static final String HIDE = "hide";

    private static boolean active;
    private static String activePage = "";

    private static boolean editing;
    private static String sessionPage = "";
    private static List<String> sessionOrder;
    private static Map<String, String> sessionNames;
    private static Map<String, String> sessionTips;
    private static Set<String> sessionHidden;

    private static ink.xiuming.xtweak.gui.ICrossModList currentList;
    private static String currentListPage = "";
    private static IConfigBase dragSource;
    private static String dragSourceName;
    private static String dragTargetName;
    private static boolean dragWasDown;

    private static final Map<String, List<String>> ORDER_BY_PAGE = new LinkedHashMap<>();
    private static final Map<String, Map<String, String>> NAMES = new LinkedHashMap<>();
    private static final Map<String, Map<String, String>> TIPS = new LinkedHashMap<>();
    private static final Map<String, Set<String>> HIDDEN = new LinkedHashMap<>();
    
    private static final Map<String, String> BASE_NAMES = new java.util.LinkedHashMap<>();
    private static final Map<String, String> BASE_TIPS = new java.util.LinkedHashMap<>();
    private static boolean loaded;


    private CrossModEdit()
    {
    }

    public static boolean enabled()
    {
        return XTweakConfigs.Features.EDIT_MODE_ALL_MALILIB.getBooleanValue();
    }

    public static String pageOf(Object screen)
    {
        return screen == null ? "" : screen.getClass().getName();
    }

    public static boolean isActiveFor(Object screen)
    {
        return enabled() && active && screen != null && screen instanceof XTweakConfigGui == false
                && pageOf(screen).equals(activePage);
    }

    public static boolean toggle(Object screen)
    {
        if (screen == null || screen instanceof XTweakConfigGui || enabled() == false)
        {
            return false;
        }

        String page = pageOf(screen);

        if (active && page.equals(activePage))
        {
            closeContext();
            cancelSession();
            active = false;
            activePage = "";
        }
        else
        {
            ensureLoaded();
            closeContext();
            beginSession(page);
            active = true;
            activePage = page;
        }

        return true;
    }

    
    public static void reload()
    {
        loaded = false;
        ORDER_BY_PAGE.clear();
        NAMES.clear();
        TIPS.clear();
        HIDDEN.clear();
        BASE_NAMES.clear();
        BASE_TIPS.clear();
        ensureLoaded();
    }

    
    public static void setCurrentList(String page, ink.xiuming.xtweak.gui.ICrossModList list)
    {
        currentListPage = page == null ? "" : page;
        currentList = list;
    }

    public static ink.xiuming.xtweak.gui.ICrossModList currentList(Object screen)
    {
        return screen != null && currentList != null && pageOf(screen).equals(currentListPage)
                ? currentList : null;
    }

    public static void beginDrag(IConfigBase config)
    {
        dragSource = config;
        dragSourceName = config == null ? null : config.getName();
        dragTargetName = null;
        dragWasDown = true;
    }

    public static void pollDrag(Object screen, ink.xiuming.xtweak.gui.ICrossModList list, double mouseX,
            double mouseY, boolean leftDown)
    {
        if (list == null || isActiveFor(screen) == false)
        {
            return;
        }

        if (leftDown == false)
        {
            if (dragWasDown)
            {
                clearDrag();
                list.xtweak$refresh();
            }

            return;
        }

        if (dragSource == null)
        {
            
            if (list.xtweak$isLabelArea(mouseX, mouseY))
            {
                dragSource = list.xtweak$configAt(mouseY);
                dragSourceName = dragSource == null ? null : dragSource.getName();
                dragTargetName = null;
            }

            if (dragSource == null)
            {
                return;
            }
        }

        dragWasDown = true;
        IConfigBase target = list.xtweak$configAt(mouseY);

        if (target == null || target == dragSource || target.getName().equals(dragTargetName))
        {
            return;
        }

        dragTargetName = target.getName();
        move(pageOf(screen), dragSourceName, target.getName(), list.xtweak$configNames());
        list.xtweak$refresh();

        
        IConfigBase rebuilt = list.xtweak$configByName(dragSourceName);

        if (rebuilt != null)
        {
            dragSource = rebuilt;
        }
    }

    public static void clearDrag()
    {
        dragSource = null;
        dragSourceName = null;
        dragTargetName = null;
        dragWasDown = false;
    }

    
    public static boolean isDragSource(IConfigBase config)
    {
        return config != null && dragSourceName != null && dragSourceName.equals(config.getName());
    }

    public static boolean isDragging()
    {
        return dragSource != null;
    }

    public static IConfigBase dragSource()
    {
        return dragSource;
    }

    

    public record ContextEntry(String label, Runnable action)
    {
    }

    private static final List<ContextEntry> CONTEXT = new ArrayList<>();
    private static boolean contextOpen;
    private static int contextX;
    private static int contextY;
    private static int contextWidth = 128;
    private static int contextHeight = 34;

    public static void openContext(Screen screen, IConfigBase config, int x, int y)
    {
        CONTEXT.clear();

        if (config == null)
        {
            return;
        }

        boolean hidden = isHidden(pageOf(screen), config);
        CONTEXT.add(new ContextEntry(StringUtils.translate(hidden
                ? "xtweak.gui.context.show" : "xtweak.gui.context.hide"),
                () ->
                {
                    toggleHidden(pageOf(screen), config);
                    closeContext();

                    if (screen instanceof fi.dy.masa.malilib.gui.GuiConfigsBase gui)
                    {
                        gui.initGui();
                    }
                }));
        CONTEXT.add(new ContextEntry(StringUtils.translate("xtweak.gui.context.rename"),
                () ->
                {
                    closeContext();
                    Minecraft.getInstance().setScreen(new CrossModRenameScreen(screen, pageOf(screen), config));
                }));

        contextOpen = true;
        contextX = Math.max(4, Math.min(x, screen.width - 128 - 4));
        contextY = Math.max(4, Math.min(y, screen.height - 34 - 4));
    }

    
    public static void openEnterEditContext(Screen screen, int x, int y)
    {
        CONTEXT.clear();
        CONTEXT.add(new ContextEntry(StringUtils.translate("xtweak.gui.context.move"),
                () -> enterFromContext(screen)));
        contextOpen = true;
        contextX = Math.max(4, Math.min(x, screen.width - 128 - 4));
        contextY = Math.max(4, Math.min(y, screen.height - 34 - 4));
    }

    
    public static void openExitContext(Screen screen, int x, int y)
    {
        CONTEXT.clear();
        CONTEXT.add(new ContextEntry(StringUtils.translate("xtweak.gui.context.saveExit"), () ->
        {
            confirmSession();
            refreshCurrent(screen);
        }));
        CONTEXT.add(new ContextEntry(StringUtils.translate("xtweak.gui.context.cancelExit"), () ->
        {
            cancelSession();
            refreshCurrent(screen);
        }));
        contextOpen = true;
        contextX = Math.max(4, Math.min(x, screen.width - 128 - 4));
        contextY = Math.max(4, Math.min(y, screen.height - 34 - 4));
    }

    private static void refreshCurrent(Screen screen)
    {
        ink.xiuming.xtweak.gui.ICrossModList list = currentList(screen);

        if (list != null)
        {
            list.xtweak$refresh();
        }
        else if (screen instanceof fi.dy.masa.malilib.gui.GuiConfigsBase gui)
        {
            gui.initGui();
        }
    }

    private static void enterFromContext(Screen screen)
    {
        closeContext();
        ensureLoaded();
        String page = pageOf(screen);
        beginSession(page);
        active = true;
        activePage = page;
        ink.xiuming.xtweak.gui.ICrossModList list = currentList(screen);

        if (list != null)
        {
            list.xtweak$refresh();
        }
        else if (screen instanceof fi.dy.masa.malilib.gui.GuiConfigsBase gui)
        {
            gui.initGui();
        }
    }

    public static void closeContext()
    {
        contextOpen = false;
        CONTEXT.clear();
    }

    public static boolean isContextOpen()
    {
        return contextOpen;
    }

    public static List<ContextEntry> contextEntries()
    {
        return CONTEXT;
    }

    public static int contextX()
    {
        return contextX;
    }

    public static int contextY()
    {
        return contextY;
    }

    
    public static void setContextBounds(int x, int y, int width, int height)
    {
        contextX = x;
        contextY = y;
        contextWidth = width;
        contextHeight = height;
    }

    public static boolean isInsideContext(int mouseX, int mouseY)
    {
        return contextOpen && mouseX >= contextX && mouseX < contextX + contextWidth
                && mouseY >= contextY && mouseY < contextY + contextHeight;
    }

    public static boolean runContext(int mouseX, int mouseY)
    {
        if (contextOpen == false)
        {
            return false;
        }

        int index = (mouseY - contextY - 1) / 16;

        if (index < 0 || index >= CONTEXT.size())
        {
            return false;
        }

        ContextEntry entry = CONTEXT.get(index);
        closeContext();
        entry.action().run();
        return true;
    }

    private static void beginSession(String page)
    {
        editing = true;
        sessionPage = page;
        sessionOrder = new ArrayList<>(order(page));
        sessionNames = new LinkedHashMap<>(NAMES.getOrDefault(page, new LinkedHashMap<>()));
        sessionTips = new LinkedHashMap<>(TIPS.getOrDefault(page, new LinkedHashMap<>()));
        sessionHidden = new LinkedHashSet<>(HIDDEN.getOrDefault(page, new LinkedHashSet<>()));
    }

    
    public static void confirmSession()
    {
        if (editing == false)
        {
            return;
        }

        editing = false;
        sessionPage = "";
        active = false;
        activePage = "";
        closeContext();
        clearDrag();
        persist();
    }

    
    public static void cancelSession()
    {
        if (editing == false)
        {
            return;
        }

        String page = sessionPage;
        editing = false;
        sessionPage = "";
        active = false;
        activePage = "";
        closeContext();
        clearDrag();

        if (sessionOrder != null)
        {
            ORDER_BY_PAGE.put(page, new ArrayList<>(sessionOrder));
        }

        if (sessionNames != null)
        {
            NAMES.put(page, new LinkedHashMap<>(sessionNames));
        }

        if (sessionTips != null)
        {
            TIPS.put(page, new LinkedHashMap<>(sessionTips));
        }

        if (sessionHidden != null)
        {
            HIDDEN.put(page, new LinkedHashSet<>(sessionHidden));
        }

        sessionOrder = null;
        sessionNames = null;
        sessionTips = null;
        sessionHidden = null;
    }

    public static boolean isEditing()
    {
        return editing;
    }

    public static void cancel()
    {
        active = false;
        activePage = "";
    }

    public static List<String> order(String page)
    {
        ensureLoaded();
        return ORDER_BY_PAGE.computeIfAbsent(page, key -> new ArrayList<>());
    }

    public static String displayName(String page, IConfigBase config)
    {
        ensureLoaded();

        if (config == null)
        {
            return null;
        }

        Map<String, String> names = NAMES.get(page);
        return names == null ? null : names.get(config.getName());
    }

    public static String tooltip(String page, IConfigBase config)
    {
        ensureLoaded();

        if (config == null)
        {
            return null;
        }

        Map<String, String> tips = TIPS.get(page);
        return tips == null ? null : tips.get(config.getName());
    }

    public static boolean isHidden(String page, IConfigBase config)
    {
        ensureLoaded();

        if (config == null)
        {
            return false;
        }

        Set<String> hidden = HIDDEN.get(page);
        return hidden != null && hidden.contains(config.getName());
    }

    
    private static String commentOf(IConfigBase config)
    {
        if (config == null)
        {
            return null;
        }

        String own = config.getComment();

        if (own != null && own.isBlank() == false)
        {
            return own;
        }

        IConfigBase target = textTarget(config);
        return target == config ? own : target.getComment();
    }

    
    private static IConfigBase textTarget(IConfigBase config)
    {
        if (config instanceof fi.dy.masa.malilib.config.options.BooleanHotkeyGuiWrapper wrapper)
        {
            return (IConfigBase) wrapper.getBooleanConfig();
        }

        return config;
    }

    
    public static String displayText(String page, IConfigBase config)
    {
        if (config == null)
        {
            return "";
        }

        String name = displayName(page, config);
        String text = name != null && name.isBlank() == false ? name : config.getConfigGuiDisplayName();

        if (isHidden(page, config) && ConfigUiLayout.showHidden())
        {
            text = "§8" + text;
        }

        return text;
    }

    
    public static String tooltipText(String page, IConfigBase config)
    {
        String tip = tooltip(page, config);
        return tip == null ? null : tip.replace("\\n", "\n");
    }

    
    public static String translatedComment(IConfigBase config)
    {
        if (config == null)
        {
            return null;
        }

        String raw = commentOf(config);

        if (raw == null || raw.isBlank() || raw.indexOf('.') < 0 || raw.indexOf(' ') >= 0)
        {
            return null;
        }

        try
        {
            String translated = fi.dy.masa.malilib.util.StringUtils.translate(raw);

            if (translated != null && translated.equals(raw) == false && translated.isBlank() == false)
            {
                return translated;
            }
        }
        catch (Throwable ignored)
        {
        }

        return null;
    }

    public static String rawComment(IConfigBase config)
    {
        return config == null ? null : commentOf(config);
    }

    
    public static String originalName(IConfigBase config)
    {
        return config == null ? "" : config.getConfigGuiDisplayName();
    }

    
    public static String originalTooltip(IConfigBase config)
    {
        String translated = translatedComment(config);

        if (translated != null)
        {
            return translated;
        }

        String raw = commentOf(config);
        return raw != null && raw.isBlank() == false
                ? raw : ink.xiuming.xtweak.requirements.FeatureRequirements.originalHoverInfo(config);
    }

    
    public static void resetText(String page, IConfigBase config)
    {
        if (config == null)
        {
            return;
        }

        ensureLoaded();
        NAMES.computeIfAbsent(page, key -> new LinkedHashMap<>()).remove(config.getName());
        TIPS.computeIfAbsent(page, key -> new LinkedHashMap<>()).remove(config.getName());
        save();
    }


    public static void setText(String page, IConfigBase config, String name, String tip)
    {
        if (config == null)
        {
            return;
        }

        ensureLoaded();

        if (name == null || name.isBlank())
        {
            NAMES.computeIfAbsent(page, key -> new LinkedHashMap<>()).remove(config.getName());
        }
        else
        {
            NAMES.computeIfAbsent(page, key -> new LinkedHashMap<>()).put(config.getName(), name);
        }

        if (tip == null || tip.isBlank())
        {
            TIPS.computeIfAbsent(page, key -> new LinkedHashMap<>()).remove(config.getName());
        }
        else
        {
            TIPS.computeIfAbsent(page, key -> new LinkedHashMap<>()).put(config.getName(), tip.replace("\n", "\\n"));
        }

        save();
    }

    public static void toggleHidden(String page, IConfigBase config)
    {
        if (config == null)
        {
            return;
        }

        ensureLoaded();

        Set<String> hidden = HIDDEN.computeIfAbsent(page, key -> new LinkedHashSet<>());

        if (hidden.remove(config.getName()) == false)
        {
            hidden.add(config.getName());
        }

        save();
    }

    
    public static void move(String page, String source, String target, List<String> current)
    {
        if (source == null || target == null || source.equals(target))
        {
            return;
        }

        ensureLoaded();

        List<String> order = ORDER_BY_PAGE.computeIfAbsent(page, key -> new ArrayList<>());

        if (order.isEmpty() && current != null)
        {
            order.addAll(current);
        }

        int from = order.indexOf(source);
        int to = order.indexOf(target);

        if (from < 0 && to < 0)
        {
            return;
        }

        order.remove(source);
        int targetAfter = order.indexOf(target);

        if (targetAfter < 0)
        {
            order.add(source);
        }
        else
        {
            
            
            int insert = targetAfter + (from < to && from >= 0 ? 1 : 0);
            order.add(Math.max(0, Math.min(insert, order.size())), source);
        }

        save();
    }

    public static void resetPage(String page)
    {
        ensureLoaded();
        ORDER_BY_PAGE.remove(page);
        NAMES.remove(page);
        TIPS.remove(page);
        HIDDEN.remove(page);
        save();
    }

    private static void ensureLoaded()
    {
        if (loaded)
        {
            return;
        }

        loaded = true;

        for (String entry : PersonalConfig.UiLayout.CROSS_MOD_LAYOUT.getStrings())
        {
            parse(entry);
        }
    }

    private static void parse(String entry)
    {
        if (entry == null)
        {
            return;
        }

        String[] parts = entry.split(String.valueOf(SEP), 4);

        if (parts.length < 3)
        {
            return;
        }

        String page = parts[0];
        String kind = parts[1];
        String name = parts[2];

        switch (kind)
        {
            case ORDER ->
            {
                ORDER_BY_PAGE.computeIfAbsent(page, key -> new ArrayList<>()).add(name);
            }
            case NAME ->
            {
                if (parts.length >= 4)
                {
                    NAMES.computeIfAbsent(page, key -> new LinkedHashMap<>()).put(name, parts[3]);
                }
            }
            case TIP ->
            {
                if (parts.length >= 4)
                {
                    TIPS.computeIfAbsent(page, key -> new LinkedHashMap<>()).put(name, parts[3]);
                }
            }
            case HIDE ->
            {
                HIDDEN.computeIfAbsent(page, key -> new LinkedHashSet<>()).add(name);
            }
            default ->
            {
            }
        }
    }

    private static void save()
    {
        if (editing)
        {
            return;
        }

        persist();
    }

    private static void persist()
    {
        List<String> encoded = new ArrayList<>();

        for (Map.Entry<String, List<String>> e : ORDER_BY_PAGE.entrySet())
        {
            for (String name : e.getValue())
            {
                encoded.add(e.getKey() + SEP + ORDER + SEP + name);
            }
        }

        for (Map.Entry<String, Map<String, String>> e : NAMES.entrySet())
        {
            for (Map.Entry<String, String> n : e.getValue().entrySet())
            {
                encoded.add(e.getKey() + SEP + NAME + SEP + n.getKey() + SEP + n.getValue());
            }
        }

        for (Map.Entry<String, Map<String, String>> e : TIPS.entrySet())
        {
            for (Map.Entry<String, String> t : e.getValue().entrySet())
            {
                encoded.add(e.getKey() + SEP + TIP + SEP + t.getKey() + SEP + t.getValue());
            }
        }

        for (Map.Entry<String, Set<String>> e : HIDDEN.entrySet())
        {
            for (String name : e.getValue())
            {
                encoded.add(e.getKey() + SEP + HIDE + SEP + name);
            }
        }

        PersonalConfig.UiLayout.CROSS_MOD_LAYOUT.setStrings(encoded);
        PersonalConfig.UiLayout.CROSS_MOD_LAYOUT.setModified();
        XTweakConfigHandler.saveNow();
    }
}
