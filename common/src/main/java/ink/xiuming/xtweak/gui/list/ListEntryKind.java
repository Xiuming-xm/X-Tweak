package ink.xiuming.xtweak.gui.list;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * 列表条目「值是哪种东西」——把 <b>输入规范化 / 图标 / 显示名 / 候选提示</b> 收在一处。
 *
 * <h2>为什么不用 {@code Block} / {@code Item} 对象当条目值</h2>
 * <p>列表要落盘（{@code xtweak.json}），存对象既不能手写也不能跨版本；注册名是稳定的，
 * 所以条目一律存<b>字符串</b>。真正用到方块/物品时再按注册名查回对象——
 * 查不到（别版本删了、别的模组卸了）时条目<b>仍然保留</b>，界面上退回显示 id 本身，
 * 用户还能把它删掉。若在加载时就丢弃非法项，配置会被悄悄改短，这是不可接受的。</p>
 *
 * <h2>三种取值</h2>
 * <ul>
 *   <li>{@link #BLOCK}：方块注册名（如 {@code minecraft:iron_chain}）；</li>
 *   <li>{@link #ITEM}：物品注册名（给以后需要「物品白名单」的配置项备用）；</li>
 *   <li>{@link #BLOCK_OR_TAG}：方块注册名，或 {@code #minecraft:doors} 这种方块标签
 *       （标签没有自己的图标，用「命名牌」当占位图标，名字直接显示标签 id）。</li>
 * </ul>
 *
 * <h2>为什么候选 id 要缓存</h2>
 * <p>「添加」框每敲一个字都会刷新候选提示。方块注册表有上千项，每次输入都遍历一遍虽然也就
 * 一毫秒级，但完全没必要——注册表在游戏启动后不再变化，所以第一次用到时物化成排好序的
 * {@code List<String>} 并缓存，之后只做子串匹配。缓存是懒建的（不在类初始化里碰注册表），
 * 这样这个类在配置类静态初始化阶段被加载时也不会提前触发方块注册表的初始化顺序问题。</p>
 */
public enum ListEntryKind
{
    /** 方块注册名。 */
    BLOCK,
    /** 物品注册名。 */
    ITEM,
    /** 方块注册名，或 '#' 开头的方块标签。 */
    BLOCK_OR_TAG,
    /**
     * <b>结构集</b>（如 {@code minecraft:shipwrecks}）。
     *
     * <p>结构没有物品形态 ⇒ <b>不画图标</b>，只显示 id 和译名。</p>
     */
    STRUCTURE,
    /**
     * <b>实体类型</b>（如 {@code minecraft:zombie}）。
     *
     * <p>图标用<b>刷怪蛋</b>；没有刷怪蛋的实体（村民、盔甲架…）退回屏障方块。</p>
     */
    ENTITY,
    /**
     * <b>粒子效果</b>（如 {@code minecraft:flame}）。
     *
     * <p>粒子的贴图在 {@code textures/particle/&lt;名字&gt;.png}，
     * 不是物品 ⇒ 走「原始贴图」绘制路径。</p>
     */
    PARTICLE;

    /** 懒建的「全部合法 id」缓存（按字符串排序，保证候选顺序稳定可复现）。 */
    private List<String> idCache;

    /**
     * 把用户输入 / 旧配置里的字符串整理成保存用的规范 id。
     *
     * <p>规范化内容：去空白；省略命名空间时补 {@code minecraft:}；方块 / 物品必须
     * 真实存在于注册表里；标签只校验语法（标签是否存在取决于数据包，不能在这里判死）。</p>
     *
     * @return 规范化后的 id；输入为空 / 语法非法 / 注册表里没有时返回 {@code null}
     */
    public String normalize(String raw)
    {
        if (raw == null)
        {
            return null;
        }

        String text = raw.trim();

        if (text.isEmpty())
        {
            return null;
        }

        if (text.startsWith("#"))
        {
            if (this != BLOCK_OR_TAG)
            {
                return null;
            }

            Identifier id = Identifier.tryParse(withNamespace(text.substring(1)));

            return id == null ? null : "#" + id;
        }

        Identifier id = Identifier.tryParse(withNamespace(text));

        if (id == null)
        {
            return null;
        }

        if (this == ITEM)
        {
            return item(id) != null ? id.toString() : null;
        }

        if (this == ENTITY)
        {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(id).isPresent() ? id.toString() : null;
        }

        if (this == PARTICLE)
        {
            return BuiltInRegistries.PARTICLE_TYPE.getOptional(id).isPresent() ? id.toString() : null;
        }

        if (this == STRUCTURE)
        {
            return structure(id) != null ? id.toString() : null;
        }

        return block(id) != null ? id.toString() : null;
    }

    /** 这个 id 当前能不能解析成真实方块 / 物品（标签只判语法）。 */
    public boolean isKnown(String id)
    {
        if (id == null || id.isEmpty())
        {
            return false;
        }

        if (id.startsWith("#"))
        {
            return this == BLOCK_OR_TAG && Identifier.tryParse(id.substring(1)) != null;
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed == null)
        {
            return false;
        }

        if (this == ITEM)
        {
            return item(parsed) != null;
        }

        if (this == ENTITY)
        {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).isPresent();
        }

        if (this == PARTICLE)
        {
            return BuiltInRegistries.PARTICLE_TYPE.getOptional(parsed).isPresent();
        }

        if (this == STRUCTURE)
        {
            return structure(parsed) != null;
        }

        return block(parsed) != null;
    }

    /**
     * 条目的显示名：优先取游戏内名称（语言文件翻译过的），解析不到时退回 id。
     *
     * <p>退回 id 是刻意的：删掉/改名/卸载模组之后，玩家还能在列表里看见并移除这一项，
     * 而不是面对一个空白行。</p>
     */
    public String displayName(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        if (id.startsWith("#"))
        {
            return id;
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed != null)
        {
            if (this == ITEM)
            {
                Item resolved = item(parsed);

                if (resolved != null)
                {
                    return resolved.getName().getString();
                }
            }
            else if (this == ENTITY)
            {
                // 实体类型的译名键是「entity.minecraft.zombie」这种
                return net.minecraft.network.chat.Component
                        .translatable("entity." + parsed.toString()).getString();
            }
            else if (this == PARTICLE)
            {
                // 粒子的译名键是「particle.minecraft.flame」这种
                return net.minecraft.network.chat.Component
                        .translatable("particle." + parsed.toString()).getString();
            }
            else if (this == STRUCTURE)
            {
                // 结构：显示 id + 译名（结构没有物品形态，只有译名可看）
                String translated = structureName(parsed);
                return translated == null ? id : id + "（" + translated + "）";
            }
            else
            {
                Block resolved = block(parsed);

                if (resolved != null)
                {
                    return resolved.getName().getString();
                }
            }
        }

        return id;
    }

    /**
     * 条目图标（16×16 的物品图标）。
     *
     * <p>没有物品形态的方块（水、火、传送门…）拿 {@code AIR} 当图标是看不见的，
     * 所以换成屏障方块，保证「这一行确实有东西」。</p>
     */
    public ItemStack icon(String id)
    {
        if (id == null || id.isEmpty())
        {
            return Items.BARRIER.getDefaultInstance();
        }

        if (id.startsWith("#"))
        {
            // 标签本身没有图标：命名牌表示「这是一组 id」
            return Items.NAME_TAG.getDefaultInstance();
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed == null)
        {
            return Items.BARRIER.getDefaultInstance();
        }

        if (this == STRUCTURE)
        {
            // 结构没有贴图 ⇒ 空图标（界面上不画，只显示 id 和译名）
            return ItemStack.EMPTY;
        }

        if (this == PARTICLE)
        {
            // 粒子走原始贴图绘制（见 iconTexture），这里给个空图标
            return ItemStack.EMPTY;
        }

        if (this == ENTITY)
        {
            // 刷怪蛋当图标；没有刷怪蛋的实体退回屏障
            Identifier egg = Identifier.withDefaultNamespace(parsed.getPath() + "_spawn_egg");
            Item spawnEgg = item(egg);

            return spawnEgg == null ? Items.BARRIER.getDefaultInstance() : spawnEgg.getDefaultInstance();
        }

        if (this == ITEM)
        {
            Item resolved = item(parsed);

            if (resolved != null)
            {
                return resolved.getDefaultInstance();
            }
        }
        else
        {
            Block resolved = block(parsed);

            if (resolved != null)
            {
                Item asItem = resolved.asItem();
                return asItem == Items.AIR ? Items.BARRIER.getDefaultInstance() : asItem.getDefaultInstance();
            }
        }

        return Items.BARRIER.getDefaultInstance();
    }

    /**
     * 条目的<b>原始贴图</b>（只有粒子用得上：{@code textures/particle/&lt;名字&gt;.png}）。
     *
     * @return 贴图路径；这个条目没有贴图时返回 {@code null}
     */
    public Identifier iconTexture(String id)
    {
        if (this != PARTICLE || id == null || id.isEmpty())
        {
            return null;
        }

        Identifier parsed = Identifier.tryParse(id);

        if (parsed == null)
        {
            return null;
        }

        return Identifier.withDefaultNamespace("textures/particle/" + parsed.getPath() + ".png");
    }

    /**
     * 「添加」框的实时候选：按 id 子串匹配，最多 {@code limit} 条。
     *
     * <p>只匹配 id（不匹配中文名）：条目要保存的就是 id，候选也应该是可以直接添加的 id。</p>
     */
    public List<String> suggest(String filter, int limit)
    {
        List<String> result = new ArrayList<>();

        String needle = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);

        if (needle.isEmpty() || limit <= 0 || needle.startsWith("#"))
        {
            return result;
        }

        for (String id : allIds())
        {
            if (id.toLowerCase(Locale.ROOT).contains(needle))
            {
                result.add(id);

                if (result.size() >= limit)
                {
                    break;
                }
            }
        }

        return result;
    }

    // ------------------------------------------------------------------
    // 注册表查询
    // ------------------------------------------------------------------

    private static String withNamespace(String text)
    {
        return text.indexOf(':') >= 0 ? text : "minecraft:" + text;
    }

    private static Block block(Identifier id)
    {
        return BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
    }

    private static Item item(Identifier id)
    {
        return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    private List<String> allIds()
    {
        if (this.idCache != null)
        {
            return this.idCache;
        }

        List<String> ids = new ArrayList<>();

        if (this == ITEM)
        {
            for (Identifier id : BuiltInRegistries.ITEM.keySet())
            {
                ids.add(id.toString());
            }
        }
        else if (this == ENTITY)
        {
            for (Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet())
            {
                ids.add(id.toString());
            }
        }
        else if (this == PARTICLE)
        {
            for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet())
            {
                ids.add(id.toString());
            }
        }
        else if (this == STRUCTURE)
        {
            for (String id : structureIds())
            {
                ids.add(id);
            }
        }
        else
        {
            for (Identifier id : BuiltInRegistries.BLOCK.keySet())
            {
                ids.add(id.toString());
            }
        }

        ids.sort(String::compareTo);
        this.idCache = ids;

        return ids;
    }

    /** 全部结构集 id（{@code minecraft:shipwrecks} 这种）。 */
    private static List<String> structureIds()
    {
        List<String> out = new ArrayList<>();

        try
        {
            for (ink.xiuming.xtweak.feature.seedcrack.StructureSets.Type type
                    : ink.xiuming.xtweak.feature.seedcrack.StructureSets.all())
            {
                out.add(Identifier.withDefaultNamespace(type.id).toString());
            }
        }
        catch (RuntimeException | LinkageError ignored)
        {
            // 结构集读不到就当没有
        }

        return out;
    }

    /** 查一个结构集 id 是否存在。 */
    private static Object structure(Identifier id)
    {
        try
        {
            return ink.xiuming.xtweak.feature.seedcrack.StructureSets.byId(id.getPath());
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return null;
        }
    }

    /** 结构的译名（结构集 id → 结构 id → 游戏内译名）。 */
    private static String structureName(Identifier id)
    {
        try
        {
            var type = ink.xiuming.xtweak.feature.seedcrack.StructureSets.byId(id.getPath());

            if (type == null)
            {
                return null;
            }

            return net.minecraft.network.chat.Component
                    .translatable("structure.minecraft." + type.structure).getString();
        }
        catch (RuntimeException | LinkageError ignored)
        {
            return null;
        }
    }
}
