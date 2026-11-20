package ink.xiuming.xtweak.gui;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;

/** 由 CrossModListMixin 实现：给跨模组编辑模式按鼠标位置找配置行。 */
public interface ICrossModList
{
    IConfigBase xtweak$configAt(double mouseY);

    /** 鼠标 Y 是否正好落在某一行上（空白处不算，用于右键菜单判定）。 */
    boolean xtweak$isOnRow(double mouseX, double mouseY);

    List<String> xtweak$configNames();

    /** 按内部名找当前列表里的配置（列表重建后对象会换，不能靠引用比较）。 */
    IConfigBase xtweak$configByName(String name);

    boolean xtweak$isLabelArea(double mouseX, double mouseY);

    void xtweak$refresh();
}
