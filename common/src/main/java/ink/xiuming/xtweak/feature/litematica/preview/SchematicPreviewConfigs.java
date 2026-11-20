package ink.xiuming.xtweak.feature.litematica.preview;

import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * 配置适配层：原模组（SchematicPreview 0.0.17, DimasKama）的配置项在这里全部改指向
 * X-Tweak「投影增强 - 投影预览」的折叠子项，移植过来的类不用改动任何一行配置引用。
 */
public final class SchematicPreviewConfigs
{
    public static final SchematicPreviewConfigs INSTANCE = new SchematicPreviewConfigs();

    public static final ConfigBoolean ENABLED = XTweakConfigs.Features.LITEMATICA_PREVIEW;
    public static final ConfigOptionList PREVIEW_TYPE = XTweakConfigs.Features.LITEMATICA_PREVIEW_TYPE;
    public static final ConfigInteger ENTRY_GAP_X = XTweakConfigs.Features.LITEMATICA_PREVIEW_ENTRY_GAP_X;
    public static final ConfigInteger ENTRY_GAP_Y = XTweakConfigs.Features.LITEMATICA_PREVIEW_ENTRY_GAP_Y;
    public static final ConfigInteger LIST_ENTRY_HEIGHT = XTweakConfigs.Features.LITEMATICA_PREVIEW_LIST_ENTRY_HEIGHT;
    public static final ConfigInteger LIST_PREVIEW_ENTRY_HEIGHT = XTweakConfigs.Features.LITEMATICA_PREVIEW_LIST_PREVIEW_ENTRY_HEIGHT;
    public static final ConfigDouble TILE_HEIGHT_RATIO = XTweakConfigs.Features.LITEMATICA_PREVIEW_TILE_HEIGHT_RATIO;
    public static final ConfigInteger PREVIEW_MAX_VOLUME = XTweakConfigs.Features.LITEMATICA_PREVIEW_MAX_VOLUME;
    public static final ConfigBoolean RENDER_TILE = XTweakConfigs.Features.LITEMATICA_PREVIEW_RENDER_TILE;
    public static final ConfigDouble PREVIEW_FOV = XTweakConfigs.Features.LITEMATICA_PREVIEW_FOV;
    public static final ConfigDouble PREVIEW_ROTATION_Y = XTweakConfigs.Features.LITEMATICA_PREVIEW_ROTATION_Y;
    public static final ConfigDouble PREVIEW_ROTATION_X = XTweakConfigs.Features.LITEMATICA_PREVIEW_ROTATION_X;

    private SchematicPreviewConfigs()
    {
    }
}
