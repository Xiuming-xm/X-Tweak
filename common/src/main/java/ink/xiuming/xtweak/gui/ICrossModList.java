package ink.xiuming.xtweak.gui;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;


public interface ICrossModList
{
    IConfigBase xtweak$configAt(double mouseY);

    
    boolean xtweak$isOnRow(double mouseX, double mouseY);

    List<String> xtweak$configNames();

    
    IConfigBase xtweak$configByName(String name);

    boolean xtweak$isLabelArea(double mouseX, double mouseY);

    void xtweak$refresh();
}
