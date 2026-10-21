package ink.xiuming.xtweak.feature;

import fi.dy.masa.malilib.config.ConfigManager;
import ink.xiuming.xtweak.Reference;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 模组列表滚动位置记忆（参考 模组列表记忆，<b>只保留滚动位置记忆</b>）。
 *
 * <p>按需求把常见的其它功能（工作模式、最近打开置顶、置顶/取消置顶、pin/recent 徽章）全部移除，
 * 只留下「记住模组列表的滚动位置，重新打开时恢复」。</p>
 *
 * <p><b>对照</b>：</p>
 * <ul>
 *   <li>{@code fabric/.../mixin/MixinModListWidgetRemap.java:30-36} —— 记录滚动值：
 *       {@code @Inject(method = "setScrollAmount", at = @At("HEAD"))} →
 *       {@code options().scrollAmount = amount;}（我们挂在 {@code ModListWidgetMixin} 上）</li>
 *   
 * </ul>
 *
 * <p>本类<b>不引用任何 ModMenu 类型</b>：ModMenu 侧的动作都在
 * {@code ink.xiuming.xtweak.mixin.modmenu} 的 mixin 里，它们把「滚动值」翻译成这里的方法调用。
 * 这样即使玩家没装 ModMenu，本类也只是一堆没人调用的静态方法，不会 NoClassDefFoundError 崩游戏。</p>
 */
public final class ModListScrollMemoryFeature
{
    /** {@code scrollAmount} 的「还没有记录」哨兵值（正常滚动值恒 &gt;= 0） */
    public static final double NO_SCROLL_AMOUNT = -1.0;

    /** 落盘最小间隔（毫秒）—— 避免拖动滚动条时每帧写配置文件 */
    private static final long SAVE_INTERVAL_MS = 2000L;

    private static boolean dirty = false;
    private static long lastSaveMs = 0L;

    private ModListScrollMemoryFeature()
    {
    }

    /** 总开关（模组列表滚动位置记忆）。前置缺失时 malilib 侧已保证恒为 false。 */
    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.MOD_LIST_MEMORY.getBooleanValue();
    }

    /** 记录滚动值（由 {@code ModListWidget.setScrollAmount(D)V} 的 mixin 调用）。 */
    public static void onScrollAmountChanged(double amount)
    {
        if (isEnabled() == false || amount < 0.0 || Double.isNaN(amount))
        {
            return;
        }

        // 小于半个像素的变化不记（原版拖动滚动条时每帧都会调 setScrollAmount）
        if (Math.abs(PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT.getDoubleValue() - amount) < 0.5)
        {
            return;
        }

        PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT.setDoubleValue(amount);
        dirty = true;
    }

    /** 上次记录的滚动值；从未记录过（或功能关闭）时返回 {@link #NO_SCROLL_AMOUNT}。 */
    public static double getSavedScrollAmount()
    {
        if (isEnabled() == false)
        {
            return NO_SCROLL_AMOUNT;
        }

        double amount = PersonalConfig.ModListScrollMemory.SCROLL_AMOUNT.getDoubleValue();

        return amount < 0.0 || Double.isNaN(amount) ? NO_SCROLL_AMOUNT : amount;
    }

    /**
     * 客户端 tick 钩子（由 {@code MinecraftTickMixinModMenu} 调用）。
     *
     * <p>还在 ModMenu 界面上时限频落盘（2 秒一次，避免拖动滚动条时每帧写盘）；
     * 一旦玩家离开模组列表就立刻刷一次，保证「关界面后立刻强退」也不丢数据。</p>
     */
    public static void onClientTick()
    {
        if (dirty == false)
        {
            return;
        }

        long now = System.currentTimeMillis();
        Screen screen = Minecraft.getInstance().screen;

        // 刻意用类名判断而不是 instanceof：本类在 common 子项目里编译，
        // 拿不到 ModMenu 的类型（那是可选的 modCompileOnly 依赖）
        boolean onModMenuScreen = screen != null
                && screen.getClass().getName().startsWith("com.terraformersmc.modmenu");

        if (onModMenuScreen == false || now - lastSaveMs >= SAVE_INTERVAL_MS)
        {
            flush();
        }
    }

    /**
     * 立即写盘：通知 malilib 的配置管理器「xtweak 的配置脏了」，
     * 它会转调 {@code XTweakConfigHandler#save()}（递归写出全部子设置，含本功能的内部状态）。
     */
    public static void flush()
    {
        if (dirty == false)
        {
            return;
        }

        dirty = false;
        lastSaveMs = System.currentTimeMillis();

        try
        {
            ConfigManager.getInstance().onConfigsChanged(Reference.MOD_ID);
        }
        catch (Exception e)
        {
            XtweakLog.error("模组列表滚动记忆", "写入配置", "把模组列表滚动位置写进配置文件失败（仅影响下次打开时的位置，游戏继续运行）", e);
        }
    }
}
