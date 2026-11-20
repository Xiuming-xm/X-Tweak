package ink.xiuming.xtweak.gui.list;

import java.util.List;

import ink.xiuming.xtweak.util.Texts;

public final class ListTexts
{
    public static final String EXPAND = "xtweak.gui.button.expand";
    public static final String COLLAPSE = "xtweak.gui.button.collapse";

    public static final String SEARCH = "xtweak.gui.list.search";
    public static final String SEARCH_HINT = "xtweak.gui.list.searchHint";
    public static final String ADD = "xtweak.gui.list.add";
    public static final String CLEAR = "xtweak.gui.list.clear";
    public static final String MOVE_UP = "xtweak.gui.list.moveUp";
    public static final String MOVE_DOWN = "xtweak.gui.list.moveDown";
    public static final String REMOVE = "xtweak.gui.list.remove";
    public static final String ADD_HINT = "xtweak.gui.list.addHint";
    public static final String CLEAR_HINT = "xtweak.gui.list.clearHint";
    public static final String FILTER_MODE_TOGGLE = "xtweak.gui.list.filterModeToggle";

    public static final String EMPTY = "xtweak.gui.list.empty";
    public static final String TOTAL = "xtweak.gui.list.total";
    public static final String FILTERED = "xtweak.gui.list.filtered";
    public static final String CANDIDATES = "xtweak.gui.list.candidates";
    public static final String NO_MATCH = "xtweak.gui.list.noMatch";

    public static final String ADDED = "xtweak.gui.list.added";
    public static final String REMOVED = "xtweak.gui.list.removed";
    public static final String DUPLICATE = "xtweak.gui.list.duplicate";
    public static final String INVALID = "xtweak.gui.list.invalid";
    public static final String EMPTY_INPUT = "xtweak.gui.list.emptyInput";

    public static final String PICKER_TITLE_BLOCK = "xtweak.gui.list.picker.titleBlock";
    public static final String PICKER_TITLE_ITEM = "xtweak.gui.list.picker.titleItem";
    public static final String PICKER_TITLE_BIOME = "xtweak.gui.list.picker.titleBiome";
    public static final String PICKER_TITLE_STRUCTURE = "xtweak.gui.list.picker.titleStructure";
    public static final String PICKER_SEARCH_HINT = "xtweak.gui.list.picker.searchHint";
    public static final String PICKER_NO_MATCH = "xtweak.gui.list.picker.noMatch";
    public static final String PICKER_TAG_HINT = "xtweak.gui.list.picker.tagHint";
    public static final String PICKER_HINT = "xtweak.gui.list.picker.hint";
    public static final String PICKER_ALREADY = "xtweak.gui.list.picker.already";

    private ListTexts()
    {
    }

    public static String tr(String key, String fallback, Object... args)
    {
        return Texts.tr(key, fallback, args);
    }

    public static String searchHint()
    {
        return tr(SEARCH_HINT, "搜索 / 输入 id 后回车添加");
    }

    public static String emptyList()
    {
        return tr(EMPTY, "（空列表）在标题栏输入 id，再点 + 添加");
    }

    public static String total(int total)
    {
        return tr(TOTAL, "共 %d 项", total);
    }

    public static String filtered(int shown, int total)
    {
        return tr(FILTERED, "筛选 %d / %d 项", shown, total);
    }

    public static String candidates(List<String> ids)
    {
        return tr(CANDIDATES, "候选: %s", String.join(", ", ids));
    }

    public static String noMatch()
    {
        return tr(NO_MATCH, "没有匹配的 id");
    }

    public static String added(String displayName)
    {
        return tr(ADDED, "已添加: %s", displayName);
    }

    public static String removed(String displayName)
    {
        return tr(REMOVED, "已移除: %s", displayName);
    }

    public static String duplicate(String displayName)
    {
        return tr(DUPLICATE, "列表里已经有: %s", displayName);
    }

    public static String invalid(String raw)
    {
        return tr(INVALID, "无效的 id: %s", raw);
    }

    public static String emptyInput()
    {
        return tr(EMPTY_INPUT, "先输入一个 id");
    }

    public static String filterModeToggle(String current, String next)
    {
        return tr(FILTER_MODE_TOGGLE, "当前：%s，点击切换为「%s」", current, next);
    }


    public static String pickerTitle(ListEntryKind kind)
    {
        return switch (kind)
        {
            case ITEM -> tr(PICKER_TITLE_ITEM, "选择物品");
            case BIOME -> tr(PICKER_TITLE_BIOME, "选择群系");
            case STRUCTURE -> tr(PICKER_TITLE_STRUCTURE, "选择结构");
            default -> tr(PICKER_TITLE_BLOCK, "选择方块");
        };
    }

    public static String pickerSearchHint()
    {
        return tr(PICKER_SEARCH_HINT, "搜索：中文名 / 注册名");
    }

    public static String pickerNoMatch()
    {
        return tr(PICKER_NO_MATCH, "没有匹配的条目");
    }

    public static String pickerTagHint()
    {
        return tr(PICKER_TAG_HINT, "标签条目（# 开头）请在列表输入框里输入");
    }

    public static String pickerHint()
    {
        return tr(PICKER_HINT, "点击条目加入列表并返回；滚轮翻页；Esc 取消");
    }

    public static String pickerAlready()
    {
        return tr(PICKER_ALREADY, "已有");
    }
}
