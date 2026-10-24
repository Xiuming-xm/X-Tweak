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
        // 按功能分类分组登记：malilib 的热键界面按「分类」分节显示，
        // 早先 66 个功能的热键全挤在同一个「功能」节里，和配置界面一样难找。
        // 分类顺序与配置界面页签一致（见 FeatureCategories）。
        // 「通用」分类：打开配置界面的热键 + HUD 编辑界面的快捷键。
        // addHotkeysForCategory 会按 (modName, category) 去重覆盖，所以必须合并成一个列表。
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
        List<IHotkey> hotkeys = collectVisibleHotkeys(
                FeatureCategories.optionsOf(category, XTweakConfigs.Features.OPTIONS));

        if (hotkeys.isEmpty() == false)
        {
            manager.addHotkeysForCategory(Reference.MOD_NAME, category.hotkeyCategoryKey(), hotkeys);
        }
    }

    /**
     * 与 {@link #collectHotkeys} 相同，但跳过「当前不该显示」的项。
     *
     * <p>为什么要过滤：测试项目（{@link TestProjects}）在「显示测试项目」关闭时
     * 会从配置界面整行隐藏，但按键绑定界面原本照样把它列出来 —— 「隐藏」就只隐藏了一半。
     * 这里复用与配置界面<b>同一份</b>判断（{@link TestProjects#isVisible}），
     * 避免出现第二套名单。</p>
     *
     * <p><b>只过滤「显示」</b>：{@link #getAllHotkeys()}（负责 {@code addKeysToMap}，
     * 让绑过的键真正生效）<b>不</b>过滤 —— 已经绑好的键不应该因为「隐藏显示」而失效。</p>
     */
    private static List<IHotkey> collectVisibleHotkeys(List<? extends IConfigBase> options)
    {
        List<IHotkey> hotkeys = new ArrayList<>();

        for (IConfigBase config : options)
        {
            // 父项被隐藏时整棵子树都不显示（与配置界面 addOptions 的 continue 语义一致）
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
