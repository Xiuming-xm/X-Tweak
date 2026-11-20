#version 330 core

layout(location = 0) in vec3 Position;
layout(location = 6) in vec3 Translation;
layout(location = 7) in vec2 Animation;
layout(location = 8) in vec4 Copy;
layout(location = 10) in vec4 OutlineColor;

uniform mat4 View;
uniform mat4 Projection;
uniform vec3 Camera;
uniform float Clock;
uniform float GroundScaleY;
uniform float GlowScale;

flat out vec4 glowColor;

void main() {
    float age = Clock + Animation.x;
    float angle = age / 20.0 + Animation.y;
    float s = sin(angle);
    float c = cos(angle);
    mat3 rotation = mat3(c, 0.0, -s, 0.0, 1.0, 0.0, s, 0.0, c);
    // 外扩光晕壳：模型空间顶点按 GlowScale 放大，颜色由属性 10 携带，非发光实例 alpha=0 由片元丢弃。
    vec3 position = rotation * ((Position + Copy.xyz) * GlowScale) + Translation - Camera;
    position.y += 0.25 * GroundScaleY;
    if (Copy.w != 0.0) {
        position.y += sin(age / 10.0 + Animation.y) * 0.1 + 0.1;
    }
    gl_Position = Projection * View * vec4(position, 1.0);
    glowColor = OutlineColor;
}
