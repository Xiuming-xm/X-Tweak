package ink.xiuming.xtweak.options;

import java.util.List;
import fi.dy.masa.malilib.config.IConfigBase;

/**
 * “带子设置”的配置项 —— 界面里会在开关左侧显示一个折叠/展开箭头按钮。
 *
 * <p>参考常见的做法：把一组相关配置挂在同一个开关下面，
 * 收起时整个分组只占一行，展开后才把子设置插进列表。</p>
 */
public interface IConfigWithSettings extends IConfigBase
{
    /**
     * @return 该分组包含的子设置（收起时不会出现在配置列表里）
     */
    List<IConfigBase> getSubSettings();

    /**
     * @return 当前是否展开
     */
    boolean isExpanded();

    void setExpanded(boolean expanded);

    default void toggleExpanded()
    {
        this.setExpanded(this.isExpanded() == false);
    }
}
