package ink.xiuming.xtweak.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.client.renderer.texture.atlas.sources.PalettedPermutations;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.armortrim.ArmorTrimItemFix;
import ink.xiuming.xtweak.feature.armortrim.EquipmentType;
import ink.xiuming.xtweak.feature.armortrim.TrimDataReloadManager;

@Mixin(SpriteSourceList.class)
public abstract class ArmorTrimSpriteSourceMixin
{
    @WrapOperation(
            method = "load",
            at = @At(value = "NEW",
                    target = "(Ljava/util/List;)"
                            + "Lnet/minecraft/client/renderer/texture/atlas/SpriteSourceList;"))
    private static SpriteSourceList xtweak$addTrimSprites(List<SpriteSource> sources,
            Operation<SpriteSourceList> original,
            @Local(argsOnly = true) ResourceManager manager,
            @Local(argsOnly = true) Identifier atlasSprite)
    {
        if (ArmorTrimItemFix.isEnabled() && AtlasIds.ITEMS.equals(atlasSprite))
        {
            try
            {
                if (TrimDataReloadManager.TRIM_PATTERNS.isEmpty())
                {
                    TrimDataReloadManager.loadAll(manager);
                }

                Map<String, Identifier> permutations = new HashMap<>();
                List<Identifier> textures = new ArrayList<>();

                for (var materialData : TrimDataReloadManager.TRIM_MATERIALS)
                {
                    ArmorTrimItemFix.addColorPalette(permutations, materialData.materialId());

                    for (Identifier overrideMaterial : materialData.overrides().values())
                    {
                        ArmorTrimItemFix.addColorPalette(permutations, overrideMaterial);
                    }
                }

                for (Identifier patternId : TrimDataReloadManager.TRIM_PATTERNS)
                {
                    for (EquipmentType type : EquipmentType.values())
                    {
                        textures.add(ArmorTrimItemFix.getTextureId(type, patternId));
                    }
                }

                if (textures.isEmpty() == false && permutations.isEmpty() == false)
                {
                    sources.add(new PalettedPermutations(textures, ArmorTrimItemFix.PALETTE_KEY,
                            permutations));

                    XtweakLog.debug(ArmorTrimItemFix.logTag(), "注入纹饰精灵",
                            "基准贴图 {} 张 × 调色板 {} 个 → 生成 {} 个精灵",
                            textures.size(), permutations.size(),
                            textures.size() * permutations.size());
                }
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(ArmorTrimItemFix.logTag(), "注入纹饰精灵",
                        "注入失败，本次退回原版图集：{}",
                        XtweakLog.sanitize(String.valueOf(throwable)));
            }
        }

        return original.call(sources);
    }
}
