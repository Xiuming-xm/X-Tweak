package ink.xiuming.xtweak.feature.piston;

import java.util.List;

import fi.dy.masa.malilib.config.IConfigBase;
import ink.xiuming.xtweak.options.ConfigActionButton;

/**
 * 活塞强制破坏页的兼容包装：默认按钮文字仍是「设为角点」。
 *
 * <p>真正的通用实现已经抽到 {@link ConfigActionButton}，这里只保留旧的构造方式，
 * 避免已有的配置定义和热键动作一次性全改。</p>
 */
public class PbConfigButton extends ConfigActionButton
{
    /** 旧版默认按钮文字（角点设置）。 */
    public static final String DEFAULT_LABEL = "xtweak.gui.button.setCorner";

    public PbConfigButton(String name, String comment, List<IConfigBase> subSettings)
    {
        this(name, comment, DEFAULT_LABEL, subSettings);
    }

    public PbConfigButton(String name, String comment, String labelKey, List<IConfigBase> subSettings)
    {
        super(name, comment, labelKey, subSettings);
    }

    @Override
    public PbConfigButton action(Runnable action)
    {
        super.action(action);
        return this;
    }

    @Override
    public PbConfigButton apply(String translationPrefix)
    {
        super.apply(translationPrefix);
        return this;
    }
}
