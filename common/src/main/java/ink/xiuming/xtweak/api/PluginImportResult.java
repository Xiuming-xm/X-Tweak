package ink.xiuming.xtweak.api;

import java.util.List;

/**
 * 导入 / 拖入热加载插件 jar 的结果统计。
 *
 * @param imported 成功复制进插件目录的 jar 数量
 * @param rejected 被拒绝的 jar 数量（等于 errors 的条目数）
 * @param errors   每条拒绝原因的短文本（不含换行），可直接在界面上逐条显示
 */
public record PluginImportResult(int imported, int rejected, List<String> errors)
{
    public PluginImportResult
    {
        errors = errors == null ? List.of() : List.copyOf(errors);
    }
}
