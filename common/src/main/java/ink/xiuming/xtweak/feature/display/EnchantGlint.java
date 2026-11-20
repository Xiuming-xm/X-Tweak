package ink.xiuming.xtweak.feature.display;

import java.io.InputStream;
import java.util.Optional;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.ConfigGate;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.XtweakLog;

public final class EnchantGlint
{
    private static final String FEATURE_ID = "enchantGlint";
    private static final String LOG_TAG = "附魔光效修改";

    private static final Identifier GLINT_ITEM =
            Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png");

    private static final Identifier GLINT_ARMOR =
            Identifier.withDefaultNamespace("textures/misc/enchanted_glint_armor.png");

    private static final long RAINBOW_INTERVAL_MS = 50L;

    private static final float RAINBOW_CYCLES_PER_SECOND_AT_MAX = 0.5F;

    private static final float RAINBOW_SATURATION = 0.72F;

    private static final float HUE_SPAN_X = 0.30F;
    private static final float HUE_SPAN_Y = 0.22F;

    private static final java.util.Map<Identifier, GlintTexture> TEXTURES =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.util.Set<Identifier> FAILED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static String loggedSignature;

    private static volatile boolean reloadPending;

    private EnchantGlint()
    {
    }

    public static boolean isEnabled()
    {
        if (ConfigGate.isConfigReady() == false)
        {
            return false;
        }

        return XTweakConfigs.Features.ENCHANT_GLINT.getBooleanValue();
    }

    public static AbstractTexture overrideTexture(Identifier id)
    {
        if (isEnabled() == false)
        {
            return null;
        }

        if (GLINT_ITEM.equals(id) == false && GLINT_ARMOR.equals(id) == false)
        {
            return null;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.isSameThread() == false)
        {
            return null;
        }

        return FeatureGuard.call(FEATURE_ID, "重新着色附魔光效", () -> textureFor(id), null);
    }

    private static AbstractTexture textureFor(Identifier id)
    {
        if (reloadPending)
        {
            discardCache();
        }

        if (FAILED.contains(id))
        {
            return null;
        }

        GlintTexture glint = TEXTURES.get(id);

        if (glint == null)
        {
            glint = GlintTexture.load(id);

            if (glint == null)
            {
                FAILED.add(id);
                return null;
            }

            TEXTURES.put(id, glint);
        }

        glint.refreshIfNeeded();
        return glint.texture();
    }

