package ink.xiuming.xtweak.feature.opt;

import java.util.concurrent.TimeoutException;

import ink.xiuming.xtweak.config.XTweakConfigs;

/**
 * <b>禁用连接超时</b>。
 *
 * <h2>原版行为</h2>
 *
 * <p>客户端与服务端之间的 Netty 连接有读超时（{@code ReadTimeoutHandler}）。超时后
 * 异常会冒到 {@code Connection.exceptionCaught}，原版在那里把连接判定为断开。加载超大投影、
 * 服务端卡顿或网络抖动时，这个超时会先于服务端恢复触发，表现为「莫名其妙退到标题界面」。</p>
 *
 * <h2>本实现</h2>
 *
 * <p>只拦截一种异常：{@link TimeoutException}。其它 IO / 解码错误照旧交给原版处理，
 * 所以这不是「所有网络错误都吞掉」，而是「别因为对面一时没说话就断开」。
 * 开关关闭时 {@link #shouldIgnore} 恒为 false，原版行为不变。</p>
 */
public final class ConnectionTimeoutGuard
{
    private ConnectionTimeoutGuard()
    {
    }

    /** 这个异常是不是「应该被忽略的读超时」。 */
    public static boolean shouldIgnore(Throwable cause)
    {
        return cause instanceof TimeoutException
                && XTweakConfigs.Features.DISABLE_CONNECTION_TIMEOUT.getBooleanValue();
    }
}
