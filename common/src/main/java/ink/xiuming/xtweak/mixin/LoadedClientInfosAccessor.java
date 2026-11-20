package ink.xiuming.xtweak.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.item.ClientItem;
import net.minecraft.client.resources.model.ClientItemInfoLoader;
import net.minecraft.resources.Identifier;

@Mixin(ClientItemInfoLoader.LoadedClientInfos.class)
public interface LoadedClientInfosAccessor
{
    @Mutable
    @Accessor("contents")
    void xtweak$setContents(Map<Identifier, ClientItem> contents);
}
