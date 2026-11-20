package ink.xiuming.xtweak.feature.display;

import java.util.Locale;

import com.mojang.blaze3d.vertex.PoseStack;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.FeatureGuard;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.phys.Vec3;

public final class TntTimer
{
    private static final String FEATURE_ID = "tntTimer";
    private static final String LOG_TAG = "TNT爆炸时长显示";

    private static final float SECONDS_PER_TICK = 1.0F / 20.0F;

    private static final double TEXT_HEIGHT = 1.5D;

    private static boolean loggedActive;

    private TntTimer()
    {
    }

    public static boolean isEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.TNT_TIMER.getBooleanValue();
    }

    public static void submit(TntRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, CameraRenderState camera)
    {
        if (isEnabled() == false || state == null || poseStack == null || collector == null || camera == null)
        {
            return;
        }

        if (state.fuseRemainingInTicks < 0.0F)
        {
            return;
        }

        FeatureGuard.run(FEATURE_ID, "提交倒计时文字", () ->
        {
            int argb = PersonalConfig.TntTimer.COLOR.getIntegerValue();
            int alpha = (argb >>> 24) & 0xFF;

            if (alpha == 0)
            {
                return;
            }

            int rgb = argb & 0xFFFFFF;

            if (alpha < 0xFF)
            {
                int r = ((rgb >>> 16) & 0xFF) * alpha / 0xFF;
                int g = ((rgb >>> 8) & 0xFF) * alpha / 0xFF;
                int b = (rgb & 0xFF) * alpha / 0xFF;
                rgb = (r << 16) | (g << 8) | b;
            }

            float seconds = Math.max(0.0F, state.fuseRemainingInTicks) * SECONDS_PER_TICK;
            Component text = Component.literal(String.format(Locale.ROOT, "%.1fs", seconds))
                    .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb)));

            collector.submitNameTag(poseStack, new Vec3(0.0D, TEXT_HEIGHT, 0.0D), 0, text,
                    true, state.lightCoords, state.distanceToCameraSq, camera);

            if (loggedActive == false)
            {
                loggedActive = true;
                ink.xiuming.xtweak.feature.XtweakLog.info(LOG_TAG, "生效",
                        "已在点燃的 TNT 上方显示剩余引信秒数（颜色 #{}）",
                        String.format("%08X", argb));
            }
        });
    }
}
