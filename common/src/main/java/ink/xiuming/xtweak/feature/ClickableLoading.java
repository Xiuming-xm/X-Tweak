package ink.xiuming.xtweak.feature;

import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ReloadInstance;

/**
 * <b>「加载时可交互」</b>（强制关闭加载屏幕的子项）—— 把加载遮罩提前摘掉，
 * 让主界面立刻可点，资源在后台继续重载。
 *
 * <h2>为什么要自己接手 reload 的完成回调</h2>
 *
 * <p>原版 {@code LoadingOverlay.tick()} 里做两件事：推进进度、以及<b>重载完成时调用
 * 构造函数传进来的 {@code onFinish}</b>（那个 consumer 会把新的 {@code ResourceManager} /
 * 模型 / 图集全都换上去）。一旦我们把遮罩从 {@code Minecraft} 上摘掉，
 * 它的 {@code tick} 就再也不会被调用 ⇒ <b>{@code onFinish} 永远不触发 ⇒ 资源永远不生效</b>
 * （贴图永远是空的）。</p>
 *
 * <p>所以本类接手：摘掉遮罩后每个客户端 tick 轮询 {@code ReloadInstance.isDone()}，
 * 完成后<b>恰好调用一次</b> {@code onFinish.accept(...)}，把原版那条收尾链原样走完。</p>
 *
 * <h2>安全边界</h2>
 *
 * <ul>
 *   <li>只在「开关打开 + 重载还没完成」时才摘：{@code isDone()} 已经是 true 的话什么都不做，
 *       绝不重复调用 {@code onFinish}；</li>
 *   <li>完成回调只调一次（{@link #pending} 清空后才算结束），异常走
 *       {@code Optional.of(error)} 交给原版处理（原版会显示"重载失败"那套逻辑）；</li>
 *   <li>全程 try/catch：任何一步出错只记一条 WARN，不阻断游戏；</li>
 *   <li>摘掉遮罩后如果立刻进服，靠本工程的「常见崩溃拦截」兜底
 *       （世界渲染总闸 / 缺失模型 / 实体可见性 / 粒子）—— 没加载完就不渲染，不会崩。</li>
 * </ul>
 */
public final class ClickableLoading
{
    /** 正在等的重载。 */
    private static ReloadInstance pending;

    /** 重载完成时要调用的原版回调。 */
    private static java.util.function.Consumer<Optional<Throwable>> onFinish;

    private static int done;

    private ClickableLoading()
    {
    }

    /** 开关（{@code skipLoadingScreen} 总开关 && 子项）。 */
    public static boolean isEnabled()
    {
        return SkipLoadingScreenManager.shouldDetachLoadingOverlay();
    }

    /**
     * 摘掉遮罩时调用：登记「还要等哪个重载完成、完成后调谁」。
     *
     * @return {@code true} = 可以摘掉遮罩；{@code false} = 别动（重载已经完成 / 开关关着 / 已经在等）
     */
    public static boolean begin(ReloadInstance reload,
            java.util.function.Consumer<Optional<Throwable>> finish)
    {
        if (isEnabled() == false || reload == null || finish == null)
        {
            return false;
        }

        try
        {
            if (reload.isDone())
            {
                // 已经加载完了：交给原版自己收尾，不抢。
                return false;
            }
        }
        catch (Throwable error)
        {
            return false;
        }

        pending = reload;
        onFinish = finish;
        return true;
    }

    /**
     * 每个客户端 tick 调用（<b>注意：不在世界里时也要调用</b> —— 加载遮罩正是那个时候存在的）。
     */
    public static void onClientTick()
    {
        ReloadInstance reload = pending;

        if (reload == null)
        {
            return;
        }

        try
        {
            if (reload.isDone() == false)
            {
                return;
            }
        }
        catch (Throwable error)
        {
            pending = null;
            onFinish = null;
            XtweakLog.warn("加载时可交互", "查询重载状态", "查询失败，交回原版收尾（遮罩已被摘掉）", error);
            return;
        }

        java.util.function.Consumer<Optional<Throwable>> finish = onFinish;
        pending = null;
        onFinish = null;

        try
        {
            // 先把可能的重载异常抛出来，再按原版的约定交给 onFinish。
            reload.checkExceptions();
            finish.accept(Optional.empty());
        }
        catch (Throwable error)
        {
            try
            {
                finish.accept(Optional.of(error));
            }
            catch (Throwable ignored)
            {
            }
        }

        done++;
    }

    /** 诊断：本局一共提前摘掉过几次遮罩。 */
    public static String stats()
    {
        return "detached=" + done;
    }

    /** 离开世界 / 断开时清理（重载跨世界仍然有效，这里只防脏状态）。 */
    public static void reset()
    {
        pending = null;
        onFinish = null;
    }
}