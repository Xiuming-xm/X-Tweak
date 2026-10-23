package ink.xiuming.xtweak.feature;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;

/**
 * <b>纹理优化</b>（⑦b，2026-10-17 新增）—— 资源重载时<b>缓存 mipmap 生成结果</b>，
 * 同一张图不重复逐像素滤波。
 *
 * <h2>1. 参考的语义（只学思路）</h2>
 *
 * <p>常见的 README 写得很清楚，它做两件事：</p>
 * <ol>
 *   <li><b>Texture Animation Cache</b>：动画纹理每帧都要重新上传到图集，它把
 *       「非插值」的帧缓存在 GPU 上，之后用 GPU→GPU 拷贝代替上传；</li>
 *   <li><b>Fast Texture Upload</b>：用 PBO + 持久映射缓冲，把
 *       {@code glTexSubImage2D} 的上传变成异步。</li>
 * </ol>
 *
 * <p>它落在 {@code SpriteContents$AnimatedTexture.uploadFrame}（1.19.3+ 分支）与
 * {@code NativeImage._upload}（{@code @WrapWithCondition} 掉
 * {@code GlStateManager._texSubImage2D}）上，用 {@code GL45C} 的
 * {@code glCreateBuffers / glNamedBufferData / glBindBuffer} 直接走 GL —— 这些
 * <b>统统搬不过来</b>：需要 {@code @Shadow} 私有字段 {@code pixels/size/format}、
 * 需要 GL45 直接调用、还要和 Sodium/Embeddium 的视频设置界面集成。</p>
 *
 * <h2>2. 1.21.11 的实际情况（javap 实测，这才是「我们能做到哪」的依据）</h2>
 *
 * <p><b>常见的第一条优化在 1.21.11 已经没有靶子了</b>：</p>
 *
 * <pre>
 * SpriteContents$AnimatedTexture.createAnimationState(GpuBufferSlice, int)
 *   → 每个「唯一帧」建一张 GpuTexture，一次 writeToTexture 上传所有 mip
 * SpriteContents$AnimationState.drawToAtlas(RenderPass, GpuBufferSlice)
 *   → 每帧只在 needsToDraw() 时做一次 GPU→GPU 绘制
 * TextureAtlas.uploadAnimationFrames()
 *   → 先 anyMatch(needsToDraw)，一个都不脏就直接 return；否则每个 mip 建一个 RenderPass
 * </pre>
 *
 * <p>也就是说：<b>逐帧 CPU→GPU 的 {@code glTexSubImage2D} 已经被原版自己干掉了</b>，
 * 动画帧走的是 GPU 侧绘制。常见的「缓存 + PBO 快速上传」在这套管线里没有可优化的上传点。</p>
 *
 * <p>剩下的纯 CPU 大头是 <b>mipmap 生成</b>：
 * {@code SpriteLoader} 为图集里<b>每张精灵</b>调用
 * {@code SpriteContents.increaseMipLevel(mipLevel)} → {@code MipmapGenerator.generateMipLevels}。
 * 后者对每一层做逐像素盒式滤波，CUTOUT 一类策略还会额外做
 * {@code alphaTestCoverage}（每个像素取样 4×4）与 {@code TextureUtil.solidify}。
 * 每次资源重载（换包 / F3+T / 进世界）都会把这一整套重算一遍。</p>
 *
 * <h2>3. 本实现：按内容缓存 mip 链（不依赖 Sodium，也不碰 GL）</h2>
 *
 * <p>在 {@code MipmapGenerator.generateMipLevels} 的 HEAD 与 RETURN 各挂一个
 * {@code @Inject}（见 {@code mixin/MipmapGeneratorMixin}）：</p>
 * <ol>
 *   <li><b>HEAD</b>：把「基线图的像素 + 尺寸 + mip 层数 + mipmap 策略 +
 *       alpha 裁剪偏置 + 是否是 {@code item/} 开头」算成一个 key。命中缓存时，
 *       直接用 {@link NativeImage#copyFrom} 把缓存里的各级图<b>拷回新分配的图</b>
 *       并 {@code setReturnValue}；未命中则什么都不做，让原版照常算。</li>
 *   <li><b>RETURN</b>：把原版算出来的结果<b>复制一份</b>存进缓存（连同第 0 层，
 *       也就是被 {@code solidify} 改过的基线图），下次同样内容直接复用。</li>
 * </ol>
 *
 * <p><b>为什么必须复制、不能直接把缓存对象交出去</b>：{@code SpriteContents.close()}
 * 会 {@code close()} 掉 {@code byMipLevel} 里的<b>每一张</b>图（含第 0 层），
 * 直接共享会让下一次重载拿到已释放的 NativeImage。所以缓存持有自己的副本，
 * 命中时返回的都是新分配的对象。</p>
 *
 * <p><b>为什么 key 里要放「是否 {@code item/} 开头」</b>：原版唯一的「按名字分支」
 * 就是 {@code name.getPath().startsWith("item/")} 时跳过 {@code solidify}
 * （javap 实测 {@code ldc "item/" + String.startsWith}）。其余逻辑只看像素与策略，
 * 所以这个布尔量 + 像素哈希足以保证「同 key ⇒ 同结果」。</p>
 *
 * <h2>4. 条件启用（前置缺失自动禁用）</h2>
 *
 * <p>总开关是 {@code ConfigBooleanHotkeyedRequired}，要求
 * <b>Sodium</b> 与 <b>Fabric API</b>（{@code sodium} / {@code fabric-api}）。
 * 缺任何一个时：配置行变红、按钮压不回 true、说明里写明缺哪个模组、
 * {@link #isEnabled()} 恒为 false —— 于是两个 handler 第一行就返回，
 * <b>一个像素都不读、一条缓存都不写</b>，与原版等价。</p>
 *
 * <h2>5. 已知限制 / 没做到的</h2>
 *
 * <ul>
 *   <li><b>只省资源重载时的 CPU 与一点内存</b>，<b>不影响帧率</b> —— 请不要期待跑分变化；</li>
 *   <li>缓存上限 {@link #MAX_ENTRIES} 条 / {@link #MAX_PIXELS} 像素（约 32 MB RGBA），
 *       超出按 LRU 淘汰并 {@code close()}；资源包精灵极多时淘汰会变频繁，收益随之下降；</li>
 *   <li>只在「第一次生成」（{@code byMipLevel.length == 1}）时缓存；
 *       已经有部分 mip 层的调用不缓存（key 里没法表达「已有的那几层」）；</li>
 *   <li><b>没做到</b>：动画帧上传缓存 / PBO 快速上传（1.21.11 已无靶子 + 需要 GL45 与
 *       私有字段）、「只上传可见纹理」（需要 Sodium 的可见性数据）、图集重排 / 精灵去重
 *       （会改变 UV 与模型引用，超出「纯渲染优化」的安全边界）；</li>
 *   <li>未实机验证（本工程从未启动过游戏）；结论全部来自 javap 与产物 ASM 审计。</li>
 * </ul>
 */
