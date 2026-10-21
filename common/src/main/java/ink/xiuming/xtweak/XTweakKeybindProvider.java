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
        // 按功能分类分组登记：malilib 的热键界面按「分类」分节显示，
        // 早先 66 个功能的热键全挤在同一个「功能」节里，和配置界面一样难找。
        // 分类顺序与配置界面页签一致（见 FeatureCategories）。
        manager.addHotkeysForCategory(Reference.MOD_NAME, "xtweak.hotkeys.category.generic",
                collectHotkeys(XTweakConfigs.Generic.OPTIONS));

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

    /**
     * 登记一个分类下的全部热键。
     *
     * <p><b>成员在这里是「调用时」从完整配置表过滤出来的</b>，不是在静态字段里
     * 直接引用配置对象 —— 后者会造成静态初始化循环（见 {@code XTweakConfigs} 里
     * {@code OPTIONS} 的注释）。</p>
     *
     * <p>该分类没有热键时跳过，免得热键界面出现空分组。</p>
     */
    private static void addCategory(IKeybindManager manager, FeatureCategories.Category category)
    {
        List<IHotkey> hotkeys = collectHotkeys(
                FeatureCategories.optionsOf(category, XTweakConfigs.Features.OPTIONS));

        if (hotkeys.isEmpty() == false)
        {
            manager.addHotkeysForCategory(Reference.MOD_NAME, category.hotkeyCategoryKey(), hotkeys);
        }
    }

    private List<IHotkey> getAllHotkeys()
    {
        List<IHotkey> hotkeys = new ArrayList<>();
        hotkeys.addAll(collectHotkeys(XTweakConfigs.Generic.OPTIONS));
        hotkeys.addAll(collectHotkeys(XTweakConfigs.Features.OPTIONS));
        hotkeys.addAll(collectHotkeys(XTweakConfigs.Instance.OPTIONS));

        return hotkeys;
    }

    /** 递归收集：带子设置的开关，其子设置里的热键也要注册 */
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
