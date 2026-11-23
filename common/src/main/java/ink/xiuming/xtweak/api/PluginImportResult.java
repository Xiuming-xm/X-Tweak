package ink.xiuming.xtweak.api;

import java.util.List;








public record PluginImportResult(int imported, int rejected, List<String> errors)
{
    public PluginImportResult
    {
        errors = errors == null ? List.of() : List.copyOf(errors);
    }
}
