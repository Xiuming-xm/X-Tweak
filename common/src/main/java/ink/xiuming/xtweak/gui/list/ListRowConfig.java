package ink.xiuming.xtweak.gui.list;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;

public abstract class ListRowConfig implements IConfigBase
{
    private final ListConfigBase owner;
    private final String name;

    private ListRowConfig(ListConfigBase owner, String suffix)
    {
        this.owner = owner;
        this.name = owner.getName() + "." + suffix;
    }

    public final ListConfigBase owner()
    {
        return this.owner;
    }

    @Override
    public ConfigType getType()
    {
        return ConfigType.STRING;
    }

    @Override
    public String getName()
    {
        return this.name;
    }

    @Override
    public String getTranslatedName()
    {
        return "";
    }

    @Override
    public String getComment()
    {
        return "";
    }

    @Override
    public void setPrettyName(String prettyName)
    {
    }

    @Override
    public void setTranslatedName(String translatedName)
    {
    }

    @Override
    public void setComment(String comment)
    {
    }

    @Override
    public boolean isDirty()
    {
        return false;
    }

    @Override
    public void markDirty()
    {
    }

    @Override
    public void markClean()
    {
    }

    @Override
    public void checkIfClean()
    {
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
    }

    @Override
    public JsonElement getAsJsonElement()
    {
        return JsonNull.INSTANCE;
    }

    public static final class Entry extends ListRowConfig
    {
        private final String id;

        Entry(ListConfigBase owner, String id)
        {
            super(owner, "entry." + id);
            this.id = id;
        }

        public String id()
        {
            return this.id;
        }
    }
}
