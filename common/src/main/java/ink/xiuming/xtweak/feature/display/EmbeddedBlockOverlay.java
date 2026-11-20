package ink.xiuming.xtweak.feature.display;

import ink.xiuming.xtweak.config.XTweakConfigs;

public final class EmbeddedBlockOverlay
{
    private EmbeddedBlockOverlay()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.OVERLAY_MODIFY.getBooleanValue()
                && XTweakConfigs.Features.EMBEDDED_BLOCK_OVERLAY.getBooleanValue();
    }
}
