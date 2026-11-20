package ink.xiuming.xtweak.plugin.mixin;

import java.util.List;

/**
 * 热加载插件 mixin 运行期注入的结果快照（阶段 A：无 javaagent）。
 *
 * <p>核心边界：没有 {@code Instrumentation} 就无法重新织入已经加载的类，
 * 因此本能力只对"注入之后才首次加载"的目标类生效。已加载的目标类会被明确报告为
 * {@link Status#PARTIAL}，绝不假装成功。</p>
 */
public record HotMixinResult(
        Status status,
        List<String> configs,
        List<String> targets,
        List<String> loadedTargets,
        String failedStep,
        String message)
{
    public enum Status
    {
        /** jar 里没有 mixin 配置，走普通热加载通道。 */
        NOT_APPLICABLE,
        /** 配置已注册并准备完成，目标类尚未加载，之后首次加载时会织入。 */
        READY,
        /** 配置已生效，但部分目标类已加载，这部分本次会话不会生效（需重启或 javaagent）。 */
        PARTIAL,
        /** 本次会话里之前已经注入过（重复扫描 / 重新启用插件）。 */
        ALREADY_APPLIED,
        /** 注入失败，调用方必须回退为"拒绝加载"并显示原因。 */
        FAILED
    }

    public HotMixinResult
    {
        configs = configs == null ? List.of() : List.copyOf(configs);
        targets = targets == null ? List.of() : List.copyOf(targets);
        loadedTargets = loadedTargets == null ? List.of() : List.copyOf(loadedTargets);
    }

    /** 配置已经注册进 Mixin，可以按普通热加载插件继续加载。 */
    public boolean usable()
    {
        return this.status == Status.READY
                || this.status == Status.PARTIAL
                || this.status == Status.ALREADY_APPLIED;
    }

    /** 已注入但存在"不会生效"的目标类。 */
    public boolean partial()
    {
        return this.status == Status.PARTIAL;
    }

    static HotMixinResult notApplicable()
    {
        return new HotMixinResult(Status.NOT_APPLICABLE, List.of(), List.of(), List.of(), null, "");
    }

    static HotMixinResult failed(String step, String message)
    {
        return new HotMixinResult(Status.FAILED, List.of(), List.of(), List.of(), step,
                (message == null || message.isBlank()) ? "未知原因" : message);
    }

    /** 给日志 / 插件管理器显示的一行中文描述。 */
    public String describe()
    {
        switch (this.status)
        {
            case READY:
                return "mixin 已注入：" + this.configs + "，目标类 " + this.targets.size()
                        + " 个将在首次加载时织入";
            case PARTIAL:
                if (this.message != null && this.message.isBlank() == false)
                {
                    return "mixin 部分生效：" + this.message;
                }

                return "mixin 已注入，但 " + this.loadedTargets.size()
                        + " 个目标类已加载、本次会话不会生效（需重启游戏或 javaagent）：" + this.loadedTargets;
            case ALREADY_APPLIED:
                return "mixin 已在本次会话注入过：" + this.configs;
            case FAILED:
                return "mixin 注入失败[" + (this.failedStep == null ? "未知步骤" : this.failedStep) + "]：" + this.message;
            case NOT_APPLICABLE:
            default:
                return "无 mixin 配置";
        }
    }
}