    public static void onResourceReload()
    {
        reloadPending = true;

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null)
        {
            minecraft.execute(EnchantGlint::discardCacheOnRenderThread);
        }
    }

    private static void discardCacheOnRenderThread()
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft != null && minecraft.isSameThread())
        {
            discardCache();
        }
    }

    private static synchronized void discardCache()
    {
        if (reloadPending == false)
        {
            return;
        }

        reloadPending = false;

        for (GlintTexture glint : TEXTURES.values())
        {
            glint.close();
        }

        TEXTURES.clear();
        FAILED.clear();
        loggedSignature = null;
    }

    private static final class GlintTexture
    {
        private final int[] luminance;

        private final int width;
        private final int height;

        private final NativeImage output;

        private final DynamicTexture texture;

        private int lastArgb = Integer.MIN_VALUE;
        private boolean lastRainbow;
        private int lastSpeed = Integer.MIN_VALUE;
        private long lastUpdateMs;

        private GlintTexture(NativeImage source)
        {
            this.width = source.getWidth();
            this.height = source.getHeight();
            int[] raw = new int[this.width * this.height];

            for (int y = 0; y < this.height; y++)
            {
                for (int x = 0; x < this.width; x++)
                {
                    int argb = source.getPixel(x, y);
                    int r = (argb >>> 16) & 0xFF;
                    int g = (argb >>> 8) & 0xFF;
                    int b = argb & 0xFF;

                    raw[y * this.width + x] = Math.max(r, Math.max(g, b));
                }
            }

            source.close();

            this.luminance = blurSeamless(raw, this.width, this.height);

            this.output = new NativeImage(this.width, this.height, false);
            this.texture = new DynamicTexture(() -> "xtweak enchant glint", this.output);
            this.texture.upload();
        }

        private static int[] blurSeamless(int[] src, int width, int height)
        {
            int[] out = new int[src.length];

            for (int y = 0; y < height; y++)
            {
                int up = ((y - 1 + height) % height) * width;
                int mid = y * width;
                int down = ((y + 1) % height) * width;

                for (int x = 0; x < width; x++)
                {
                    int left = (x - 1 + width) % width;
                    int right = (x + 1) % width;

                    int sum = src[up + left] + 2 * src[up + x] + src[up + right]
                            + 2 * src[mid + left] + 4 * src[mid + x] + 2 * src[mid + right]
                            + src[down + left] + 2 * src[down + x] + src[down + right];

                    out[mid + x] = sum / 16;
                }
            }

            return out;
        }

        private static GlintTexture load(Identifier id)
        {
            try
            {
                Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(id);

                if (resource.isEmpty())
                {
                    XtweakLog.warn(LOG_TAG, "读取原图",
                            "找不到原版光效贴图 {}，本功能对该贴图不生效（走原版）", id);
                    return null;
                }

                try (InputStream stream = resource.get().open())
                {
                    return new GlintTexture(NativeImage.read(stream));
                }
            }
            catch (Throwable throwable)
            {
                XtweakLog.warn(LOG_TAG, "读取原图",
                        "读取 {} 失败，本功能对该贴图不生效：{}",
                        id, XtweakLog.sanitize(String.valueOf(throwable)));
                return null;
            }
        }

        private AbstractTexture texture()
        {
            return this.texture;
        }

        private void close()
        {
            try
            {
                this.texture.close();
            }
            catch (Throwable ignored)
            {
            }
        }

        private void refreshIfNeeded()
        {
            int argb = PersonalConfig.EnchantGlint.COLOR.getIntegerValue();
            boolean rainbow = PersonalConfig.EnchantGlint.currentMode()
                    == ink.xiuming.xtweak.config.ConfigEnums.GlintMode.RAINBOW;
            int speed = PersonalConfig.EnchantGlint.RAINBOW_SPEED.getIntegerValue();
            long now = System.currentTimeMillis();

            boolean dirty = argb != this.lastArgb
                    || rainbow != this.lastRainbow
                    || speed != this.lastSpeed;

            if (rainbow)
            {
                if (dirty == false && now - this.lastUpdateMs < RAINBOW_INTERVAL_MS)
                {
                    return;
                }
            }
            else if (dirty == false)
            {
                return;
            }

            this.lastArgb = argb;
            this.lastRainbow = rainbow;
            this.lastSpeed = speed;
            this.lastUpdateMs = now;

            if (rainbow)
            {
                this.paintRainbow(speed, now);
            }
            else
            {
                this.paintFixed(argb);
            }

            this.texture.upload();
            noteActive(argb, rainbow, speed);
        }

        private void paintFixed(int argb)
        {
            int intensity = (argb >>> 24) & 0xFF;
            int red = (argb >>> 16) & 0xFF;
            int green = (argb >>> 8) & 0xFF;
            int blue = argb & 0xFF;

            NativeImage pixels = this.output;

            for (int y = 0; y < this.height; y++)
            {
                for (int x = 0; x < this.width; x++)
                {
                    int lum = this.luminance[y * this.width + x];
                    int scaled = lum * intensity / 0xFF;

                    int r = red * scaled / 0xFF;
                    int g = green * scaled / 0xFF;
                    int b = blue * scaled / 0xFF;

                    pixels.setPixel(x, y, (0xFF << 24) | (r << 16) | (g << 8) | b);
                }
            }
        }

        private void paintRainbow(int speed, long nowMs)
        {
            NativeImage pixels = this.output;

            float cyclesPerSecond = RAINBOW_CYCLES_PER_SECOND_AT_MAX * Mth.clamp(speed, 1, 100) / 100.0F;
            float timePhase = (nowMs % 1_000_000L) / 1000.0F * cyclesPerSecond;

            float[] sinX = new float[this.width];
            float[] sinY = new float[this.height];

            for (int x = 0; x < this.width; x++)
            {
                sinX[x] = (float) Math.sin(2.0 * Math.PI * x / this.width);
            }

            for (int y = 0; y < this.height; y++)
            {
                sinY[y] = (float) Math.sin(2.0 * Math.PI * y / this.height);
            }

            for (int y = 0; y < this.height; y++)
            {
                for (int x = 0; x < this.width; x++)
                {
                    int lum = this.luminance[y * this.width + x];

                    if (lum == 0)
                    {
                        pixels.setPixel(x, y, 0);
                        continue;
                    }

                    float hue = timePhase + HUE_SPAN_X * sinX[x] + HUE_SPAN_Y * sinY[y];
                    hue -= (float) Math.floor(hue);

                    int rgb = hsvToRgb(hue, RAINBOW_SATURATION, lum / 255.0F);

                    pixels.setPixel(x, y, (0xFF << 24) | rgb);
                }
            }
        }
    }

    private static void noteActive(int argb, boolean rainbow, int speed)
    {
        String signature = rainbow ? "rainbow:" + speed : String.format("fixed:%08X", argb);

        if (signature.equals(loggedSignature))
        {
            return;
        }

        loggedSignature = signature;

        if (rainbow)
        {
            XtweakLog.info(LOG_TAG, "生效", "附魔光效改为彩虹渐变（速度 {}）", speed);
        }
        else
        {
            XtweakLog.info(LOG_TAG, "生效", "附魔光效改为固定颜色 {}", String.format("#%08X", argb));
        }
    }

    private static int hsvToRgb(float hue, float saturation, float value)
    {
        float h = (hue % 1.0F) * 6.0F;
        int sector = (int) h;
        float fraction = h - sector;
        float p = value * (1.0F - saturation);
        float q = value * (1.0F - saturation * fraction);
        float t = value * (1.0F - saturation * (1.0F - fraction));

        float r;
        float g;
        float b;

        switch (sector % 6)
        {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }

        return (clampChannel(r) << 16) | (clampChannel(g) << 8) | clampChannel(b);
    }

    private static int clampChannel(float value)
    {
        int channel = Math.round(value * 255.0F);
        return Mth.clamp(channel, 0, 255);
    }
}
