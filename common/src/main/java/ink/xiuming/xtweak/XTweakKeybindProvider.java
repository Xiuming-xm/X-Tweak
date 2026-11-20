package ink.xiuming.xtweak;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.hotkeys.IKeybindManager;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import ink.xiuming.xtweak.options.TestProjects;

public class XTweakKeybindProvider implements IKeybindProvider
{
    @Override
    public void addKeysToMap(IKeybindManager manager)
    {
        for (IHotkey hotkey : this.getAllHotkeys())
        {
            manager.addKeybindToMap(hotkey.getKeybind());
        }
    }

    @Override
    public void addHotkeys(IKeybindManager manager)
    {
        List<IHotkey> genericHotkeys = collectHotkeys(XTweakConfigs.Generic.OPTIONS);
        genericHotkeys.addAll(collectHotkeys(XTweakConfigs.HudEditing.OPTIONS));

        manager.addHotkeysForCategory(Reference.MOD_NAME, "xtweak.hotkeys.category.generic",
                genericHotkeys);

        for (FeatureCategories.Category category : FeatureCategories.allCategories())
        {
            addCategory(manager, category);
        }

        manager.addHotkeysForCategory(
                Reference.MOD_NAME,
                "xtweak.hotkeys.category.instance",
                collectHotkeys(XTweakConfigs.Instance.OPTIONS)
        );
    }

    private static void addCategory(IKeybindManager manager, FeatureCategories.Category category)
    {
        List<IHotkey> hotkeys = collectVisibleHotkeys(
                FeatureCategories.optionsOf(category, XTweakConfigs.Features.OPTIONS));

        if (hotkeys.isEmpty() == false)
        {
            manager.addHotkeysForCategory(Reference.MOD_NAME, category.hotkeyCategoryKey(), hotkeys);
        }
    }

    private static List<IHotkey> collectVisibleHotkeys(List<? extends IConfigBase> options)
    {
        List<IHotkey> hotkeys = new ArrayList<>();

        for (IConfigBase config : options)
        {
            if (TestProjects.isVisible(config) == false)
            {
                continue;
            }

            if (config instanceof IHotkey hotkey)
            {
                hotkeys.add(hotkey);
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                hotkeys.addAll(collectVisibleHotkeys(withSettings.getSubSettings()));
            }
        }

        return hotkeys;
    }

    private List<IHotkey> getAllHotkeys()
    {
        List<IHotkey> hotkeys = new ArrayList<>();
        hotkeys.addAll(collectHotkeys(XTweakConfigs.Generic.OPTIONS));
        hotkeys.addAll(collectHotkeys(XTweakConfigs.HudEditing.OPTIONS));
        hotkeys.addAll(collectHotkeys(XTweakConfigs.Features.OPTIONS));
        hotkeys.addAll(collectHotkeys(XTweakConfigs.Instance.OPTIONS));

        return hotkeys;
    }

    private static List<IHotkey> collectHotkeys(List<? extends IConfigBase> options)
    {
        List<IHotkey> hotkeys = new ArrayList<>();

        for (IConfigBase config : options)
        {
            if (config instanceof IHotkey hotkey)
            {
                hotkeys.add(hotkey);
            }

            if (config instanceof IConfigWithSettings withSettings)
            {
                hotkeys.addAll(collectHotkeys(withSettings.getSubSettings()));
            }
        }

        return hotkeys;
    }
}
