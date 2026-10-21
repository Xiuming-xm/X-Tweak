package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.GuiConfigsBase;
import ink.xiuming.xtweak.feature.MalilibScrollMemoryFeature;

/**
 * malilib 配置界面滚动位置记忆 —— <b>界面侧</b>：开一次会话、收一次会话。
 *
 * <p><b>目标类身份（javap 实测）</b>：{@code GuiConfigsBase} 是
 * <b>{@code abstract class}</b>（不是 interface），
 * {@code extends GuiListBase<ConfigOptionWrapper, WidgetConfigOption, WidgetListConfigOptions>}，
 * 所以本 mixin 写成 {@code abstract class}。目标类在 malilib 里，
 * <b>必须 {@code remap = false}</b>（否则 Loom 会去 Mojang 映射里找
 * {@code fi/dy//malilib/...}，构建期就崩）。</p>
 *
 * <p><b>注入点（javap -p -c 核对）</b>：</p>
 * <pre>
 * fi.dy..malilib.gui.GuiConfigsBase:
 *   public void initGui();   // 0: invokespecial GuiListBase.initGui:()V
 *                            // 4: invokevirtual buildConfigSwitcher:()V
 *                            // 8: return            ← 类里只有这 1 个 initGui，占位唯一
 *   public void removed();   // 0: getListWidget()  → 4: ifnonnull 8 / 7: return
 *                            // 8..45: wereConfigsModified() → applyPendingModifications() → onSettingsChanged()
 *                            // 注意：<b>没有</b> invokespecial GuiListBase.removed:()V（不调 super）
 *                            //       —— 所以 WidgetListBase.removed() 对配置界面根本不会被调用，
 *                            //          这一枪必须打在 GuiConfigsBase.removed() 上
 * </pre>
 *
 * <p><b>为什么 HEAD 而不是 TAIL</b>：{@code initGui()} 的 HEAD 处「旧列表控件」还在
 * （malilib 的 {@code getListWidget()} 是惰性创建，只在字段为 null 时才真的新建），
 * 此刻提交上一页/上一个界面的滚动位置才对得上号；而恢复动作要等列表重建完，
 * 所以放在 {@code WidgetListBase.refreshEntries()} 的 RETURN（见
 * {@link ConfigScrollMemoryListMixin}）。</p>
 *
 * <p><b>调用顺序保证</b>：{@code Minecraft#setScreen} 的字节码是
 * 「旧界面 {@code Screen.removed()}（偏移 27..41）→ 赋值 this.screen（158）→
 * 新界面 {@code Screen.init(w,h)}（177..206）」，而 {@code Screen.init(int,int)} 是 final，
 * 只在 {@code initialized == false} 时转调 {@code init()}（malilib 的 {@code GuiBase.init()}
 * 再转调 {@code initGui()}）—— 即「removed 在前、initGui 在后」。</p>
 *
 * <p><b>{@code require = 0} 的取舍</b>：malilib 每次大版本更新都可能挪动/重命名这几个方法。
 * 这里刻意全部用 {@code require = 0} —— 万一以后 {@code initGui()V} 或 {@code removed()V}
 * 找不到了，Mixin 只在日志里报一条 warning 并跳过，<b>不会让游戏起不来</b>；
 * 代价是「滚动记忆静默失效」，需要靠日志排查（这也是为何本类把注入点写进注释里）。</p>
 */
@Mixin(value = GuiConfigsBase.class, remap = false)
public abstract class ConfigScrollMemoryScreenMixin
{
    /** 界面开始（重建列表之前）：收尾上一个会话、开新会话、置「待恢复」。 */
    @Inject(method = "initGui()V", at = @At("HEAD"), require = 0)
    private void xtweak$onInitGui(CallbackInfo ci)
    {
        MalilibScrollMemoryFeature.onScreenInit(this, this.getClass().getName());
    }

    /** 界面关闭：提交 + 立刻落盘（MC 的 setScreen 一定会走到这里，malilib 不调 super 也不影响）。 */
    @Inject(method = "removed()V", at = @At("HEAD"), require = 0)
    private void xtweak$onRemoved(CallbackInfo ci)
    {
        MalilibScrollMemoryFeature.onScreenRemoved(this);
    }
}
