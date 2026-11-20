package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import fi.dy.masa.litematica.tool.ToolMode;
import fi.dy.masa.litematica.util.EntityUtils;
import ink.xiuming.xtweak.feature.litematica.SurvivalToolModes;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.world.entity.player.Player;

@Mixin(value = ToolMode.class, remap = false)
public abstract class LitematicaSurvivalToolModeMixin
{
    @Unique
    private static boolean xtweak$loggedActive;

    @ModifyExpressionValue(
            method = "cycle",
            at = @At(
                    value = "INVOKE",
                    target = "Lfi/dy/masa/litematica/util/EntityUtils;isCreativeMode(Lnet/minecraft/class_1657;)Z",
                    remap = false),
            require = 0)
    private static boolean xtweak$pretendCreative(boolean original)
    {
        if (SurvivalToolModes.isEnabled() == false)
        {
            return original;
        }

        xtweak$noteActive();

        return true;
    }

    @ModifyExpressionValue(
            method = "cycle",
            at = @At(
                    value = "FIELD",
                    target = "Lfi/dy/masa/litematica/tool/ToolMode;creativeOnly:Z",
                    remap = false),
            require = 0)
    private static boolean xtweak$allowAllToolModes(boolean original)
    {
        if (SurvivalToolModes.isEnabled() == false || original == false)
        {
            return original;
        }

        xtweak$noteActive();

        return false;
    }

    @Unique
    private static void xtweak$noteActive()
    {
        if (xtweak$loggedActive)
        {
            return;
        }

        xtweak$loggedActive = true;
        XtweakLog.info("生存全投影", "生效",
                "开关已打开：生存模式下 tool mode 的创造限制已放开（{}）",
                EntityUtils.class.getSimpleName());
    }
}
