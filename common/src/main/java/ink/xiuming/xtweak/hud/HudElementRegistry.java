package ink.xiuming.xtweak.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HUD 元素注册表。
 *
 * <p>编辑界面不直接认识「要塞定位」这个类，只按 id 从注册表取元素 ——
 * 以后把骑乘血条、精准血量等接进来，只需要在初始化时各注册一行，
 * 编辑界面的拖动 / 吸附 / 对齐目标会自动把它们算进去。</p>
 */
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

    public static HudElement get(String id)
    {
        return id != null ? ELEMENTS.get(id) : null;
    }

    /** 注册顺序返回（编辑界面里先注册的排在下面 / 先被点中）。 */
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
