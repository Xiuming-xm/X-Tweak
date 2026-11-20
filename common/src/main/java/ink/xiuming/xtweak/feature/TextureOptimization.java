package ink.xiuming.xtweak.feature;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;

public final class TextureOptimization
{
    public static final String FEATURE_ID = "textureOptimization";

    private static final int MAX_ENTRIES = 1024;

    private static final long MAX_PIXELS = 8L * 1024L * 1024L;

    private static final ThreadLocal<Key> PENDING = new ThreadLocal<>();

    private static final LinkedHashMap<Key, Entry> CACHE = new LinkedHashMap<>(64, 0.75F, true);

    private static long cachedPixels;

    private static long hits;
    private static long misses;

    private TextureOptimization()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.TEXTURE_OPTIMIZATION.getBooleanValue();
    }

    public static NativeImage[] lookup(Identifier name, NativeImage[] images, int maxLevel,
            MipmapStrategy strategy, float alphaBias)
    {
        if (isEnabled() == false)
        {
            return null;
        }

        PENDING.remove();

        if (name == null || images == null || images.length != 1 || maxLevel <= 0 || images[0] == null)
        {
            return null;
        }

        Key key;

        try
        {
            key = Key.of(name, images[0], maxLevel, strategy, alphaBias);
        }
        catch (Throwable ignored)
        {
            return null;
        }

        PENDING.set(key);

        synchronized (CACHE)
        {
            Entry entry = CACHE.get(key);

            if (entry == null)
            {
                String diskKey = TextureDiskCache.isEligible(name.getPath()) ? key.diskKey() : null;
                NativeImage[] loaded = TextureDiskCache.tryLoad(diskKey);

                if (loaded != null)
                {
                    entry = Entry.copyOf(key, loaded);

                    for (NativeImage image : loaded)
                    {
                        if (image != null)
                        {
                            try
                            {
                                image.close();
                            }
                            catch (Throwable ignored)
                            {
                            }
                        }
                    }

                    if (entry != null)
                    {
                        CACHE.put(key, entry);
                        cachedPixels += entry.pixels;
                        trim();
                    }
                }
            }

            if (entry == null)
            {
                misses++;
                return null;
            }

            NativeImage[] result = entry.copyOut(images[0]);

            if (result == null)
            {
                CACHE.remove(key);
                trim();
                misses++;
                return null;
            }

            hits++;
            return result;
        }
    }

    public static void store(Identifier name, NativeImage[] images, int maxLevel,
            MipmapStrategy strategy, float alphaBias, NativeImage[] result)
    {
        if (isEnabled() == false)
        {
            return;
        }

        Key key = PENDING.get();
        PENDING.remove();

        if (key == null || result == null || result.length < 2)
        {
            return;
        }

        synchronized (CACHE)
        {
            if (CACHE.containsKey(key))
            {
                return;
            }

            Entry entry = Entry.copyOf(key, result);

            if (entry == null)
            {
                return;
            }

            CACHE.put(key, entry);
            cachedPixels += entry.pixels;
            trim();
        }

        TextureDiskCache.trySave(
                TextureDiskCache.isEligible(name.getPath()) ? key.diskKey() : null, result);
    }

    private static void trim()
    {
        while (CACHE.size() > MAX_ENTRIES || cachedPixels > MAX_PIXELS)
        {
            Map.Entry<Key, Entry> eldest = CACHE.entrySet().stream().findFirst().orElse(null);

            if (eldest == null)
            {
                return;
            }

            CACHE.remove(eldest.getKey());
            cachedPixels -= eldest.getValue().pixels;
            eldest.getValue().close();
        }
    }

    public static String stats()
    {
        synchronized (CACHE)
        {
            return "hits=" + hits + " misses=" + misses
                    + " entries=" + CACHE.size() + " pixels=" + cachedPixels;
        }
    }


    private static final class Key
    {
        private final int width;
        private final int height;
        private final int levels;
        private final int strategyOrdinal;
        private final int alphaBiasBits;
        private final boolean itemPrefixed;
        private final long pixelsHash;
        private final String name;
        private final int hash;

        private Key(int width, int height, int levels, int strategyOrdinal, int alphaBiasBits,
                boolean itemPrefixed, long pixelsHash, String name)
        {
            this.width = width;
            this.height = height;
            this.levels = levels;
            this.strategyOrdinal = strategyOrdinal;
            this.alphaBiasBits = alphaBiasBits;
            this.itemPrefixed = itemPrefixed;
            this.pixelsHash = pixelsHash;
            this.name = name;

            int h = width;
            h = 31 * h + height;
            h = 31 * h + levels;
            h = 31 * h + strategyOrdinal;
            h = 31 * h + alphaBiasBits;
            h = 31 * h + (itemPrefixed ? 1231 : 1237);
            h = 31 * h + (int) (pixelsHash ^ (pixelsHash >>> 32));
            this.hash = h;
        }

        static Key of(Identifier name, NativeImage base, int maxLevel, MipmapStrategy strategy, float alphaBias)
        {
            int[] pixels = base.getPixels();

            long hash = 0xCBF29CE484222325L;

            for (int pixel : pixels)
            {
                hash ^= pixel & 0xFFFFFFFFL;
                hash *= 0x100000001B3L;
            }

            int ordinal = strategy == null ? -1 : strategy.ordinal();
            boolean itemPrefixed = name.getPath().startsWith("item/");

            return new Key(base.getWidth(), base.getHeight(), maxLevel, ordinal,
                    Float.floatToIntBits(alphaBias), itemPrefixed, hash, name.toString());
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other)
            {
                return true;
            }

            if (other instanceof Key == false)
            {
                return false;
            }

            Key key = (Key) other;

            return this.hash == key.hash
                    && this.width == key.width
                    && this.height == key.height
                    && this.levels == key.levels
                    && this.strategyOrdinal == key.strategyOrdinal
                    && this.alphaBiasBits == key.alphaBiasBits
                    && this.itemPrefixed == key.itemPrefixed
                    && this.pixelsHash == key.pixelsHash;
        }

        @Override
        public int hashCode()
        {
            return this.hash;
        }

        String diskKey()
        {
            return Long.toHexString(this.pixelsHash) + "_" + this.width + "x" + this.height
                    + "_m" + this.levels + "_s" + this.strategyOrdinal
                    + "_a" + Integer.toHexString(this.alphaBiasBits);
        }

        @Override
        public String toString()
        {
            return this.name + "[" + this.width + "x" + this.height + " mip=" + this.levels + "]";
        }
    }

    private static final class Entry
    {
        private final Key key;
        private final NativeImage[] levels;
        private final long pixels;

        private Entry(Key key, NativeImage[] levels, long pixels)
        {
            this.key = key;
            this.levels = levels;
            this.pixels = pixels;
        }

        static Entry copyOf(Key key, NativeImage[] source)
        {
            NativeImage[] copies = new NativeImage[source.length];
            long pixels = 0L;

            try
            {
                for (int i = 0; i < source.length; i++)
                {
                    NativeImage image = source[i];

                    if (image == null)
                    {
                        closeAll(copies);
                        return null;
                    }

                    NativeImage copy = new NativeImage(image.getWidth(), image.getHeight(), false);
                    copy.copyFrom(image);
                    copies[i] = copy;
                    pixels += (long) image.getWidth() * (long) image.getHeight();
                }
            }
            catch (Throwable ignored)
            {
                closeAll(copies);
                return null;
            }

            return new Entry(key, copies, pixels);
        }

        NativeImage[] copyOut(NativeImage base)
        {
            if (base == null || this.levels.length < 2)
            {
                return null;
            }

            NativeImage level0 = this.levels[0];

            if (level0.getWidth() != base.getWidth() || level0.getHeight() != base.getHeight())
            {
                return null;
            }

            NativeImage[] out = new NativeImage[this.levels.length];

            try
            {
                base.copyFrom(level0);
                out[0] = base;

                for (int i = 1; i < this.levels.length; i++)
                {
                    NativeImage source = this.levels[i];
                    NativeImage copy = new NativeImage(source.getWidth(), source.getHeight(), false);
                    copy.copyFrom(source);
                    out[i] = copy;
                }
            }
            catch (Throwable ignored)
            {
                closeAll(out);
                return null;
            }

            return out;
        }

        void close()
        {
            closeAll(this.levels);
        }

        static void closeAll(NativeImage[] images)
        {
            for (NativeImage image : images)
            {
                if (image != null)
                {
                    try
                    {
                        image.close();
                    }
                    catch (Throwable ignored)
                    {
                    }
                }
            }
        }
    }
}
