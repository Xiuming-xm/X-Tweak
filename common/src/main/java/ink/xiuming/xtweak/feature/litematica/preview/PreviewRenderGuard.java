package ink.xiuming.xtweak.feature.litematica.preview;

/** 预览渲染的熔断开关：渲染线程里抛过一次异常就整会话关掉预览，避免每帧重复抛异常把游戏带崩。 */
public final class PreviewRenderGuard
{
    public static volatile boolean failed;

    private PreviewRenderGuard()
    {
    }
}
