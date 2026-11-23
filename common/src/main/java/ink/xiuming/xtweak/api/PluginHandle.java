package ink.xiuming.xtweak.api;






public record PluginHandle(
        PluginDescriptor descriptor,
        PluginSource source,
        PluginState state,
        boolean enabled,
        String error,
        String jarName,
        boolean hotLoadable,
        boolean needsRestart)
{
    public String id()
    {
        return this.descriptor.id();
    }

    public String displayName()
    {
        String name = this.descriptor.name();
        return name == null || name.isBlank() ? this.descriptor.id() : name;
    }

    public boolean hasError()
    {
        return this.error != null && this.error.isBlank() == false;
    }
}
