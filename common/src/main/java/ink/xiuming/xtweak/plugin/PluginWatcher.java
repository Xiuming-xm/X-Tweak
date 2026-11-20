package ink.xiuming.xtweak.plugin;

import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;

import ink.xiuming.xtweak.feature.XtweakLog;

/**
 * 热加载插件目录的实时监视。
 *
 * <p>用 java.nio WatchService 在 daemon 线程里监听 {@code config/xtweak/plugins/}，
 * 对 .jar 的 CREATE / MODIFY / DELETE 事件做 500ms 去抖，然后把变更调度到客户端线程
 * （{@link Minecraft#execute}）交给 {@link PluginManager} 处理；游戏实例不可用时就地处理。</p>
 */
final class PluginWatcher
{
    private static final String TAG = "插件";
    private static final long DEBOUNCE_MILLIS = 500L;

    private final PluginManager manager;
    private final Path directory;
    private final Set<String> pending = new LinkedHashSet<>();

    private WatchService watchService;
    private Thread thread;

    PluginWatcher(PluginManager manager, Path directory)
    {
        this.manager = manager;
        this.directory = directory;
    }

    void start()
    {
        if (this.thread != null)
        {
            return;
        }

        try
        {
            Files.createDirectories(this.directory);
            this.watchService = FileSystems.getDefault().newWatchService();
            this.directory.register(this.watchService,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY,
                    StandardWatchEventKinds.ENTRY_DELETE);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(TAG, "实时监视", "启动插件目录监视失败（拖拽导入与手动重扫仍可用）：{}",
                    String.valueOf(throwable));
            this.closeQuietly();

            return;
        }

        this.thread = new Thread(this::runLoop, "xtweak-plugin-watcher");
        this.thread.setDaemon(true);
        this.thread.start();
    }

    private void runLoop()
    {
        while (Thread.currentThread().isInterrupted() == false)
        {
            try
            {
                WatchKey key = this.watchService.poll(DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS);

                if (key != null)
                {
                    this.collect(key);
                    key.reset();
                    continue;
                }

                // 500ms 内没有新事件：说明这一轮变更已经稳定，可以统一处理。
                this.flush();
            }
            catch (InterruptedException interrupted)
            {
                Thread.currentThread().interrupt();

                return;
            }
            catch (ClosedWatchServiceException closed)
            {
                return;
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(TAG, "实时监视", "插件目录监视循环异常，已继续运行：{}", String.valueOf(throwable));
            }
        }
    }

    private void collect(WatchKey key)
    {
        for (WatchEvent<?> event : key.pollEvents())
        {
            if (event.kind() == StandardWatchEventKinds.OVERFLOW)
            {
                continue;
            }

            Object context = event.context();

            if (context instanceof Path path && path.getFileName() != null)
            {
                this.pending.add(path.getFileName().toString());
            }
        }
    }

    private void flush()
    {
        if (this.pending.isEmpty())
        {
            return;
        }

        Set<String> names = new LinkedHashSet<>(this.pending);
        this.pending.clear();
        this.dispatch(names);
    }

    private void dispatch(Set<String> names)
    {
        try
        {
            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft != null)
            {
                minecraft.execute(() -> this.handle(names));

                return;
            }
        }
        catch (Throwable ignored)
        {
        }

        this.handle(names);
    }

    private void handle(Set<String> names)
    {
        try
        {
            this.manager.onHotPluginsDirectoryChanged(names);
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(TAG, "实时监视", "处理插件目录变更失败", throwable);
        }
    }

    private void closeQuietly()
    {
        try
        {
            if (this.watchService != null)
            {
                this.watchService.close();
            }
        }
        catch (Throwable ignored)
        {
        }

        this.watchService = null;
    }
}
