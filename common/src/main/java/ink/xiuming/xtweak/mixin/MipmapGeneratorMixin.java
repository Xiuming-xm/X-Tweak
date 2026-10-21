package ink.xiuming.xtweak.mixin;

import com.mojang.blaze3d.platform.NativeImage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ink.xiuming.xtweak.feature.TextureOptimization;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;

/**
 * 纹理优化（⑦b）—— 给 {@code MipmapGenerator.generateMipLevels} 加一层内容缓存。
 *
 * <h2>1. 靶子（javap -p -c，1.21.11 官方映射）</h2>
 *
 * <pre>
 * public class net.minecraft.client.renderer.texture.MipmapGenerator
 *   public static NativeImage[] generateMipLevels(Identifier name, NativeImage[] byMipLevel,
 *                                                 int maxLevel, MipmapStrategy strategy, float alphaCutoffBias)
 * </pre>
 *
 * <p>唯一调用方是 {@code SpriteContents.increaseMipLevel(int)}（javap 实测
 * {@code invokevirtual SpriteContents.increaseMipLevel:(I)V} 只出现一次），
 * 而 {@code increaseMipLevel} 由 {@code SpriteLoader} 在拼接图集时对<b>每张精灵</b>调用一次。
 * 方法体的关键结构（偏移）：</p>
 *
 * <pre>
 *   0   strategy == AUTO ? (hasTransparentPixel(byMipLevel[0]) ? CUTOUT : MEAN) : strategy
 *  26   byMipLevel.length == 1 && !name.getPath().startsWith("item/") 时
 *         CUTOUT/STRICT_CUTOUT → TextureUtil.solidify(byMipLevel[0])   ← 原地改基线图
 *         DARK_CUTOUT        → TextureUtil.fillEmptyAreasWithDarkColor(byMipLevel[0])
 *  80   maxLevel+1 <= byMipLevel.length → 直接 return byMipLevel（不做事）
 *  90   逐层 new NativeImage(w>>i, h>>i) 做盒式滤波（CUTOUT 类还加 alphaTestCoverage）
 * </pre>
 *
 * <p>所以「按名字分支」只有 {@code item/} 这一条，其余全部由像素与参数决定 ——
 * {@link TextureOptimization} 的 key 正是按这个事实构造的。</p>
 *
 * <h2>2. 为什么是 HEAD + RETURN 两个 {@code @Inject}</h2>
 *
 * <p>缓存要「先查后存」：HEAD 命中就直接 {@code setReturnValue}（原版那一整段逐像素
 * 滤波被跳过）；未命中让原版照算，再在 RETURN 把结果复制一份留档。
 * 命中时 {@code setReturnValue} 会让方法立即返回，<b>RETURN 处的注入不会触发</b>，
 * 所以不会出现「自己覆盖自己」的循环。</p>
 *
 * <p>{@code HEAD} 算出的 key 通过 {@link TextureOptimization} 内部的
 * {@code ThreadLocal} 传给同一线程的 RETURN —— 图集拼接是
 * {@code CompletableFuture.supplyAsync} 多线程并行的，不能用普通静态字段。</p>
 *
 * <h2>3. 关闭 / 前置缺失时等价</h2>
 *
 * <p>两个 handler 的第一行都是 {@code TextureOptimization.isEnabled() == false → return}；
 * {@code lookup} 里再兜一次（第一行）。总开关是
 * {@code ConfigBooleanHotkeyedRequired}，缺 Sodium / Fabric API 时
 * {@code getBooleanValue()} 恒为 false。此时：不读 {@code getPixels()}、
 * 不分配 NativeImage、不写缓存 —— 与原版等价。</p>
 *
 * <h2>4. 新增 mixin 的注册</h2>
 *
 * <p>本类在 {@code fabric/src/main/resources/xtweak-common.mixins.json} 的
 * {@code client} 数组末尾注册。目标类此前没有本工程的 mixin。</p>
 */
@Mixin(MipmapGenerator.class)
public abstract class MipmapGeneratorMixin
{
    /** 静态目标 ⇒ 静态 handler；参数表与目标方法逐一对应，最后多一个 {@code CallbackInfoReturnable}。 */
    @Inject(method = "generateMipLevels", at = @At("HEAD"), cancellable = true)
    private static void xtweak$lookupMipmaps(Identifier name, NativeImage[] byMipLevel, int maxLevel,
            MipmapStrategy strategy, float alphaCutoffBias, CallbackInfoReturnable<NativeImage[]> cir)
    {
        if (TextureOptimization.isEnabled() == false)
        {
            return;
        }

        NativeImage[] cached = TextureOptimization.lookup(name, byMipLevel, maxLevel, strategy, alphaCutoffBias);

        if (cached != null)
        {
            cir.setReturnValue(cached);
        }
    }

    /** RETURN 侧：把原版算出来的结果留一份（复制），供下次同样内容复用。 */
    @Inject(method = "generateMipLevels", at = @At("RETURN"))
    private static void xtweak$storeMipmaps(Identifier name, NativeImage[] byMipLevel, int maxLevel,
            MipmapStrategy strategy, float alphaCutoffBias, CallbackInfoReturnable<NativeImage[]> cir)
    {
        if (TextureOptimization.isEnabled() == false)
        {
            return;
        }

        TextureOptimization.store(name, byMipLevel, maxLevel, strategy, alphaCutoffBias, cir.getReturnValue());
    }
}
