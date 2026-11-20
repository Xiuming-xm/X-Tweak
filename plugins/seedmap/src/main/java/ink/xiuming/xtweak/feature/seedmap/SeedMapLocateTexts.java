package ink.xiuming.xtweak.feature.seedmap;

import java.util.List;

import net.minecraft.network.chat.Component;

import ink.xiuming.xtweak.util.Texts;

final class SeedMapLocateTexts
{
    private static final String P = "xtweak.command.locate.";

    private static final String INFO = "§e";
    private static final String OK = "§a";
    private static final String BAD = "§c";
    private static final String DIM = "§7";

    private SeedMapLocateTexts()
    {
    }

    private static Component line(String color, String key, String fallback, Object... args)
    {
        return Component.literal(color + Texts.tr(P + key, fallback, args));
    }

    static Component busy()
    {
        return line(INFO, "busy", "上一次搜索还没结束，稍等一下");
    }

    static Component noHistory()
    {
        return line(INFO, "noHistory", "暂未搜索，没有下一个");
    }

    static Component notReady()
    {
        return line(INFO, "notReady", "暂时算不了：没进世界，或者没有可用种子（连服务器时请用 /xt seed 填）");
    }

    static Component noNative()
    {
        return line(INFO, "noNative",
                "推算用的原生库没加载成功（只支持 Windows x64），换台机器或看日志");
    }

    static Component wrongDimension(String subject)
    {
        return line(INFO, "wrongDimension", "「%s」不在当前维度", subject);
    }

    static Component searching(String subject)
    {
        return line(DIM, "searching", "正在搜索最近的「%s」…", subject);
    }

    static Component notFound(String subject)
    {
        return line(INFO, "notFound", "附近没有找到「%s」", subject);
    }

    static Component failed(String reason)
    {
        return line(BAD, "failed", "搜索出错：%s", reason);
    }

    static Component header(String subject, boolean viaNext)
    {
        String key = viaNext ? "headerNext" : "header";
        String fallback = viaNext ? "「%1$s」（下一条）： " : "最近的「%1$s」： ";

        return line(OK, key, fallback, subject);
    }

    static Component noMore(String subject)
    {
        return line(INFO, "noMore", "当前范围内没有「%s」", subject);
    }

    static Component distance(int blocks)
    {
        return Component.literal(" " + DIM + Texts.tr(P + "distance",
                "（距离 %d 格，点击坐标可填入传送命令）", blocks));
    }


    static List<Component> usage()
    {
        return List.of(
                Component.literal(Texts.tr(P + "usageBiome",
                        "§6/xt sml biome §f<群系 id 或译名> §7— 搜索最近的群系")),
                Component.literal(Texts.tr(P + "usageStructure",
                        "§6/xt sml structure §f<结构 id 或译名> §7— 搜索最近的结构")),
                Component.literal(Texts.tr(P + "usageNext",
                        "§6/xt sml next §7— 切到下一条搜索结果")),
                Component.literal(Texts.tr(P + "usageSeed",
                        "§6/xt seed §f<种子> §7— 设定种子并写进配置；§6/xt seed clear §7— 清空")),
                Component.literal(Texts.tr(P + "usageExample",
                        "§8例：§7/xt sml biome 樱花树林 §8· §7/xt sml structure village §8· §7/xt seed 12345")));
    }

    static Component noArgumentBiome()
    {
        return line(INFO, "noArgumentBiome", "请在 biome 后面写上群系的名字或 id");
    }

    static Component noArgumentStructure()
    {
        return line(INFO, "noArgumentStructure", "请在 structure 后面写上结构的名字或 id");
    }

    static Component unknownBiome(String query)
    {
        return line(INFO, "unknownBiome",
                "认不出群系「%s」，可以写 id（如 minecraft:plains）或译名（如 平原）", query);
    }

    static Component unknownStructure(String query)
    {
        return line(INFO, "unknownStructure",
                "认不出结构「%s」，可以写 id（如 village）或译名（如 村庄）", query);
    }

    static Component unknownSub(String sub)
    {
        return line(INFO, "unknownSub", "没有「%s」这个子命令 —— 只有 biome / structure / next", sub);
    }


    static Component seedSet(String raw, String value)
    {
        return line(OK, "seedSet", "种子已设为 %s（种子值 %s）", raw, value);
    }

    static Component seedSaved()
    {
        return line(DIM, "seedSaved", "已写进配置并保存，地图会立刻按新种子重算");
    }

    static Component seedCleared()
    {
        return line(OK, "seedCleared", "已清空手填种子 —— 回到「存档种子 / 上次记住的种子」");
    }

    static Component seedCurrent(String value, String source)
    {
        return line(INFO, "seedCurrent", "当前种子：%s（来源：%s）", value, source);
    }

    static Component seedNone()
    {
        return line(INFO, "seedNone",
                "当前没有可用种子 —— 手填为空，也读不到存档种子（连服务器时客户端拿不到世界种子）");
    }

    static String sourceManual()
    {
        return Texts.tr(P + "sourceManual", "手填种子");
    }

    static String sourceStored()
    {
        return Texts.tr(P + "sourceStored", "本世界上次用的种子");
    }

    static String sourceLevel()
    {
        return Texts.tr(P + "sourceLevel", "存档种子");
    }

    static Component seedInvalid(String raw)
    {
        return line(INFO, "seedInvalid", "认不出种子「%s」，可以写数字或任意文字（会按原版规则算哈希）", raw);
    }
}
