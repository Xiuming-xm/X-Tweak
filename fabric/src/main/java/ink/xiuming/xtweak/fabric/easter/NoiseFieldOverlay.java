package ink.xiuming.xtweak.fabric.easter;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.system.MemoryStack;

import ink.xiuming.xtweak.feature.easter.GlitchState;

import static org.lwjgl.opengl.GL33.*;

/**
 * 噪域叠加层（移植自 NoiseFields 1.0.0，作者 XiaoshiTwinkling，MIT，见 docs/licenses/LICENSE_noisefields）。
 *
 * <p>原版流程：低分辨率 mask pass -> 5 次膨胀得到描边/光环 -> composite 把场景快照按噪声扭曲、
 * 叠上红色噪域。这里用裸 GL33 重写同一套 pass（不依赖新版 RenderPipeline），
 * 由 {@code GameRendererTailMixin} 在"世界 + 全部 GUI 都画完"之后调用，
 * 因此噪域一定盖在按钮、聊天、进度条之上。</p>
 *
 * <p>零开销：只有彩蛋激活且样式为「噪域」时才建目标、编译着色器、跑 7 个全屏 pass。</p>
 */
public final class NoiseFieldOverlay
{
    private static final Identifier BLOCK_NOISE = Identifier.fromNamespaceAndPath("xtweak", "textures/noise/block_noise.png");
    private static final Identifier SPARK = Identifier.fromNamespaceAndPath("xtweak", "textures/noise/spark.png");

    private static final int DILATE_PASSES = 5;
    private static final int MASK_DIVISOR = 8;
    private static final int EFFECT_DIVISOR = 4;
    private static final int SCENE_DIVISOR = 6;
    private static final float GLOW_WEIGHT_SUM = 251.53922F;
    private static final int KIND_RED = 0;
    private static final int KIND_WARP = 1;
    private static final int STATE_ACTIVE = 2;

    private static final NoiseFieldOverlay INSTANCE = new NoiseFieldOverlay();

    private int maskProgram, dilateProgram, compositeProgram, tintProgram;
    private int vao, vbo;
    private int blockNoiseTex, sparkTex;
    private int maskFbo, maskTex, ringAFbo, ringATex, ringBFbo, ringBTex, sceneFbo, sceneTex, captureFbo, outputFbo;
    private int maskWidth, maskHeight, ringWidth, ringHeight, sceneWidth, sceneHeight;
    private int targetWidth, targetHeight;
    private boolean failed, logged;

    private final float[] rects = new float[256];
    private final float[] xforms = new float[256];
    private final float[] opacities = new float[64];
    private final float[] kinds = new float[64];
    private final float[] touchSlots = new float[16];

    private NoiseFieldOverlay()
    {
    }

    public static void renderIfActive(RenderTarget main)
    {
        if (main == null || !GlitchState.isActive())
        {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }

        int width = main.width;
        int height = main.height;

        if (width <= 0 || height <= 0)
        {
            return;
        }

        // 只噪目标玩家：拿到他这一帧的屏幕包围盒；在背后/没有有效投影时这一帧直接不画。
        float[] zone = GlitchState.targetZone();

        if (zone == null)
        {
            return;
        }

        INSTANCE.draw(main, GlitchState.intensity(), GlitchState.redStrength(), width, height, zone);
    }

