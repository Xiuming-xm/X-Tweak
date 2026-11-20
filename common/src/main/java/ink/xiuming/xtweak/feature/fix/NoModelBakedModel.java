package ink.xiuming.xtweak.feature.fix;

import java.util.List;

import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.util.RandomSource;

public final class NoModelBakedModel implements BlockStateModel
{
    public static final NoModelBakedModel INSTANCE = new NoModelBakedModel();

    private NoModelBakedModel()
    {
    }

    @Override
    public void collectParts(RandomSource random, List<BlockModelPart> out)
    {
    }

    @Override
    public TextureAtlasSprite particleIcon()
    {
        return null;
    }

    @Override
    public String toString()
    {
        return "X-Tweak NoModelBakedModel";
    }
}