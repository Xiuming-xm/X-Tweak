package ink.xiuming.xtweak.api;











public interface XtweakPlugin
{
    




    void onLoad(PluginContext context) throws Exception;

    
    default void onEnable()
    {
    }

    
    default void onDisable()
    {
    }

    
    default void onUnload()
    {
    }
}