    private void draw(RenderTarget main, float intensity, float red, int width, int height, float[] zone)
    {
        if (failed)
        {
            return;
        }

        try
        {
            ensureResources(width, height);
        }
        catch (Throwable throwable)
        {
            failed = true;
            ink.xiuming.xtweak.feature.XtweakLog.warn("干扰彩蛋", "噪域", "初始化失败，噪域已停用: {}", throwable.toString());
            return;
        }

        StateGuard guard = new StateGuard();

        try
        {
            GlTexture color = (GlTexture) (RenderSystem.outputColorTextureOverride != null
                    ? RenderSystem.outputColorTextureOverride.texture()
                    : main.getColorTexture());

            // 1) 场景快照：把最终画面降采样到 1/6，composite 用它做"画面被噪声推动"的位移。
            glBindFramebuffer(GL_READ_FRAMEBUFFER, bindCapture(color));
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, sceneFbo);
            glBlitFramebuffer(0, 0, width, height, 0, 0, sceneWidth, sceneHeight, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            // composite 直接写主颜色附件：自己搭一个只挂颜色附件的 FBO。
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, outputFbo);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color.glId(), 0);
            glDrawBuffer(GL_COLOR_ATTACHMENT0);
            glViewport(0, 0, width, height);

            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_BLEND);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_POLYGON_OFFSET_FILL);
            glColorMask(true, true, true, true);

            // 1.5) 全屏泛红：视线越正对目标越红。画在 composite 之前，噪域颜色不会被洗掉。
            if (red > 0.001F)
            {
                drawRedTint(width, height, red);
            }

            // 2) mask pass：两个 zone（红噪域 + 扭曲画面），都限定在目标玩家的屏幕包围盒里。
            fillZones(intensity, zone);
            bindTarget(maskFbo, maskWidth, maskHeight);
            glUseProgram(maskProgram);
            bindQuad(maskProgram);
            setIdentities(maskProgram);
            bindTexture(0, blockNoiseTex);
            glUniform1i(loc(maskProgram, "Sampler0"), 0);
            glUniform2f(loc(maskProgram, "ViewSize"), maskWidth, maskHeight);
            glUniform2f(loc(maskProgram, "ScreenSize"), width, height);
            glUniform1f(loc(maskProgram, "Time"), nowSeconds());
            glUniform1i(loc(maskProgram, "ZoneCount"), 2);
            glUniform1fv(loc(maskProgram, "ZoneRect"), rects);
            glUniform1fv(loc(maskProgram, "ZoneXform"), xforms);
            glUniform1fv(loc(maskProgram, "ZoneOpacity"), opacities);
            glUniform1fv(loc(maskProgram, "ZoneKind"), kinds);
            drawQuad();

            // 3) 5 次膨胀：第一遍从 mask 长出一格描边，之后每一遍扩大光环。
            int source = maskTex;
            int sourceWidth = maskWidth;
            int sourceHeight = maskHeight;
            int targetFbo = ringAFbo;
            int targetTex = ringATex;

            glUseProgram(dilateProgram);
            bindQuad(dilateProgram);
            setIdentities(dilateProgram);

            for (int pass = 1; pass <= DILATE_PASSES; pass++)
            {
                boolean first = pass == 1;
                bindTarget(targetFbo, ringWidth, ringHeight);
                bindTexture(0, source);
                glUniform1i(loc(dilateProgram, "Sampler0"), 0);
                glUniform2f(loc(dilateProgram, "SourceSize"), sourceWidth, sourceHeight);
                glUniform2f(loc(dilateProgram, "Offset"), 1.0F / ringWidth, 1.0F / ringHeight);
                glUniform1f(loc(dilateProgram, "FirstPass"), first ? 1.0F : 0.0F);
                glUniform1f(loc(dilateProgram, "Weight"), glowWeight(pass));
                drawQuad();

                source = targetTex;
                sourceWidth = ringWidth;
                sourceHeight = ringHeight;
                targetFbo = targetFbo == ringAFbo ? ringBFbo : ringAFbo;
                targetTex = targetTex == ringATex ? ringBTex : ringATex;
            }

            // 4) composite：直接把噪域画到主颜色附件上，premultiplied 混合。
            // 这个输出 FBO 挂着主颜色纹理，绝不能 clear —— 否则 zone 以外的画面会被清成黑色。
            bindTargetPreserving(outputFbo, width, height);
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glUseProgram(compositeProgram);
            bindQuad(compositeProgram);
            setIdentities(compositeProgram);
            bindTexture(0, blockNoiseTex);
            bindTexture(1, sparkTex);
            bindTexture(2, source);
            bindTexture(3, maskTex);
            bindTexture(4, sceneTex);
            // 触屏光晕资源已删除（本移植里 TouchCount 恒为 0，永远不会采样到这两格），
            // 绑同一个噪声纹理防止采样到未定义的贴图单元。
            bindTexture(5, blockNoiseTex);
            bindTexture(6, blockNoiseTex);

            for (int unit = 0; unit < 7; unit++)
            {
                glUniform1i(loc(compositeProgram, "Sampler" + unit), unit);
            }

            glUniform2f(loc(compositeProgram, "ScreenSize"), width, height);
            glUniform2f(loc(compositeProgram, "MaskSize"), maskWidth, maskHeight);
            glUniform2f(loc(compositeProgram, "EffectSize"), ringWidth, ringHeight);
            glUniform1f(loc(compositeProgram, "Time"), nowSeconds());
            glUniform1f(loc(compositeProgram, "TouchTime"), nowSeconds());
            glUniform1i(loc(compositeProgram, "TouchCount"), 0);
            glUniform1fv(loc(compositeProgram, "TouchSlots"), touchSlots);
            drawQuad();

            if (!logged)
            {
                logged = true;
                ink.xiuming.xtweak.feature.XtweakLog.info("干扰彩蛋", "噪域", "噪域叠加层已启用（{}x{}）", width, height);
            }
        }
        finally
        {
            guard.close();
        }
    }

    /** 全屏泛红：premultiplied 混合写进主颜色附件，只做染色不做噪声。 */
    private void drawRedTint(int width, int height, float red)
    {
        bindTargetPreserving(outputFbo, width, height);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glUseProgram(tintProgram);
        bindQuad(tintProgram);
        setIdentities(tintProgram);
        glUniform2f(loc(tintProgram, "ScreenSize"), width, height);
        glUniform1f(loc(tintProgram, "RedAlpha"), Math.min(0.45F, red * 0.45F));
        drawQuad();
        glDisable(GL_BLEND);
    }

    private void fillZones(float intensity, float[] targetZone)
    {
        java.util.Arrays.fill(rects, 0.0F);
        java.util.Arrays.fill(xforms, 0.0F);
        java.util.Arrays.fill(opacities, 0.0F);
        java.util.Arrays.fill(kinds, 0.0F);
        java.util.Arrays.fill(touchSlots, 0.0F);

        // 目标玩家的屏幕包围盒：{中心X, 中心Y, 半宽, 半高}（mask 着色器里是 0..1 归一化坐标）。
        for (int zone = 0; zone < 2; zone++)
        {
            int base = zone * 4;
            rects[base] = targetZone[0];
            rects[base + 1] = targetZone[1];
            rects[base + 2] = targetZone[2];
            rects[base + 3] = targetZone[3];
            xforms[base] = 0.0F;
            xforms[base + 1] = 1.0F;
            xforms[base + 2] = 0.0F;
            xforms[base + 3] = STATE_ACTIVE;
            opacities[zone] = Math.max(0.0F, Math.min(1.0F, intensity));
            kinds[zone] = zone == KIND_WARP ? 1.0F : 0.0F;
        }
    }

    private void ensureResources(int width, int height) throws Exception
    {
        if (maskProgram == 0)
        {
            maskProgram = createProgram("noise_field.vsh", "noise_field_mask.fsh");
            dilateProgram = createProgram("noise_field.vsh", "noise_field_dilate.fsh");
            compositeProgram = createProgram("noise_field.vsh", "noise_field.fsh");
            tintProgram = createProgram("noise_field.vsh", "noise_field_tint.fsh");
            blockNoiseTex = loadTexture(BLOCK_NOISE);
            sparkTex = loadTexture(SPARK);
            createQuad();
        }

        if (targetWidth == width && targetHeight == height && maskFbo != 0)
        {
            return;
        }

        releaseTargets();
        targetWidth = width;
        targetHeight = height;
        maskWidth = Math.max(1, width / MASK_DIVISOR);
        maskHeight = Math.max(1, height / MASK_DIVISOR);
        ringWidth = Math.max(1, width / EFFECT_DIVISOR);
        ringHeight = Math.max(1, height / EFFECT_DIVISOR);
        sceneWidth = Math.max(1, width / SCENE_DIVISOR);
        sceneHeight = Math.max(1, height / SCENE_DIVISOR);

        maskTex = createTexture(maskWidth, maskHeight, GL_NEAREST);
        ringATex = createTexture(ringWidth, ringHeight, GL_LINEAR);
        ringBTex = createTexture(ringWidth, ringHeight, GL_LINEAR);
        sceneTex = createTexture(sceneWidth, sceneHeight, GL_NEAREST);
        maskFbo = createFramebuffer(maskTex);
        ringAFbo = createFramebuffer(ringATex);
        ringBFbo = createFramebuffer(ringBTex);
        sceneFbo = createFramebuffer(sceneTex);
        captureFbo = glGenFramebuffers();
        outputFbo = glGenFramebuffers();
    }

    private int bindCapture(GlTexture color)
    {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, captureFbo);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color.glId(), 0);
        glDrawBuffer(GL_COLOR_ATTACHMENT0);
        return captureFbo;
    }

    /** mask / ring / scene 这些中间目标有自己的纹理，用前必须先清空。 */
    private void bindTarget(int framebuffer, int width, int height)
    {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glViewport(0, 0, width, height);
        glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        glClear(GL_COLOR_BUFFER_BIT);
    }

    /** 输出目标挂着主颜色纹理：只绑定 + 设视口，保留已有画面（zone 外要原样不动）。 */
    private void bindTargetPreserving(int framebuffer, int width, int height)
    {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glViewport(0, 0, width, height);
    }

    private void createQuad()
    {
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        float[] positions = {-1.0F, -1.0F, 0.0F, 1.0F, -1.0F, 0.0F, -1.0F, 1.0F, 0.0F, 1.0F, 1.0F, 0.0F};
        glBufferData(GL_ARRAY_BUFFER, positions, GL_STATIC_DRAW);
        glBindVertexArray(0);
    }

    private void bindQuad(int program)
    {
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        int location = glGetAttribLocation(program, "Position");

        if (location >= 0)
        {
            glEnableVertexAttribArray(location);
            glVertexAttribPointer(location, 3, GL_FLOAT, false, 0, 0L);
        }
    }

    private void drawQuad()
    {
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }

    private void setIdentities(int program)
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            FloatBuffer identity = stack.mallocFloat(16);
            identity.put(new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}).flip();
            glUniformMatrix4fv(loc(program, "ModelViewMat"), false, identity);
            glUniformMatrix4fv(loc(program, "ProjMat"), false, identity);
        }
    }

    private static void bindTexture(int unit, int texture)
    {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glBindSampler(unit, 0);
    }

    private static int loc(int program, String name)
    {
        return glGetUniformLocation(program, name);
    }

    private static float nowSeconds()
    {
        return (Util.getMillis() % 3_600_000L) / 1000.0F;
    }

    private static float glowWeight(int pass)
    {
        return (float) (Math.pow(7.0 - pass, 2.65) / GLOW_WEIGHT_SUM);
    }

    private int createProgram(String vertex, String fragment) throws Exception
    {
        int program = glCreateProgram();

        try
        {
            for (var entry : java.util.Map.of(GL_VERTEX_SHADER, vertex, GL_FRAGMENT_SHADER, fragment).entrySet())
            {
                int shader = glCreateShader(entry.getKey());

                try (InputStream stream = getClass().getResourceAsStream("/assets/xtweak/shaders/noise/" + entry.getValue()))
                {
                    if (stream == null)
                    {
                        throw new IllegalStateException("缺少着色器 " + entry.getValue());
                    }

                    glShaderSource(shader, new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                    glCompileShader(shader);

                    if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE)
                    {
                        throw new IllegalStateException(entry.getValue() + ": " + glGetShaderInfoLog(shader));
                    }

                    glAttachShader(program, shader);
                }
                finally
                {
                    glDeleteShader(shader);
                }
            }

            glLinkProgram(program);

            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
            {
                throw new IllegalStateException(glGetProgramInfoLog(program));
            }

            return program;
        }
        catch (Exception exception)
        {
            glDeleteProgram(program);
            throw exception;
        }
    }

    private static int loadTexture(Identifier id) throws Exception
    {
        var resource = Minecraft.getInstance().getResourceManager().getResource(id)
                .orElseThrow(() -> new IllegalStateException("缺少贴图 " + id));
        BufferedImage image;

        try (InputStream stream = resource.open())
        {
            image = ImageIO.read(stream);
        }

        if (image == null)
        {
            throw new IllegalStateException("无法解析贴图 " + id);
        }

        int width = image.getWidth();
        int height = image.getHeight();
        ByteBuffer buffer = ByteBuffer.allocateDirect(width * height * 4);

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int argb = image.getRGB(x, y);
                buffer.put((byte) ((argb >> 16) & 0xFF));
                buffer.put((byte) ((argb >> 8) & 0xFF));
                buffer.put((byte) (argb & 0xFF));
                buffer.put((byte) ((argb >> 24) & 0xFF));
            }
        }

        buffer.flip();
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
        return texture;
    }

    private static int createTexture(int width, int height, int filter)
    {
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        return texture;
    }

    private static int createFramebuffer(int texture)
    {
        int framebuffer = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        glDrawBuffer(GL_COLOR_ATTACHMENT0);
        return framebuffer;
    }

    private void releaseTargets()
    {
        for (int framebuffer : new int[] {maskFbo, ringAFbo, ringBFbo, sceneFbo, captureFbo, outputFbo})
        {
            if (framebuffer != 0)
            {
                glDeleteFramebuffers(framebuffer);
            }
        }

        for (int texture : new int[] {maskTex, ringATex, ringBTex, sceneTex})
        {
            if (texture != 0)
            {
                glDeleteTextures(texture);
            }
        }

        maskFbo = ringAFbo = ringBFbo = sceneFbo = captureFbo = outputFbo = 0;
        maskTex = ringATex = ringBTex = sceneTex = 0;
    }

    /** 保存/恢复我们动过的 GL 状态，避免影响新版渲染管线的状态缓存。 */
    private static final class StateGuard implements AutoCloseable
    {
        private final MemoryStack stack = MemoryStack.stackPush();
        private final int program = glGetInteger(GL_CURRENT_PROGRAM);
        private final int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        private final int arrayBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        private final int drawFramebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        private final int readFramebuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        private final int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        private final IntBuffer viewport = stack.mallocInt(4);
        private final int[] textures = new int[7];
        private final int[] samplers = new int[7];
        private final boolean depth = glIsEnabled(GL_DEPTH_TEST);
        private final boolean blend = glIsEnabled(GL_BLEND);
        private final boolean cull = glIsEnabled(GL_CULL_FACE);
        private final boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        private final boolean polygonOffset = glIsEnabled(GL_POLYGON_OFFSET_FILL);
        private final int depthFunction = glGetInteger(GL_DEPTH_FUNC);
        private final boolean depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
        private final ByteBuffer colorMask = stack.malloc(4);
        private final int sourceRgb = glGetInteger(GL_BLEND_SRC_RGB), destinationRgb = glGetInteger(GL_BLEND_DST_RGB);
        private final int sourceAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), destinationAlpha = glGetInteger(GL_BLEND_DST_ALPHA);

        StateGuard()
        {
            glGetIntegerv(GL_VIEWPORT, viewport);
            glGetBooleanv(GL_COLOR_WRITEMASK, colorMask);

            for (int unit = 0; unit < 7; unit++)
            {
                glActiveTexture(GL_TEXTURE0 + unit);
                textures[unit] = glGetInteger(GL_TEXTURE_BINDING_2D);
                samplers[unit] = glGetInteger(GL_SAMPLER_BINDING);
            }

            glActiveTexture(activeTexture);
        }

        @Override
        public void close()
        {
            for (int unit = 0; unit < 7; unit++)
            {
                glActiveTexture(GL_TEXTURE0 + unit);
                glBindTexture(GL_TEXTURE_2D, textures[unit]);
                glBindSampler(unit, samplers[unit]);
            }

            glActiveTexture(activeTexture);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, readFramebuffer);
            glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            glDepthFunc(depthFunction);
            glDepthMask(depthMask);
            glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0, colorMask.get(2) != 0, colorMask.get(3) != 0);
            glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, arrayBuffer);
            restore(GL_DEPTH_TEST, depth);
            restore(GL_BLEND, blend);
            restore(GL_CULL_FACE, cull);
            restore(GL_SCISSOR_TEST, scissor);
            restore(GL_POLYGON_OFFSET_FILL, polygonOffset);
            stack.close();
        }

        private static void restore(int cap, boolean enabled)
        {
            if (enabled) glEnable(cap); else glDisable(cap);
        }
    }
}
