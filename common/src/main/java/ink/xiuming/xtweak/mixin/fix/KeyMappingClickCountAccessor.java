package ink.xiuming.xtweak.mixin.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.KeyMapping;

/**
 * <b>访问 {@code KeyMapping.clickCount} 的接口 mixin</b>（纯访问器）。
 *
 * <p>为什么需要它：{@code clickCount} 是 {@code KeyMapping} 的 <b>private int</b>
 * （intermediary {@code field_1661}）。MC-306119 的根因就是
 * {@code ToggleKeyMapping.release()} 覆写后<b>不清这个计数</b>，
 * 于是"开背包"与"起手使用物品"同帧入队。修复需要把它清零，
 * 所以用 {@code @Accessor} 开一个 setter —— 这是工程里"接口 mixin 只放纯访问器"的既有写法。</p>
 *
 * <p>注意 target 是 <b>{@code KeyMapping}</b>（父类），不是 {@code ToggleKeyMapping}：
 * 字段声明在父类上。</p>
 */
@Mixin(KeyMapping.class)
public interface KeyMappingClickCountAccessor
{
    @Accessor("clickCount")
    int xtweak$clickCount();

    @Accessor("clickCount")
    void xtweak$setClickCount(int value);
}