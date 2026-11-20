package ink.xiuming.xtweak.options;

import java.util.List;
import fi.dy.masa.malilib.config.IConfigBase;

public interface IConfigWithSettings extends IConfigBase
{
    List<IConfigBase> getSubSettings();

    boolean isExpanded();

    void setExpanded(boolean expanded);

    default void toggleExpanded()
    {
        this.setExpanded(this.isExpanded() == false);
    }
}
