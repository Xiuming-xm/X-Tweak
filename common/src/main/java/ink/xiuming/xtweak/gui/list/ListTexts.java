package ink.xiuming.xtweak.gui.list;

import java.util.List;

import fi.dy.masa.malilib.util.StringUtils;

/**
 * 列表控件的界面文案（语言键 + 中文兜底）。
 *
 * <p>语言键集中在这里的原因：界面文案散落在控件代码里最容易漏翻（中文写死在代码里、
 * 英文语言文件里没有对应键）。统一走 {@link #tr(String, String)}：语言文件里有翻译就用翻译，
 * 没有就用中文兜底——这样即使语言文件暂时没补，界面也不会显示一串键名。</p>
 *
 * <p>带 {@code %s} / {@code %d} 的键，翻译时请保留占位符，这里统一用
 * {@link String#format(String, Object...)} 拼装。</p>
 */
public final class ListTexts
{
    /** 展开 / 收起复用已有的按钮文案键（本模组的其它折叠行也用这两个键）。 */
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

    /** 「物品表选择器」界面文案。 */
    public static final String PICKER_TITLE_BLOCK = "xtweak.gui.list.picker.titleBlock";
    public static final String PICKER_TITLE_ITEM = "xtweak.gui.list.picker.titleItem";
    public static final String PICKER_SEARCH_HINT = "xtweak.gui.list.picker.searchHint";
    public static final String PICKER_NO_MATCH = "xtweak.gui.list.picker.noMatch";
    public static final String PICKER_TAG_HINT = "xtweak.gui.list.picker.tagHint";
    public static final String PICKER_HINT = "xtweak.gui.list.picker.hint";
    public static final String PICKER_ALREADY = "xtweak.gui.list.picker.already";

    private ListTexts()
    {
    }

    /** 取翻译，没有翻译就用中文兜底。 */
    public static String tr(String key, String fallback)
    {
        return StringUtils.getTranslatedOrFallback(key, fallback);
    }

    /** 标题行输入框为空时的灰色提示。 */
    public static String searchHint()
    {
        return tr(SEARCH_HINT, "搜索 / 输入 id 后回车添加");
    }

    public static String emptyList()
    {
        return tr(EMPTY, "（空列表）在下方输入方块 id，再点 + 添加");
    }

    public static String total(int total)
    {
        return String.format(tr(TOTAL, "共 %d 项"), total);
    }

    public static String filtered(int shown, int total)
    {
        return String.format(tr(FILTERED, "筛选 %d / %d 项"), shown, total);
    }

    public static String candidates(List<String> ids)
    {
        return String.format(tr(CANDIDATES, "候选: %s"), String.join(", ", ids));
    }

    public static String noMatch()
    {
        return tr(NO_MATCH, "没有匹配的 id");
    }

    public static String added(String displayName)
    {
        return String.format(tr(ADDED, "已添加: %s"), displayName);
    }

    public static String removed(String displayName)
    {
        return String.format(tr(REMOVED, "已移除: %s"), displayName);
    }

    public static String duplicate(String displayName)
    {
        return String.format(tr(DUPLICATE, "列表里已经有: %s"), displayName);
    }

    public static String invalid(String raw)
    {
        return String.format(tr(INVALID, "无效的 id: %s"), raw);
    }

    public static String emptyInput()
    {
        return tr(EMPTY_INPUT, "先输入一个 id");
    }

    // ==================================================================
    // 物品表选择器
    // ==================================================================

    /** 选择器标题：方块列表 / 物品列表。 */
    public static String pickerTitle(ListEntryKind kind)
    {
        return kind == ListEntryKind.ITEM
                ? tr(PICKER_TITLE_ITEM, "选择物品")
                : tr(PICKER_TITLE_BLOCK, "选择方块");
    }

    /** 选择器搜索框为空时的提示。 */
    public static String pickerSearchHint()
    {
        return tr(PICKER_SEARCH_HINT, "搜索：中文名 / 注册名");
    }

    public static String pickerNoMatch()
    {
        return tr(PICKER_NO_MATCH, "没有匹配的条目");
    }

    /** 标签条目（'#' 开头）不能从方块表里点选，提示去列表输入框写。 */
    public static String pickerTagHint()
    {
        return tr(PICKER_TAG_HINT, "标签条目（# 开头）请在列表输入框里输入");
    }

    /** 选择器底部操作提示。 */
    public static String pickerHint()
    {
        return tr(PICKER_HINT, "点击条目加入列表并返回；滚轮翻页；Esc 取消");
    }

    /** 已在列表里的条目标记。 */
    public static String pickerAlready()
    {
        return tr(PICKER_ALREADY, "已有");
    }
}
