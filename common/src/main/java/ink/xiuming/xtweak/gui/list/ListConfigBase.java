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
import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.config.IConfigStringList;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import ink.xiuming.xtweak.options.ConfigVisibility;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class ListConfigBase extends ConfigBase<ListConfigBase> implements IConfigStringList, IConfigWithSettings
{
    public enum ValueFormat
    {
        JSON_ARRAY,
        COMMA_STRING
    }

    public static final int SEARCH_FIELD_HEIGHT = 17;

    private static final long FEEDBACK_MILLIS = 2600L;

    private final ListEntryKind kind;
    private final ValueFormat format;
    private final ImmutableList<String> defaults;

    private final List<String> entries = new ArrayList<>();

    private final Map<String, String> displayNameCache = new HashMap<>();

    private boolean expanded;

    private String searchText = "";
    private String feedback = "";
    private boolean feedbackError;
    private long feedbackUntil;

    private GuiTextFieldGeneric searchField;

    private FilterModeToggle filterMode;

    private List<IConfigBase> rows = List.of();
    private boolean rowsDirty = true;

    private List<String> filtered = List.of();
    private boolean filterDirty = true;

    public ListConfigBase(String name, String comment, ListEntryKind kind, ValueFormat format,
            List<String> defaultEntries)
    {
        super(ConfigType.STRING_LIST, name, comment);

        this.kind = kind;
        this.format = format;
        this.defaults = ImmutableList.copyOf(dedupe(defaultEntries));
        this.entries.addAll(this.defaults);
    }

    public ListConfigBase(String name, String comment, ListEntryKind kind, List<String> defaultEntries)
    {
        this(name, comment, kind, ValueFormat.JSON_ARRAY, defaultEntries);
    }

    public ListConfigBase hideWhen(BooleanSupplier hidden)
    {
        if (hidden != null)
        {
            ConfigVisibility.register(this, () -> hidden.getAsBoolean() == false);
        }

        return this;
    }


    public interface FilterModeToggle
    {
        String label();

        List<String> hoverStrings();

        void toggle();

        boolean isModified();

        void reset();
    }

    public ListConfigBase withFilterMode(FilterModeToggle toggle)
    {
        this.filterMode = toggle;

        return this;
    }

    public FilterModeToggle filterModeToggle()
    {
        return this.filterMode;
    }

    public static FilterModeToggle toggleOf(ConfigOptionList option)
    {
        return new FilterModeToggle()
        {
            @Override
            public String label()
            {
                return current().getDisplayName();
            }

            @Override
            public List<String> hoverStrings()
            {
                List<String> lines = new ArrayList<>(2);
                String comment = option.getComment();

                if (comment != null && comment.isEmpty() == false)
                {
                    lines.add(comment);
                }

                lines.add(ListTexts.filterModeToggle(current().getDisplayName(),
                        next().getDisplayName()));

                return lines;
            }

            @Override
            public void toggle()
            {
                option.setOptionListValue(next());
            }

            @Override
            public boolean isModified()
            {
                return option.isModified();
            }

            @Override
            public void reset()
            {
                option.resetToDefault();
            }

            private IConfigOptionListEntry current()
            {
                IConfigOptionListEntry value = option.getOptionListValue();

                return value != null ? value : option.getDefaultOptionListValue();
            }

            private IConfigOptionListEntry next()
            {
                IConfigOptionListEntry value = current();

                return value != null ? value.cycle(true) : value;
            }
        };
    }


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

    public String getStringValue()
    {
        return String.join(",", this.entries);
    }

    @Override
    public boolean isModified()
    {
        return this.entries.equals(this.defaults) == false
                || (this.filterMode != null && this.filterMode.isModified());
    }

    @Override
    public void resetToDefault()
    {
        this.setStrings(this.defaults);

        if (this.filterMode != null)
        {
            this.filterMode.reset();
        }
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
                for (String part : element.getAsString().split("[,;\\s]+"))
                {
                    parsed.add(part);
                }
            }
        }
        catch (Exception ignored)
        {
            return;
        }

        this.setStrings(parsed);
    }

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


    @Override
    public List<IConfigBase> getSubSettings()
    {
        if (this.expanded == false)
        {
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
            this.clearFeedback();
        }
    }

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

    private boolean matches(String id, String needle)
    {
        if (id.toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        String name = this.displayNameOf(id);

        return name.equals(id) == false && name.toLowerCase(Locale.ROOT).contains(needle);
    }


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


    public GuiTextFieldGeneric searchField(int width)
    {
        int fieldWidth = Math.max(40, width);

        if (this.searchField == null)
        {
            this.searchField = new GuiTextFieldGeneric(0, 0, fieldWidth, SEARCH_FIELD_HEIGHT,
                    Minecraft.getInstance().font);
            this.searchField.setMaxLength(128);
            this.searchField.setValue(this.searchText);
            this.searchField.setHint(Component.literal(ListTexts.searchHint()));
        }

        return this.searchField;
    }

    public static void moveField(GuiTextFieldGeneric field, int x, int y)
    {
        field.setX(x);
        field.setY(y);
        field.setBordered(field.isBordered());
    }
}
