package ink.xiuming.xtweak.mixin;

import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.QuickPack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

@Mixin(FilePackResources.class)
public abstract class QuickPackMixin
{
    @Shadow
    @Final
    private FilePackResources.SharedZipFileAccess zipFileAccess;

    @Shadow
    @Final
    private String prefix;

    @Unique
    private TreeSet<String> xtweak$paths;

    @Unique
    private Map<String, Set<String>> xtweak$namespaces;

    @Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
    private void xtweak$listResources(PackType type, String namespace, String directory, PackResources.ResourceOutput output, CallbackInfo ci)
    {
        if (QuickPack.enabled() == false)
        {
            return;
        }

        this.xtweak$build();
        final String base = type.getDirectory() + "/" + namespace + "/" + directory + "/";
        final FilePackResources self = (FilePackResources) (Object) this;
        boolean found = false;

        for (String path : this.xtweak$paths.subSet(base, base + Character.MAX_VALUE))
        {
            final String resourcePath = path.substring(base.length());
            final Identifier id = Identifier.fromNamespaceAndPath(namespace, resourcePath);
            final IoSupplier<InputStream> supplier = self.getResource(type, id);

            if (supplier != null)
            {
                output.accept(id, supplier);
                found = true;
            }
        }

        if (found)
        {
            ci.cancel();
        }
    }

    @Inject(method = "getNamespaces", at = @At("HEAD"), cancellable = true)
    private void xtweak$getNamespaces(PackType type, CallbackInfoReturnable<Set<String>> cir)
    {
        if (QuickPack.enabled() == false)
        {
            return;
        }

        this.xtweak$build();
        final Set<String> namespaces = this.xtweak$namespaces.get(type.getDirectory());

        if (namespaces != null)
        {
            cir.setReturnValue(namespaces);
        }
    }

    @Unique
    private void xtweak$build()
    {
        if (this.xtweak$paths != null)
        {
            return;
        }

        this.xtweak$paths = new TreeSet<>();
        this.xtweak$namespaces = new HashMap<>();
        final ZipFile zip = this.zipFileAccess.getOrCreateZipFile();

        if (zip == null)
        {
            return;
        }

        final Enumeration<? extends ZipEntry> entries = zip.entries();

        while (entries.hasMoreElements())
        {
            final ZipEntry entry = entries.nextElement();

            if (entry.isDirectory())
            {
                continue;
            }

            String name = entry.getName();

            if (this.prefix.isEmpty() == false)
            {
                if (name.startsWith(this.prefix + "/") == false)
                {
                    continue;
                }

                name = name.substring(this.prefix.length() + 1);
            }

            final String[] parts = name.split("/", 3);

            if (parts.length < 3)
            {
                continue;
            }

            this.xtweak$paths.add(name);
            this.xtweak$namespaces.computeIfAbsent(parts[0], key -> new HashSet<>()).add(parts[1]);
        }
    }
}
