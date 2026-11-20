package ink.xiuming.xtweak.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.Resource;

import ink.xiuming.xtweak.feature.AxolotlIconVariantsModel;

@Mixin(FallbackResourceManager.class)
public abstract class AxolotlIconVariantsDefinitionMixin
{
    @Shadow
    private PackType type;

    @Shadow
    private String namespace;

    @ModifyReturnValue(method = "listResources(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;",
            at = @At("RETURN"))
    private Map<Identifier, Resource> xtweak$mergeAxolotlBucketItemDefinition(
            Map<Identifier, Resource> original)
    {
        if (this.type != PackType.CLIENT_RESOURCES)
        {
            return original;
        }

        if (AxolotlIconVariantsModel.isClientResources(this.namespace) == false)
        {
            return original;
        }

        if (original == null || original.containsKey(AxolotlIconVariantsModel.ITEM_DEFINITION) == false)
        {
            return original;
        }

        Map<Identifier, Resource> merged = AxolotlIconVariantsModel.merge(original);

        return merged != null ? merged : original;
    }
}
