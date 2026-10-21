package ink.xiuming.xtweak.gui.list;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigStringList;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import ink.xiuming.xtweak.options.ConfigVisibility;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 列表配置：一个「可增删的字符串列表」配置项，展开后在配置界面里<b>行内</b>显示成
 * 一列条目（每行图标 + 名字 + 上移/下移/移除），并可搜索、按 id 添加。
 *
 * <h2>数据模型</h2>
 * <p>条目就是注册名字符串（见 {@link ListEntryKind}）。落盘格式有两种，靠
 * {@link ValueFormat} 选择：</p>
 * <ul>
 *   <li>{@link ValueFormat#JSON_ARRAY}：{@code ["minecraft:stone", ...]}。
 *       与原有的「字符串列表」配置写出的格式一致，旧配置文件可直接读；</li>
 *   <li>{@link ValueFormat#COMMA_STRING}：{@code "a,b,c"} 单个字符串。
 *       原有的「逗号分隔字符串」配置用的是这种格式，选它就能保持双向兼容。</li>
 * </ul>
 * <p>读取时两种格式都接受（数组 + 逗号/换行分隔的字符串），所以升级 / 回退都不会丢数据。</p>
 *
 * <h2>为什么实现 {@code IConfigStringList}</h2>
 * <p>读取列表的现有代码（功能侧、配置迁移、结构指纹）都通过
 * {@code IConfigStringList#getStrings()} 拿 {@code List<String>}。实现这个接口后，
 * 把某个原有的列表配置换成 {@link ListConfigBase} 时，<b>读取方一行都不用改</b>；
 * 另外 {@code getStringValue()} 返回逗号拼接串，原来读单个字符串的地方也不用改。</p>
 *
 * <h2>行内展开怎么实现</h2>
 * <p>实现 {@link IConfigWithSettings}：展开时 {@link #getSubSettings()} 返回
 * 「搜索行 + 每条目一行 + 添加行」，收起时返回空。现有配置界面（{@code XTweakConfigGui}）
 * 本来就是按这个接口递归展开分组的，所以列表控件不需要新开界面，也不用改界面结构代码。
 * 行的内容（图标、按钮、输入框）由 {@code gui.XTweakListWidgetConfigOption} 绘制。</p>
 *
 * <h2>为什么把输入框存在配置对象上</h2>
 * <p>列表标题行上的输入框既是搜索词也是「待添加的 id」：搜索是边输入边过滤的，每敲一个字
 * 都要重建行列表，行控件会被销毁重建。如果输入框跟着行控件走，重建一次就丢焦点、光标、
 * 输入法状态，表现为「只能输入一个字」。所以输入框对象挂在配置对象上（跨行控件重建复用），
 * 行控件每次只把它摆到自己的坐标上。</p>
 *
 * <h2>界面形态（与目标样式对齐）</h2>
 * <p>列表只有两种行：<b>标题行</b>（标签 + 折叠箭头 + 搜索/添加输入框 + 添加按钮 + 重置按钮）
 * 和<b>条目行</b>（图标 + 名字 + 上移/下移/移除）。不再额外面板式的「搜索行 / 添加行」，
 * 避免出现与普通配置行缩进不一致的标签。</p>
 */
public class ListConfigBase extends ConfigBase<ListConfigBase> implements IConfigStringList, IConfigWithSettings
{
    /** 落盘格式。 */
    public enum ValueFormat
    {
        /** 字符串数组（与原有字符串列表配置一致）。 */
        JSON_ARRAY,
        /** 单个逗号分隔字符串（与原有的逗号分隔配置一致）。 */
        COMMA_STRING
    }

    /**
     * 标题行输入框的宽度（像素）—— 由行控件按「控件区剩余宽度」算好传进来；
     * 高度固定 = 行控件高 20 - 3 = 17（malilib 的文本框惯例）。
     */
    public static final int SEARCH_FIELD_HEIGHT = 17;

    /** 标题行反馈（已添加 / 无效 id …）的显示时长（毫秒）。 */
    private static final long FEEDBACK_MILLIS = 2600L;

    private final ListEntryKind kind;
    private final ValueFormat format;
    private final ImmutableList<String> defaults;

    private final List<String> entries = new ArrayList<>();

    /** id → 显示名缓存（注册表名查询不便宜，界面每帧都要画）。 */
    private final Map<String, String> displayNameCache = new HashMap<>();

    private boolean expanded;

    private String searchText = "";
    private String feedback = "";
    private boolean feedbackError;
    /** 反馈文字的显示截止时刻（毫秒）；到点自动消失，避免占据标题行。 */
    private long feedbackUntil;

    private GuiTextFieldGeneric searchField;

    /** 展开时的子行缓存：行对象按身份参与界面深度表，所以同一次界面构建内必须稳定。 */
    private List<IConfigBase> rows = List.of();
    private boolean rowsDirty = true;

    /** 过滤结果缓存。 */
    private List<String> filtered = List.of();
    private boolean filterDirty = true;

    public ListConfigBase(String name, String comment, ListEntryKind kind, ValueFormat format,
            List<String> defaultEntries)
    {
        super(ConfigType.STRING_LIST, name, comment);

        this.kind = kind;
        this.format = format;
        // 默认值也去重：默认列表里可能本来就带重复 id（例如铁链既被某类方块扫到、
        // 又在末尾手补了一次）。不去重的话 entries 与 defaults 永远不相等，
        // isModified() 会一直为真。这里只做 trim/去空/去重，不查注册表 ——
        // 默认值都是代码里写好的完整 id，没必要在静态初始化阶段碰注册表。
        this.defaults = ImmutableList.copyOf(dedupe(defaultEntries));
        this.entries.addAll(this.defaults);
    }

    public ListConfigBase(String name, String comment, ListEntryKind kind, List<String> defaultEntries)
    {
        this(name, comment, kind, ValueFormat.JSON_ARRAY, defaultEntries);
    }

    /**
     * 登记「整行隐藏」条件：条件为 true 时，这一行（以及它展开出来的子行）
     * 会从配置列表里<b>整行消失</b>，而不只是把控件置灰。
     *
     * <p>这是本工程已有的条件可见性机制（{@code ConfigVisibility}）：界面组装列表时
     * 对每一项问一次「现在可见吗」，不可见就<b>不放进</b>配置行列表——所以行本身
     * 不存在，既不会占位也不会被误点。它和「条件可用性」（整行变灰、控件禁用）是
     * 两套语义，按需求二选一。</p>
     *
     * @param hidden 返回 true 时隐藏该行
     * @return 自身，便于配置定义处链式书写
     */
    public ListConfigBase hideWhen(BooleanSupplier hidden)
    {
        if (hidden != null)
        {
            ConfigVisibility.register(this, () -> hidden.getAsBoolean() == false);
        }

        return this;
    }

    // ==================================================================
    // 值（IConfigStringList / 落盘）
    // ==================================================================

    @Override
    public List<String> getStrings()
    {
        return Collections.unmodifiableList(this.entries);
    }

    @Override
    public ImmutableList<String> getDefaultStrings()
    {
        return this.defaults;
    }

    @Override
    public void setStrings(List<String> strings)
    {
        List<String> sanitized = sanitize(strings);

        if (this.entries.equals(sanitized) == false)
        {
            this.entries.clear();
            this.entries.addAll(sanitized);
            this.onValueChanged();
        }
    }

    @Override
    public void setModified()
    {
        this.onValueChanged();
    }

    /** 逗号拼接形式：给仍然按「单个字符串」读列表的旧代码用。 */
    public String getStringValue()
    {
        return String.join(",", this.entries);
    }

    @Override
    public boolean isModified()
    {
        return this.entries.equals(this.defaults) == false;
    }

    @Override
    public void resetToDefault()
    {
        this.setStrings(this.defaults);
    }

    @Override
    public JsonElement getAsJsonElement()
    {
        if (this.format == ValueFormat.COMMA_STRING)
        {
            return new JsonPrimitive(this.getStringValue());
        }

        JsonArray array = new JsonArray();

        for (String id : this.entries)
        {
            array.add(new JsonPrimitive(id));
        }

        return array;
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        if (element == null || element.isJsonNull())
        {
            return;
        }

        List<String> parsed = new ArrayList<>();

        try
        {
            if (element.isJsonArray())
            {
                for (JsonElement item : element.getAsJsonArray())
                {
                    if (item != null && item.isJsonPrimitive())
                    {
                        parsed.add(item.getAsString());
                    }
                }
            }
            else if (element.isJsonPrimitive())
            {
                // 旧文件里可能是逗号 / 分号 / 空白 / 换行分隔的单个字符串：
                // 旧解析代码这几种都接受过，这里一并接受，避免升级后列表被读成一条。
                for (String part : element.getAsString().split("[,;\\s]+"))
                {
                    parsed.add(part);
                }
            }
        }
        catch (Exception ignored)
        {
            // 脏数据：保留现有列表，不让整份配置读取失败
            return;
        }

        this.setStrings(parsed);
    }

    /**
     * 清洗列表：去空白、丢弃空项、去重（保序）。
     *
     * <p>加载时还会顺便把能识别的简写补成完整 id（{@code stone} → {@code minecraft:stone}）；
     * 识别不了的<b>原样保留</b>，这样旧配置里的未知 id 不会在保存时凭空消失。</p>
     */
    private List<String> sanitize(List<String> values)
    {
        List<String> result = new ArrayList<>();

        if (values == null)
        {
            return result;
        }

        for (String raw : values)
        {
            if (raw == null)
            {
                continue;
            }

            String text = raw.trim();

            if (text.isEmpty() || result.contains(text))
            {
                continue;
            }

            String normalized = this.kind.normalize(text);
            String stored = normalized != null ? normalized : text;

            if (result.contains(stored) == false)
            {
                result.add(stored);
            }
        }

        return result;
    }

    /** 只做 trim / 去空 / 去重（不查注册表）；给「默认值」用，避免静态初始化阶段碰注册表。 */
    private static List<String> dedupe(List<String> values)
    {
        List<String> result = new ArrayList<>();

        if (values == null)
        {
            return result;
        }

        for (String raw : values)
        {
            if (raw == null)
            {
                continue;
            }

            String text = raw.trim();

            if (text.isEmpty() == false && result.contains(text) == false)
            {
                result.add(text);
            }
        }

        return result;
    }

    @Override
    public void onValueChanged()
    {
        this.rowsDirty = true;
        this.filterDirty = true;

        super.onValueChanged();
    }

    // ==================================================================
    // 展开 / 子行
    // ==================================================================

    @Override
    public List<IConfigBase> getSubSettings()
    {
        if (this.expanded == false)
        {
            // 收起时返回空：配置读取 / 保存会递归这个接口，
            // 收起状态不该为了「可能要显示」去构造一堆行对象。
            return List.of();
        }

        if (this.rowsDirty)
        {
            this.rebuildRows();
        }

        return this.rows;
    }

    @Override
    public boolean isExpanded()
    {
        return this.expanded;
    }

    @Override
    public void setExpanded(boolean expanded)
    {
        if (this.expanded != expanded)
        {
            this.expanded = expanded;
            this.rowsDirty = true;
        }
    }

    /**
     * 重建展开后的子行：只有条目行。
     *
     * <p>搜索 / 添加不再各占一行（那会多出两行标签缩进与普通配置行不一致的行）；
     * 搜索框与添加按钮都放在标题行里。列表为空或过滤后为空时就是「没有子行」，
     * 标题行的输入框提示会告诉用户怎么添加。</p>
     */
    private void rebuildRows()
    {
        List<IConfigBase> result = new ArrayList<>();

        for (String id : this.getFilteredEntries())
        {
            result.add(new ListRowConfig.Entry(this, id));
        }

        this.rows = result;
        this.rowsDirty = false;
    }

    // ==================================================================
    // 搜索
    // ==================================================================

    public String getSearchText()
    {
        return this.searchText;
    }

    public void setSearchText(String text)
    {
        String value = text == null ? "" : text;

        if (value.equals(this.searchText) == false)
        {
            this.searchText = value;
            this.filterDirty = true;
            this.rowsDirty = true;
            // 用户重新输入就说明在看结果了，把上一次的反馈提示收掉
            this.clearFeedback();
        }
    }

    /** 当前搜索词过滤后的条目（未过滤时与 {@link #getStrings()} 同序）。 */
    public List<String> getFilteredEntries()
    {
        if (this.filterDirty)
        {
            List<String> result = new ArrayList<>();
            String needle = this.searchText.trim().toLowerCase(Locale.ROOT);

            for (String id : this.entries)
            {
                if (needle.isEmpty() || this.matches(id, needle))
                {
                    result.add(id);
                }
            }

            this.filtered = result;
            this.filterDirty = false;
        }

        return this.filtered;
    }

    /** 匹配 id 或显示名（都按子串、不区分大小写；够用且不需要拼音）。 */
    private boolean matches(String id, String needle)
    {
        if (id.toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        String name = this.displayNameOf(id);

        return name.equals(id) == false && name.toLowerCase(Locale.ROOT).contains(needle);
    }

    // ==================================================================
    // 输入框里的「待添加 id」→ 加入列表
    // ==================================================================

    /** 标题行显示的瞬时反馈（成功/失败）；到期自动消失，避免常驻文字占位。 */
    public void showFeedback(String text, boolean error)
    {
        this.feedback = text == null ? "" : text;
        this.feedbackError = error;
        this.feedbackUntil = System.currentTimeMillis() + FEEDBACK_MILLIS;
    }

    public String getFeedback()
    {
        return this.feedback;
    }

    public boolean isFeedbackError()
    {
        return this.feedbackError;
    }

    /** 反馈是否还在显示期。 */
    public boolean isFeedbackVisible()
    {
        return this.feedback.isEmpty() == false && System.currentTimeMillis() < this.feedbackUntil;
    }

    public void clearFeedback()
    {
        this.feedback = "";
        this.feedbackError = false;
        this.feedbackUntil = 0L;
    }

    /**
     * 把标题行输入框里的内容当成「要添加的 id」提交。
     *
     * <p>接受完整 id、省略命名空间的简写、以及候选里<b>唯一匹配</b>的一段子串；
     * 多个候选时不猜，直接把候选列出来；成功后清空输入框与过滤词，让列表回到完整视图。</p>
     *
     * @return 是否真的添加了一条
     */
    public boolean commitSearchFieldAsAdd()
    {
        String raw = (this.searchField == null ? "" : this.searchField.getValue()).trim();

        if (raw.isEmpty())
        {
            this.showFeedback(ListTexts.emptyInput(), true);

            return false;
        }

        String id = this.kind.normalize(raw);
        List<String> suggestions = null;

        if (id == null)
        {
            suggestions = this.kind.suggest(raw, 6);

            if (suggestions.size() == 1)
            {
                id = suggestions.get(0);
            }
        }

        if (id == null)
        {
            if (suggestions != null && suggestions.isEmpty() == false)
            {
                this.showFeedback(ListTexts.candidates(suggestions), false);
            }
            else
            {
                this.showFeedback(ListTexts.invalid(raw), true);
            }

            return false;
        }

        if (this.entries.contains(id))
        {
            this.showFeedback(ListTexts.duplicate(this.displayNameOf(id)), true);

            return false;
        }

        this.entries.add(id);
        this.showFeedback(ListTexts.added(this.displayNameOf(id)), false);
        this.clearSearch();
        this.onValueChanged();

        return true;
    }

    /** 清空搜索词与输入框（添加成功后回到完整列表）。 */
    public void clearSearch()
    {
        this.searchText = "";
        this.filterDirty = true;
        this.rowsDirty = true;

        if (this.searchField != null)
        {
            this.searchField.setValue("");
        }
    }

    /**
     * 从「物品表选择器」里点选一个条目后加入列表。
     *
     * <p>与输入框路径的区别：这里不做「部分 id 唯一匹配」的猜测——选择器给的就是
     * 完整注册名，只做规范化、去重、加入三步；重复时把原因写进反馈并返回 false，
     * 让选择器决定是否留在原地。</p>
     *
     * @return 是否真的添加了一条
     */
    public boolean addFromPicker(String rawId)
    {
        String id = this.kind.normalize(rawId);

        if (id == null)
        {
            this.showFeedback(ListTexts.invalid(rawId), true);

            return false;
        }

        if (this.entries.contains(id))
        {
            this.showFeedback(ListTexts.duplicate(this.displayNameOf(id)), true);

            return false;
        }

        this.entries.add(id);
        this.showFeedback(ListTexts.added(this.displayNameOf(id)), false);
        // 选择器可能是在标题行有搜索词时打开的；加入后清掉过滤词，保证新条目可见
        this.clearSearch();
        this.onValueChanged();

        return true;
    }

    public void removeEntry(String id)
    {
        int index = this.entries.indexOf(id);

        if (index < 0)
        {
            return;
        }

        this.entries.remove(index);
        this.showFeedback(ListTexts.removed(this.displayNameOf(id)), false);
        this.onValueChanged();
    }

    /** 在完整列表里上/下移一格（{-1, +1}）。搜索过滤时按完整列表移动，避免“看不见的邻居”。 */
    public void moveEntry(String id, int delta)
    {
        int index = this.entries.indexOf(id);

        if (index < 0)
        {
            return;
        }

        int target = index + delta;

        if (target < 0 || target >= this.entries.size())
        {
            return;
        }

        Collections.swap(this.entries, index, target);
        this.clearFeedback();
        this.onValueChanged();
    }

    public void clearEntries()
    {
        if (this.entries.isEmpty() == false)
        {
            this.entries.clear();
            this.clearFeedback();
            this.onValueChanged();
        }
    }

    // ==================================================================
    // 展示辅助
    // ==================================================================

    public int indexOf(String id)
    {
        return this.entries.indexOf(id);
    }

    public String displayNameOf(String id)
    {
        return this.displayNameCache.computeIfAbsent(id, this.kind::displayName);
    }

    public boolean isKnown(String id)
    {
        return this.kind.isKnown(id);
    }

    public ItemStack iconOf(String id)
    {
        return this.kind.icon(id);
    }

    public ListEntryKind getKind()
    {
        return this.kind;
    }

    // ==================================================================
    // 输入框（跨行控件重建复用，见类注释）
    // ==================================================================

    /**
     * 标题行输入框（跨行控件重建复用）。宽度只在这里创建时定一次：
     * 行控件按「控件区宽度 - 箭头 - 添加按钮」算好传进来。
     */
    public GuiTextFieldGeneric searchField(int width)
    {
        int fieldWidth = Math.max(40, width);

        if (this.searchField == null)
        {
            this.searchField = new GuiTextFieldGeneric(0, 0, fieldWidth, SEARCH_FIELD_HEIGHT,
                    Minecraft.getInstance().font);
            this.searchField.setMaxLength(128);
            this.searchField.setValue(this.searchText);
            // 空输入框显示灰色提示：这里既是搜索词，也是待添加的 id
            this.searchField.setHint(Component.literal(ListTexts.searchHint()));
        }

        return this.searchField;
    }
}
