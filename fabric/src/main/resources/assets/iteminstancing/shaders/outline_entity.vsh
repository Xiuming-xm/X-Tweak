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

flat out vec4 outlineColor;

void main() {
    float age = Clock + Animation.x;
    float angle = age / 20.0 + Animation.y;
    float s = sin(angle);
    float c = cos(angle);
    mat3 rotation = mat3(c, 0.0, -s, 0.0, 1.0, 0.0, s, 0.0, c);
    vec3 position = rotation * (Position + Copy.xyz) + Translation - Camera;
    position.y += 0.25 * GroundScaleY;
    if (Copy.w != 0.0) {
        position.y += sin(age / 10.0 + Animation.y) * 0.1 + 0.1;
    }
    gl_Position = Projection * View * vec4(position, 1.0);
    outlineColor = OutlineColor;
}
