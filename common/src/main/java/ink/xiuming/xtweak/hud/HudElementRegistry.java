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

    /**
     * 注销一个 HUD 元素（插件卸载 / 热重载时用）。
     *
     * <p>按 id 移除；重复注销、id 不存在都不会报错，兼容"多次注册同一 id"（register 会用后者覆盖前者）。</p>
     */
    public static void unregister(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        ELEMENTS.remove(id);
    }

    /** 注销指定元素；等价于 {@link #unregister(String)} 传它的 id。 */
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
