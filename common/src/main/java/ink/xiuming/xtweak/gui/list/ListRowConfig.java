package ink.xiuming.xtweak.gui.list;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

import fi.dy.masa.malilib.config.ConfigType;
import fi.dy.masa.malilib.config.IConfigBase;

/**
 * 列表展开后「一行」对应的临时配置对象。
 *
 * <h2>为什么列表项要伪装成配置项</h2>
 * <p>配置界面是「一维行列表」，行的来源只有一条路：{@code GuiConfigsBase#getConfigs()} 把
 * 配置对象逐个包成 {@code ConfigOptionWrapper}，再由列表控件为每行建一个行控件。
 * 所以想让「列表展开成一列可增删的条目」，最省事、也最不侵入现有界面的做法就是：
 * 让列表配置实现「带子设置」的接口，展开时把每个条目包装成一个<b>子配置项</b>返回。
 * malilib 会把它当普通行插进列表，滚动、裁剪、点击命中全都由现成的列表控件处理。</p>
 *
 * <h2>为什么刻意不继承 {@code ConfigBase}</h2>
 * <p>配置处理器（{@code XTweakConfigHandler}）保存时会递归遍历「带子设置」的配置，
 * 并且只把 {@code ConfigBase} 的实例写进 json。列表条目本身就是列表那一份数据展开出来的
 * 视图，独立保存只会写出成堆无意义的键（而且条目一改，旧键还会留在文件里）。
 * 因此这里<b>只</b>实现 {@link IConfigBase}：既能进配置列表，又不会被写盘。
 * 读写 json 的四个方法在此是空实现，永远走不到。</p>
 *
 * <h2>为什么显示名返回空串</h2>
 * <p>malilib 的列表控件会拿所有行的显示名去算「标签列最大宽度」（{@code maxLabelWidth}）。
 * 条目名（例如「Waxed Oxidized Copper Chain」）如果参与计算，会把整页的控件列全部右推。
 * 行内容由列表控件自己画（图标 + 名字），所以这里返回空串、不参与宽度计算。</p>
 */
public abstract class ListRowConfig implements IConfigBase
{
    private final ListConfigBase owner;
    private final String name;

    private ListRowConfig(ListConfigBase owner, String suffix)
    {
        this.owner = owner;
        this.name = owner.getName() + "." + suffix;
    }

    /** 这一行属于哪个列表配置（取值、增删、状态都问它）。 */
    public final ListConfigBase owner()
    {
        return this.owner;
    }

    @Override
    public ConfigType getType()
    {
        // 与列表本身同类即可；行控件按具体类分派，不看这个字段。
        return ConfigType.STRING;
    }

    @Override
    public String getName()
    {
        return this.name;
    }

    @Override
    public String getTranslatedName()
    {
        return "";
    }

    @Override
    public String getComment()
    {
        return "";
    }

    @Override
    public void setPrettyName(String prettyName)
    {
    }

    @Override
    public void setTranslatedName(String translatedName)
    {
    }

    @Override
    public void setComment(String comment)
    {
    }

    @Override
    public boolean isDirty()
    {
        return false;
    }

    @Override
    public void markDirty()
    {
    }

    @Override
    public void markClean()
    {
    }

    @Override
    public void checkIfClean()
    {
    }

    @Override
    public void setValueFromJsonElement(JsonElement element)
    {
        // 纯界面行，不参与持久化
    }

    @Override
    public JsonElement getAsJsonElement()
    {
        return JsonNull.INSTANCE;
    }

    /**
     * 一个真实条目。
     *
     * <p>条目是纯界面行：内容（图标 + 名字）由行控件绘制，增删/排序按钮由行控件创建。
     * 不再有「搜索行 / 添加行 / 空占位行」—— 搜索框与添加按钮都放进列表标题行，
     * 这样展开后只有条目行，不会出现与普通配置行缩进不一致的额外标签行。</p>
     */
    public static final class Entry extends ListRowConfig
    {
        private final String id;

        Entry(ListConfigBase owner, String id)
        {
            super(owner, "entry." + id);
            this.id = id;
        }

        /** 条目里保存的注册名（或 '#' 开头的标签名）。 */
        public String id()
        {
            return this.id;
        }
    }
}
