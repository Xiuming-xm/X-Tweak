package ink.xiuming.xtweak.config;

import org.jetbrains.annotations.Nullable;
import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigLockedListEntry;
import fi.dy.masa.malilib.config.IConfigLockedListType;

/**
 * 简单的物品锁定列表类型实现 —— 默认空列表，支持字符串输入
 */
public class ItemLockedListType implements IConfigLockedListType
{
    public static final ItemLockedListType INSTANCE = new ItemLockedListType();

    @Override
    public ImmutableList<IConfigLockedListEntry> getDefaultEntries()
    {
        return ImmutableList.of();
    }

    @Override
    @Nullable
    public IConfigLockedListEntry fromString(String string)
    {
        return new IConfigLockedListEntry()
        {
            @Override
            public String getStringValue()
            {
                return string;
            }

            @Override
            public String getDisplayName()
            {
                return string;
            }
        };
    }
}
