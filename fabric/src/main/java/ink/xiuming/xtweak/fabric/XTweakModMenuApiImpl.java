package ink.xiuming.xtweak.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import ink.xiuming.xtweak.gui.XTweakConfigGui;

public class XTweakModMenuApiImpl implements ModMenuApi
{
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory()
    {
        return parent -> new XTweakConfigGui();
    }
}
