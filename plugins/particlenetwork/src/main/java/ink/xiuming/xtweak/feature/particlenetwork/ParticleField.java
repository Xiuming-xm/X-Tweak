package ink.xiuming.xtweak.feature.particlenetwork;

import java.util.Random;

import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;

/**
 * 单个配置界面的粒子网络状态。
 *
 * <p>性能约束：所有粒子数据放在基本类型数组里，只在数量 / 尺寸变化时分配；
 * 每帧没有对象分配、没有集合遍历、没有 Boxing；距离比较用平方，避免每对粒子开方。</p>
 */
final class ParticleField
{
    private static final int MAX_LINES = 260;
    private static final int MAX_MOUSE_LINES = 96;
    private static final float MARGIN = 5.0F;
    private static final float TWO_PI = (float) (Math.PI * 2.0D);

    private final Random random = new Random();

    private float[] px = new float[0];
    private float[] py = new float[0];
    private float[] angles = new float[0];
    private float[] speedScale = new float[0];
    private float[] activation = new float[0];

    private int count;
    private int width = -1;
    private int height = -1;
    private long lastFrameNanos;

    void render(GuiGraphics graphics, int screenWidth, int screenHeight, int mouseX, int mouseY,
            int density, double speed, int linkDistance, int mouseRadius, int opacityPercent,
            int lineColor, int particleColor, boolean mouseInfluence)
    {
        int desired = Math.max(10, density);

        if (this.width != screenWidth || this.height != screenHeight)
        {
            this.width = screenWidth;
            this.height = screenHeight;
            this.reshape(desired, true);
        }
        else
        {
            this.reshape(desired, false);
        }

        long now = System.nanoTime();
        float dt = this.lastFrameNanos == 0L ? 0.016F : (now - this.lastFrameNanos) / 1_000_000_000.0F;
        this.lastFrameNanos = now;
        dt = Math.max(0.001F, Math.min(dt, 0.08F));

        float pxSpeed = (float) Math.max(0.0D, speed);
        float link = Math.max(1.0F, linkDistance);
        float linkSq = link * link;
        float radius = Math.max(0.0F, mouseRadius);
        float radiusSq = radius * radius;
        boolean influence = mouseInfluence && radius > 0.0F;

        for (int i = 0; i < this.count; i++)
        {
            float angle = this.angles[i] + (this.random.nextFloat() - 0.5F) * 1.8F * dt;

            if (angle > Math.PI)
            {
                angle -= TWO_PI;
            }
            else if (angle < -Math.PI)
            {
                angle += TWO_PI;
            }

            this.angles[i] = angle;

            float step = pxSpeed * this.speedScale[i] * dt;
            float x = this.px[i] + (float) Math.cos(angle) * step;
            float y = this.py[i] + (float) Math.sin(angle) * step;

            if (x < MARGIN)
            {
                x = MARGIN;
                this.angles[i] = (float) Math.PI - angle;
            }
            else if (x > this.width - MARGIN)
            {
                x = this.width - MARGIN;
                this.angles[i] = (float) Math.PI - angle;
            }

            if (y < MARGIN)
            {
                y = MARGIN;
                this.angles[i] = -this.angles[i];
            }
            else if (y > this.height - MARGIN)
            {
                y = this.height - MARGIN;
                this.angles[i] = -this.angles[i];
            }

            this.px[i] = x;
            this.py[i] = y;

            float target = 0.0F;

            if (influence)
            {
                float dx = x - mouseX;
                float dy = y - mouseY;
                float distanceSq = dx * dx + dy * dy;

                if (distanceSq <= radiusSq)
                {
                    float distance = (float) Math.sqrt(distanceSq);
                    target = 1.0F - 0.55F * (distance / radius);
                }
            }

            this.activation[i] += (target - this.activation[i]) * Math.min(1.0F, dt * 9.0F);

            if (this.activation[i] < 0.001F)
            {
                this.activation[i] = 0.0F;
            }
        }

        int lineBaseAlpha = Math.max(0, Math.min(100, opacityPercent)) * 255 / 100;
        int lineRgb = lineColor & 0x00FFFFFF;
        int drawn = 0;

        for (int i = 0; i < this.count && drawn < MAX_LINES; i++)
        {
            for (int j = i + 1; j < this.count && drawn < MAX_LINES; j++)
            {
                float dx = this.px[j] - this.px[i];
                float dy = this.py[j] - this.py[i];
                float distanceSq = dx * dx + dy * dy;

                if (distanceSq > linkSq)
                {
                    continue;
                }

                float distance = (float) Math.sqrt(distanceSq);

                if (distanceSq <= 1.0F)
                {
                    continue;
                }

                float fade = 1.0F - distance / link;

                if (fade <= 0.02F)
                {
                    continue;
                }

                float act = (this.activation[i] + this.activation[j]) * 0.5F;
                int alpha = (int) (lineBaseAlpha * fade * (0.35F + 0.9F * act));

                if (alpha < 2)
                {
                    continue;
                }

                drawLine(graphics, this.px[i], this.py[i], this.px[j], this.py[j],
                        (Math.min(alpha, 255) << 24) | lineRgb);
                drawn++;
            }
        }

        if (influence)
        {
            // 鼠标附近被激活的粒子「彼此」连线（不是连到鼠标），激活越强线越亮。
            // 半径内都算“附近”：连线距离取 最大连线距离 与 鼠标半径 的较大者，避免激活区被截断。
            float mouseLink = Math.max(link, radius);
            float mouseLinkSq = mouseLink * mouseLink;
            int mouseLines = 0;

            for (int i = 0; i < this.count && mouseLines < MAX_MOUSE_LINES; i++)
            {
                float actI = this.activation[i];

                if (actI < 0.08F)
                {
                    continue;
                }

                for (int j = i + 1; j < this.count && mouseLines < MAX_MOUSE_LINES; j++)
                {
                    float actJ = this.activation[j];

                    if (actJ < 0.08F)
                    {
                        continue;
                    }

                    float dx = this.px[j] - this.px[i];
                    float dy = this.py[j] - this.py[i];
                    float distanceSq = dx * dx + dy * dy;

                    if (distanceSq > mouseLinkSq)
                    {
                        continue;
                    }

                    float distance = (float) Math.sqrt(distanceSq);

                    if (distanceSq <= 1.0F)
                    {
                        continue;
                    }

                    float fade = 1.0F - distance / mouseLink;

                    if (fade <= 0.02F)
                    {
                        continue;
                    }

                    float act = Math.min(1.0F, (actI + actJ) * 0.5F);
                    int alpha = (int) (lineBaseAlpha * fade * (0.5F + 1.2F * act));

                    if (alpha < 2)
                    {
                        continue;
                    }

                    drawLine(graphics, this.px[i], this.py[i], this.px[j], this.py[j],
                            (Math.min(alpha, 255) << 24) | lineRgb);
                    mouseLines++;
                }
            }
        }

        for (int i = 0; i < this.count; i++)
        {
            int x = (int) this.px[i];
            int y = (int) this.py[i];
            graphics.fill(x - 1, y - 1, x + 1, y + 1, particleColor);
        }
    }

