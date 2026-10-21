package ink.xiuming.xtweak.mixin.modmenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import fi.dy.masa.malilib.MaLiLib;
import ink.xiuming.xtweak.feature.ModListScrollMemoryFeature;

/**
 * 模组列表滚动位置记忆 —— {@code ModListWidget} 侧：记录 / 恢复滚动位置。
 *
 * <p><b>核对基准</b>：ModMenu 17.0.1（对应 1.21.11），{@code javap -p -s} 结果：</p>
 * <pre>
 * public void setScrollAmount(double);     // 覆写 ObjectSelectionList.setScrollAmount(D)V
 * public void finalizeInit();              // ModMenu 自有
 * private java.lang.Double restoreScrollY; // ModMenu 自有字段：下次 finalizeInit 时消费的滚动值
 * </pre>
 *
 * <p><b>remap 规则</b>：整个类 {@code remap = false} —— 注入的 {@code finalizeInit} 是 ModMenu
 * 自有成员，必须按字面名解析；基类覆写 {@code setScrollAmount} 走默认的继承解析，
 * Mixin 会把它映射回 {@code method_44382}（构建产物已用 javap 验证）。</p>
 *
 * <p><b>对照</b>：</p>
 * <ul>
 *   <li>{@code MixinModListWidgetRemap.java:30-36} —— {@code setScrollAmount} HEAD 记录滚动值</li>
 *   
 * </ul>
 * <p>常见的列表重排（pin / recent 置顶）与徽章注入已按需求移除。</p>
 */
@Mixin(value = ModListWidget.class, remap = false)
public abstract class ModListWidgetMixin
{
    /** {@code ModListWidget#restoreScrollY} —— ModMenu 自己的「下次 finalizeInit 用这个滚动值」字段 */
    @Shadow
    private Double restoreScrollY;

    /** 本次界面生命周期内是否已经恢复过滚动值（ModMenu 会多次调用 finalizeInit） */
    private boolean xtweak$scrollRestored = false;

    /** 记录滚动值。 */
    @Inject(method = "setScrollAmount", at = @At("HEAD"), require = 0)
    private void xtweak$onSetScrollAmount(double amount, CallbackInfo ci)
    {
        ModListScrollMemoryFeature.onScrollAmountChanged(amount);
    }

    /**
     * 恢复滚动位置：把保存值写进 ModMenu 自己的 {@code restoreScrollY}，
     * 由紧随其后的 {@code filter()} → {@code setScrollAmount()} 消费（含 range 钳制）。
     */
    @Inject(method = "finalizeInit", at = @At("HEAD"), require = 0)
    private void xtweak$restoreScrollAmount(CallbackInfo ci)
    {
        if (this.xtweak$scrollRestored)
        {
            return;
        }

        double saved = ModListScrollMemoryFeature.getSavedScrollAmount();

        if (saved < 0.0)
        {
            return;
        }

        this.xtweak$scrollRestored = true;
        this.restoreScrollY = saved;

        // 留痕：万一 ModMenu 以后改了 finalizeInit 的消费顺序，日志里能立刻看出来
        MaLiLib.LOGGER.debug("X-Tweak: 恢复模组列表滚动位置 -> {}", saved);
    }
}
