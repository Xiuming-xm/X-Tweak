package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ink.xiuming.xtweak.feature.ExploitProbeGuard;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

/**
 * 「禁用漏洞反查」的<b>告示牌编辑出口</b>（2026-10-18 新增）。
 *
 * <h2>1. 目标与注入点（javap 实测 1.21.11 官方映射）</h2>
 *
 * <pre>
 * target : net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen
 *          （public abstract class，这里写成 abstract class）
 * 字段   : protected final SignBlockEntity sign;
 *          private SignText text;
 *          private final String[] messages;
 *          private final boolean isFrontText;
 * 构造   : (SignBlockEntity, boolean, boolean, Component)   ← 3 参构造 this(...) 委托到它
 *          (SignBlockEntity, boolean, boolean)               ← 两个入口最终都走 4 参
 * 构造体 : this.text = sign.getText(isFront);
 *          this.messages = IntStream.range(0, 4)
 *                  .mapToObj(i -&gt; this.text.getMessage(i, filtered))
 *                  .map(Component::getString)  → String[4]
 * removed: new ServerboundSignUpdatePacket(pos, isFront, messages[0], …, messages[3]).send()
 * </pre>
 *
 * <p>也就是说：<b>服务端下发的翻译组件在构造时就被解析成 4 个字符串，关闭界面时原样发回</b>。
 * 唯一能在不重写原版逻辑的前提下改掉回传内容的位置，就是<b>构造返回时</b>把
 * {@code messages} 里的非原版翻译键换回键名 —— 这正是本次的注入点。</p>
 *
 * <h2>2. 为什么 @Shadow 都写在本类里</h2>
 *
 * <p>{@code text} 与 {@code messages} 都<b>声明在靶类自己身上</b>（javap 实证是 private），
 * 不是从父类继承来的，所以直接 {@code @Shadow} 合法。工程硬规则「跨类 @Shadow 必崩」
 * 说的是「成员声明在父类、却在子类 mixin 里 shadow」那种情况，这里不涉及。</p>
 *
 * <p>{@code messages} 是 {@code private final String[]}：这里只 {@code @Shadow} 读数组引用、
 * 改数组元素，不重新赋值，所以 {@code @Final} 只用于声明它确实是 final 字段。</p>
 *
 * <h2>3. 关闭时与原版等价</h2>
 *
 * <p>回调只有一行，逻辑全部在 {@link ExploitProbeGuard#sanitizeSignLines}：
 * 开关关闭 / 单人游戏 / 原版键表不可用时它<b>第一行就返回</b>，{@code messages} 一个字节都不改。</p>
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenMixin
{
    /** 靶界面持有的牌子文本组件（私有字段，只读）。 */
    @Shadow
    private SignText text;

    /** 靶界面预填的四行字符串（final 数组，只改元素、不换引用）。 */
    @Shadow
    @Final
    private String[] messages;

    /**
     * 构造返回时把预填的四行文本逐行净化。
     *
     * <p>两个构造最终都进 4 参这一个（3 参构造 {@code this(sign, isFront, filtered, Component.translatable("sign.edit"))}），
     * 所以只注入这一处即可同时覆盖。</p>
     */
    @Inject(
            method = "<init>(Lnet/minecraft/world/level/block/entity/SignBlockEntity;ZZLnet/minecraft/network/chat/Component;)V",
            at = @At("RETURN"))
    private void xtweak$sanitizePrefilledSignLines(SignBlockEntity sign, boolean isFrontText, boolean filtered,
            Component title, CallbackInfo ci)
    {
        ExploitProbeGuard.sanitizeSignLines(this.messages, this.text, filtered);
    }
}
