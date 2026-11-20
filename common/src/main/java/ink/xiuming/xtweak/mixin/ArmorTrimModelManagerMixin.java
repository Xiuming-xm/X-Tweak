package ink.xiuming.xtweak.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.block.model.TextureSlots;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ClientItem;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.SelectItemModel;
import net.minecraft.client.resources.model.ClientItemInfoLoader;
import net.minecraft.client.resources.model.ModelDiscovery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;

import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.armortrim.ArmorTrimItemFix;
import ink.xiuming.xtweak.feature.armortrim.ArmorTrimProperty;
import ink.xiuming.xtweak.feature.armortrim.EquipmentType;
import ink.xiuming.xtweak.feature.armortrim.TrimDataReloadManager;
import ink.xiuming.xtweak.feature.armortrim.TrimmableItemData;

@Mixin(ModelManager.class)
public abstract class ArmorTrimModelManagerMixin
{
    @Inject(method = "reload", at = @At("HEAD"))
    private void xtweak$loadTrimData(PreparableReloadListener.SharedState sharedState,
            Executor prepareExecutor, PreparableReloadListener.PreparationBarrier barrier,
            Executor reloadExecutor, CallbackInfoReturnable<CompletableFuture<Void>> cir)
    {
        if (ArmorTrimItemFix.isEnabled() == false)
        {
            return;
        }

        try
        {
            TrimDataReloadManager.loadAll(sharedState.resourceManager());
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(ArmorTrimItemFix.logTag(), "读取纹饰数据",
                    "读取失败，本次退回原版模型：{}",
                    XtweakLog.sanitize(String.valueOf(throwable)));
        }
    }

    @WrapOperation(
            method = "discoverModelDependencies",
            at = @At(value = "NEW",
                    target = "(Ljava/util/Map;"
                            + "Lnet/minecraft/client/resources/model/UnbakedModel;)"
                            + "Lnet/minecraft/client/resources/model/ModelDiscovery;"))
    private static ModelDiscovery xtweak$injectTrimModels(Map<Identifier, UnbakedModel> originalModels,
            UnbakedModel missingModel, Operation<ModelDiscovery> original,
            @Local(argsOnly = true) ClientItemInfoLoader.LoadedClientInfos clientInfos)
    {
        Map<Identifier, UnbakedModel> models = originalModels;

        if (ArmorTrimItemFix.isEnabled()
                && TrimDataReloadManager.TRIMMABLE_ITEMS.isEmpty() == false
                && TrimDataReloadManager.TRIM_PATTERNS.isEmpty() == false
                && TrimDataReloadManager.TRIM_MATERIALS.isEmpty() == false)
        {
            models = new HashMap<>(originalModels);

            try
            {
                xtweak$inject(models, clientInfos);
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(ArmorTrimItemFix.logTag(), "注入纹饰模型",
                        "注入失败，本次退回原版模型：{}",
                        XtweakLog.sanitize(String.valueOf(throwable)));

                models = originalModels;
            }
        }

        return original.call(models, missingModel);
    }

    private static void xtweak$inject(Map<Identifier, UnbakedModel> models,
            ClientItemInfoLoader.LoadedClientInfos clientInfos)
    {
        Map<Identifier, ClientItem> contents = new HashMap<>(clientInfos.contents());
        int modelCount = 0;

        for (TrimmableItemData itemData : TrimDataReloadManager.TRIMMABLE_ITEMS)
        {
            Identifier itemId = BuiltInRegistries.ITEM.getKey(itemData.item());
            ClientItem fallbackClientItem = contents.remove(itemId);
            ItemModel.Unbaked fallbackModel = fallbackClientItem == null ? null : fallbackClientItem.model();
            Map<String, Identifier> textureLayers = itemData.layers();
            List<SelectItemModel.SwitchCase<ArmorTrimProperty.Data>> cases = new ArrayList<>();
            EquipmentType type = itemData.type();

            for (Identifier patternId : TrimDataReloadManager.TRIM_PATTERNS)
            {
                String patternFileName = patternId.toDebugFileName();

                for (var materialData : TrimDataReloadManager.TRIM_MATERIALS)
                {
                    String materialFileName = materialData.getFileName(itemData.overrideId().orElse(null));
                    Identifier modelId = ArmorTrimItemFix.redirectedId(itemId.getNamespace(),
                            "item/" + itemId.getPath() + "-" + patternFileName + "-"
                                    + materialFileName + "-trim");

                    TextureSlots.Data.Builder builder = new TextureSlots.Data.Builder();

                    if (textureLayers.containsKey("layer0") == false)
                    {
                        ArmorTrimItemFix.addTexture(builder, 0, itemId.withPrefix("item/"));
                    }

                    int lastIndex = 0;

                    for (String layer : textureLayers.keySet())
                    {
                        int index = ItemModelGenerator.LAYERS.indexOf(layer);
                        ArmorTrimItemFix.addTexture(builder, index, textureLayers.get(layer));
                        lastIndex = index;
                    }

                    ArmorTrimItemFix.addTexture(builder, ++lastIndex,
                            ArmorTrimItemFix.getTextureId(type, patternId)
                                    .withSuffix("_" + materialFileName));

                    if (models.put(modelId, new BlockModel(null, null, null, null,
                            builder.build(), ArmorTrimItemFix.GENERATED_MODEL)) != null)
                    {
                        XtweakLog.debug(ArmorTrimItemFix.logTag(), "注入纹饰模型",
                                "模型 id 重复，已覆盖：{}", modelId);
                    }

                    cases.add(new SelectItemModel.SwitchCase<>(
                            List.of(new ArmorTrimProperty.Data(patternId, materialData.materialId())),
                            new BlockModelWrapper.Unbaked(modelId, itemData.tintSources())));

                    modelCount++;
                }
            }

            contents.put(itemId, new ClientItem(
                    new SelectItemModel.Unbaked(
                            new SelectItemModel.UnbakedSwitch<>(new ArmorTrimProperty(), cases),
                            Optional.ofNullable(fallbackModel)),
                    ClientItem.Properties.DEFAULT));
        }

        ((LoadedClientInfosAccessor) (Object) clientInfos).xtweak$setContents(contents);

        XtweakLog.debug(ArmorTrimItemFix.logTag(), "注入纹饰模型",
                "为 {} 件物品生成 {} 个模型",
                TrimDataReloadManager.TRIMMABLE_ITEMS.size(), modelCount);
    }
}