    private void reshape(int desired, boolean reset)
    {
        if (this.px.length < desired)
        {
            float[] nextX = new float[desired];
            float[] nextY = new float[desired];
            float[] nextAngle = new float[desired];
            float[] nextScale = new float[desired];
            float[] nextActivation = new float[desired];

            System.arraycopy(this.px, 0, nextX, 0, this.count);
            System.arraycopy(this.py, 0, nextY, 0, this.count);
            System.arraycopy(this.angles, 0, nextAngle, 0, this.count);
            System.arraycopy(this.speedScale, 0, nextScale, 0, this.count);
            System.arraycopy(this.activation, 0, nextActivation, 0, this.count);
            this.px = nextX;
            this.py = nextY;
            this.angles = nextAngle;
            this.speedScale = nextScale;
            this.activation = nextActivation;
            this.count = Math.min(this.count, desired);
        }

        if (reset)
        {
            this.count = 0;
        }

        int from = this.count;

        for (int i = from; i < desired; i++)
        {
            this.px[i] = MARGIN + this.random.nextFloat() * Math.max(1.0F, this.width - MARGIN * 2.0F);
            this.py[i] = MARGIN + this.random.nextFloat() * Math.max(1.0F, this.height - MARGIN * 2.0F);
            this.angles[i] = this.random.nextFloat() * TWO_PI;
            this.speedScale[i] = 0.65F + this.random.nextFloat() * 0.7F;
            this.activation[i] = 0.0F;
        }

        this.count = desired;
        this.clampIntoBounds();
    }

    private void clampIntoBounds()
    {
        float maxX = Math.max(MARGIN, this.width - MARGIN);
        float maxY = Math.max(MARGIN, this.height - MARGIN);

        for (int i = 0; i < this.count; i++)
        {
            if (this.px[i] < MARGIN) this.px[i] = MARGIN;
            else if (this.px[i] > maxX) this.px[i] = maxX;
            if (this.py[i] < MARGIN) this.py[i] = MARGIN;
            else if (this.py[i] > maxY) this.py[i] = maxY;
        }
    }

    /**
     * 画一条线：把 1px 矩形旋转到线段角度，一次 fill 完成。
     *
     * <p>旧实现沿线段逐像素 fill（一条 110px 的线最多 64 次 fill，260 条线每帧 ≈1.6 万次），
     * GUI 每次 fill 都会创建一个渲染状态对象，直接把帧率打到个位数，而且斜线还是像素台阶。
     * 现在每条线只有 1 次 fill：顶点带亚像素坐标 + 旋转变换，斜线是连续平滑的，
     * 260 条线 + 90 个粒子 ≈ 350 次 fill/帧。</p>
     */
    private static void drawLine(GuiGraphics graphics, float x1, float y1, float x2, float y2, int argb)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);

        if (length < 1.0F)
        {
            return;
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x1, y1);
        pose.rotate((float) Math.atan2(dy, dx));
        graphics.fill(0, 0, (int) Math.ceil(length), 1, argb);
        pose.popMatrix();
    }
}
