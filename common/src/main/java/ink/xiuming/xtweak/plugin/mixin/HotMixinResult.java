package ink.xiuming.xtweak.plugin.mixin;

import java.util.List;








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
        
        NOT_APPLICABLE,
        
        READY,
        
        PARTIAL,
        
        ALREADY_APPLIED,
        
        FAILED
    }

    public HotMixinResult
    {
        configs = configs == null ? List.of() : List.copyOf(configs);
        targets = targets == null ? List.of() : List.copyOf(targets);
        loadedTargets = loadedTargets == null ? List.of() : List.copyOf(loadedTargets);
    }

    
    public boolean usable()
    {
        return this.status == Status.READY
                || this.status == Status.PARTIAL
                || this.status == Status.ALREADY_APPLIED;
    }

    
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