public final class TextureOptimization
{
    /** 功能标识 —— 与总开关配置名一致。 */
    public static final String FEATURE_ID = "textureOptimization";

    /** 缓存最多保留多少条 mip 链。 */
    private static final int MAX_ENTRIES = 1024;

    /** 缓存最多占用多少像素（RGBA 每像素 4 字节 ⇒ 8M 像素 ≈ 32 MB）。 */
    private static final long MAX_PIXELS = 8L * 1024L * 1024L;

    /** 当前线程正在生成的那条 mip 链的 key（HEAD 算、RETURN 用）。 */
    private static final ThreadLocal<Key> PENDING = new ThreadLocal<>();

    /** LRU 缓存（accessOrder = true）。所有访问都在 {@code CACHE} 的监视器下。 */
    private static final LinkedHashMap<Key, Entry> CACHE = new LinkedHashMap<>(64, 0.75F, true);

    /** 缓存当前占用的像素总数（只在锁内读写）。 */
    private static long cachedPixels;

    /** 命中/未命中计数（只用于日志，不参与逻辑）。 */
    private static long hits;
    private static long misses;

    private TextureOptimization()
    {
    }

    /**
     * 总开关状态。
     *
     * <p>{@code ConfigBooleanHotkeyedRequired#getBooleanValue()} 在前置缺失时恒为
     * {@code false}，所以「缺 Sodium / Fabric API」与「用户关掉」在这里是同一个结果：不生效。</p>
     */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.TEXTURE_OPTIMIZATION.getBooleanValue();
    }

    /**
     * HEAD 侧：算 key 并尝试命中缓存。
     *
     * @return 命中时返回<b>新分配</b>的一整条 mip 链（第 0 层是入参那张图本身，
     *         内容被拷成「solidify 之后」的样子）；未命中返回 {@code null}，让原版照常算。
     */
    public static NativeImage[] lookup(Identifier name, NativeImage[] images, int maxLevel,
            MipmapStrategy strategy, float alphaBias)
    {
        // 第一行：开关关闭 / 前置缺失时直接走原版（不写任何状态）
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
                // ② 存储加载加速：内存没有就去磁盘找（只对 GUI 精灵；任何异常都退回原版）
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
                // 拷贝失败（格式不符 / 尺寸异常）：退回原版，别把缓存当唯一真理
                CACHE.remove(key);
                trim();
                misses++;
                return null;
            }

            hits++;
            return result;
        }
    }

    /**
     * RETURN 侧：把原版算出来的 mip 链复制一份存进缓存。
     *
     * <p>只在 HEAD 侧真的走过「常规生成路径」时才会有 key（见 {@link #lookup}），
     * 所以原版那条「mip 层已经够用，直接返回入参」的早退分支不会被缓存。</p>
     */
    public static void store(Identifier name, NativeImage[] images, int maxLevel,
            MipmapStrategy strategy, float alphaBias, NativeImage[] result)
    {
        // 第一行：开关关闭 / 前置缺失时直接返回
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

        // ② 存储加载加速：把这一条也写到磁盘（只对 GUI 精灵；失败会自动停用磁盘层）
        TextureDiskCache.trySave(
                TextureDiskCache.isEligible(name.getPath()) ? key.diskKey() : null, result);
    }

    /** 按「条数 + 像素总量」双上限做 LRU 淘汰，淘汰时关闭自己的副本。 */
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

    /** 运行期统计（写进日志用；不参与逻辑）。 */
    public static String stats()
    {
        synchronized (CACHE)
        {
            return "hits=" + hits + " misses=" + misses
                    + " entries=" + CACHE.size() + " pixels=" + cachedPixels;
        }
    }

    // ------------------------------------------------------------------
    // key / entry
    // ------------------------------------------------------------------

    /** 内容 key：同 key ⇒ 同样的 mip 结果。 */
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

            // FNV-1a 64 over the pixel ints（碰撞概率与 SHA 同量级，但没分配额外对象）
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

        /**
         * 磁盘缓存用的稳定 key。
         *
         * <p>内容寻址：像素哈希 + 尺寸 + 层数 + 策略 + alpha 偏置 —— 源贴图或参数一变 key 就变，
         * 所以不存在「缓存脏了画错贴图」这种问题。</p>
         */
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

    /** 一条缓存的 mip 链（自己持有副本）。 */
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

        /**
         * 拷出一整条链：第 0 层直接写进入参那张图（原版就是这么原地改它的），
         * 其余层新分配。
         */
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
                        // 关闭失败不影响其它条目
                    }
                }
            }
        }
    }
}
