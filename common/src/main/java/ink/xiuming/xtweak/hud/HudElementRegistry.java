package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HudElementRegistry
{
    private static final Map<String, HudElement> ELEMENTS = new LinkedHashMap<>();

    private HudElementRegistry()
    {
    }

    public static void register(HudElement element)
    {
        if (element == null || element.getId() == null || element.getId().isEmpty())
        {
            return;
        }

        ELEMENTS.put(element.getId(), element);
    }

    




    public static void unregister(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        ELEMENTS.remove(id);
    }

    
    public static void unregister(HudElement element)
    {
        if (element != null)
        {
            unregister(element.getId());
        }
    }

    public static HudElement get(String id)
    {
        return id != null ? ELEMENTS.get(id) : null;
    }

    public static List<HudElement> all()
    {
        return Collections.unmodifiableList(new ArrayList<>(ELEMENTS.values()));
    }

    public static List<HudElement> editable()
    {
        List<HudElement> list = new ArrayList<>();

        for (HudElement element : ELEMENTS.values())
        {
            if (element.isEditable())
            {
                list.add(element);
            }
        }

        return list;
    }
}
