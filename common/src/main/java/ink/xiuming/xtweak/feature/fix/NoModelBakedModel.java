package ink.xiuming.xtweak.feature.fix;

import java.util.List;

import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.util.RandomSource;

/**
 * <b>「什么都不画」的方块模型</b> —— 模型表还没建好时的降级替身。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>2026-10-23 用户实测的第三次崩溃：资源重载没跑完就进了服务器，Sodium 的区块网格
 * 构建线程去要「缺失模型」，而 {@code ModelManager} 里那个字段还是 null ⇒ NPE
 * （{@code BakedModelManager.getMissingModel(...) → this.missingModels.comp_3771()}）。
 * 注意它崩在<b>Sodium 的工作线程</b>上，所以「跳过这一帧」那种降级不够，
 * 必须给出一个<b>非 null 且能正常渲染</b>的模型。</p>
 *
 * <h2>1.21.11 的 {@code BlockStateModel}（旧映射里叫 BakedModel）只有三个成员（javap 实测）</h2>
 *
 * <pre>
 * public interface net.minecraft.client.renderer.block.model.BlockStateModel
 *   void collectParts(RandomSource, List&lt;BlockModelPart&gt;)   // 抽象：往列表里吐几何
 *   List&lt;BlockModelPart&gt; collectParts(RandomSource)          // default
 *   TextureAtlasSprite particleIcon()                        // 抽象
 * </pre>
 *
 * <p>所以我们只要实现「吐零个几何」+「粒子图标为 null」，就等于<b>这个方块这一帧不产出任何几何</b>
 * ——正是用户要的「类似没加载出来一样不渲染」。</p>
 *
 * <h2>语义边界</h2>
 *
 * <ul>
 *   <li>只在「模型表还没建好、且用户开了常见崩溃拦截」时才会被用到；模型表一就绪，
 *       {@code getMissingBlockStateModel()} 正常返回，本类不再参与。</li>
 *   <li>不写任何资源、不发包、不改世界数据；碰撞与服务端判定完全不受影响
 *       （模型只有渲染层）。</li>
 *   <li>{@link #particleIcon()} 返回 null：那个方块在被渲染之前不会有粒子去查它；
 *       万一真被查到，粒子那条链还有本工程的粒子守卫兜底。</li>
 * </ul>
 *
 * <p><b>版本脆弱性是刻意的</b>：接口成员一旦变化这里会<b>编译期报错</b>，
 * 而不是悄悄退回崩溃。</p>
 */
public final class NoModelBakedModel implements BlockStateModel
{
    /** 无状态，单例。 */
    public static final NoModelBakedModel INSTANCE = new NoModelBakedModel();

    private NoModelBakedModel()
    {
    }

    /** 故意什么都不加：这个方块这一帧不产出任何几何。 */
    @Override
    public void collectParts(RandomSource random, List<BlockModelPart> out)
    {
        // 空实现就是本类的全部意义所在。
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